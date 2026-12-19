package com.example.noma.ui.queue

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.data.formattedDuration
import com.example.noma.data.sortedByAlbumTrackOrder
import com.example.noma.data.splitArtistNames
import com.example.noma.player.PlayerViewModel
import com.example.noma.ui.components.AnimatedEqualizerBars
import com.example.noma.ui.components.TrackArtwork
import com.example.noma.ui.components.rememberHomeCardStyle
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import kotlinx.coroutines.launch

private val QueueHorizontalMargin = 20.dp
private val QueuePillBorder: Color get() = NomaOutlineVariant.copy(alpha = 0.35f)

private data class QueueSlot(
    val uid: String,
    val song: Song
)

@Composable
fun QueueMakerScreen(
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel? = null,
    startInBuilder: Boolean = false,
    onOpenNowPlaying: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val allSongs by playerViewModel?.songs?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val liveQueue by playerViewModel?.queue?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val currentQueueIndex by playerViewModel?.currentQueueIndex?.collectAsStateWithLifecycle() ?: remember { mutableIntStateOf(-1) }
    val isPlaying by playerViewModel?.isPlaying?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }

    // 0 = Up Next, 1 = Build Queue
    var selectedTab by remember(startInBuilder) { mutableIntStateOf(if (startInBuilder) 1 else 0) }
    var showSavePlaylistDialog by remember { mutableStateOf(false) }
    var playlistNameDraft by remember { mutableStateOf("") }

    // Builder draft state (ordered list of Songs chosen by user)
    val draftTracks = remember { mutableStateListOf<Song>() }
    var builderSearch by remember { mutableStateOf("") }
    var builderCategory by remember { mutableStateOf("Tracks") } // Tracks | Albums | Artists | Genres

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val cardStyle = rememberHomeCardStyle()

    val currentQueueSong = liveQueue.getOrNull(currentQueueIndex)
    val upNextBaseIndex = (currentQueueIndex + 1).coerceAtLeast(0)

    // Local reorderable Up Next list for silky 60fps drag-and-drop
    val localUpcoming = remember { mutableStateListOf<QueueSlot>() }
    var draggedUid by remember { mutableStateOf<String?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    var dragCurrentIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val upNextListState = rememberLazyListState()

    // Keep localUpcoming synced with ExoPlayer queue whenever user isn't actively dragging
    LaunchedEffect(liveQueue, currentQueueIndex, draggedUid) {
        if (draggedUid == null) {
            val fresh = if (upNextBaseIndex < liveQueue.size) {
                val seenCounts = HashMap<Long, Int>()
                (upNextBaseIndex until liveQueue.size).map { idx ->
                    val s = liveQueue[idx]
                    val occurrence = (seenCounts[s.id] ?: 0) + 1
                    seenCounts[s.id] = occurrence
                    QueueSlot(uid = "${s.id}_$occurrence", song = s)
                }
            } else {
                emptyList()
            }
            localUpcoming.clear()
            localUpcoming.addAll(fresh)
        }
    }

    val totalQueueDurationMin = remember(liveQueue) {
        (liveQueue.sumOf { it.duration } / 60_000L).toInt()
    }
    val draftDurationMin = remember(draftTracks.size) {
        (draftTracks.sumOf { it.duration } / 60_000L).toInt()
    }

    val filteredBuilderSongs = remember(allSongs, builderSearch) {
        if (builderSearch.isBlank()) allSongs else allSongs.filter {
            it.title.contains(builderSearch, ignoreCase = true) ||
                it.artist.contains(builderSearch, ignoreCase = true) ||
                it.album.contains(builderSearch, ignoreCase = true)
        }
    }

    val builderAlbums = remember(filteredBuilderSongs) {
        filteredBuilderSongs
            .filter { it.album.isNotBlank() }
            .groupBy { it.album }
            .entries
            .sortedBy { it.key.lowercase() }
            .map { (name, tracks) ->
                val ordered = tracks.sortedByAlbumTrackOrder()
                Triple(name, ordered.first().artist, ordered)
            }
    }

    val builderArtists = remember(filteredBuilderSongs) {
        val map = LinkedHashMap<String, MutableList<Song>>()
        filteredBuilderSongs.forEach { song ->
            splitArtistNames(song.artist).forEach { name ->
                map.getOrPut(name) { mutableListOf() }.add(song)
            }
        }
        map.entries
            .sortedByDescending { it.value.size }
            .map { it.key to it.value.toList() }
    }

    val builderGenres = remember(filteredBuilderSongs) {
        filteredBuilderSongs
            .filter { !it.genre.isNullOrBlank() }
            .groupBy { it.genre!!.trim() }
            .entries
            .sortedByDescending { it.value.size }
            .map { it.key to it.value }
    }

    val defaultRowHeightPx = with(density) { 62.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NomaBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // ── Minimal Top Header ───────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(NomaCardSurface)
                            .border(1.dp, QueuePillBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = NomaOnSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Queue",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface
                    )
                    Text(
                        text = if (liveQueue.isNotEmpty()) {
                            "${liveQueue.size} ${if (liveQueue.size == 1) "track" else "tracks"} · ${formatQueueDuration(totalQueueDurationMin)}"
                        } else {
                            "Build and reorder your queue"
                        },
                        fontSize = 12.sp,
                        color = NomaOnSurfaceVariant
                    )
                }

                if (liveQueue.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            playlistNameDraft = "My Queue"
                            showSavePlaylistDialog = true
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = "Save queue as playlist",
                            tint = NomaOnSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // ── Clean 2-Tab Switcher (Up Next | Build Queue) ─────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = QueueHorizontalMargin, vertical = 4.dp)
                    .clip(CircleShape)
                    .background(NomaCardSurface)
                    .border(1.dp, QueuePillBorder, CircleShape)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                QueueTabButton(
                    label = if (localUpcoming.isNotEmpty()) "Up Next (${localUpcoming.size})" else "Up Next",
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f)
                )
                QueueTabButton(
                    label = if (draftTracks.isNotEmpty()) "Build Queue (${draftTracks.size})" else "Build Queue",
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (selectedTab == 0) {
                // ═════════════════════════════════════════════════════════════
                // TAB 1: UP NEXT (Drag handle to reorder)
                // ═════════════════════════════════════════════════════════════
                LazyColumn(
                    state = upNextListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = navBarBottom + 32.dp)
                ) {
                    if (currentQueueSong != null) {
                        item(key = "now_playing_card") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = QueueHorizontalMargin, vertical = 6.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(cardStyle.fillBrush)
                                    .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(16.dp))
                                    .clickable(onClick = onOpenNowPlaying)
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                ) {
                                    TrackArtwork(
                                        artworkUri = currentQueueSong.albumArtUri,
                                        contentDescription = currentQueueSong.displayTitle,
                                        iconSize = 19.dp,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentQueueSong.displayTitle,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = NomaOnSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = currentQueueSong.artist,
                                        fontSize = 12.sp,
                                        color = NomaOnSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                AnimatedEqualizerBars(
                                    isPlaying = isPlaying,
                                    color = NomaOnSurface,
                                    modifier = Modifier.padding(end = 2.dp)
                                )

                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(NomaOnSurface)
                                        .clickable { playerViewModel?.togglePlayPause() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = NomaOnPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Minimal Up Next section header
                    item(key = "up_next_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = QueueHorizontalMargin)
                                .padding(top = 10.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Up Next",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = NomaOnSurface
                            )

                            if (localUpcoming.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    if (localUpcoming.size > 1) {
                                        IconButton(
                                            onClick = {
                                                playerViewModel?.shuffleUpNext()
                                                Toast.makeText(context, "Shuffled Up Next", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Shuffle,
                                                contentDescription = "Shuffle Up Next",
                                                tint = NomaOnSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            playerViewModel?.clearUpNext()
                                            Toast.makeText(context, "Cleared Up Next", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteSweep,
                                            contentDescription = "Clear Up Next",
                                            tint = NomaOnSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (localUpcoming.isEmpty()) {
                        item(key = "empty_up_next") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = QueueHorizontalMargin, vertical = 36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = null,
                                    tint = NomaOnSurfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "Nothing queued up next",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NomaOnSurface
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(NomaOnSurface)
                                        .clickable { selectedTab = 1 }
                                        .padding(horizontal = 18.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        text = "Build a Queue",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = NomaOnPrimary
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = localUpcoming,
                            key = { _, slot -> slot.uid }
                        ) { listPos, slot ->
                            val song = slot.song
                            val isDragged = draggedUid == slot.uid
                            val scale by animateFloatAsState(
                                targetValue = if (isDragged) 1.02f else 1f,
                                label = "drag_scale"
                            )
                            val elevation by animateDpAsState(
                                targetValue = if (isDragged) 10.dp else 0.dp,
                                label = "drag_elev"
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (!isDragged) Modifier.animateItem() else Modifier)
                                    .zIndex(if (isDragged) 2f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragged) dragOffsetY else 0f
                                        scaleX = scale
                                        scaleY = scale
                                        shadowElevation = elevation.toPx()
                                    }
                                    .background(if (isDragged) NomaCardSurface else NomaBackground)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = draggedUid == null) {
                                            playerViewModel?.jumpToQueueIndex(upNextBaseIndex + listPos)
                                        }
                                        .padding(start = QueueHorizontalMargin, end = 12.dp, top = 9.dp, bottom = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    ) {
                                        TrackArtwork(
                                            artworkUri = song.albumArtUri,
                                            contentDescription = song.displayTitle,
                                            iconSize = 17.dp,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = song.displayTitle,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = NomaOnSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${song.artist} · ${song.formattedDuration()}",
                                            fontSize = 11.5.sp,
                                            color = NomaOnSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Unboxed subtle remove button
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .clickable(enabled = draggedUid == null) {
                                                playerViewModel?.removeFromQueue(upNextBaseIndex + listPos)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove from queue",
                                            tint = NomaOnSurfaceVariant.copy(alpha = 0.55f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    // Drag handle — touch and drag smoothly up or down to reorder
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .pointerInput(slot.uid) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        val idx = localUpcoming.indexOfFirst { it.uid == slot.uid }
                                                        if (idx >= 0) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            draggedUid = slot.uid
                                                            dragStartIndex = idx
                                                            dragCurrentIndex = idx
                                                            dragOffsetY = 0f
                                                        }
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        if (draggedUid != slot.uid) return@detectDragGestures
                                                        dragOffsetY += dragAmount.y

                                                        val itemHeightPx = upNextListState.layoutInfo.visibleItemsInfo
                                                            .firstOrNull { it.key == slot.uid }
                                                            ?.size?.toFloat()
                                                            ?: defaultRowHeightPx
                                                        val threshold = itemHeightPx * 0.55f

                                                        while (dragOffsetY > threshold && dragCurrentIndex < localUpcoming.lastIndex) {
                                                            val from = dragCurrentIndex
                                                            val to = from + 1
                                                            val moved = localUpcoming.removeAt(from)
                                                            localUpcoming.add(to, moved)
                                                            dragCurrentIndex = to
                                                            dragOffsetY -= itemHeightPx
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                        while (dragOffsetY < -threshold && dragCurrentIndex > 0) {
                                                            val from = dragCurrentIndex
                                                            val to = from - 1
                                                            val moved = localUpcoming.removeAt(from)
                                                            localUpcoming.add(to, moved)
                                                            dragCurrentIndex = to
                                                            dragOffsetY += itemHeightPx
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }

                                                        // Gentle auto-scroll near list edges
                                                        val info = upNextListState.layoutInfo
                                                        val draggedInfo = info.visibleItemsInfo.firstOrNull { it.key == slot.uid }
                                                        if (draggedInfo != null) {
                                                            val visualTop = draggedInfo.offset + dragOffsetY
                                                            val visualBottom = visualTop + draggedInfo.size
                                                            if (visualBottom > info.viewportEndOffset - 60) {
                                                                scope.launch {
                                                                    upNextListState.dispatchRawDelta(18f)
                                                                }
                                                            } else if (visualTop < info.viewportStartOffset + 60) {
                                                                scope.launch {
                                                                    upNextListState.dispatchRawDelta(-18f)
                                                                }
                                                            }
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        val start = dragStartIndex
                                                        val end = dragCurrentIndex
                                                        draggedUid = null
                                                        dragStartIndex = -1
                                                        dragCurrentIndex = -1
                                                        dragOffsetY = 0f
                                                        if (start >= 0 && end >= 0 && start != end) {
                                                            playerViewModel?.moveQueueItem(
                                                                fromIndex = upNextBaseIndex + start,
                                                                toIndex = upNextBaseIndex + end
                                                            )
                                                        }
                                                    },
                                                    onDragCancel = {
                                                        val start = dragStartIndex
                                                        val end = dragCurrentIndex
                                                        draggedUid = null
                                                        dragStartIndex = -1
                                                        dragCurrentIndex = -1
                                                        dragOffsetY = 0f
                                                        if (start >= 0 && end >= 0 && start != end) {
                                                            playerViewModel?.moveQueueItem(
                                                                fromIndex = upNextBaseIndex + start,
                                                                toIndex = upNextBaseIndex + end
                                                            )
                                                        }
                                                    }
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DragHandle,
                                            contentDescription = "Drag to reorder",
                                            tint = if (isDragged) NomaOnSurface else NomaOnSurfaceVariant.copy(alpha = 0.7f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                if (listPos < localUpcoming.lastIndex && !isDragged) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = QueueHorizontalMargin)
                                            .height(0.6.dp)
                                            .background(NomaOutlineVariant.copy(alpha = 0.28f))
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // ═════════════════════════════════════════════════════════════
                // TAB 2: BUILD QUEUE (Clean, Focused Queue Creator)
                // ═════════════════════════════════════════════════════════════
                val bottomPadding = if (draftTracks.isNotEmpty()) navBarBottom + 132.dp else navBarBottom + 32.dp

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomPadding)
                ) {
                    item(key = "builder_search_and_tabs") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = builderSearch,
                                onValueChange = { builderSearch = it },
                                placeholder = {
                                    Text("Search songs, albums, artists...", fontSize = 13.sp, color = NomaOnSurfaceVariant)
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = NomaOnSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (builderSearch.isNotEmpty()) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Clear",
                                            tint = NomaOnSurfaceVariant,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clickable { builderSearch = "" }
                                        )
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = NomaCardSurface,
                                    unfocusedContainerColor = NomaCardSurface,
                                    focusedBorderColor = NomaOnSurface,
                                    unfocusedBorderColor = QueuePillBorder,
                                    focusedTextColor = NomaOnSurface,
                                    unfocusedTextColor = NomaOnSurface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = QueueHorizontalMargin)
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = QueueHorizontalMargin, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("Tracks", "Albums", "Artists", "Genres").forEach { cat ->
                                    val active = builderCategory == cat
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (active) NomaOnSurface else NomaCardSurface)
                                            .border(
                                                1.dp,
                                                if (active) NomaOnSurface else QueuePillBorder,
                                                CircleShape
                                            )
                                            .clickable { builderCategory = cat }
                                            .padding(horizontal = 14.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = cat,
                                            fontSize = 12.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (active) NomaOnPrimary else NomaOnSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when (builderCategory) {
                        "Tracks" -> {
                            itemsIndexed(
                                items = filteredBuilderSongs,
                                key = { _, s -> "b_song_${s.id}" }
                            ) { idx, song ->
                                val orderIndex = draftTracks.indexOfFirst { it.id == song.id }
                                val isSelected = orderIndex >= 0
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (isSelected) {
                                                    draftTracks.removeAt(orderIndex)
                                                } else {
                                                    draftTracks.add(song)
                                                }
                                            }
                                            .padding(horizontal = QueueHorizontalMargin, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) NomaOnSurface else Color.Transparent)
                                                .border(
                                                    1.dp,
                                                    if (isSelected) NomaOnSurface else NomaOutlineVariant,
                                                    CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) {
                                                Text(
                                                    text = "${orderIndex + 1}",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = NomaOnPrimary
                                                )
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        ) {
                                            TrackArtwork(
                                                artworkUri = song.albumArtUri,
                                                contentDescription = song.displayTitle,
                                                iconSize = 16.dp,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = song.displayTitle,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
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

                                        Text(
                                            text = song.formattedDuration(),
                                            fontSize = 11.sp,
                                            color = NomaOnSurfaceVariant
                                        )
                                    }

                                    if (idx < filteredBuilderSongs.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = QueueHorizontalMargin)
                                                .height(0.6.dp)
                                                .background(NomaOutlineVariant.copy(alpha = 0.28f))
                                        )
                                    }
                                }
                            }
                        }

                        "Albums" -> {
                            items(
                                items = builderAlbums,
                                key = { (name, _, _) -> "b_alb_$name" }
                            ) { (albumName, artistName, albumSongs) ->
                                BuilderCollectionRow(
                                    title = albumName,
                                    subtitle = "$artistName · ${albumSongs.size} tracks",
                                    artworkUri = albumSongs.firstOrNull()?.albumArtUri,
                                    onAddToDraft = {
                                        val existingIds = draftTracks.map { it.id }.toHashSet()
                                        val added = albumSongs.filter { existingIds.add(it.id) }
                                        draftTracks.addAll(added)
                                        Toast.makeText(context, "Added ${added.size} tracks from $albumName", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }

                        "Artists" -> {
                            items(
                                items = builderArtists,
                                key = { (name, _) -> "b_art_$name" }
                            ) { (artistName, artistSongs) ->
                                BuilderCollectionRow(
                                    title = artistName,
                                    subtitle = "${artistSongs.size} ${if (artistSongs.size == 1) "track" else "tracks"}",
                                    artworkUri = artistSongs.firstOrNull()?.albumArtUri,
                                    isCircularArt = true,
                                    onAddToDraft = {
                                        val existingIds = draftTracks.map { it.id }.toHashSet()
                                        val added = artistSongs.filter { existingIds.add(it.id) }
                                        draftTracks.addAll(added)
                                        Toast.makeText(context, "Added ${added.size} tracks by $artistName", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }

                        "Genres" -> {
                            items(
                                items = builderGenres,
                                key = { (name, _) -> "b_gen_$name" }
                            ) { (genreName, genreSongs) ->
                                BuilderCollectionRow(
                                    title = genreName,
                                    subtitle = "${genreSongs.size} ${if (genreSongs.size == 1) "track" else "tracks"}",
                                    artworkUri = genreSongs.firstOrNull()?.albumArtUri,
                                    onAddToDraft = {
                                        val existingIds = draftTracks.map { it.id }.toHashSet()
                                        val added = genreSongs.filter { existingIds.add(it.id) }
                                        draftTracks.addAll(added)
                                        Toast.makeText(context, "Added ${added.size} $genreName tracks", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── Floating Draft Queue Action Bar ──────────────────────────────────
        AnimatedVisibility(
            visible = selectedTab == 1 && draftTracks.isNotEmpty(),
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardStyle.fillBrush)
                    .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${draftTracks.size} ${if (draftTracks.size == 1) "track" else "tracks"} · ${formatQueueDuration(draftDurationMin)}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnSurface
                    )
                    Text(
                        text = "Clear",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = NomaOnSurfaceVariant,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { draftTracks.clear() }
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1.25f)
                            .clip(CircleShape)
                            .background(NomaOnSurface)
                            .clickable {
                                val chosen = draftTracks.toList()
                                playerViewModel?.playQueue(chosen, 0)
                                draftTracks.clear()
                                selectedTab = 0
                                Toast.makeText(context, "Playing custom queue (${chosen.size} tracks)", Toast.LENGTH_SHORT).show()
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Play Queue",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnPrimary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(NomaSurfaceContainer)
                            .border(1.dp, QueuePillBorder, CircleShape)
                            .clickable {
                                val chosen = draftTracks.toList()
                                playerViewModel?.insertTracksNext(chosen)
                                draftTracks.clear()
                                selectedTab = 0
                                Toast.makeText(context, "Inserted ${chosen.size} tracks next", Toast.LENGTH_SHORT).show()
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Play Next",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnSurface
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(NomaSurfaceContainer)
                            .border(1.dp, QueuePillBorder, CircleShape)
                            .clickable {
                                val chosen = draftTracks.toList()
                                playerViewModel?.addTracksToQueue(chosen)
                                draftTracks.clear()
                                selectedTab = 0
                                Toast.makeText(context, "Appended ${chosen.size} tracks", Toast.LENGTH_SHORT).show()
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Append",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnSurface
                        )
                    }
                }
            }
        }

        // ── Save Queue as Playlist Dialog ────────────────────────────────────
        if (showSavePlaylistDialog) {
            AlertDialog(
                onDismissRequest = { showSavePlaylistDialog = false },
                containerColor = NomaBackground,
                title = {
                    Text(
                        text = "Save Queue as Playlist",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface
                    )
                },
                text = {
                    OutlinedTextField(
                        value = playlistNameDraft,
                        onValueChange = { playlistNameDraft = it },
                        placeholder = { Text("Playlist name", fontSize = 13.sp, color = NomaOnSurfaceVariant) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = NomaCardSurface,
                            unfocusedContainerColor = NomaCardSurface,
                            focusedBorderColor = NomaOnSurface,
                            unfocusedBorderColor = QueuePillBorder,
                            focusedTextColor = NomaOnSurface,
                            unfocusedTextColor = NomaOnSurface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val saved = playerViewModel?.saveQueueAsPlaylist(playlistNameDraft)
                            showSavePlaylistDialog = false
                            if (saved != null) {
                                Toast.makeText(
                                    context,
                                    "Saved \"${saved.name}\" (${saved.songIds.size} tracks)",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    ) {
                        Text("Save", fontWeight = FontWeight.SemiBold, color = NomaOnSurface)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSavePlaylistDialog = false }) {
                        Text("Cancel", color = NomaOnSurfaceVariant)
                    }
                }
            )
        }
    }
}

@Composable
private fun QueueTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) NomaOnSurface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) NomaOnPrimary else NomaOnSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun BuilderCollectionRow(
    title: String,
    subtitle: String,
    artworkUri: android.net.Uri?,
    isCircularArt: Boolean = false,
    onAddToDraft: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onAddToDraft)
                .padding(horizontal = QueueHorizontalMargin, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(if (isCircularArt) CircleShape else RoundedCornerShape(8.dp))
            ) {
                TrackArtwork(
                    artworkUri = artworkUri,
                    contentDescription = title,
                    iconSize = 18.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Add to draft",
                tint = NomaOnSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = QueueHorizontalMargin)
                .height(0.6.dp)
                .background(NomaOutlineVariant.copy(alpha = 0.28f))
        )
    }
}

private fun formatQueueDuration(totalMin: Int): String {
    return when {
        totalMin >= 60 -> {
            val hours = totalMin / 60
            val mins = totalMin % 60
            if (mins == 0) "$hours hr" else "$hours hr $mins min"
        }
        else -> "$totalMin min"
    }
}
