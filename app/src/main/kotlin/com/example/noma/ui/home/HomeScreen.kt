package com.example.noma.ui.home

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.animateBounds
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.noma.NomaScreen
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.data.formattedDuration
import com.example.noma.data.sortedByAlbumTrackOrder
import com.example.noma.player.PlayerViewModel
import com.example.noma.player.RecentlyPlayedType
import com.example.noma.ui.components.AnimatedEqualizerBars
import com.example.noma.ui.components.MinimalScrubber
import com.example.noma.ui.components.TrackArtwork
import com.example.noma.ui.components.WaveformScrubber
import com.example.noma.ui.components.nomaCardSurface
import com.example.noma.ui.components.nomaLightShadow
import com.example.noma.ui.components.rememberArtworkAmbientPalette
import com.example.noma.ui.components.rememberFrostedArtworkCardBrush
import com.example.noma.ui.components.rememberHomeCardStyle
import kotlinx.coroutines.delay
import java.util.Calendar
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaPrimary
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaSurfaceHigh
import com.example.noma.ui.theme.NomaSurfaceHighest
import com.example.noma.ui.theme.NomaSurfaceLow
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.NowPlayingScrubberStyle
import com.example.noma.ui.theme.PlusJakartaSansFamily
import com.example.noma.ui.theme.currentNomaAppearance
import com.example.noma.ui.theme.currentNomaThemeMode

private val HorizontalMargin = 20.dp

@Composable
fun HomeScreen(
    onNavigate: (NomaScreen) -> Unit,
    playerViewModel: PlayerViewModel? = null,
    listState: LazyListState = rememberLazyListState()
) {
    val songs by playerViewModel?.songs?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val savedRecentlyPlayed by playerViewModel?.recentlyPlayed?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val jumpBackInAlbums by playerViewModel?.jumpBackInAlbums?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val userPlaylists by playerViewModel?.userPlaylists?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val currentSong by playerViewModel?.currentSong?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }
    val isPlayingState by playerViewModel?.isPlaying?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val userName by playerViewModel?.userName?.collectAsStateWithLifecycle() ?: remember { mutableStateOf("") }

    val activeSong = currentSong ?: savedRecentlyPlayed.firstOrNull()?.song ?: songs.firstOrNull()
    val recentlyPlayedEntries = remember(savedRecentlyPlayed, songs) {
        if (savedRecentlyPlayed.isNotEmpty()) {
            savedRecentlyPlayed.take(4)
        } else {
            songs.take(4).map { com.example.noma.player.RecentlyPlayedEntry(it, 0L) }
        }
    }
    val recentlyPlayed = remember(recentlyPlayedEntries) { recentlyPlayedEntries.map { it.song } }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val homeCardStyle = rememberHomeCardStyle()

    // Immediate scroll-direction trigger: scrolling down splits the dock, scrolling up morphs it back in
    val isSplitMode by playerViewModel?.isDockExpanded?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }

    LaunchedEffect(listState) {
        var prevIndex = listState.firstVisibleItemIndex
        var prevOffset = listState.firstVisibleItemScrollOffset
        var accumulatedDelta = 0
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                if (index == prevIndex && offset == prevOffset) return@collect
                if (index == 0 && offset < 40) {
                    accumulatedDelta = 0
                    playerViewModel?.setDockExpanded(false)
                } else {
                    val delta = when {
                        index > prevIndex -> 60
                        index < prevIndex -> -60
                        else -> offset - prevOffset
                    }
                    if ((delta > 0 && accumulatedDelta < 0) || (delta < 0 && accumulatedDelta > 0)) {
                        accumulatedDelta = 0
                    }
                    accumulatedDelta += delta
                    if (accumulatedDelta > 56) {
                        playerViewModel?.setDockExpanded(true)
                        accumulatedDelta = 0
                    } else if (accumulatedDelta < -56) {
                        playerViewModel?.setDockExpanded(false)
                        accumulatedDelta = 0
                    }
                }
                prevIndex = index
                prevOffset = offset
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NomaBackground)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = statusBarTop + 56.dp,
                bottom = 148.dp
            )
        ) {

            // ── Section 1: Compact Personal Greeting (Avatar lives in NomaTopHeader on Home) ──
            item(key = "home_greeting") {
                Spacer(modifier = Modifier.height(2.dp))
                HomeGreetingTitle(
                    userName = userName,
                    modifier = Modifier.padding(horizontal = HorizontalMargin)
                )
                Spacer(modifier = Modifier.height(14.dp))
            }

            // ── Section 2: Variant A1 Full-Bleed Artwork Deck Card ───────────
            item(key = "hero_showcase") {
                HeroTrackShowcaseCard(
                    activeSong = activeSong,
                    allSongs = songs,
                    isPlaying = isPlayingState,
                    playerViewModel = playerViewModel,
                    onTogglePlayPause = {
                        if (currentSong != null) {
                            playerViewModel?.togglePlayPause()
                        } else if (activeSong != null) {
                            playerViewModel?.play(activeSong)
                        }
                    },
                    onOpenNowPlaying = { onNavigate(NomaScreen.NowPlaying) },
                    onOpenAlbum = { albumName -> onNavigate(NomaScreen.Album(albumName)) },
                    modifier = Modifier.padding(horizontal = HorizontalMargin)
                )
                Spacer(modifier = Modifier.height(24.dp))
            }

            // ── Section 3: Recently Played (2x2 Ambient Frosted Grid matching Now Playing & Hero Deck) ───
            if (recentlyPlayed.isNotEmpty()) {
                item(key = "recently_played_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = HorizontalMargin)
                    ) {
                        SectionHeader(
                            title = "Recently Played",
                            action = "View All",
                            onActionClick = { onNavigate(NomaScreen.Playlist("smart_recent")) }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        val gridRows = remember(recentlyPlayedEntries) {
                            recentlyPlayedEntries.take(4).chunked(2)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            gridRows.forEach { rowEntries ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowEntries.forEach { entry ->
                                        val entryKey = "${entry.type.name}_${entry.collectionName ?: entry.song.id}"
                                        key(entryKey) {
                                            val song = entry.song
                                            val isAlbum = entry.type == RecentlyPlayedType.ALBUM && !entry.collectionName.isNullOrBlank()
                                            val isPlaylist = entry.type == RecentlyPlayedType.PLAYLIST && !entry.collectionName.isNullOrBlank()
                                            val isCurrent = if (isAlbum) {
                                                currentSong?.album == entry.collectionName
                                            } else {
                                                currentSong?.id == song.id
                                            }
                                            RecentlyPlayedGridTile(
                                                entry = entry,
                                                isPlayingThisTrack = isCurrent && isPlayingState,
                                                onClick = {
                                                    val colName = entry.collectionName?.takeIf { it.isNotBlank() }
                                                    when {
                                                        entry.type == RecentlyPlayedType.ALBUM && colName != null -> {
                                                            onNavigate(NomaScreen.Album(colName))
                                                        }
                                                        entry.type == RecentlyPlayedType.PLAYLIST && colName != null -> {
                                                            val playlistId = userPlaylists.firstOrNull { it.name == colName }?.id
                                                                ?: when (colName) {
                                                                    "Favorites" -> "smart_favorites"
                                                                    "Recently Played" -> "smart_recent"
                                                                    "Lossless Hi-Fi" -> "smart_lossless"
                                                                    "All Tracks" -> "smart_all"
                                                                    "Evening Rotation" -> "smart_evening"
                                                                    else -> null
                                                                }
                                                            if (playlistId != null) {
                                                                onNavigate(NomaScreen.Playlist(playlistId))
                                                            }
                                                        }
                                                        else -> {
                                                            if (!isCurrent) {
                                                                playerViewModel?.play(song)
                                                            }
                                                            onNavigate(NomaScreen.NowPlaying)
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                    if (rowEntries.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            // ── Section 4: Jump Back In (Edge-to-edge frosted ambient mini-deck carousel across all themes) ───────
            if (jumpBackInAlbums.isNotEmpty()) {
                item(key = "jump_back_in_carousel") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        SectionHeader(
                            title = "Jump Back In",
                            action = "View All",
                            onActionClick = { onNavigate(NomaScreen.Library) },
                            modifier = Modifier.padding(horizontal = HorizontalMargin)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = HorizontalMargin),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = jumpBackInAlbums,
                                key = { "jbi_${it.name}" }
                            ) { album ->
                                val isAlbumPlaying = isPlayingState && currentSong?.album == album.name
                                HomeSquareCollectionTile(
                                    title = album.name,
                                    subtitle = album.artist,
                                    artworkUri = album.artworkUri,
                                    isPlayingThis = isAlbumPlaying,
                                    onPlayPauseClick = {
                                        if (currentSong?.album == album.name) {
                                            playerViewModel?.togglePlayPause()
                                        } else {
                                            playerViewModel?.playQueue(
                                                album.songs,
                                                0,
                                                RecentlyPlayedType.ALBUM,
                                                album.name
                                            )
                                        }
                                    },
                                    onClick = { onNavigate(NomaScreen.Album(album.name)) },
                                    modifier = Modifier.width(142.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── Compact Greeting Header (Profile avatar lives in NomaTopHeader on Home) ──

@Composable
private fun HomeGreetingTitle(
    userName: String,
    modifier: Modifier = Modifier
) {
    var clockTick by remember { mutableLongStateOf(System.currentTimeMillis() / 60_000L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            clockTick = System.currentTimeMillis() / 60_000L
        }
    }

    val greetingLine = remember(clockTick, userName) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val timeSalutation = when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
        val cleanName = userName.trim()
        if (cleanName.isNotEmpty()) "$timeSalutation, $cleanName" else timeSalutation
    }

    Text(
        text = greetingLine,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        color = NomaOnSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth()
    )
}

// ── Variant A1: Full-Bleed Artwork Deck Card ─────────────────────────────────

@Composable
private fun HeroTrackShowcaseCard(
    activeSong: Song?,
    allSongs: List<Song>,
    isPlaying: Boolean,
    playerViewModel: PlayerViewModel?,
    onTogglePlayPause: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val albumTrackCount = remember(allSongs, activeSong?.album) {
        val albumName = activeSong?.album
        if (albumName.isNullOrBlank()) 0 else allSongs.count { it.album == albumName }
    }
    val releaseKind = remember(albumTrackCount) {
        when {
            albumTrackCount <= 1 -> "Single"
            albumTrackCount in 2..6 -> "EP"
            else -> "Album"
        }
    }
    val context = LocalContext.current
    val codecLabel = activeSong?.codec?.trim()?.takeIf { it.isNotEmpty() }
    val overlayTextShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.55f),
            offset = Offset(0f, 1.5f),
            blurRadius = 6f
        )
    }

    val isLightMode = currentNomaThemeMode == NomaThemeMode.LIGHT
    val heroCardShape = RoundedCornerShape(20.dp)
    val heroBaseBg = Color(0xFF0A0B0D)
    val heroOnSurface = Color(0xFFF5F5F5)
    val heroOnSurfaceVariant = Color(0xFFB4B6BC)
    val heroScrimBrush = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to Color.Black.copy(alpha = 0.24f),
                0.35f to Color.Black.copy(alpha = 0.36f),
                0.56f to Color.Black.copy(alpha = 0.58f),
                0.78f to Color.Black.copy(alpha = 0.72f),
                1.00f to Color.Black.copy(alpha = 0.80f)
            )
        )
    }
    val heroBorderBrush = remember(isLightMode) {
        if (isLightMode) {
            Brush.verticalGradient(
                listOf(
                    Color.Black.copy(alpha = 0.14f),
                    Color.Black.copy(alpha = 0.24f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.10f),
                    Color.White.copy(alpha = 0.025f)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isLightMode) {
                    Modifier.shadow(
                        elevation = 16.dp,
                        shape = heroCardShape,
                        clip = false,
                        ambientColor = Color(0x38000000),
                        spotColor = Color(0x30000000)
                    )
                } else {
                    Modifier
                }
            )
            .clip(heroCardShape)
            .background(heroBaseBg)
    ) {
        // ── Unified Now Playing Ambient Blurred Artwork Backdrop (Light, Dark & AMOLED) ──
        if (activeSong?.albumArtUri != null) {
            val blurRequest = remember(activeSong.albumArtUri) {
                ImageRequest.Builder(context)
                    .data(activeSong.albumArtUri)
                    .size(128, 128)
                    .build()
            }
            AsyncImage(
                model = blurRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = 1.4f
                        scaleY = 1.4f
                    }
                    .blur(radius = 56.dp)
            )
        }

        // Frosted dark gradient scrim matching NowPlayingScreen for guaranteed legibility
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(heroScrimBrush)
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            // ── Full-Bleed Artwork Banner with Seamless Bottom Dissolve into Ambient Deck ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(236.dp)
                    .clickable(enabled = activeSong != null, onClick = onOpenNowPlaying)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.00f to Color.Black,
                                        0.58f to Color.Black,
                                        0.80f to Color.Black.copy(alpha = 0.48f),
                                        0.94f to Color.Black.copy(alpha = 0.10f),
                                        1.00f to Color.Transparent
                                    )
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                ) {
                    TrackArtwork(
                        artworkUri = activeSong?.albumArtUri,
                        iconSize = 64.dp,
                        contentDescription = activeSong?.displayTitle ?: "Artwork",
                        showLightFrame = false,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Subtle protective top scrim so plain white status & codec labels stay legible on bright art
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.40f), Color.Transparent)
                            )
                        )
                )

                // Top-left live status label (plain, always visible with settling visualizer bars)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AnimatedEqualizerBars(isPlaying = isPlaying, color = Color.White)
                    Text(
                        text = "Now playing",
                        style = TextStyle(
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.94f),
                            shadow = overlayTextShadow
                        )
                    )
                }

                // Top-right plain codec readout (no sample rate/bitrate, no pill/container)
                if (codecLabel != null) {
                    Text(
                        text = codecLabel,
                        style = TextStyle(
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp,
                            color = Color.White.copy(alpha = 0.94f),
                            shadow = overlayTextShadow
                        ),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }
            }

            // ── Track Identity, Play Button & Live 48-Bar Waveform ───────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = activeSong != null, onClick = onOpenNowPlaying)
                    ) {
                        if (activeSong != null && activeSong.album.isNotBlank()) {
                            Text(
                                text = "$releaseKind  ·  ${activeSong.album}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = heroOnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (albumTrackCount > 1) {
                                            Modifier.clickable { onOpenAlbum(activeSong.album) }
                                        } else Modifier
                                    )
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                        }

                        Text(
                            text = activeSong?.displayTitle ?: "No track selected",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = heroOnSurface,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 2000)
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = activeSong?.artist ?: "Pick a song from Library to begin",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = heroOnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // 48dp touch target wrapping 44dp circular Play/Pause action button
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(enabled = activeSong != null, onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color(0xFF111113),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Visualizer waveform progress bar + timestamps (isolated 10 Hz scope)
                HeroPlaybackScrubberSection(
                    activeSong = activeSong,
                    isPlaying = isPlaying,
                    playerViewModel = playerViewModel
                )
            }
        }

        // Crisp border overlay around the ambient Hero Deck
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(0.75.dp, heroBorderBrush, heroCardShape)
        )
    }
}

@Composable
private fun HeroPlaybackScrubberSection(
    activeSong: Song?,
    isPlaying: Boolean,
    playerViewModel: PlayerViewModel?
) {
    val progress by playerViewModel?.progress?.collectAsStateWithLifecycle() ?: remember { mutableFloatStateOf(0f) }
    val currentPositionMs by playerViewModel?.currentPosition?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val totalDurationMs = activeSong?.duration ?: 0L
    val effectivePosMs = if (isScrubbing) (scrubFraction * totalDurationMs).toLong() else currentPositionMs
    val remainingMs = (totalDurationMs - effectivePosMs).coerceAtLeast(0L)
    val elapsedMin = (effectivePosMs / 1000) / 60
    val elapsedSec = (effectivePosMs / 1000) % 60
    val remMin = (remainingMs / 1000) / 60
    val remSec = (remainingMs / 1000) % 60

    when (currentNomaAppearance.nowPlayingScrubberStyle) {
        NowPlayingScrubberStyle.WAVEFORM -> {
            WaveformScrubber(
                song = activeSong,
                progress = progress,
                isPlaying = isPlaying,
                barCount = 48,
                barWidth = 3.dp,
                containerHeight = 30.dp,
                minBarHeight = 4.dp,
                maxBarHeight = 26.dp,
                playedColor = Color(0xFFF5F5F5),
                unplayedColor = Color.White.copy(alpha = 0.24f),
                onScrubbing = { scrubbing, fraction ->
                    isScrubbing = scrubbing
                    scrubFraction = fraction
                },
                onSeek = { fraction -> playerViewModel?.seekTo(fraction) }
            )
        }
        NowPlayingScrubberStyle.MINIMAL -> {
            MinimalScrubber(
                progress = progress,
                containerHeight = 30.dp,
                playedColor = Color(0xFFF5F5F5),
                unplayedColor = Color.White.copy(alpha = 0.24f),
                onScrubbing = { scrubbing, fraction ->
                    isScrubbing = scrubbing
                    scrubFraction = fraction
                },
                onSeek = { fraction -> playerViewModel?.seekTo(fraction) }
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "%02d:%02d".format(elapsedMin, elapsedSec),
            fontSize = 11.sp,
            color = Color(0xFFB4B6BC)
        )
        Text(
            text = "-%02d:%02d".format(remMin, remSec),
            fontSize = 11.sp,
            color = Color(0xFFB4B6BC)
        )
    }
}

// ── Section Header ────────────────────────────────────────────────────────────

@Composable
private fun SectionHeader(
    title: String,
    action: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = if (title == title.uppercase()) 0.8.sp else 0.sp,
            color = NomaOnSurface
        )
        if (action != null) {
            Text(
                text = action,
                fontSize = 12.sp,
                color = NomaOnSurfaceVariant,
                modifier = if (onActionClick != null) {
                    Modifier.clickable(onClick = onActionClick)
                } else {
                    Modifier
                }
            )
        }
    }
}

// ── Most Played Card ──────────────────────────────────────────────────────────

@Composable
private fun MostPlayedCard(
    artworkUri: Uri?,
    title: String,
    artist: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(120.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(RoundedCornerShape(10.dp))
        ) {
            TrackArtwork(
                artworkUri = artworkUri,
                contentDescription = title,
                iconSize = 36.dp,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = artist,
            fontSize = 11.sp,
            color = NomaOnSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ── Recently Played 2x2 Clean Vertical Card Tile (square art + solid text footer) ──

@Composable
private fun RecentlyPlayedGridTile(
    entry: com.example.noma.player.RecentlyPlayedEntry,
    isPlayingThisTrack: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val song = entry.song
    val themeMode = currentNomaThemeMode
    val isLight = themeMode == NomaThemeMode.LIGHT
    val tileShape = RoundedCornerShape(16.dp)
    val displayTitle = if (entry.type != com.example.noma.player.RecentlyPlayedType.TRACK && !entry.collectionName.isNullOrBlank()) {
        entry.collectionName
    } else {
        song.displayTitle
    }
    val secondaryText = if (entry.type == com.example.noma.player.RecentlyPlayedType.PLAYLIST) {
        "${entry.trackCount} ${if (entry.trackCount == 1) "track" else "tracks"}"
    } else {
        song.artist
    }
    val timeLabel = remember(entry.playedAtMs) { formatPlayedAtLabel(entry.playedAtMs) }

    val footerBg = when (themeMode) {
        NomaThemeMode.LIGHT -> Color(0xFFFFFFFF)
        NomaThemeMode.DARK -> Color(0xFF1A1C22)
        NomaThemeMode.AMOLED -> Color(0xFF111111)
    }
    val borderColor = when (themeMode) {
        NomaThemeMode.LIGHT -> Color.Black.copy(alpha = 0.10f)
        NomaThemeMode.DARK, NomaThemeMode.AMOLED -> Color.White.copy(alpha = 0.07f)
    }

    Column(
        modifier = modifier
            .then(
                if (isLight) {
                    Modifier.shadow(
                        elevation = 10.dp,
                        shape = tileShape,
                        clip = false,
                        ambientColor = Color(0x2A000000),
                        spotColor = Color(0x22000000)
                    )
                } else {
                    Modifier
                }
            )
            .clip(tileShape)
            .background(footerBg)
            .border(0.75.dp, borderColor, tileShape)
            .clickable(onClick = onClick)
    ) {
        // Crisp 1:1 artwork on top — no gradient or fade dissolve
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        ) {
            TrackArtwork(
                artworkUri = song.albumArtUri,
                contentDescription = displayTitle,
                iconSize = 36.dp,
                showLightFrame = false,
                modifier = Modifier.fillMaxSize()
            )
            if (isPlayingThisTrack) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerBars(isPlaying = true, color = Color.White)
                }
            }
        }

        // Solid color text footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(footerBg)
                .padding(horizontal = 11.dp, vertical = 10.dp)
        ) {
            Text(
                text = displayTitle,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$secondaryText · $timeLabel",
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = NomaOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatPlayedAtLabel(playedAtMs: Long): String {
    if (playedAtMs <= 0L) return "Recent"
    val diffMs = (System.currentTimeMillis() - playedAtMs).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = diffMs / 3_600_000L
    return when {
        minutes < 2L -> "Just now"
        minutes < 60L -> "${minutes}m ago"
        hours < 6L -> "${hours}h ago"
        else -> {
            val nowCal = java.util.Calendar.getInstance()
            val playedCal = java.util.Calendar.getInstance().apply { timeInMillis = playedAtMs }
            val sameDay = nowCal.get(java.util.Calendar.YEAR) == playedCal.get(java.util.Calendar.YEAR) &&
                nowCal.get(java.util.Calendar.DAY_OF_YEAR) == playedCal.get(java.util.Calendar.DAY_OF_YEAR)
            val yesterdayCal = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }
            val isYesterday = yesterdayCal.get(java.util.Calendar.YEAR) == playedCal.get(java.util.Calendar.YEAR) &&
                yesterdayCal.get(java.util.Calendar.DAY_OF_YEAR) == playedCal.get(java.util.Calendar.DAY_OF_YEAR)
            val timeFmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
            val dateFmt = java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault())
            when {
                sameDay -> "Today ${timeFmt.format(playedCal.time)}"
                isYesterday -> "Yesterday ${timeFmt.format(playedCal.time)}"
                else -> dateFmt.format(playedCal.time)
            }
        }
    }
}

@Composable
private fun HomeSquareCollectionTile(
    title: String,
    subtitle: String,
    artworkUri: Uri?,
    isPlayingThis: Boolean,
    onPlayPauseClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isLight = currentNomaThemeMode == NomaThemeMode.LIGHT
    val cardShape = RoundedCornerShape(16.dp)
    val scrimBrush = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to Color.Black.copy(alpha = 0.22f),
                0.45f to Color.Black.copy(alpha = 0.42f),
                0.72f to Color.Black.copy(alpha = 0.68f),
                1.00f to Color.Black.copy(alpha = 0.80f)
            )
        )
    }
    val borderBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = 0.14f), Color.Black.copy(alpha = 0.24f))
            )
        } else {
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.025f))
            )
        }
    }

    Box(
        modifier = modifier
            .then(
                if (isLight) {
                    Modifier.shadow(
                        elevation = 12.dp,
                        shape = cardShape,
                        clip = false,
                        ambientColor = Color(0x32000000),
                        spotColor = Color(0x28000000)
                    )
                } else {
                    Modifier
                }
            )
            .clip(cardShape)
            .background(Color(0xFF0A0B0D))
            .clickable(onClick = onClick)
    ) {
        // Exact same blurred ambient artwork backdrop as Now Playing & Hero Deck (64x64 texture for 120fps)
        if (artworkUri != null) {
            val blurRequest = remember(artworkUri) {
                ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(64, 64)
                    .build()
            }
            AsyncImage(
                model = blurRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = 1.4f
                        scaleY = 1.4f
                    }
                    .blur(radius = 36.dp)
            )
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(scrimBrush)
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.00f to Color.Black,
                                        0.58f to Color.Black,
                                        0.82f to Color.Black.copy(alpha = 0.46f),
                                        0.95f to Color.Black.copy(alpha = 0.10f),
                                        1.00f to Color.Transparent
                                    )
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                ) {
                    TrackArtwork(
                        artworkUri = artworkUri,
                        contentDescription = title,
                        iconSize = 32.dp,
                        showLightFrame = false,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onPlayPauseClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlayingThis) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlayingThis) "Pause" else "Play",
                        tint = Color(0xFF111113),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 10.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFF5F5F5),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = Color(0xFFB4B6BC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .border(0.75.dp, borderBrush, cardShape)
        )
    }
}
