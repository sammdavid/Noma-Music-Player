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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.example.noma.player.PlayerViewModel
import com.example.noma.ui.components.TrackArtwork
import com.example.noma.ui.components.rememberHomeCardStyle
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private val MetaHorizontalMargin = 20.dp
private val MetaPillBorder: Color get() = NomaOutlineVariant.copy(alpha = 0.35f)

@Composable
fun MetadataUtilityScreen(
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel? = null,
    initialSongId: Long? = null
) {
    val allSongs by playerViewModel?.songs?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("Missing info") }
    var editingSong by remember { mutableStateOf<Song?>(null) }

    LaunchedEffect(initialSongId, allSongs) {
        if (initialSongId != null && editingSong == null) {
            editingSong = allSongs.firstOrNull { it.id == initialSongId }
        }
    }

    val missingInfoCount = remember(allSongs) {
        allSongs.count { MetadataTagRepository.isMissingCoreInfo(it) }
    }
    val foreignCount = remember(allSongs) {
        allSongs.count {
            MetadataTagRepository.hasNonLatinScript(it.title) ||
                MetadataTagRepository.hasNonLatinScript(it.artist) ||
                MetadataTagRepository.hasNonLatinScript(it.album)
        }
    }
    val noDateCount = remember(allSongs) { allSongs.count { it.year == null } }
    val noGenreCount = remember(allSongs) { allSongs.count { it.genre.isNullOrBlank() } }

    val filters = remember(allSongs.size, missingInfoCount, foreignCount, noDateCount, noGenreCount) {
        listOf(
            "Missing info" to missingInfoCount,
            "Foreign tags" to foreignCount,
            "No date" to noDateCount,
            "No genre" to noGenreCount,
            "All tracks" to allSongs.size
        )
    }

    val filteredSongs = remember(allSongs, searchQuery, selectedFilter) {
        val base = when (selectedFilter) {
            "Missing info" -> allSongs.filter { MetadataTagRepository.isMissingCoreInfo(it) }
            "Foreign tags" -> allSongs.filter {
                MetadataTagRepository.hasNonLatinScript(it.title) ||
                    MetadataTagRepository.hasNonLatinScript(it.artist) ||
                    MetadataTagRepository.hasNonLatinScript(it.album)
            }
            "No date" -> allSongs.filter { it.year == null }
            "No genre" -> allSongs.filter { it.genre.isNullOrBlank() }
            else -> allSongs
        }
        if (searchQuery.isBlank()) base else base.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.artist.contains(searchQuery, ignoreCase = true) ||
                it.album.contains(searchQuery, ignoreCase = true)
        }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val cardStyle = rememberHomeCardStyle()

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
            // Top Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(NomaCardSurface)
                        .border(1.dp, MetaPillBorder, CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Metadata Utility",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface
                    )
                    Text(
                        text = "Pick & mix tags across 5 providers",
                        fontSize = 12.sp,
                        color = NomaOnSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = navBarBottom + 32.dp)
            ) {
                // Library Health Summary Card
                item(key = "health_summary") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = MetaHorizontalMargin, vertical = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardStyle.fillBrush)
                            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HealthStatColumn(label = "Library", value = "${allSongs.size}")
                        HealthStatColumn(label = "Missing info", value = "$missingInfoCount")
                        HealthStatColumn(label = "Foreign", value = "$foreignCount")
                    }
                }

                // Search Bar + Filter Chips
                item(key = "search_and_filters") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text("Search tracks to edit...", color = NomaOnSurfaceVariant, fontSize = 13.sp)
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
                                if (searchQuery.isNotEmpty()) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear search",
                                        tint = NomaOnSurfaceVariant,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable { searchQuery = "" }
                                    )
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = NomaCardSurface,
                                unfocusedContainerColor = NomaCardSurface,
                                focusedBorderColor = NomaOnSurface,
                                unfocusedBorderColor = MetaPillBorder,
                                focusedTextColor = NomaOnSurface,
                                unfocusedTextColor = NomaOnSurface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = MetaHorizontalMargin, vertical = 6.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = MetaHorizontalMargin, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            filters.forEach { (label, count) ->
                                val isSelected = selectedFilter == label
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isSelected) NomaOnSurface else NomaCardSurface)
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) NomaOnSurface else MetaPillBorder,
                                            shape = CircleShape
                                        )
                                        .clickable { selectedFilter = label }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "$label ($count)",
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSelected) NomaOnPrimary else NomaOnSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }

                if (filteredSongs.isEmpty()) {
                    item(key = "empty_state") {
                        Text(
                            text = if (searchQuery.isNotBlank()) "No matching tracks found" else "All tracks look clean in this category",
                            fontSize = 13.sp,
                            color = NomaOnSurfaceVariant,
                            modifier = Modifier.padding(horizontal = MetaHorizontalMargin, vertical = 20.dp)
                        )
                    }
                } else {
                    itemsIndexed(
                        items = filteredSongs,
                        key = { _, s -> "meta_song_${s.id}" }
                    ) { index, song ->
                        MetadataTrackRow(
                            song = song,
                            showDivider = index < filteredSongs.lastIndex,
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

@Composable
private fun HealthStatColumn(
    label: String,
    value: String
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = NomaOnSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = NomaOnSurface
        )
    }
}

@Composable
private fun MetadataTrackRow(
    song: Song,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    val issues = remember(song) {
        buildList {
            if (song.year == null) add("No date")
            if (song.genre.isNullOrBlank()) add("No genre")
            if (MetadataTagRepository.hasNonLatinScript(song.title) ||
                MetadataTagRepository.hasNonLatinScript(song.artist) ||
                MetadataTagRepository.hasNonLatinScript(song.album)
            ) {
                add("Non-Latin")
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = MetaHorizontalMargin, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                TrackArtwork(
                    artworkUri = song.albumArtUri,
                    contentDescription = song.title,
                    iconSize = 18.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${song.artist} · ${song.album}",
                    fontSize = 11.5.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (issues.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        issues.take(3).forEach { badge ->
                            Text(
                                text = badge,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = NomaOnSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(NomaSurfaceContainer)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Edit tags",
                tint = NomaOnSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
        }

        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MetaHorizontalMargin)
                    .height(0.6.dp)
                    .background(NomaOutlineVariant.copy(alpha = 0.28f))
            )
        }
    }
}

@Composable
private fun TrackTagEditorDialog(
    song: Song,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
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
    var onlineQuery by remember(song.id) { mutableStateOf("${song.title} ${song.artist}".trim()) }
    var isFetchingProviders by remember(song.id) { mutableStateOf(false) }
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
        onlineQuery = "${loaded.title} ${loaded.artist}".trim()
        isLoadingTags = false

        isFetchingProviders = true
        suggestions = MetadataTagRepository.fetchAggregatedTagSuggestions(
            query = onlineQuery,
            hintTitle = loaded.title,
            hintArtist = loaded.artist,
            hintAlbum = loaded.album,
            hintDurationMs = song.duration,
            isManualQuery = false
        )
        isFetchingProviders = false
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
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(NomaBackground)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Editor Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(NomaCardSurface)
                            .border(1.dp, MetaPillBorder, CircleShape)
                            .clickable(enabled = !isSaving, onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = NomaOnSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Edit Metadata",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = NomaOnSurface
                        )
                        Text(
                            text = song.codec ?: "Audio",
                            fontSize = 11.sp,
                            color = NomaOnSurfaceVariant
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(NomaOnSurface)
                        .clickable(enabled = !isSaving && !isLoadingTags) {
                            performWrite { sender ->
                                writePermissionLauncher.launch(
                                    IntentSenderRequest.Builder(sender).build()
                                )
                            }
                        }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = NomaOnPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = "Save to file",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnPrimary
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
                        .padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // ── Provider Search Bar (re-query anytime with custom/English text) ──
                    val providerCardStyle = rememberHomeCardStyle()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(providerCardStyle.fillBrush)
                            .border(1.dp, providerCardStyle.borderBrush, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Provider Lookup",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = NomaOnSurface
                            )
                            if (isFetchingProviders) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = NomaOnSurfaceVariant,
                                        strokeWidth = 1.8.dp,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "Scanning 5 sources...",
                                        fontSize = 11.sp,
                                        color = NomaOnSurfaceVariant
                                    )
                                }
                            } else {
                                val count = suggestions.respondedProviders.size
                                Text(
                                    text = if (count > 0) "$count of 5 matched" else "Offline / no match",
                                    fontSize = 11.sp,
                                    color = NomaOnSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = onlineQuery,
                                onValueChange = { onlineQuery = it },
                                placeholder = {
                                    Text("Search song or English title...", fontSize = 12.5.sp, color = NomaOnSurfaceVariant)
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = NomaBackground,
                                    unfocusedContainerColor = NomaBackground,
                                    focusedBorderColor = NomaOnSurface,
                                    unfocusedBorderColor = MetaPillBorder,
                                    focusedTextColor = NomaOnSurface,
                                    unfocusedTextColor = NomaOnSurface
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(NomaOnSurface)
                                    .clickable(enabled = !isFetchingProviders) {
                                        scope.launch {
                                            isFetchingProviders = true
                                            suggestions = MetadataTagRepository.fetchAggregatedTagSuggestions(
                                                query = onlineQuery,
                                                hintTitle = title,
                                                hintArtist = artist,
                                                hintAlbum = album,
                                                hintDurationMs = song.duration,
                                                isManualQuery = true
                                            )
                                            isFetchingProviders = false
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh providers",
                                    tint = NomaOnPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        if (suggestions.matches.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NomaBackground.copy(alpha = 0.65f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "Verified matches",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NomaOnSurfaceVariant
                                )
                                suggestions.matches.forEach { m ->
                                    val durText = m.durationMs?.let { ms ->
                                        val s = ms / 1000L
                                        "%d:%02d".format(s / 60L, s % 60L)
                                    }
                                    val metaBits = listOfNotNull(
                                        m.releaseDate?.take(4),
                                        durText
                                    ).joinToString(" · ")

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = m.provider,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = NomaOnSurface,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(NomaSurfaceContainer)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                        Text(
                                            text = "${m.matchedTitle} — ${m.matchedArtist}",
                                            fontSize = 11.sp,
                                            color = NomaOnSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (metaBits.isNotEmpty()) {
                                            Text(
                                                text = metaBits,
                                                fontSize = 10.sp,
                                                color = NomaOnSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ── Cover Art Picker (Compare Current vs Providers vs Gallery) ──
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Cover art",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaOnSurface
                            )
                            if (isDownloadingCover) {
                                CircularProgressIndicator(
                                    color = NomaOnSurface,
                                    strokeWidth = 1.8.dp,
                                    modifier = Modifier.size(13.dp)
                                )
                            } else {
                                Text(
                                    text = "Selected: $selectedCoverSource",
                                    fontSize = 11.sp,
                                    color = NomaOnSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // 1. Current embedded cover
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
                                        iconSize = 24.dp,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            // 2. Custom gallery pick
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
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }

                            // 3. Provider cover options (Apple Music, Deezer, MusicBrainz, TheAudioDB)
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
                                                Toast.makeText(context, "Could not download ${cover.provider} cover", Toast.LENGTH_SHORT).show()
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
                    }

                    // ── Per-Tag Mix-and-Match Fields ─────────────────────────
                    TagFieldWithSuggestions(
                        label = "Title",
                        value = title,
                        onValueChange = { title = it },
                        suggestions = suggestions.titles
                    )

                    TagFieldWithSuggestions(
                        label = "Artist",
                        value = artist,
                        onValueChange = { artist = it },
                        suggestions = suggestions.artists
                    )

                    TagFieldWithSuggestions(
                        label = "Genre",
                        value = genre,
                        onValueChange = { genre = it },
                        suggestions = suggestions.genres
                    )

                    TagFieldWithSuggestions(
                        label = "Album",
                        value = album,
                        onValueChange = { album = it },
                        suggestions = suggestions.albums
                    )

                    TagFieldWithSuggestions(
                        label = "Album artist",
                        value = albumArtist,
                        onValueChange = { albumArtist = it },
                        suggestions = suggestions.albumArtists
                    )

                    TagFieldWithSuggestions(
                        label = "Release date",
                        value = date,
                        onValueChange = { date = it },
                        placeholder = "YYYY-MM-DD",
                        suggestions = suggestions.releaseDates
                    )

                    TagFieldWithSuggestions(
                        label = "Track #",
                        value = trackNumber,
                        onValueChange = { trackNumber = it.filter { ch -> ch.isDigit() } },
                        placeholder = "1",
                        suggestions = suggestions.trackNumbers
                    )

                    Text(
                        text = "Tap any provider chip to apply just that tag, or type freely. Embedded lyrics and other tags stay intact.",
                        fontSize = 11.5.sp,
                        color = NomaOnSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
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
            .width(74.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) NomaOnSurface else MetaPillBorder,
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            content()
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(NomaOnSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = NomaOnPrimary,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isSelected) NomaOnSurface else NomaOnSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TagFieldWithSuggestions(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<TagSuggestion>,
    placeholder: String? = null
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label, fontSize = 12.sp, color = NomaOnSurfaceVariant) },
            placeholder = placeholder?.let { { Text(it, fontSize = 13.sp, color = NomaOnSurfaceVariant) } },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = NomaCardSurface,
                unfocusedContainerColor = NomaCardSurface,
                focusedBorderColor = NomaOnSurface,
                unfocusedBorderColor = MetaPillBorder,
                focusedTextColor = NomaOnSurface,
                unfocusedTextColor = NomaOnSurface
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (suggestions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                suggestions.forEach { option ->
                    val isSelected = value.trim().equals(option.value.trim(), ignoreCase = true)
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (isSelected) NomaOnSurface else NomaCardSurface)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) NomaOnSurface else MetaPillBorder,
                                shape = RoundedCornerShape(11.dp)
                            )
                            .clickable { onValueChange(option.value) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (option.hasConsensus) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Multiple providers agree",
                                    tint = if (isSelected) NomaOnPrimary else NomaOnSurface,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            Text(
                                text = option.value,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) NomaOnPrimary else NomaOnSurface,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = option.providerLabel,
                            fontSize = 9.5.sp,
                            color = if (isSelected) NomaOnPrimary.copy(alpha = 0.78f) else NomaOnSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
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
