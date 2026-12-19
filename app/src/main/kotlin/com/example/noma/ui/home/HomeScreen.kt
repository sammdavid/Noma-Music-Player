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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.noma.NomaScreen
import com.example.noma.data.CachedEmbeddedMetadata
import com.example.noma.data.EmbeddedMetadataCache
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.data.formattedDuration
import com.example.noma.data.sortedByAlbumTrackOrder
import com.example.noma.player.PlayerViewModel
import com.example.noma.ui.components.AnimatedEqualizerBars
import com.example.noma.ui.components.TrackArtwork
import com.example.noma.ui.components.WaveformScrubber
import com.example.noma.ui.components.rememberHomeCardStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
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
    val profileImageUri by playerViewModel?.profileImageUri?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }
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
                top = statusBarTop + 62.dp,
                bottom = 156.dp
            )
        ) {

            // ── Section 1: Personal Greeting Row (Profile Avatar + Live Time/Day Greeting) ──
            item(key = "home_greeting") {
                Spacer(modifier = Modifier.height(6.dp))
                HomeGreetingRow(
                    profileImageUri = profileImageUri,
                    userName = userName,
                    onProfileClick = { onNavigate(NomaScreen.Profile) },
                    modifier = Modifier.padding(horizontal = HorizontalMargin)
                )
                Spacer(modifier = Modifier.height(18.dp))
            }

            // ── Section 2: Currently Playing Track Showcase Card ─────────────
            item(key = "hero_showcase") {
                HeroTrackShowcaseCard(
                    activeSong = activeSong,
                    allSongs = songs,
                    isPlaying = isPlayingState,
                    playerViewModel = playerViewModel,
                    onOpenNowPlaying = { onNavigate(NomaScreen.NowPlaying) },
                    onOpenAlbum = { albumName -> onNavigate(NomaScreen.Album(albumName)) },
                    modifier = Modifier.padding(horizontal = HorizontalMargin)
                )
                Spacer(modifier = Modifier.height(28.dp))
            }

            // ── Section 3: Recently Played (Single Clipped Animated Card) ───
            if (recentlyPlayed.isNotEmpty()) {
                item(key = "recently_played_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = HorizontalMargin)
                            .clip(RoundedCornerShape(16.dp))
                            .background(homeCardStyle.fillBrush)
                            .border(1.dp, homeCardStyle.borderBrush, RoundedCornerShape(16.dp))
                            .padding(16.dp)
                    ) {
                        SectionHeader(
                            title = "Recently Played",
                            action = "View All",
                            onActionClick = { onNavigate(NomaScreen.Playlist("smart_recent")) }
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        val boundsTransform = remember {
                            BoundsTransform { _, _ ->
                                spring(
                                    stiffness = 950f,
                                    dampingRatio = 0.88f
                                )
                            }
                        }
                        LookaheadScope {
                            Column {
                                recentlyPlayedEntries.forEachIndexed { index, entry ->
                                    val isLast = index == recentlyPlayedEntries.lastIndex
                                    val entryKey = "${entry.type.name}_${entry.collectionName ?: entry.song.id}"
                                    key(entryKey) {
                                        val song = entry.song
                                        val isAlbum = entry.type == com.example.noma.player.RecentlyPlayedType.ALBUM && !entry.collectionName.isNullOrBlank()
                                        val isPlaylist = entry.type == com.example.noma.player.RecentlyPlayedType.PLAYLIST && !entry.collectionName.isNullOrBlank()
                                        val isCurrent = if (isAlbum) {
                                            currentSong?.album == entry.collectionName
                                        } else {
                                            currentSong?.id == song.id
                                        }
                                        Box(
                                            modifier = Modifier
                                                .zIndex(if (isCurrent) 1f else 0f)
                                                .animateBounds(
                                                    lookaheadScope = this@LookaheadScope,
                                                    boundsTransform = boundsTransform
                                                )
                                        ) {
                                            RecentlyPlayedTimelineRow(
                                                entry = entry,
                                                isLast = isLast,
                                                isPlayingThisTrack = isCurrent && isPlayingState,
                                                onPlayPauseClick = {
                                                    if (isCurrent) {
                                                        playerViewModel?.togglePlayPause()
                                                    } else if (isAlbum) {
                                                        val albumSongs = songs
                                                            .filter { it.album == entry.collectionName }
                                                            .sortedByAlbumTrackOrder()
                                                        if (albumSongs.isNotEmpty()) {
                                                            playerViewModel?.playQueue(
                                                                albumSongs,
                                                                0,
                                                                com.example.noma.player.RecentlyPlayedType.ALBUM,
                                                                entry.collectionName
                                                            )
                                                        }
                                                    } else if (isPlaylist) {
                                                        val plName = entry.collectionName
                                                        val songMap = songs.associateBy { it.id }
                                                        val userPl = userPlaylists.firstOrNull { it.name == plName }
                                                        val plSongs = when {
                                                            userPl != null -> userPl.songIds.mapNotNull { songMap[it] }
                                                            plName == "Lossless Hi-Fi" -> songs.filter { it.codec in setOf("FLAC", "WAV", "ALAC", "DSD") }
                                                            plName == "All Tracks" -> songs
                                                            plName == "Evening Rotation" -> songs.take(12)
                                                            else -> listOf(song)
                                                        }
                                                        if (plSongs.isNotEmpty()) {
                                                            playerViewModel?.playQueue(
                                                                plSongs,
                                                                0,
                                                                com.example.noma.player.RecentlyPlayedType.PLAYLIST,
                                                                plName
                                                            )
                                                        }
                                                    } else {
                                                        val trackSongs = recentlyPlayed.filterIndexed { i, _ ->
                                                            recentlyPlayedEntries[i].type == com.example.noma.player.RecentlyPlayedType.TRACK
                                                        }
                                                        val idx = trackSongs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                                                        playerViewModel?.playQueue(trackSongs.ifEmpty { listOf(song) }, idx)
                                                    }
                                                },
                                                onClick = {
                                                    val colName = entry.collectionName?.takeIf { it.isNotBlank() }
                                                    when {
                                                        entry.type == com.example.noma.player.RecentlyPlayedType.ALBUM && colName != null -> {
                                                            onNavigate(NomaScreen.Album(colName))
                                                        }
                                                        entry.type == com.example.noma.player.RecentlyPlayedType.PLAYLIST && colName != null -> {
                                                            val playlistId = userPlaylists.firstOrNull { it.name == colName }?.id
                                                                ?: when (colName) {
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
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(28.dp))
                }
            }

            // ── Section 5: Jump Back In (2x2 Untouched Albums Card) ──────────
            if (jumpBackInAlbums.isNotEmpty()) {
                item(key = "jump_back_in_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = HorizontalMargin)
                            .clip(RoundedCornerShape(16.dp))
                            .background(homeCardStyle.fillBrush)
                            .border(1.dp, homeCardStyle.borderBrush, RoundedCornerShape(16.dp))
                            .padding(16.dp)
                    ) {
                        SectionHeader(
                            title = "Jump Back In",
                            action = "View All",
                            onActionClick = { onNavigate(NomaScreen.Library) }
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        val rows = jumpBackInAlbums.chunked(2)
                        rows.forEachIndexed { rowIdx, rowAlbums ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                rowAlbums.forEachIndexed { colIdx, album ->
                                    val slotIndex = rowIdx * 2 + colIdx
                                    AnimatedContent(
                                        targetState = album,
                                        transitionSpec = {
                                            (slideInHorizontally(
                                                initialOffsetX = { it / 4 },
                                                animationSpec = spring(
                                                    stiffness = 1200f,
                                                    dampingRatio = Spring.DampingRatioNoBouncy
                                                )
                                            ) + fadeIn(tween(130))) togetherWith
                                                (slideOutHorizontally(
                                                    targetOffsetX = { -it / 4 },
                                                    animationSpec = tween(110)
                                                ) + fadeOut(tween(100)))
                                        },
                                        contentKey = { it.name },
                                        label = "jump_back_in_tile_$slotIndex",
                                        modifier = Modifier.weight(1f)
                                    ) { animatedAlbum ->
                                        val isAlbumPlaying = isPlayingState && currentSong?.album == animatedAlbum.name
                                        JumpBackInAlbumTile(
                                            album = animatedAlbum,
                                            isPlayingThisAlbum = isAlbumPlaying,
                                            onPlayPauseClick = {
                                                if (currentSong?.album == animatedAlbum.name) {
                                                    playerViewModel?.togglePlayPause()
                                                } else {
                                                    playerViewModel?.playQueue(
                                                        animatedAlbum.songs,
                                                        0,
                                                        com.example.noma.player.RecentlyPlayedType.ALBUM,
                                                        animatedAlbum.name
                                                    )
                                                }
                                            },
                                            onClick = {
                                                onNavigate(NomaScreen.Album(animatedAlbum.name))
                                            }
                                        )
                                    }
                                }
                                if (rowAlbums.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                            if (rowIdx < rows.lastIndex) {
                                Spacer(modifier = Modifier.height(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── Home Greeting Row ─────────────────────────────────────────────────────────

@Composable
private fun HomeGreetingRow(
    profileImageUri: Uri?,
    userName: String,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Re-evaluate greeting every minute so time-of-day and day transitions stay accurate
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onProfileClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(NomaSurfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            if (profileImageUri != null) {
                AsyncImage(
                    model = profileImageUri,
                    contentDescription = "Profile",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Profile",
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        Text(
            text = greetingLine,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = NomaOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

// ── Track Showcase Card (Editorial Now-Playing Details) ──────────────────────

@Composable
private fun HeroTrackShowcaseCard(
    activeSong: Song?,
    allSongs: List<Song>,
    isPlaying: Boolean,
    playerViewModel: PlayerViewModel?,
    onOpenNowPlaying: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val audioFormat by playerViewModel?.audioFormat?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }

    // Read embedded release date / genre / bitrate via shared bounded LRU cache
    var extraMeta by remember(activeSong?.id) {
        mutableStateOf(activeSong?.let { EmbeddedMetadataCache.getCached(it.id) } ?: CachedEmbeddedMetadata())
    }
    LaunchedEffect(activeSong) {
        val song = activeSong ?: return@LaunchedEffect
        extraMeta = EmbeddedMetadataCache.getOrLoad(context, song)
    }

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

    val codec = activeSong?.codec ?: "AUDIO"
    val isLossless = codec in setOf("FLAC", "ALAC", "WAV", "DSD")
    val isHiRes = isLossless && (audioFormat?.contains("24-bit") == true ||
        audioFormat?.contains("32-bit") == true ||
        audioFormat?.contains("96 kHz") == true ||
        audioFormat?.contains("192 kHz") == true ||
        audioFormat?.contains("88.2 kHz") == true)
    val tierBadge = when {
        isHiRes -> "Hi-Res · $codec"
        isLossless -> "Lossless · $codec"
        else -> codec
    }

    val formatDetail = remember(codec, audioFormat, activeSong?.bitrate, extraMeta.bitrateKbps) {
        val kbps = activeSong?.bitrate ?: extraMeta.bitrateKbps
        when {
            !audioFormat.isNullOrBlank() -> "$codec · $audioFormat"
            kbps != null -> "$codec · $kbps kbps"
            else -> codec
        }
    }

    val releaseDateLabel = remember(extraMeta.releaseDate, activeSong?.year) {
        extraMeta.releaseDate ?: activeSong?.year?.toString()
    }

    val fileInfoLabel = remember(activeSong?.sizeBytes, activeSong?.bitrate, extraMeta.bitrateKbps) {
        val parts = buildList {
            activeSong?.sizeBytes?.let { bytes ->
                val mb = bytes / (1024.0 * 1024.0)
                add(String.format(Locale.US, "%.1f MB", mb))
            }
            val kbps = activeSong?.bitrate ?: extraMeta.bitrateKbps
            if (kbps != null) add("$kbps kbps")
        }
        parts.joinToString(" · ").takeIf { it.isNotEmpty() }
    }

    val genreLabel = activeSong?.genre ?: extraMeta.genre
    val cardStyle = rememberHomeCardStyle()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(cardStyle.fillBrush)
            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(18.dp))
    ) {
        // ── Cover Art Highlight ──────────────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(13.dp))
                .clickable(enabled = activeSong != null, onClick = onOpenNowPlaying)
        ) {
            TrackArtwork(
                artworkUri = activeSong?.albumArtUri,
                iconSize = 64.dp,
                contentDescription = activeSong?.displayTitle ?: "Artwork",
                modifier = Modifier.fillMaxSize()
            )

            // Subtle bottom vignette for depth
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.24f))
                        )
                    )
            )

            // Top-left live status badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(percent = 30))
                    .background(Color.Black.copy(alpha = 0.56f))
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isPlaying) {
                    AnimatedEqualizerBars(isPlaying = true, color = Color.White)
                } else {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.72f))
                    )
                }
                Text(
                    text = if (isPlaying) "Now playing" else "Up next",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }

            // Top-right format / hi-res badge
            if (activeSong != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(percent = 30))
                        .background(Color.Black.copy(alpha = 0.56f))
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = tierBadge,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }

        // ── Identity, Waveform & Song Specs ──────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp)
        ) {
            // Release type + Album/EP name kicker
            if (activeSong != null && activeSong.album.isNotBlank()) {
                Text(
                    text = "$releaseKind  ·  ${activeSong.album}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurfaceVariant,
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
                Spacer(modifier = Modifier.height(4.dp))
            }

            // Track Title
            Text(
                text = activeSong?.displayTitle ?: "No track selected",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 2000)
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Artist
            Text(
                text = activeSong?.artist ?: "Pick a song from Library to begin",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Visualizer waveform progress bar + timestamps (isolated 10 Hz scope)
            HeroPlaybackScrubberSection(
                activeSong = activeSong,
                isPlaying = isPlaying,
                playerViewModel = playerViewModel
            )

            // Plain-text Song Details Grid
            if (activeSong != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(NomaOutlineVariant.copy(alpha = 0.28f))
                )
                Spacer(modifier = Modifier.height(12.dp))

                val specs = buildList<Pair<String, String>> {
                    add("Format" to formatDetail)
                    add("Release" to (releaseDateLabel ?: "—"))
                    if (fileInfoLabel != null) {
                        add("File" to fileInfoLabel)
                    }
                    if (!genreLabel.isNullOrBlank()) {
                        add("Genre" to genreLabel)
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    specs.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            pair.forEachIndexed { colIdx, (label, value) ->
                                TrackSpecItem(
                                    label = label,
                                    value = value,
                                    modifier = Modifier.weight(if (colIdx == 0) 1.35f else 1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackSpecItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = NomaOnSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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

    WaveformScrubber(
        song = activeSong,
        progress = progress,
        isPlaying = isPlaying,
        barCount = 48,
        barWidth = 3.dp,
        containerHeight = 30.dp,
        minBarHeight = 4.dp,
        maxBarHeight = 26.dp,
        playedColor = NomaOnSurface,
        unplayedColor = NomaOutlineVariant.copy(alpha = 0.4f),
        onScrubbing = { scrubbing, fraction ->
            isScrubbing = scrubbing
            scrubFraction = fraction
        },
        onSeek = { fraction -> playerViewModel?.seekTo(fraction) }
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "%02d:%02d".format(elapsedMin, elapsedSec),
            fontSize = 11.sp,
            color = NomaOnSurfaceVariant
        )
        Text(
            text = "-%02d:%02d".format(remMin, remSec),
            fontSize = 11.sp,
            color = NomaOnSurfaceVariant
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

// ── Recently Played Timeline Row ──────────────────────────────────────────────

@Composable
private fun RecentlyPlayedTimelineRow(
    entry: com.example.noma.player.RecentlyPlayedEntry,
    isLast: Boolean,
    isPlayingThisTrack: Boolean,
    onPlayPauseClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val song = entry.song
    val timeLabel = remember(entry.playedAtMs) { formatPlayedAtLabel(entry.playedAtMs) }
    val typeLabel = when (entry.type) {
        com.example.noma.player.RecentlyPlayedType.TRACK -> "Track"
        com.example.noma.player.RecentlyPlayedType.ALBUM -> "Album"
        com.example.noma.player.RecentlyPlayedType.PLAYLIST -> "Playlist"
    }
    val displayTitle = if (entry.type != com.example.noma.player.RecentlyPlayedType.TRACK && !entry.collectionName.isNullOrBlank()) {
        entry.collectionName
    } else {
        song.displayTitle
    }
    val thirdLine = if (entry.type != com.example.noma.player.RecentlyPlayedType.TRACK) {
        val mins = (entry.totalDurationMs / 60_000L).coerceAtLeast(1L)
        "${entry.trackCount} ${if (entry.trackCount == 1) "track" else "tracks"}  ·  $mins min"
    } else {
        val sourceLabel = song.album.takeIf { it.isNotBlank() } ?: "Track"
        "$sourceLabel  ·  ${song.formattedDuration()}"
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        // Left timeline rail: hollow circle node + vertical connecting line
        Column(
            modifier = Modifier
                .width(16.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(3.5.dp))
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .background(Color.White, CircleShape)
                    .border(1.5.dp, NomaOnSurface, CircleShape)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .weight(1f)
                    .padding(bottom = if (isLast) 12.dp else 0.dp)
                    .background(NomaOutlineVariant.copy(alpha = 0.55f))
            )
        }

        // Right timeline content: metadata tag + rounded track card
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp, bottom = if (isLast) 0.dp else 14.dp)
        ) {
            Text(
                text = "$timeLabel  ·  $typeLabel",
                fontSize = 11.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onClick)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackArtwork(
                    artworkUri = song.albumArtUri,
                    contentDescription = song.displayTitle,
                    iconSize = 28.dp,
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTitle,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.type != com.example.noma.player.RecentlyPlayedType.PLAYLIST) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = song.artist,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = NomaOnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = thirdLine,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        color = NomaOnSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onPlayPauseClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlayingThisTrack) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlayingThisTrack) "Pause" else "Play",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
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
private fun JumpBackInAlbumTile(
    album: com.example.noma.player.JumpBackInAlbum,
    isPlayingThisAlbum: Boolean,
    onPlayPauseClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
        ) {
            TrackArtwork(
                artworkUri = album.artworkUri,
                contentDescription = album.name,
                iconSize = 32.dp,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .clickable(onClick = onPlayPauseClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlayingThisAlbum) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlayingThisAlbum) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = album.name,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = album.artist,
            fontSize = 11.sp,
            color = NomaOnSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
