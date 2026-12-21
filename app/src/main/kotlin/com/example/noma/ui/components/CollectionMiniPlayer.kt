package com.example.noma.ui.components

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.noma.companion.CompanionBridge
import com.example.noma.companion.CompanionServerState
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaSurfaceLowest

private enum class OutputDeviceKind {
    PHONE,
    HEADPHONES,
    BLUETOOTH,
    PC
}

private data class OutputDeviceStatus(
    val kind: OutputDeviceKind,
    val title: String,
    val icon: ImageVector,
    val isAvailable: Boolean,
    val isActive: Boolean,
    val subtitleOverride: String? = null
)

private val MiniPlayerCornerShape = CircleShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionMiniPlayer(
    currentSong: Song?,
    isPlaying: Boolean,
    audioOutput: String,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = currentSong != null,
    forceDarkStyle: Boolean = false,
    onDismiss: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var showDevicesSheet by remember { mutableStateOf(false) }
    var lastSong by remember { mutableStateOf(currentSong) }
    if (currentSong != null) {
        lastSong = currentSong
    }

    val activeDeviceIcon = remember(audioOutput, showDevicesSheet) {
        activeAudioOutputIcon(context)
    }
    val themedMiniPlayerStyle = rememberMiniPlayerStyle()
    val miniPlayerStyle = remember(forceDarkStyle, themedMiniPlayerStyle) {
        if (forceDarkStyle) {
            MiniPlayerStyle(
                fillBrush = Brush.verticalGradient(
                    listOf(Color(0xFF22242B), Color(0xFF13151A))
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.03f))
                ),
                titleColor = Color(0xFFF5F5F5),
                subtitleColor = Color(0xFFA8AAB0),
                iconTint = Color(0xFFF5F5F5),
                playButtonBg = Color.White,
                playButtonIconTint = Color(0xFF111113),
                shadowElevationDp = 10.dp,
                ambientShadowColor = Color(0x40000000),
                spotShadowColor = Color(0x33000000)
            )
        } else {
            themedMiniPlayerStyle
        }
    }

    val shouldShow = visible && currentSong != null
    var rawDragX by remember { mutableFloatStateOf(0f) }
    var lastDragDeltaX by remember { mutableFloatStateOf(0f) }
    var isDraggingHorizontally by remember { mutableStateOf(false) }
    LaunchedEffect(shouldShow) {
        if (shouldShow) {
            rawDragX = 0f
            lastDragDeltaX = 0f
            isDraggingHorizontally = false
        }
    }
    val animatedDragX by animateFloatAsState(
        targetValue = rawDragX,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "MiniPlayerSwipeX"
    )
    val effectiveDragX = if (isDraggingHorizontally) rawDragX else animatedDragX
    val dismissThresholdPx = with(LocalDensity.current) { 88.dp.toPx() }
    val flickThresholdPx = with(LocalDensity.current) { 10.dp.toPx() }

    val progress by animateFloatAsState(
        targetValue = if (shouldShow) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 1400f
        ),
        label = "MiniPlayerCenterExpand"
    )

    val song = currentSong ?: lastSong
    if (progress > 0.01f && song != null) {
        val swipeFade = (1f - (abs(effectiveDragX) / (dismissThresholdPx * 2.2f))).coerceIn(0.15f, 1f)
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(60.dp)
                .then(
                    if (onDismiss != null) {
                        Modifier.pointerInput(shouldShow) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    isDraggingHorizontally = true
                                    lastDragDeltaX = 0f
                                },
                                onDragEnd = {
                                    isDraggingHorizontally = false
                                    val shouldDismiss = abs(rawDragX) > dismissThresholdPx ||
                                        (abs(rawDragX) > 24f && abs(lastDragDeltaX) > flickThresholdPx)
                                    if (shouldDismiss && shouldShow) {
                                        rawDragX = if (rawDragX >= 0f) dismissThresholdPx * 3f else -dismissThresholdPx * 3f
                                        onDismiss()
                                    } else {
                                        rawDragX = 0f
                                    }
                                },
                                onDragCancel = {
                                    isDraggingHorizontally = false
                                    rawDragX = 0f
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    lastDragDeltaX = dragAmount
                                    rawDragX += dragAmount
                                }
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .graphicsLayer {
                    transformOrigin = TransformOrigin.Center
                    translationX = effectiveDragX
                    scaleX = 0.35f + 0.65f * progress
                    scaleY = 0.85f + 0.15f * progress
                    alpha = (progress * 1.4f).coerceIn(0f, 1f) * swipeFade
                    shadowElevation = miniPlayerStyle.shadowElevationDp.toPx() * progress
                    shape = MiniPlayerCornerShape
                    clip = true
                    ambientShadowColor = miniPlayerStyle.ambientShadowColor
                    spotShadowColor = miniPlayerStyle.spotShadowColor
                }
                .background(miniPlayerStyle.fillBrush, MiniPlayerCornerShape)
                .border(0.75.dp, miniPlayerStyle.borderBrush, MiniPlayerCornerShape)
                .clickable(enabled = shouldShow, onClick = onOpenNowPlaying)
                .padding(start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrackArtwork(
                artworkUri = song.albumArtUri,
                contentDescription = song.displayTitle,
                iconSize = 18.dp,
                frameShape = MiniPlayerCornerShape,
                modifier = Modifier
                    .size(44.dp)
                    .clip(MiniPlayerCornerShape)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = song.displayTitle,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = miniPlayerStyle.titleColor,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 2000)
                )
                Text(
                    text = song.artist,
                    fontSize = 11.5.sp,
                    color = miniPlayerStyle.subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Device output selector button (left of Play/Pause)
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(enabled = shouldShow) { showDevicesSheet = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = activeDeviceIcon,
                    contentDescription = "Audio output devices",
                    tint = miniPlayerStyle.iconTint,
                    modifier = Modifier.size(19.dp)
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Play / Pause button
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(miniPlayerStyle.playButtonBg)
                    .clickable(enabled = shouldShow, onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = miniPlayerStyle.playButtonIconTint,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(2.dp))

            // Next track button (right of Play/Pause)
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(enabled = shouldShow, onClick = onSkipNext),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Next track",
                    tint = miniPlayerStyle.iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }

    if (showDevicesSheet) {
        AudioOutputBottomSheet(
            audioOutput = audioOutput,
            onDismiss = { showDevicesSheet = false }
        )
    }
}

fun activeAudioOutputIcon(context: Context): ImageVector {
    val devices = queryOutputDevices(context)
    return devices.firstOrNull { it.isActive }?.icon ?: Icons.Default.Smartphone
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioOutputBottomSheet(
    audioOutput: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val companionState by CompanionBridge.state.collectAsStateWithLifecycle()
    val deviceStatuses = remember(audioOutput, companionState) {
        queryOutputDevices(context, companionState)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NomaBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Audio Output",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface
            )
            Spacer(modifier = Modifier.height(2.dp))

            deviceStatuses.forEach { device ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(NomaCardSurface)
                        .border(
                            width = if (device.isActive) 1.5.dp else 1.dp,
                            color = if (device.isActive) NomaOnSurface else NomaOutlineVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable(enabled = device.isAvailable || device.kind == OutputDeviceKind.PC) {
                            when {
                                device.kind == OutputDeviceKind.PC -> {
                                    if (companionState.isRunning && companionState.connectedClients.isNotEmpty()) {
                                        if (!companionState.isRoutingToPc) {
                                            CompanionBridge.requestRouteToPc(true)
                                        }
                                        onDismiss()
                                    } else {
                                        android.widget.Toast.makeText(
                                            context,
                                            if (companionState.isRunning) {
                                                "Pair Noma Desktop first (PIN ${companionState.pairingPin})"
                                            } else {
                                                "Turn on Profile → PC Connect first"
                                            },
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                                companionState.isRoutingToPc -> {
                                    CompanionBridge.requestRouteToPc(false)
                                    onDismiss()
                                    if (device.kind != OutputDeviceKind.PHONE) {
                                        openAudioOutputSwitcher(context)
                                    }
                                }
                                else -> {
                                    onDismiss()
                                    openAudioOutputSwitcher(context)
                                }
                            }
                        }
                        .padding(14.dp),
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
                            imageVector = device.icon,
                            contentDescription = device.title,
                            tint = if (device.isAvailable) NomaOnSurface else NomaOnSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (device.isAvailable) NomaOnSurface else NomaOnSurfaceVariant
                        )
                        Text(
                            text = device.subtitleOverride ?: if (device.isAvailable) "Available" else "Not connected",
                            fontSize = 12.sp,
                            color = NomaOnSurfaceVariant
                        )
                    }
                    if (device.isActive) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(NomaOnSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Active",
                                tint = NomaOnPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun queryOutputDevices(
    context: Context,
    companionState: CompanionServerState = CompanionBridge.state.value
): List<OutputDeviceStatus> {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

    val hasWiredHeadphones = devices.any {
        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE
    }
    val hasBluetooth = devices.any {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
    }

    val routingToPc = companionState.isRoutingToPc &&
        companionState.isRunning &&
        companionState.connectedClients.isNotEmpty()

    val activeKind = when {
        routingToPc -> OutputDeviceKind.PC
        hasBluetooth -> OutputDeviceKind.BLUETOOTH
        hasWiredHeadphones -> OutputDeviceKind.HEADPHONES
        else -> OutputDeviceKind.PHONE
    }

    return listOf(
        OutputDeviceStatus(
            kind = OutputDeviceKind.PHONE,
            title = "Phone Speaker",
            icon = Icons.Default.Smartphone,
            isAvailable = true,
            isActive = activeKind == OutputDeviceKind.PHONE
        ),
        OutputDeviceStatus(
            kind = OutputDeviceKind.HEADPHONES,
            title = "Headphones / IEMs",
            icon = Icons.Default.Headphones,
            isAvailable = hasWiredHeadphones,
            isActive = activeKind == OutputDeviceKind.HEADPHONES
        ),
        OutputDeviceStatus(
            kind = OutputDeviceKind.BLUETOOTH,
            title = "Bluetooth",
            icon = Icons.Default.BluetoothAudio,
            isAvailable = hasBluetooth,
            isActive = activeKind == OutputDeviceKind.BLUETOOTH
        ),
        OutputDeviceStatus(
            kind = OutputDeviceKind.PC,
            title = "PC",
            icon = Icons.Default.Computer,
            isAvailable = companionState.isRunning && companionState.connectedClients.isNotEmpty(),
            isActive = activeKind == OutputDeviceKind.PC,
            subtitleOverride = when {
                routingToPc -> {
                    val pc = companionState.connectedClients.first().name
                    "Playing on $pc"
                }
                companionState.isRunning && companionState.connectedClients.isNotEmpty() -> {
                    val pc = companionState.connectedClients.first().name
                    "Tap to play on $pc"
                }
                companionState.isRunning -> {
                    val addr = companionState.serverUrl ?: "Port ${companionState.port}"
                    "Ready · $addr · PIN ${companionState.pairingPin}"
                }
                else -> "Enable in Settings → PC Connect"
            }
        )
    )
}

private fun openAudioOutputSwitcher(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val outputDialogIntent = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").apply {
            setPackage("com.android.systemui")
            putExtra("package_name", context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            context.startActivity(outputDialogIntent)
            true
        }.getOrDefault(false)
        if (launched) return
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val volumePanelIntent = Intent(Settings.Panel.ACTION_VOLUME).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            context.startActivity(volumePanelIntent)
            true
        }.getOrDefault(false)
        if (launched) return
    }

    runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
    }.onFailure {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
