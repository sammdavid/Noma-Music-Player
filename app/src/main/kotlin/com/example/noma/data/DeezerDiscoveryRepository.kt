package com.example.noma.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume

enum class MediaSource {
    LOCAL,
    DEEZER
}

data class DeezerArtistSummary(
    val id: Long,
    val name: String,
    val pictureUrl: String?,
    val pictureXlUrl: String?,
    val fanCount: Int,
    val albumCount: Int
)

data class DeezerAlbumSummary(
    val id: Long,
    val title: String,
    val artistId: Long?,
    val artistName: String,
    val coverUrl: String?,
    val coverBigUrl: String?,
    val releaseDate: String?,
    val recordType: String,
    val trackCount: Int
)

data class DeezerSearchAllResult(
    val tracks: List<RecommendedTrack>,
    val artists: List<DeezerArtistSummary>,
    val albums: List<DeezerAlbumSummary>
)

data class DeezerPagedResult<T>(
    val items: List<T>,
    val nextIndex: Int?,
    val total: Int
)

data class DeezerArtistProfile(
    val id: Long,
    val name: String,
    val pictureXlUrl: String?,
    val fanCount: Int,
    val albumCount: Int,
    val topTracks: List<RecommendedTrack>,
    val albums: List<DeezerAlbumSummary>
)

data class DeezerAlbumDetail(
    val id: Long,
    val title: String,
    val artistId: Long?,
    val artistName: String,
    val coverBigUrl: String?,
    val releaseDate: String?,
    val recordType: String,
    val durationSec: Int,
    val genres: List<String>,
    val tracks: List<RecommendedTrack>
)

/**
 * Unauthenticated public Deezer REST API adapter with:
 * - In-memory session caching for search results, trending tracks, artist profiles, and albums
 * - Cancellation-aware HTTP requests (disconnects socket if search query changes mid-flight)
 * - Persistent recent online search query strings ONLY (never persists expiring preview URLs)
 */
object DeezerDiscoveryRepository {
    private const val PREFS_NAME = "noma_online_search_history_v1"
    private const val KEY_RECENT_QUERIES = "recent_queries"
    private const val MAX_RECENT_QUERIES = 8
    private const val CONNECT_TIMEOUT_MS = 6000
    private const val READ_TIMEOUT_MS = 8000
    private const val USER_AGENT = "NomaMusicPlayer/1.0 (Android)"

    // In-memory session caches (never persisted so expiring Deezer preview tokens are never saved to disk)
    @Volatile
    private var trendingCache: List<RecommendedTrack>? = null
    private val searchAllCache = ConcurrentHashMap<String, DeezerSearchAllResult>()
    private val trackPageCache = ConcurrentHashMap<String, DeezerPagedResult<RecommendedTrack>>()
    private val albumPageCache = ConcurrentHashMap<String, DeezerPagedResult<DeezerAlbumSummary>>()
    private val artistPageCache = ConcurrentHashMap<String, DeezerPagedResult<DeezerArtistSummary>>()
    private val artistProfileCache = ConcurrentHashMap<Long, DeezerArtistProfile>()
    private val albumDetailCache = ConcurrentHashMap<Long, DeezerAlbumDetail>()

    // ── Recent Online Searches (query strings only) ──────────────────────────

    fun getRecentSearches(context: Context): List<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_RECENT_QUERIES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val q = arr.optString(i).trim()
                    if (q.isNotEmpty()) add(q)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addRecentSearch(context: Context, query: String): List<String> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return getRecentSearches(context)
        val current = getRecentSearches(context)
        val updated = (listOf(trimmed) + current.filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(MAX_RECENT_QUERIES)
        saveRecentSearches(context, updated)
        return updated
    }

    fun removeRecentSearch(context: Context, query: String): List<String> {
        val updated = getRecentSearches(context).filterNot { it.equals(query, ignoreCase = true) }
        saveRecentSearches(context, updated)
        return updated
    }

    fun clearRecentSearches(context: Context): List<String> {
        saveRecentSearches(context, emptyList())
        return emptyList()
    }

    private fun saveRecentSearches(context: Context, queries: List<String>) {
        val arr = JSONArray()
        queries.forEach { arr.put(it) }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECENT_QUERIES, arr.toString())
            .apply()
    }

    // ── Trending Chart ───────────────────────────────────────────────────────

    fun getCachedTrendingTracks(): List<RecommendedTrack>? = trendingCache

    suspend fun getTrendingTracks(limit: Int = 15, forceRefresh: Boolean = false): List<RecommendedTrack> {
        if (!forceRefresh) {
            trendingCache?.let { return it }
        }
        val body = httpGetCancellable("https://api.deezer.com/chart/0/tracks?limit=$limit")
            ?: return trendingCache ?: emptyList()
        val parsed = parseTracks(body)
        if (parsed.isNotEmpty()) {
            trendingCache = parsed
        }
        return parsed
    }

    // ── Unified Search ("All" tab: concurrent /search/track, /search/artist, /search/album) ──

    fun getCachedSearchAll(query: String): DeezerSearchAllResult? =
        searchAllCache[normalizeKey(query)]

    suspend fun searchAll(query: String): DeezerSearchAllResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return DeezerSearchAllResult(emptyList(), emptyList(), emptyList())
        val key = normalizeKey(trimmed)
        searchAllCache[key]?.let { return it }

        val result = coroutineScope {
            val tracksDeferred = async { searchTracksPage(trimmed, index = 0, limit = 6).items }
            val artistsDeferred = async { searchArtistsPage(trimmed, index = 0, limit = 6).items }
            val albumsDeferred = async { searchAlbumsPage(trimmed, index = 0, limit = 6).items }
            DeezerSearchAllResult(
                tracks = tracksDeferred.await(),
                artists = artistsDeferred.await(),
                albums = albumsDeferred.await()
            )
        }
        if (result.tracks.isNotEmpty() || result.artists.isNotEmpty() || result.albums.isNotEmpty()) {
            searchAllCache[key] = result
        }
        return result
    }

    // ── Paginated Individual Search Tabs ─────────────────────────────────────

    suspend fun searchTracksPage(
        query: String,
        index: Int = 0,
        limit: Int = 20
    ): DeezerPagedResult<RecommendedTrack> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return DeezerPagedResult(emptyList(), null, 0)
        val cacheKey = "${normalizeKey(trimmed)}|$index|$limit"
        trackPageCache[cacheKey]?.let { return it }

        val body = httpGetCancellable(
            "https://api.deezer.com/search/track?q=${encode(trimmed)}&limit=$limit&index=$index"
        ) ?: return DeezerPagedResult(emptyList(), null, 0)

        val paged = parsePagedTracks(body, index)
        if (paged.items.isNotEmpty()) {
            trackPageCache[cacheKey] = paged
        }
        return paged
    }

    suspend fun searchAlbumsPage(
        query: String,
        index: Int = 0,
        limit: Int = 20
    ): DeezerPagedResult<DeezerAlbumSummary> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return DeezerPagedResult(emptyList(), null, 0)
        val cacheKey = "${normalizeKey(trimmed)}|$index|$limit"
        albumPageCache[cacheKey]?.let { return it }

        val body = httpGetCancellable(
            "https://api.deezer.com/search/album?q=${encode(trimmed)}&limit=$limit&index=$index"
        ) ?: return DeezerPagedResult(emptyList(), null, 0)

        val paged = parsePagedAlbums(body, index)
        if (paged.items.isNotEmpty()) {
            albumPageCache[cacheKey] = paged
        }
        return paged
    }

    suspend fun searchArtistsPage(
        query: String,
        index: Int = 0,
        limit: Int = 20
    ): DeezerPagedResult<DeezerArtistSummary> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return DeezerPagedResult(emptyList(), null, 0)
        val cacheKey = "${normalizeKey(trimmed)}|$index|$limit"
        artistPageCache[cacheKey]?.let { return it }

        val body = httpGetCancellable(
            "https://api.deezer.com/search/artist?q=${encode(trimmed)}&limit=$limit&index=$index"
        ) ?: return DeezerPagedResult(emptyList(), null, 0)

        val paged = parsePagedArtists(body, index)
        if (paged.items.isNotEmpty()) {
            artistPageCache[cacheKey] = paged
        }
        return paged
    }

    // ── Artist Profile & Album Detail (Cached in memory by ID for instant back-navigation) ──

    fun getCachedArtistProfile(artistId: Long): DeezerArtistProfile? = artistProfileCache[artistId]

    suspend fun getArtistProfile(artistId: Long): DeezerArtistProfile? {
        artistProfileCache[artistId]?.let { return it }

        val profile = coroutineScope {
            val infoDeferred = async { httpGetCancellable("https://api.deezer.com/artist/$artistId") }
            val topDeferred = async { httpGetCancellable("https://api.deezer.com/artist/$artistId/top?limit=5") }
            val albumsDeferred = async { httpGetCancellable("https://api.deezer.com/artist/$artistId/albums?limit=50") }

            val infoBody = infoDeferred.await() ?: return@coroutineScope null
            val infoObj = runCatching { JSONObject(infoBody) }.getOrNull() ?: return@coroutineScope null
            val name = infoObj.optString("name").trim()
            if (name.isEmpty()) return@coroutineScope null

            val pictureXl = pickValidUrl(
                infoObj.optString("picture_xl"),
                infoObj.optString("picture_big"),
                infoObj.optString("picture_medium"),
                infoObj.optString("picture")
            )
            val fanCount = infoObj.optInt("nb_fan", 0)
            val albumCount = infoObj.optInt("nb_album", 0)

            val topTracks = topDeferred.await()?.let { parseTracks(it).take(5) } ?: emptyList()
            val albums = albumsDeferred.await()?.let { parseArtistAlbums(it, artistId, name) } ?: emptyList()

            DeezerArtistProfile(
                id = artistId,
                name = name,
                pictureXlUrl = pictureXl,
                fanCount = fanCount,
                albumCount = if (albumCount > 0) albumCount else albums.size,
                topTracks = topTracks,
                albums = albums
            )
        }

        if (profile != null) {
            artistProfileCache[artistId] = profile
        }
        return profile
    }

    fun getCachedAlbumDetail(albumId: Long): DeezerAlbumDetail? = albumDetailCache[albumId]

    suspend fun getAlbumDetail(albumId: Long): DeezerAlbumDetail? {
        albumDetailCache[albumId]?.let { return it }

        val body = httpGetCancellable("https://api.deezer.com/album/$albumId") ?: return null
        val detail = parseAlbumDetail(body) ?: return null
        albumDetailCache[albumId] = detail
        return detail
    }

    // ── Formatting Helpers ───────────────────────────────────────────────────

    fun formatFanCount(fans: Int): String = when {
        fans >= 1_000_000 -> String.format(Locale.US, "%.1fM fans", fans / 1_000_000.0)
        fans >= 1_000 -> String.format(Locale.US, "%.1fK fans", fans / 1_000.0)
        fans > 0 -> "$fans fans"
        else -> ""
    }

    fun formatRecordType(raw: String?): String = when (raw?.trim()?.lowercase()) {
        "ep" -> "EP"
        "single" -> "Single"
        "compile", "compilation" -> "Compilation"
        else -> "Album"
    }

    // ── JSON Parsers ─────────────────────────────────────────────────────────

    private fun parseTracks(jsonBody: String): List<RecommendedTrack> {
        return runCatching {
            val data = JSONObject(jsonBody).optJSONArray("data") ?: return@runCatching emptyList()
            parseTrackArray(data, fallbackAlbum = "", fallbackCoverUrl = null, fallbackArtist = "")
        }.getOrDefault(emptyList())
    }

    private fun parsePagedTracks(jsonBody: String, currentIndex: Int): DeezerPagedResult<RecommendedTrack> {
        return runCatching {
            val root = JSONObject(jsonBody)
            val data = root.optJSONArray("data") ?: return@runCatching DeezerPagedResult(emptyList(), null, 0)
            val items = parseTrackArray(data, fallbackAlbum = "", fallbackCoverUrl = null, fallbackArtist = "")
            val total = root.optInt("total", items.size)
            val hasNext = root.optString("next").isNotBlank() && items.isNotEmpty()
            val nextIdx = if (hasNext) currentIndex + items.size else null
            DeezerPagedResult(items, nextIdx, total)
        }.getOrDefault(DeezerPagedResult(emptyList(), null, 0))
    }

    private fun parseTrackArray(
        data: JSONArray,
        fallbackAlbum: String,
        fallbackCoverUrl: String?,
        fallbackArtist: String
    ): List<RecommendedTrack> {
        return buildList {
            for (i in 0 until data.length()) {
                val obj = data.optJSONObject(i) ?: continue
                val id = obj.optLong("id")
                val title = obj.optString("title_short").ifBlank { obj.optString("title") }.trim()
                val artist = obj.optJSONObject("artist")?.optString("name")?.trim().orEmpty().ifBlank { fallbackArtist }
                val albumObj = obj.optJSONObject("album")
                val album = albumObj?.optString("title")?.trim().orEmpty().ifBlank { fallbackAlbum }
                val coverUrl = pickValidUrl(
                    albumObj?.optString("cover_medium"),
                    albumObj?.optString("cover_big"),
                    albumObj?.optString("cover"),
                    fallbackCoverUrl
                )
                val previewUrl = obj.optString("preview").trim().takeIf { it.startsWith("http") }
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
    }

    private fun parsePagedAlbums(jsonBody: String, currentIndex: Int): DeezerPagedResult<DeezerAlbumSummary> {
        return runCatching {
            val root = JSONObject(jsonBody)
            val data = root.optJSONArray("data") ?: return@runCatching DeezerPagedResult(emptyList(), null, 0)
            val items = buildList {
                for (i in 0 until data.length()) {
                    val obj = data.optJSONObject(i) ?: continue
                    val id = obj.optLong("id")
                    val title = obj.optString("title").trim()
                    val artistObj = obj.optJSONObject("artist")
                    val artistId = artistObj?.optLong("id", 0L)?.takeIf { it > 0L }
                    val artistName = artistObj?.optString("name")?.trim().orEmpty()
                    val cover = pickValidUrl(obj.optString("cover_medium"), obj.optString("cover"))
                    val coverBig = pickValidUrl(obj.optString("cover_xl"), obj.optString("cover_big"), cover)
                    val releaseDate = obj.optString("release_date").trim().takeIf { it.isNotEmpty() }
                    val recordType = formatRecordType(obj.optString("record_type"))
                    val trackCount = obj.optInt("nb_tracks", 0)
                    if (id > 0L && title.isNotEmpty()) {
                        add(
                            DeezerAlbumSummary(
                                id = id,
                                title = title,
                                artistId = artistId,
                                artistName = artistName.ifBlank { "Unknown Artist" },
                                coverUrl = cover,
                                coverBigUrl = coverBig,
                                releaseDate = releaseDate,
                                recordType = recordType,
                                trackCount = trackCount
                            )
                        )
                    }
                }
            }
            val total = root.optInt("total", items.size)
            val hasNext = root.optString("next").isNotBlank() && items.isNotEmpty()
            val nextIdx = if (hasNext) currentIndex + items.size else null
            DeezerPagedResult(items, nextIdx, total)
        }.getOrDefault(DeezerPagedResult(emptyList(), null, 0))
    }

    private fun parseArtistAlbums(
        jsonBody: String,
        artistId: Long,
        artistName: String
    ): List<DeezerAlbumSummary> {
        return runCatching {
            val data = JSONObject(jsonBody).optJSONArray("data") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until data.length()) {
                    val obj = data.optJSONObject(i) ?: continue
                    val id = obj.optLong("id")
                    val title = obj.optString("title").trim()
                    val cover = pickValidUrl(obj.optString("cover_medium"), obj.optString("cover"))
                    val coverBig = pickValidUrl(obj.optString("cover_xl"), obj.optString("cover_big"), cover)
                    val releaseDate = obj.optString("release_date").trim().takeIf { it.isNotEmpty() }
                    val recordType = formatRecordType(obj.optString("record_type"))
                    val trackCount = obj.optInt("nb_tracks", 0)
                    if (id > 0L && title.isNotEmpty()) {
                        add(
                            DeezerAlbumSummary(
                                id = id,
                                title = title,
                                artistId = artistId,
                                artistName = artistName,
                                coverUrl = cover,
                                coverBigUrl = coverBig,
                                releaseDate = releaseDate,
                                recordType = recordType,
                                trackCount = trackCount
                            )
                        )
                    }
                }
            }.sortedByDescending { it.releaseDate ?: "" }
        }.getOrDefault(emptyList())
    }

    private fun parsePagedArtists(jsonBody: String, currentIndex: Int): DeezerPagedResult<DeezerArtistSummary> {
        return runCatching {
            val root = JSONObject(jsonBody)
            val data = root.optJSONArray("data") ?: return@runCatching DeezerPagedResult(emptyList(), null, 0)
            val items = buildList {
                for (i in 0 until data.length()) {
                    val obj = data.optJSONObject(i) ?: continue
                    val id = obj.optLong("id")
                    val name = obj.optString("name").trim()
                    val picture = pickValidUrl(obj.optString("picture_medium"), obj.optString("picture"))
                    val pictureXl = pickValidUrl(obj.optString("picture_xl"), obj.optString("picture_big"), picture)
                    val fans = obj.optInt("nb_fan", 0)
                    val albums = obj.optInt("nb_album", 0)
                    if (id > 0L && name.isNotEmpty()) {
                        add(
                            DeezerArtistSummary(
                                id = id,
                                name = name,
                                pictureUrl = picture,
                                pictureXlUrl = pictureXl,
                                fanCount = fans,
                                albumCount = albums
                            )
                        )
                    }
                }
            }
            val total = root.optInt("total", items.size)
            val hasNext = root.optString("next").isNotBlank() && items.isNotEmpty()
            val nextIdx = if (hasNext) currentIndex + items.size else null
            DeezerPagedResult(items, nextIdx, total)
        }.getOrDefault(DeezerPagedResult(emptyList(), null, 0))
    }

    private fun parseAlbumDetail(jsonBody: String): DeezerAlbumDetail? {
        return runCatching {
            val root = JSONObject(jsonBody)
            val id = root.optLong("id")
            val title = root.optString("title").trim()
            if (id <= 0L || title.isEmpty()) return@runCatching null

            val artistObj = root.optJSONObject("artist")
            val artistId = artistObj?.optLong("id", 0L)?.takeIf { it > 0L }
            val artistName = artistObj?.optString("name")?.trim().orEmpty().ifBlank { "Unknown Artist" }
            val coverBig = pickValidUrl(
                root.optString("cover_xl"),
                root.optString("cover_big"),
                root.optString("cover_medium"),
                root.optString("cover")
            )
            val releaseDate = root.optString("release_date").trim().takeIf { it.isNotEmpty() }
            val recordType = formatRecordType(root.optString("record_type"))
            val durationSec = root.optInt("duration", 0)

            val genresArr = root.optJSONObject("genres")?.optJSONArray("data")
            val genres = buildList {
                if (genresArr != null) {
                    for (i in 0 until genresArr.length()) {
                        val g = genresArr.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                        if (g.isNotEmpty()) add(g)
                    }
                }
            }

            val tracksData = root.optJSONObject("tracks")?.optJSONArray("data") ?: JSONArray()
            val tracks = parseTrackArray(
                data = tracksData,
                fallbackAlbum = title,
                fallbackCoverUrl = coverBig,
                fallbackArtist = artistName
            )

            DeezerAlbumDetail(
                id = id,
                title = title,
                artistId = artistId,
                artistName = artistName,
                coverBigUrl = coverBig,
                releaseDate = releaseDate,
                recordType = recordType,
                durationSec = durationSec,
                genres = genres,
                tracks = tracks
            )
        }.getOrNull()
    }

    // ── Cancellable HTTP Helper ──────────────────────────────────────────────

    private suspend fun httpGetCancellable(urlString: String): String? {
        coroutineContext.ensureActive()
        return withContext(Dispatchers.IO) {
            suspendCancellableCoroutine { cont ->
                var conn: HttpURLConnection? = null
                cont.invokeOnCancellation {
                    runCatching { conn?.disconnect() }
                }
                val response = try {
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
                if (cont.isActive) {
                    cont.resume(response)
                }
            }
        }
    }

    private fun pickValidUrl(vararg candidates: String?): String? =
        candidates.firstOrNull { url ->
            !url.isNullOrBlank() &&
                url.startsWith("http") &&
                !url.contains("/images/artist//") &&
                !url.contains("d41d8cd98f00b204e9800998ecf8427e")
        }

    private fun normalizeKey(query: String): String =
        query.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
