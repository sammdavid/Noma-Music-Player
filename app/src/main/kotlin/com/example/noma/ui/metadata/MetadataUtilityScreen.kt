package com.example.noma.ui.metadata

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.imageLoader
import com.example.noma.data.AggregatedTagSuggestions
import com.example.noma.data.EditableTrackTags
import com.example.noma.data.MetadataTagRepository
import com.example.noma.data.Song
import com.example.noma.data.TagSuggestion
import com.example.noma.data.TagWriteResult
import com.example.noma.data.formattedDuration
import com.example.noma.player.PlayerViewModel
import com.example.noma.ui.components.SurfaceCardStyle
import com.example.noma.ui.components.TrackArtwork
import com.example.noma.ui.components.rememberHomeCardStyle
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaSurfaceLow
import com.example.noma.ui.theme.PlusJakartaSansFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private val MetaHorizontalMargin = 20.dp
private val MetaSubtleBorder: Color get() = NomaOutlineVariant.copy(alpha = 0.32f)

@Composable
fun MetadataUtilityScreen(
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel? = null,
    initialSongId: Long? = null
) {
    val focusManager = LocalFocusManager.current
    val allSongs by playerViewModel?.songs?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("Missing") }
    var editingSong by remember { mutableStateOf<Song?>(null) }

    LaunchedEffect(initialSongId, allSongs) {
        if (initialSongId != null && editingSong == null) {
            editingSong = allSongs.firstOrNull { it.id == initialSongId }
        }
    }

    val filters = remember {
        listOf("All", "Missing", "Foreign", "No Date", "No Genre")
    }

    val filteredSongs = remember(allSongs, searchQuery, selectedFilter) {
        val base = when (selectedFilter) {
            "Missing" -> allSongs.filter { MetadataTagRepository.isMissingCoreInfo(it) }
            "Foreign" -> allSongs.filter {
                MetadataTagRepository.hasNonLatinScript(it.title) ||
                    MetadataTagRepository.hasNonLatinScript(it.artist) ||
                    MetadataTagRepository.hasNonLatinScript(it.album)
            }
            "No Date" -> allSongs.filter { it.year == null }
            "No Genre" -> allSongs.filter { it.genre.isNullOrBlank() }
            else -> allSongs
        }
        if (searchQuery.isBlank()) base else base.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.artist.contains(searchQuery, ignoreCase = true) ||
                it.album.contains(searchQuery, ignoreCase = true)
        }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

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
            // ── 1. Top Header ────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = MetaHorizontalMargin, top = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tools",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = NomaOnSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = "Metadata Utility",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // ── 2. Search Bar (Library Screen Style) ─────────────────────────
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                textStyle = TextStyle(
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 13.sp,
                    color = NomaOnSurface
                ),
                placeholder = {
                    Text(
                        text = "Search tracks, artists, albums...",
                        fontFamily = PlusJakartaSansFamily,
                        color = NomaOnSurfaceVariant,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = NomaOnSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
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
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NomaCardSurface,
                    unfocusedContainerColor = NomaCardSurface,
                    focusedBorderColor = NomaOutlineVariant.copy(alpha = 0.65f),
                    unfocusedBorderColor = NomaOutlineVariant.copy(alpha = 0.35f),
                    focusedTextColor = NomaOnSurface,
                    unfocusedTextColor = NomaOnSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MetaHorizontalMargin)
            )

            Spacer(modifier = Modifier.height(14.dp))

            // ── 3. Underlined Filter Tabs ────────────────────────────────────
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .align(Alignment.BottomCenter)
                        .background(NomaOutlineVariant.copy(alpha = 0.25f))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = MetaHorizontalMargin),
                    horizontalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    filters.forEach { label ->
                        val isSelected = selectedFilter == label
                        Column(
                            modifier = Modifier
                                .width(IntrinsicSize.Max)
                                .clickable { selectedFilter = label }
                                .padding(top = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) NomaOnSurface else NomaOnSurfaceVariant,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(if (isSelected) NomaOnSurface else Color.Transparent)
                            )
                        }
                    }
                }
            }

            // ── 4. Unboxed Track List ────────────────────────────────────────
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = navBarBottom + 36.dp)
            ) {
                if (filteredSongs.isEmpty()) {
                    item(key = "empty_state") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = MetaHorizontalMargin, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (searchQuery.isNotBlank()) Icons.Default.Search else Icons.Default.Check,
                                contentDescription = null,
                                tint = NomaOnSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    "No matching tracks"
                                } else {
                                    "All clean in $selectedFilter"
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaOnSurface
                            )
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    "Try another title, artist, or album query."
                                } else {
                                    "Switch to All above to edit any file manually."
                                },
                                fontSize = 12.sp,
                                color = NomaOnSurfaceVariant
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredSongs,
                        key = { _, s -> "meta_song_${s.id}" }
                    ) { index, song ->
                        val isLast = index == filteredSongs.lastIndex
                        MetadataTrackRow(
                            song = song,
                            isLast = isLast,
                            onClick = { editingSong = song }
                        )
                    }
                }
            }
        }

        // Full Per-Tag Mix-and-Match Tag Editor Dialog
        editingSong?.let { song ->
            TrackTagEditorDialog(
                song = song,
                onDismiss = { editingSong = null },
                onSaved = {
                    editingSong = null
                    playerViewModel?.refreshLibraryAfterTagEdit(song.id)
                }
            )
        }
    }
}

// ── Shared In-Card Section Header (Used by TrackTagEditorDialog) ─────────────

@Composable
private fun MetaCardHeader(
    title: String,
    trailingText: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = NomaOnSurface
        )
        if (trailingText != null) {
            Text(
                text = trailingText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant
            )
        }
    }
}

// ── Unboxed Track Row ────────────────────────────────────────────────────────

@Composable
private fun MetadataTrackRow(
    song: Song,
    isLast: Boolean,
    onClick: () -> Unit
) {
    val issueCaption = remember(song) {
        val missing = buildList {
            if (song.year == null) add("Date")
            if (song.genre.isNullOrBlank()) add("Genre")
        }
        val hasForeign = MetadataTagRepository.hasNonLatinScript(song.title) ||
            MetadataTagRepository.hasNonLatinScript(song.artist) ||
            MetadataTagRepository.hasNonLatinScript(song.album)

        buildList {
            if (missing.isNotEmpty()) add("Missing: ${missing.joinToString(", ")}")
            if (hasForeign) add("Foreign")
        }.joinToString(" · ")
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = MetaHorizontalMargin, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(0.75.dp, NomaOutlineVariant.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            ) {
                TrackArtwork(
                    artworkUri = song.albumArtUri,
                    contentDescription = song.title,
                    iconSize = 18.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = song.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${song.artist} · ${song.album.ifBlank { "Unknown Album" }}",
                    fontSize = 12.5.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (issueCaption.isNotEmpty()) {
                    Text(
                        text = issueCaption,
                        fontSize = 11.5.sp,
                        color = NomaOnSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Edit tags",
                tint = NomaOnSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }

        if (!isLast) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MetaHorizontalMargin)
                    .height(1.dp)
                    .background(NomaOutlineVariant.copy(alpha = 0.22f))
            )
        }
    }
}

// ── Full-Screen Per-Tag Mix-and-Match Tag Editor ─────────────────────────────

@Composable
private fun TrackTagEditorDialog(
    song: Song,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var isLoadingTags by remember(song.id) { mutableStateOf(true) }
    var rawPropertyMap by remember(song.id) { mutableStateOf(com.kyant.taglib.PropertyMap()) }
    var embeddedCoverBytes by remember(song.id) { mutableStateOf<ByteArray?>(null) }
    var newCoverBytes by remember(song.id) { mutableStateOf<ByteArray?>(null) }
    var selectedCoverSource by remember(song.id) { mutableStateOf("Current") }
    var isDownloadingCover by remember(song.id) { mutableStateOf(false) }

    var title by remember(song.id) { mutableStateOf(song.title) }
    var artist by remember(song.id) { mutableStateOf(song.artist) }
    var album by remember(song.id) { mutableStateOf(song.album) }
    var albumArtist by remember(song.id) { mutableStateOf(song.albumArtist ?: "") }
    var date by remember(song.id) { mutableStateOf(song.year?.toString() ?: "") }
    var genre by remember(song.id) { mutableStateOf(song.genre ?: "") }
    var trackNumber by remember(song.id) { mutableStateOf(song.trackNumber?.toString() ?: "") }

    // 5-Provider Per-Tag Suggestions state
    var suggestions by remember(song.id) { mutableStateOf(AggregatedTagSuggestions()) }

    var isSaving by remember(song.id) { mutableStateOf(false) }
    var pendingSaveAfterPermission by remember(song.id) { mutableStateOf(false) }

    // Load file tags and automatically fetch per-tag suggestions across all 5 keyless providers
    LaunchedEffect(song.id) {
        isLoadingTags = true
        val loaded = MetadataTagRepository.readTrackTags(context, song)
        title = loaded.title
        artist = loaded.artist
        album = loaded.album
        albumArtist = loaded.albumArtist
        date = loaded.date
        genre = loaded.genre
        trackNumber = loaded.trackNumber
        embeddedCoverBytes = loaded.embeddedCoverBytes
        rawPropertyMap = loaded.rawPropertyMap
        val lookupQuery = "${loaded.title} ${loaded.artist}".trim()
        isLoadingTags = false

        suggestions = MetadataTagRepository.fetchAggregatedTagSuggestions(
            query = lookupQuery,
            hintTitle = loaded.title,
            hintArtist = loaded.artist,
            hintAlbum = loaded.album,
            hintDurationMs = song.duration,
            isManualQuery = false
        )
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) { decodeSquareCoverJpeg(context, uri) }
                if (bytes != null) {
                    newCoverBytes = bytes
                    selectedCoverSource = "Gallery"
                } else {
                    Toast.makeText(context, "Could not load selected image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun performWrite(onNeedsPermission: ((android.content.IntentSender) -> Unit)? = null) {
        scope.launch {
            isSaving = true
            val edited = EditableTrackTags(
                title = title,
                artist = artist,
                album = album,
                albumArtist = albumArtist,
                date = date,
                genre = genre,
                trackNumber = trackNumber,
                embeddedCoverBytes = embeddedCoverBytes,
                rawPropertyMap = rawPropertyMap
            )
            when (val result = MetadataTagRepository.writeTrackTags(context, song, edited, newCoverBytes)) {
                is TagWriteResult.Success -> {
                    if (newCoverBytes != null) {
                        context.imageLoader.memoryCache?.clear()
                    }
                    isSaving = false
                    Toast.makeText(context, "Metadata saved to file", Toast.LENGTH_SHORT).show()
                    onSaved()
                }
                is TagWriteResult.NeedsWritePermission -> {
                    isSaving = false
                    if (onNeedsPermission != null) {
                        pendingSaveAfterPermission = true
                        onNeedsPermission(result.intentSender)
                    } else {
                        Toast.makeText(context, "Write permission denied", Toast.LENGTH_SHORT).show()
                    }
                }
                is TagWriteResult.Error -> {
                    isSaving = false
                    Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK && pendingSaveAfterPermission) {
            pendingSaveAfterPermission = false
            performWrite()
        } else {
            pendingSaveAfterPermission = false
            isSaving = false
            Toast.makeText(context, "Write permission was not granted", Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(NomaBackground)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // ── 1. Top Header Bar (Unboxed Editorial Style) ──────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = MetaHorizontalMargin, top = 8.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    enabled = !isSaving
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                ) {
                    Text(
                        text = "Metadata",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = NomaOnSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = "Edit Metadata",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isSaving && !isLoadingTags) {
                            focusManager.clearFocus()
                            performWrite { sender ->
                                writePermissionLauncher.launch(
                                    IntentSenderRequest.Builder(sender).build()
                                )
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = NomaOnSurface,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = "Save",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnSurface
                        )
                    }
                }
            }

            if (isLoadingTags) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = NomaOnSurface, strokeWidth = 2.dp)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = MetaHorizontalMargin)
                        .padding(top = 6.dp, bottom = 40.dp)
                ) {
                    // ── 2. Cover Art Selector ────────────────────────────────
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Cover Art",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = NomaOnSurfaceVariant
                        )
                        if (isDownloadingCover) {
                            CircularProgressIndicator(
                                color = NomaOnSurfaceVariant,
                                strokeWidth = 1.5.dp,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Current embedded cover
                        val currentBitmap = remember(embeddedCoverBytes) {
                            embeddedCoverBytes?.let {
                                runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()
                            }
                        }
                        CoverChoiceTile(
                            label = "Current",
                            isSelected = selectedCoverSource == "Current",
                            onClick = {
                                newCoverBytes = null
                                selectedCoverSource = "Current"
                            }
                        ) {
                            if (currentBitmap != null) {
                                Image(
                                    bitmap = currentBitmap.asImageBitmap(),
                                    contentDescription = "Current cover",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                TrackArtwork(
                                    artworkUri = song.albumArtUri,
                                    contentDescription = song.title,
                                    iconSize = 20.dp,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        // Gallery pick
                        val customBitmap = remember(newCoverBytes, selectedCoverSource) {
                            if (selectedCoverSource == "Gallery") {
                                newCoverBytes?.let {
                                    runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()
                                }
                            } else null
                        }
                        CoverChoiceTile(
                            label = "Gallery",
                            isSelected = selectedCoverSource == "Gallery",
                            onClick = {
                                coverPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ) {
                            if (customBitmap != null) {
                                Image(
                                    bitmap = customBitmap.asImageBitmap(),
                                    contentDescription = "Gallery cover",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(NomaSurfaceContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Image,
                                        contentDescription = "Pick from gallery",
                                        tint = NomaOnSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        // Provider cover thumbnails (Apple Music, Deezer, etc.)
                        suggestions.covers.forEach { cover ->
                            CoverChoiceTile(
                                label = cover.provider,
                                isSelected = selectedCoverSource == cover.provider,
                                onClick = {
                                    scope.launch {
                                        isDownloadingCover = true
                                        val downloaded = MetadataTagRepository.downloadCoverBytes(cover.url)
                                        isDownloadingCover = false
                                        if (downloaded != null) {
                                            newCoverBytes = downloaded
                                            selectedCoverSource = cover.provider
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "Could not download ${cover.provider} cover",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            ) {
                                AsyncImage(
                                    model = cover.url,
                                    contentDescription = "${cover.provider} cover",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(26.dp))

                    // ── 3. Metadata Form (Unboxed Underline Inputs) ──────────
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        UnderlineTagField(
                            label = "Title",
                            value = title,
                            onValueChange = { title = it },
                            placeholder = "Add title",
                            suggestions = suggestions.titles
                        )

                        UnderlineTagField(
                            label = "Artist",
                            value = artist,
                            onValueChange = { artist = it },
                            placeholder = "Add artist",
                            suggestions = suggestions.artists
                        )

                        UnderlineTagField(
                            label = "Genre",
                            value = genre,
                            onValueChange = { genre = it },
                            placeholder = "Add genre",
                            suggestions = suggestions.genres
                        )

                        UnderlineTagField(
                            label = "Album",
                            value = album,
                            onValueChange = { album = it },
                            placeholder = "Add album",
                            suggestions = suggestions.albums
                        )

                        UnderlineTagField(
                            label = "Album Artist",
                            value = albumArtist,
                            onValueChange = { albumArtist = it },
                            placeholder = "Add album artist",
                            suggestions = suggestions.albumArtists
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            UnderlineTagField(
                                label = "Release Date",
                                value = date,
                                onValueChange = { date = it },
                                placeholder = "YYYY-MM-DD",
                                suggestions = suggestions.releaseDates,
                                modifier = Modifier.weight(1f)
                            )

                            UnderlineTagField(
                                label = "Track #",
                                value = trackNumber,
                                onValueChange = { trackNumber = it.filter { ch -> ch.isDigit() } },
                                placeholder = "1",
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done,
                                suggestions = suggestions.trackNumbers,
                                onSuggestionSelect = { trackNumber = it.filter { ch -> ch.isDigit() } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverChoiceTile(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(
                    width = if (isSelected) 1.75.dp else 1.dp,
                    color = if (isSelected) NomaOnSurface else NomaOutlineVariant.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(8.dp)
                )
        ) {
            content()
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isSelected) NomaOnSurface else NomaOnSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UnderlineTagField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<TagSuggestion>,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onSuggestionSelect: (String) -> Unit = onValueChange
) {
    var isFocused by remember { mutableStateOf(false) }

    val topSuggestion = remember(suggestions, value) {
        suggestions.firstOrNull { option ->
            option.value.isNotBlank() &&
                !option.value.trim().equals(value.trim(), ignoreCase = true)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = NomaOnSurfaceVariant
        )

        Spacer(modifier = Modifier.height(6.dp))

        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = PlusJakartaSansFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                color = NomaOnSurface
            ),
            cursorBrush = SolidColor(NomaOnSurface),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = imeAction
            ),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    if (value.isEmpty() && placeholder != null) {
                        Text(
                            text = placeholder,
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 15.sp,
                            color = NomaOnSurfaceVariant.copy(alpha = 0.55f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    innerTextField()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    if (isFocused) NomaOnSurface else NomaOutlineVariant.copy(alpha = 0.35f)
                )
        )

        if (topSuggestion != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Use: ${topSuggestion.value} · ${topSuggestion.providerLabel}",
                fontSize = 12.sp,
                color = NomaOnSurfaceVariant,
                textDecoration = TextDecoration.Underline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { onSuggestionSelect(topSuggestion.value) }
            )
        }
    }
}

private fun decodeSquareCoverJpeg(context: Context, uri: Uri, maxDim: Int = 1000): ByteArray? {
    return runCatching {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val largest = max(info.size.width, info.size.height)
                if (largest > maxDim) {
                    val ratio = maxDim.toFloat() / largest.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * ratio).roundToInt().coerceAtLeast(1),
                        (info.size.height * ratio).roundToInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } ?: return@runCatching null

        val side = minOf(raw.width, raw.height)
        val x = (raw.width - side) / 2
        val y = (raw.height - side) / 2
        val cropped = Bitmap.createBitmap(raw, x, y, side, side)
        val out = ByteArrayOutputStream()
        cropped.compress(Bitmap.CompressFormat.JPEG, 92, out)
        out.toByteArray()
    }.getOrNull()
}
