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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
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
import com.example.noma.NomaScreen
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.data.formattedDuration
import com.example.noma.data.resolveAlbumArtistName
import com.example.noma.data.sortedByAlbumTrackOrder
import com.example.noma.player.PlayerViewModel
import com.example.noma.player.RecentlyPlayedType
import com.example.noma.ui.components.AnimatedEqualizerBars
import com.example.noma.ui.components.TrackArtwork
import com.example.noma.ui.components.WaveformScrubber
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

private val HorizontalMargin = 20.dp

private data class QuickResumeItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUri: Uri?,
    val songs: List<Song>,
    val playType: RecentlyPlayedType,
    val collectionName: String?,
    val targetScreen: NomaScreen
)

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
    val favoriteSongIds by playerViewModel?.favoriteSongIds?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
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

    // Curated 2x2 Quick Resume: Favorites + recent playlists & albums (up to 4 deduplicated square tiles)
    val quickResumeItems = remember(songs, favoriteSongIds, userPlaylists, savedRecentlyPlayed, jumpBackInAlbums) {
        val songMap = songs.associateBy { it.id }
        val albumsMap = songs.filter { it.album.isNotBlank() }
            .groupBy { it.album }
            .mapValues { (_, list) -> list.sortedByAlbumTrackOrder() }
        val result = mutableListOf<QuickResumeItem>()
        val seenKeys = HashSet<String>()

        // 1. Favorites (always slot #1 when non-empty)
        val favSongs = favoriteSongIds.mapNotNull { songMap[it] }
        if (favSongs.isNotEmpty()) {
            seenKeys.add("playlist:smart_favorites")
            result.add(
                QuickResumeItem(
                    id = "qr_favorites",
                    title = "Favorites",
                    subtitle = "${favSongs.size} ${if (favSongs.size == 1) "track" else "tracks"}",
                    artworkUri = favSongs.firstNotNullOfOrNull { it.albumArtUri },
                    songs = favSongs,
                    playType = RecentlyPlayedType.PLAYLIST,
                    collectionName = "Favorites",
                    targetScreen = NomaScreen.Playlist("smart_favorites")
                )
            )
        }

        // 2. Recent playlists & albums from playback history
        for (entry in savedRecentlyPlayed) {
            if (result.size >= 4) break
            val colName = entry.collectionName?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            when (entry.type) {
                RecentlyPlayedType.PLAYLIST -> {
                    val userPl = userPlaylists.firstOrNull { it.name == colName }
                    val plId = userPl?.id ?: when (colName) {
                        "Favorites" -> "smart_favorites"
                        "Recently Played" -> "smart_recent"
                        "Lossless Hi-Fi" -> "smart_lossless"
                        "All Tracks" -> "smart_all"
                        "Evening Rotation" -> "smart_evening"
                        else -> null
                    } ?: continue
                    if (!seenKeys.add("playlist:$plId")) continue
                    val plSongs = when {
                        userPl != null -> userPl.songIds.mapNotNull { songMap[it] }
                        plId == "smart_favorites" -> favSongs
                        plId == "smart_lossless" -> songs.filter { it.codec in setOf("FLAC", "WAV", "ALAC", "DSD") }
                        plId == "smart_all" -> songs
                        plId == "smart_evening" -> songs.take(12)
                        else -> listOf(entry.song)
                    }
                    if (plSongs.isEmpty()) continue
                    val cover = userPl?.coverUri?.let { Uri.parse(it) } ?: plSongs.firstNotNullOfOrNull { it.albumArtUri }
                    result.add(
                        QuickResumeItem(
                            id = "qr_pl_$plId",
                            title = colName,
                            subtitle = "Playlist · ${plSongs.size} ${if (plSongs.size == 1) "track" else "tracks"}",
                            artworkUri = cover,
                            songs = plSongs,
                            playType = RecentlyPlayedType.PLAYLIST,
                            collectionName = colName,
                            targetScreen = NomaScreen.Playlist(plId)
                        )
                    )
                }
                RecentlyPlayedType.ALBUM -> {
                    if (!seenKeys.add("album:${colName.lowercase()}")) continue
                    val albumSongs = albumsMap[colName].orEmpty()
                    if (albumSongs.isEmpty()) continue
                    result.add(
                        QuickResumeItem(
                            id = "qr_alb_$colName",
                            title = colName,
                            subtitle = resolveAlbumArtistName(albumSongs),
                            artworkUri = albumSongs.firstNotNullOfOrNull { it.albumArtUri },
                            songs = albumSongs,
                            playType = RecentlyPlayedType.ALBUM,
                            collectionName = colName,
                            targetScreen = NomaScreen.Album(colName)
                        )
                    )
                }
                RecentlyPlayedType.TRACK -> Unit
            }
        }

        // 3. Remaining user playlists
        for (pl in userPlaylists) {
            if (result.size >= 4) break
            if (!seenKeys.add("playlist:${pl.id}")) continue
            val plSongs = pl.songIds.mapNotNull { songMap[it] }
            if (plSongs.isEmpty()) continue
            val cover = pl.coverUri?.let { Uri.parse(it) } ?: plSongs.firstNotNullOfOrNull { it.albumArtUri }
            result.add(
                QuickResumeItem(
                    id = "qr_pl_${pl.id}",
                    title = pl.name,
                    subtitle = "Playlist · ${plSongs.size} ${if (plSongs.size == 1) "track" else "tracks"}",
                    artworkUri = cover,
                    songs = plSongs,
                    playType = RecentlyPlayedType.PLAYLIST,
                    collectionName = pl.name,
                    targetScreen = NomaScreen.Playlist(pl.id)
                )
            )
        }

        // 4. Fallback albums from recent tracks / Jump Back In / library
        val recentTrackAlbums = savedRecentlyPlayed.mapNotNull { it.song.album.takeIf { a -> a.isNotBlank() } }
        val candidateAlbums = (recentTrackAlbums + jumpBackInAlbums.map { it.name } + albumsMap.keys).distinct()
        for (albName in candidateAlbums) {
            if (result.size >= 4) break
            if (!seenKeys.add("album:${albName.lowercase()}")) continue
            val albumSongs = albumsMap[albName].orEmpty()
            if (albumSongs.isEmpty()) continue
            result.add(
                QuickResumeItem(
                    id = "qr_alb_$albName",
                    title = albName,
                    subtitle = resolveAlbumArtistName(albumSongs),
                    artworkUri = albumSongs.firstNotNullOfOrNull { it.albumArtUri },
                    songs = albumSongs,
                    playType = RecentlyPlayedType.ALBUM,
                    collectionName = albName,
                    targetScreen = NomaScreen.Album(albName)
                )
            )
        }

        result.toList()
    }

    val quickResumeAlbumNames = remember(quickResumeItems) {
        quickResumeItems
            .filter { it.playType == RecentlyPlayedType.ALBUM }
            .mapNotNull { it.collectionName?.lowercase() }
            .toSet()
    }
    val carouselJumpBackIn = remember(jumpBackInAlbums, quickResumeAlbumNames) {
        val deduped = jumpBackInAlbums.filter { it.name.lowercase() !in quickResumeAlbumNames }
        if (deduped.size >= 2) deduped else jumpBackInAlbums
    }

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

            // ── Section 3: Quick Resume (2x2 Large Square Tiles) ─────────────
            if (quickResumeItems.isNotEmpty()) {
                item(key = "quick_resume_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = HorizontalMargin)
                            .clip(RoundedCornerShape(16.dp))
                            .background(homeCardStyle.fillBrush)
                            .border(1.dp, homeCardStyle.borderBrush, RoundedCornerShape(16.dp))
                            .padding(16.dp)
                    ) {
                        SectionHeader(title = "Quick Resume")
                        Spacer(modifier = Modifier.height(14.dp))
                        val rows = quickResumeItems.chunked(2)
                        rows.forEachIndexed { rowIdx, rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                rowItems.forEach { item ->
                                    val isItemActive = currentSong != null && when (item.playType) {
                                        RecentlyPlayedType.ALBUM -> currentSong?.album == item.collectionName
                                        else -> item.songs.any { it.id == currentSong?.id }
                                    }
                                    val isItemPlaying = isItemActive && isPlayingState
                                    HomeSquareCollectionTile(
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        artworkUri = item.artworkUri,
                                        isPlayingThis = isItemPlaying,
                                        onPlayPauseClick = {
                                            if (isItemActive) {
                                                playerViewModel?.togglePlayPause()
                                            } else if (item.songs.isNotEmpty()) {
                                                playerViewModel?.playQueue(
                                                    item.songs,
                                                    0,
                                                    item.playType,
                                                    item.collectionName
                                                )
                                            }
                                        },
                                        onClick = { onNavigate(item.targetScreen) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowItems.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                            if (rowIdx < rows.lastIndex) {
                                Spacer(modifier = Modifier.height(14.dp))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            // ── Section 4: Jump Back In (Edge-to-Edge Horizontal Album Carousel) ──
            if (carouselJumpBackIn.isNotEmpty()) {
                item(key = "jump_back_in_carousel") {
                    Column(modifier = Modifier.fillMaxWidth()) {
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
                                items = carouselJumpBackIn,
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
                                    modifier = Modifier.width(148.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            // ── Section 5: Recently Played (Signature Vertical Timeline Card) ───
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
                                        val isAlbum = entry.type == RecentlyPlayedType.ALBUM && !entry.collectionName.isNullOrBlank()
                                        val isPlaylist = entry.type == RecentlyPlayedType.PLAYLIST && !entry.collectionName.isNullOrBlank()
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
                                                                RecentlyPlayedType.ALBUM,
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
                                                                RecentlyPlayedType.PLAYLIST,
                                                                plName
                                                            )
                                                        }
                                                    } else {
                                                        val trackSongs = recentlyPlayed.filterIndexed { i, _ ->
                                                            recentlyPlayedEntries[i].type == RecentlyPlayedType.TRACK
                                                        }
                                                        val idx = trackSongs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                                                        playerViewModel?.playQueue(trackSongs.ifEmpty { listOf(song) }, idx)
                                                    }
                                                },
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
                                                }
                                            )
                                        }
                                    }
                                }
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
    val codecLabel = activeSong?.codec?.trim()?.takeIf { it.isNotEmpty() }
    val cardStyle = rememberHomeCardStyle()
    val overlayTextShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.55f),
            offset = Offset(0f, 1.5f),
            blurRadius = 6f
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardStyle.fillBrush)
            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(20.dp))
    ) {
        // ── Full-Bleed Artwork Banner with Seamless Bottom Dissolve ──────────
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

            // Top-left live status label (plain, no heavy pill container)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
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
                            .background(Color.White.copy(alpha = 0.85f))
                    )
                }
                Text(
                    text = if (isPlaying) "Now playing" else "Up next",
                    style = TextStyle(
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

        // ── Track Identity, Play Button & Live 52-Bar Waveform ───────────────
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
                        Spacer(modifier = Modifier.height(3.dp))
                    }

                    Text(
                        text = activeSong?.displayTitle ?: "No track selected",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface,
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
                        color = NomaOnSurfaceVariant,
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
                            .background(NomaOnSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = NomaOnPrimary,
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
private fun HomeSquareCollectionTile(
    title: String,
    subtitle: String,
    artworkUri: Uri?,
    isPlayingThis: Boolean,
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
                artworkUri = artworkUri,
                contentDescription = title,
                iconSize = 32.dp,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .clickable(onClick = onPlayPauseClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlayingThis) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlayingThis) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            fontSize = 11.sp,
            color = NomaOnSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
