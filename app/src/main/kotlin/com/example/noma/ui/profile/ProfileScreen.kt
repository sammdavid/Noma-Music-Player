package com.example.noma.ui.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.noma.NomaScreen
import com.example.noma.audio.eq.EqConstants
import com.example.noma.audio.eq.EqPreset
import com.example.noma.audio.eq.EqSettings
import com.example.noma.audio.eq.EqualizerState
import com.example.noma.companion.CompanionBridge
import com.example.noma.companion.CompanionServerState
import com.example.noma.data.AppUpdateChecker
import com.example.noma.data.DetectedAudioFolder
import com.example.noma.data.MetadataTagRepository
import com.example.noma.data.MusicFolderFilter
import com.example.noma.data.Song
import com.example.noma.data.UpdateCheckResult
import com.example.noma.data.acquire.DownloadDirectory
import com.example.noma.player.PlayerViewModel
import com.example.noma.service.CompanionServerService
import com.example.noma.ui.components.AppUpdateDialog
import com.example.noma.ui.components.SurfaceCardStyle
import com.example.noma.ui.components.rememberHomeCardStyle
import com.example.noma.ui.theme.NomaAmoledSwatch
import com.example.noma.ui.theme.NomaAmoledSwatchBorder
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaDarkSwatch
import com.example.noma.ui.theme.NomaDarkSwatchBorder
import com.example.noma.ui.theme.NomaDestructive
import com.example.noma.ui.theme.NomaLightSwatch
import com.example.noma.ui.theme.NomaLightSwatchBorder
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaSurfaceLow
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.PlusJakartaSansFamily
import kotlinx.coroutines.launch
import java.util.Locale

private val HorizontalMargin = 20.dp

@Composable
fun ProfileScreen(
    onNavigate: (NomaScreen) -> Unit,
    playerViewModel: PlayerViewModel? = null,
    scrollState: ScrollState = rememberScrollState()
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val cardStyle = rememberHomeCardStyle()

    val themeMode by playerViewModel?.themeMode?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(NomaThemeMode.LIGHT) }
    val profileImageUri by playerViewModel?.profileImageUri?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(null) }
    val savedUserName by playerViewModel?.userName?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf("") }
    val allSongs by playerViewModel?.songs?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptyList()) }
    val musicFolders by playerViewModel?.musicFolders?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptyList()) }

    var draftName by remember(savedUserName) { mutableStateOf(savedUserName) }
    var isEditingName by remember { mutableStateOf(false) }
    var showDetectedFoldersDialog by remember { mutableStateOf(false) }
    var downloadDirectory by remember {
        mutableStateOf(DownloadDirectory.currentRelativePath(context))
    }
    var showDownloadDirectoryDialog by remember { mutableStateOf(false) }

    LaunchedEffect(scrollState) {
        var prevOffset = scrollState.value
        var accumulatedDelta = 0
        snapshotFlow { scrollState.value }.collect { offset ->
            if (offset == prevOffset) return@collect
            if (offset < 40) {
                accumulatedDelta = 0
                playerViewModel?.setDockExpanded(false)
            } else {
                val delta = offset - prevOffset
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
            prevOffset = offset
        }
    }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            playerViewModel?.updateProfileImage(uri) { success ->
                Toast.makeText(
                    context,
                    if (success) "Profile picture updated" else "Could not update profile picture",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            playerViewModel?.addMusicFolderFromTreeUri(treeUri) { added, totalTracks ->
                val msg = when {
                    added == null -> "Could not read selected folder"
                    totalTracks == 0 -> "Added ${added.displayName} (0 tracks found)"
                    else -> "Reading ${added.displayName} · $totalTracks tracks"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val downloadFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            val filter = MusicFolderFilter.fromTreeUri(treeUri)
            val normalized = filter?.let { DownloadDirectory.fromTreePath(it.volume, it.relativePath) }
            if (normalized != null) {
                val saved = DownloadDirectory.save(context, normalized) ?: normalized
                downloadDirectory = saved
                Toast.makeText(
                    context,
                    "Acquired tracks will save to ${DownloadDirectory.displayPath(saved)}",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(
                    context,
                    "Choose a folder inside internal storage Music/",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val installedVersion = remember { AppUpdateChecker.getInstalledVersionName(context) }
    val updateScope = rememberCoroutineScope()
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var pendingUpdate by remember { mutableStateOf<UpdateCheckResult.UpdateAvailable?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NomaBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = HorizontalMargin)
                .padding(top = statusBarTop + 62.dp, bottom = 156.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(2.dp))

            // ── 1. Editorial Identity & Live Library Stats Card ──────────────
            ProfileIdentityCard(
                cardStyle = cardStyle,
                profileImageUri = profileImageUri,
                savedUserName = savedUserName,
                draftName = draftName,
                isEditingName = isEditingName,
                allSongs = allSongs,
                onPickAvatar = {
                    avatarPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onToggleEditName = {
                    if (isEditingName) {
                        draftName = savedUserName
                        focusManager.clearFocus()
                        isEditingName = false
                    } else {
                        draftName = savedUserName
                        isEditingName = true
                    }
                },
                onDraftNameChange = { draftName = it },
                onSaveName = {
                    playerViewModel?.updateUserName(draftName)
                    focusManager.clearFocus()
                    isEditingName = false
                    Toast.makeText(context, "Name saved", Toast.LENGTH_SHORT).show()
                }
            )

            // ── 2. Unified Appearance Selector Card (Single Card, 3-Way Pill) ─
            AppearanceSectionCard(
                cardStyle = cardStyle,
                themeMode = themeMode,
                onSelectMode = { mode ->
                    if (themeMode != mode) {
                        playerViewModel?.setThemeMode(mode)
                    }
                }
            )

            // ── 2b. Parametric Equalizer Card (Master Toggle + Open Editor) ──
            val eqSettings by (playerViewModel?.eqSettings ?: EqualizerState.settings).collectAsStateWithLifecycle()
            val eqPresets by (playerViewModel?.eqUserPresets ?: EqualizerState.userPresets).collectAsStateWithLifecycle()
            EqualizerSectionCard(
                cardStyle = cardStyle,
                settings = eqSettings,
                userPresets = eqPresets,
                onToggleEnabled = { enabled ->
                    if (playerViewModel != null) {
                        playerViewModel.setEqEnabled(enabled)
                    } else {
                        EqualizerState.setEnabled(enabled)
                    }
                },
                onOpenEqualizer = { onNavigate(NomaScreen.Equalizer) }
            )

            // ── 3. Music Directory Card ──────────────────────────────────────
            MusicDirectorySectionCard(
                cardStyle = cardStyle,
                allSongsCount = allSongs.size,
                musicFolders = musicFolders,
                onResetFolders = {
                    playerViewModel?.clearMusicFolders { total ->
                        Toast.makeText(
                            context,
                            "Scanning all device audio · $total tracks",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onRemoveFolder = { folder ->
                    playerViewModel?.removeMusicFolder(folder) { total ->
                        Toast.makeText(
                            context,
                            "Removed ${folder.displayName} · $total tracks",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onChooseFolder = { folderPickerLauncher.launch(null) },
                onOpenDetectedFolders = { showDetectedFoldersDialog = true }
            )

            // ── 3b. Acquire Download Directory Card ──────────────────────────
            DownloadDirectorySectionCard(
                cardStyle = cardStyle,
                relativePath = downloadDirectory,
                onChange = { showDownloadDirectoryDialog = true },
                onReset = {
                    downloadDirectory = DownloadDirectory.reset(context)
                    Toast.makeText(
                        context,
                        "Acquired tracks will save to ${DownloadDirectory.displayPath(downloadDirectory)}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )

            // ── 4. PC Connect (Local LAN / USB Companion Server) ─────────────
            val companionState by CompanionBridge.state.collectAsStateWithLifecycle()
            PcConnectSectionCard(
                cardStyle = cardStyle,
                state = companionState,
                onToggle = { enable ->
                    if (enable) {
                        CompanionServerService.start(context)
                    } else {
                        CompanionServerService.stop(context)
                    }
                },
                onRotatePin = { CompanionServerService.rotatePin(context) },
                onRevokeAll = {
                    CompanionServerService.revokeClients(context)
                    Toast.makeText(context, "Disconnected all PCs & generated new PIN", Toast.LENGTH_SHORT).show()
                },
                onCopyAddress = { addr ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("NOMA PC Connect URL", addr))
                    Toast.makeText(context, "Copied $addr", Toast.LENGTH_SHORT).show()
                }
            )

            // ── 5. Grouped Tools & System Card ───────────────────────────────
            ToolsAndSystemSectionCard(
                cardStyle = cardStyle,
                allSongs = allSongs,
                installedVersion = installedVersion,
                isCheckingUpdate = isCheckingUpdate,
                onOpenMetadataUtility = { onNavigate(NomaScreen.MetadataUtility()) },
                onCheckUpdates = {
                    if (!isCheckingUpdate) {
                        updateScope.launch {
                            isCheckingUpdate = true
                            when (val res = AppUpdateChecker.checkForUpdate(context, respectCooldown = false)) {
                                is UpdateCheckResult.UpdateAvailable -> {
                                    pendingUpdate = res
                                }
                                is UpdateCheckResult.UpToDate -> {
                                    Toast.makeText(
                                        context,
                                        "You're on the latest version (v${res.currentVersion})",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                is UpdateCheckResult.Error -> {
                                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                }
                            }
                            isCheckingUpdate = false
                        }
                    }
                }
            )
        }

        pendingUpdate?.let { update ->
            AppUpdateDialog(
                currentVersion = update.currentVersion,
                release = update.release,
                onDownload = {
                    AppUpdateChecker.openDownloadOrRelease(context, update.release)
                    pendingUpdate = null
                },
                onSkipVersion = {
                    AppUpdateChecker.skipVersion(context, update.release.tagName)
                    pendingUpdate = null
                },
                onDismiss = { pendingUpdate = null }
            )
        }

        if (showDetectedFoldersDialog && playerViewModel != null) {
            DetectedFoldersDialog(
                cardStyle = cardStyle,
                selectedFolders = musicFolders,
                loadFolders = { playerViewModel.getDetectedAudioFolders() },
                onToggleFolder = { folder ->
                    playerViewModel.toggleMusicFolder(folder)
                },
                onClearAll = {
                    playerViewModel.clearMusicFolders()
                },
                onDismiss = { showDetectedFoldersDialog = false }
            )
        }

        if (showDownloadDirectoryDialog) {
            DownloadDirectoryDialog(
                cardStyle = cardStyle,
                initialPath = DownloadDirectory.displayPath(downloadDirectory),
                onDismiss = { showDownloadDirectoryDialog = false },
                onBrowse = {
                    showDownloadDirectoryDialog = false
                    downloadFolderPickerLauncher.launch(null)
                },
                onSave = { normalized ->
                    val saved = DownloadDirectory.save(context, normalized) ?: normalized
                    downloadDirectory = saved
                    showDownloadDirectoryDialog = false
                    Toast.makeText(
                        context,
                        "Acquired tracks will save to ${DownloadDirectory.displayPath(saved)}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    }
}

// ── Shared Section Header (Matches HomeScreen in-card SectionHeader) ─────────

@Composable
private fun ProfileCardHeader(
    title: String,
    trailingText: String? = null,
    onTrailingClick: (() -> Unit)? = null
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
            if (onTrailingClick != null) {
                Text(
                    text = trailingText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurfaceVariant,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(NomaSurfaceContainer)
                        .clickable(onClick = onTrailingClick)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            } else {
                Text(
                    text = trailingText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurfaceVariant
                )
            }
        }
    }
}

// ── 1. Profile Identity & Live Library Stats Card ────────────────────────────

@Composable
private fun ProfileIdentityCard(
    cardStyle: SurfaceCardStyle,
    profileImageUri: Uri?,
    savedUserName: String,
    draftName: String,
    isEditingName: Boolean,
    allSongs: List<Song>,
    onPickAvatar: () -> Unit,
    onToggleEditName: () -> Unit,
    onDraftNameChange: (String) -> Unit,
    onSaveName: () -> Unit
) {
    val losslessCount = remember(allSongs) {
        allSongs.count { it.codec?.uppercase(Locale.US) in setOf("FLAC", "WAV", "ALAC", "DSD") }
    }
    val albumCount = remember(allSongs) {
        allSongs.asSequence()
            .map { it.album.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .count()
    }
    val storageLabel = remember(allSongs, albumCount) {
        val totalBytes = allSongs.sumOf { it.sizeBytes ?: 0L }
        when {
            totalBytes >= 1024L * 1024L * 1024L -> {
                val gb = totalBytes / (1024.0 * 1024.0 * 1024.0)
                String.format(Locale.US, "%.1f GB", gb)
            }
            totalBytes >= 1024L * 1024L -> {
                val mb = totalBytes / (1024.0 * 1024.0)
                String.format(Locale.US, "%.0f MB", mb)
            }
            else -> "$albumCount"
        }
    }
    val thirdStatLabel = remember(allSongs) {
        if (allSongs.sumOf { it.sizeBytes ?: 0L } >= 1024L * 1024L) "Storage" else "Albums"
    }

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
            // Avatar with subtle corner camera badge
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onPickAvatar
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(NomaSurfaceContainer)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (profileImageUri != null) {
                        AsyncImage(
                            model = profileImageUri,
                            contentDescription = "Profile Picture",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Profile Picture",
                            tint = NomaOnSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(NomaOnSurface)
                        .border(1.5.dp, NomaBackground, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = "Change Profile Picture",
                        tint = NomaOnPrimary,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }

            // Editorial kicker + Display name
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleEditName)
                    .padding(vertical = 2.dp)
            ) {
                Text(
                    text = "Profile",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = savedUserName.trim().ifEmpty { "Set your name" },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (savedUserName.isBlank()) NomaOnSurfaceVariant else NomaOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Toggle inline name editor button
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (isEditingName) NomaOnSurface else NomaSurfaceContainer)
                    .clickable(onClick = onToggleEditName),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isEditingName) Icons.Default.Close else Icons.Default.Edit,
                    contentDescription = if (isEditingName) "Cancel editing name" else "Edit display name",
                    tint = if (isEditingName) NomaOnPrimary else NomaOnSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        // Expandable inline display name editor
        AnimatedVisibility(
            visible = isEditingName,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = onDraftNameChange,
                        placeholder = {
                            Text(
                                text = "Display name",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 13.sp,
                                color = NomaOnSurfaceVariant
                            )
                        },
                        textStyle = TextStyle(
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = NomaOnSurface
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { onSaveName() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = NomaSurfaceLow,
                            unfocusedContainerColor = NomaSurfaceLow,
                            focusedBorderColor = NomaOnSurface,
                            unfocusedBorderColor = NomaOutlineVariant.copy(alpha = 0.35f),
                            focusedTextColor = NomaOnSurface,
                            unfocusedTextColor = NomaOnSurface
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    val isChanged = draftName.trim() != savedUserName
                    Box(
                        modifier = Modifier
                            .height(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isChanged) NomaOnSurface else NomaSurfaceContainer)
                            .clickable(onClick = onSaveName)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Save",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isChanged) NomaOnPrimary else NomaOnSurfaceVariant
                        )
                    }
                }
            }
        }

        // Hairline divider + Live 3-column Library Specs (matches HeroTrackShowcaseCard)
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
            ProfileStatItem(
                label = "Tracks",
                value = "${allSongs.size}",
                modifier = Modifier.weight(1f)
            )
            ProfileStatItem(
                label = "Lossless",
                value = "$losslessCount",
                modifier = Modifier.weight(1f)
            )
            ProfileStatItem(
                label = thirdStatLabel,
                value = storageLabel,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ProfileStatItem(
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

// ── 2. Unified Appearance Selector Card (Single Card, Sliding Segmented Pill) ─

private data class ThemeSegmentOption(
    val mode: NomaThemeMode,
    val label: String,
    val subtitle: String,
    val swatch: Color,
    val swatchBorder: Color
)

@Composable
private fun AppearanceSectionCard(
    cardStyle: SurfaceCardStyle,
    themeMode: NomaThemeMode,
    onSelectMode: (NomaThemeMode) -> Unit
) {
    val options = remember {
        listOf(
            ThemeSegmentOption(
                mode = NomaThemeMode.LIGHT,
                label = "Light",
                subtitle = "Warm paper",
                swatch = NomaLightSwatch,
                swatchBorder = NomaLightSwatchBorder
            ),
            ThemeSegmentOption(
                mode = NomaThemeMode.DARK,
                label = "Dark",
                subtitle = "Deep charcoal",
                swatch = NomaDarkSwatch,
                swatchBorder = NomaDarkSwatchBorder
            ),
            ThemeSegmentOption(
                mode = NomaThemeMode.AMOLED,
                label = "AMOLED",
                subtitle = "True black OLED",
                swatch = NomaAmoledSwatch,
                swatchBorder = NomaAmoledSwatchBorder
            )
        )
    }

    val selectedIndex = options.indexOfFirst { it.mode == themeMode }.coerceAtLeast(0)
    val activeSubtitle = options[selectedIndex].subtitle

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardStyle.fillBrush)
            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ProfileCardHeader(
            title = "Appearance",
            trailingText = activeSubtitle
        )

        // Single segmented pill switcher (Light | Dark | AMOLED)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(CircleShape)
                .background(NomaSurfaceContainer)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.28f), CircleShape)
                .padding(4.dp)
        ) {
            val segmentWidth = maxWidth / options.size
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * selectedIndex,
                animationSpec = spring(
                    stiffness = Spring.StiffnessMediumLow,
                    dampingRatio = Spring.DampingRatioNoBouncy
                ),
                label = "theme_segment_indicator"
            )

            // Active sliding pill
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(NomaOnSurface)
            )

            Row(modifier = Modifier.fillMaxSize()) {
                options.forEach { option ->
                    val isSelected = option.mode == themeMode
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                onSelectMode(option.mode)
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(option.swatch)
                                .border(1.dp, option.swatchBorder, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = option.label,
                            fontSize = 12.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) NomaOnPrimary else NomaOnSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

// ── 3. Music Directory Card ──────────────────────────────────────────────────

@Composable
private fun MusicDirectorySectionCard(
    cardStyle: SurfaceCardStyle,
    allSongsCount: Int,
    musicFolders: List<MusicFolderFilter>,
    onResetFolders: () -> Unit,
    onRemoveFolder: (MusicFolderFilter) -> Unit,
    onChooseFolder: () -> Unit,
    onOpenDetectedFolders: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardStyle.fillBrush)
            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ProfileCardHeader(
            title = "Music Directory",
            trailingText = if (musicFolders.isNotEmpty()) "Reset" else "All folders",
            onTrailingClick = if (musicFolders.isNotEmpty()) onResetFolders else null
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(NomaSurfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "Music Directory",
                    tint = NomaOnSurface,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (musicFolders.isEmpty()) "Full Device Scan" else "Filtered Folders",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface
                )
                Text(
                    text = if (musicFolders.isEmpty()) {
                        "Scanning all audio folders · $allSongsCount tracks"
                    } else {
                        val folderWord = if (musicFolders.size == 1) "folder" else "folders"
                        "Restricted to ${musicFolders.size} $folderWord · $allSongsCount tracks"
                    },
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Active selected directories
        if (musicFolders.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(NomaSurfaceLow)
                    .border(1.dp, NomaOutlineVariant.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                musicFolders.forEachIndexed { idx, folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = NomaOnSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = folder.displayName,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = NomaOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(NomaSurfaceContainer)
                                .clickable { onRemoveFolder(folder) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove folder",
                                tint = NomaOnSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    if (idx < musicFolders.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.6.dp)
                                .background(NomaOutlineVariant.copy(alpha = 0.25f))
                        )
                    }
                }
            }
        }

        // Action buttons: native system folder picker + quick detected folders picker
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(NomaOnSurface)
                    .clickable(onClick = onChooseFolder)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = NomaOnPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Choose Folder",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnPrimary,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(NomaSurfaceContainer)
                    .border(1.dp, NomaOutlineVariant.copy(alpha = 0.30f), CircleShape)
                    .clickable(onClick = onOpenDetectedFolders)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Detected Folders",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface,
                    maxLines = 1
                )
            }
        }
    }
}

// ── 3b. Acquire Download Directory Card ──────────────────────────────────────

@Composable
private fun DownloadDirectorySectionCard(
    cardStyle: SurfaceCardStyle,
    relativePath: String,
    onChange: () -> Unit,
    onReset: () -> Unit
) {
    val display = DownloadDirectory.displayPath(relativePath)
    val isDefault = relativePath == DownloadDirectory.DEFAULT_RELATIVE_PATH
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardStyle.fillBrush)
            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ProfileCardHeader(
            title = "Download Directory",
            trailingText = if (isDefault) "Default" else "Reset",
            onTrailingClick = if (isDefault) null else onReset
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(NomaSurfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "Download Directory",
                    tint = NomaOnSurface,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Acquired tracks destination",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface
                )
                Text(
                    text = "New downloads are saved here and tagged automatically.",
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(NomaSurfaceLow)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Folder,
                contentDescription = null,
                tint = NomaOnSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "Internal storage / $display",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(NomaOnSurface)
                .clickable(onClick = onChange)
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                text = "Change Folder",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaOnPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DownloadDirectoryDialog(
    cardStyle: SurfaceCardStyle,
    initialPath: String,
    onDismiss: () -> Unit,
    onBrowse: () -> Unit,
    onSave: (String) -> Unit
) {
    var input by remember(initialPath) { mutableStateOf(initialPath) }
    var error by remember { mutableStateOf<String?>(null) }
    val presets = listOf("Music/Noma", "Music")
    val submit = {
        val normalized = DownloadDirectory.normalize(input)
        if (normalized == null) {
            error = "Enter a folder inside Music, for example Music/Noma"
        } else {
            onSave(normalized)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(NomaBackground)
                .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(20.dp))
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
                        text = "Download Directory",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface
                    )
                    Text(
                        text = "Where acquired tracks are saved",
                        fontSize = 11.5.sp,
                        color = NomaOnSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(NomaCardSurface)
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

            Text(
                text = "Choose a folder inside internal storage Music/. Type a folder name or a path such as Music/Noma or Music/Noma/Opus.",
                fontSize = 12.sp,
                color = NomaOnSurfaceVariant,
                lineHeight = 17.sp
            )

            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    error = null
                },
                label = { Text("Folder path", fontSize = 12.sp) },
                textStyle = TextStyle(
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurface
                ),
                singleLine = true,
                isError = error != null,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NomaSurfaceLow,
                    unfocusedContainerColor = NomaSurfaceLow,
                    focusedBorderColor = NomaOnSurface,
                    unfocusedBorderColor = NomaOutlineVariant.copy(alpha = 0.35f),
                    focusedLabelColor = NomaOnSurfaceVariant,
                    unfocusedLabelColor = NomaOnSurfaceVariant,
                    cursorColor = NomaOnSurface
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = error ?: "Preview: Internal storage / ${DownloadDirectory.displayPath(DownloadDirectory.normalize(input) ?: DownloadDirectory.DEFAULT_RELATIVE_PATH)}",
                fontSize = 11.5.sp,
                color = if (error != null) NomaDestructive else NomaOnSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.forEach { preset ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(NomaSurfaceContainer)
                            .border(1.dp, NomaOutlineVariant.copy(alpha = 0.30f), CircleShape)
                            .clickable {
                                input = preset
                                error = null
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = preset,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = NomaOnSurface
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(NomaSurfaceContainer)
                    .border(1.dp, NomaOutlineVariant.copy(alpha = 0.30f), CircleShape)
                    .clickable(onClick = onBrowse)
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = NomaOnSurface,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Browse Music folders",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(NomaSurfaceContainer)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancel",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(NomaOnSurface)
                        .clickable(onClick = { submit() })
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Save",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnPrimary
                    )
                }
            }
        }
    }
}

// ── 4. PC Connect Card ───────────────────────────────────────────────────────

@Composable
private fun PcConnectSectionCard(
    cardStyle: SurfaceCardStyle,
    state: CompanionServerState,
    onToggle: (Boolean) -> Unit,
    onRotatePin: () -> Unit,
    onRevokeAll: () -> Unit,
    onCopyAddress: (String) -> Unit
) {
    val activeAddress = state.serverUrl ?: "http://127.0.0.1:${state.port}"
    val formattedPin = if (state.pairingPin.length == 6) {
        "${state.pairingPin.take(3)} ${state.pairingPin.drop(3)}"
    } else {
        state.pairingPin.ifEmpty { "--- ---" }
    }
    val statusText = when {
        state.isStarting -> "Starting companion server..."
        state.isRunning && state.connectedClients.isNotEmpty() -> {
            val count = state.connectedClients.size
            val suffix = if (count == 1) "PC connected" else "PCs connected"
            "$count $suffix · Port ${state.port}"
        }
        state.isRunning -> "Ready on LAN & USB · Port ${state.port}"
        else -> "Stream & sync library with Noma Desktop"
    }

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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (state.isRunning) NomaOnSurface else NomaSurfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Computer,
                    contentDescription = null,
                    tint = if (state.isRunning) NomaOnPrimary else NomaOnSurface,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PC Connect",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface
                )
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = state.isRunning || state.isStarting,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = NomaOnPrimary,
                    checkedTrackColor = NomaOnSurface,
                    uncheckedThumbColor = NomaOnSurfaceVariant,
                    uncheckedTrackColor = NomaSurfaceContainer,
                    uncheckedBorderColor = NomaOutlineVariant.copy(alpha = 0.45f)
                )
            )
        }

        if (state.errorMessage != null) {
            Text(
                text = state.errorMessage,
                fontSize = 12.sp,
                color = NomaDestructive
            )
        }

        AnimatedVisibility(
            visible = state.isRunning,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(NomaOutlineVariant.copy(alpha = 0.25f))
                )

                // Address Box (tap to copy)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NomaSurfaceLow)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .clickable { onCopyAddress(activeAddress) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.localIpAddress != null) "LAN ADDRESS" else "USB LOCALHOST",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = NomaOnSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = activeAddress,
                            fontSize = 13.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy address",
                        tint = NomaOnSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }

                // Pairing PIN Box + Rotate button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NomaSurfaceLow)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "PAIRING PIN",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = NomaOnSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formattedPin,
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            color = NomaOnSurface
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(NomaSurfaceContainer)
                            .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), CircleShape)
                            .clickable(onClick = onRotatePin)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Generate new PIN",
                            tint = NomaOnSurface,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "New PIN",
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaSansFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnSurface
                        )
                    }
                }

                // USB ADB hint + Upload counter
                val usbHint = buildString {
                    append("USB: adb forward tcp:${state.port} tcp:${state.port}")
                    if (state.tracksUploaded > 0) {
                        append("  ·  ${state.tracksUploaded} uploaded")
                    }
                }
                Text(
                    text = usbHint,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = NomaOnSurfaceVariant
                )

                // Connected PCs list
                if (state.connectedClients.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "PAIRED DEVICES (${state.connectedClients.size})",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = NomaOnSurfaceVariant
                            )
                            Text(
                                text = "Disconnect all",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaDestructive,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onRevokeAll)
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }

                        state.connectedClients.forEach { client ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NomaSurfaceLow)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = client.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NomaOnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = client.remoteAddress,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = NomaOnSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── 5. Grouped Tools & System Card ───────────────────────────────────────────

@Composable
private fun ToolsAndSystemSectionCard(
    cardStyle: SurfaceCardStyle,
    allSongs: List<Song>,
    installedVersion: String,
    isCheckingUpdate: Boolean,
    onOpenMetadataUtility: () -> Unit,
    onCheckUpdates: () -> Unit
) {
    val attentionCount = remember(allSongs) {
        allSongs.count {
            MetadataTagRepository.isMissingCoreInfo(it) ||
                MetadataTagRepository.hasNonLatinScript(it.title) ||
                MetadataTagRepository.hasNonLatinScript(it.artist) ||
                MetadataTagRepository.hasNonLatinScript(it.album)
        }
    }
    val toolSubtitle = if (attentionCount > 0) {
        "$attentionCount tracks with missing info or foreign tags"
    } else {
        "Edit embedded audio tags & cover art"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardStyle.fillBrush)
            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        ProfileCardHeader(
            title = "Tools & System",
            trailingText = "v$installedVersion"
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Row 1: Metadata Utility
        ProfileActionRow(
            icon = Icons.Default.AutoFixHigh,
            title = "Metadata Utility",
            subtitle = toolSubtitle,
            badgeText = if (attentionCount > 0) "$attentionCount" else null,
            onClick = onOpenMetadataUtility
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .height(0.6.dp)
                .background(NomaOutlineVariant.copy(alpha = 0.25f))
        )

        // Row 2: App Updates
        ProfileActionRow(
            icon = Icons.Default.SystemUpdate,
            title = "App Updates",
            subtitle = if (isCheckingUpdate) {
                "Checking GitHub releases..."
            } else {
                "Check GitHub for new releases"
            },
            isLoading = isCheckingUpdate,
            enabled = !isCheckingUpdate,
            onClick = onCheckUpdates
        )
    }
}

@Composable
private fun ProfileActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(NomaSurfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(17.dp),
                    strokeWidth = 2.dp,
                    color = NomaOnSurface
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = NomaOnSurface,
                    modifier = Modifier.size(18.dp)
                )
            }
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
                fontSize = 12.sp,
                color = NomaOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (badgeText != null) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NomaSurfaceContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = title,
            tint = NomaOnSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

// ── Detected Audio Folders Dialog ────────────────────────────────────────────

@Composable
private fun DetectedFoldersDialog(
    cardStyle: SurfaceCardStyle,
    selectedFolders: List<MusicFolderFilter>,
    loadFolders: suspend () -> List<DetectedAudioFolder>,
    onToggleFolder: (MusicFolderFilter) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    var detected by remember { mutableStateOf<List<DetectedAudioFolder>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    val selectedKeys = remember(selectedFolders) { selectedFolders.map { it.key }.toSet() }

    LaunchedEffect(Unit) {
        isLoading = true
        detected = loadFolders()
        isLoading = false
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(NomaBackground)
                .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(20.dp))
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
                        text = "Detected Audio Folders",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface
                    )
                    Text(
                        text = if (selectedFolders.isEmpty()) {
                            "Select one or more folders to isolate your library"
                        } else {
                            "${selectedFolders.size} selected (subfolders included)"
                        },
                        fontSize = 11.5.sp,
                        color = NomaOnSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(NomaCardSurface)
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

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = NomaOnSurface,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }
            } else if (detected.isEmpty()) {
                Text(
                    text = "No audio folders found on device.",
                    fontSize = 12.5.sp,
                    color = NomaOnSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    itemsIndexed(
                        items = detected,
                        key = { _, item -> item.folder.key }
                    ) { index, item ->
                        val isChecked = item.folder.key in selectedKeys
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onToggleFolder(item.folder) }
                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(if (isChecked) NomaOnSurface else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (isChecked) NomaOnSurface else NomaOutlineVariant,
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isChecked) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = NomaOnPrimary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.folder.displayName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = NomaOnSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.trackCount} ${if (item.trackCount == 1) "track" else "tracks"}",
                                        fontSize = 11.sp,
                                        color = NomaOnSurfaceVariant
                                    )
                                }
                            }
                            if (index < detected.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(0.6.dp)
                                        .background(NomaOutlineVariant.copy(alpha = 0.25f))
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectedFolders.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(NomaSurfaceContainer)
                            .clickable { onClearAll() }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "All Audio",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnSurface
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(NomaOnSurface)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Done",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnPrimary
                    )
                }
            }
        }
    }
}

// ── Parametric Equalizer Profile Card ────────────────────────────────────────

@Composable
private fun EqualizerSectionCard(
    cardStyle: SurfaceCardStyle,
    settings: EqSettings,
    userPresets: List<EqPreset>,
    onToggleEnabled: (Boolean) -> Unit,
    onOpenEqualizer: () -> Unit
) {
    val activePresetName = remember(settings.activePresetId, settings.isFlat, userPresets) {
        when {
            settings.activePresetId == EqConstants.PRESET_FLAT_ID -> "Flat"
            settings.activePresetId != null -> userPresets.firstOrNull { it.id == settings.activePresetId }?.name
            settings.isFlat -> "Flat"
            else -> "Custom"
        }
    }

    val statusSubtitle = remember(settings.enabled, settings.mode, settings.bands, settings.geqBands, settings.isFlat, activePresetName) {
        if (!settings.enabled) {
            "Off · Bypassed"
        } else if (settings.isFlat) {
            "${settings.mode.shortLabel} · ${settings.activeBands.size} bands · Flat"
        } else {
            val activeCount = settings.activeBandCount
            val bandWord = if (activeCount == 1) "band" else "bands"
            "${settings.mode.shortLabel} · ${activePresetName ?: "Custom"} · $activeCount $bandWord active"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardStyle.fillBrush)
            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (settings.enabled) NomaOnSurface else NomaSurfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = if (settings.enabled) NomaOnPrimary else NomaOnSurface,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Equalizer",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface
                )
                Text(
                    text = statusSubtitle,
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = settings.enabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = NomaOnPrimary,
                    checkedTrackColor = NomaOnSurface,
                    uncheckedThumbColor = NomaOnSurfaceVariant,
                    uncheckedTrackColor = NomaSurfaceContainer,
                    uncheckedBorderColor = NomaOutlineVariant.copy(alpha = 0.45f)
                )
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.6.dp)
                .background(NomaOutlineVariant.copy(alpha = 0.25f))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenEqualizer)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Open Equalizer",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface
                )
                Text(
                    text = "Parametric bands, Q factor & live RTA",
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open Equalizer",
                tint = NomaOnSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
