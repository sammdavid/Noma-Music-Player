package com.example.noma.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.noma.NomaScreen
import com.example.noma.data.DeezerAlbumSummary
import com.example.noma.data.DeezerArtistSummary
import com.example.noma.data.DeezerDiscoveryRepository
import com.example.noma.data.DeezerSearchAllResult
import com.example.noma.data.OnlineSearchHistoryRepository
import com.example.noma.data.RecommendedTrack
import com.example.noma.data.SearchHistoryItem
import com.example.noma.data.SearchHistoryType
import com.example.noma.data.acquire.AcquireTarget
import com.example.noma.data.acquire.AcquisitionManager
import com.example.noma.player.PlayerViewModel
import com.example.noma.ui.acquire.toDownloadQueue
import com.example.noma.ui.components.OnlinePreviewTrackRow
import com.example.noma.ui.components.nomaLightShadow
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.PlusJakartaSansFamily
import com.example.noma.ui.theme.currentNomaThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SearchHorizontalMargin = 20.dp

private enum class OnlineSearchTab(val label: String) {
    ALL("All"),
    TRACKS("Tracks"),
    ALBUMS("Albums"),
    ARTISTS("Artists")
}

@Composable
fun SearchPreviewScreen(
    onNavigate: (NomaScreen) -> Unit = {},
    playerViewModel: PlayerViewModel? = null,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()

    val previewTrackId by playerViewModel?.previewTrackId?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(null) }
    val previewProgress by playerViewModel?.previewProgress?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(0f) }
    val isPreviewBuffering by playerViewModel?.isPreviewBuffering?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(false) }

    var query by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableStateOf(OnlineSearchTab.ALL) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var immediateTrigger by remember { mutableIntStateOf(0) }

    // Empty-state data: recently viewed artists, albums and tracks (persisted locally)
    var historyItems by remember {
        mutableStateOf(OnlineSearchHistoryRepository.getRecentItems(context))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                historyItems = OnlineSearchHistoryRepository.getRecentItems(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Search results per mode
    var allResult by remember { mutableStateOf<DeezerSearchAllResult?>(null) }
    var pagedTracks by remember { mutableStateOf<List<RecommendedTrack>>(emptyList()) }
    var tracksNextIndex by remember { mutableStateOf<Int?>(null) }
    var pagedAlbums by remember { mutableStateOf<List<DeezerAlbumSummary>>(emptyList()) }
    var albumsNextIndex by remember { mutableStateOf<Int?>(null) }
    var pagedArtists by remember { mutableStateOf<List<DeezerArtistSummary>>(emptyList()) }
    var artistsNextIndex by remember { mutableStateOf<Int?>(null) }

    var isSearching by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            playerViewModel?.stopPreview()
        }
    }

    // Scroll-to-merge dock behavior matching Home & Library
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

    // Debounced, cancellable search pipeline (automatically cancels in-flight HTTP calls on query/tab change)
    LaunchedEffect(query, selectedTab, immediateTrigger) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            allResult = null
            pagedTracks = emptyList()
            tracksNextIndex = null
            pagedAlbums = emptyList()
            albumsNextIndex = null
            pagedArtists = emptyList()
            artistsNextIndex = null
            isSearching = false
            isLoadingMore = false
            hasSearched = false
            return@LaunchedEffect
        }

        // 380ms debounce while typing; skip delay when submitted explicitly or switching tabs
        if (immediateTrigger == 0) {
            delay(380L)
        }

        isSearching = true
        isLoadingMore = false
        when (selectedTab) {
            OnlineSearchTab.ALL -> {
                val res = DeezerDiscoveryRepository.searchAll(trimmed)
                allResult = res
            }
            OnlineSearchTab.TRACKS -> {
                val page = DeezerDiscoveryRepository.searchTracksPage(trimmed, index = 0, limit = 20)
                pagedTracks = page.items
                tracksNextIndex = page.nextIndex
            }
            OnlineSearchTab.ALBUMS -> {
                val page = DeezerDiscoveryRepository.searchAlbumsPage(trimmed, index = 0, limit = 20)
                pagedAlbums = page.items
                albumsNextIndex = page.nextIndex
            }
            OnlineSearchTab.ARTISTS -> {
                val page = DeezerDiscoveryRepository.searchArtistsPage(trimmed, index = 0, limit = 20)
                pagedArtists = page.items
                artistsNextIndex = page.nextIndex
            }
        }
        isSearching = false
        hasSearched = true
    }

    fun loadMoreCurrentTab() {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || isLoadingMore || isSearching) return
        when (selectedTab) {
            OnlineSearchTab.TRACKS -> {
                val next = tracksNextIndex ?: return
                isLoadingMore = true
                coroutineScope.launch {
                    val page = DeezerDiscoveryRepository.searchTracksPage(trimmed, index = next, limit = 20)
                    pagedTracks = (pagedTracks + page.items).distinctBy { it.id }
                    tracksNextIndex = page.nextIndex
                    isLoadingMore = false
                }
            }
            OnlineSearchTab.ALBUMS -> {
                val next = albumsNextIndex ?: return
                isLoadingMore = true
                coroutineScope.launch {
                    val page = DeezerDiscoveryRepository.searchAlbumsPage(trimmed, index = next, limit = 20)
                    pagedAlbums = (pagedAlbums + page.items).distinctBy { it.id }
                    albumsNextIndex = page.nextIndex
                    isLoadingMore = false
                }
            }
            OnlineSearchTab.ARTISTS -> {
                val next = artistsNextIndex ?: return
                isLoadingMore = true
                coroutineScope.launch {
                    val page = DeezerDiscoveryRepository.searchArtistsPage(trimmed, index = next, limit = 20)
                    pagedArtists = (pagedArtists + page.items).distinctBy { it.id }
                    artistsNextIndex = page.nextIndex
                    isLoadingMore = false
                }
            }
            OnlineSearchTab.ALL -> Unit
        }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val trimmedQuery = query.trim()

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
            // ── Search Bar, Filter Dropdown & Download Queue ──────────────────
            item(key = "online_search_bar") {
                val searchCardBorder = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
                    Color.Black.copy(alpha = 0.08f)
                } else {
                    NomaOutlineVariant.copy(alpha = 0.35f)
                }
                val placeholderText = when (selectedTab) {
                    OnlineSearchTab.ALL -> "Search music..."
                    OnlineSearchTab.TRACKS -> "Search tracks..."
                    OnlineSearchTab.ALBUMS -> "Search albums..."
                    OnlineSearchTab.ARTISTS -> "Search artists..."
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SearchHorizontalMargin),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = {
                                immediateTrigger = 0
                                query = it
                            },
                            textStyle = TextStyle(
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 13.sp,
                                color = NomaOnSurface
                            ),
                            placeholder = {
                                Text(
                                    text = placeholderText,
                                    fontFamily = PlusJakartaSansFamily,
                                    color = NomaOnSurfaceVariant,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 12.dp)
                                ) {
                                    Box {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { showFilterMenu = true }
                                                .padding(horizontal = 4.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = selectedTab.label,
                                                fontFamily = PlusJakartaSansFamily,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = NomaOnSurface
                                            )
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = "Search filter",
                                                tint = NomaOnSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }

                                        DropdownMenu(
                                            expanded = showFilterMenu,
                                            onDismissRequest = { showFilterMenu = false },
                                            containerColor = NomaBackground,
                                            shape = RoundedCornerShape(16.dp),
                                            border = BorderStroke(1.dp, searchCardBorder)
                                        ) {
                                            OnlineSearchTab.entries.forEach { tab ->
                                                val isSelected = selectedTab == tab
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = tab.label,
                                                            fontFamily = PlusJakartaSansFamily,
                                                            fontSize = 13.sp,
                                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                            color = if (isSelected) NomaOnSurface else NomaOnSurfaceVariant
                                                        )
                                                    },
                                                    trailingIcon = if (isSelected) {
                                                        {
                                                            Icon(
                                                                imageVector = Icons.Default.Check,
                                                                contentDescription = null,
                                                                tint = NomaOnSurface,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    } else {
                                                        null
                                                    },
                                                    onClick = {
                                                        showFilterMenu = false
                                                        if (selectedTab != tab) {
                                                            selectedTab = tab
                                                            if (trimmedQuery.isNotEmpty()) {
                                                                immediateTrigger++
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = NomaOnSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            trailingIcon = if (query.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = {
                                            query = ""
                                            playerViewModel?.stopPreview()
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Clear search",
                                            tint = NomaOnSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    keyboardController?.hide()
                                    immediateTrigger++
                                }
                            ),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = NomaCardSurface,
                                unfocusedContainerColor = NomaCardSurface,
                                focusedBorderColor = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
                                    NomaOnSurface.copy(alpha = 0.35f)
                                } else {
                                    NomaOutlineVariant.copy(alpha = 0.65f)
                                },
                                unfocusedBorderColor = searchCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .nomaLightShadow(RoundedCornerShape(16.dp), elevation = 4.dp)
                        )

                        // Quick entry to Download Queue
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .nomaLightShadow(RoundedCornerShape(16.dp), elevation = 4.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(NomaCardSurface)
                                .border(0.75.dp, searchCardBorder, RoundedCornerShape(16.dp))
                                .clickable { onNavigate(NomaScreen.DownloadQueue) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Downloading,
                                contentDescription = "Open Download Queue",
                                tint = NomaOnSurface,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // ── EMPTY STATE: Last Viewed Artists, Albums & Tracks ────────────
            if (trimmedQuery.isEmpty()) {
                if (historyItems.isNotEmpty()) {
                    item(key = "history_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SearchHorizontalMargin),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Recently Viewed",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = NomaOnSurface
                            )
                            Text(
                                text = "Clear",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = NomaOnSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        historyItems = OnlineSearchHistoryRepository.clear(context)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    items(
                        items = historyItems,
                        key = { item -> "history_${item.type.name}_${item.id}" }
                    ) { item ->
                        OnlineHistoryRow(
                            item = item,
                            showDivider = item != historyItems.last(),
                            onClick = {
                                keyboardController?.hide()
                                when (item.type) {
                                    SearchHistoryType.ARTIST -> onNavigate(
                                        NomaScreen.Artist(
                                            name = item.title,
                                            deezerArtistId = item.id
                                        )
                                    )
                                    SearchHistoryType.ALBUM -> onNavigate(
                                        NomaScreen.Album(
                                            name = item.title,
                                            deezerAlbumId = item.id
                                        )
                                    )
                                    SearchHistoryType.TRACK -> {
                                        AcquisitionManager.enqueue(
                                            context,
                                            AcquireTarget(
                                                deezerTrackId = item.id,
                                                title = item.title,
                                                artist = item.artist,
                                                album = item.album,
                                                durationSec = item.durationSec,
                                                coverUrl = item.coverUrl
                                            )
                                        )
                                        onNavigate(NomaScreen.DownloadQueue)
                                    }
                                }
                            }
                        )
                    }
                } else {
                    item(key = "history_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SearchHorizontalMargin, vertical = 42.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = NomaOnSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No recently viewed music yet",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaOnSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Search for an artist, album, or track and it will appear here.",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 12.sp,
                                color = NomaOnSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else if (isSearching) {
                item(key = "search_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 52.dp),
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
                when (selectedTab) {
                    OnlineSearchTab.ALL -> {
                        val res = allResult
                        val hasAny = res != null && (res.tracks.isNotEmpty() || res.artists.isNotEmpty() || res.albums.isNotEmpty())
                        if (!hasAny && hasSearched) {
                            item(key = "all_empty") {
                                EmptySearchResultsMessage()
                            }
                        } else if (res != null) {
                            // ── Grouped Capped Artists ────────────────────────
                            if (res.artists.isNotEmpty()) {
                                item(key = "all_artists_section") {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        DiscoverySectionHeader(
                                            title = "Artists",
                                            actionLabel = "View All",
                                            onActionClick = {
                                                selectedTab = OnlineSearchTab.ARTISTS
                                                immediateTrigger++
                                            }
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = SearchHorizontalMargin),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            items(res.artists.take(6), key = { "all_artist_${it.id}" }) { artist ->
                                                OnlineArtistCard(
                                                    artist = artist,
                                                    onClick = {
                                                        keyboardController?.hide()
                                                        OnlineSearchHistoryRepository.recordArtist(context, artist)
                                                        onNavigate(
                                                            NomaScreen.Artist(
                                                                name = artist.name,
                                                                deezerArtistId = artist.id
                                                            )
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(22.dp))
                                    }
                                }
                            }

                            // ── Grouped Capped Tracks ─────────────────────────
                            if (res.tracks.isNotEmpty()) {
                                val cappedTracks = res.tracks.take(5)
                                item(key = "all_tracks_header") {
                                    DiscoverySectionHeader(
                                        title = "Tracks",
                                        actionLabel = "View All",
                                        onActionClick = {
                                            selectedTab = OnlineSearchTab.TRACKS
                                            immediateTrigger++
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                                itemsIndexed(
                                    items = cappedTracks,
                                    key = { idx, t -> "all_track_${t.id}_$idx" }
                                ) { idx, track ->
                                    val isPreviewing = previewTrackId == track.id
                                    val isNextPreviewing = idx < cappedTracks.lastIndex && previewTrackId == cappedTracks[idx + 1].id
                                    OnlinePreviewTrackRow(
                                        track = track,
                                        isPreviewing = isPreviewing,
                                        previewProgress = if (isPreviewing) previewProgress else 0f,
                                        isBuffering = isPreviewing && isPreviewBuffering,
                                        showDivider = idx < cappedTracks.lastIndex && !isPreviewing && !isNextPreviewing,
                                        onTogglePreview = {
                                            historyItems = OnlineSearchHistoryRepository.recordTrack(context, track)
                                            playerViewModel?.togglePreview(track)
                                        },
                                        onAcquire = {
                                            keyboardController?.hide()
                                            historyItems = OnlineSearchHistoryRepository.recordTrack(context, track)
                                            onNavigate(track.toDownloadQueue(context))
                                        }
                                    )
                                }
                                item(key = "all_tracks_spacer") {
                                    Spacer(modifier = Modifier.height(20.dp))
                                }
                            }

                            // ── Grouped Capped Albums ─────────────────────────
                            if (res.albums.isNotEmpty()) {
                                item(key = "all_albums_section") {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        DiscoverySectionHeader(
                                            title = "Albums",
                                            actionLabel = "View All",
                                            onActionClick = {
                                                selectedTab = OnlineSearchTab.ALBUMS
                                                immediateTrigger++
                                            }
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = SearchHorizontalMargin),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            items(res.albums.take(6), key = { "all_album_${it.id}" }) { album ->
                                                OnlineAlbumShelfCard(
                                                    album = album,
                                                    onClick = {
                                                        keyboardController?.hide()
                                                        OnlineSearchHistoryRepository.recordAlbum(context, album)
                                                        onNavigate(
                                                            NomaScreen.Album(
                                                                name = album.title,
                                                                deezerAlbumId = album.id
                                                            )
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OnlineSearchTab.TRACKS -> {
                        if (pagedTracks.isEmpty() && hasSearched) {
                            item(key = "tracks_empty") { EmptySearchResultsMessage() }
                        } else {
                            itemsIndexed(
                                items = pagedTracks,
                                key = { idx, t -> "tab_track_${t.id}_$idx" }
                            ) { idx, track ->
                                val isPreviewing = previewTrackId == track.id
                                val isNextPreviewing = idx < pagedTracks.lastIndex && previewTrackId == pagedTracks[idx + 1].id
                                OnlinePreviewTrackRow(
                                    track = track,
                                    isPreviewing = isPreviewing,
                                    previewProgress = if (isPreviewing) previewProgress else 0f,
                                    isBuffering = isPreviewing && isPreviewBuffering,
                                    showDivider = idx < pagedTracks.lastIndex && !isPreviewing && !isNextPreviewing,
                                    onTogglePreview = {
                                        historyItems = OnlineSearchHistoryRepository.recordTrack(context, track)
                                        playerViewModel?.togglePreview(track)
                                    },
                                    onAcquire = {
                                        keyboardController?.hide()
                                        historyItems = OnlineSearchHistoryRepository.recordTrack(context, track)
                                        onNavigate(track.toDownloadQueue(context))
                                    }
                                )
                            }
                            if (tracksNextIndex != null) {
                                item(key = "tracks_load_more") {
                                    PaginationFooter(
                                        isLoading = isLoadingMore,
                                        onLoadMore = { loadMoreCurrentTab() }
                                    )
                                }
                            }
                        }
                    }

                    OnlineSearchTab.ALBUMS -> {
                        if (pagedAlbums.isEmpty() && hasSearched) {
                            item(key = "albums_empty") { EmptySearchResultsMessage() }
                        } else {
                            itemsIndexed(
                                items = pagedAlbums,
                                key = { idx, a -> "tab_album_${a.id}_$idx" }
                            ) { idx, album ->
                                OnlineAlbumListRow(
                                    album = album,
                                    showDivider = idx < pagedAlbums.lastIndex,
                                    onClick = {
                                        keyboardController?.hide()
                                        OnlineSearchHistoryRepository.recordAlbum(context, album)
                                        onNavigate(
                                            NomaScreen.Album(
                                                name = album.title,
                                                deezerAlbumId = album.id
                                            )
                                        )
                                    }
                                )
                            }
                            if (albumsNextIndex != null) {
                                item(key = "albums_load_more") {
                                    PaginationFooter(
                                        isLoading = isLoadingMore,
                                        onLoadMore = { loadMoreCurrentTab() }
                                    )
                                }
                            }
                        }
                    }

                    OnlineSearchTab.ARTISTS -> {
                        if (pagedArtists.isEmpty() && hasSearched) {
                            item(key = "artists_empty") { EmptySearchResultsMessage() }
                        } else {
                            itemsIndexed(
                                items = pagedArtists,
                                key = { idx, a -> "tab_artist_${a.id}_$idx" }
                            ) { idx, artist ->
                                OnlineArtistListRow(
                                    artist = artist,
                                    showDivider = idx < pagedArtists.lastIndex,
                                    onClick = {
                                        keyboardController?.hide()
                                        OnlineSearchHistoryRepository.recordArtist(context, artist)
                                        onNavigate(
                                            NomaScreen.Artist(
                                                name = artist.name,
                                                deezerArtistId = artist.id
                                            )
                                        )
                                    }
                                )
                            }
                            if (artistsNextIndex != null) {
                                item(key = "artists_load_more") {
                                    PaginationFooter(
                                        isLoading = isLoadingMore,
                                        onLoadMore = { loadMoreCurrentTab() }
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

@Composable
private fun DiscoverySectionHeader(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SearchHorizontalMargin),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = NomaOnSurface
        )
        if (actionLabel != null && onActionClick != null) {
            Text(
                text = actionLabel,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaOnSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun OnlineHistoryRow(
    item: SearchHistoryItem,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = SearchHorizontalMargin, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(if (item.type == SearchHistoryType.ARTIST) CircleShape else RoundedCornerShape(10.dp))
                    .background(NomaSurfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                if (item.coverUrl != null) {
                    AsyncImage(
                        model = item.coverUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = when (item.type) {
                            SearchHistoryType.ARTIST -> Icons.Default.Person
                            SearchHistoryType.ALBUM -> Icons.Default.Album
                            SearchHistoryType.TRACK -> Icons.Default.MusicNote
                        },
                        contentDescription = null,
                        tint = NomaOnSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val subtitle = buildList {
                    when (item.type) {
                        SearchHistoryType.ARTIST -> add("Artist")
                        SearchHistoryType.ALBUM -> {
                            add("Album")
                            if (item.artist.isNotBlank()) add(item.artist)
                        }
                        SearchHistoryType.TRACK -> {
                            add("Track")
                            if (item.artist.isNotBlank()) add(item.artist)
                        }
                    }
                }.joinToString(" · ")
                Text(
                    text = subtitle,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = NomaOnSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SearchHorizontalMargin)
                    .height(0.6.dp)
                    .background(NomaOutlineVariant.copy(alpha = 0.28f))
            )
        }
    }
}

@Composable
private fun OnlineArtistCard(
    artist: DeezerArtistSummary,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(NomaSurfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            if (artist.pictureUrl != null) {
                AsyncImage(
                    model = artist.pictureUrl,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = artist.name,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        val fans = DeezerDiscoveryRepository.formatFanCount(artist.fanCount)
        if (fans.isNotEmpty()) {
            Text(
                text = fans,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 10.5.sp,
                color = NomaOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun OnlineAlbumShelfCard(
    album: DeezerAlbumSummary,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(136.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(NomaSurfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            if (album.coverUrl != null) {
                AsyncImage(
                    model = album.coverUrl,
                    contentDescription = album.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Album,
                    contentDescription = null,
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = album.title,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = album.artistName,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 11.5.sp,
            color = NomaOnSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OnlineAlbumListRow(
    album: DeezerAlbumSummary,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = SearchHorizontalMargin, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(NomaSurfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                if (album.coverUrl != null) {
                    AsyncImage(
                        model = album.coverUrl,
                        contentDescription = album.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Album,
                        contentDescription = null,
                        tint = NomaOnSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = album.title,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val subtitle = buildList {
                    add(album.artistName)
                    add(album.recordType)
                    if (album.trackCount > 0) add("${album.trackCount} tracks")
                }.joinToString(" · ")
                Text(
                    text = subtitle,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = NomaOnSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SearchHorizontalMargin)
                    .height(0.6.dp)
                    .background(NomaOutlineVariant.copy(alpha = 0.28f))
            )
        }
    }
}

@Composable
private fun OnlineArtistListRow(
    artist: DeezerArtistSummary,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = SearchHorizontalMargin, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(NomaSurfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                if (artist.pictureUrl != null) {
                    AsyncImage(
                        model = artist.pictureUrl,
                        contentDescription = artist.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = NomaOnSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artist.name,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = buildList {
                    val fans = DeezerDiscoveryRepository.formatFanCount(artist.fanCount)
                    if (fans.isNotEmpty()) add(fans)
                    if (artist.albumCount > 0) {
                        add("${artist.albumCount} ${if (artist.albumCount == 1) "release" else "releases"}")
                    }
                }.joinToString(" · ")
                if (subtitle.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        color = NomaOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = NomaOnSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SearchHorizontalMargin)
                    .height(0.6.dp)
                    .background(NomaOutlineVariant.copy(alpha = 0.28f))
            )
        }
    }
}

@Composable
private fun PaginationFooter(
    isLoading: Boolean,
    onLoadMore: () -> Unit
) {
    LaunchedEffect(Unit) {
        onLoadMore()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = NomaOnSurface,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Text(
                text = "Load more",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaOnSurface,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NomaCardSurface)
                    .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), CircleShape)
                    .clickable(onClick = onLoadMore)
                    .padding(horizontal = 20.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
private fun EmptySearchResultsMessage() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SearchHorizontalMargin, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "No results found",
            fontFamily = PlusJakartaSansFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Try a different keyword or check your internet connection.",
            fontFamily = PlusJakartaSansFamily,
            fontSize = 12.sp,
            color = NomaOnSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
