package com.example.noma

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface NomaScreen : NavKey {
    @Serializable
    data object Home : NomaScreen

    @Serializable
    data object Search : NomaScreen

    @Serializable
    data object NowPlaying : NomaScreen

    @Serializable
    data object Library : NomaScreen

    @Serializable
    data object Profile : NomaScreen

    @Serializable
    data object Settings : NomaScreen

    @Serializable
    data class Album(val name: String, val deezerAlbumId: Long? = null) : NomaScreen

    @Serializable
    data class Playlist(val playlistId: String) : NomaScreen

    @Serializable
    data class Artist(val name: String, val deezerArtistId: Long? = null) : NomaScreen

    @Serializable
    data class MetadataUtility(val initialSongId: Long? = null) : NomaScreen

    @Serializable
    data class QueueMaker(val startInBuilder: Boolean = false) : NomaScreen

    @Serializable
    data object Equalizer : NomaScreen

    @Serializable
    data class Acquire(
        val deezerTrackId: Long,
        val title: String,
        val artist: String,
        val album: String = "",
        val durationSec: Int = 0,
        val coverUrl: String? = null
    ) : NomaScreen
}
