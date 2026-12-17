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

/** Pure helpers shared between the service and the UI. */
object AcquireStateHelper {
    private val ANSI = Regex("\\u001B\\[[;\\d]*m")
    private val DOWNLOAD_PERCENT = Regex("\\[download]\\s+(\\d+(?:\\.\\d+)?)%")
    private val DESTINATION_LINE = Regex("\\[(ExtractAudio|Merger|VideoConvertor|Fixup[A-Za-z]*)]|Destination:")

    /** Turns a noisy yt-dlp stdout line into a short, user-readable status. */
    fun cleanStatusLine(raw: String): String {
        val line = ANSI.replace(raw, "").trim()
        if (line.isEmpty()) return ""
        DOWNLOAD_PERCENT.find(line)?.let { return "Downloading ${it.groupValues[1]}%" }
        if (DESTINATION_LINE.containsMatchIn(line)) return "Processing audio…"
        return line.take(120)
    }
}
