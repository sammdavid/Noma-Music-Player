package com.example.noma.data

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

data class ArtistAbout(
    val summary: String,
    val description: String?,
    val origin: String?,
    val activeYears: String?,
    val tags: List<String>,
    val sourceName: String
)

/**
 * Fetches and caches verified artist biographies ("About") by anchoring on the user's
 * local tracks/albums in MusicBrainz -> Wikidata -> Wikipedia REST API (zero API keys).
 */
object ArtistBioRepository {
    private const val PREFS_NAME = "noma_artist_about_v1"
    private const val NO_MATCH_SENTINEL = "__NO_MATCH__"
    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]")
    private val FEAT_SUFFIX_REGEX = Regex("\\s*[\\(\\[]\\s*(feat\\.?|ft\\.?|with)\\b[^\\)\\]]*[\\)\\]]", RegexOption.IGNORE_CASE)
    private val WIKIDATA_QID_REGEX = Regex("(Q\\d+)")

    private sealed interface CachedAbout {
        data class Value(val about: ArtistAbout) : CachedAbout
        data object Miss : CachedAbout
    }

    private sealed interface FetchOutcome {
        data class Found(val about: ArtistAbout) : FetchOutcome
        data object NotFound : FetchOutcome
        data object NetworkOrServerError : FetchOutcome
    }

    private val memoryCache = ConcurrentHashMap<String, CachedAbout>()
    private val inFlightRequests = ConcurrentHashMap<String, CompletableDeferred<ArtistAbout?>>()
    private val prefsPreloaded = AtomicBoolean(false)
    private val requestSemaphore = Semaphore(permits = 2)

    private fun cacheKey(artistName: String): String =
        artistName.trim().lowercase()

    suspend fun preloadCache(context: Context) {
        if (prefsPreloaded.get()) return
        withContext(Dispatchers.IO) {
            if (!prefsPreloaded.compareAndSet(false, true)) return@withContext
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.all.forEach { (k, v) ->
                val raw = v as? String ?: return@forEach
                if (raw == NO_MATCH_SENTINEL) return@forEach
                decodeJson(raw)?.let { about ->
                    memoryCache.putIfAbsent(k, CachedAbout.Value(about))
                }
            }
        }
    }

    fun getCached(@Suppress("UNUSED_PARAMETER") context: Context, artistName: String): ArtistAbout? {
        val key = cacheKey(artistName)
        if (key.isEmpty() || key == "unknown artist") return null
        return (memoryCache[key] as? CachedAbout.Value)?.about
    }

    suspend fun getArtistAbout(
        context: Context,
        artistName: String,
        sampleTracks: List<Song>
    ): ArtistAbout? {
        val key = cacheKey(artistName)
        if (key.isEmpty() || key == "unknown artist" || sampleTracks.isEmpty()) return null

        (memoryCache[key] as? CachedAbout.Value)?.let { return it.about }
        if (memoryCache[key] is CachedAbout.Miss) return null

        preloadCache(context)
        (memoryCache[key] as? CachedAbout.Value)?.let { return it.about }

        val appCtx = context.applicationContext
        val myDeferred = CompletableDeferred<ArtistAbout?>()
        val existing: Deferred<ArtistAbout?>? = inFlightRequests.putIfAbsent(key, myDeferred)
        if (existing != null) {
            return existing.await()
        }

        try {
            val result = withContext(Dispatchers.IO) {
                requestSemaphore.withPermit {
                    (memoryCache[key] as? CachedAbout.Value)?.let { return@withPermit it.about }
                    if (memoryCache[key] is CachedAbout.Miss) return@withPermit null

                    when (val outcome = fetchVerifiedAbout(artistName, sampleTracks)) {
                        is FetchOutcome.Found -> {
                            memoryCache[key] = CachedAbout.Value(outcome.about)
                            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                .edit()
                                .putString(key, encodeJson(outcome.about))
                                .apply()
                            outcome.about
                        }
                        FetchOutcome.NotFound -> {
                            memoryCache[key] = CachedAbout.Miss
                            null
                        }
                        FetchOutcome.NetworkOrServerError -> null
                    }
                }
            }
            myDeferred.complete(result)
            return result
        } catch (t: Throwable) {
            myDeferred.completeExceptionally(t)
            throw t
        } finally {
            inFlightRequests.remove(key, myDeferred)
        }
    }

    private fun fetchVerifiedAbout(artistName: String, sampleTracks: List<Song>): FetchOutcome {
        val mbidResult = resolveArtistMbid(artistName, sampleTracks)
        val mbid = when (mbidResult) {
            is MbidOutcome.Found -> mbidResult.mbid
            MbidOutcome.NotFound -> return FetchOutcome.NotFound
            MbidOutcome.NetworkError -> return FetchOutcome.NetworkOrServerError
        }

        val artistJsonText = httpGet("https://musicbrainz.org/ws/2/artist/$mbid?inc=url-rels+tags&fmt=json")
            ?: return FetchOutcome.NetworkOrServerError

        val artistObj = runCatching { JSONObject(artistJsonText) }.getOrNull()
            ?: return FetchOutcome.NotFound

        val origin = artistObj.optJSONObject("area")?.optString("name")?.trim()?.takeIf { it.isNotEmpty() }
            ?: artistObj.optJSONObject("begin-area")?.optString("name")?.trim()?.takeIf { it.isNotEmpty() }

        val activeYears = parseActiveYears(artistObj.optJSONObject("life-span"))
        val tags = parseTopTags(artistObj.optJSONArray("tags"))

        val (wikidataQid, directWikiTitle) = parseWikiRelations(artistObj.optJSONArray("relations"))
        val wikiTitle = directWikiTitle ?: wikidataQid?.let { fetchEnWikiTitleFromWikidata(it) }

        var summary = ""
        var description: String? = null
        if (!wikiTitle.isNullOrBlank()) {
            val encodedTitle = URLEncoder.encode(wikiTitle.replace(' ', '_'), "UTF-8").replace("+", "%20")
            val wikiText = httpGet("https://en.wikipedia.org/api/rest_v1/page/summary/$encodedTitle")
            if (wikiText != null) {
                runCatching {
                    val wikiObj = JSONObject(wikiText)
                    val pageType = wikiObj.optString("type")
                    val extract = wikiObj.optString("extract").trim()
                    if (pageType != "disambiguation" && extract.isNotEmpty()) {
                        summary = extract
                        description = wikiObj.optString("description").trim().takeIf { it.isNotEmpty() }
                    }
                }
            }
        }

        if (summary.isEmpty() && origin == null && activeYears == null && tags.isEmpty()) {
            return FetchOutcome.NotFound
        }

        val sourceName = if (summary.isNotEmpty()) "Wikipedia · MusicBrainz" else "MusicBrainz"
        return FetchOutcome.Found(
            ArtistAbout(
                summary = summary,
                description = description,
                origin = origin,
                activeYears = activeYears,
                tags = tags,
                sourceName = sourceName
            )
        )
    }

    private sealed interface MbidOutcome {
        data class Found(val mbid: String) : MbidOutcome
        data object NotFound : MbidOutcome
        data object NetworkError : MbidOutcome
    }

    private fun resolveArtistMbid(artistName: String, sampleTracks: List<Song>): MbidOutcome {
        val normalizedTarget = normalizeName(artistName)
        if (normalizedTarget.isEmpty()) return MbidOutcome.NotFound
        val cleanArtist = artistName.trim().replace("\"", "")

        val candidateTitles = sampleTracks
            .asSequence()
            .map { it.title.replace(FEAT_SUFFIX_REGEX, "").trim().replace("\"", "") }
            .filter { it.length >= 2 }
            .distinct()
            .take(3)
            .toList()

        for (title in candidateTitles) {
            val q = URLEncoder.encode("recording:\"$title\" AND artist:\"$cleanArtist\"", "UTF-8")
            val jsonText = httpGet("https://musicbrainz.org/ws/2/recording/?query=$q&fmt=json&limit=5")
                ?: return MbidOutcome.NetworkError
            val mbid = extractMatchedMbid(jsonText, "recordings", normalizedTarget)
            if (mbid != null) return MbidOutcome.Found(mbid)
        }

        val candidateAlbums = sampleTracks
            .asSequence()
            .map { it.album.trim().replace("\"", "") }
            .filter { it.length >= 2 && !it.equals("unknown album", ignoreCase = true) }
            .distinct()
            .take(2)
            .toList()

        for (album in candidateAlbums) {
            val q = URLEncoder.encode("release:\"$album\" AND artist:\"$cleanArtist\"", "UTF-8")
            val jsonText = httpGet("https://musicbrainz.org/ws/2/release/?query=$q&fmt=json&limit=5")
                ?: return MbidOutcome.NetworkError
            val mbid = extractMatchedMbid(jsonText, "releases", normalizedTarget)
            if (mbid != null) return MbidOutcome.Found(mbid)
        }

        return MbidOutcome.NotFound
    }

    private fun extractMatchedMbid(jsonText: String, arrayKey: String, normalizedTarget: String): String? {
        return runCatching {
            val items = JSONObject(jsonText).optJSONArray(arrayKey) ?: return@runCatching null
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val credits = item.optJSONArray("artist-credit") ?: continue
                for (j in 0 until credits.length()) {
                    val credit = credits.optJSONObject(j) ?: continue
                    val artistObj = credit.optJSONObject("artist") ?: continue
                    val creditName = credit.optString("name").ifBlank { artistObj.optString("name") }
                    val artistCanonical = artistObj.optString("name")
                    if (normalizeName(creditName) == normalizedTarget ||
                        normalizeName(artistCanonical) == normalizedTarget
                    ) {
                        val mbid = artistObj.optString("id").trim()
                        if (mbid.isNotEmpty()) return@runCatching mbid
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun parseActiveYears(lifeSpan: JSONObject?): String? {
        if (lifeSpan == null) return null
        val begin = lifeSpan.optString("begin").trim().take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }
            ?: return null
        val ended = lifeSpan.optBoolean("ended", false)
        val end = lifeSpan.optString("end").trim().take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }
        return when {
            ended && end != null && end != begin -> "$begin–$end"
            ended -> begin
            else -> "$begin–present"
        }
    }

    private fun parseTopTags(tagsArray: JSONArray?): List<String> {
        if (tagsArray == null) return emptyList()
        return buildList {
            for (i in 0 until tagsArray.length()) {
                val obj = tagsArray.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                val count = obj.optInt("count", 0)
                if (name.isNotEmpty() && count > 0) {
                    add(name to count)
                }
            }
        }
            .sortedByDescending { it.second }
            .map { (tag, _) ->
                tag.split(" ").joinToString(" ") { word ->
                    word.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                    }
                }
            }
            .distinct()
            .take(4)
    }

    private fun parseWikiRelations(relations: JSONArray?): Pair<String?, String?> {
        if (relations == null) return null to null
        var wikidataQid: String? = null
        var enWikiTitle: String? = null

        for (i in 0 until relations.length()) {
            val rel = relations.optJSONObject(i) ?: continue
            val type = rel.optString("type")
            val resource = rel.optJSONObject("url")?.optString("resource").orEmpty()
            if (type == "wikidata" && wikidataQid == null) {
                wikidataQid = WIKIDATA_QID_REGEX.find(resource)?.groupValues?.getOrNull(1)
            } else if (type == "wikipedia" && enWikiTitle == null && resource.contains("en.wikipedia.org/wiki/")) {
                val rawTitle = resource.substringAfter("en.wikipedia.org/wiki/").substringBefore("#")
                enWikiTitle = runCatching { java.net.URLDecoder.decode(rawTitle, "UTF-8") }.getOrNull()
                    ?.replace('_', ' ')
                    ?.takeIf { it.isNotBlank() }
            }
        }
        return wikidataQid to enWikiTitle
    }

    private fun fetchEnWikiTitleFromWikidata(qid: String): String? {
        val text = httpGet(
            "https://www.wikidata.org/w/api.php?action=wbgetentities&ids=$qid&props=sitelinks&sitefilter=enwiki&format=json"
        ) ?: return null
        return runCatching {
            JSONObject(text)
                .optJSONObject("entities")
                ?.optJSONObject(qid)
                ?.optJSONObject("sitelinks")
                ?.optJSONObject("enwiki")
                ?.optString("title")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun encodeJson(about: ArtistAbout): String {
        return JSONObject().apply {
            put("summary", about.summary)
            put("description", about.description ?: "")
            put("origin", about.origin ?: "")
            put("activeYears", about.activeYears ?: "")
            put("tags", JSONArray(about.tags))
            put("sourceName", about.sourceName)
        }.toString()
    }

    private fun decodeJson(raw: String): ArtistAbout? {
        return runCatching {
            val obj = JSONObject(raw)
            val tagsArr = obj.optJSONArray("tags")
            val tags = buildList {
                if (tagsArr != null) {
                    for (i in 0 until tagsArr.length()) {
                        val t = tagsArr.optString(i).trim()
                        if (t.isNotEmpty()) add(t)
                    }
                }
            }
            ArtistAbout(
                summary = obj.optString("summary"),
                description = obj.optString("description").takeIf { it.isNotBlank() },
                origin = obj.optString("origin").takeIf { it.isNotBlank() },
                activeYears = obj.optString("activeYears").takeIf { it.isNotBlank() },
                tags = tags,
                sourceName = obj.optString("sourceName").ifBlank { "MusicBrainz" }
            )
        }.getOrNull()
    }

    private fun normalizeName(input: String): String {
        val decomposed = Normalizer.normalize(input.trim().lowercase(), Normalizer.Form.NFD)
        return decomposed
            .replace(DIACRITICS_REGEX, "")
            .replace(NON_ALNUM_REGEX, "")
    }

    private fun httpGet(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "NomaPlayer/1.0 (Android; local-music-player)")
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
}
