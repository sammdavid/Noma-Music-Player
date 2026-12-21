package com.example.noma.ui.collection

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ShuffleOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.noma.NomaScreen
import com.example.noma.data.DiscoveryRepository
import com.example.noma.data.RecommendedTrack
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.data.formattedDuration
import com.example.noma.player.PlayerViewModel
import com.example.noma.player.RecentlyPlayedType
import com.example.noma.ui.acquire.toAcquireScreen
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
import com.example.noma.ui.components.TrackArtwork
import com.example.noma.ui.components.TrackOptionsBottomSheet
import com.example.noma.ui.components.nomaLightShadow
import com.example.noma.ui.components.rememberCollectionCollapseFraction
import com.example.noma.ui.components.rememberHomeCardStyle
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutline
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.currentNomaThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

private val PlaylistHorizontalMargin = 20.dp
private val PlaylistPillBackground: Color get() = NomaCardSurface
private val PlaylistPillBorder: Color
    get() = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
        Color.Black.copy(alpha = 0.08f)
    } else {
        NomaOutlineVariant.copy(alpha = 0.35f)
    }
private val DestructiveRed = Color(0xFFE53935)

@Composable
fun PlaylistScreen(
    playlistId: String,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    playerViewModel: PlayerViewModel? = null,
    onNavigate: (NomaScreen) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val allSongs by playerViewModel?.songs?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val savedRecentlyPlayed by playerViewModel?.recentlyPlayed?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val userPlaylists by playerViewModel?.userPlaylists?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val favoriteSongIds by playerViewModel?.favoriteSongIds?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val currentSong by playerViewModel?.currentSong?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }
    val isPlaying by playerViewModel?.isPlaying?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val isMiniPlayerDismissed by playerViewModel?.isMiniPlayerDismissed?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val isShuffleEnabled by playerViewModel?.isShuffleEnabled?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val repeatMode by playerViewModel?.repeatMode?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(Player.REPEAT_MODE_OFF) }
    val audioOutput by playerViewModel?.audioOutput?.collectAsStateWithLifecycle() ?: remember { mutableStateOf("Phone Speaker") }
    val previewTrackId by playerViewModel?.previewTrackId?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }

    val userPlaylist = remember(userPlaylists, playlistId) {
        userPlaylists.firstOrNull { it.id == playlistId }
    }
    val isEditable = userPlaylist != null

    val playlistTitle = remember(userPlaylist, playlistId) {
        userPlaylist?.name ?: when (playlistId) {
            "smart_favorites" -> "Favorites"
            "smart_recent" -> "Recently Played"
            "smart_lossless" -> "Lossless Hi-Fi"
            "smart_all" -> "All Tracks"
            "smart_evening" -> "Evening Rotation"
            else -> "Playlist"
        }
    }

    val playlistSongs = remember(allSongs, savedRecentlyPlayed, favoriteSongIds, userPlaylist, playlistId) {
        val byId = allSongs.associateBy { it.id }
        if (userPlaylist != null) {
            userPlaylist.songIds.mapNotNull { byId[it] }
        } else {
            when (playlistId) {
                "smart_favorites" -> favoriteSongIds.mapNotNull { byId[it] }
                "smart_recent" -> savedRecentlyPlayed.map { it.song }.distinctBy { it.id }
                "smart_lossless" -> allSongs.filter { it.codec in setOf("FLAC", "WAV", "ALAC", "DSD") }
                "smart_all" -> allSongs
                "smart_evening" -> allSongs.take(12)
                else -> emptyList()
            }
        }
    }

    val coverArtworkUri: Uri? = remember(userPlaylist?.coverUri, playlistSongs) {
        userPlaylist?.coverUri?.let { Uri.parse(it) }
            ?: playlistSongs.firstNotNullOfOrNull { it.albumArtUri }
    }

    val totalMinutes = remember(playlistSongs) { playlistSongs.sumOf { it.duration } / 60_000L }
    val durationLabel = remember(totalMinutes) {
        if (totalMinutes >= 60L) {
            val h = totalMinutes / 60L
            val m = totalMinutes % 60L
            if (m == 0L) "$h hr" else "$h hr $m min"
        } else {
            "$totalMinutes min"
        }
    }
    val isPlaylistActive = currentSong != null && playlistSongs.any { it.id == currentSong?.id }
    val isPlaylistPlaying = isPlaylistActive && isPlaying

    var showOptionsMenu by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showAddTracksCard by remember { mutableStateOf(false) }
    var addTracksQuery by remember { mutableStateOf("") }
    val pickedTrackIds = remember { mutableStateListOf<Long>() }
    var longPressedSong by remember { mutableStateOf<Song?>(null) }

    // Discovery recommendations ("You might like these" via ListenBrainz + Deezer)
    var recommendations by remember(playlistId) {
        mutableStateOf(DiscoveryRepository.getCached(playlistId) ?: emptyList())
    }
    var isLoadingRecs by remember(playlistId) { mutableStateOf(false) }
    var recRefreshTick by remember(playlistId) { mutableIntStateOf(0) }

    LaunchedEffect(playlistId, playlistSongs.size, recRefreshTick) {
        if (playlistSongs.isEmpty()) return@LaunchedEffect
        val force = recRefreshTick > 0
        if (!force && recommendations.isNotEmpty()) return@LaunchedEffect
        isLoadingRecs = true
        recommendations = DiscoveryRepository.getRecommendations(
            playlistKey = playlistId,
            playlistSongs = playlistSongs,
            allOwnedSongs = allSongs,
            forceRefresh = force
        )
        isLoadingRecs = false
    }

    DisposableEffect(Unit) {
        onDispose {
            playerViewModel?.stopPreview()
        }
    }

    val exportM3u8Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        if (uri != null) {
            playerViewModel?.exportM3u8Playlist(uri, playlistSongs) { success ->
                Toast.makeText(
                    context,
                    if (success) "Exported \"$playlistTitle\" (.m3u8)" else "Could not export playlist",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val topBarCollapse by rememberCollectionCollapseFraction(listState)

    Box(modifier = Modifier.fillMaxSize()) {
        // Continuous full-screen subtle blurred-artwork ambient backdrop (matching NowPlayingScreen)
        CollectionAmbientBackdrop(artworkModel = coverArtworkUri)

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
                        artworkUri = coverArtworkUri,
                        contentDescription = playlistTitle,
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
                        .padding(horizontal = PlaylistHorizontalMargin)
                ) {
                    Text(
                        text = if (isEditable) "Playlist" else "Smart Playlist",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CollectionAmbientOnSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = playlistTitle,
                        fontSize = 26.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Bold,
                        color = CollectionAmbientOnSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${playlistSongs.size} ${if (playlistSongs.size == 1) "track" else "tracks"}  ·  $durationLabel",
                        fontSize = 12.sp,
                        color = CollectionAmbientOnSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // Play & Shuffle pills matching AlbumScreen
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Play / Pause
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable(enabled = playlistSongs.isNotEmpty()) {
                                    if (isPlaylistActive) {
                                        playerViewModel?.togglePlayPause()
                                    } else {
                                        playerViewModel?.playQueue(
                                            playlistSongs,
                                            0,
                                            RecentlyPlayedType.PLAYLIST,
                                            playlistTitle,
                                            enableShuffle = false
                                        )
                                    }
                                },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isPlaylistPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = Color(0xFF111113),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isPlaylistPlaying) "Pause" else "Play",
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
                                .clickable(enabled = playlistSongs.isNotEmpty()) {
                                    playerViewModel?.playQueue(
                                        playlistSongs.shuffled(),
                                        0,
                                        RecentlyPlayedType.PLAYLIST,
                                        playlistTitle,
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

                    Spacer(modifier = Modifier.height(20.dp))
                }
            }

            // Track list (matching AlbumScreen)
            if (playlistSongs.isEmpty()) {
                item(key = "empty_playlist") {
                    Text(
                        text = "No tracks in this playlist yet",
                        fontSize = 13.sp,
                        color = CollectionAmbientOnSurfaceVariant,
                        modifier = Modifier.padding(horizontal = PlaylistHorizontalMargin, vertical = 16.dp)
                    )
                }
            } else {
                itemsIndexed(
                    items = playlistSongs,
                    key = { index, s -> "pl_track_${s.id}_$index" }
                ) { index, song ->
                    val isCurrent = currentSong?.id == song.id
                    val isNextCurrent = index < playlistSongs.lastIndex && currentSong?.id == playlistSongs[index + 1].id
                    PlaylistTrackRow(
                        index = index,
                        song = song,
                        isCurrent = isCurrent,
                        isPlaying = isPlaying,
                        showDivider = index < playlistSongs.lastIndex && !isCurrent && !isNextCurrent,
                        onClick = {
                            if (isCurrent) {
                                onOpenNowPlaying()
                            } else {
                                playerViewModel?.playQueue(
                                    playlistSongs,
                                    index,
                                    RecentlyPlayedType.PLAYLIST,
                                    playlistTitle
                                )
                            }
                        },
                        onMoreClick = {
                            longPressedSong = song
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            longPressedSong = song
                        }
                    )
                }
            }

            // ── "You might like these" (Unboxed, aligned with tracklist above, consistent across all themes) ─
            if (playlistSongs.isNotEmpty()) {
                item(key = "recs_section") {
                    Spacer(modifier = Modifier.height(28.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PlaylistHorizontalMargin),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "You might like these",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CollectionAmbientOnSurface
                                )
                                Text(
                                    text = "Based on this playlist",
                                    fontSize = 11.5.sp,
                                    color = CollectionAmbientOnSurfaceVariant
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isLoadingRecs) { recRefreshTick++ },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isLoadingRecs) {
                                    CircularProgressIndicator(
                                        color = CollectionAmbientOnSurfaceVariant,
                                        strokeWidth = 1.8.dp,
                                        modifier = Modifier.size(15.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Refresh recommendations",
                                        tint = CollectionAmbientOnSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        when {
                            isLoadingRecs && recommendations.isEmpty() -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = PlaylistHorizontalMargin, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = CollectionAmbientOnSurface,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Finding new tracks...",
                                        fontSize = 12.5.sp,
                                        color = CollectionAmbientOnSurfaceVariant
                                    )
                                }
                            }
                            recommendations.isEmpty() -> {
                                Text(
                                    text = "Connect to the internet to discover new tracks",
                                    fontSize = 12.5.sp,
                                    color = CollectionAmbientOnSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = PlaylistHorizontalMargin, vertical = 8.dp)
                                )
                            }
                            else -> {
                                recommendations.forEachIndexed { idx, rec ->
                                    val isPreviewing = previewTrackId == rec.id
                                    RecommendedTrackRow(
                                        index = idx,
                                        track = rec,
                                        isPreviewing = isPreviewing,
                                        showDivider = idx < recommendations.lastIndex,
                                        onPreviewClick = {
                                            if (rec.previewUrl != null) {
                                                playerViewModel?.togglePreview(rec)
                                            } else {
                                                Toast.makeText(context, "No preview available for this track", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onAcquire = { onNavigate(rec.toAcquireScreen()) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating top bar pills (no collapsed scroll header bar)
        CollectionTopBar(
            title = playlistTitle,
            collapseFraction = topBarCollapse,
            onBack = onBack,
            alwaysDark = true,
            showCollapsedHeader = false,
            modifier = Modifier.align(Alignment.TopCenter),
            trailingContent = { pillAlpha ->
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { showOptionsMenu = true },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x78000000).copy(alpha = 0.48f * pillAlpha))
                            .border(
                                width = 0.75.dp,
                                color = Color.White.copy(alpha = 0.18f * pillAlpha),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Playlist options",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = showOptionsMenu,
                    onDismissRequest = { showOptionsMenu = false },
                    containerColor = NomaBackground,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, PlaylistPillBorder)
                ) {
                    if (userPlaylist != null) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    tint = NomaOnSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = {
                                Text(
                                    text = "Edit playlist",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = NomaOnSurface
                                )
                            },
                            onClick = {
                                showOptionsMenu = false
                                showEditDialog = true
                            }
                        )

                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                    contentDescription = null,
                                    tint = NomaOnSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = {
                                Text(
                                    text = "Add songs to playlist",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = NomaOnSurface
                                )
                            },
                            onClick = {
                                showOptionsMenu = false
                                addTracksQuery = ""
                                pickedTrackIds.clear()
                                pickedTrackIds.addAll(userPlaylist.songIds)
                                showAddTracksCard = true
                            }
                        )
                    }

                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.IosShare,
                                contentDescription = null,
                                tint = NomaOnSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        text = {
                            Text(
                                text = "Export playlist",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = NomaOnSurface
                            )
                        },
                        onClick = {
                            showOptionsMenu = false
                            val safeName = playlistTitle
                                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                                .trim()
                                .ifEmpty { "playlist" }
                            exportM3u8Launcher.launch("$safeName.m3u8")
                        }
                    )

                    if (userPlaylist != null) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = DestructiveRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = {
                                Text(
                                    text = "Delete playlist",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = DestructiveRed
                                )
                            },
                            onClick = {
                                showOptionsMenu = false
                                showDeleteConfirmDialog = true
                            }
                        )
                    }
                }
            }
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

        // Edit Playlist Dialog (rename + cover picker with interactive square cropper)
        if (showEditDialog && userPlaylist != null) {
            EditPlaylistDialog(
                initialName = playlistTitle,
                currentCoverUri = coverArtworkUri,
                onDismiss = { showEditDialog = false },
                onSave = { newName, croppedBitmap ->
                    if (newName.isNotBlank() && newName != playlistTitle) {
                        playerViewModel?.renamePlaylist(userPlaylist.id, newName)
                    }
                    if (croppedBitmap != null) {
                        playerViewModel?.updatePlaylistCoverBitmap(userPlaylist.id, croppedBitmap) { success ->
                            Toast.makeText(
                                context,
                                if (success) "Playlist updated" else "Could not update cover image",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else if (newName.isNotBlank() && newName != playlistTitle) {
                        Toast.makeText(context, "Playlist updated", Toast.LENGTH_SHORT).show()
                    }
                    showEditDialog = false
                }
            )
        }

        // Delete Playlist Confirmation Dialog
        if (showDeleteConfirmDialog && userPlaylist != null) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmDialog = false },
                containerColor = NomaBackground,
                title = {
                    Text(
                        text = "Delete playlist?",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface
                    )
                },
                text = {
                    Text(
                        text = "\"$playlistTitle\" will be permanently removed. Your local audio files won't be deleted.",
                        fontSize = 13.sp,
                        color = NomaOnSurfaceVariant
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            playerViewModel?.deletePlaylist(userPlaylist.id)
                            showDeleteConfirmDialog = false
                            Toast.makeText(context, "Deleted \"$playlistTitle\"", Toast.LENGTH_SHORT).show()
                            onBack()
                        }
                    ) {
                        Text("Delete", fontWeight = FontWeight.SemiBold, color = DestructiveRed)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirmDialog = false }) {
                        Text("Cancel", color = NomaOnSurfaceVariant)
                    }
                }
            )
        }

        // Add Songs Mini Card Dialog (searchable checklist)
        if (showAddTracksCard && userPlaylist != null) {
            Dialog(
                onDismissRequest = { showAddTracksCard = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(NomaBackground)
                        .border(1.dp, PlaylistPillBorder, RoundedCornerShape(22.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Add songs to playlist",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = NomaOnSurface
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(PlaylistPillBackground)
                                .border(1.dp, PlaylistPillBorder, CircleShape)
                                .clickable { showAddTracksCard = false },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = NomaOnSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = addTracksQuery,
                        onValueChange = { addTracksQuery = it },
                        placeholder = {
                            Text("Search songs, artists, albums...", color = NomaOnSurfaceVariant, fontSize = 13.sp)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = NomaOnSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = PlaylistPillBackground,
                            unfocusedContainerColor = PlaylistPillBackground,
                            focusedBorderColor = NomaOutlineVariant.copy(alpha = 0.65f),
                            unfocusedBorderColor = PlaylistPillBorder,
                            focusedTextColor = NomaOnSurface,
                            unfocusedTextColor = NomaOnSurface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    val filteredLibrary = remember(allSongs, addTracksQuery) {
                        if (addTracksQuery.isBlank()) allSongs else allSongs.filter {
                            it.title.contains(addTracksQuery, ignoreCase = true) ||
                                it.artist.contains(addTracksQuery, ignoreCase = true) ||
                                it.album.contains(addTracksQuery, ignoreCase = true)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredLibrary, key = { "add_track_${it.id}" }) { song ->
                            val isChecked = song.id in pickedTrackIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(PlaylistPillBackground)
                                    .border(
                                        width = 1.dp,
                                        color = if (isChecked) NomaOnSurface else PlaylistPillBorder,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        if (isChecked) pickedTrackIds.remove(song.id) else pickedTrackIds.add(song.id)
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                ) {
                                    TrackArtwork(
                                        artworkUri = song.albumArtUri,
                                        contentDescription = song.displayTitle,
                                        iconSize = 18.dp,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.displayTitle,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = NomaOnSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = song.artist,
                                        fontSize = 11.sp,
                                        color = NomaOnSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isChecked) NomaOnSurface else Color.Transparent)
                                        .border(1.dp, if (isChecked) NomaOnSurface else NomaOutlineVariant, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isChecked) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = NomaOnPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(NomaOnSurface)
                            .clickable {
                                playerViewModel?.updatePlaylistSongs(userPlaylist.id, pickedTrackIds.toList())
                                showAddTracksCard = false
                                Toast.makeText(
                                    context,
                                    "Saved ${pickedTrackIds.size} tracks",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Save (${pickedTrackIds.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnPrimary
                        )
                    }
                }
            }
        }

        // Long-press / 3-dot Song Options Bottom Sheet (Unified across Playlist, Album, Library & Now Playing)
        longPressedSong?.let { targetSong ->
            val isTargetFavorite = targetSong.id in favoriteSongIds
            TrackOptionsBottomSheet(
                song = targetSong,
                userPlaylists = userPlaylists,
                currentPlaylistId = userPlaylist?.id,
                canRemoveFromPlaylist = userPlaylist != null,
                isFavorite = isTargetFavorite,
                onDismiss = { longPressedSong = null },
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
                onGoToAlbum = { albumName ->
                    onNavigate(NomaScreen.Album(albumName))
                },
                onGoToArtist = { artistName ->
                    onNavigate(NomaScreen.Artist(artistName))
                },
                onOpenMetadataEditor = {
                    onNavigate(NomaScreen.MetadataUtility(initialSongId = targetSong.id))
                },
                onRemoveFromPlaylist = if (userPlaylist != null) {
                    {
                        val updatedIds = userPlaylist.songIds.filterNot { it == targetSong.id }
                        playerViewModel?.updatePlaylistSongs(userPlaylist.id, updatedIds)
                        Toast.makeText(context, "Removed from \"$playlistTitle\"", Toast.LENGTH_SHORT).show()
                    }
                } else null
            )
        }
    }
}

@Composable
private fun EditPlaylistDialog(
    initialName: String,
    currentCoverUri: Uri?,
    onDismiss: () -> Unit,
    onSave: (newName: String, croppedBitmap: Bitmap?) -> Unit
) {
    val context = LocalContext.current
    var draftName by remember(initialName) { mutableStateOf(initialName) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isDecoding by remember { mutableStateOf(false) }

    // Interactive square crop state
    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var cropBoxSizePx by remember { mutableFloatStateOf(0f) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            zoom = 1f
            offsetX = 0f
            offsetY = 0f
        }
    }

    LaunchedEffect(pickedUri) {
        val uri = pickedUri ?: return@LaunchedEffect
        isDecoding = true
        sourceBitmap = withContext(Dispatchers.IO) {
            decodeScaledBitmap(context, uri, maxDim = 1600)
        }
        isDecoding = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(NomaBackground)
                .border(1.dp, PlaylistPillBorder, RoundedCornerShape(22.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Edit playlist",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(PlaylistPillBackground)
                        .border(1.dp, PlaylistPillBorder, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Cover preview / Interactive Square Cropper
            val bmp = sourceBitmap
            Box(
                modifier = Modifier
                    .size(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(PlaylistPillBackground)
                    .border(
                        width = if (bmp != null) 1.5.dp else 1.dp,
                        color = if (bmp != null) NomaOnSurface else PlaylistPillBorder,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clipToBounds()
                    .onSizeChanged { cropBoxSizePx = it.width.toFloat() }
                    .then(
                        if (bmp != null) {
                            Modifier.pointerInput(bmp, cropBoxSizePx) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    val newZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                                    val bw = bmp.width.toFloat()
                                    val bh = bmp.height.toFloat()
                                    val box = cropBoxSizePx.coerceAtLeast(1f)
                                    val baseScale = max(box / bw, box / bh)
                                    val totalScale = baseScale * newZoom
                                    val maxOx = ((bw * totalScale - box) / 2f).coerceAtLeast(0f)
                                    val maxOy = ((bh * totalScale - box) / 2f).coerceAtLeast(0f)
                                    zoom = newZoom
                                    offsetX = (offsetX + pan.x).coerceIn(-maxOx, maxOx)
                                    offsetY = (offsetY + pan.y).coerceIn(-maxOy, maxOy)
                                }
                            }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isDecoding -> {
                        CircularProgressIndicator(
                            color = NomaOnSurface,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    bmp != null -> {
                        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val bw = imageBitmap.width.toFloat()
                            val bh = imageBitmap.height.toFloat()
                            val box = size.width.coerceAtLeast(1f)
                            val baseScale = max(box / bw, box / bh)
                            val totalScale = baseScale * zoom
                            val drawW = bw * totalScale
                            val drawH = bh * totalScale
                            val left = ((box - drawW) / 2f + offsetX).roundToInt()
                            val top = ((box - drawH) / 2f + offsetY).roundToInt()

                            drawImage(
                                image = imageBitmap,
                                dstOffset = IntOffset(left, top),
                                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))
                            )

                            // Subtle rule-of-thirds crop guide overlay
                            val lineColor = Color.White.copy(alpha = 0.35f)
                            val stroke = 1.dp.toPx()
                            val thirdW = size.width / 3f
                            val thirdH = size.height / 3f
                            drawLine(lineColor, Offset(thirdW, 0f), Offset(thirdW, size.height), stroke)
                            drawLine(lineColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), stroke)
                            drawLine(lineColor, Offset(0f, thirdH), Offset(size.width, thirdH), stroke)
                            drawLine(lineColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), stroke)
                        }
                    }
                    else -> {
                        TrackArtwork(
                            artworkUri = currentCoverUri,
                            contentDescription = initialName,
                            iconSize = 48.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            if (bmp != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Drag or pinch to adjust crop",
                        fontSize = 11.5.sp,
                        color = NomaOnSurfaceVariant
                    )
                    Slider(
                        value = zoom,
                        onValueChange = { newZoom ->
                            val bw = bmp.width.toFloat()
                            val bh = bmp.height.toFloat()
                            val box = cropBoxSizePx.coerceAtLeast(1f)
                            val baseScale = max(box / bw, box / bh)
                            val totalScale = baseScale * newZoom
                            val maxOx = ((bw * totalScale - box) / 2f).coerceAtLeast(0f)
                            val maxOy = ((bh * totalScale - box) / 2f).coerceAtLeast(0f)
                            zoom = newZoom
                            offsetX = offsetX.coerceIn(-maxOx, maxOx)
                            offsetY = offsetY.coerceIn(-maxOy, maxOy)
                        },
                        valueRange = 1f..4f,
                        colors = SliderDefaults.colors(
                            thumbColor = NomaOnSurface,
                            activeTrackColor = NomaOnSurface,
                            inactiveTrackColor = NomaOutlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Pick / change cover button
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(PlaylistPillBackground)
                    .border(1.dp, PlaylistPillBorder, CircleShape)
                    .clickable {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Image,
                    contentDescription = null,
                    tint = NomaOnSurface,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (bmp != null) "Choose different photo" else "Change cover image",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface
                )
            }

            // Playlist name input
            OutlinedTextField(
                value = draftName,
                onValueChange = { draftName = it },
                label = { Text("Playlist name", fontSize = 12.sp, color = NomaOnSurfaceVariant) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = PlaylistPillBackground,
                    unfocusedContainerColor = PlaylistPillBackground,
                    focusedBorderColor = NomaOutlineVariant.copy(alpha = 0.65f),
                    unfocusedBorderColor = PlaylistPillBorder,
                    focusedTextColor = NomaOnSurface,
                    unfocusedTextColor = NomaOnSurface
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(PlaylistPillBackground)
                        .border(1.dp, PlaylistPillBorder, CircleShape)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancel",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(NomaOnSurface)
                        .clickable {
                            val cropped = bmp?.let {
                                cropSquareBitmap(
                                    source = it,
                                    boxSizePx = cropBoxSizePx.coerceAtLeast(1f),
                                    zoom = zoom,
                                    offsetX = offsetX,
                                    offsetY = offsetY
                                )
                            }
                            onSave(draftName.trim(), cropped)
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Save",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnPrimary
                    )
                }
            }
        }
    }
}

private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val largest = max(w, h)
                if (largest > maxDim) {
                    val ratio = maxDim.toFloat() / largest.toFloat()
                    decoder.setTargetSize(
                        (w * ratio).roundToInt().coerceAtLeast(1),
                        (h * ratio).roundToInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sampleSize = 1
            while (max(bounds.outWidth, bounds.outHeight) / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }
    }.getOrNull()
}

private fun cropSquareBitmap(
    source: Bitmap,
    boxSizePx: Float,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    outSize: Int = 1024
): Bitmap {
    val bw = source.width.toFloat()
    val bh = source.height.toFloat()
    val baseScale = max(boxSizePx / bw, boxSizePx / bh)
    val totalScale = (baseScale * zoom).coerceAtLeast(0.0001f)
    val centerX = bw / 2f - offsetX / totalScale
    val centerY = bh / 2f - offsetY / totalScale
    val cropSide = boxSizePx / totalScale

    val left = (centerX - cropSide / 2f).roundToInt().coerceIn(0, (source.width - 1).coerceAtLeast(0))
    val top = (centerY - cropSide / 2f).roundToInt().coerceIn(0, (source.height - 1).coerceAtLeast(0))
    val side = cropSide.roundToInt()
        .coerceAtLeast(1)
        .coerceAtMost(minOf(source.width - left, source.height - top))

    val square = Bitmap.createBitmap(source, left, top, side, side)
    return if (side > outSize) {
        Bitmap.createScaledBitmap(square, outSize, outSize, true)
    } else {
        square
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistTrackRow(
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
                .padding(start = PlaylistHorizontalMargin, end = 14.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.width(24.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (isCurrent) {
                    AnimatedEqualizerBars(isPlaying = isPlaying, color = Color.White)
                } else {
                    Text(
                        text = "${index + 1}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CollectionAmbientMuted
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center
            ) {
                TrackArtwork(
                    artworkUri = song.albumArtUri,
                    contentDescription = song.displayTitle,
                    iconSize = 16.dp,
                    showLightFrame = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.displayTitle,
                    fontSize = 13.5.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    color = CollectionAmbientOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.artist,
                    fontSize = 11.5.sp,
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
                    .padding(horizontal = PlaylistHorizontalMargin)
                    .height(0.6.dp)
                    .background(CollectionAmbientDivider)
            )
        }
    }
}

@Composable
private fun RecommendedTrackRow(
    index: Int,
    track: RecommendedTrack,
    isPreviewing: Boolean,
    showDivider: Boolean,
    onPreviewClick: () -> Unit,
    onAcquire: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isPreviewing) Modifier.background(CollectionAmbientCardFill) else Modifier
                )
                .clickable(onClick = onPreviewClick)
                .padding(start = PlaylistHorizontalMargin, end = 14.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.width(24.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (isPreviewing) {
                    AnimatedEqualizerBars(isPlaying = true, color = Color.White)
                } else {
                    Text(
                        text = "${index + 1}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CollectionAmbientMuted
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (track.coverUrl != null) {
                    AsyncImage(
                        model = track.coverUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    TrackArtwork(
                        artworkUri = null,
                        contentDescription = track.title,
                        iconSize = 16.dp,
                        showLightFrame = false,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontSize = 13.5.sp,
                    fontWeight = if (isPreviewing) FontWeight.Bold else FontWeight.SemiBold,
                    color = CollectionAmbientOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    fontSize = 11.5.sp,
                    color = CollectionAmbientOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable { showMenu = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Recommended track options",
                        tint = CollectionAmbientOnSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    containerColor = Color(0xFF1A1B1F),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.75.dp, CollectionAmbientCardBorder)
                ) {
                    if (track.previewUrl != null) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isPreviewing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = CollectionAmbientOnSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = {
                                Text(
                                    text = if (isPreviewing) "Stop preview" else "Play preview",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = CollectionAmbientOnSurface
                                )
                            },
                            onClick = {
                                showMenu = false
                                onPreviewClick()
                            }
                        )
                    }
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = CollectionAmbientOnSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        text = {
                            Text(
                                text = "Acquire",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = CollectionAmbientOnSurface
                            )
                        },
                        onClick = {
                            showMenu = false
                            onAcquire()
                        }
                    )
                }
            }
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PlaylistHorizontalMargin)
                    .height(0.6.dp)
                    .background(CollectionAmbientDivider)
            )
        }
    }
}
