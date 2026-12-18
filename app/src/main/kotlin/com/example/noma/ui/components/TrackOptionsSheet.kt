package com.example.noma.ui.components

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.noma.data.EditableTrackTags
import com.example.noma.data.MetadataTagRepository
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.data.formattedDuration
import com.example.noma.data.splitArtistNames
import com.example.noma.player.UserPlaylist
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val SheetDestructiveRed = Color(0xFFE53935)
private val SheetBorder: Color get() = NomaOutlineVariant.copy(alpha = 0.35f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsBottomSheet(
    song: Song,
    userPlaylists: List<UserPlaylist>,
    currentPlaylistId: String? = null,
    canRemoveFromPlaylist: Boolean = false,
    isFavorite: Boolean = false,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: (UserPlaylist) -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    onGoToAlbum: ((String) -> Unit)? = null,
    onGoToArtist: ((String) -> Unit)? = null,
    onOpenMetadataEditor: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showDetailsDialog by remember { mutableStateOf(false) }

    val otherPlaylists = remember(userPlaylists, currentPlaylistId) {
        userPlaylists.filter { it.id != currentPlaylistId }
    }
    val primaryArtist = remember(song.artist) {
        splitArtistNames(song.artist).firstOrNull()?.takeIf {
            it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true)
        }
    }
    val validAlbum = remember(song.album) {
        song.album.trim().takeIf {
            it.isNotEmpty() && !it.equals("Unknown Album", ignoreCase = true)
        }
    }

    if (!showDetailsDialog && !showPlaylistPicker) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = NomaBackground,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 6.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(NomaOutlineVariant.copy(alpha = 0.55f))
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
            ) {
                // Track Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                    ) {
                        TrackArtwork(
                            artworkUri = song.albumArtUri,
                            contentDescription = song.displayTitle,
                            iconSize = 20.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.displayTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = NomaOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(song.artist)
                                if (validAlbum != null) append(" · $validAlbum")
                            },
                            fontSize = 12.sp,
                            color = NomaOnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val specLine = listOfNotNull(
                            song.codec,
                            song.bitrate?.let { "$it kbps" },
                            song.formattedDuration()
                        ).joinToString(" · ")
                        Text(
                            text = specLine,
                            fontSize = 11.sp,
                            color = NomaOnSurfaceVariant.copy(alpha = 0.78f),
                            maxLines = 1
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .height(0.6.dp)
                        .background(NomaOutlineVariant.copy(alpha = 0.3f))
                )

                if (onToggleFavorite != null) {
                    TrackOptionRow(
                        icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        label = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
                        onClick = {
                            onToggleFavorite()
                            onDismiss()
                        }
                    )
                }

                // Queue actions
                TrackOptionRow(
                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    label = "Play next",
                    onClick = {
                        onPlayNext()
                        onDismiss()
                    }
                )
                TrackOptionRow(
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    label = "Add to queue",
                    onClick = {
                        onAddToQueue()
                        onDismiss()
                    }
                )

                if (otherPlaylists.isNotEmpty()) {
                    TrackOptionRow(
                        icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                        label = if (currentPlaylistId != null) "Add to another playlist" else "Add to playlist",
                        onClick = { showPlaylistPicker = true }
                    )
                }

                // Navigation shortcuts
                if (validAlbum != null && onGoToAlbum != null) {
                    TrackOptionRow(
                        icon = Icons.Default.Album,
                        label = "Go to album",
                        onClick = {
                            onDismiss()
                            onGoToAlbum(validAlbum)
                        }
                    )
                }
                if (primaryArtist != null && onGoToArtist != null) {
                    TrackOptionRow(
                        icon = Icons.Default.Person,
                        label = "Go to artist",
                        onClick = {
                            onDismiss()
                            onGoToArtist(primaryArtist)
                        }
                    )
                }

                // Metadata & File actions
                TrackOptionRow(
                    icon = Icons.Default.Info,
                    label = "Song details & metadata",
                    onClick = { showDetailsDialog = true }
                )

                TrackOptionRow(
                    icon = Icons.Default.IosShare,
                    label = "Share audio file",
                    onClick = {
                        onDismiss()
                        shareAudioFile(context, song)
                    }
                )

                // Destructive playlist removal (only for editable playlists)
                if (canRemoveFromPlaylist && onRemoveFromPlaylist != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp)
                            .height(0.6.dp)
                            .background(NomaOutlineVariant.copy(alpha = 0.3f))
                    )
                    TrackOptionRow(
                        icon = Icons.Default.RemoveCircleOutline,
                        label = "Remove from playlist",
                        tint = SheetDestructiveRed,
                        onClick = {
                            onRemoveFromPlaylist()
                            onDismiss()
                        }
                    )
                }
            }
        }
    }

    if (showPlaylistPicker) {
        AddToPlaylistPickerDialog(
            song = song,
            playlists = otherPlaylists,
            onSelect = { playlist ->
                onAddToPlaylist(playlist)
                showPlaylistPicker = false
                onDismiss()
            },
            onDismiss = {
                showPlaylistPicker = false
                onDismiss()
            }
        )
    }

    if (showDetailsDialog) {
        SongDetailsDialog(
            song = song,
            onEditMetadata = onOpenMetadataEditor?.let { openEditor ->
                {
                    showDetailsDialog = false
                    onDismiss()
                    openEditor()
                }
            },
            onDismiss = {
                showDetailsDialog = false
                onDismiss()
            }
        )
    }
}

@Composable
private fun TrackOptionRow(
    icon: ImageVector,
    label: String,
    tint: Color = NomaOnSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = tint
        )
    }
}

@Composable
private fun AddToPlaylistPickerDialog(
    song: Song,
    playlists: List<UserPlaylist>,
    onSelect: (UserPlaylist) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(NomaBackground)
                .border(1.dp, SheetBorder, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Add to playlist",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(NomaCardSurface)
                        .border(1.dp, SheetBorder, CircleShape)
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

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(playlists, key = { it.id }) { pl ->
                    val alreadyIn = song.id in pl.songIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !alreadyIn) { onSelect(pl) }
                            .padding(horizontal = 8.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (alreadyIn) NomaOnSurfaceVariant else NomaOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${pl.songIds.size} ${if (pl.songIds.size == 1) "track" else "tracks"}",
                                fontSize = 11.5.sp,
                                color = NomaOnSurfaceVariant
                            )
                        }
                        if (alreadyIn) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Already in playlist",
                                tint = NomaOnSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class SongTechnicalDetails(
    val tags: EditableTrackTags?,
    val sampleRateHz: Int?,
    val bitDepthBits: Int?,
    val bitrateKbps: Int?,
    val fileLocation: String?
)

@Composable
fun SongDetailsDialog(
    song: Song,
    onEditMetadata: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var details by remember(song.id) { mutableStateOf<SongTechnicalDetails?>(null) }
    var isLoading by remember(song.id) { mutableStateOf(true) }

    LaunchedEffect(song.id) {
        isLoading = true
        details = withContext(Dispatchers.IO) { readSongDetails(context, song) }
        isLoading = false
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
                .border(1.dp, SheetBorder, RoundedCornerShape(22.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(10.dp))
                ) {
                    TrackArtwork(
                        artworkUri = song.albumArtUri,
                        contentDescription = song.title,
                        iconSize = 22.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = details?.tags?.title?.ifBlank { song.title } ?: song.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = details?.tags?.artist?.ifBlank { song.artist } ?: song.artist,
                        fontSize = 12.sp,
                        color = NomaOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(NomaCardSurface)
                        .border(1.dp, SheetBorder, CircleShape)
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.6.dp)
                    .background(NomaOutlineVariant.copy(alpha = 0.3f))
            )

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = NomaOnSurface,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                val t = details?.tags
                val formatSummary = buildList {
                    song.codec?.let { add(it) }
                    details?.bitDepthBits?.let { add("$it-bit") }
                    details?.sampleRateHz?.let { hz ->
                        val khz = if (hz % 1000 == 0) "${hz / 1000} kHz" else "%.1f kHz".format(hz / 1000f)
                        add(khz)
                    }
                    (details?.bitrateKbps ?: song.bitrate)?.let { add("$it kbps") }
                }.joinToString(" · ").ifEmpty { "Unknown" }

                val sizeText = song.sizeBytes?.let { bytes ->
                    val mb = bytes / (1024.0 * 1024.0)
                    if (mb >= 1.0) "%.2f MB".format(mb) else "${bytes / 1024L} KB"
                }

                val rows = buildList {
                    add("Album" to (t?.album?.ifBlank { song.album } ?: song.album))
                    val albumArtist = t?.albumArtist?.takeIf { it.isNotBlank() } ?: song.albumArtist
                    if (!albumArtist.isNullOrBlank()) add("Album artist" to albumArtist)
                    val date = t?.date?.takeIf { it.isNotBlank() } ?: song.year?.toString()
                    add("Release date" to (date ?: "—"))
                    val genre = t?.genre?.takeIf { it.isNotBlank() } ?: song.genre
                    add("Genre" to (genre ?: "—"))
                    val trackNum = t?.trackNumber?.takeIf { it.isNotBlank() } ?: song.trackNumber?.toString()
                    if (!trackNum.isNullOrBlank()) add("Track #" to trackNum)
                    add("Duration" to song.formattedDuration())
                    add("Audio" to formatSummary)
                    if (sizeText != null) add("File size" to sizeText)
                    val location = details?.fileLocation ?: song.displayName
                    if (!location.isNullOrBlank()) add("File" to location)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 310.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    rows.forEach { (label, value) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                color = NomaOnSurfaceVariant,
                                modifier = Modifier.width(96.dp)
                            )
                            Text(
                                text = value,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = NomaOnSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (onEditMetadata != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(NomaOnSurface)
                        .clickable(onClick = onEditMetadata)
                        .padding(vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        tint = NomaOnPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Edit metadata",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnPrimary
                    )
                }
            }
        }
    }
}

private suspend fun readSongDetails(context: Context, song: Song): SongTechnicalDetails {
    val tags = runCatching { MetadataTagRepository.readTrackTags(context, song) }.getOrNull()

    var sampleRate: Int? = null
    var bitDepth: Int? = null
    var bitrateKbps: Int? = song.bitrate

    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, song.uri)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                ?.toIntOrNull()?.takeIf { it > 0 }?.let { sampleRate = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)
                ?.toIntOrNull()?.takeIf { it > 0 }?.let { bitDepth = it }
        }
        if (bitrateKbps == null) {
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()?.takeIf { it > 0 }?.let { bitrateKbps = it / 1000 }
        }
    } catch (_: Exception) {
    } finally {
        runCatching { retriever.release() }
    }

    val fileLocation = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.query(
                song.uri,
                arrayOf(MediaStore.Audio.Media.RELATIVE_PATH, MediaStore.Audio.Media.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val rel = c.getString(0)?.trimEnd('/').orEmpty()
                    val name = c.getString(1).orEmpty()
                    if (rel.isNotBlank() && name.isNotBlank()) "$rel/$name" else name.ifBlank { null }
                } else null
            }
        } else {
            @Suppress("DEPRECATION")
            context.contentResolver.query(
                song.uri,
                arrayOf(MediaStore.Audio.Media.DATA),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        }
    }.getOrNull()

    return SongTechnicalDetails(
        tags = tags,
        sampleRateHz = sampleRate,
        bitDepthBits = bitDepth,
        bitrateKbps = bitrateKbps,
        fileLocation = fileLocation
    )
}

private fun shareAudioFile(context: Context, song: Song) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "audio/*"
        putExtra(Intent.EXTRA_STREAM, song.uri)
        putExtra(Intent.EXTRA_SUBJECT, "${song.artist} - ${song.title}")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(shareIntent, "Share ${song.title}"))
    }.onFailure {
        Toast.makeText(context, "Could not share audio file", Toast.LENGTH_SHORT).show()
    }
}
