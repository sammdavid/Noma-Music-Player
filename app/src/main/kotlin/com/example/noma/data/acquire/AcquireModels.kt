package com.example.noma.data.acquire

import com.example.noma.data.RecommendedTrack
import kotlinx.serialization.Serializable

/**
 * Deezer-side reference for the track the user chose to acquire.
 * Metadata discovery (Deezer) and audio acquisition (yt-dlp) stay independent:
 * this is the only object shared between them.
 */
@Serializable
data class AcquireTarget(
    val deezerTrackId: Long,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val coverUrl: String? = null
)

fun RecommendedTrack.toAcquireTarget(): AcquireTarget = AcquireTarget(
    deezerTrackId = id,
    title = title,
    artist = artist,
    album = album,
    durationSec = durationSec,
    coverUrl = coverUrl
)

/** A potential audio source returned by yt-dlp search (metadata only, nothing downloaded yet). */
@Serializable
data class AudioCandidate(
    val videoId: String,
    val title: String,
    val uploader: String = "",
    val durationSec: Int = 0,
    val thumbnailUrl: String? = null
) {
    val watchUrl: String get() = "https://www.youtube.com/watch?v=$videoId"
}

/** Version / recording indicators that make a candidate suspicious. */
enum class MatchFlag(val label: String) {
    LIVE("Live"),
    REMIX("Remix"),
    COVER("Cover"),
    INSTRUMENTAL("Instrumental"),
    KARAOKE("Karaoke"),
    SPED_UP("Sped up"),
    SLOWED("Slowed / reverb"),
    EXTENDED("Extended"),
    ACOUSTIC("Acoustic")
}

enum class MatchConfidence(val label: String) {
    HIGH("Strong match"),
    MEDIUM("Likely match"),
    LOW("Possible match")
}

data class CandidateMatch(
    val score: Float,
    val titleScore: Float,
    val artistScore: Float,
    val durationScore: Float,
    val albumScore: Float,
    val flags: List<MatchFlag>,
    val durationDeltaSec: Int,
    val confidence: MatchConfidence
)

data class ScoredCandidate(
    val candidate: AudioCandidate,
    val match: CandidateMatch
)

/** Audio output preference chosen by the user before acquisition. */
@Serializable
enum class AudioFormatPreference(val label: String, val extHint: String?) {
    /** Keep the best available audio stream as-is (no transcoding). */
    ORIGINAL("Original", null),
    OPUS("Opus", "opus"),
    AAC("AAC", "m4a"),
    MP3("MP3", "mp3")
}

/** Progress phases of one acquisition job. */
sealed interface AcquisitionPhase {
    data object Downloading : AcquisitionPhase
    data object Importing : AcquisitionPhase
}

@Serializable
data class AcquisitionJob(
    val target: AcquireTarget,
    val candidate: AudioCandidate,
    val format: AudioFormatPreference
)

/** Queued download awaiting confirmation before using mobile data. */
data class MeteredDownloadRequest(
    val target: AcquireTarget,
    val candidate: AudioCandidate,
    val format: AudioFormatPreference,
    val itemId: String? = null
)

/** Per-row state of one item in the Download Queue. */
sealed interface DownloadItemStatus {
    data object Queued : DownloadItemStatus
    data class Active(
        val progress: Float,
        val phase: AcquisitionPhase,
        val statusLine: String
    ) : DownloadItemStatus
    data class NeedsSource(
        val candidates: List<ScoredCandidate>,
        val existingSongId: Long? = null
    ) : DownloadItemStatus
    data class Completed(
        val songId: Long,
        val displayTitle: String,
        val alreadyInLibrary: Boolean = false
    ) : DownloadItemStatus
    data class Failed(val message: String) : DownloadItemStatus
}

/** One row rendered by the Download Queue screen. */
data class DownloadQueueItem(
    val id: String,
    val target: AcquireTarget,
    val status: DownloadItemStatus,
    val selectedCandidate: AudioCandidate? = null,
    val selectedFormat: AudioFormatPreference? = null
)

/** Pure partition helpers used by the Download Queue UI and unit tests. */
object DownloadQueueOrder {
    fun pending(items: List<DownloadQueueItem>): List<DownloadQueueItem> =
        items.filterNot { it.status is DownloadItemStatus.Completed }

    fun completed(items: List<DownloadQueueItem>): List<DownloadQueueItem> =
        items.filter { it.status is DownloadItemStatus.Completed }

    fun hasCompleted(items: List<DownloadQueueItem>): Boolean =
        items.any { it.status is DownloadItemStatus.Completed }

    fun isEmpty(items: List<DownloadQueueItem>): Boolean = items.isEmpty()
}

/** Pure helpers shared between the service and the UI. */
object AcquireStateHelper {
    const val STATUS_PREPARING = "Preparing download"
    const val STATUS_FETCHING = "Fetching song"
    const val STATUS_DOWNLOADING = "Downloading song"
    const val STATUS_PROCESSING = "Preparing audio"
    const val STATUS_IMPORTING = "Adding to library"

    private val ANSI = Regex("\\u001B\\[[;\\d]*m")
    private val DOWNLOAD_PERCENT = Regex("\\[download]\\s+(\\d+(?:\\.\\d+)?)%")
    private val DOWNLOAD_PREFIX = Regex("^\\[download]", RegexOption.IGNORE_CASE)
    private val PROCESS_LINE = Regex(
        "^\\[(ExtractAudio|Merger|VideoConvertor|Fixup[A-Za-z]*|PostProcessor|ffmpeg|EmbedThumbnail|Metadata|SplitChapters|ModifyChapters|MoveFiles|Exec)]|^Destination:|Merging formats|Extracting audio|Converting|Adding metadata|Embedding thumbnail",
        RegexOption.IGNORE_CASE
    )
    private val FETCH_LINE = Regex(
        "^\\[(youtube|youtube:tab|generic|info|vimeo|soundcloud|bandcamp|twitch|tiktok|instagram)]|^Extracting URL|Downloading webpage|Downloading API JSON|Downloading player|Downloading JS|Fetching",
        RegexOption.IGNORE_CASE
    )

    /**
     * Maps a yt-dlp output line to a short, user-facing status phrase.
     * Returns null for noise (JSON, warnings, unrecognized process output) which should be hidden.
     */
    fun statusForLine(raw: String): String? {
        val line = ANSI.replace(raw, "").trim()
        if (line.isEmpty()) return null
        if (DOWNLOAD_PERCENT.containsMatchIn(line)) return STATUS_DOWNLOADING
        if (PROCESS_LINE.containsMatchIn(line)) return STATUS_PROCESSING
        if (DOWNLOAD_PREFIX.containsMatchIn(line)) return STATUS_DOWNLOADING
        if (FETCH_LINE.containsMatchIn(line)) return STATUS_FETCHING
        return null
    }

    /** Turns noisy yt-dlp output into a short status; raw logs/JSON are never exposed to the UI. */
    fun cleanStatusLine(raw: String): String = statusForLine(raw).orEmpty()
}
