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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
    val attentionCount = remember(allSongs) {
        allSongs.count {
            MetadataTagRepository.isMissingCoreInfo(it) ||
                MetadataTagRepository.hasNonLatinScript(it.title) ||
                MetadataTagRepository.hasNonLatinScript(it.artist) ||
                MetadataTagRepository.hasNonLatinScript(it.album)
        }
    }
    val cleanCount = (allSongs.size - attentionCount).coerceAtLeast(0)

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
            // ── Minimal Editorial Top Bar ────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MetaHorizontalMargin, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(cardStyle.fillBrush)
                        .border(1.dp, cardStyle.borderBrush, CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(19.dp)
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
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = navBarBottom + 36.dp)
            ) {
                // ── 1. Tag Health Overview Card (Matches ProfileIdentityCard) ──
                item(key = "health_summary") {
                    MetadataHealthCard(
                        cardStyle = cardStyle,
                        totalCount = allSongs.size,
                        cleanCount = cleanCount,
                        missingInfoCount = missingInfoCount,
                        foreignCount = foreignCount,
                        modifier = Modifier.padding(horizontal = MetaHorizontalMargin)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // ── 2. Search Input + Pill Category Switcher ──────────────────
                item(key = "search_and_filters") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            textStyle = TextStyle(
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 13.5.sp,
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
                                unfocusedBorderColor = MetaSubtleBorder,
                                focusedTextColor = NomaOnSurface,
                                unfocusedTextColor = NomaOnSurface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = MetaHorizontalMargin)
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = MetaHorizontalMargin),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            filters.forEach { (label, count) ->
                                val isSelected = selectedFilter == label
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .then(
                                            if (isSelected) {
                                                Modifier.background(NomaOnSurface)
                                            } else {
                                                Modifier
                                                    .background(cardStyle.fillBrush)
                                                    .border(1.dp, cardStyle.borderBrush, CircleShape)
                                            }
                                        )
                                        .clickable { selectedFilter = label }
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSelected) NomaOnPrimary else NomaOnSurface
                                    )
                                    Text(
                                        text = "$count",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) {
                                            NomaOnPrimary.copy(alpha = 0.75f)
                                        } else {
                                            NomaOnSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                // ── 3. Grouped Track List / Empty State Card ──────────────────
                if (filteredSongs.isEmpty()) {
                    item(key = "empty_state") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = MetaHorizontalMargin)
                                .clip(RoundedCornerShape(16.dp))
                                .background(cardStyle.fillBrush)
                                .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(16.dp))
                                .padding(vertical = 28.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(NomaSurfaceContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (searchQuery.isNotBlank()) Icons.Default.Search else Icons.Default.Check,
                                    contentDescription = null,
                                    tint = NomaOnSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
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
                                    "Switch to All tracks above to edit any file manually."
                                },
                                fontSize = 12.sp,
                                color = NomaOnSurfaceVariant
                            )
                        }
                    }
                } else {
                    // Continuous grouped card header cap
                    item(key = "list_card_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = MetaHorizontalMargin)
                                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                                .background(NomaCardSurface)
                                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)
                        ) {
                            MetaCardHeader(
                                title = selectedFilter,
                                trailingText = "${filteredSongs.size} ${if (filteredSongs.size == 1) "track" else "tracks"}"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(0.6.dp)
                                    .background(NomaOutlineVariant.copy(alpha = 0.25f))
                            )
                        }
                    }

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

// ── Shared In-Card Section Header (Matches ProfileCardHeader & HomeScreen) ───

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

// ── 1. Library Tag Health Overview Card ──────────────────────────────────────

@Composable
private fun MetadataHealthCard(
    cardStyle: SurfaceCardStyle,
    totalCount: Int,
    cleanCount: Int,
    missingInfoCount: Int,
    foreignCount: Int,
    modifier: Modifier = Modifier
) {
    val healthPercent = remember(totalCount, cleanCount) {
        if (totalCount == 0) 100 else ((cleanCount * 100f) / totalCount.toFloat()).roundToInt()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(cardStyle.fillBrush)
            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(NomaSurfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoFixHigh,
                    contentDescription = null,
                    tint = NomaOnSurface,
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tag Health",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface
                )
                Text(
                    text = "5 keyless providers · Embedded file writer",
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NomaSurfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "$healthPercent% complete",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.75.dp)
                .background(NomaOutlineVariant.copy(alpha = 0.28f))
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HealthStatColumn(
                label = "Tracks",
                value = "$totalCount",
                modifier = Modifier.weight(1f)
            )
            HealthStatColumn(
                label = "Missing info",
                value = "$missingInfoCount",
                modifier = Modifier.weight(1f)
            )
            HealthStatColumn(
                label = "Foreign tags",
                value = "$foreignCount",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun HealthStatColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Normal,
            color = NomaOnSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            color = NomaOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ── Track Row Inside Unified Card Container ──────────────────────────────────

@Composable
private fun MetadataTrackRow(
    song: Song,
    isLast: Boolean,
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
                add("Foreign")
            }
        }
    }

    val shape = if (isLast) {
        RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
    } else {
        RectangleShape
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MetaHorizontalMargin)
            .clip(shape)
            .background(NomaCardSurface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = if (isLast) 14.dp else 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(0.75.dp, NomaOutlineVariant.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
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
                    text = "${song.artist} · ${song.album.ifBlank { "Unknown Album" }}",
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (issues.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        issues.take(3).forEach { badge ->
                            Text(
                                text = badge,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = NomaOnSurfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(NomaSurfaceContainer)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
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
                    .padding(horizontal = 16.dp)
                    .height(0.6.dp)
                    .background(NomaOutlineVariant.copy(alpha = 0.24f))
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
    val cardStyle = rememberHomeCardStyle()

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

    fun runProviderLookup() {
        if (isFetchingProviders) return
        focusManager.clearFocus()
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
    }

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

    val activeCoverBitmap = remember(newCoverBytes, embeddedCoverBytes) {
        val bytes = newCoverBytes ?: embeddedCoverBytes
        bytes?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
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
            // ── Editor Top Bar ───────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MetaHorizontalMargin, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(cardStyle.fillBrush)
                            .border(1.dp, cardStyle.borderBrush, CircleShape)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${song.codec ?: "Audio"} · ${song.formattedDuration()}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = NomaOnSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            text = "Edit Metadata",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = NomaOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(NomaOnSurface)
                        .clickable(enabled = !isSaving && !isLoadingTags) {
                            focusManager.clearFocus()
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
                        .padding(top = 4.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // ── 1. Live Track Preview & Cover Art Card ───────────────
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardStyle.fillBrush)
                            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(18.dp))
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, NomaOutlineVariant.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                            ) {
                                if (activeCoverBitmap != null) {
                                    Image(
                                        bitmap = activeCoverBitmap.asImageBitmap(),
                                        contentDescription = "Active cover art",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    TrackArtwork(
                                        artworkUri = song.albumArtUri,
                                        contentDescription = title,
                                        iconSize = 24.dp,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = album.trim().ifEmpty { "Unknown Album" },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = NomaOnSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = title.trim().ifEmpty { "Untitled Track" },
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = NomaOnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = artist.trim().ifEmpty { "Unknown Artist" },
                                    fontSize = 12.5.sp,
                                    color = NomaOnSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.75.dp)
                                .background(NomaOutlineVariant.copy(alpha = 0.28f))
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Cover Art",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = NomaOnSurface
                            )
                            if (isDownloadingCover) {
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
                                        text = "Downloading...",
                                        fontSize = 11.5.sp,
                                        color = NomaOnSurfaceVariant
                                    )
                                }
                            } else {
                                Text(
                                    text = selectedCoverSource,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = NomaOnSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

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
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }

                            // 3. Provider cover options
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
                    }

                    // ── 2. Provider Lookup Card ──────────────────────────────
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardStyle.fillBrush)
                            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Provider Lookup",
                                fontSize = 15.sp,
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
                                        fontSize = 11.5.sp,
                                        color = NomaOnSurfaceVariant
                                    )
                                }
                            } else {
                                val count = suggestions.respondedProviders.size
                                Text(
                                    text = if (count > 0) "$count of 5 matched" else "Offline / no match",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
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
                                textStyle = TextStyle(
                                    fontFamily = PlusJakartaSansFamily,
                                    fontSize = 13.5.sp,
                                    color = NomaOnSurface
                                ),
                                placeholder = {
                                    Text(
                                        text = "Search song or English title...",
                                        fontFamily = PlusJakartaSansFamily,
                                        fontSize = 13.sp,
                                        color = NomaOnSurfaceVariant
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { runProviderLookup() }),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = NomaSurfaceLow,
                                    unfocusedContainerColor = NomaSurfaceLow,
                                    focusedBorderColor = NomaOnSurface,
                                    unfocusedBorderColor = NomaOutlineVariant.copy(alpha = 0.30f),
                                    focusedTextColor = NomaOnSurface,
                                    unfocusedTextColor = NomaOnSurface
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(NomaOnSurface)
                                    .clickable(enabled = !isFetchingProviders) { runProviderLookup() },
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
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(NomaSurfaceLow)
                                    .border(1.dp, NomaOutlineVariant.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                suggestions.matches.forEachIndexed { idx, m ->
                                    val durText = m.durationMs?.let { ms ->
                                        val s = ms / 1000L
                                        "%d:%02d".format(s / 60L, s % 60L)
                                    }
                                    val metaBits = listOfNotNull(
                                        m.releaseDate?.take(4),
                                        durText
                                    ).joinToString(" · ")

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = m.provider,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = NomaOnSurface,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(NomaSurfaceContainer)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                        Text(
                                            text = "${m.matchedTitle} — ${m.matchedArtist}",
                                            fontSize = 11.5.sp,
                                            color = NomaOnSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (metaBits.isNotEmpty()) {
                                            Text(
                                                text = metaBits,
                                                fontSize = 10.5.sp,
                                                color = NomaOnSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    if (idx < suggestions.matches.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(0.6.dp)
                                                .background(NomaOutlineVariant.copy(alpha = 0.22f))
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── 3. Grouped Core Track Details Card ───────────────────
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardStyle.fillBrush)
                            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        MetaCardHeader(
                            title = "Track Details",
                            trailingText = "Tap chip to apply"
                        )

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
                    }

                    // ── 4. Grouped Album & Release Info Card ─────────────────
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardStyle.fillBrush)
                            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        MetaCardHeader(
                            title = "Release Info"
                        )

                        TagFieldWithSuggestions(
                            label = "Album",
                            value = album,
                            onValueChange = { album = it },
                            suggestions = suggestions.albums
                        )

                        TagFieldWithSuggestions(
                            label = "Album Artist",
                            value = albumArtist,
                            onValueChange = { albumArtist = it },
                            suggestions = suggestions.albumArtists
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TagFieldWithSuggestions(
                                label = "Release Date",
                                value = date,
                                onValueChange = { date = it },
                                placeholder = "YYYY-MM-DD",
                                suggestions = emptyList(),
                                modifier = Modifier.weight(1.4f)
                            )
                            TagFieldWithSuggestions(
                                label = "Track #",
                                value = trackNumber,
                                onValueChange = { trackNumber = it.filter { ch -> ch.isDigit() } },
                                placeholder = "1",
                                keyboardType = KeyboardType.Number,
                                suggestions = emptyList(),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (suggestions.releaseDates.isNotEmpty()) {
                            SuggestionChipStrip(
                                fieldPrefix = "Date",
                                currentValue = date,
                                suggestions = suggestions.releaseDates,
                                onSelect = { date = it }
                            )
                        }

                        if (suggestions.trackNumbers.isNotEmpty()) {
                            SuggestionChipStrip(
                                fieldPrefix = "Track #",
                                currentValue = trackNumber,
                                suggestions = suggestions.trackNumbers,
                                onSelect = { trackNumber = it.filter { ch -> ch.isDigit() } }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.6.dp)
                                .background(NomaOutlineVariant.copy(alpha = 0.24f))
                        )

                        Text(
                            text = "Embedded lyrics and untouched audio tags remain intact when saving.",
                            fontSize = 11.5.sp,
                            color = NomaOnSurfaceVariant
                        )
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
            .width(74.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) NomaOnSurface else MetaSubtleBorder,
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
        Spacer(modifier = Modifier.height(5.dp))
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
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurfaceVariant
        )

        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(
                fontFamily = PlusJakartaSansFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurface
            ),
            placeholder = placeholder?.let {
                {
                    Text(
                        text = it,
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 13.sp,
                        color = NomaOnSurfaceVariant
                    )
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = ImeAction.Next
            ),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = NomaSurfaceLow,
                unfocusedContainerColor = NomaSurfaceLow,
                focusedBorderColor = NomaOnSurface,
                unfocusedBorderColor = NomaOutlineVariant.copy(alpha = 0.28f),
                focusedTextColor = NomaOnSurface,
                unfocusedTextColor = NomaOnSurface
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (suggestions.isNotEmpty()) {
            SuggestionChipStrip(
                fieldPrefix = null,
                currentValue = value,
                suggestions = suggestions,
                onSelect = onValueChange
            )
        }
    }
}

@Composable
private fun SuggestionChipStrip(
    fieldPrefix: String?,
    currentValue: String,
    suggestions: List<TagSuggestion>,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        suggestions.forEach { option ->
            val isSelected = currentValue.trim().equals(option.value.trim(), ignoreCase = true)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) NomaOnSurface else NomaSurfaceLow)
                    .border(
                        width = 1.dp,
                        color = if (isSelected) NomaOnSurface else NomaOutlineVariant.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelect(option.value) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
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
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    Text(
                        text = if (fieldPrefix != null) "$fieldPrefix: ${option.value}" else option.value,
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
