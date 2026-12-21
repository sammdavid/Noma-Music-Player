package com.example.noma.ui.collection

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ShuffleOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.noma.NomaScreen
import com.example.noma.data.DeezerAlbumDetail
import com.example.noma.data.DeezerDiscoveryRepository
import com.example.noma.data.MediaSource
import com.example.noma.ui.acquire.toAcquireScreen
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.data.extractReleaseYear
import com.example.noma.data.formattedDuration
import com.example.noma.data.resolveAlbumArtistName
import com.example.noma.data.sortedByAlbumTrackOrder
import com.example.noma.player.PlayerViewModel
import com.example.noma.player.RecentlyPlayedType
import com.example.noma.ui.components.AnimatedEqualizerBars
import com.example.noma.ui.components.CollectionAmbientBackdrop
import com.example.noma.ui.components.CollectionAmbientCardBorder
import com.example.noma.ui.components.CollectionAmbientCardFill
import com.example.noma.ui.components.CollectionAmbientDivider
import com.example.noma.ui.components.CollectionAmbientMuted
import com.example.noma.ui.components.CollectionAmbientOnSurface
import com.example.noma.ui.components.CollectionAmbientOnSurfaceVariant
import com.example.noma.ui.components.CollectionAmbientSolidButton
import com.example.noma.ui.components.CollectionMiniPlayer
import com.example.noma.ui.components.CollectionTopBar
import com.example.noma.ui.components.OnlinePreviewTrackRow
import com.example.noma.ui.components.TrackArtwork
import com.example.noma.ui.components.TrackOptionsBottomSheet
import com.example.noma.ui.components.nomaLightShadow
import com.example.noma.ui.components.rememberCollectionCollapseFraction
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutline
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.currentNomaThemeMode

private val HorizontalMargin = 20.dp
private val SecondaryPillBackground: Color get() = NomaCardSurface
private val SecondaryPillBorder: Color
    get() = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
        Color.Black.copy(alpha = 0.08f)
    } else {
        NomaOutlineVariant.copy(alpha = 0.35f)
    }

@Composable
fun AlbumScreen(
    albumName: String,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    playerViewModel: PlayerViewModel? = null,
    onNavigate: (NomaScreen) -> Unit = {},
    source: MediaSource = MediaSource.LOCAL,
    deezerAlbumId: Long? = null
) {
    val isOnline = source == MediaSource.DEEZER && deezerAlbumId != null
    val allSongs by playerViewModel?.songs?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val userPlaylists by playerViewModel?.userPlaylists?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val favoriteSongIds by playerViewModel?.favoriteSongIds?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val currentSong by playerViewModel?.currentSong?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }
    val isPlaying by playerViewModel?.isPlaying?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val isMiniPlayerDismissed by playerViewModel?.isMiniPlayerDismissed?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val isShuffleEnabled by playerViewModel?.isShuffleEnabled?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val repeatMode by playerViewModel?.repeatMode?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(Player.REPEAT_MODE_OFF) }
    val audioOutput by playerViewModel?.audioOutput?.collectAsStateWithLifecycle() ?: remember { mutableStateOf("Phone Speaker") }
    val previewTrackId by playerViewModel?.previewTrackId?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }
    val previewProgress by playerViewModel?.previewProgress?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(0f) }
    val isPreviewBuffering by playerViewModel?.isPreviewBuffering?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var selectedTrackForOptions by remember { mutableStateOf<Song?>(null) }

    // ── Online Deezer Album Detail (in-memory cached by album.id) ────────────
    var deezerAlbum by remember(deezerAlbumId) {
        mutableStateOf<DeezerAlbumDetail?>(
            if (isOnline && deezerAlbumId != null) DeezerDiscoveryRepository.getCachedAlbumDetail(deezerAlbumId) else null
        )
    }
    var isLoadingOnline by remember(deezerAlbumId) {
        mutableStateOf(isOnline && deezerAlbum == null)
    }
    LaunchedEffect(isOnline, deezerAlbumId) {
        val albumId = deezerAlbumId
        if (!isOnline || albumId == null) return@LaunchedEffect
        val cached = DeezerDiscoveryRepository.getCachedAlbumDetail(albumId)
        if (cached != null) {
            deezerAlbum = cached
            isLoadingOnline = false
        } else {
            isLoadingOnline = true
            deezerAlbum = DeezerDiscoveryRepository.getAlbumDetail(albumId)
            isLoadingOnline = false
        }
    }
    DisposableEffect(isOnline) {
        onDispose {
            if (isOnline) {
                playerViewModel?.stopPreview()
            }
        }
    }

    val albumSongs = remember(allSongs, albumName, isOnline) {
        if (isOnline) emptyList() else allSongs.filter { it.album == albumName }.sortedByAlbumTrackOrder()
    }
    val onlineTracks = deezerAlbum?.tracks.orEmpty()
    val artworkUri = remember(albumSongs, isOnline) {
        if (isOnline) null else albumSongs.firstNotNullOfOrNull { it.albumArtUri }
    }
    val displayTitle = if (isOnline) (deezerAlbum?.title ?: albumName) else albumName
    val artistName = remember(albumSongs, deezerAlbum, isOnline) {
        if (isOnline) {
            deezerAlbum?.artistName ?: ""
        } else {
            resolveAlbumArtistName(albumSongs)
        }
    }
    val totalMinutes = remember(albumSongs, deezerAlbum, isOnline) {
        if (isOnline) {
            ((deezerAlbum?.durationSec ?: 0) / 60).toLong()
        } else {
            albumSongs.sumOf { it.duration } / 60_000L
        }
    }
    val durationLabel = remember(totalMinutes) {
        if (totalMinutes >= 60L) {
            val h = totalMinutes / 60L
            val m = totalMinutes % 60L
            if (m == 0L) "$h hr" else "$h hr $m min"
        } else if (totalMinutes > 0L) {
            "$totalMinutes min"
        } else {
            ""
        }
    }
    val isAlbumActive = !isOnline && currentSong != null && albumSongs.any { it.id == currentSong?.id }
    val isAlbumPlaying = isAlbumActive && isPlaying

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val topBarCollapse by rememberCollectionCollapseFraction(listState)

    Box(modifier = Modifier.fillMaxSize()) {
        // Continuous full-screen subtle blurred-artwork ambient backdrop (matching NowPlayingScreen)
        CollectionAmbientBackdrop(artworkModel = deezerAlbum?.coverBigUrl ?: artworkUri)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = navBarBottom + if (currentSong != null) 88.dp else 32.dp)
        ) {
            // Full-bleed 1:1 cover dissolving seamlessly into the continuous ambient backdrop
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.00f to Color.Black,
                                        0.50f to Color.Black,
                                        0.76f to Color.Black.copy(alpha = 0.45f),
                                        0.92f to Color.Black.copy(alpha = 0.10f),
                                        1.00f to Color.Transparent
                                    )
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                ) {
                    TrackArtwork(
                        artworkUri = artworkUri,
                        remoteImageUrl = deezerAlbum?.coverBigUrl,
                        contentDescription = displayTitle,
                        iconSize = 64.dp,
                        showLightFrame = false,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Title, metadata and actions floating seamlessly over the continuous ambient backdrop
            item(key = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HorizontalMargin)
                ) {
                    Text(
                        text = if (isOnline) "${deezerAlbum?.recordType ?: "Album"} · Deezer" else "Album",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CollectionAmbientOnSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = displayTitle.ifBlank { "Unknown Album" },
                        fontSize = 26.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Bold,
                        color = CollectionAmbientOnSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (artistName.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        val onlineArtistId = deezerAlbum?.artistId
                        Text(
                            text = artistName,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFDCDDE2),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (isOnline && onlineArtistId != null) {
                                Modifier.clickable {
                                    onNavigate(NomaScreen.Artist(artistName, deezerArtistId = onlineArtistId))
                                }
                            } else {
                                Modifier
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val trackCount = if (isOnline) onlineTracks.size else albumSongs.size
                    val metaSummary = buildList {
                        if (trackCount > 0) {
                            add("$trackCount ${if (trackCount == 1) "track" else "tracks"}")
                        }
                        if (durationLabel.isNotBlank()) {
                            add(durationLabel)
                        }
                        if (isOnline && !deezerAlbum?.releaseDate.isNullOrBlank()) {
                            extractReleaseYear(deezerAlbum?.releaseDate)?.let { add(it) }
                        }
                    }.joinToString("  ·  ")
                    if (metaSummary.isNotBlank()) {
                        Text(
                            text = metaSummary,
                            fontSize = 12.sp,
                            color = CollectionAmbientOnSurfaceVariant
                        )
                    }

                    if (!isOnline) {
                        Spacer(modifier = Modifier.height(20.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Play / Pause (crisp white pill)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .clickable(enabled = albumSongs.isNotEmpty()) {
                                        if (isAlbumActive) {
                                            playerViewModel?.togglePlayPause()
                                        } else {
                                            playerViewModel?.playQueue(
                                                albumSongs,
                                                0,
                                                RecentlyPlayedType.ALBUM,
                                                albumName,
                                                enableShuffle = false
                                            )
                                        }
                                    },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isAlbumPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color(0xFF111113),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isAlbumPlaying) "Pause" else "Play",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF111113)
                                )
                            }

                            // Shuffle (solid dark charcoal pill)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .background(CollectionAmbientSolidButton)
                                    .clickable(enabled = albumSongs.isNotEmpty()) {
                                        playerViewModel?.playQueue(
                                            albumSongs.shuffled(),
                                            0,
                                            RecentlyPlayedType.ALBUM,
                                            albumName,
                                            enableShuffle = false
                                        )
                                    },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shuffle,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Shuffle",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                }
            }

            if (isOnline) {
                if (isLoadingOnline) {
                    item(key = "online_album_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = NomaOnSurface,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = onlineTracks,
                        key = { idx, t -> "online_album_track_${t.id}_$idx" }
                    ) { index, track ->
                        val isPreviewing = previewTrackId == track.id
                        val isNextPreviewing = index < onlineTracks.lastIndex && previewTrackId == onlineTracks[index + 1].id
                        OnlinePreviewTrackRow(
                            track = track,
                            isPreviewing = isPreviewing,
                            previewProgress = if (isPreviewing) previewProgress else 0f,
                            isBuffering = isPreviewing && isPreviewBuffering,
                            showDivider = index < onlineTracks.lastIndex && !isPreviewing && !isNextPreviewing,
                            leadingIndex = index + 1,
                            showArtwork = false,
                            showAlbumInSubtitle = false,
                            horizontalMargin = HorizontalMargin,
                            onTogglePreview = { playerViewModel?.togglePreview(track) },
                            onAcquire = { onNavigate(track.toAcquireScreen()) }
                        )
                    }
                }
            } else {
                // Local track list
                itemsIndexed(albumSongs, key = { _, s -> "album_track_${s.id}" }) { index, song ->
                    val isCurrent = currentSong?.id == song.id
                    val isNextCurrent = index < albumSongs.lastIndex && currentSong?.id == albumSongs[index + 1].id
                    AlbumTrackRow(
                        index = index,
                        song = song,
                        isCurrent = isCurrent,
                        isPlaying = isPlaying,
                        showDivider = index < albumSongs.lastIndex && !isCurrent && !isNextCurrent,
                        onClick = {
                            if (isCurrent) {
                                onOpenNowPlaying()
                            } else {
                                playerViewModel?.playQueue(albumSongs, index, RecentlyPlayedType.ALBUM, albumName)
                            }
                        },
                        onMoreClick = {
                            selectedTrackForOptions = song
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            selectedTrackForOptions = song
                        }
                    )
                }
            }
        }

        // Floating back pill (no collapsed scroll header bar)
        CollectionTopBar(
            title = displayTitle.ifBlank { "Unknown Album" },
            collapseFraction = topBarCollapse,
            onBack = onBack,
            alwaysDark = true,
            showCollapsedHeader = false,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Bottom floating media player when a track is loaded/playing (dark smoked glass over ambient)
        CollectionMiniPlayer(
            currentSong = currentSong,
            isPlaying = isPlaying,
            audioOutput = audioOutput,
            onTogglePlayPause = { playerViewModel?.togglePlayPause() },
            onSkipNext = { playerViewModel?.skipNext() },
            onOpenNowPlaying = onOpenNowPlaying,
            visible = currentSong != null && !isMiniPlayerDismissed,
            forceDarkStyle = true,
            onDismiss = { playerViewModel?.dismissMiniPlayer() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = navBarBottom + 12.dp)
        )

        selectedTrackForOptions?.let { targetSong ->
            val isTargetFavorite = targetSong.id in favoriteSongIds
            TrackOptionsBottomSheet(
                song = targetSong,
                userPlaylists = userPlaylists,
                canRemoveFromPlaylist = false,
                isFavorite = isTargetFavorite,
                onDismiss = { selectedTrackForOptions = null },
                onToggleFavorite = {
                    playerViewModel?.toggleFavorite(targetSong.id)
                    Toast.makeText(
                        context,
                        if (isTargetFavorite) "Removed from Favorites" else "Added to Favorites",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onPlayNext = {
                    playerViewModel?.playNext(targetSong)
                    Toast.makeText(context, "Playing next: ${targetSong.displayTitle}", Toast.LENGTH_SHORT).show()
                },
                onAddToQueue = {
                    playerViewModel?.addToQueue(targetSong)
                    Toast.makeText(context, "Added to queue: ${targetSong.displayTitle}", Toast.LENGTH_SHORT).show()
                },
                onAddToPlaylist = { targetPl ->
                    val updatedIds = (targetPl.songIds + targetSong.id).distinct()
                    playerViewModel?.updatePlaylistSongs(targetPl.id, updatedIds)
                    Toast.makeText(context, "Added to \"${targetPl.name}\"", Toast.LENGTH_SHORT).show()
                },
                onGoToAlbum = { targetAlbum ->
                    if (targetAlbum != albumName) {
                        onNavigate(NomaScreen.Album(targetAlbum))
                    }
                },
                onGoToArtist = { artist ->
                    onNavigate(NomaScreen.Artist(artist))
                },
                onOpenMetadataEditor = {
                    onNavigate(NomaScreen.MetadataUtility(initialSongId = targetSong.id))
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumTrackRow(
    index: Int,
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isCurrent) {
                        Modifier.background(CollectionAmbientCardFill)
                    } else {
                        Modifier
                    }
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .padding(start = HorizontalMargin, end = 14.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.width(30.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (isCurrent) {
                    AnimatedEqualizerBars(isPlaying = isPlaying, color = Color.White)
                } else {
                    Text(
                        text = "${song.trackNumber ?: (index + 1)}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = CollectionAmbientMuted
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.displayTitle,
                    fontSize = 14.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    color = CollectionAmbientOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.artist,
                    fontSize = 12.sp,
                    color = CollectionAmbientOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMoreClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Track options",
                    tint = CollectionAmbientOnSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HorizontalMargin)
                    .height(0.6.dp)
                    .background(CollectionAmbientDivider)
            )
        }
    }
}
