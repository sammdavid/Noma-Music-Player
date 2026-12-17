package com.example.noma.data.acquire

import android.content.Context
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

/**
 * Finds potential audio sources with yt-dlp (through the maintained `youtubedl-android`
 * distribution) using a metadata-only search — nothing is downloaded here.
 */
object AudioSourceRepository {

    private const val TAG = "AudioSourceRepo"
    const val SEARCH_PROCESS_ID = "noma-acquire-search"
    const val DEFAULT_MAX_RESULTS = 10
    private const val USER_AGENT = "NomaMusicPlayer/1.0 (Android)"

    private val initMutex = Mutex()

    @Volatile
    private var runtimeReady = false

    /** Loads the bundled Python/yt-dlp runtime once. Safe to call from any thread. */
    suspend fun ensureRuntime(context: Context) = withContext(Dispatchers.IO) {
        if (runtimeReady) return@withContext
        initMutex.withLock {
            if (runtimeReady) return@withLock
            YoutubeDL.getInstance().init(context.applicationContext)
            runtimeReady = true
        }
    }

    /**
     * Runs `ytsearch` with `--dump-json --flat-playlist` and returns metadata-only candidates.
     * Throws on runtime/search failure; cancellation propagates as [YoutubeDL.CanceledException].
     */
    suspend fun searchCandidates(
        context: Context,
        target: AcquireTarget,
        maxResults: Int = DEFAULT_MAX_RESULTS
    ): List<AudioCandidate> = withContext(Dispatchers.IO) {
        ensureRuntime(context)
        val query = buildSearchQuery(target, maxResults)
        val request = YoutubeDLRequest(query).apply {
            addOption("--dump-json")
            addOption("--flat-playlist")
            addOption("--skip-download")
            addOption("--ignore-errors")
            addOption("--no-warnings")
            addOption("--no-progress")
            addOption("--socket-timeout", "15")
        }
        val response = YoutubeDL.getInstance().execute(
            request = request,
            processId = SEARCH_PROCESS_ID,
            callback = null
        )
        parseSearchOutput(response.out)
    }

    /** Kills an in-flight candidate search, if any. */
    fun cancelSearch() {
        runCatching { YoutubeDL.getInstance().destroyProcessById(SEARCH_PROCESS_ID) }
            .onFailure { Log.w(TAG, "cancelSearch failed", it) }
    }

    /** Builds the ytsearch query string used for candidate discovery. */
    internal fun buildSearchQuery(target: AcquireTarget, maxResults: Int = DEFAULT_MAX_RESULTS): String {
        val n = maxResults.coerceIn(1, 25)
        val terms = "${target.title} ${target.artist}".replace(Regex("\\s+"), " ").trim()
        return "ytsearch$n:$terms"
    }

    /**
     * Parses yt-dlp's newline-delimited JSON output for flat ytsearch results.
     * Pure function (no Android APIs) so it is exercised by JVM unit tests.
     */
    internal fun parseSearchOutput(output: String): List<AudioCandidate> {
        if (output.isBlank()) return emptyList()
        val json = Json { ignoreUnknownKeys = true; isLenient = true }
        val seen = LinkedHashSet<String>()
        val result = ArrayList<AudioCandidate>()
        for (rawLine in output.lineSequence()) {
            val line = rawLine.trim()
            if (!line.startsWith("{")) continue
            val obj = runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull() ?: continue
            val id = extractVideoId(obj) ?: continue
            if (!seen.add(id)) continue
            val title = obj.stringOrNull("title")?.trim().orEmpty()
            if (title.isEmpty()) continue
            val uploader = sequenceOf("uploader", "channel", "artist", "uploader_id", "creator")
                .map { obj.stringOrNull(it)?.trim().orEmpty() }
                .firstOrNull { it.isNotEmpty() }
                .orEmpty()
            val duration = (obj.doubleOrNull("duration") ?: obj.doubleOrNull("length") ?: 0.0)
                .let { if (it.isFinite() && it > 0) it.roundToInt() else 0 }
            val thumbnail = extractThumbnail(obj)
            result.add(
                AudioCandidate(
                    videoId = id,
                    title = title,
                    uploader = uploader,
                    durationSec = duration,
                    thumbnailUrl = thumbnail
                )
            )
        }
        return result
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        runCatching { get(key)?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun JsonObject.doubleOrNull(key: String): Double? {
        val element = get(key) ?: return null
        return runCatching { element.jsonPrimitive.doubleOrNull }.getOrNull()
            ?: runCatching { element.jsonPrimitive.contentOrNull?.toDoubleOrNull() }.getOrNull()
    }

    private fun extractVideoId(json: JsonObject): String? {
        val direct = json.stringOrNull("id")?.trim().orEmpty()
        if (direct.matches(Regex("[A-Za-z0-9_-]{6,20}"))) return direct
        val url = json.stringOrNull("url")?.trim().orEmpty()
        val fromUrl = Regex("[?&]v=([A-Za-z0-9_-]{6,20})").find(url)?.groupValues?.getOrNull(1)
        if (fromUrl != null) return fromUrl
        val bareUrlId = Regex("youtu\\.be/([A-Za-z0-9_-]{6,20})").find(url)?.groupValues?.getOrNull(1)
        return bareUrlId ?: direct.takeIf { it.isNotBlank() && !it.contains('/') }
    }

    private fun extractThumbnail(json: JsonObject): String? {
        val thumbnails = json["thumbnails"] as? JsonArray
        if (thumbnails != null && thumbnails.isNotEmpty()) {
            // yt-dlp orders thumbnails worst → best; take the last entry with a URL.
            for (i in thumbnails.size - 1 downTo 0) {
                val obj = runCatching { thumbnails[i].jsonObject }.getOrNull() ?: continue
                val url = obj.stringOrNull("url")?.trim()
                if (!url.isNullOrEmpty()) return url
            }
        }
        return json.stringOrNull("thumbnail")?.trim()?.ifEmpty { null }
    }

    /** True when the search threw because the user cancelled it. */
    fun isCancellation(error: Throwable): Boolean =
        error is YoutubeDL.CanceledException || error is InterruptedException

    /** Human-readable, single-line error text from a yt-dlp failure. */
    fun describeError(error: Throwable): String {
        val raw = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .firstOrNull { it.isNotBlank() }
            ?: "yt-dlp failed"
        val cleaned = raw.lineSequence()
            .map { it.replace(Regex("\\u001B\\[[;\\d]*m"), "").trim() }
            .filter { it.isNotBlank() }
            .lastOrNull()
            ?: "yt-dlp failed"
        return cleaned.removePrefix("ERROR:").trim().take(280)
    }
}
