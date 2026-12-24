package com.example.noma.data.acquire

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.noma.data.EditableTrackTags
import com.example.noma.data.EnrichedTrackMetadata
import com.example.noma.data.MetadataTagRepository
import com.example.noma.data.MusicRepository
import com.example.noma.data.Song
import com.example.noma.data.TagWriteResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * Imports a finished acquisition into NOMA's existing MediaStore-backed library and stamps it
 * with the Deezer metadata the user originally selected.
 */
object LibraryImporter {

    const val PREFS_NAME = "noma_acquisitions_v1"
    private const val KEY_PREFIX = "acquired_"
    const val RELATIVE_SUB_DIR = DownloadDirectory.DEFAULT_RELATIVE_PATH
    private const val MIN_VALID_FILE_BYTES = 1024L
    private const val DURATION_MATCH_TOLERANCE_SEC = 10

    /** Minimal projection of a library track used for duplicate detection (pure Kotlin friendly). */
    data class ExistingTrack(val id: Long, val title: String, val artist: String, val durationMs: Long)

    sealed interface ImportOutcome {
        data class Imported(
            val songId: Long,
            val uri: Uri,
            val displayTitle: String,
            val tagsApplied: Boolean,
            val note: String?,
            val metadataProvider: String? = null,
            val savedTo: String = DownloadDirectory.DEFAULT_RELATIVE_PATH
        ) : ImportOutcome

        data class Duplicate(val existingSongId: Long) : ImportOutcome
        data class InvalidFile(val message: String) : ImportOutcome
        data class Failed(val message: String) : ImportOutcome
    }

    // ── Pure helpers (JVM-tested) ──────────────────────────────────────────────

    internal fun sanitizeFileName(title: String, artist: String, extension: String): String {
        val base = buildString {
            if (artist.isNotBlank()) {
                append(artist.trim())
                append(" - ")
            }
            append(title.trim())
        }
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.', ' ')
            .take(120)
            .ifBlank { "track" }
        return "$base.$extension"
    }

    internal fun mimeTypeForExtension(extension: String): String = when (extension.lowercase()) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "opus" -> "audio/ogg"
        "ogg" -> "audio/ogg"
        "oga" -> "audio/ogg"
        "webm" -> "audio/webm"
        "weba" -> "audio/webm"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "mka" -> "audio/x-matroska"
        else -> "audio/mpeg"
    }

    internal fun isValidAudioFile(file: File?): Boolean =
        file != null && file.isFile && file.length() >= MIN_VALID_FILE_BYTES

    /** Final tag values written into an acquired file. */
    internal data class AcquireTagMetadata(
        val title: String,
        val artist: String,
        val album: String,
        val albumArtist: String,
        val date: String,
        val genre: String,
        val trackNumber: String
    )

    /**
     * Uses verified online metadata when available and falls back to the Deezer track
     * metadata for any field the provider did not supply.
     */
    internal fun mergeAcquireMetadata(
        target: AcquireTarget,
        enrichment: EnrichedTrackMetadata?
    ): AcquireTagMetadata {
        val title = enrichment?.title?.trim().orEmpty().ifBlank { target.title }
        val artist = enrichment?.artist?.trim().orEmpty().ifBlank { target.artist }
        val album = enrichment?.album?.trim().orEmpty().ifBlank { target.album }
        return AcquireTagMetadata(
            title = title,
            artist = artist,
            album = album,
            albumArtist = enrichment?.albumArtist?.trim().orEmpty().ifBlank { artist },
            date = enrichment?.releaseDate?.trim().orEmpty(),
            genre = enrichment?.genre?.trim().orEmpty(),
            trackNumber = enrichment?.trackNumber?.trim().orEmpty()
        )
    }

    private val COVER_SIZE_SEGMENT = Regex("/(\\d{2,4})x(\\d{2,4})(?=[-.])")

    /** Upgrades small Deezer CDN cover variants (e.g. 250x250) to a sharp 1000x1000 copy. */
    internal fun upgradeCoverUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return COVER_SIZE_SEGMENT.replace(url, "/1000x1000")
    }

    /** Downloads the first available cover, preferring the enriched high-resolution artwork. */
    private suspend fun downloadBestCover(
        enrichmentCoverUrl: String?,
        target: AcquireTarget
    ): ByteArray? {
        val candidates = buildList {
            enrichmentCoverUrl?.trim()?.takeIf { it.startsWith("http") }?.let { add(it) }
            upgradeCoverUrl(target.coverUrl)?.let { add(it) }
            target.coverUrl?.trim()?.takeIf { it.startsWith("http") }?.let { add(it) }
        }.distinct()
        for (url in candidates) {
            val bytes = runCatching { MetadataTagRepository.downloadCoverBytes(url) }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) return bytes
        }
        return null
    }

    /**
     * Returns the existing library track that already represents [target], if any.
     * An exact provenance hit (previously acquired from the same Deezer track id) wins;
     * otherwise normalized title + artist + compatible duration must line up.
     */
    internal fun findDuplicate(
        existing: List<ExistingTrack>,
        target: AcquireTarget,
        knownAcquiredSongId: Long? = null
    ): ExistingTrack? {
        if (knownAcquiredSongId != null) {
            existing.firstOrNull { it.id == knownAcquiredSongId }?.let { return it }
        }
        val refTitle = TrackMatcher.titleCore(target.title)
        if (refTitle.isEmpty()) return null
        val refArtist = TrackMatcher.normalize(target.artist)
        return existing.firstOrNull { track ->
            val titleTokens = TrackMatcher.titleCore(track.title)
            val titleOk = titleTokens == refTitle || titleTokens.containsAll(refTitle)
            if (!titleOk) return@firstOrNull false
            val artist = TrackMatcher.normalize(track.artist)
            val artistOk = refArtist.isNotEmpty() && (
                artist == refArtist ||
                    artist.contains(refArtist) ||
                    refArtist.contains(artist) ||
                    TrackMatcher.normalize(track.title).contains(refArtist)
                )
            val durationOk = target.durationSec <= 0 || track.durationMs <= 0 ||
                abs(track.durationMs / 1000L - target.durationSec) <= DURATION_MATCH_TOLERANCE_SEC
            artistOk && durationOk
        }
    }

    // ── Provenance (Deezer track id -> imported library song) ─────────────────

    fun getAcquiredSongId(context: Context, deezerTrackId: Long): Long? {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PREFIX + deezerTrackId, null)
            ?: return null
        return runCatching { JSONObject(raw).optLong("songId") }
            .getOrNull()
            ?.takeIf { it > 0L }
    }

    private fun saveProvenance(
        context: Context,
        target: AcquireTarget,
        songId: Long,
        uri: Uri,
        savedTo: String
    ) {
        val payload = JSONObject()
            .put("deezerTrackId", target.deezerTrackId)
            .put("songId", songId)
            .put("uri", uri.toString())
            .put("title", target.title)
            .put("artist", target.artist)
            .put("album", target.album)
            .put("savedTo", savedTo)
            .put("acquiredAt", System.currentTimeMillis())
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PREFIX + target.deezerTrackId, payload.toString())
            .apply()
    }

    /** Looks up the local library for a track that already matches [target]. */
    suspend fun findExistingTrack(context: Context, target: AcquireTarget): Song? {
        val songs = runCatching { MusicRepository(context).getSongs(emptyList()) }.getOrDefault(emptyList())
        val existing = songs.map { ExistingTrack(it.id, it.title, it.artist, it.duration) }
        val duplicate = findDuplicate(existing, target, getAcquiredSongId(context, target.deezerTrackId))
            ?: return null
        return songs.firstOrNull { it.id == duplicate.id }
    }

    // ── Import ────────────────────────────────────────────────────────────────

    /**
     * Copies the staging file into the shared music library (scoped-storage safe), tags it with
     * Deezer metadata + cover art, and returns the new library identity.
     */
    suspend fun importAudio(context: Context, target: AcquireTarget, stagingFile: File): ImportOutcome =
        withContext(Dispatchers.IO) {
            if (!isValidAudioFile(stagingFile)) {
                return@withContext ImportOutcome.InvalidFile("The downloaded audio file is missing or incomplete")
            }
            findExistingTrack(context, target)?.let { return@withContext ImportOutcome.Duplicate(it.id) }

            val extension = stagingFile.extension.lowercase().ifBlank { "m4a" }
            val mimeType = mimeTypeForExtension(extension)
            val fileName = sanitizeFileName(target.title, target.artist, extension)
            val relativeDir = DownloadDirectory.currentRelativePath(context)
            val savedTo = DownloadDirectory.displayPath(relativeDir)

            val written = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                writeWithMediaStore(context, stagingFile, fileName, mimeType, relativeDir)
            } else {
                writeLegacy(context, stagingFile, fileName, mimeType, relativeDir)
            }
            val uri = when (written) {
                is WriteResult.Success -> written.uri
                is WriteResult.Failure -> return@withContext ImportOutcome.Failed(written.message)
            }
            val songId = uri.lastPathSegment?.toLongOrNull() ?: 0L

            // Enrich metadata in order: Apple Music → Deezer → MusicBrainz.
            val enrichment = try {
                MetadataTagRepository.fetchAcquisitionEnrichment(
                    title = target.title,
                    artist = target.artist,
                    album = target.album,
                    durationSec = target.durationSec
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
            // Stamp verified metadata + high-resolution cover art (never the source's metadata).
            val coverBytes = downloadBestCover(enrichment?.coverUrl, target)
            val metadata = mergeAcquireMetadata(target, enrichment)
            val stub = Song(
                id = songId,
                title = metadata.title,
                artist = metadata.artist,
                album = metadata.album,
                duration = target.durationSec * 1000L,
                uri = uri,
                albumArtUri = null,
                codec = null,
                bitrate = null
            )
            val edited = EditableTrackTags(
                title = metadata.title,
                artist = metadata.artist,
                album = metadata.album,
                albumArtist = metadata.albumArtist,
                date = metadata.date,
                genre = metadata.genre,
                trackNumber = metadata.trackNumber,
                embeddedCoverBytes = coverBytes
            )
            val tagResult = runCatching {
                MetadataTagRepository.writeTrackTags(context, stub, edited, coverBytes)
            }.getOrElse { TagWriteResult.Error(it.message ?: "Could not write metadata") }

            val (tagsApplied, note) = when (tagResult) {
                is TagWriteResult.Success -> true to null
                is TagWriteResult.NeedsWritePermission -> false to "Tags skipped: storage write permission was needed"
                is TagWriteResult.Error -> false to "Tags skipped: ${tagResult.message}"
            }

            val resolvedSongId = if (songId > 0L) {
                songId
            } else {
                findExistingTrack(context, target)?.id ?: 0L
            }
            if (resolvedSongId > 0L) {
                saveProvenance(context, target, resolvedSongId, uri, savedTo)
            }
            ImportOutcome.Imported(
                songId = resolvedSongId,
                uri = uri,
                displayTitle = "${target.artist} – ${target.title}",
                tagsApplied = tagsApplied,
                note = note,
                metadataProvider = enrichment?.provider,
                savedTo = savedTo
            )
        }

    private sealed interface WriteResult {
        data class Success(val uri: Uri) : WriteResult
        data class Failure(val message: String) : WriteResult
    }

    private fun writeWithMediaStore(
        context: Context,
        source: File,
        fileName: String,
        mimeType: String,
        relativeDir: String
    ): WriteResult {
        val cr = context.contentResolver
        val savedTo = DownloadDirectory.displayPath(relativeDir)
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativeDir)
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val insertedUri = runCatching { cr.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) }
            .getOrNull() ?: return WriteResult.Failure("Could not create the file in $savedTo")
        return try {
            cr.openOutputStream(insertedUri, "w")?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
                out.flush()
            } ?: throw IllegalStateException("Could not open the library file for writing")
            cr.update(
                insertedUri,
                ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) },
                null,
                null
            )
            WriteResult.Success(insertedUri)
        } catch (e: Exception) {
            runCatching { cr.delete(insertedUri, null, null) }
            WriteResult.Failure(describeWriteFailure(e))
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun writeLegacy(
        context: Context,
        source: File,
        fileName: String,
        mimeType: String,
        relativeDir: String
    ): WriteResult {
        return try {
            val musicRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
            val subDir = relativeDir.removePrefix("Music/").trim('/')
            val targetDir = if (subDir.isEmpty()) musicRoot else File(musicRoot, subDir)
            if (!targetDir.exists() && !targetDir.mkdirs()) {
                return WriteResult.Failure(
                    "Could not create ${DownloadDirectory.displayPath(relativeDir)}"
                )
            }
            val outFile = File(targetDir, fileName)
            FileOutputStream(outFile).use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
                out.flush()
            }
            val scannedUri = withContext(Dispatchers.IO) {
                suspendCancellableCoroutine<Uri?> { cont ->
                    MediaScannerConnection.scanFile(
                        context.applicationContext,
                        arrayOf(outFile.absolutePath),
                        arrayOf(mimeType)
                    ) { _, uri ->
                        if (cont.isActive) cont.resume(uri)
                    }
                }
            }
            val uri = scannedUri ?: Uri.fromFile(outFile)
            WriteResult.Success(uri)
        } catch (sec: SecurityException) {
            WriteResult.Failure("Storage write permission is required on this Android version")
        } catch (e: Exception) {
            WriteResult.Failure(describeWriteFailure(e))
        }
    }

    internal fun describeWriteFailure(e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("ENOSPC", ignoreCase = true) || msg.contains("No space left", ignoreCase = true) ->
                "Not enough storage space to import this track"
            msg.contains("EACCES", ignoreCase = true) || e is SecurityException ->
                "Storage permission denied while importing the track"
            msg.isNotBlank() -> "Import failed: $msg"
            else -> "Import failed"
        }
    }
}
