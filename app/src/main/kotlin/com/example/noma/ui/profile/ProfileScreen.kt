package com.example.noma.ui.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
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
import com.example.noma.companion.CompanionBridge
import com.example.noma.companion.CompanionServerState
import com.example.noma.data.AppUpdateChecker
import com.example.noma.data.DetectedAudioFolder
import com.example.noma.data.MetadataTagRepository
import com.example.noma.data.MusicFolderFilter
import com.example.noma.data.UpdateCheckResult
import com.example.noma.player.PlayerViewModel
import com.example.noma.service.CompanionServerService
import com.example.noma.ui.components.AppUpdateDialog
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.PlusJakartaSansFamily
import kotlinx.coroutines.launch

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
    val themeMode by playerViewModel?.themeMode?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(NomaThemeMode.LIGHT) }
    val profileImageUri by playerViewModel?.profileImageUri?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }
    val savedUserName by playerViewModel?.userName?.collectAsStateWithLifecycle() ?: remember { mutableStateOf("") }
    val allSongs by playerViewModel?.songs?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val musicFolders by playerViewModel?.musicFolders?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    var draftName by remember(savedUserName) { mutableStateOf(savedUserName) }
    var showDetectedFoldersDialog by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // ── Profile Picture & Display Name Card ──────────────────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(NomaCardSurface)
                    .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(NomaSurfaceContainer)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.45f), CircleShape)
                        .clickable {
                            avatarPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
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
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(NomaOnSurface)
                        .clickable {
                            avatarPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (profileImageUri != null) "Change Picture" else "Set Profile Picture",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnPrimary
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(NomaOutlineVariant.copy(alpha = 0.3f))
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        label = { Text("Display Name", fontSize = 12.sp, color = NomaOnSurfaceVariant) },
                        placeholder = { Text("Enter your name", fontSize = 13.sp, color = NomaOnSurfaceVariant) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                playerViewModel?.updateUserName(draftName)
                                focusManager.clearFocus()
                                Toast.makeText(context, "Name saved", Toast.LENGTH_SHORT).show()
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = NomaBackground,
                            unfocusedContainerColor = NomaBackground,
                            focusedBorderColor = NomaOnSurface,
                            unfocusedBorderColor = NomaOutlineVariant.copy(alpha = 0.4f),
                            focusedTextColor = NomaOnSurface,
                            unfocusedTextColor = NomaOnSurface
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    val isChanged = draftName.trim() != savedUserName
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isChanged) NomaOnSurface else NomaSurfaceContainer)
                            .clickable(enabled = isChanged) {
                                playerViewModel?.updateUserName(draftName)
                                focusManager.clearFocus()
                                Toast.makeText(context, "Name saved", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Save",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isChanged) NomaOnPrimary else NomaOnSurfaceVariant
                        )
                    }
                }
            }

            // ── Appearance / Theme Mode Selector ─────────────────────────────
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Appearance",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface
                )

                ThemeModeOptionCard(
                    title = "Light Mode",
                    subtitle = "Warm paper light palette",
                    swatchColor = Color(0xFFFBF9F9),
                    swatchBorder = Color(0xFFC4C7C7),
                    selected = themeMode == NomaThemeMode.LIGHT,
                    onClick = { playerViewModel?.setThemeMode(NomaThemeMode.LIGHT) }
                )

                ThemeModeOptionCard(
                    title = "Dark Mode",
                    subtitle = "Deep neutral charcoal surface",
                    swatchColor = Color(0xFF121316),
                    swatchBorder = Color(0xFF34373E),
                    selected = themeMode == NomaThemeMode.DARK,
                    onClick = { playerViewModel?.setThemeMode(NomaThemeMode.DARK) }
                )

                ThemeModeOptionCard(
                    title = "AMOLED Black",
                    subtitle = "Pure true-black OLED canvas",
                    swatchColor = Color(0xFF000000),
                    swatchBorder = Color(0xFF26262B),
                    selected = themeMode == NomaThemeMode.AMOLED,
                    onClick = { playerViewModel?.setThemeMode(NomaThemeMode.AMOLED) }
                )
            }

            // ── Library / Music Directory ────────────────────────────────────
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Library",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(NomaCardSurface)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(NomaSurfaceContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = "Music Directory",
                                tint = NomaOnSurface,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Music Directory",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaOnSurface
                            )
                            Text(
                                text = if (musicFolders.isEmpty()) {
                                    "Scanning all audio folders · ${allSongs.size} tracks"
                                } else {
                                    val folderWord = if (musicFolders.size == 1) "folder" else "folders"
                                    "Restricted to ${musicFolders.size} $folderWord · ${allSongs.size} tracks"
                                },
                                fontSize = 12.sp,
                                color = NomaOnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (musicFolders.isNotEmpty()) {
                            Text(
                                text = "Reset",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaOnSurfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(NomaSurfaceContainer)
                                    .clickable {
                                        playerViewModel?.clearMusicFolders { total ->
                                            Toast.makeText(
                                                context,
                                                "Scanning all device audio · $total tracks",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    // Active selected directories
                    if (musicFolders.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(NomaBackground)
                                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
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
                                        modifier = Modifier.size(16.dp)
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
                                            .clickable {
                                                playerViewModel?.removeMusicFolder(folder) { total ->
                                                    Toast.makeText(
                                                        context,
                                                        "Removed ${folder.displayName} · $total tracks",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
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
                                .clickable { folderPickerLauncher.launch(null) }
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
                                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), CircleShape)
                                .clickable { showDetectedFoldersDialog = true }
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

            // ── PC Connect (Local LAN / USB Companion Server) ───────────────
            val companionState by CompanionBridge.state.collectAsStateWithLifecycle()
            PcConnectSectionCard(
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

            // ── Tools / Utilities ────────────────────────────────────────────
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Tools",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface
                )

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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(NomaCardSurface)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .clickable { onNavigate(NomaScreen.MetadataUtility()) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(NomaSurfaceContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoFixHigh,
                            contentDescription = "Metadata Utility",
                            tint = NomaOnSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Metadata Utility",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnSurface
                        )
                        Text(
                            text = toolSubtitle,
                            fontSize = 12.sp,
                            color = NomaOnSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open Metadata Utility",
                        tint = NomaOnSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                val installedVersion = remember { AppUpdateChecker.getInstalledVersionName(context) }
                val updateScope = rememberCoroutineScope()
                var isCheckingUpdate by remember { mutableStateOf(false) }
                var pendingUpdate by remember { mutableStateOf<UpdateCheckResult.UpdateAvailable?>(null) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(NomaCardSurface)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .clickable(enabled = !isCheckingUpdate) {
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
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(NomaSurfaceContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = NomaOnSurface
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.SystemUpdate,
                                contentDescription = "Check for Updates",
                                tint = NomaOnSurface,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "App Updates",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnSurface
                        )
                        Text(
                            text = if (isCheckingUpdate) "Checking GitHub releases..." else "Installed v$installedVersion · Tap to check GitHub",
                            fontSize = 12.sp,
                            color = NomaOnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Check for Updates",
                        tint = NomaOnSurfaceVariant,
                        modifier = Modifier.size(20.dp)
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
            }
        }

        if (showDetectedFoldersDialog && playerViewModel != null) {
            DetectedFoldersDialog(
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
    }
}

@Composable
private fun DetectedFoldersDialog(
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
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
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

@Composable
private fun ThemeModeOptionCard(
    title: String,
    subtitle: String,
    swatchColor: Color,
    swatchBorder: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(NomaCardSurface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) NomaOnSurface else NomaOutlineVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(swatchColor)
                .border(1.dp, swatchBorder, CircleShape)
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaOnSurface
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = NomaOnSurfaceVariant
            )
        }

        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (selected) NomaOnSurface else Color.Transparent)
                .border(1.dp, if (selected) NomaOnSurface else NomaOutlineVariant, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = NomaOnPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun PcConnectSectionCard(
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
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "PC Connect",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = NomaOnSurface
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(NomaCardSurface)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + Toggle Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (state.isRunning) NomaOnSurface else NomaSurfaceContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Computer,
                        contentDescription = null,
                        tint = if (state.isRunning) NomaOnPrimary else NomaOnSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isRunning) "Companion Server On" else "Companion Server",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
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
                        uncheckedBorderColor = NomaOutlineVariant.copy(alpha = 0.5f)
                    )
                )
            }

            if (state.errorMessage != null) {
                Text(
                    text = state.errorMessage,
                    fontSize = 12.sp,
                    color = Color(0xFFE53935)
                )
            }

            if (state.isRunning) {
                // Address Box (tap to copy)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NomaSurfaceContainer)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .clickable { onCopyAddress(activeAddress) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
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
                            fontSize = 14.sp,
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
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Pairing PIN Box + Rotate button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NomaSurfaceContainer)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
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
                            fontSize = 22.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            color = NomaOnSurface
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(NomaCardSurface)
                            .border(1.dp, NomaOutlineVariant.copy(alpha = 0.4f), CircleShape)
                            .clickable(onClick = onRotatePin)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Generate new PIN",
                            tint = NomaOnSurface,
                            modifier = Modifier.size(14.dp)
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
                                color = Color(0xFFE53935),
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
                                    .background(NomaSurfaceContainer)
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
