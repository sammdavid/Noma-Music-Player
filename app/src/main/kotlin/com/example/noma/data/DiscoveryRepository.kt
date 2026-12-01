package com.example.noma.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class RecommendedTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val coverUrl: String?,
    val previewUrl: String?,
    val durationSec: Int,
    val score: Double
)

object DiscoveryRepository {

    private const val CONNECT_TIMEOUT_MS = 6000
    private const val READ_TIMEOUT_MS = 8000
    private const val USER_AGENT = "NomaMusicPlayer/1.0 (Android)"
    private const val MAX_CACHE_ENTRIES = 20

    private val PARENS_BRACKETS_REGEX = Regex("\\(.*?\\)|\\[.*?]")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]")

    private val cache = object : LinkedHashMap<String, List<RecommendedTrack>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<RecommendedTrack>>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }
    private val inFlightRequests = ConcurrentHashMap<String, CompletableDeferred<List<RecommendedTrack>>>()

    fun getCached(playlistKey: String): List<RecommendedTrack>? = synchronized(cache) { cache[playlistKey] }

    suspend fun searchTracks(query: String, limit: Int = 25): List<RecommendedTrack> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            val url = "https://api.deezer.com/search?q=${encode(trimmed)}&limit=$limit"
            val body = httpGet(url) ?: return@withContext emptyList()
            parseDeezerTrackList(body)
        }
    }

    suspend fun getRecommendations(
        playlistKey: String,
        playlistSongs: List<Song>,
        allOwnedSongs: List<Song>,
        forceRefresh: Boolean = false
    ): List<RecommendedTrack> {
        if (!forceRefresh) {
            getCached(playlistKey)?.let { return it }
        }
        if (playlistSongs.isEmpty()) return emptyList()

        val inflightKey = "$playlistKey|$forceRefresh"
        val myDeferred = CompletableDeferred<List<RecommendedTrack>>()
        val existing = inFlightRequests.putIfAbsent(inflightKey, myDeferred)
        if (existing != null) {
            return existing.await()
        }

        return try {
            val result = computeRecommendations(playlistKey, playlistSongs, allOwnedSongs)
            myDeferred.complete(result)
            result
        } catch (t: Throwable) {
            myDeferred.completeExceptionally(t)
            throw t
        } finally {
            inFlightRequests.remove(inflightKey, myDeferred)
        }
    }

    private suspend fun computeRecommendations(
        playlistKey: String,
        playlistSongs: List<Song>,
        allOwnedSongs: List<Song>
    ): List<RecommendedTrack> = withContext(Dispatchers.IO) {
        val ownedTrackKeys = allOwnedSongs.mapTo(HashSet()) { trackKey(it.artist, it.title) }
        val artistFreq = HashMap<String, Pair<String, Int>>()
        playlistSongs.forEach { song ->
            val primary = primaryArtist(song.artist)
            if (primary.isNotBlank() && !primary.equals("Unknown Artist", ignoreCase = true)) {
                val lower = primary.lowercase()
                val cur = artistFreq[lower]
                artistFreq[lower] = if (cur == null) primary to 1 else cur.first to (cur.second + 1)
            }
        }
        val seedArtists = artistFreq.values
            .sortedByDescending { it.second }
            .take(4)
            .map { it.first }

        val seedTracks = playlistSongs
            .filter { it.artist.isNotBlank() && !it.artist.equals("Unknown Artist", ignoreCase = true) }
            .distinctBy { primaryArtist(it.artist).lowercase() }
            .take(3)

        val candidates = ConcurrentHashMap<String, RecommendedTrack>()

        coroutineScope {
            // ── Layer 1: ListenBrainz Track-to-Track Collaborative Filtering ──
            val lbJob = async {
                val lbTracks = fetchListenBrainzSimilar(seedTracks)
                lbTracks.take(6).map { (artist, title, lbScore) ->
                    async {
                        if (trackKey(artist, title) in ownedTrackKeys) return@async
                        val resolved = searchDeezerTrack(artist, title) ?: return@async
                        val key = trackKey(resolved.artist, resolved.title)
                        if (key in ownedTrackKeys) return@async
                        candidates.merge(key, resolved.copy(score = 4.0 + lbScore * 3.0)) { existing, incoming ->
                            existing.copy(score = existing.score + incoming.score)
                        }
                    }
                }.awaitAll()
            }

            // ── Layer 2: Deezer Multi-Seed Artist Graph Overlap ──────────────
            val deezerJob = async {
                val relatedArtistScores = ConcurrentHashMap<Long, Pair<String, Double>>()

                seedArtists.map { artistName ->
                    async {
                        val artistId = searchDeezerArtistId(artistName) ?: return@async
                        val related = fetchDeezerRelatedArtists(artistId)
                        related.forEachIndexed { idx, (relId, relName) ->
                            val rankWeight = 1.0 - (idx * 0.05).coerceAtMost(0.5)
                            relatedArtistScores.merge(relId, relName to (1.5 + rankWeight)) { old, new ->
                                old.first to (old.second + new.second)
                            }
                        }
                    }
                }.awaitAll()

                val seedArtistSet = seedArtists.mapTo(HashSet()) { it.lowercase() }
                val topRelatedArtists = relatedArtistScores.entries
                    .filter { it.value.first.lowercase() !in seedArtistSet }
                    .sortedByDescending { it.value.second }
                    .take(6)

                topRelatedArtists.map { (relId, pair) ->
                    val artistScore = pair.second
                    async {
                        val topTracks = fetchDeezerArtistTopTracks(relId, limit = 4)
                        topTracks.forEachIndexed { idx, track ->
                            val key = trackKey(track.artist, track.title)
                            if (key in ownedTrackKeys) return@forEachIndexed
                            val trackScore = artistScore + (0.6 - idx * 0.12)
                            candidates.merge(key, track.copy(score = trackScore)) { existing, incoming ->
                                existing.copy(score = existing.score + incoming.score)
                            }
                        }
                    }
                }.awaitAll()
            }

            lbJob.await()
            deezerJob.await()
        }

        // Diversity cap: max 2 tracks per artist, sorted by ensemble score
        val artistCounts = HashMap<String, Int>()
        val finalResults = candidates.values
            .sortedByDescending { it.score }
            .filter { track ->
                val aKey = primaryArtist(track.artist).lowercase()
                val count = artistCounts[aKey] ?: 0
                if (count < 2) {
                    artistCounts[aKey] = count + 1
                    true
                } else {
                    false
                }
            }
            .take(10)

        if (finalResults.isNotEmpty()) {
            synchronized(cache) {
                cache[playlistKey] = finalResults
            }
        }
        finalResults
    }

    // ── ListenBrainz Helpers (0 API keys) ────────────────────────────────────
    private suspend fun fetchListenBrainzSimilar(seedTracks: List<Song>): List<Triple<String, String, Double>> =
        coroutineScope {
            val allLists = seedTracks.map { song ->
                async {
                    val mbid = lookupListenBrainzMbid(primaryArtist(song.artist), song.title)
                        ?: return@async emptyList()
                    queryListenBrainzSimilarRecordings(mbid)
                }
            }.awaitAll()

            allLists.flatten()
                .groupBy { trackKey(it.first, it.second) }
                .values
                .map { group ->
                    val first = group.first()
                    Triple(first.first, first.second, group.sumOf { it.third })
                }
                .sortedByDescending { it.third }
        }

    private fun lookupListenBrainzMbid(artist: String, title: String): String? {
        val url = "https://api.listenbrainz.org/1/metadata/lookup/" +
            "?artist_name=${encode(artist)}&recording_name=${encode(title)}"
        val body = httpGet(url) ?: return null
        return runCatching {
            JSONObject(body).optString("recording_mbid").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun queryListenBrainzSimilarRecordings(mbid: String): List<Triple<String, String, Double>> {
        val algo = "session_based_days_7500_session_300_contribution_5_threshold_10_limit_100_filter_true_skip_30"
        val url = "https://labs.api.listenbrainz.org/similar-recordings/json" +
            "?recording_mbids=${encode(mbid)}&algorithm=$algo"
        val body = httpGet(url) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(body)
            buildList {
                for (i in 0 until minOf(arr.length(), 8)) {
                    val obj = arr.getJSONObject(i)
                    val recName = obj.optString("recording_name").trim()
                    val artistName = obj.optString("artist_credit_name").trim()
                    val score = obj.optDouble("score", 0.5)
                    if (recName.isNotEmpty() && artistName.isNotEmpty()) {
                        add(Triple(artistName, recName, score))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    // ── Deezer Helpers (0 API keys, cover art + 30s MP3 previews) ────────────
    private fun searchDeezerArtistId(artistName: String): Long? {
        val url = "https://api.deezer.com/search/artist?q=${encode(artistName)}&limit=1"
        val body = httpGet(url) ?: return null
        return runCatching {
            val data = JSONObject(body).optJSONArray("data") ?: return@runCatching null
            if (data.length() > 0) data.getJSONObject(0).optLong("id").takeIf { it > 0L } else null
        }.getOrNull()
    }

    private fun fetchDeezerRelatedArtists(artistId: Long): List<Pair<Long, String>> {
        val url = "https://api.deezer.com/artist/$artistId/related?limit=12"
        val body = httpGet(url) ?: return emptyList()
        return runCatching {
            val data = JSONObject(body).optJSONArray("data") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until data.length()) {
                    val obj = data.getJSONObject(i)
                    val id = obj.optLong("id")
                    val name = obj.optString("name").trim()
                    if (id > 0L && name.isNotEmpty()) add(id to name)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchDeezerArtistTopTracks(artistId: Long, limit: Int): List<RecommendedTrack> {
        val url = "https://api.deezer.com/artist/$artistId/top?limit=$limit"
        val body = httpGet(url) ?: return emptyList()
        return parseDeezerTrackList(body)
    }

    private fun searchDeezerTrack(artist: String, title: String): RecommendedTrack? {
        val query = "artist:\"$artist\" track:\"$title\""
        val url = "https://api.deezer.com/search?q=${encode(query)}&limit=1"
        val body = httpGet(url) ?: return null
        return parseDeezerTrackList(body).firstOrNull()
    }

    private fun parseDeezerTrackList(jsonBody: String): List<RecommendedTrack> {
        return runCatching {
            val data = JSONObject(jsonBody).optJSONArray("data") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until data.length()) {
                    val obj = data.getJSONObject(i)
                    val id = obj.optLong("id")
                    val title = obj.optString("title_short").ifBlank { obj.optString("title") }.trim()
                    val artist = obj.optJSONObject("artist")?.optString("name")?.trim().orEmpty()
                    val albumObj = obj.optJSONObject("album")
                    val album = albumObj?.optString("title")?.trim().orEmpty()
                    val coverUrl = albumObj?.optString("cover_medium")
                        ?.takeIf { it.isNotBlank() }
                        ?: albumObj?.optString("cover")?.takeIf { it.isNotBlank() }
                    val previewUrl = obj.optString("preview").takeIf { it.isNotBlank() }
                    val duration = obj.optInt("duration", 0)
                    if (id > 0L && title.isNotEmpty() && artist.isNotEmpty()) {
                        add(
                            RecommendedTrack(
                                id = id,
                                title = title,
                                artist = artist,
                                album = album,
                                coverUrl = coverUrl,
                                previewUrl = previewUrl,
                                durationSec = duration,
                                score = 0.0
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun httpGet(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                conn.errorStream?.close()
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun primaryArtist(artist: String): String =
        artist.split(",", "&", "feat.", "ft.", "Feat.", "Ft.", ";", "/")
            .firstOrNull()
            ?.trim()
            .orEmpty()

    private fun normalize(text: String): String =
        text.lowercase()
            .replace(PARENS_BRACKETS_REGEX, "")
            .replace(NON_ALNUM_REGEX, "")

    private fun trackKey(artist: String, title: String): String =
        "${normalize(primaryArtist(artist))}|${normalize(title)}"
}
