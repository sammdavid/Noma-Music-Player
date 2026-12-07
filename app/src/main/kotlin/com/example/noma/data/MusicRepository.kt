package com.example.noma.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Represents a user-selected directory scope for the music library.
 * - [volume]: "primary" for internal shared storage, or the storage volume UUID (e.g. "1234-5678") for SD cards.
 * - [relativePath]: normalized relative path ending with "/" (e.g. "Music/FLAC/"), or "" for the volume root.
 */
data class MusicFolderFilter(
    val volume: String,
    val relativePath: String,
    val displayName: String
) {
    val key: String get() = "${volume.lowercase()}:${relativePath.lowercase()}"

    companion object {
        fun normalizeRelativePath(raw: String): String {
            val cleaned = raw.replace('\\', '/').trim().trim('/')
            return if (cleaned.isEmpty()) "" else "$cleaned/"
        }

        fun formatDisplayName(volume: String, relativePath: String): String {
            val cleanPath = relativePath.trim('/')
            val isPrimary = volume.equals("primary", ignoreCase = true) ||
                volume.equals("external_primary", ignoreCase = true)
            return when {
                isPrimary && cleanPath.isEmpty() -> "Internal Storage"
                isPrimary -> cleanPath
                cleanPath.isEmpty() -> "SD Card ($volume)"
                else -> "SD Card · $cleanPath"
            }
        }

        /** Parses an Android SAF OpenDocumentTree URI into a [MusicFolderFilter]. */
        fun fromTreeUri(treeUri: Uri): MusicFolderFilter? {
            val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                ?: return null
            val colonIdx = docId.indexOf(':')
            if (colonIdx < 0) return null
            val rawVol = docId.substring(0, colonIdx).trim().ifEmpty { "primary" }
            val volume = if (rawVol.equals("home", ignoreCase = true)) "primary" else rawVol
            val rawPath = docId.substring(colonIdx + 1)
            val fullPath = if (rawVol.equals("home", ignoreCase = true)) {
                "Documents/${rawPath.trimStart('/')}"
            } else {
                rawPath
            }
            val relPath = normalizeRelativePath(fullPath)
            return MusicFolderFilter(
                volume = volume,
                relativePath = relPath,
                displayName = formatDisplayName(volume, relPath)
            )
        }
    }
}

data class DetectedAudioFolder(
    val folder: MusicFolderFilter,
    val trackCount: Int
)

class MusicRepository(private val context: Context) {

    suspend fun getSongs(allowedFolders: List<MusicFolderFilter> = emptyList()): List<Song> =
        withContext(Dispatchers.IO) {
            val songs = mutableListOf<Song>()

            val collection: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

            val projection = buildList {
                add(MediaStore.Audio.Media._ID)
                add(MediaStore.Audio.Media.TITLE)
                add(MediaStore.Audio.Media.ARTIST)
                add(MediaStore.Audio.Media.ALBUM)
                add(MediaStore.Audio.Media.ALBUM_ID)
                add(MediaStore.Audio.Media.DURATION)
                add(MediaStore.Audio.Media.MIME_TYPE)
                add(MediaStore.Audio.Media.DISPLAY_NAME)
                add(MediaStore.Audio.Media.YEAR)
                add(MediaStore.Audio.Media.SIZE)
                add(MediaStore.Audio.Media.TRACK)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Audio.Media.RELATIVE_PATH)
                    add(MediaStore.Audio.Media.VOLUME_NAME)
                } else {
                    @Suppress("DEPRECATION")
                    add(MediaStore.Audio.Media.DATA)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    add(MediaStore.Audio.Media.BITRATE)
                    add(MediaStore.Audio.Media.GENRE)
                    add(MediaStore.Audio.Media.ALBUM_ARTIST)
                }
            }.toTypedArray()

            val selection =
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 0"
            val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

            try {
                context.contentResolver.query(
                    collection, projection, selection, null, sortOrder
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                    val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                    val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                    val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
                    val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                    val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
                    val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                    } else -1
                    val volNameCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Audio.Media.VOLUME_NAME)
                    } else -1
                    @Suppress("DEPRECATION")
                    val dataCol = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                    } else -1
                    val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
                    } else -1
                    val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                    } else -1
                    val albumArtistCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
                    } else -1

                    while (cursor.moveToNext()) {
                        if (allowedFolders.isNotEmpty()) {
                            val (songVol, songRelPath) = extractLocation(cursor, volNameCol, relPathCol, dataCol)
                            if (!matchesAnyFolder(songVol, songRelPath, allowedFolders)) {
                                continue
                            }
                        }

                        val id = cursor.getLong(idCol)
                        val albumId = cursor.getLong(albumIdCol)
                        val mime = cursor.getString(mimeCol)

                        // Convert bps → kbps; available from API 30+
                        val bitrate = if (bitrateCol >= 0 && !cursor.isNull(bitrateCol)) {
                            cursor.getInt(bitrateCol).takeIf { it > 0 }?.div(1000)
                        } else null
                        val genre = if (genreCol >= 0 && !cursor.isNull(genreCol)) {
                            cursor.getString(genreCol)?.trim()?.takeIf { it.isNotEmpty() }
                        } else null
                        val albumArtist = if (albumArtistCol >= 0 && !cursor.isNull(albumArtistCol)) {
                            cursor.getString(albumArtistCol)?.trim()?.takeIf { it.isNotEmpty() }
                        } else null
                        val displayName = if (displayNameCol >= 0 && !cursor.isNull(displayNameCol)) {
                            cursor.getString(displayNameCol)?.trim()?.takeIf { it.isNotEmpty() }
                        } else null
                        val year = if (yearCol >= 0 && !cursor.isNull(yearCol)) {
                            cursor.getInt(yearCol).takeIf { it in 1900..2100 }
                        } else null
                        val sizeBytes = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) {
                            cursor.getLong(sizeCol).takeIf { it > 0L }
                        } else null
                        val rawTrack = if (trackCol >= 0 && !cursor.isNull(trackCol)) {
                            cursor.getInt(trackCol).takeIf { it > 0 }
                        } else null
                        val discNumber = rawTrack?.let { raw ->
                            if (raw >= 1000) (raw / 1000).takeIf { it > 0 } else null
                        }
                        val trackNumber = rawTrack?.let { raw ->
                            val normalized = if (raw >= 1000) raw % 1000 else raw
                            normalized.takeIf { it > 0 }
                        }

                        val contentUri = ContentUris.withAppendedId(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id
                        )
                        val albumArtUri: Uri = ContentUris.withAppendedId(
                            ALBUM_ART_BASE_URI, albumId
                        )

                        songs.add(
                            Song(
                                id = id,
                                title = cursor.getString(titleCol) ?: "Unknown Title",
                                artist = cursor.getString(artistCol) ?: "Unknown Artist",
                                album = cursor.getString(albumCol) ?: "Unknown Album",
                                duration = cursor.getLong(durationCol),
                                uri = contentUri,
                                albumArtUri = albumArtUri,
                                codec = mimeToCodec(mime),
                                bitrate = bitrate,
                                genre = genre,
                                displayName = displayName,
                                year = year,
                                sizeBytes = sizeBytes,
                                trackNumber = trackNumber,
                                discNumber = discNumber,
                                albumArtist = albumArtist,
                            )
                        )
                    }
                }
            } catch (_: SecurityException) {
                return@withContext emptyList()
            }
            songs
        }

    /**
     * Scans MediaStore to list every folder on the device that currently contains music files,
     * along with the track count inside each folder (sorted by count descending).
     */
    suspend fun getDetectedAudioFolders(): List<DetectedAudioFolder> = withContext(Dispatchers.IO) {
        val collection: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(
                MediaStore.Audio.Media.RELATIVE_PATH,
                MediaStore.Audio.Media.VOLUME_NAME
            )
        } else {
            @Suppress("DEPRECATION")
            arrayOf(MediaStore.Audio.Media.DATA)
        }

        val selection =
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 0"

        val counts = LinkedHashMap<String, Pair<MusicFolderFilter, Int>>()

        try {
            context.contentResolver.query(
                collection, projection, selection, null, null
            )?.use { cursor ->
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                val volNameCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.VOLUME_NAME)
                } else -1
                @Suppress("DEPRECATION")
                val dataCol = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                } else -1

                while (cursor.moveToNext()) {
                    val (vol, relPath) = extractLocation(cursor, volNameCol, relPathCol, dataCol)
                    val filter = MusicFolderFilter(
                        volume = vol,
                        relativePath = relPath,
                        displayName = MusicFolderFilter.formatDisplayName(vol, relPath)
                    )
                    val existing = counts[filter.key]
                    if (existing == null) {
                        counts[filter.key] = filter to 1
                    } else {
                        counts[filter.key] = existing.first to (existing.second + 1)
                    }
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }

        counts.values
            .map { (folder, count) -> DetectedAudioFolder(folder, count) }
            .sortedWith(compareByDescending<DetectedAudioFolder> { it.trackCount }.thenBy { it.folder.displayName.lowercase() })
    }

    private fun extractLocation(
        cursor: android.database.Cursor,
        volNameCol: Int,
        relPathCol: Int,
        dataCol: Int
    ): Pair<String, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rawVol = if (volNameCol >= 0 && !cursor.isNull(volNameCol)) {
                cursor.getString(volNameCol).orEmpty()
            } else "external_primary"
            val normVol = if (rawVol.isBlank() || rawVol.equals("external_primary", ignoreCase = true)) {
                "primary"
            } else rawVol
            val rawRel = if (relPathCol >= 0 && !cursor.isNull(relPathCol)) {
                cursor.getString(relPathCol).orEmpty()
            } else ""
            return normVol to MusicFolderFilter.normalizeRelativePath(rawRel)
        } else {
            val fullPath = if (dataCol >= 0 && !cursor.isNull(dataCol)) {
                cursor.getString(dataCol).orEmpty()
            } else ""
            val parent = File(fullPath).parent.orEmpty().replace('\\', '/')
            // Parse /storage/emulated/0/... or /storage/<vol>/...
            return when {
                parent.startsWith("/storage/emulated/0", ignoreCase = true) -> {
                    val rel = parent.removePrefix("/storage/emulated/0").trimStart('/')
                    "primary" to MusicFolderFilter.normalizeRelativePath(rel)
                }
                parent.startsWith("/storage/", ignoreCase = true) -> {
                    val rest = parent.removePrefix("/storage/")
                    val vol = rest.substringBefore('/').ifEmpty { "primary" }
                    val rel = rest.substringAfter('/', "")
                    vol to MusicFolderFilter.normalizeRelativePath(rel)
                }
                else -> "primary" to MusicFolderFilter.normalizeRelativePath(parent)
            }
        }
    }

    private fun matchesAnyFolder(
        songVolume: String,
        songRelPath: String,
        allowedFolders: List<MusicFolderFilter>
    ): Boolean {
        return allowedFolders.any { folder ->
            val volMatches = folder.volume.equals(songVolume, ignoreCase = true) ||
                (folder.volume.equals("primary", ignoreCase = true) && songVolume.equals("external_primary", ignoreCase = true))
            if (!volMatches) return@any false
            if (folder.relativePath.isEmpty()) true
            else songRelPath.startsWith(folder.relativePath, ignoreCase = true)
        }
    }

    private fun mimeToCodec(mime: String?): String? = when (mime?.lowercase()) {
        "audio/flac"                            -> "FLAC"
        "audio/mpeg"                            -> "MP3"
        "audio/mp4", "audio/aac",
        "audio/x-aac", "audio/mp4a-latm"       -> "AAC"
        "audio/ogg", "audio/vorbis",
        "audio/x-vorbis"                        -> "OGG"
        "audio/opus", "audio/x-opus"            -> "OPUS"
        "audio/x-wav", "audio/wav",
        "audio/vnd.wave"                        -> "WAV"
        "audio/alac", "audio/x-m4a"            -> "ALAC"
        "audio/dsd", "audio/x-dsd"             -> "DSD"
        else -> mime?.substringAfterLast("/")?.uppercase()
    }

    private companion object {
        val ALBUM_ART_BASE_URI: Uri = Uri.parse("content://media/external/audio/albumart")
    }
}
