package com.example.noma.data

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Fetches and caches high-resolution artist portraits from Deezer's public API
 * (zero API keys required). Falls back gracefully to null when offline or not found.
 */
object ArtistImageRepository {
    private const val PREFS_NAME = "noma_artist_images_v2"
    private const val NO_MATCH_SENTINEL = "__NO_MATCH__"
    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]")
    private val FEAT_SUFFIX_REGEX = Regex("\\s*[\\(\\[]\\s*(feat\\.?|ft\\.?|with)\\b[^\\)\\]]*[\\)\\]]", RegexOption.IGNORE_CASE)

    private val memoryCache = ConcurrentHashMap<String, String>()
    private val inFlightRequests = ConcurrentHashMap<String, CompletableDeferred<String?>>()
    private val prefsPreloaded = AtomicBoolean(false)
    private val requestSemaphore = Semaphore(permits = 3)
    private val _cacheVersion = MutableStateFlow(0)
    val cacheVersion: StateFlow<Int> = _cacheVersion.asStateFlow()

    private sealed interface FetchOutcome {
        data class Found(val url: String) : FetchOutcome
        data object NotFound : FetchOutcome
        data object NetworkOrServerError : FetchOutcome
    }

    private fun cacheKey(artistName: String): String =
        artistName.trim().lowercase()

    /**
     * Loads persisted artist portrait URLs from [SharedPreferences] into [memoryCache] once on IO.
     */
    suspend fun preloadCache(context: Context) {
        if (prefsPreloaded.get()) return
        withContext(Dispatchers.IO) {
            if (!prefsPreloaded.compareAndSet(false, true)) return@withContext
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            var loadedAny = false
            prefs.all.forEach { (k, v) ->
                val str = v as? String
                if (!str.isNullOrBlank()) {
                    if (memoryCache.putIfAbsent(k, str) == null) {
                        loadedAny = true
                    }
                }
            }
            if (loadedAny) {
                _cacheVersion.update { it + 1 }
            }
        }
    }

    /**
     * Pure in-memory lookup safe for Compose composition / main thread (zero disk I/O).
     */
    fun getCached(@Suppress("UNUSED_PARAMETER") context: Context, artistName: String): String? {
        val key = cacheKey(artistName)
        if (key.isEmpty() || key == "unknown artist") return null
        val cached = memoryCache[key] ?: return null
        return if (cached == NO_MATCH_SENTINEL) null else cached
    }

    suspend fun getArtistImageUrl(
        context: Context,
        artistName: String,
        sampleTracks: List<Song> = emptyList()
    ): String? {
        val key = cacheKey(artistName)
        if (key.isEmpty() || key == "unknown artist") return null

        memoryCache[key]?.let { cached ->
            if (cached != NO_MATCH_SENTINEL) return cached
            if (sampleTracks.isEmpty()) return null
        }

        preloadCache(context)
        memoryCache[key]?.let { cached ->
            if (cached != NO_MATCH_SENTINEL) return cached
            if (sampleTracks.isEmpty()) return null
        }

        val appCtx = context.applicationContext
        val myDeferred = CompletableDeferred<String?>()
        val existing: Deferred<String?>? = inFlightRequests.putIfAbsent(key, myDeferred)
        if (existing != null) {
            return existing.await()
        }

        try {
            val result = withContext(Dispatchers.IO) {
                requestSemaphore.withPermit {
                    memoryCache[key]?.let { cached ->
                        if (cached != NO_MATCH_SENTINEL) return@withPermit cached
                        if (sampleTracks.isEmpty()) return@withPermit null
                    }
                    val outcome = if (sampleTracks.isNotEmpty()) {
                        fetchDisambiguatedFromDeezer(artistName, sampleTracks).let { disambiguated ->
                            if (disambiguated is FetchOutcome.Found) disambiguated
                            else fetchFromDeezer(artistName)
                        }
                    } else {
                        fetchFromDeezer(artistName)
                    }
                    when (outcome) {
                        is FetchOutcome.Found -> {
                            memoryCache[key] = outcome.url
                            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                .edit()
                                .putString(key, outcome.url)
                                .apply()
                            _cacheVersion.update { it + 1 }
                            outcome.url
                        }
                        FetchOutcome.NotFound -> {
                            // Confirmed miss: cache in memory for this session only
                            memoryCache[key] = NO_MATCH_SENTINEL
                            null
                        }
                        FetchOutcome.NetworkOrServerError -> {
                            // Transient offline/HTTP error: do not poison cache so retry works online
                            null
                        }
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

    private fun fetchDisambiguatedFromDeezer(artistName: String, sampleTracks: List<Song>): FetchOutcome {
        val normalizedTarget = normalizeName(artistName)
        if (normalizedTarget.isEmpty()) return FetchOutcome.NotFound

        val candidateTitles = sampleTracks
            .asSequence()
            .map { it.title.replace(FEAT_SUFFIX_REGEX, "").trim() }
            .filter { it.length >= 2 }
            .distinct()
            .take(3)
            .toList()

        for (title in candidateTitles) {
            val query = URLEncoder.encode("artist:\"${artistName.trim()}\" track:\"$title\"", "UTF-8")
            val jsonText = httpGet("https://api.deezer.com/search/track?q=$query&limit=5")
                ?: return FetchOutcome.NetworkOrServerError
            val matchedUrl = extractMatchedArtistPicture(jsonText, normalizedTarget)
            if (matchedUrl != null) return FetchOutcome.Found(matchedUrl)
        }

        val candidateAlbums = sampleTracks
            .asSequence()
            .map { it.album.trim() }
            .filter { it.length >= 2 && !it.equals("unknown album", ignoreCase = true) }
            .distinct()
            .take(2)
            .toList()

        for (album in candidateAlbums) {
            val query = URLEncoder.encode("artist:\"${artistName.trim()}\" album:\"$album\"", "UTF-8")
            val jsonText = httpGet("https://api.deezer.com/search/album?q=$query&limit=5")
                ?: return FetchOutcome.NetworkOrServerError
            val matchedUrl = extractMatchedArtistPicture(jsonText, normalizedTarget)
            if (matchedUrl != null) return FetchOutcome.Found(matchedUrl)
        }

        return FetchOutcome.NotFound
    }

    private fun extractMatchedArtistPicture(jsonText: String, normalizedTarget: String): String? {
        return runCatching {
            val data = JSONObject(jsonText).optJSONArray("data") ?: return@runCatching null
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val artistObj = item.optJSONObject("artist") ?: continue
                val candidateName = artistObj.optString("name").trim()
                if (candidateName.isEmpty()) continue
                if (normalizeName(candidateName) == normalizedTarget) {
                    val directPic = pickValidPictureUrl(artistObj)
                    if (directPic != null) return@runCatching directPic
                    val artistId = artistObj.optLong("id", 0L)
                    if (artistId > 0L) {
                        val artistJson = httpGet("https://api.deezer.com/artist/$artistId") ?: continue
                        val fullArtist = JSONObject(artistJson)
                        val fullPic = pickValidPictureUrl(fullArtist)
                        if (fullPic != null) return@runCatching fullPic
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun fetchFromDeezer(artistName: String): FetchOutcome {
        val encoded = URLEncoder.encode(artistName.trim(), "UTF-8")
        val jsonText = httpGet("https://api.deezer.com/search/artist?q=$encoded&limit=5")
            ?: return FetchOutcome.NetworkOrServerError
        return runCatching {
            val data = JSONObject(jsonText).optJSONArray("data") ?: return@runCatching FetchOutcome.NotFound
            if (data.length() == 0) return@runCatching FetchOutcome.NotFound

            val normalizedTarget = normalizeName(artistName)
            var bestObj: JSONObject? = null
            var bestScore = -1

            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val candidateName = item.optString("name").trim()
                if (candidateName.isEmpty()) continue
                val normalizedCandidate = normalizeName(candidateName)
                val fans = item.optInt("nb_fan", 0)

                val matchScore = when {
                    normalizedCandidate == normalizedTarget -> 1000 + (fans.coerceAtMost(100_000) / 1000)
                    normalizedCandidate.startsWith(normalizedTarget) || normalizedTarget.startsWith(normalizedCandidate) -> 500
                    normalizedCandidate.contains(normalizedTarget) || normalizedTarget.contains(normalizedCandidate) -> 300
                    i == 0 && normalizedTarget.length >= 4 -> 100
                    else -> -1
                }

                if (matchScore > bestScore) {
                    val pic = pickValidPictureUrl(item)
                    if (pic != null) {
                        bestScore = matchScore
                        bestObj = item
                    }
                }
            }

            val pic = bestObj?.let { pickValidPictureUrl(it) }
            if (pic != null) FetchOutcome.Found(pic) else FetchOutcome.NotFound
        }.getOrDefault(FetchOutcome.NetworkOrServerError)
    }

    private fun pickValidPictureUrl(item: JSONObject): String? {
        val candidates = listOf(
            item.optString("picture_xl"),
            item.optString("picture_big"),
            item.optString("picture_medium"),
            item.optString("picture")
        )
        return candidates.firstOrNull { url ->
            url.startsWith("http") &&
                !url.contains("/images/artist//") &&
                !url.contains("d41d8cd98f00b204e9800998ecf8427e")
        }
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
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "NomaPlayer/1.0 (Android)")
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
