package com.example.noma.ui.settings

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dock
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.noma.NomaScreen
import com.example.noma.audio.eq.EqualizerState
import com.example.noma.companion.CompanionBridge
import com.example.noma.data.AppUpdateChecker
import com.example.noma.data.MusicFolderFilter
import com.example.noma.data.UpdateCheckResult
import com.example.noma.data.acquire.AcquisitionManager
import com.example.noma.data.acquire.DownloadDirectory
import com.example.noma.player.PlayerViewModel
import com.example.noma.service.CompanionServerService
import com.example.noma.ui.components.AppUpdateDialog
import com.example.noma.ui.theme.LocalThemeSwitcher
import com.example.noma.ui.theme.LocalThemeTransitionRunner
import com.example.noma.ui.theme.NomaAppearanceSettings
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.NowPlayingScrubberStyle
import com.example.noma.ui.theme.currentNomaThemeMode
import com.example.noma.ui.theme.resolveEffectiveThemeMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

private val SettingsHorizontalMargin = 20.dp
private const val PREF_CROSSFADE_ENABLED = "crossfade_enabled"
private const val PREF_CROSSFADE_DURATION = "crossfade_duration_ms"

@Composable
fun SettingsScreen(
    onNavigate: (NomaScreen) -> Unit,
    playerViewModel: PlayerViewModel? = null,
    scrollState: ScrollState = rememberScrollState()
) {
    val context = LocalContext.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val themeMode by playerViewModel?.themeMode?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(NomaThemeMode.LIGHT) }
    val appearanceSettings by playerViewModel?.appearanceSettings?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(NomaAppearanceSettings()) }
    val isSystemDark = isSystemInDarkTheme()
    val eqSettings by (playerViewModel?.eqSettings ?: EqualizerState.settings)
        .collectAsStateWithLifecycle()
    val musicFolders by playerViewModel?.musicFolders?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptyList()) }
    val companionState by CompanionBridge.state.collectAsStateWithLifecycle()

    val prefs = remember { context.getSharedPreferences("noma_playback_prefs", Context.MODE_PRIVATE) }
    var crossfadeDurationMs by remember {
        mutableStateOf(prefs.getInt(PREF_CROSSFADE_DURATION, 5000).coerceIn(1000, 12000).toFloat())
    }
    var crossfadeEnabled by remember {
        mutableStateOf(prefs.getBoolean(PREF_CROSSFADE_ENABLED, false))
    }

    var downloadDirectory by remember {
        mutableStateOf(DownloadDirectory.currentRelativePath(context))
    }
    var allowMobileData by remember {
        mutableStateOf(AcquisitionManager.isMobileDataAllowed(context))
    }

    val installedVersion = remember { AppUpdateChecker.getInstalledVersionName(context) }
    val updateScope = rememberCoroutineScope()
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var pendingUpdate by remember { mutableStateOf<UpdateCheckResult.UpdateAvailable?>(null) }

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NomaBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = SettingsHorizontalMargin)
                .padding(top = statusBarTop + 62.dp, bottom = 156.dp)
        ) {
            // ── Page Header ──────────────────────────────────────────────────
            Text(
                text = "Settings",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface,
                modifier = Modifier.padding(top = 6.dp, bottom = 22.dp)
            )

            // ── 1. Appearance ────────────────────────────────────────────────
            SettingsSectionHeader(title = "Appearance")
            Spacer(modifier = Modifier.height(10.dp))

            val themeSwitcher = LocalThemeSwitcher.current
            val themeTransitionRunner = LocalThemeTransitionRunner.current

            if (appearanceSettings.followSystemTheme) {
                Text(
                    text = "Dark theme",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurface
                )
                Spacer(modifier = Modifier.height(12.dp))
                SystemDarkSwatchSelector(
                    selectedDarkMode = appearanceSettings.systemDarkMode,
                    onSelect = { darkMode ->
                        if (isSystemDark && themeTransitionRunner != null && darkMode != appearanceSettings.systemDarkMode) {
                            themeTransitionRunner { playerViewModel?.setSystemDarkMode(darkMode) }
                        } else {
                            playerViewModel?.setSystemDarkMode(darkMode)
                        }
                    }
                )
            } else {
                Text(
                    text = "Theme",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurface
                )
                Spacer(modifier = Modifier.height(12.dp))
                ThemeSwatchSelector(
                    selectedMode = themeMode,
                    onSelect = { mode ->
                        if (themeSwitcher != null) {
                            themeSwitcher(mode)
                        } else {
                            playerViewModel?.setThemeMode(mode)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            SettingsToggleRow(
                icon = Icons.Default.Contrast,
                title = "Follow system theme",
                subtitle = "Match your device's light and dark mode",
                checked = appearanceSettings.followSystemTheme,
                onCheckedChange = { enabled ->
                    val currentEffective = resolveEffectiveThemeMode(themeMode, appearanceSettings, isSystemDark)
                    val nextEffective = resolveEffectiveThemeMode(
                        themeMode,
                        appearanceSettings.copy(followSystemTheme = enabled),
                        isSystemDark
                    )
                    if (currentEffective != nextEffective && themeTransitionRunner != null) {
                        themeTransitionRunner { playerViewModel?.setFollowSystemTheme(enabled) }
                    } else {
                        playerViewModel?.setFollowSystemTheme(enabled)
                    }
                }
            )

            SettingsToggleRow(
                icon = Icons.Default.Fullscreen,
                title = "Immersive Now Playing",
                subtitle = "Automatically expand album art to full screen",
                checked = appearanceSettings.nowPlayingImmersiveEnabled,
                onCheckedChange = { enabled -> playerViewModel?.setNowPlayingImmersiveEnabled(enabled) }
            )

            AnimatedVisibility(
                visible = appearanceSettings.nowPlayingImmersiveEnabled,
                enter = expandVertically(animationSpec = tween(240)) + fadeIn(animationSpec = tween(240)),
                exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(180))
            ) {
                var immersiveDelaySlider by remember(appearanceSettings.nowPlayingImmersiveDelaySec) {
                    mutableStateOf(appearanceSettings.nowPlayingImmersiveDelaySec.toFloat())
                }
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text(
                        text = "Auto-fullscreen delay: ${immersiveDelaySlider.roundToInt()} s",
                        color = NomaOnSurfaceVariant,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = immersiveDelaySlider,
                        onValueChange = { immersiveDelaySlider = it },
                        onValueChangeFinished = {
                            playerViewModel?.setNowPlayingImmersiveDelaySec(immersiveDelaySlider.roundToInt())
                        },
                        valueRange = NomaAppearanceSettings.MIN_IMMERSIVE_DELAY_SEC.toFloat()..
                            NomaAppearanceSettings.MAX_IMMERSIVE_DELAY_SEC.toFloat(),
                        steps = NomaAppearanceSettings.MAX_IMMERSIVE_DELAY_SEC -
                            NomaAppearanceSettings.MIN_IMMERSIVE_DELAY_SEC - 1,
                        colors = SliderDefaults.colors(
                            thumbColor = NomaOnSurface,
                            activeTrackColor = NomaOnSurface,
                            inactiveTrackColor = NomaOutlineVariant
                        )
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.LinearScale,
                    contentDescription = null,
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = "Playback scrubber",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurface
                )
            }
            ScrubberStylePreviewSelector(
                selectedStyle = appearanceSettings.nowPlayingScrubberStyle,
                onSelect = { style -> playerViewModel?.setNowPlayingScrubberStyle(style) }
            )
            Spacer(modifier = Modifier.height(10.dp))

            SettingsToggleRow(
                icon = Icons.Default.Dock,
                title = "Auto-merge bottom dock",
                subtitle = "Combine navigation bar and mini-player while scrolling",
                checked = appearanceSettings.dockAutoMerge,
                onCheckedChange = { enabled -> playerViewModel?.setDockAutoMerge(enabled) }
            )

            SettingsHairlineDivider()

            // ── 2. Playback ──────────────────────────────────────────────────
            SettingsSectionHeader(title = "Playback")
            Spacer(modifier = Modifier.height(8.dp))

            SettingsToggleRow(
                icon = Icons.Default.GraphicEq,
                title = "Equalizer",
                subtitle = "Shape frequency response and tone",
                checked = eqSettings.enabled,
                onCheckedChange = { enabled -> playerViewModel?.setEqEnabled(enabled) },
                onClick = { onNavigate(NomaScreen.Equalizer) }
            )

            SettingsToggleRow(
                icon = Icons.Default.AllInclusive,
                title = "Crossfade",
                subtitle = "Smooth transition between tracks",
                checked = crossfadeEnabled,
                onCheckedChange = { enabled ->
                    crossfadeEnabled = enabled
                    prefs.edit().putBoolean(PREF_CROSSFADE_ENABLED, enabled).apply()
                }
            )

            AnimatedVisibility(
                visible = crossfadeEnabled,
                enter = expandVertically(animationSpec = tween(240)) + fadeIn(animationSpec = tween(240)),
                exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(180))
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text(
                        text = "Fade duration: ${"%.1f".format(crossfadeDurationMs / 1000f)} s",
                        color = NomaOnSurfaceVariant,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = crossfadeDurationMs,
                        onValueChange = { crossfadeDurationMs = it },
                        onValueChangeFinished = {
                            prefs.edit()
                                .putInt(PREF_CROSSFADE_DURATION, crossfadeDurationMs.toInt())
                                .apply()
                        },
                        valueRange = 1000f..12000f,
                        steps = 10,
                        colors = SliderDefaults.colors(
                            thumbColor = NomaOnSurface,
                            activeTrackColor = NomaOnSurface,
                            inactiveTrackColor = NomaOutlineVariant
                        )
                    )
                }
            }

            SettingsHairlineDivider()

            // ── 3. Downloads ────────────────────────────────────────────────
            SettingsSectionHeader(title = "Downloads")
            Spacer(modifier = Modifier.height(8.dp))

            SettingsToggleRow(
                icon = Icons.Default.Download,
                title = "Download over mobile data",
                subtitle = "Allow downloading tracks using cellular data",
                checked = allowMobileData,
                onCheckedChange = { allowed ->
                    allowMobileData = allowed
                    AcquisitionManager.setMobileDataAllowed(context, allowed)
                }
            )

            SettingsHairlineDivider()

            // ── 4. Directories ───────────────────────────────────────────────
            SettingsSectionHeader(title = "Directories")
            Spacer(modifier = Modifier.height(8.dp))

            // Local Library + Add button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = "Local Library",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { folderPickerLauncher.launch(null) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add local library folder",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (musicFolders.isEmpty()) {
                Text(
                    text = "All device music folders",
                    fontSize = 12.5.sp,
                    color = NomaOnSurfaceVariant,
                    modifier = Modifier.padding(start = 34.dp, bottom = 10.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 34.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    musicFolders.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = folder.displayName,
                                fontSize = 13.sp,
                                color = NomaOnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { playerViewModel?.removeMusicFolder(folder) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Remove ${folder.displayName}",
                                    tint = NomaOnSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Download Directory + underlined Change action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Download Directory",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = NomaOnSurface
                    )
                    Text(
                        text = DownloadDirectory.displayPath(downloadDirectory),
                        fontSize = 12.5.sp,
                        color = NomaOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Change",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurface,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier
                        .clickable { downloadFolderPickerLauncher.launch(null) }
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                )
            }

            SettingsHairlineDivider()

            // ── 5. Tools & System ────────────────────────────────────────────
            SettingsSectionHeader(
                title = "Tools & System",
                trailingText = "v$installedVersion"
            )
            Spacer(modifier = Modifier.height(8.dp))

            val pcConnectSubtitle = remember(companionState) {
                when {
                    companionState.isStarting -> "Starting companion server..."
                    companionState.isRunning -> {
                        val pin = if (companionState.pairingPin.length == 6) {
                            "${companionState.pairingPin.take(3)} ${companionState.pairingPin.drop(3)}"
                        } else {
                            companionState.pairingPin
                        }
                        "Port ${companionState.port} · PIN $pin"
                    }
                    else -> "Stream & sync library"
                }
            }
            SettingsToggleRow(
                icon = Icons.Default.Computer,
                title = "PC Connect",
                subtitle = pcConnectSubtitle,
                checked = companionState.isRunning || companionState.isStarting,
                onCheckedChange = { enable ->
                    if (enable) {
                        CompanionServerService.start(context)
                    } else {
                        CompanionServerService.stop(context)
                    }
                }
            )

            SettingsNavigationRow(
                icon = Icons.Default.LocalOffer,
                title = "Metadata Utility",
                subtitle = "Edit and match track tags and cover art",
                onClick = { onNavigate(NomaScreen.MetadataUtility()) }
            )

            SettingsNavigationRow(
                icon = Icons.Default.Download,
                title = "App Updates",
                subtitle = if (isCheckingUpdate) {
                    "Checking GitHub for new releases..."
                } else {
                    "Check GitHub for new releases"
                },
                onClick = {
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
                onDismiss = { pendingUpdate = null }
            )
        }
    }
}

@Composable
private fun SettingsSectionHeader(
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
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurfaceVariant,
            letterSpacing = 0.4.sp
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

@Composable
private fun SettingsHairlineDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp)
            .height(1.dp)
            .background(NomaOutlineVariant.copy(alpha = 0.22f))
    )
}

@Composable
private fun ThemeSwatchSelector(
    selectedMode: NomaThemeMode,
    onSelect: (NomaThemeMode) -> Unit
) {
    val swatches = listOf(
        Triple(NomaThemeMode.LIGHT, "Light", Color(0xFFF3F3F6)),
        Triple(NomaThemeMode.DARK, "Dark", Color(0xFF1A1B1E)),
        Triple(NomaThemeMode.AMOLED, "AMOLED", Color(0xFF000000))
    )
    val swatchBorder = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
        Color.Black.copy(alpha = 0.12f)
    } else {
        NomaOutlineVariant.copy(alpha = 0.30f)
    }
    val swatchShape = RoundedCornerShape(8.dp)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(swatchShape)
                .border(1.dp, swatchBorder, swatchShape)
        ) {
            swatches.forEach { (mode, _, swatchColor) ->
                val isSelected = selectedMode == mode
                val dotColor = if (mode == NomaThemeMode.LIGHT) Color(0xFF111113) else Color(0xFFFFFFFF)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(swatchColor)
                        .clickable { onSelect(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            swatches.forEach { (mode, label, _) ->
                val isSelected = selectedMode == mode
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) NomaOnSurface else NomaOnSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect(mode) }
                )
            }
        }
    }
}

@Composable
private fun SystemDarkSwatchSelector(
    selectedDarkMode: NomaThemeMode,
    onSelect: (NomaThemeMode) -> Unit
) {
    val swatches = listOf(
        Triple(NomaThemeMode.DARK, "Dark", Color(0xFF1A1B1E)),
        Triple(NomaThemeMode.AMOLED, "AMOLED", Color(0xFF000000))
    )
    val swatchBorder = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
        Color.Black.copy(alpha = 0.12f)
    } else {
        NomaOutlineVariant.copy(alpha = 0.30f)
    }
    val swatchShape = RoundedCornerShape(8.dp)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(swatchShape)
                .border(1.dp, swatchBorder, swatchShape)
        ) {
            swatches.forEach { (mode, _, swatchColor) ->
                val isSelected = selectedDarkMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(swatchColor)
                        .clickable { onSelect(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            swatches.forEach { (mode, label, _) ->
                val isSelected = selectedDarkMode == mode
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) NomaOnSurface else NomaOnSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect(mode) }
                )
            }
        }
    }
}

@Composable
private fun ScrubberStylePreviewSelector(
    selectedStyle: NowPlayingScrubberStyle,
    onSelect: (NowPlayingScrubberStyle) -> Unit
) {
    val unselectedBorder = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
        Color.Black.copy(alpha = 0.10f)
    } else {
        NomaOutlineVariant.copy(alpha = 0.30f)
    }
    val tileShape = RoundedCornerShape(10.dp)
    val activeColor = NomaOnSurface
    val inactiveColor = NomaOnSurface.copy(alpha = 0.22f)
    val sampleBars = remember {
        floatArrayOf(
            0.34f, 0.56f, 0.78f, 0.46f, 0.86f, 0.64f, 0.42f, 0.80f,
            0.90f, 0.58f, 0.72f, 0.48f, 0.82f, 0.60f, 0.40f, 0.68f, 0.44f, 0.30f
        )
    }
    val infiniteTransition = rememberInfiniteTransition(label = "scrubber_preview_wave")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scrubber_wave_phase"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        listOf(
            NowPlayingScrubberStyle.WAVEFORM to "Waveform",
            NowPlayingScrubberStyle.MINIMAL to "Minimal"
        ).forEach { (style, label) ->
            val isSelected = selectedStyle == style
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(style) },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(tileShape)
                        .background(NomaCardSurface)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) NomaOnSurface else unselectedBorder,
                            shape = tileShape
                        )
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                    ) {
                        val playedFraction = 0.56f
                        val centerY = size.height / 2f
                        when (style) {
                            NowPlayingScrubberStyle.WAVEFORM -> {
                                val count = sampleBars.size
                                val barWidthPx = 2.5.dp.toPx()
                                val gap = if (count > 1) {
                                    ((size.width - count * barWidthPx) / (count - 1)).coerceAtLeast(1.dp.toPx())
                                } else {
                                    0f
                                }
                                val radius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
                                val minBarPx = 3.dp.toPx()
                                for (i in 0 until count) {
                                    val x = i * (barWidthPx + gap)
                                    val wave1 = sin(wavePhase + i * 0.55f)
                                    val wave2 = cos(wavePhase * 2f - i * 0.38f)
                                    val modulation = 0.80f + 0.16f * wave1 + 0.08f * wave2
                                    val normalized = (sampleBars[i] * modulation).coerceIn(0.16f, 1.0f)
                                    val h = (size.height * normalized).coerceAtLeast(minBarPx)
                                    val isPlayed = (i.toFloat() / count) <= playedFraction
                                    drawRoundRect(
                                        color = if (isPlayed) activeColor else inactiveColor,
                                        topLeft = Offset(x, centerY - h / 2f),
                                        size = Size(barWidthPx, h),
                                        cornerRadius = radius
                                    )
                                }
                            }
                            NowPlayingScrubberStyle.MINIMAL -> {
                                val trackH = 3.dp.toPx()
                                val trackTop = centerY - trackH / 2f
                                val trackCorner = CornerRadius(trackH / 2f, trackH / 2f)
                                drawRoundRect(
                                    color = inactiveColor,
                                    topLeft = Offset(0f, trackTop),
                                    size = Size(size.width, trackH),
                                    cornerRadius = trackCorner
                                )
                                val playedW = size.width * playedFraction
                                drawRoundRect(
                                    color = activeColor,
                                    topLeft = Offset(0f, trackTop),
                                    size = Size(playedW, trackH),
                                    cornerRadius = trackCorner
                                )
                                drawCircle(
                                    color = activeColor,
                                    radius = 4.5.dp.toPx(),
                                    center = Offset(playedW, centerY)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(7.dp))
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) NomaOnSurface else NomaOnSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = NomaOnSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 12.5.sp,
                color = NomaOnSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = "Toggle $title" },
            colors = SwitchDefaults.colors(
                checkedThumbColor = NomaOnPrimary,
                checkedTrackColor = NomaOnSurface,
                uncheckedThumbColor = NomaOnSurfaceVariant,
                uncheckedTrackColor = NomaSurfaceContainer,
                uncheckedBorderColor = NomaOutlineVariant.copy(alpha = 0.4f)
            )
        )
    }
}

@Composable
private fun SettingsNavigationRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = NomaOnSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 12.5.sp,
                color = NomaOnSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = NomaOnSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}
