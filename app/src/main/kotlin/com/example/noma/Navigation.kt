package com.example.noma

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.noma.data.MediaSource
import com.example.noma.player.PlayerViewModel
import com.example.noma.ui.acquire.DownloadQueueScreen
import com.example.noma.ui.collection.AlbumScreen
import com.example.noma.ui.collection.ArtistScreen
import com.example.noma.ui.collection.PlaylistScreen
import com.example.noma.ui.components.NomaBottomBar
import com.example.noma.ui.components.NomaTopHeader
import com.example.noma.ui.components.SharedMiniPlayerOverlay
import com.example.noma.ui.equalizer.EqualizerScreen
import com.example.noma.ui.home.HomeScreen
import com.example.noma.ui.library.LibraryScreen
import com.example.noma.ui.metadata.MetadataUtilityScreen
import com.example.noma.ui.nowplaying.NowPlayingScreen
import com.example.noma.ui.profile.ProfileScreen
import com.example.noma.ui.queue.QueueMakerScreen
import com.example.noma.ui.search.SearchPreviewScreen
import com.example.noma.ui.settings.SettingsScreen
import kotlinx.coroutines.launch

private val SheetEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

private fun tabOrder(screen: NomaScreen): Int = when (screen) {
    NomaScreen.Home -> 0
    NomaScreen.Search -> 1
    NomaScreen.Library -> 2
    NomaScreen.Profile, NomaScreen.Settings -> 3
    is NomaScreen.Album, is NomaScreen.Playlist, is NomaScreen.Artist, is NomaScreen.MetadataUtility, is NomaScreen.QueueMaker, is NomaScreen.Equalizer, is NomaScreen.DownloadQueue -> 4
    NomaScreen.NowPlaying -> 5
}

@Composable
fun MainNavigation(
    playerViewModel: PlayerViewModel = viewModel(),
    openDownloadQueueRequest: Boolean = false,
    onDownloadQueueRequestHandled: () -> Unit = {}
) {
    val backStack = rememberNavBackStack(NomaScreen.Home)
    var isNowPlayingOpen by remember { mutableStateOf(false) }
    val detailStack = remember { mutableStateListOf<NomaScreen>() }
    var lastDetailScreen by remember { mutableStateOf<NomaScreen?>(null) }
    var slideDirection by remember { mutableIntStateOf(1) }
    val activeDetailScreen = detailStack.lastOrNull()

    val homeListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val profileScrollState = rememberScrollState()
    val settingsScrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val songs by playerViewModel.songs.collectAsStateWithLifecycle()
    val savedRecentlyPlayed by playerViewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val currentSong by playerViewModel.currentSong.collectAsStateWithLifecycle()
    val isPlayingState by playerViewModel.isPlaying.collectAsStateWithLifecycle()
    val isMiniPlayerDismissed by playerViewModel.isMiniPlayerDismissed.collectAsStateWithLifecycle()
    val isSplitMode by playerViewModel.isDockExpanded.collectAsStateWithLifecycle()
    val audioOutput by playerViewModel.audioOutput.collectAsStateWithLifecycle()
    val profileImageUri by playerViewModel.profileImageUri.collectAsStateWithLifecycle()
    val activeSong = currentSong ?: savedRecentlyPlayed.firstOrNull()?.song ?: songs.firstOrNull()

    val currentScreen = backStack.lastOrNull() as? NomaScreen ?: NomaScreen.Home

    // Hide the floating mini-player while Home's top A1 Hero Deck Card is prominently in view
    val isHomeHeroVisible by remember(currentScreen) {
        derivedStateOf {
            currentScreen is NomaScreen.Home &&
                (homeListState.firstVisibleItemIndex == 0 ||
                    (homeListState.firstVisibleItemIndex == 1 && homeListState.firstVisibleItemScrollOffset < 360))
        }
    }
    val showMiniPlayer = !isHomeHeroVisible
    val bottomScrimHeight by animateDpAsState(
        targetValue = if (showMiniPlayer && !isSplitMode && activeSong != null) 164.dp else 104.dp,
        animationSpec = tween(durationMillis = 200),
        label = "BottomScrimHeight"
    )

    val headerShrinkAnimatable = remember { Animatable(0f) }

    fun currentTabShrinkTarget(screen: NomaScreen): Float = when (screen) {
        NomaScreen.Home -> {
            if (homeListState.firstVisibleItemIndex > 0) 1f
            else (homeListState.firstVisibleItemScrollOffset / 140f).coerceIn(0f, 1f)
        }
        NomaScreen.Search -> {
            if (searchListState.firstVisibleItemIndex > 0) 1f
            else (searchListState.firstVisibleItemScrollOffset / 140f).coerceIn(0f, 1f)
        }
        NomaScreen.Library -> {
            if (libraryListState.firstVisibleItemIndex > 0) 1f
            else (libraryListState.firstVisibleItemScrollOffset / 140f).coerceIn(0f, 1f)
        }
        NomaScreen.Profile -> {
            (profileScrollState.value / 140f).coerceIn(0f, 1f)
        }
        NomaScreen.Settings -> {
            (settingsScrollState.value / 140f).coerceIn(0f, 1f)
        }
        else -> 0f
    }

    // Smoothly animate header shrink on tab switch, then track scroll 1:1 with zero lag
    LaunchedEffect(currentScreen) {
        val targetOnEnter = currentTabShrinkTarget(currentScreen)
        if (kotlin.math.abs(headerShrinkAnimatable.value - targetOnEnter) > 0.01f) {
            headerShrinkAnimatable.animateTo(
                targetValue = targetOnEnter,
                animationSpec = tween(durationMillis = 190, easing = SheetEasing)
            )
        }
        snapshotFlow { currentTabShrinkTarget(currentScreen) }
            .collect { fraction ->
                headerShrinkAnimatable.snapTo(fraction)
            }
    }

    fun popBackStack() {
        if (backStack.size > 1) {
            val current = backStack.lastOrNull() as? NomaScreen ?: NomaScreen.Home
            val previous = backStack[backStack.size - 2] as? NomaScreen ?: NomaScreen.Home
            slideDirection = if (tabOrder(previous) >= tabOrder(current)) 1 else -1
            backStack.removeLastOrNull()
        }
    }

    fun popDetailScreen() {
        if (detailStack.isNotEmpty()) {
            val popped = detailStack.removeAt(detailStack.lastIndex)
            lastDetailScreen = detailStack.lastOrNull() ?: popped
        }
    }

    val navigateTo: (NomaScreen) -> Unit = { screen ->
        when (screen) {
            is NomaScreen.NowPlaying -> {
                isNowPlayingOpen = true
            }
            is NomaScreen.Album, is NomaScreen.Playlist, is NomaScreen.Artist, is NomaScreen.MetadataUtility, is NomaScreen.QueueMaker, is NomaScreen.Equalizer, is NomaScreen.DownloadQueue -> {
                lastDetailScreen = screen
                if (detailStack.lastOrNull() != screen) {
                    detailStack.add(screen)
                }
            }
            else -> {
                detailStack.clear()
                val current = backStack.lastOrNull() as? NomaScreen ?: NomaScreen.Home
                if (current != screen) {
                    slideDirection = if (tabOrder(screen) >= tabOrder(current)) 1 else -1
                    backStack.add(screen)
                    while (backStack.size > 12) {
                        backStack.removeAt(0)
                    }
                }
            }
        }
    }

    // Notification / external request to open the Download Queue (works after onboarding too)
    LaunchedEffect(openDownloadQueueRequest) {
        if (openDownloadQueueRequest) {
            isNowPlayingOpen = false
            navigateTo(NomaScreen.DownloadQueue)
            onDownloadQueueRequestHandled()
        }
    }

    val isAnyOverlayOpen = activeDetailScreen != null || isNowPlayingOpen
    val isCollectionDetail = activeDetailScreen is NomaScreen.Album ||
        activeDetailScreen is NomaScreen.Playlist ||
        activeDetailScreen is NomaScreen.Artist
    val isNonCollectionDetail = activeDetailScreen != null && !isCollectionDetail
    val sharedMiniPlayerSong = if (isCollectionDetail) currentSong else activeSong
    val showSharedMiniPlayer = when {
        isNonCollectionDetail -> false
        isCollectionDetail -> currentSong != null && !isMiniPlayerDismissed
        else -> showMiniPlayer && activeSong != null
    }
    val isBaseDockMerged = isSplitMode && showMiniPlayer && activeSong != null

    Box(modifier = Modifier.fillMaxSize()) {
        // Base tab layer: hidden from accessibility while a full-screen detail or Now Playing overlay is active
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isAnyOverlayOpen) {
                        Modifier.clearAndSetSemantics { hideFromAccessibility() }
                    } else {
                        Modifier
                    }
                )
        ) {
        // Base screens swipe horizontally underneath the stationary top header and bottom navbar
        NavDisplay(
            backStack = backStack,
            onBack = {
                when {
                    isNowPlayingOpen -> isNowPlayingOpen = false
                    detailStack.isNotEmpty() -> popDetailScreen()
                    backStack.size > 1 -> popBackStack()
                }
            },
            transitionSpec = {
                slideInHorizontally(
                    initialOffsetX = { fullWidth -> slideDirection * fullWidth },
                    animationSpec = tween(durationMillis = 190, easing = SheetEasing)
                ) togetherWith slideOutHorizontally(
                    targetOffsetX = { fullWidth -> -slideDirection * fullWidth },
                    animationSpec = tween(durationMillis = 190, easing = SheetEasing)
                )
            },
            popTransitionSpec = {
                slideInHorizontally(
                    initialOffsetX = { fullWidth -> slideDirection * fullWidth },
                    animationSpec = tween(durationMillis = 190, easing = SheetEasing)
                ) togetherWith slideOutHorizontally(
                    targetOffsetX = { fullWidth -> -slideDirection * fullWidth },
                    animationSpec = tween(durationMillis = 190, easing = SheetEasing)
                )
            },
            entryProvider = entryProvider {
                entry<NomaScreen.Home> {
                    HomeScreen(
                        playerViewModel = playerViewModel,
                        onNavigate = navigateTo,
                        listState = homeListState
                    )
                }
                entry<NomaScreen.Search> {
                    SearchPreviewScreen(
                        onNavigate = navigateTo,
                        playerViewModel = playerViewModel,
                        listState = searchListState
                    )
                }
                entry<NomaScreen.Library> {
                    LibraryScreen(
                        playerViewModel = playerViewModel,
                        onNavigate = navigateTo,
                        listState = libraryListState
                    )
                }
                entry<NomaScreen.Profile> {
                    ProfileScreen(
                        onNavigate = navigateTo,
                        playerViewModel = playerViewModel,
                        scrollState = profileScrollState
                    )
                }
                entry<NomaScreen.Settings> {
                    SettingsScreen(
                        onNavigate = navigateTo,
                        playerViewModel = playerViewModel,
                        scrollState = settingsScrollState
                    )
                }
            }
        )

        // Stationary Top Header & Bottom Navbar (never swipe with page transitions)
        NomaTopHeader(
            shrinkFractionProvider = { headerShrinkAnimatable.value },
            statusBarTop = statusBarTop,
            modifier = Modifier.align(Alignment.TopCenter),
            trailingContent = {
                AnimatedVisibility(
                    visible = currentScreen is NomaScreen.Home,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(140))
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { navigateTo(NomaScreen.Profile) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(NomaSurfaceContainer)
                                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.45f), CircleShape),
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
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = currentScreen is NomaScreen.Search,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(140))
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { navigateTo(NomaScreen.DownloadQueue) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(NomaSurfaceContainer)
                                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = "Download queue",
                                tint = NomaOnSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        )

        // Soft bottom fade scrim behind the frosted glass dock so scrolling cards separate cleanly
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(bottomScrimHeight)
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to Color.Transparent,
                            0.45f to NomaBackground.copy(alpha = 0.55f),
                            1.00f to NomaBackground.copy(alpha = 0.92f)
                        )
                    )
                )
        )

        NomaBottomBar(
            currentScreen = currentScreen,
            onNavigate = navigateTo,
            isSplitMode = isSplitMode,
            showMiniPlayer = showMiniPlayer,
            activeSong = activeSong,
            onHomeClick = {
                if (currentScreen is NomaScreen.Home) {
                    coroutineScope.launch {
                        homeListState.animateScrollToItem(0)
                    }
                } else {
                    navigateTo(NomaScreen.Home)
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        )
        }

        // Registered AFTER NavDisplay so system back gesture obeys overlay & tab history priority (LIFO)
        BackHandler(enabled = !isNowPlayingOpen && activeDetailScreen == null && backStack.size > 1) {
            popBackStack()
        }

        // Album / Playlist / Artist detail overlay sheet: swipes up from bottom and slides cleanly back down
        AnimatedVisibility(
            visible = activeDetailScreen != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(durationMillis = 240, easing = SheetEasing)
            ),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(durationMillis = 220, easing = SheetEasing)
            )
        ) {
            BackHandler(enabled = !isNowPlayingOpen && activeDetailScreen != null) {
                popDetailScreen()
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .then(
                        if (isNowPlayingOpen) {
                            Modifier.clearAndSetSemantics { hideFromAccessibility() }
                        } else {
                            Modifier
                        }
                    )
            ) {
                when (val detail = activeDetailScreen ?: lastDetailScreen) {
                    is NomaScreen.Album -> {
                        AlbumScreen(
                            albumName = detail.name,
                            source = if (detail.deezerAlbumId != null) MediaSource.DEEZER else MediaSource.LOCAL,
                            deezerAlbumId = detail.deezerAlbumId,
                            playerViewModel = playerViewModel,
                            onBack = { popDetailScreen() },
                            onOpenNowPlaying = { isNowPlayingOpen = true },
                            onNavigate = navigateTo
                        )
                    }
                    is NomaScreen.Playlist -> {
                        PlaylistScreen(
                            playlistId = detail.playlistId,
                            playerViewModel = playerViewModel,
                            onBack = { popDetailScreen() },
                            onOpenNowPlaying = { isNowPlayingOpen = true },
                            onNavigate = navigateTo
                        )
                    }
                    is NomaScreen.Artist -> {
                        ArtistScreen(
                            artistName = detail.name,
                            source = if (detail.deezerArtistId != null) MediaSource.DEEZER else MediaSource.LOCAL,
                            deezerArtistId = detail.deezerArtistId,
                            playerViewModel = playerViewModel,
                            onBack = { popDetailScreen() },
                            onOpenAlbum = { albumName, albumId ->
                                navigateTo(NomaScreen.Album(albumName, deezerAlbumId = albumId))
                            },
                            onOpenNowPlaying = { isNowPlayingOpen = true },
                            onAcquire = navigateTo
                        )
                    }
                    is NomaScreen.MetadataUtility -> {
                        MetadataUtilityScreen(
                            playerViewModel = playerViewModel,
                            initialSongId = detail.initialSongId,
                            onBack = { popDetailScreen() }
                        )
                    }
                    is NomaScreen.QueueMaker -> {
                        QueueMakerScreen(
                            playerViewModel = playerViewModel,
                            startInBuilder = detail.startInBuilder,
                            onBack = { popDetailScreen() },
                            onOpenNowPlaying = { isNowPlayingOpen = true }
                        )
                    }
                    is NomaScreen.Equalizer -> {
                        EqualizerScreen(
                            playerViewModel = playerViewModel,
                            onBack = { popDetailScreen() }
                        )
                    }
                    is NomaScreen.DownloadQueue -> {
                        DownloadQueueScreen(
                            onBack = { popDetailScreen() },
                            playerViewModel = playerViewModel
                        )
                    }
                    else -> Unit
                }
            }
        }

        // Shared floating mini-player: morphs smoothly between the themed dock pill and dark collection pill
        SharedMiniPlayerOverlay(
            isCollectionMode = isCollectionDetail,
            isBaseSplitMode = isBaseDockMerged,
            visible = showSharedMiniPlayer,
            song = sharedMiniPlayerSong,
            isPlaying = isPlayingState,
            audioOutput = audioOutput,
            onTogglePlayPause = { playerViewModel.togglePlayPause() },
            onSkipNext = { playerViewModel.skipNext() },
            onExpandPlayer = { isNowPlayingOpen = true },
            onDismiss = { playerViewModel.dismissMiniPlayer() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
                .then(
                    if (isNowPlayingOpen) {
                        Modifier.clearAndSetSemantics { hideFromAccessibility() }
                    } else {
                        Modifier
                    }
                )
        )

        // Seamless full-screen Now Playing overlay sheet
        AnimatedVisibility(
            visible = isNowPlayingOpen,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(durationMillis = 240, easing = SheetEasing)
            ),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(durationMillis = 220, easing = SheetEasing)
            )
        ) {
            BackHandler(enabled = isNowPlayingOpen) {
                isNowPlayingOpen = false
            }
            NowPlayingScreen(
                playerViewModel = playerViewModel,
                onBack = { isNowPlayingOpen = false },
                onOpenQueue = {
                    isNowPlayingOpen = false
                    navigateTo(NomaScreen.QueueMaker(startInBuilder = false))
                },
                onNavigate = { target ->
                    isNowPlayingOpen = false
                    navigateTo(target)
                }
            )
        }
    }
}
