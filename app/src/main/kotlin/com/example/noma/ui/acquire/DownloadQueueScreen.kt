package com.example.noma.ui.acquire

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.noma.data.acquire.AcquireStateHelper
import com.example.noma.data.acquire.AcquisitionManager
import com.example.noma.data.acquire.AcquisitionPhase
import com.example.noma.data.acquire.AudioCandidate
import com.example.noma.data.acquire.AudioFormatPreference
import com.example.noma.data.acquire.DownloadItemStatus
import com.example.noma.data.acquire.DownloadQueueItem
import com.example.noma.data.acquire.DownloadQueueOrder
import com.example.noma.data.acquire.MatchConfidence
import com.example.noma.data.acquire.MeteredDownloadRequest
import com.example.noma.data.acquire.ScoredCandidate
import com.example.noma.data.acquire.TrackMatcher
import com.example.noma.player.PlayerViewModel
import com.example.noma.player.UserPlaylist
import com.example.noma.ui.components.SurfaceCardStyle
import com.example.noma.ui.components.rememberHomeCardStyle
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaDestructive
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.PlusJakartaSansFamily
import kotlin.math.roundToInt

private val QueueHorizontalMargin = 20.dp
private val QueueCardShape = RoundedCornerShape(16.dp)

/**
 * Download Queue overlay: active + queued downloads, completed rows with playlist actions,
 * clear-completed confirmation, manual source fallback, and mobile-data confirmation.
 */
@Composable
fun DownloadQueueScreen(
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel? = null
) {
    val context = LocalContext.current
    val cardStyle = rememberHomeCardStyle()
    val queue by AcquisitionManager.queue.collectAsStateWithLifecycle()
    val pendingMetered by AcquisitionManager.pendingMetered.collectAsStateWithLifecycle()
    val userPlaylists by playerViewModel?.userPlaylists?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptyList()) }

    var showClearCompletedDialog by remember { mutableStateOf(false) }
    var playlistTarget by remember { mutableStateOf<DownloadQueueItem?>(null) }
    var sourcePickerTarget by remember { mutableStateOf<DownloadQueueItem?>(null) }

    BackHandler(enabled = true, onBack = onBack)

    val pendingItems = remember(queue) { DownloadQueueOrder.pending(queue) }
    val completedItems = remember(queue) { DownloadQueueOrder.completed(queue) }
    val hasCompleted = remember(queue) { DownloadQueueOrder.hasCompleted(queue) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NomaBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            QueueHeader(
                hasCompleted = hasCompleted,
                cardStyle = cardStyle,
                onBack = onBack,
                onClearCompleted = { showClearCompletedDialog = true }
            )

            if (queue.isEmpty()) {
                EmptyDownloadQueue(modifier = Modifier.weight(1f).fillMaxWidth())
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = QueueHorizontalMargin,
                        end = QueueHorizontalMargin,
                        top = 8.dp,
                        bottom = 28.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(pendingItems, key = { it.id }) { item ->
                        QueueTrackRow(
                            item = item,
                            onClick = if (item.status is DownloadItemStatus.NeedsSource) {
                                { sourcePickerTarget = item }
                            } else {
                                null
                            },
                            onCancel = { AcquisitionManager.cancelItem(context, item.id) }
                        )
                    }
                    if (pendingItems.isNotEmpty() && completedItems.isNotEmpty()) {
                        item(key = "completed_separator") {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                    items(completedItems, key = { it.id }) { item ->
                        QueueTrackRow(
                            item = item,
                            onClick = null,
                            onCancel = {},
                            onAddToPlaylist = { playlistTarget = item }
                        )
                    }
                }
            }
        }

        pendingMetered?.let { request ->
            MobileDataWarningDialog(
                request = request,
                onConfirm = { AcquisitionManager.confirmPendingMetered(context) },
                onDismiss = { AcquisitionManager.dismissPendingMetered() }
            )
        }
    }

    if (showClearCompletedDialog) {
        ClearCompletedDialog(
            onConfirm = {
                AcquisitionManager.clearCompleted()
                showClearCompletedDialog = false
            },
            onDismiss = { showClearCompletedDialog = false }
        )
    }

    val completedPlaylistTarget = playlistTarget?.let { item ->
        val status = item.status as? DownloadItemStatus.Completed
        if (status != null) item to status.songId else null
    }
    if (completedPlaylistTarget != null) {
        val (item, songId) = completedPlaylistTarget
        PlaylistPickerDialog(
            targetTitle = item.target.title,
            songId = songId,
            playlists = userPlaylists,
            onSelect = { playlist ->
                playerViewModel?.updatePlaylistSongs(
                    playlist.id,
                    (playlist.songIds + songId).distinct()
                )
                Toast.makeText(context, "Added to \"${playlist.name}\"", Toast.LENGTH_SHORT).show()
                playlistTarget = null
            },
            onDismiss = { playlistTarget = null }
        )
    }

    val currentSourceItem = sourcePickerTarget?.let { selected ->
        queue.firstOrNull { it.id == selected.id && it.status is DownloadItemStatus.NeedsSource }
    }
    if (currentSourceItem != null) {
        val status = currentSourceItem.status as DownloadItemStatus.NeedsSource
        SourcePickerDialog(
            item = currentSourceItem,
            candidates = status.candidates,
            onConfirm = { candidate, format ->
                AcquisitionManager.chooseSource(context, currentSourceItem.id, candidate, format)
                sourcePickerTarget = null
            },
            onDismiss = { sourcePickerTarget = null }
        )
    }
}

@Composable
private fun QueueHeader(
    hasCompleted: Boolean,
    cardStyle: SurfaceCardStyle,
    onBack: () -> Unit,
    onClearCompleted: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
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
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(cardStyle.fillBrush)
                    .border(1.dp, cardStyle.borderBrush, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = NomaOnSurface,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = "Download Queue",
            fontFamily = PlusJakartaSansFamily,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = NomaOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (hasCompleted) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClearCompleted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Clear completed downloads",
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyDownloadQueue(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
            contentDescription = null,
            tint = NomaOnSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(46.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "No downloads in queue",
            fontFamily = PlusJakartaSansFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface
        )
    }
}

@Composable
private fun QueueTrackRow(
    item: DownloadQueueItem,
    onClick: (() -> Unit)?,
    onCancel: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null
) {
    val shape = QueueCardShape
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(NomaCardSurface)
            .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(NomaSurfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            if (!item.target.coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.target.coverUrl,
                    contentDescription = item.target.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.target.title,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.target.artist,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 12.sp,
                color = NomaOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            when (val status = item.status) {
                is DownloadItemStatus.Active -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = status.statusLine.ifBlank { AcquireStateHelper.STATUS_PREPARING },
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 11.5.sp,
                            color = NomaOnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (status.progress > 0f) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${(status.progress.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaOnSurface
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { status.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape),
                        color = NomaOnSurface,
                        trackColor = NomaSurfaceContainer
                    )
                }
                is DownloadItemStatus.Queued -> {
                    Text(
                        text = "Queued",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = NomaOnSurfaceVariant
                    )
                }
                is DownloadItemStatus.NeedsSource -> {
                    Text(
                        text = "Choose source",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = NomaOnSurfaceVariant
                    )
                }
                is DownloadItemStatus.Failed -> {
                    Text(
                        text = status.message.ifBlank { "Download failed" },
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 11.5.sp,
                        color = NomaDestructive,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                is DownloadItemStatus.Completed -> {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Download completed",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(4.dp))

        if (item.status is DownloadItemStatus.Completed && onAddToPlaylist != null) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onAddToPlaylist),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                    contentDescription = "Add to playlist",
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Cancel download",
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun ClearCompletedDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(22.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(NomaCardSurface)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.4f), shape)
                .padding(20.dp)
        ) {
            Text(
                text = "Clear completed downloads?",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "This removes completed items from the queue. Downloaded tracks stay in your library.",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 12.5.sp,
                color = NomaOnSurfaceVariant,
                lineHeight = 18.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PillButton(label = "Cancel", filled = false, onClick = onDismiss)
                PillButton(label = "Clear", filled = true, onClick = onConfirm)
            }
        }
    }
}

@Composable
private fun MobileDataWarningDialog(
    request: MeteredDownloadRequest,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(22.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(NomaCardSurface)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.4f), shape)
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = NomaOnSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Download over mobile data?",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Wi-Fi only is enabled for downloads. You're currently on mobile data, so downloading \"${request.target.title}\" will use your mobile data plan.",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 12.5.sp,
                color = NomaOnSurfaceVariant,
                lineHeight = 18.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "You can allow mobile data downloads in Settings → Downloads.",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 11.5.sp,
                color = NomaOnSurfaceVariant.copy(alpha = 0.85f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PillButton(label = "Cancel", filled = false, onClick = onDismiss)
                PillButton(label = "Download anyway", filled = true, onClick = onConfirm)
            }
        }
    }
}

@Composable
private fun PlaylistPickerDialog(
    targetTitle: String,
    songId: Long,
    playlists: List<UserPlaylist>,
    onSelect: (UserPlaylist) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val shape = RoundedCornerShape(22.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .clip(shape)
                .background(NomaBackground)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), shape)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add to playlist",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface
                    )
                    Text(
                        text = targetTitle,
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        color = NomaOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(NomaCardSurface)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), CircleShape)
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

            if (playlists.isEmpty()) {
                Text(
                    text = "No playlists yet. Create one in Library first.",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 12.5.sp,
                    color = NomaOnSurfaceVariant,
                    lineHeight = 18.sp
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        val alreadyIn = songId in playlist.songIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !alreadyIn) { onSelect(playlist) }
                                .padding(horizontal = 8.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    fontFamily = PlusJakartaSansFamily,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NomaOnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (alreadyIn) {
                                        "Already added · ${playlist.songIds.size} tracks"
                                    } else {
                                        "${playlist.songIds.size} tracks"
                                    },
                                    fontFamily = PlusJakartaSansFamily,
                                    fontSize = 11.5.sp,
                                    color = NomaOnSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (alreadyIn) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Already in playlist",
                                    tint = NomaOnSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourcePickerDialog(
    item: DownloadQueueItem,
    candidates: List<ScoredCandidate>,
    onConfirm: (AudioCandidate, AudioFormatPreference) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedVideoId by remember(item.id) { mutableStateOf<String?>(null) }
    var format by remember(item.id) { mutableStateOf(AcquisitionManager.preferredFormat(context)) }
    val selectedCandidate = candidates.firstOrNull { it.candidate.videoId == selectedVideoId }?.candidate

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val shape = RoundedCornerShape(22.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .clip(shape)
                .background(NomaBackground)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), shape)
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Choose a source",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface
                    )
                    Text(
                        text = "${item.target.title} · ${item.target.artist}",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        color = NomaOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(NomaCardSurface)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), CircleShape)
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
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "We couldn't automatically match an official upload. Pick the recording that matches this track.",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 11.5.sp,
                color = NomaOnSurfaceVariant,
                lineHeight = 16.sp
            )
            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(candidates, key = { it.candidate.videoId }) { scored ->
                    val candidate = scored.candidate
                    val isSelected = candidate.videoId == selectedVideoId
                    val cardShape = RoundedCornerShape(12.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(NomaCardSurface)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) NomaOnSurface else NomaOutlineVariant.copy(alpha = 0.35f),
                                shape = cardShape
                            )
                            .clickable {
                                selectedVideoId = if (isSelected) null else candidate.videoId
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = candidate.title,
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaOnSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 17.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val uploader = candidate.uploader.trim()
                            val duration = if (candidate.durationSec > 0) {
                                "%d:%02d".format(candidate.durationSec / 60, candidate.durationSec % 60)
                            } else {
                                null
                            }
                            val subtitle = listOfNotNull(uploader.takeIf { it.isNotEmpty() }, duration)
                                .joinToString(" · ")
                            if (subtitle.isNotEmpty()) {
                                Text(
                                    text = subtitle,
                                    fontFamily = PlusJakartaSansFamily,
                                    fontSize = 11.sp,
                                    color = NomaOnSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val warnings = buildList {
                                scored.match.flags.forEach { add(it.label) }
                                if (TrackMatcher.hasDurationGap(scored.match)) {
                                    add("Duration ±${scored.match.durationDeltaSec}s")
                                }
                            }
                            if (warnings.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = warnings.joinToString(" · "),
                                    fontFamily = PlusJakartaSansFamily,
                                    fontSize = 10.5.sp,
                                    color = NomaOnSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        val high = scored.match.confidence == MatchConfidence.HIGH
                        Column(horizontalAlignment = Alignment.End) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (high) NomaOnSurface else NomaSurfaceContainer)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "${(scored.match.score.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                                    fontFamily = PlusJakartaSansFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (high) NomaOnPrimary else NomaOnSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = scored.match.confidence.label,
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 9.5.sp,
                                color = NomaOnSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Output format",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaOnSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudioFormatPreference.entries.forEach { option ->
                    val selected = option == format
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) NomaOnSurface else NomaSurfaceContainer)
                            .border(
                                1.dp,
                                if (selected) NomaOnSurface else NomaOutlineVariant.copy(alpha = 0.4f),
                                CircleShape
                            )
                            .clickable { format = option }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = option.label,
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) NomaOnPrimary else NomaOnSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PillButton(label = "Cancel", filled = false, onClick = onDismiss)
                PillButton(
                    label = "Download",
                    filled = true,
                    enabled = selectedCandidate != null,
                    onClick = { selectedCandidate?.let { onConfirm(it, format) } }
                )
            }
        }
    }
}

@Composable
private fun PillButton(
    label: String,
    filled: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                when {
                    filled && enabled -> NomaOnSurface
                    filled -> NomaOnSurface.copy(alpha = 0.4f)
                    else -> NomaSurfaceContainer
                }
            )
            .border(
                1.dp,
                if (filled) {
                    NomaOnSurface.copy(alpha = if (enabled) 1f else 0.4f)
                } else {
                    NomaOutlineVariant.copy(alpha = 0.4f)
                },
                CircleShape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                filled && enabled -> NomaOnPrimary
                filled -> NomaOnPrimary.copy(alpha = 0.7f)
                else -> NomaOnSurface
            }
        )
    }
}
