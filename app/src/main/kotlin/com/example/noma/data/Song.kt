package com.example.noma.data

import android.net.Uri

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,       // milliseconds
    val uri: Uri,             // content:// URI for ExoPlayer
    val albumArtUri: Uri?,    // content://media/external/audio/albumart/<albumId>
    val codec: String?,       // e.g. "FLAC", "MP3", "AAC"
    val bitrate: Int?,        // kbps
    val genre: String? = null,
    val displayName: String? = null,
    val year: Int? = null,
    val sizeBytes: Long? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val albumArtist: String? = null,
)

/** Display title with parenthesized/bracketed "(feat. ...)" / "[ft. ...]" clauses hidden. */
val Song.displayTitle: String
    get() = stripFeaturedFromTitle(title)

/** Returns a human-readable duration string, e.g. "3:45". */
fun Song.formattedDuration(): String {
    val totalSeconds = duration / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

/**
 * Sorts tracks within an album in canonical release order:
 * disc number -> track number -> alphabetical title fallback for untagged tracks.
 */
fun List<Song>.sortedByAlbumTrackOrder(): List<Song> = sortedWith(
    compareBy<Song>(
        { if (it.trackNumber != null) (it.discNumber ?: 1) else Int.MAX_VALUE },
        { it.trackNumber ?: Int.MAX_VALUE },
        { it.title.lowercase() }
    )
)
