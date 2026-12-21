package com.example.noma.ui.library

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.noma.NomaScreen
import com.example.noma.data.ArtistImageRepository
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.data.formattedDuration
import com.example.noma.data.primaryArtistNames
import com.example.noma.data.sortedByAlbumTrackOrder
import com.example.noma.data.splitArtistNames
import kotlinx.coroutines.launch
import com.example.noma.player.PlayerViewModel
import com.example.noma.player.RecentlyPlayedType
import com.example.noma.ui.components.AnimatedEqualizerBars
import com.example.noma.ui.components.TrackArtwork
import com.example.noma.ui.components.TrackOptionsBottomSheet
import com.example.noma.ui.components.nomaLightShadow
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaPrimary
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaSurfaceHigh
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.PlusJakartaSansFamily
import com.example.noma.ui.theme.currentNomaThemeMode

private val HorizontalMargin = 20.dp
private val HomeCardBackground: Color get() = NomaCardSurface
private val HomeCardBorder: Color
    get() = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
        Color.Black.copy(alpha = 0.08f)
    } else {
        NomaOutlineVariant.copy(alpha = 0.35f)
    }

private data class LibraryPlaylist(
    val id: String,
    val title: String,
    val songs: List<Song>,
    val customCoverUri: android.net.Uri? = null,
    val isUserCreated: Boolean = false
)

private data class LibraryGenre(
    val name: String,
    val songs: List<Song>
)

private data class MorphSleeveItem(
    val id: String,
    val artworkUri: android.net.Uri?,
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
    val remoteImageUrl: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onNavigate: (NomaScreen) -> Unit,
    playerViewModel: PlayerViewModel? = null,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val songs by playerViewModel?.songs?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val savedRecentlyPlayed by playerViewModel?.recentlyPlayed?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val userPlaylists by playerViewModel?.userPlaylists?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val favoriteSongIds by playerViewModel?.favoriteSongIds?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val currentSong by playerViewModel?.currentSong?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }
    val isPlaying by playerViewModel?.isPlaying?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }

    var showPlaylistSheet by remember { mutableStateOf(false) }
    var isCreatingPlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var trackPickerQuery by remember { mutableStateOf("") }
    val selectedTrackIds = remember { mutableStateListOf<Long>() }
    var playlistPendingDelete by remember { mutableStateOf<LibraryPlaylist?>(null) }
    var selectedTrackForOptions by remember { mutableStateOf<Song?>(null) }

    val m3u8PickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            playerViewModel?.importM3u8Playlist(uri) { name, matched, total ->
                val message = when {
                    name == null -> "Could not read playlist file"
                    matched > 0 -> "Imported \"$name\" ($matched/$total tracks)"
                    else -> "No matching local tracks found in \"$name\""
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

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

    var searchQuery by remember { mutableStateOf("") }
    var selectedCodec by remember { mutableStateOf("All") }
    var selectedFilter by remember { mutableStateOf("All") }
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val codecs = remember { listOf("All", "FLAC", "MP3", "AAC", "WAV", "OGG", "OPUS") }

    val playlistRecency = remember(savedRecentlyPlayed) {
        buildMap<String, Long> {
            savedRecentlyPlayed.forEach { entry ->
                if (entry.type == RecentlyPlayedType.PLAYLIST && !entry.collectionName.isNullOrBlank()) {
                    val prev = this[entry.collectionName] ?: 0L
                    if (entry.playedAtMs > prev) this[entry.collectionName] = entry.playedAtMs
                }
            }
        }
    }

    val albumRecency = remember(savedRecentlyPlayed) {
        buildMap<String, Long> {
            savedRecentlyPlayed.forEach { entry ->
                val albumKey = if (entry.type == RecentlyPlayedType.ALBUM && !entry.collectionName.isNullOrBlank()) {
                    entry.collectionName
                } else {
                    entry.song.album.takeIf { it.isNotBlank() }
                }
                if (albumKey != null) {
                    val prev = this[albumKey] ?: 0L
                    if (entry.playedAtMs > prev) this[albumKey] = entry.playedAtMs
                }
            }
        }
    }

    val songRecency = remember(savedRecentlyPlayed) {
        buildMap<Long, Long> {
            savedRecentlyPlayed.forEach { entry ->
                val prev = this[entry.song.id] ?: 0L
                if (entry.playedAtMs > prev) this[entry.song.id] = entry.playedAtMs
            }
        }
    }

    val codecAndGenreSongs = remember(songs, selectedCodec, selectedGenre) {
        songs.filter { song ->
            val matchesCodec = selectedCodec == "All" || song.codec.equals(selectedCodec, ignoreCase = true)
            val matchesGenre = selectedGenre == null || (song.genre?.equals(selectedGenre, ignoreCase = true) == true)
            matchesCodec && matchesGenre
        }
    }

    val filteredSongs = remember(codecAndGenreSongs, searchQuery, songRecency) {
        val query = searchQuery.trim()
        codecAndGenreSongs.filter { song ->
            query.isEmpty() ||
                song.title.contains(query, ignoreCase = true) ||
                song.artist.contains(query, ignoreCase = true)
        }.sortedWith(
            compareByDescending<Song> { songRecency[it.id] ?: 0L }
                .thenBy { it.title.lowercase() }
        )
    }

    val playlists = remember(songs, savedRecentlyPlayed, userPlaylists, favoriteSongIds, searchQuery, selectedCodec, selectedGenre, playlistRecency) {
        val songMap = songs.associateBy { it.id }
        val query = searchQuery.trim()
        val base = buildList {
            val favoriteSongs = favoriteSongIds.mapNotNull { songMap[it] }
            add(LibraryPlaylist("smart_favorites", "Favorites", favoriteSongs))
            userPlaylists.forEach { userPl ->
                val resolved = userPl.songIds.mapNotNull { songMap[it] }
                add(
                    LibraryPlaylist(
                        id = userPl.id,
                        title = userPl.name,
                        songs = resolved,
                        customCoverUri = userPl.coverUri?.let { android.net.Uri.parse(it) },
                        isUserCreated = true
                    )
                )
            }
            val recentSongs = savedRecentlyPlayed.map { it.song }.distinctBy { it.id }
            if (recentSongs.isNotEmpty()) {
                add(LibraryPlaylist("smart_recent", "Recently Played", recentSongs))
            }
        }
        base.filter { pl ->
            val matchesQuery = query.isEmpty() ||
                pl.title.contains(query, ignoreCase = true)
            val matchesCodec = selectedCodec == "All" ||
                pl.songs.any { it.codec.equals(selectedCodec, ignoreCase = true) }
            val matchesGenre = selectedGenre == null ||
                pl.songs.any { it.genre?.equals(selectedGenre, ignoreCase = true) == true }
            matchesQuery && matchesCodec && matchesGenre
        }.sortedByDescending { playlistRecency[it.title] ?: 0L }
    }

    val albumsList = remember(codecAndGenreSongs, searchQuery, albumRecency) {
        val query = searchQuery.trim()
        codecAndGenreSongs
            .filter { it.album.isNotBlank() }
            .groupBy { it.album }
            .entries
            .filter { it.value.size > 3 }
            .filter { (albumName, albumSongs) ->
                query.isEmpty() ||
                    albumName.contains(query, ignoreCase = true) ||
                    albumSongs.any { it.artist.contains(query, ignoreCase = true) }
            }
            .sortedWith(
                compareByDescending<Map.Entry<String, List<Song>>> { albumRecency[it.key] ?: 0L }
                    .thenBy { it.key.lowercase() }
            )
            .map { it.key to it.value.sortedByAlbumTrackOrder() }
    }

    val artistsList = remember(codecAndGenreSongs, searchQuery) {
        val query = searchQuery.trim()
        val grouped = LinkedHashMap<String, Pair<String, MutableList<Song>>>()
        codecAndGenreSongs.forEach { song ->
            val names = primaryArtistNames(song.artist)
            names.forEach { name ->
                val key = name.lowercase()
                val existing = grouped[key]
                if (existing == null) {
                    grouped[key] = name to mutableListOf(song)
                } else {
                    existing.second.add(song)
                }
            }
        }
        grouped.values
            .filter { (artistName, _) ->
                query.isEmpty() || artistName.contains(query, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<Pair<String, MutableList<Song>>> { it.second.size }
                    .thenBy { it.first.lowercase() }
            )
            .map { it.first to it.second.toList() }
    }

    val artistFallbackArtworks = remember(artistsList) {
        val usedUris = HashSet<android.net.Uri>()
        buildMap<String, android.net.Uri?> {
            artistsList.forEach { (artistName, artistSongs) ->
                val key = artistName.trim().lowercase()
                val preferredSongs = artistSongs.sortedByDescending { song ->
                    val isSolePrimary = primaryArtistNames(song.artist).size == 1
                    val matchesAlbumArtist = song.albumArtist?.let { aa ->
                        splitArtistNames(aa).any { it.equals(artistName, ignoreCase = true) }
                    } == true
                    (if (isSolePrimary) 2 else 0) + (if (matchesAlbumArtist) 1 else 0)
                }
                val candidateUris = preferredSongs.mapNotNull { it.albumArtUri }.distinct()
                val picked = candidateUris.firstOrNull { it !in usedUris } ?: candidateUris.firstOrNull()
                if (picked != null) {
                    usedUris.add(picked)
                }
                put(key, picked)
            }
        }
    }

    val artistSamplesByKey = remember(songs) {
        val grouped = HashMap<String, MutableList<Song>>()
        val names = LinkedHashMap<String, String>()
        songs.forEach { song ->
            primaryArtistNames(song.artist).forEach { name ->
                val key = name.trim().lowercase()
                if (key.isNotEmpty()) {
                    names.putIfAbsent(key, name)
                    grouped.getOrPut(key) { mutableListOf() }.add(song)
                }
            }
        }
        // Order by descending song count so top shelf artists resolve portraits first,
        // and prioritize solo tracks per artist for cleaner Deezer disambiguation.
        names.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, String>> { grouped[it.key]?.size ?: 0 }
                    .thenBy { it.value.lowercase() }
            )
            .associate { (key, canonicalName) ->
                val artistSongs = grouped[key].orEmpty()
                val samples = artistSongs
                    .sortedByDescending { song -> if (primaryArtistNames(song.artist).size == 1) 1 else 0 }
                    .take(5)
                key to (canonicalName to samples)
            }
    }

    // Fetch & cache Deezer artist portraits for circular avatars (falls back to album art when offline)
    val artistCacheVersion by ArtistImageRepository.cacheVersion.collectAsStateWithLifecycle()
    val artistPortraits = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(artistSamplesByKey) {
        ArtistImageRepository.preloadCache(context)
        artistSamplesByKey.forEach { (key, pair) ->
            if (key !in artistPortraits) {
                ArtistImageRepository.getCached(context, pair.first)?.let { artistPortraits[key] = it }
            }
        }
        artistSamplesByKey.forEach { (key, pair) ->
            if (key !in artistPortraits) {
                launch {
                    val url = ArtistImageRepository.getArtistImageUrl(context, pair.first, pair.second)
                    if (url != null) {
                        artistPortraits[key] = url
                    }
                }
            }
        }
    }

    val genresList = remember(songs) {
        val tagged = songs
            .filter { !it.genre.isNullOrBlank() }
            .groupBy { it.genre!!.trim() }
            .entries
            .sortedByDescending { it.value.size }
            .map { LibraryGenre(it.key, it.value) }

        if (tagged.isNotEmpty()) {
            tagged
        } else {
            buildList {
                val lossless = songs.filter { it.codec in setOf("FLAC", "WAV", "ALAC", "DSD") }
                if (lossless.isNotEmpty()) add(LibraryGenre("Lossless", lossless))
                val mp3 = songs.filter { it.codec == "MP3" }
                if (mp3.isNotEmpty()) add(LibraryGenre("MP3", mp3))
                val aac = songs.filter { it.codec in setOf("AAC", "OGG", "OPUS") }
                if (aac.isNotEmpty()) add(LibraryGenre("Compressed", aac))
                if (songs.isNotEmpty()) add(LibraryGenre("All Music", songs))
            }
        }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val isSearchOrSubFilterActive = searchQuery.isNotBlank() || selectedCodec != "All" || selectedGenre != null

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
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ── 1. Search Bar & Filter Trigger ──────────────────────────────
            item(key = "search_and_chips") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = HorizontalMargin),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 13.sp,
                                color = NomaOnSurface
                            ),
                            placeholder = {
                                Text(
                                    text = "Search library...",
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
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { showFilterSheet = true }
                                            .padding(horizontal = 4.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = if (selectedCodec != "All" && selectedFilter == "All") {
                                                selectedCodec
                                            } else {
                                                selectedFilter
                                            },
                                            fontFamily = PlusJakartaSansFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = NomaOnSurface
                                        )
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Open library filters",
                                            tint = NomaOnSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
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
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = { searchQuery = "" },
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
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = HomeCardBackground,
                                unfocusedContainerColor = HomeCardBackground,
                                focusedBorderColor = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
                                    NomaOnSurface.copy(alpha = 0.35f)
                                } else {
                                    NomaOutlineVariant.copy(alpha = 0.65f)
                                },
                                unfocusedBorderColor = HomeCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .nomaLightShadow(RoundedCornerShape(16.dp), elevation = 4.dp)
                        )

                        // Quick entry to Queue Maker
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .nomaLightShadow(RoundedCornerShape(16.dp), elevation = 4.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(HomeCardBackground)
                                .border(0.75.dp, HomeCardBorder, RoundedCornerShape(16.dp))
                                .clickable { onNavigate(NomaScreen.QueueMaker(startInBuilder = true)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = "Open Queue Maker",
                                tint = NomaOnSurface,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    if (selectedGenre != null) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = HorizontalMargin, vertical = 8.dp)
                                .clip(CircleShape)
                                .background(NomaSurfaceContainer)
                                .clickable { selectedGenre = null }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Genre: $selectedGenre",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = NomaOnSurface
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear genre",
                                tint = NomaOnSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // ── 2. Playlists Shelf <-> Grid Morph ──────────────────────────
            if ((selectedFilter == "All" || selectedFilter == "Playlists") &&
                (playlists.isNotEmpty() || selectedFilter == "Playlists" || !isSearchOrSubFilterActive)
            ) {
                val isPlaylistGrid = selectedFilter == "Playlists"
                if (playlists.isNotEmpty() || !isSearchOrSubFilterActive) {
                    item(key = "playlists_section") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LibrarySectionHeader(
                                title = "Playlists",
                                count = playlists.size,
                                action = if (!isPlaylistGrid) "View All" else null,
                                onActionClick = { selectedFilter = "Playlists" },
                                onAddClick = {
                                    isCreatingPlaylist = false
                                    newPlaylistName = ""
                                    trackPickerQuery = ""
                                    selectedTrackIds.clear()
                                    showPlaylistSheet = true
                                },
                                modifier = Modifier.padding(horizontal = HorizontalMargin)
                            )
                            if (playlists.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                val sleeveItems = remember(playlists) {
                                    playlists.map { pl ->
                                        MorphSleeveItem(
                                            id = pl.id,
                                            artworkUri = pl.customCoverUri ?: pl.songs.firstOrNull()?.albumArtUri,
                                            title = pl.title,
                                            subtitle = "${pl.songs.size} ${if (pl.songs.size == 1) "track" else "tracks"}",
                                            onClick = { onNavigate(NomaScreen.Playlist(pl.id)) },
                                            onLongClick = if (pl.isUserCreated) {
                                                { playlistPendingDelete = pl }
                                            } else {
                                                null
                                            }
                                        )
                                    }
                                }
                                MorphingSleeveSection(
                                    items = sleeveItems,
                                    isGrid = isPlaylistGrid
                                )
                            } else if (isSearchOrSubFilterActive) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "No matching playlists",
                                    fontSize = 12.5.sp,
                                    color = NomaOnSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = HorizontalMargin)
                                )
                            }
                        }
                    }
                }
            }

            // ── 3. Albums Shelf <-> Grid Morph ─────────────────────────────
            if ((selectedFilter == "All" || selectedFilter == "Albums") &&
                (albumsList.isNotEmpty() || selectedFilter == "Albums")
            ) {
                val isAlbumGrid = selectedFilter == "Albums"
                val morphAlbums = albumsList.take(20)
                val overflowAlbums = if (isAlbumGrid && albumsList.size > 20) albumsList.drop(20) else emptyList()

                item(key = "albums_section") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LibrarySectionHeader(
                            title = "Albums",
                            count = albumsList.size,
                            action = if (!isAlbumGrid) "View All" else null,
                            onActionClick = { selectedFilter = "Albums" },
                            modifier = Modifier.padding(horizontal = HorizontalMargin)
                        )
                        if (albumsList.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            val albumSleeveItems = remember(morphAlbums) {
                                morphAlbums.map { (albumName, albumSongs) ->
                                    val firstSong = albumSongs.firstOrNull()
                                    MorphSleeveItem(
                                        id = "album_$albumName",
                                        artworkUri = firstSong?.albumArtUri,
                                        title = albumName,
                                        subtitle = firstSong?.artist ?: "Unknown Artist",
                                        onClick = { onNavigate(NomaScreen.Album(albumName)) }
                                    )
                                }
                            }
                            MorphingSleeveSection(
                                items = albumSleeveItems,
                                isGrid = isAlbumGrid
                            )
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No matching albums",
                                fontSize = 12.5.sp,
                                color = NomaOnSurfaceVariant,
                                modifier = Modifier.padding(horizontal = HorizontalMargin)
                            )
                        }
                    }
                }

                if (overflowAlbums.isNotEmpty()) {
                    val overflowRows = overflowAlbums.chunked(2)
                    itemsIndexed(
                        items = overflowRows,
                        key = { idx, row -> "album_overflow_${idx}_${row.first().first}" }
                    ) { _, rowAlbums ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = HorizontalMargin),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            rowAlbums.forEach { (albumName, albumSongs) ->
                                val firstSong = albumSongs.firstOrNull()
                                SleeveGridCard(
                                    artworkUri = firstSong?.albumArtUri,
                                    title = albumName,
                                    subtitle = firstSong?.artist ?: "Unknown Artist",
                                    onClick = { onNavigate(NomaScreen.Album(albumName)) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowAlbums.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // ── 4. Artists Shelf <-> Circular Avatar Grid Morph ─────────────
            if ((selectedFilter == "All" || selectedFilter == "Artists") &&
                (artistsList.isNotEmpty() || selectedFilter == "Artists")
            ) {
                val isArtistGrid = selectedFilter == "Artists"
                val morphArtists = artistsList.take(20)
                val overflowArtists = if (isArtistGrid && artistsList.size > 20) artistsList.drop(20) else emptyList()

                item(key = "artists_section") {
                    val portraitsSnapshot = artistPortraits.toMap()
                    val cacheVersionSnapshot = artistCacheVersion
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LibrarySectionHeader(
                            title = "Artists",
                            count = artistsList.size,
                            action = if (!isArtistGrid) "View All" else null,
                            onActionClick = { selectedFilter = "Artists" },
                            modifier = Modifier.padding(horizontal = HorizontalMargin)
                        )
                        if (artistsList.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            val artistSleeveItems = remember(morphArtists, artistFallbackArtworks, portraitsSnapshot, cacheVersionSnapshot) {
                                morphArtists.map { (artistName, artistSongs) ->
                                    val key = artistName.trim().lowercase()
                                    val countLabel = "${artistSongs.size} ${if (artistSongs.size == 1) "track" else "tracks"}"
                                    MorphSleeveItem(
                                        id = "artist_$artistName",
                                        artworkUri = artistFallbackArtworks[key] ?: artistSongs.firstNotNullOfOrNull { it.albumArtUri },
                                        title = artistName,
                                        subtitle = countLabel,
                                        onClick = { onNavigate(NomaScreen.Artist(artistName)) },
                                        remoteImageUrl = portraitsSnapshot[key] ?: ArtistImageRepository.getCached(context, artistName)
                                    )
                                }
                            }
                            MorphingSleeveSection(
                                items = artistSleeveItems,
                                isGrid = isArtistGrid,
                                isCircular = true
                            )
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No matching artists",
                                fontSize = 12.5.sp,
                                color = NomaOnSurfaceVariant,
                                modifier = Modifier.padding(horizontal = HorizontalMargin)
                            )
                        }
                    }
                }

                if (overflowArtists.isNotEmpty()) {
                    val overflowRows = overflowArtists.chunked(2)
                    itemsIndexed(
                        items = overflowRows,
                        key = { idx, row -> "artist_overflow_${idx}_${row.first().first}" }
                    ) { _, rowArtists ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = HorizontalMargin),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            rowArtists.forEach { (artistName, artistSongs) ->
                                val key = artistName.trim().lowercase()
                                val countLabel = "${artistSongs.size} ${if (artistSongs.size == 1) "track" else "tracks"}"
                                val portraitUrl = artistPortraits[key]
                                    ?: (artistCacheVersion.let { ArtistImageRepository.getCached(context, artistName) })
                                SleeveGridCard(
                                    artworkUri = artistFallbackArtworks[key] ?: artistSongs.firstNotNullOfOrNull { it.albumArtUri },
                                    title = artistName,
                                    subtitle = countLabel,
                                    isCircular = true,
                                    remoteImageUrl = portraitUrl,
                                    onClick = { onNavigate(NomaScreen.Artist(artistName)) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowArtists.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // ── 5. 2-Row Genre Matrix ───────────────────────────────────────
            if ((selectedFilter == "All" && !isSearchOrSubFilterActive) || selectedFilter == "Genres") {
                if (genresList.isNotEmpty()) {
                    item(key = "genres_matrix") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            LibrarySectionHeader(
                                title = "Genres",
                                modifier = Modifier.padding(horizontal = HorizontalMargin)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            val genreColumns = remember(genresList) { genresList.chunked(2) }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = HorizontalMargin),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(genreColumns, key = { col -> col.joinToString("_") { it.name } }) { columnGenres ->
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        columnGenres.forEach { genre ->
                                            GenreMatrixCard(
                                                genre = genre,
                                                onClick = {
                                                    if (songs.any { it.genre.equals(genre.name, ignoreCase = true) }) {
                                                        selectedGenre = genre.name
                                                        selectedFilter = "Tracks"
                                                    } else {
                                                        playerViewModel?.playQueue(genre.songs, 0)
                                                        onNavigate(NomaScreen.NowPlaying)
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

            // ── 6. Tracks (when Tracks filter or All + search/sub-filter active) ───
            if (selectedFilter == "Tracks" || (selectedFilter == "All" && isSearchOrSubFilterActive)) {
                item(key = "tracks_header") {
                    Spacer(modifier = Modifier.height(4.dp))
                    LibrarySectionHeader(
                        title = "Tracks",
                        count = filteredSongs.size,
                        modifier = Modifier.padding(horizontal = HorizontalMargin)
                    )
                }
                itemsIndexed(
                    items = filteredSongs,
                    key = { _, song -> "song_${song.id}" }
                ) { index, song ->
                    val isCurrent = currentSong?.id == song.id
                    SongCardItem(
                        song = song,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && isPlaying,
                        showDivider = index < filteredSongs.lastIndex,
                        onClick = {
                            playerViewModel?.playQueue(filteredSongs, index)
                            onNavigate(NomaScreen.NowPlaying)
                        },
                        onMoreClick = { selectedTrackForOptions = song },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            selectedTrackForOptions = song
                        }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // ── Create / Import M3U8 Playlist Bottom Sheet ──────────────────────
        if (showPlaylistSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showPlaylistSheet = false },
                sheetState = sheetState,
                containerColor = NomaBackground
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = HorizontalMargin)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isCreatingPlaylist) {
                        Text(
                            text = "Add Playlist",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = NomaOnSurface
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(HomeCardBackground)
                                .border(1.dp, HomeCardBorder, RoundedCornerShape(16.dp))
                                .clickable { isCreatingPlaylist = true }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(NomaSurfaceContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = NomaOnSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "New Playlist",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NomaOnSurface
                                )
                                Text(
                                    text = "Create a custom playlist from your library",
                                    fontSize = 12.sp,
                                    color = NomaOnSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = NomaOnSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(HomeCardBackground)
                                .border(1.dp, HomeCardBorder, RoundedCornerShape(16.dp))
                                .clickable {
                                    showPlaylistSheet = false
                                    m3u8PickerLauncher.launch(arrayOf("*/*"))
                                }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(NomaSurfaceContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = NomaOnSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Import .m3u8 Playlist",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NomaOnSurface
                                )
                                Text(
                                    text = "Load an .m3u8 or .m3u file from device storage",
                                    fontSize = 12.sp,
                                    color = NomaOnSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = NomaOnSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "New Playlist",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = NomaOnSurface
                        )
                        OutlinedTextField(
                            value = newPlaylistName,
                            onValueChange = { newPlaylistName = it },
                            placeholder = {
                                Text("Playlist name", color = NomaOnSurfaceVariant, fontSize = 13.sp)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = HomeCardBackground,
                                unfocusedContainerColor = HomeCardBackground,
                                focusedBorderColor = NomaOutlineVariant.copy(alpha = 0.65f),
                                unfocusedBorderColor = HomeCardBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = trackPickerQuery,
                            onValueChange = { trackPickerQuery = it },
                            placeholder = {
                                Text("Filter tracks to add...", color = NomaOnSurfaceVariant, fontSize = 13.sp)
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, tint = NomaOnSurfaceVariant, modifier = Modifier.size(18.dp))
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = HomeCardBackground,
                                unfocusedContainerColor = HomeCardBackground,
                                focusedBorderColor = NomaOutlineVariant.copy(alpha = 0.65f),
                                unfocusedBorderColor = HomeCardBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        val pickerSongs = remember(songs, trackPickerQuery) {
                            if (trackPickerQuery.isBlank()) songs else songs.filter {
                                it.title.contains(trackPickerQuery, ignoreCase = true) ||
                                    it.artist.contains(trackPickerQuery, ignoreCase = true)
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(pickerSongs, key = { "pick_${it.id}" }) { song ->
                                val isChecked = song.id in selectedTrackIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(HomeCardBackground)
                                        .border(
                                            width = 1.dp,
                                            color = if (isChecked) NomaOnSurface else HomeCardBorder,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            if (isChecked) selectedTrackIds.remove(song.id) else selectedTrackIds.add(song.id)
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(HomeCardBackground)
                                    .border(1.dp, HomeCardBorder, CircleShape)
                                    .clickable { isCreatingPlaylist = false }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Back", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = NomaOnSurface)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1.5f)
                                    .clip(CircleShape)
                                    .background(NomaOnSurface)
                                    .clickable {
                                        val created = playerViewModel?.createPlaylist(
                                            name = newPlaylistName,
                                            songIds = selectedTrackIds.toList()
                                        )
                                        showPlaylistSheet = false
                                        if (created != null) {
                                            Toast.makeText(
                                                context,
                                                "Created \"${created.name}\" (${created.songIds.size} tracks)",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Create (${selectedTrackIds.size})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NomaOnPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── Delete Playlist Confirmation Dialog ──────────────────────────────
        val targetDelete = playlistPendingDelete
        if (targetDelete != null) {
            AlertDialog(
                onDismissRequest = { playlistPendingDelete = null },
                containerColor = NomaBackground,
                title = {
                    Text(
                        text = "Delete Playlist?",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface
                    )
                },
                text = {
                    Text(
                        text = "Remove \"${targetDelete.title}\" from your playlists? Your local audio files won't be deleted.",
                        fontSize = 13.sp,
                        color = NomaOnSurfaceVariant
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            playerViewModel?.deletePlaylist(targetDelete.id)
                            Toast.makeText(context, "Deleted \"${targetDelete.title}\"", Toast.LENGTH_SHORT).show()
                            playlistPendingDelete = null
                        }
                    ) {
                        Text("Delete", fontWeight = FontWeight.SemiBold, color = Color(0xFFE53935))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { playlistPendingDelete = null }) {
                        Text("Cancel", color = NomaOnSurfaceVariant)
                    }
                }
            )
        }

        selectedTrackForOptions?.let { targetSong ->
            val isTargetFavorite = targetSong.id in favoriteSongIds
            TrackOptionsBottomSheet(
                song = targetSong,
                userPlaylists = userPlaylists,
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
                onGoToAlbum = { albumName ->
                    onNavigate(NomaScreen.Album(albumName))
                },
                onGoToArtist = { artistName ->
                    onNavigate(NomaScreen.Artist(artistName))
                },
                onOpenMetadataEditor = {
                    onNavigate(NomaScreen.MetadataUtility(initialSongId = targetSong.id))
                }
            )
        }

        if (showFilterSheet) {
            FilterLibraryBottomSheet(
                initialFilter = selectedFilter,
                initialCodec = selectedCodec,
                codecs = codecs,
                songs = songs,
                searchQuery = searchQuery,
                selectedGenre = selectedGenre,
                playlistsCount = playlists.size,
                albumsCount = albumsList.size,
                artistsCount = artistsList.size,
                genresCount = genresList.size,
                onDismiss = { showFilterSheet = false },
                onApply = { newFilter, newCodec, clearedGenre ->
                    selectedFilter = newFilter
                    selectedCodec = newCodec
                    if (clearedGenre || newFilter != "Tracks") {
                        selectedGenre = null
                    }
                    showFilterSheet = false
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterLibraryBottomSheet(
    initialFilter: String,
    initialCodec: String,
    codecs: List<String>,
    songs: List<Song>,
    searchQuery: String,
    selectedGenre: String?,
    playlistsCount: Int,
    albumsCount: Int,
    artistsCount: Int,
    genresCount: Int,
    onDismiss: () -> Unit,
    onApply: (filter: String, codec: String, clearGenre: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pendingFilter by remember(initialFilter) { mutableStateOf(initialFilter) }
    var pendingCodec by remember(initialCodec) { mutableStateOf(initialCodec) }
    var pendingClearGenre by remember { mutableStateOf(false) }

    val effectiveGenre = if (pendingClearGenre) null else selectedGenre
    val previewTrackCount = remember(songs, searchQuery, pendingCodec, effectiveGenre) {
        val query = searchQuery.trim()
        songs.count { song ->
            val matchesQuery = query.isEmpty() ||
                song.title.contains(query, ignoreCase = true) ||
                song.artist.contains(query, ignoreCase = true)
            val matchesCodec = pendingCodec == "All" || song.codec.equals(pendingCodec, ignoreCase = true)
            val matchesGenre = effectiveGenre == null || (song.genre?.equals(effectiveGenre, ignoreCase = true) == true)
            matchesQuery && matchesCodec && matchesGenre
        }
    }

    val mediaTypeItems = remember(songs.size, playlistsCount, albumsCount, artistsCount, genresCount) {
        listOf(
            "All" to songs.size,
            "Playlists" to playlistsCount,
            "Albums" to albumsCount,
            "Artists" to artistsCount,
            "Genres" to genresCount,
            "Tracks" to songs.size
        )
    }

    val codecSubtitles = remember {
        mapOf(
            "All" to "All formats",
            "FLAC" to "Lossless Audio",
            "MP3" to "MPEG Layer III",
            "AAC" to "Advanced Audio",
            "WAV" to "Uncompressed",
            "OGG" to "Ogg Vorbis",
            "OPUS" to "Opus Audio"
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = NomaBackground,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(NomaOutlineVariant.copy(alpha = 0.55f))
            )
        }
    ) {
        BackHandler(enabled = true) {
            onDismiss()
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 20.dp)
        ) {
            // ── Header ───────────────────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter Library",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface
                )
                Text(
                    text = "Reset",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            pendingFilter = "All"
                            pendingCodec = "All"
                            pendingClearGenre = true
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ── MEDIA TYPE ───────────────────────────────────────────────────
            Text(
                text = "MEDIA TYPE",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp,
                color = NomaOnSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            mediaTypeItems.chunked(3).forEachIndexed { rowIndex, rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { (label, count) ->
                        val isSelected = pendingFilter == label
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) NomaSurfaceHigh else NomaSurfaceContainer.copy(alpha = 0.65f)
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) NomaOnSurface else NomaOutlineVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { pendingFilter = label }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = label,
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = count.toString(),
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = NomaOnSurfaceVariant
                            )
                        }
                    }
                }
                if (rowIndex == 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // ── AUDIO CODEC & SPEC ───────────────────────────────────────────
            Text(
                text = "AUDIO CODEC & SPEC",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp,
                color = NomaOnSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            // "All Codecs" full-width card + 2-column grid for all file formats
            val allCodecsSelected = pendingCodec == "All"
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (allCodecsSelected) NomaSurfaceHigh else NomaSurfaceContainer.copy(alpha = 0.65f)
                    )
                    .border(
                        width = if (allCodecsSelected) 1.5.dp else 1.dp,
                        color = if (allCodecsSelected) NomaOnSurface else NomaOutlineVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { pendingCodec = "All" }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "All Codecs",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = codecSubtitles["All"] ?: "All formats",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 11.5.sp,
                    color = NomaOnSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val specificCodecs = codecs.filter { it != "All" }
            specificCodecs.chunked(2).forEachIndexed { rowIndex, rowCodecs ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowCodecs.forEach { codec ->
                        val isSelected = pendingCodec == codec
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) NomaSurfaceHigh else NomaSurfaceContainer.copy(alpha = 0.65f)
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) NomaOnSurface else NomaOutlineVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { pendingCodec = codec }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = codec,
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaOnSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = codecSubtitles[codec] ?: codec,
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 11.5.sp,
                                color = NomaOnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (rowCodecs.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                if (rowIndex < specificCodecs.chunked(2).lastIndex) {
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // ── Bottom Action Row ────────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(NomaOnSurface)
                        .clickable {
                            onApply(pendingFilter, pendingCodec, pendingClearGenre)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Apply Filters ($previewTrackCount ${if (previewTrackCount == 1) "Track" else "Tracks"})",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(NomaSurfaceContainer)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close filters",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LibrarySectionHeader(
    title: String,
    count: Int? = null,
    action: String? = null,
    onActionClick: (() -> Unit)? = null,
    onAddClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = if (title == title.uppercase()) 0.8.sp else 0.sp,
                color = NomaOnSurface
            )
            if (count != null) {
                Text(
                    text = count.toString(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurfaceVariant
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (onAddClick != null) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(HomeCardBackground)
                        .border(1.dp, HomeCardBorder, CircleShape)
                        .clickable(onClick = onAddClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Create or import playlist",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            if (action != null && onActionClick != null) {
                Text(
                    text = action,
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant,
                    modifier = Modifier.clickable(onClick = onActionClick)
                )
            }
        }
    }
}

@Composable
private fun SleeveShelfCard(
    artworkUri: android.net.Uri?,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(136.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(136.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, HomeCardBorder, RoundedCornerShape(14.dp))
        ) {
            TrackArtwork(
                artworkUri = artworkUri,
                contentDescription = title,
                iconSize = 36.dp,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MorphingSleeveSection(
    items: List<MorphSleeveItem>,
    isGrid: Boolean,
    isCircular: Boolean = false
) {
    if (items.isEmpty()) return

    val morph by animateFloatAsState(
        targetValue = if (isGrid) 1f else 0f,
        animationSpec = spring(
            stiffness = 1350f,
            dampingRatio = 0.96f
        ),
        label = "sleeve_shelf_grid_morph"
    )

    val density = LocalDensity.current
    var shelfScrollPx by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds()
    ) {
        val marginPx = with(density) { HorizontalMargin.toPx() }
        val shelfGapPx = with(density) { 12.dp.toPx() }
        val gridGapPx = with(density) { 14.dp.toPx() }
        val textBlockPx = with(density) { 54.dp.toPx() }
        val shelfCardWidthPx = with(density) { 136.dp.toPx() }
        val maxWidthPx = with(density) { maxWidth.toPx() }

        val gridCardWidthPx = ((maxWidthPx - marginPx * 2f - gridGapPx) / 2f).coerceAtLeast(80f)
        val shelfRowHeightPx = shelfCardWidthPx + textBlockPx
        val gridRowHeightPx = gridCardWidthPx + textBlockPx
        val rowCount = (items.size + 1) / 2
        val totalGridHeightPx = rowCount * gridRowHeightPx + (rowCount - 1).coerceAtLeast(0) * gridGapPx

        val totalShelfWidthPx = marginPx * 2f + items.size * shelfCardWidthPx + (items.size - 1).coerceAtLeast(0) * shelfGapPx
        val maxScrollPx = (totalShelfWidthPx - maxWidthPx).coerceAtLeast(0f)
        if (shelfScrollPx > maxScrollPx) {
            shelfScrollPx = maxScrollPx
        }

        val scrollableState = rememberScrollableState { delta ->
            val prev = shelfScrollPx
            val next = (prev - delta).coerceIn(0f, maxScrollPx)
            shelfScrollPx = next
            prev - next
        }

        val containerHeightDp = with(density) {
            (shelfRowHeightPx + (totalGridHeightPx - shelfRowHeightPx) * morph).toDp()
        }
        val currentWidthDp = with(density) {
            (shelfCardWidthPx + (gridCardWidthPx - shelfCardWidthPx) * morph).toDp()
        }
        val effectiveScrollPx = shelfScrollPx * (1f - morph)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(containerHeightDp)
                .scrollable(
                    state = scrollableState,
                    orientation = Orientation.Horizontal,
                    enabled = !isGrid && maxScrollPx > 0f
                )
        ) {
            items.forEachIndexed { index, item ->
                val shelfX = marginPx + index * (shelfCardWidthPx + shelfGapPx) - effectiveScrollPx
                val shelfY = 0f

                val col = index % 2
                val row = index / 2
                val gridX = marginPx + col * (gridCardWidthPx + gridGapPx)
                val gridY = row * (gridRowHeightPx + gridGapPx)

                val x = shelfX + (gridX - shelfX) * morph
                val y = shelfY + (gridY - shelfY) * morph

                val avatarShape = if (isCircular) CircleShape else RoundedCornerShape(14.dp)
                Column(
                    modifier = Modifier
                        .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                        .width(currentWidthDp)
                        .combinedClickable(
                            onClick = item.onClick,
                            onLongClick = item.onLongClick
                        ),
                    horizontalAlignment = if (isCircular) Alignment.CenterHorizontally else Alignment.Start
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .nomaLightShadow(
                                shape = avatarShape,
                                elevation = 4.dp,
                                ambientAlpha = 0.09f,
                                spotAlpha = 0.07f
                            )
                            .clip(avatarShape)
                    ) {
                        TrackArtwork(
                            artworkUri = item.artworkUri,
                            remoteImageUrl = item.remoteImageUrl,
                            contentDescription = item.title,
                            iconSize = 36.dp,
                            frameShape = avatarShape,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.height(7.dp))
                    Text(
                        text = item.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnSurface,
                        textAlign = if (isCircular) TextAlign.Center else TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = item.subtitle,
                        fontSize = 11.sp,
                        color = NomaOnSurfaceVariant,
                        textAlign = if (isCircular) TextAlign.Center else TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun SleeveGridCard(
    artworkUri: android.net.Uri?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCircular: Boolean = false,
    remoteImageUrl: String? = null
) {
    val avatarShape = if (isCircular) CircleShape else RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clickable(onClick = onClick),
        horizontalAlignment = if (isCircular) Alignment.CenterHorizontally else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .nomaLightShadow(
                    shape = avatarShape,
                    elevation = 4.dp,
                    ambientAlpha = 0.09f,
                    spotAlpha = 0.07f
                )
                .clip(avatarShape)
        ) {
            TrackArtwork(
                artworkUri = artworkUri,
                remoteImageUrl = remoteImageUrl,
                contentDescription = title,
                iconSize = 40.dp,
                frameShape = avatarShape,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface,
            textAlign = if (isCircular) TextAlign.Center else TextAlign.Start,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = subtitle,
            fontSize = 11.sp,
            color = NomaOnSurfaceVariant,
            textAlign = if (isCircular) TextAlign.Center else TextAlign.Start,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun FeaturedArtistCard(
    artistName: String,
    albumCount: Int,
    songCount: Int,
    artworkUri: android.net.Uri?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .nomaLightShadow(RoundedCornerShape(16.dp), elevation = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(HomeCardBackground)
            .border(0.75.dp, HomeCardBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, HomeCardBorder, RoundedCornerShape(10.dp))
        ) {
            TrackArtwork(
                artworkUri = artworkUri,
                contentDescription = artistName,
                iconSize = 22.dp,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artistName,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val summary = buildString {
                if (albumCount > 0) {
                    append("$albumCount ${if (albumCount == 1) "album" else "albums"} · ")
                }
                append("$songCount ${if (songCount == 1) "song" else "songs"}")
            }
            Text(
                text = summary,
                fontSize = 11.sp,
                color = NomaOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Open artist",
            tint = NomaOnSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun GenreMatrixCard(
    genre: LibraryGenre,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(164.dp)
            .height(92.dp)
            .nomaLightShadow(RoundedCornerShape(16.dp), elevation = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(HomeCardBackground)
            .border(0.75.dp, HomeCardBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        // Angled artwork peeking from bottom-right
        Box(
            modifier = Modifier
                .size(64.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 12.dp, y = 14.dp)
                .graphicsLayer { rotationZ = -14f }
                .clip(RoundedCornerShape(10.dp))
        ) {
            TrackArtwork(
                artworkUri = genre.songs.firstOrNull()?.albumArtUri,
                contentDescription = genre.name,
                iconSize = 22.dp,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
                .padding(end = 36.dp)
        ) {
            Text(
                text = genre.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${genre.songs.size} tracks",
                fontSize = 11.sp,
                color = NomaOnSurfaceVariant
            )
        }
    }
}

@Composable
private fun AlbumRowCard(
    albumName: String,
    artistName: String,
    trackCount: Int,
    artworkUri: android.net.Uri?,
    onClick: () -> Unit,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(HomeCardBackground)
            .border(1.dp, HomeCardBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                TrackArtwork(
                    artworkUri = artworkUri,
                    contentDescription = albumName,
                    iconSize = 22.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = albumName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$artistName · $trackCount tracks",
                    fontSize = 11.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onPlayClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = "Play Album", tint = NomaOnSurface, modifier = Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongCardItem(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (isCurrent) {
                        Modifier
                            .background(HomeCardBackground)
                            .border(1.dp, HomeCardBorder, RoundedCornerShape(14.dp))
                    } else {
                        Modifier
                    }
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.displayTitle,
                    fontSize = 13.5.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    color = NomaOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.artist,
                    fontSize = 11.5.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isCurrent) {
                Spacer(modifier = Modifier.width(6.dp))
                AnimatedEqualizerBars(isPlaying = isPlaying)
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
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        if (showDivider) {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HorizontalMargin)
                    .height(0.6.dp)
                    .background(NomaOutlineVariant.copy(alpha = 0.28f))
            )
        }
    }
}
