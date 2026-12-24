package com.example.noma.ui.acquire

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.noma.data.acquire.AcquireState
import com.example.noma.data.acquire.AcquireStateHelper
import com.example.noma.data.acquire.AcquireTarget
import com.example.noma.data.acquire.AcquisitionJob
import com.example.noma.data.acquire.AcquisitionManager
import com.example.noma.data.acquire.AcquisitionPhase
import com.example.noma.data.acquire.AudioCandidate
import com.example.noma.data.acquire.AudioFormatPreference
import com.example.noma.data.acquire.CandidateMatch
import com.example.noma.data.acquire.DownloadDirectory
import com.example.noma.data.acquire.MatchConfidence
import com.example.noma.data.acquire.MeteredDownloadRequest
import com.example.noma.data.acquire.ScoredCandidate
import com.example.noma.data.acquire.TrackMatcher
import kotlinx.coroutines.delay
import com.example.noma.player.PlayerViewModel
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

private val AcquireHorizontalMargin = 20.dp
private val AcquireCardShape = RoundedCornerShape(16.dp)

/**
 * "Acquire" detail overlay: selects a Deezer track, lists candidate audio sources found by
 * yt-dlp with match confidence, and lets the user pick the right recording + format to import.
 */
@Composable
fun AcquireScreen(
    target: AcquireTarget,
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel? = null,
    onOpenNowPlaying: () -> Unit = {}
) {
    val context = LocalContext.current
    val cardStyle = rememberHomeCardStyle()
    val state by AcquisitionManager.state.collectAsStateWithLifecycle()
    val pendingMetered by AcquisitionManager.pendingMetered.collectAsStateWithLifecycle()
    val songs by playerViewModel?.songs?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val downloadDirectory = remember {
        DownloadDirectory.displayPath(DownloadDirectory.currentRelativePath(context))
    }

    var selectedVideoId by remember(target) { mutableStateOf<String?>(null) }
    var format by remember { mutableStateOf(AcquisitionManager.preferredFormat(context)) }

    BackHandler(enabled = true, onBack = onBack)

    val isAcquiring = state is AcquireState.Acquiring
    LaunchedEffect(target, isAcquiring) {
        val current = AcquisitionManager.state.value
        if (current is AcquireState.Acquiring) return@LaunchedEffect
        val matchesTarget = when (current) {
            is AcquireState.Searching -> current.target == target
            is AcquireState.Candidates -> current.target == target
            is AcquireState.NoCandidates -> current.target == target
            is AcquireState.SearchFailed -> current.target == target
            is AcquireState.Imported -> current.job.target == target
            is AcquireState.Failed -> current.job.target == target
            is AcquireState.Cancelled -> current.job.target == target
            is AcquireState.AlreadyInLibrary -> current.target == target
            is AcquireState.Idle, is AcquireState.Acquiring -> false
        }
        if (!matchesTarget) {
            selectedVideoId = null
            AcquisitionManager.search(context, target)
        }
    }

    DisposableEffect(Unit) {
        onDispose { AcquisitionManager.clearIfNotAcquiring() }
    }

    val playById: (Long) -> Unit = { songId ->
        val song = songs.firstOrNull { it.id == songId }
        if (song != null) {
            playerViewModel?.play(song)
            onOpenNowPlaying()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NomaBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = AcquireHorizontalMargin, top = 8.dp, bottom = 8.dp),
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Deezer → local library",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Acquire Track",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AcquireHorizontalMargin)
                .padding(bottom = 32.dp)
        ) {
            TargetSummaryCard(target = target)

            val activeJob = (state as? AcquireState.Acquiring)?.job
            if (activeJob != null && activeJob.target != target) {
                // Another track is still downloading — surface it so the user can cancel.
                Spacer(modifier = Modifier.height(14.dp))
                SectionLabel("Download in progress")
                Spacer(modifier = Modifier.height(8.dp))
                ProgressCard(
                    state = state as AcquireState.Acquiring,
                    onCancel = { AcquisitionManager.cancelAcquire(context) }
                )
            } else {
                when (val s = state) {
                    is AcquireState.Idle, is AcquireState.Searching -> {
                        Spacer(modifier = Modifier.height(18.dp))
                        LoadingBlock(text = "Finding official audio…", subtext = "Auto-matching the official recording")
                    }

                    is AcquireState.SearchFailed -> {
                        Spacer(modifier = Modifier.height(14.dp))
                        MessageCard(
                            icon = Icons.Default.ErrorOutline,
                            title = "Search failed",
                            message = s.message,
                            primaryLabel = "Try again",
                            onPrimary = {
                                selectedVideoId = null
                                AcquisitionManager.search(context, target)
                            },
                            secondaryLabel = "Back",
                            onSecondary = onBack
                        )
                    }

                    is AcquireState.NoCandidates -> {
                        if (s.existingSongId != null) {
                            Spacer(modifier = Modifier.height(14.dp))
                            ExistingInLibraryCard(s.existingSongId, songs, playById)
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        MessageCard(
                            icon = Icons.Default.MusicNote,
                            title = "No audio sources found",
                            message = "No matching recording was returned for this track. It may not be available, or the network may be offline.",
                            primaryLabel = "Search again",
                            onPrimary = {
                                selectedVideoId = null
                                AcquisitionManager.search(context, target)
                            },
                            secondaryLabel = "Back",
                            onSecondary = onBack
                        )
                    }

                    is AcquireState.Candidates -> {
                        if (s.existingSongId != null) {
                            Spacer(modifier = Modifier.height(14.dp))
                            ExistingInLibraryCard(s.existingSongId, songs, playById)
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        SectionLabel("Choose a source")
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "We couldn't automatically match an official upload, so pick the recording that matches this track. Matching compares metadata only — check the title, artist, duration and any version badges.",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 12.sp,
                            color = NomaOnSurfaceVariant,
                            lineHeight = 17.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        s.candidates.forEachIndexed { index, scored ->
                            val isSelected = selectedVideoId == scored.candidate.videoId
                            CandidateCard(
                                index = index + 1,
                                scored = scored,
                                isSelected = isSelected,
                                format = format,
                                onFormatChange = { format = it },
                                onSelect = {
                                    selectedVideoId = if (isSelected) null else scored.candidate.videoId
                                },
                                onConfirm = {
                                    AcquisitionManager.setPreferredFormat(context, format)
                                    AcquisitionManager.startAcquire(context, target, scored.candidate, format)
                                }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Only save audio you have the right to download. Imported files go to $downloadDirectory and are tagged with the Deezer metadata shown above.",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 11.sp,
                            color = NomaOnSurfaceVariant.copy(alpha = 0.85f),
                            lineHeight = 16.sp
                        )
                    }

                    is AcquireState.Acquiring -> {
                        Spacer(modifier = Modifier.height(14.dp))
                        ProgressCard(
                            state = s,
                            onCancel = { AcquisitionManager.cancelAcquire(context) }
                        )
                    }

                    is AcquireState.Imported -> {
                        Spacer(modifier = Modifier.height(16.dp))
                        ImportedCard(
                            state = s,
                            songAvailable = songs.any { it.id == s.songId },
                            onPlay = { playById(s.songId) },
                            onBack = onBack
                        )
                    }

                    is AcquireState.AlreadyInLibrary -> {
                        Spacer(modifier = Modifier.height(14.dp))
                        ExistingInLibraryCard(s.existingSongId, songs, playById)
                    }

                    is AcquireState.Failed -> {
                        Spacer(modifier = Modifier.height(14.dp))
                        MessageCard(
                            icon = Icons.Default.ErrorOutline,
                            title = "Download failed",
                            message = s.message,
                            primaryLabel = "Retry",
                            onPrimary = {
                                AcquisitionManager.startAcquire(context, s.job.target, s.job.candidate, s.job.format)
                            },
                            secondaryLabel = "Back",
                            onSecondary = onBack
                        )
                    }

                    is AcquireState.Cancelled -> {
                        Spacer(modifier = Modifier.height(14.dp))
                        MessageCard(
                            icon = Icons.Default.ErrorOutline,
                            title = "Download cancelled",
                            message = "Nothing was added to your library.",
                            primaryLabel = "Search again",
                            onPrimary = {
                                selectedVideoId = null
                                AcquisitionManager.search(context, target)
                            },
                            secondaryLabel = "Back",
                            onSecondary = onBack
                        )
                    }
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
                text = "Wi-Fi only is enabled for downloads. You're currently on mobile data, so acquiring \"${request.target.title}\" will use your mobile data plan.",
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
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontFamily = PlusJakartaSansFamily,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = NomaOnSurface
    )
}

@Composable
private fun TargetSummaryCard(target: AcquireTarget) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AcquireCardShape)
            .background(NomaCardSurface)
            .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), AcquireCardShape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(NomaSurfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            if (!target.coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = target.coverUrl,
                    contentDescription = target.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = target.title,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val metaText = buildList {
                add(target.artist)
                if (target.album.isNotBlank()) add(target.album)
            }.joinToString(" · ")
            val durationText = if (target.durationSec > 0) {
                "%d:%02d".format(target.durationSec / 60, target.durationSec % 60)
            } else {
                null
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = metaText,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (durationText != null) {
                    Text(
                        text = " · $durationText",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        color = NomaOnSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingBlock(text: String, subtext: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            color = NomaOnSurface,
            strokeWidth = 2.dp,
            modifier = Modifier.size(26.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = text,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtext,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 12.sp,
            color = NomaOnSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ExistingInLibraryCard(existingSongId: Long, songs: List<com.example.noma.data.Song>, onPlay: (Long) -> Unit) {
    val available = songs.any { it.id == existingSongId }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AcquireCardShape)
            .background(NomaCardSurface)
            .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), AcquireCardShape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.LibraryMusic,
            contentDescription = null,
            tint = NomaOnSurface,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Already in your library",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaOnSurface
            )
            Text(
                text = if (available) "This track is already imported — no need to download it again." else "Refreshing library…",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 11.5.sp,
                color = NomaOnSurfaceVariant
            )
        }
        if (available) {
            Spacer(modifier = Modifier.width(8.dp))
            PillButton(label = "Play", filled = true, onClick = { onPlay(existingSongId) })
        }
    }
}

@Composable
private fun CandidateCard(
    index: Int,
    scored: ScoredCandidate,
    isSelected: Boolean,
    format: AudioFormatPreference,
    onFormatChange: (AudioFormatPreference) -> Unit,
    onSelect: () -> Unit,
    onConfirm: () -> Unit
) {
    val candidate = scored.candidate
    val match = scored.match
    val shape = AcquireCardShape
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(NomaCardSurface)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) NomaOnSurface else NomaOutlineVariant.copy(alpha = 0.35f),
                shape = shape
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onSelect)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(NomaSurfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                if (!candidate.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = candidate.thumbnailUrl,
                        contentDescription = candidate.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = index.toString(),
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = candidate.title,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 17.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                val uploaderText = candidate.uploader.trim()
                val durationText = if (candidate.durationSec > 0) {
                    "%d:%02d".format(candidate.durationSec / 60, candidate.durationSec % 60)
                } else {
                    null
                }
                if (uploaderText.isNotEmpty() || durationText != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (uploaderText.isNotEmpty()) {
                            Text(
                                text = uploaderText,
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 11.5.sp,
                                color = NomaOnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        if (durationText != null) {
                            Text(
                                text = if (uploaderText.isNotEmpty()) " · $durationText" else durationText,
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 11.5.sp,
                                color = NomaOnSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            ConfidenceBadge(match)
        }

        // Version / duration warnings for the candidate
        val warnings = buildList {
            match.flags.forEach { add(it.label) }
            if (TrackMatcher.hasDurationGap(match)) {
                add("Duration ±${match.durationDeltaSec}s")
            }
        }
        if (warnings.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                warnings.forEach { label ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(NomaSurfaceContainer)
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = label,
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = NomaOnSurface
                        )
                    }
                }
            }
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .height(0.6.dp)
                    .background(NomaOutlineVariant.copy(alpha = 0.3f))
            )
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "Match: title ${pct(match.titleScore)}% · artist ${pct(match.artistScore)}% · duration ${pct(match.durationScore)}% · album ${pct(match.albumScore)}%",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 11.sp,
                    color = NomaOnSurfaceVariant,
                    lineHeight = 15.sp
                )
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
                                .clickable { onFormatChange(option) }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = option.label,
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) NomaOnPrimary else NomaOnSurface
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when (format) {
                        AudioFormatPreference.ORIGINAL -> "Keeps the best available audio stream as-is — no re-encoding."
                        AudioFormatPreference.OPUS -> "Extracted and converted to Opus with FFmpeg."
                        AudioFormatPreference.AAC -> "Extracted and converted to AAC (m4a) with FFmpeg."
                        AudioFormatPreference.MP3 -> "Extracted and converted to MP3 with FFmpeg."
                    },
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 11.sp,
                    color = NomaOnSurfaceVariant
                )
                if (format != AudioFormatPreference.ORIGINAL) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Converting a lossy stream does not make it lossless.",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 11.sp,
                        color = NomaOnSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PillButton(label = "Download & add to library", filled = true, onClick = onConfirm)
                }
            }
        }
    }
}

@Composable
private fun ConfidenceBadge(match: CandidateMatch) {
    val high = match.confidence == MatchConfidence.HIGH
    val bg = if (high) NomaOnSurface else NomaSurfaceContainer
    val fg = if (high) NomaOnPrimary else NomaOnSurface
    Column(horizontalAlignment = Alignment.End) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(bg)
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = "${pct(match.score)}%",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = match.confidence.label,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 10.sp,
            color = NomaOnSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun ProgressCard(state: AcquireState.Acquiring, onCancel: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AcquireCardShape)
            .background(NomaCardSurface)
            .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), AcquireCardShape)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.job.target.title,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = state.job.target.artist,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = when (state.phase) {
                    AcquisitionPhase.Downloading -> if (state.progress > 0f) "${pct(state.progress)}%" else "Fetching"
                    AcquisitionPhase.Importing -> "Importing"
                },
                fontFamily = PlusJakartaSansFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaOnSurface
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (state.phase == AcquisitionPhase.Importing) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = NomaOnSurface,
                trackColor = NomaSurfaceContainer
            )
        } else {
            LinearProgressIndicator(
                progress = { state.progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = NomaOnSurface,
                trackColor = NomaSurfaceContainer
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = state.statusLine.ifBlank {
                if (state.phase == AcquisitionPhase.Importing) AcquireStateHelper.STATUS_IMPORTING
                else AcquireStateHelper.STATUS_PREPARING
            },
            fontFamily = PlusJakartaSansFamily,
            fontSize = 11.5.sp,
            color = NomaOnSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "You can leave NOMA — the download continues in the background.",
            fontFamily = PlusJakartaSansFamily,
            fontSize = 11.sp,
            color = NomaOnSurfaceVariant.copy(alpha = 0.8f)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PillButton(label = "Cancel", filled = false, onClick = onCancel)
        }
    }
}

@Composable
private fun ImportedCard(
    state: AcquireState.Imported,
    songAvailable: Boolean,
    onPlay: () -> Unit,
    onBack: () -> Unit
) {
    var librarySettled by remember(state.songId) { mutableStateOf(false) }
    LaunchedEffect(state.songId) {
        if (!songAvailable) {
            delay(2000L)
            librarySettled = true
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AcquireCardShape)
            .background(NomaCardSurface)
            .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), AcquireCardShape)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = NomaOnSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Added to your library",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = state.displayTitle,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = when {
                state.tagsApplied && !state.metadataProvider.isNullOrBlank() ->
                    "Saved to ${state.savedTo} and tagged with high-resolution artwork & metadata via ${state.metadataProvider}."
                state.tagsApplied ->
                    "Saved to ${state.savedTo} and tagged with the selected Deezer metadata."
                else -> "Saved to ${state.savedTo}."
            },
            fontFamily = PlusJakartaSansFamily,
            fontSize = 12.sp,
            color = NomaOnSurfaceVariant
        )
        if (!state.note.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = state.note,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 11.5.sp,
                color = NomaOnSurfaceVariant
            )
        }
        if (!songAvailable) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (librarySettled) {
                    "This folder is outside your Music Directory filter. Add ${state.savedTo} in Profile → Music Directory to see it in your library."
                } else {
                    "Refreshing library…"
                },
                fontFamily = PlusJakartaSansFamily,
                fontSize = 11.5.sp,
                color = NomaOnSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PillButton(label = "Back", filled = false, onClick = onBack)
            PillButton(label = "Play now", filled = true, enabled = songAvailable, onClick = onPlay)
        }
    }
}

@Composable
private fun MessageCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AcquireCardShape)
            .background(NomaCardSurface)
            .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), AcquireCardShape)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = NomaOnSurface,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 12.5.sp,
            color = NomaOnSurfaceVariant,
            lineHeight = 18.sp
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (secondaryLabel != null && onSecondary != null) {
                PillButton(label = secondaryLabel, filled = false, onClick = onSecondary)
            }
            PillButton(label = primaryLabel, filled = true, onClick = onPrimary)
        }
    }
}

@Composable
private fun PillButton(label: String, filled: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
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
                if (filled) NomaOnSurface.copy(alpha = if (enabled) 1f else 0.4f) else NomaOutlineVariant.copy(alpha = 0.4f),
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

private fun pct(value: Float): Int = (value.coerceIn(0f, 1f) * 100f).roundToInt()
