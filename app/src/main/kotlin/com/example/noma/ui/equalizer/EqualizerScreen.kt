package com.example.noma.ui.equalizer

import android.graphics.Paint
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.noma.audio.eq.EqBand
import com.example.noma.audio.eq.EqConstants
import com.example.noma.audio.eq.EqFilterType
import com.example.noma.audio.eq.EqMode
import com.example.noma.audio.eq.EqPreset
import com.example.noma.audio.eq.EqResponse
import com.example.noma.audio.eq.EqSettings
import com.example.noma.audio.eq.EqualizerState
import com.example.noma.audio.eq.RtaMode
import com.example.noma.audio.rta.RtaBus
import com.example.noma.audio.rta.RtaFrame
import com.example.noma.companion.CompanionBridge
import com.example.noma.player.PlayerViewModel
import com.example.noma.ui.components.SurfaceCardStyle
import com.example.noma.ui.components.rememberHomeCardStyle
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaDestructive
import com.example.noma.ui.theme.NomaEqAccent
import com.example.noma.ui.theme.NomaEqBandColors
import com.example.noma.ui.theme.NomaEqNodeDarkInk
import com.example.noma.ui.theme.NomaEqNodeLightInk
import com.example.noma.ui.theme.NomaEqRtaFillTop
import com.example.noma.ui.theme.NomaEqRtaPreStroke
import com.example.noma.ui.theme.NomaEqRtaStroke
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaSurfaceLow
import com.example.noma.ui.theme.PlusJakartaSansFamily
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private val EqHorizontalMargin = 20.dp

private enum class EditableBandParam(val title: String, val unit: String, val hint: String) {
    FREQ("Frequency", "Hz", "20 – 20000"),
    GAIN("Gain", "dB", "-18.0 – +18.0"),
    Q("Q Factor", "", "0.10 – 18.00")
}

@Composable
fun EqualizerScreen(
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val cardStyle = rememberHomeCardStyle()

    // Activate RTA FFT gating strictly while this screen is in composition
    DisposableEffect(Unit) {
        RtaBus.registerScreenObserver()
        onDispose {
            RtaBus.unregisterScreenObserver()
        }
    }

    val settings by (playerViewModel?.eqSettings ?: EqualizerState.settings).collectAsStateWithLifecycle()
    val userPresets by (playerViewModel?.eqUserPresets ?: EqualizerState.userPresets).collectAsStateWithLifecycle()
    val rtaFrame by RtaBus.frame.collectAsStateWithLifecycle()
    val companionState by CompanionBridge.state.collectAsStateWithLifecycle()

    var selectedBandId by remember {
        mutableIntStateOf(settings.bands.firstOrNull()?.id ?: 1)
    }
    LaunchedEffect(settings.bands) {
        if (settings.bands.none { it.id == selectedBandId }) {
            selectedBandId = settings.bands.firstOrNull()?.id ?: 1
        }
    }

    var undoDeletedBand by remember { mutableStateOf<EqBand?>(null) }
    var editingNumericParam by remember { mutableStateOf<EditableBandParam?>(null) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var renamingPreset by remember { mutableStateOf<EqPreset?>(null) }

    val selectedBand = settings.bands.firstOrNull { it.id == selectedBandId } ?: settings.bands.firstOrNull()
    val sampleRateHz = EqualizerState.currentSampleRateHz

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NomaBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // ── 1. Top Header Bar + Master Bypass Switch ─────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = EqHorizontalMargin, vertical = 12.dp),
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
                        text = "Audio Engine",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = NomaOnSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = "Equalizer",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (settings.enabled) "On" else "Bypass",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (settings.enabled) NomaOnSurface else NomaOnSurfaceVariant
                    )
                    Switch(
                        checked = settings.enabled,
                        onCheckedChange = { enabled ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            EqualizerState.setEnabled(enabled)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = NomaOnPrimary,
                            checkedTrackColor = NomaOnSurface,
                            uncheckedThumbColor = NomaOnSurfaceVariant,
                            uncheckedTrackColor = NomaSurfaceContainer,
                            uncheckedBorderColor = NomaOutlineVariant.copy(alpha = 0.45f)
                        )
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = EqHorizontalMargin)
                    .padding(top = 2.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // PC Connect routing notice (Section 6 of implementation plan)
                if (companionState.isRoutingToPc) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardStyle.fillBrush)
                            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Playback is routed to PC Connect · On-device EQ applies to local output.",
                            fontSize = 12.sp,
                            color = NomaOnSurfaceVariant
                        )
                    }
                }

                // ── Mode Switcher (Parametric | Graphic) ─────────────────────
                EqModeSwitcherPill(
                    mode = settings.mode,
                    onSelectMode = { mode ->
                        if (settings.mode != mode) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            EqualizerState.setMode(mode)
                        }
                    }
                )

                if (settings.mode == EqMode.GRAPHIC) {
                    // ── 2. 10-Band Graphic EQ Card with Live RTA Backdrop ────
                    GraphicEqualizerCard(
                        cardStyle = cardStyle,
                        settings = settings,
                        rtaFrame = rtaFrame,
                        sampleRateHz = sampleRateHz,
                        onUpdateBandGain = { bandId, gainDb ->
                            if (!settings.enabled) {
                                EqualizerState.setEnabled(true)
                            }
                            EqualizerState.updateGeqBandGain(bandId, gainDb)
                        }
                    )
                } else {
                    // ── 2. Interactive EQ Curve + RTA Graph Card ─────────────
                    EqualizerGraphCard(
                        cardStyle = cardStyle,
                        settings = settings,
                        rtaFrame = rtaFrame,
                        sampleRateHz = sampleRateHz,
                        selectedBandId = selectedBandId,
                        onSelectBand = { id -> selectedBandId = id },
                        onUpdateBand = { id, transform ->
                            if (!settings.enabled) {
                                EqualizerState.setEnabled(true)
                            }
                            EqualizerState.updateBand(id, transform)
                        },
                        onAddBand = { freq, gain ->
                            val addedId = EqualizerState.addBand(freqHz = freq, gainDb = gain)
                            if (addedId != null) {
                                if (!settings.enabled) EqualizerState.setEnabled(true)
                                selectedBandId = addedId
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else {
                                Toast.makeText(
                                    context,
                                    "Maximum ${EqConstants.MAX_BANDS} bands reached",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onDeleteBand = { id ->
                            val removed = EqualizerState.removeBand(id)
                            if (removed != null) {
                                undoDeletedBand = removed
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            } else {
                                Toast.makeText(context, "At least 1 band is required", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )

                    // Undo deleted band banner
                    AnimatedVisibility(
                        visible = undoDeletedBand != null,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        val deleted = undoDeletedBand
                        if (deleted != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(cardStyle.fillBrush)
                                    .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Removed Band ${deleted.id} (${formatFreq(deleted.freqHz)})",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = NomaOnSurface
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Undo",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = NomaOnPrimary,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(NomaOnSurface)
                                            .clickable {
                                                EqualizerState.restoreBand(deleted)
                                                selectedBandId = deleted.id
                                                undoDeletedBand = null
                                            }
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(NomaSurfaceContainer)
                                            .clickable { undoDeletedBand = null },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Dismiss",
                                            tint = NomaOnSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── 3. Selected Band Inspector & Precision Controls ──────
                    if (selectedBand != null) {
                        SelectedBandCard(
                            cardStyle = cardStyle,
                            bands = settings.bands,
                            selectedBand = selectedBand,
                            canAddBand = settings.bands.size < EqConstants.MAX_BANDS,
                            canDeleteBand = settings.bands.size > 1,
                            onSelectBand = { selectedBandId = it },
                            onAddBandQuick = {
                                val addedId = EqualizerState.addBand(freqHz = 1000f, gainDb = 0f)
                                if (addedId != null) selectedBandId = addedId
                            },
                            onUpdateBand = { transform ->
                                EqualizerState.updateBand(selectedBand.id, transform)
                            },
                            onEditNumeric = { param -> editingNumericParam = param },
                            onDeleteBand = {
                                val removed = EqualizerState.removeBand(selectedBand.id)
                                if (removed != null) undoDeletedBand = removed
                            }
                        )
                    }
                }

                // ── 4. RTA Mode & Preamp / Headroom Card ─────────────────────
                AnalyzerAndPreampCard(
                    cardStyle = cardStyle,
                    settings = settings,
                    sampleRateHz = sampleRateHz,
                    onSelectRtaMode = { EqualizerState.setRtaMode(it) },
                    onPreampChange = { auto, manual -> EqualizerState.setPreamp(auto, manual) },
                    onResetFlat = {
                        EqualizerState.resetToFlat()
                        Toast.makeText(context, "Reset all bands to Flat", Toast.LENGTH_SHORT).show()
                    }
                )

                // ── 5. Presets Card (Flat + User Saved Presets) ──────────────
                PresetsSectionCard(
                    cardStyle = cardStyle,
                    activeMode = settings.mode,
                    activePresetId = settings.activePresetId,
                    isFlat = settings.isFlat,
                    userPresets = userPresets,
                    onApplyFlat = { EqualizerState.applyPreset(EqConstants.PRESET_FLAT_ID) },
                    onApplyPreset = { EqualizerState.applyPreset(it.id) },
                    onOpenSaveDialog = { showSavePresetDialog = true },
                    onRenamePreset = { renamingPreset = it },
                    onDeletePreset = { preset ->
                        EqualizerState.deleteUserPreset(preset.id)
                        Toast.makeText(context, "Deleted \"${preset.name}\"", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }

        // Exact numeric input dialog (tap-to-type Freq / Gain / Q)
        val paramToEdit = editingNumericParam
        if (paramToEdit != null && selectedBand != null) {
            val initialText = when (paramToEdit) {
                EditableBandParam.FREQ -> selectedBand.freqHz.roundToInt().toString()
                EditableBandParam.GAIN -> String.format(Locale.US, "%.1f", selectedBand.gainDb)
                EditableBandParam.Q -> String.format(Locale.US, "%.2f", selectedBand.q)
            }
            NumericValueDialog(
                cardStyle = cardStyle,
                title = "Band ${selectedBand.id} · ${paramToEdit.title}",
                unit = paramToEdit.unit,
                rangeHint = paramToEdit.hint,
                initialValue = initialText,
                allowSigned = paramToEdit == EditableBandParam.GAIN,
                onDismiss = { editingNumericParam = null },
                onConfirm = { parsed ->
                    EqualizerState.updateBand(selectedBand.id) { b ->
                        when (paramToEdit) {
                            EditableBandParam.FREQ -> b.copy(freqHz = parsed)
                            EditableBandParam.GAIN -> b.copy(gainDb = parsed)
                            EditableBandParam.Q -> b.copy(q = parsed)
                        }
                    }
                    editingNumericParam = null
                }
            )
        }

        if (showSavePresetDialog) {
            PresetNameDialog(
                cardStyle = cardStyle,
                title = "Save Custom Preset",
                confirmLabel = "Save",
                initialName = "",
                onDismiss = { showSavePresetDialog = false },
                onConfirm = { name ->
                    val saved = EqualizerState.saveUserPreset(name)
                    showSavePresetDialog = false
                    if (saved != null) {
                        Toast.makeText(context, "Saved \"${saved.name}\"", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        val targetRename = renamingPreset
        if (targetRename != null) {
            PresetNameDialog(
                cardStyle = cardStyle,
                title = "Rename Preset",
                confirmLabel = "Rename",
                initialName = targetRename.name,
                onDismiss = { renamingPreset = null },
                onConfirm = { newName ->
                    EqualizerState.renameUserPreset(targetRename.id, newName)
                    renamingPreset = null
                }
            )
        }
    }
}

// ── 2. FabFilter-Style Interactive Graph + Real-Time Analyzer Card ───────────

@Composable
private fun EqualizerGraphCard(
    cardStyle: SurfaceCardStyle,
    settings: EqSettings,
    rtaFrame: RtaFrame,
    sampleRateHz: Int,
    selectedBandId: Int,
    onSelectBand: (Int) -> Unit,
    onUpdateBand: (Int, (EqBand) -> EqBand) -> Unit,
    onAddBand: (freqHz: Float, gainDb: Float) -> Unit,
    onDeleteBand: (Int) -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val freqGrid = remember { EqResponse.logFrequencyGrid(EqResponse.DEFAULT_CURVE_POINTS) }
    val combinedCurveBuf = remember { FloatArray(EqResponse.DEFAULT_CURVE_POINTS) }
    val selectedBandCurveBuf = remember { FloatArray(EqResponse.DEFAULT_CURVE_POINTS) }

    val combinedPath = remember { Path() }
    val combinedFillPath = remember { Path() }
    val bandPath = remember { Path() }
    val bandFillPath = remember { Path() }
    val rtaPostPath = remember { Path() }
    val rtaPostFillPath = remember { Path() }
    val rtaPeakPath = remember { Path() }
    val rtaPrePath = remember { Path() }

    var activeDragBandId by remember { mutableStateOf<Int?>(null) }

    // Keep freshest state references inside pointerInput(Unit) without restarting ongoing drags
    val currentSettings by rememberUpdatedState(settings)
    val currentSelectedId by rememberUpdatedState(selectedBandId)
    val currentOnSelect by rememberUpdatedState(onSelectBand)
    val currentOnUpdate by rememberUpdatedState(onUpdateBand)
    val currentOnAdd by rememberUpdatedState(onAddBand)
    val currentOnDelete by rememberUpdatedState(onDeleteBand)

    val effectivePreampDb = remember(settings.bands, settings.preampAuto, settings.preampManualDb, sampleRateHz) {
        EqResponse.effectivePreampDb(settings, sampleRateHz)
    }

    val labelColorArgb = NomaOnSurfaceVariant.copy(alpha = 0.72f).toArgb()
    val tooltipTextArgb = NomaOnPrimary.toArgb()
    val axisPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 9.5.sp.toPx() }
            typeface = Typeface.MONOSPACE
        }
    }
    val nodeLabelPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 10.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val tooltipPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 10.5.sp.toPx() }
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
    }

    val onSurfaceColor = NomaOnSurface
    val gridLineColor = NomaOutlineVariant.copy(alpha = 0.22f)
    val zeroLineColor = NomaOutlineVariant.copy(alpha = 0.58f)
    val rtaFillTopColor = NomaEqRtaFillTop
    val rtaStrokeColor = NomaEqRtaStroke
    val rtaPreColor = NomaEqRtaPreStroke
    val bandPalette = NomaEqBandColors
    val eqAccent = NomaEqAccent
    val sortedBandIds = remember(settings.bands) {
        IntArray(settings.bands.size) { settings.bands[it].id }.apply { sort() }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(cardStyle.fillBrush)
            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(18.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Subtle graph telemetry header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${settings.bands.size}/${EqConstants.MAX_BANDS} bands  ·  RTA ${settings.rtaMode.label}",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant
            )
            Text(
                text = "Headroom ${formatSignedDb(effectivePreampDb)}",
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant
            )
        }

        // Main Interactive Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(258.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(NomaSurfaceLow)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
        ) {
            val leftPadPx = with(density) { 30.dp.toPx() }
            val rightPadPx = with(density) { 10.dp.toPx() }
            val topPadPx = with(density) { 14.dp.toPx() }
            val bottomPadPx = with(density) { 22.dp.toPx() }
            val hitRadiusPx = with(density) { 24.dp.toPx() } // 48 dp touch target

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        var lastTapTimeMs = 0L
                        var lastTapBandId = -1

                        awaitEachGesture {
                            val plotLeft = leftPadPx
                            val plotRight = (size.width - rightPadPx).coerceAtLeast(plotLeft + 40f)
                            val plotTop = topPadPx
                            val plotBottom = (size.height - bottomPadPx).coerceAtLeast(plotTop + 40f)
                            val plotW = plotRight - plotLeft
                            val plotH = plotBottom - plotTop

                            fun bandNodeOffset(band: EqBand): Offset {
                                val nx = EqResponse.freqToNorm(band.freqHz)
                                val x = plotLeft + nx * plotW
                                val ny = if (band.type.usesGain) {
                                    0.5f - (band.gainDb / (2f * EqConstants.MAX_GAIN_DB))
                                } else {
                                    // Map resonant Q [0.25..8.0] onto vertical position for HP/LP filters
                                    val qNorm = (ln(band.q.coerceIn(0.25f, 8f) / 0.25f) / ln(8f / 0.25f)).toFloat()
                                    0.82f - qNorm * 0.64f
                                }
                                val y = (plotTop + ny * plotH).coerceIn(plotTop, plotBottom)
                                return Offset(x, y)
                            }

                            fun posToFreq(x: Float): Float {
                                val norm = ((x - plotLeft) / plotW).coerceIn(0f, 1f)
                                return EqResponse.normToFreq(norm)
                            }

                            fun posToGain(y: Float): Float {
                                val norm = ((y - plotTop) / plotH).coerceIn(0f, 1f)
                                return ((0.5f - norm) * 2f * EqConstants.MAX_GAIN_DB)
                                    .coerceIn(EqConstants.MIN_GAIN_DB, EqConstants.MAX_GAIN_DB)
                            }

                            fun posToFilterQ(y: Float): Float {
                                val norm = ((0.82f - ((y - plotTop) / plotH)) / 0.64f).coerceIn(0f, 1f)
                                return (0.25 * (8.0 / 0.25).pow(norm.toDouble())).toFloat()
                                    .coerceIn(EqConstants.MIN_Q, EqConstants.MAX_Q)
                            }

                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val downTimeMs = System.currentTimeMillis()
                            val downPos = down.position

                            // Hit-test nearest node (48 dp target)
                            val bandsNow = currentSettings.bands
                            var hitBand: EqBand? = null
                            var bestDist = hitRadiusPx
                            for (b in bandsNow) {
                                val center = bandNodeOffset(b)
                                val dist = hypot(downPos.x - center.x, downPos.y - center.y)
                                if (dist <= bestDist) {
                                    bestDist = dist
                                    hitBand = b
                                }
                            }

                            if (hitBand != null) {
                                val targetId = hitBand.id
                                currentOnSelect(targetId)

                                // Double-tap node -> reset band to 0 dB (or Butterworth Q 0.71 for HP/LP)
                                if (downTimeMs - lastTapTimeMs < 300L && lastTapBandId == targetId) {
                                    lastTapTimeMs = 0L
                                    lastTapBandId = -1
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnUpdate(targetId) { b ->
                                        if (b.type.usesGain) b.copy(gainDb = 0f) else b.copy(q = 0.71f)
                                    }
                                    do {
                                        val ev = awaitPointerEvent()
                                        ev.changes.forEach { it.consume() }
                                    } while (ev.changes.any { it.pressed })
                                    return@awaitEachGesture
                                }
                                lastTapTimeMs = downTimeMs
                                lastTapBandId = targetId

                                var hasDragged = false
                                var longPressHandled = false
                                var wasSnappedZero = abs(hitBand.gainDb) < 0.05f
                                var pinchInitialSpan = 0f
                                var pinchInitialQ = hitBand.q

                                activeDragBandId = targetId
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        event.changes.forEach { it.consume() }
                                        if (pressed.isEmpty()) break

                                        if (pressed.size >= 2) {
                                            hasDragged = true
                                            val p0 = pressed[0].position
                                            val p1 = pressed[1].position
                                            val span = hypot(p1.x - p0.x, p1.y - p0.y).coerceAtLeast(12f)
                                            if (pinchInitialSpan <= 0f) {
                                                pinchInitialSpan = span
                                                val liveB = currentSettings.bands.firstOrNull { it.id == targetId }
                                                pinchInitialQ = liveB?.q ?: 1.0f
                                            } else {
                                                // Spreading fingers widens bell (lower Q); pinching narrows bell (higher Q)
                                                val scale = (pinchInitialSpan / span).coerceIn(0.15f, 6.5f)
                                                val nextQ = (pinchInitialQ * scale).coerceIn(EqConstants.MIN_Q, EqConstants.MAX_Q)
                                                currentOnUpdate(targetId) { it.copy(q = nextQ) }
                                            }
                                        } else {
                                            pinchInitialSpan = 0f
                                            val pos = pressed[0].position
                                            val movedDist = hypot(pos.x - downPos.x, pos.y - downPos.y)
                                            if (movedDist > viewConfiguration.touchSlop * 0.45f) {
                                                hasDragged = true
                                            }

                                            if (!hasDragged && !longPressHandled &&
                                                System.currentTimeMillis() - downTimeMs >= 500L
                                            ) {
                                                longPressHandled = true
                                                lastTapTimeMs = 0L
                                                activeDragBandId = null
                                                currentOnDelete(targetId)
                                            } else if (hasDragged && !longPressHandled) {
                                                val newFreq = posToFreq(pos.x)
                                                val liveBand = currentSettings.bands.firstOrNull { it.id == targetId }
                                                if (liveBand != null) {
                                                    if (liveBand.type.usesGain) {
                                                        val rawGain = posToGain(pos.y)
                                                        val snappedZero = abs(rawGain) < 0.22f
                                                        if (snappedZero && !wasSnappedZero) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                        wasSnappedZero = snappedZero
                                                        val finalGain = if (snappedZero) 0f else rawGain
                                                        currentOnUpdate(targetId) {
                                                            it.copy(freqHz = newFreq, gainDb = finalGain)
                                                        }
                                                    } else {
                                                        val newQ = posToFilterQ(pos.y)
                                                        currentOnUpdate(targetId) {
                                                            it.copy(freqHz = newFreq, q = newQ)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } finally {
                                    activeDragBandId = null
                                }
                            } else {
                                // Empty graph area: 2-finger pinch adjusts selected band's Q; quick single tap adds band
                                var moved = false
                                var usedMultiTouch = false
                                var pinchInitialSpan = 0f
                                var pinchInitialQ = 1.0f

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    event.changes.forEach { it.consume() }
                                    if (pressed.isEmpty()) break

                                    if (pressed.size >= 2) {
                                        usedMultiTouch = true
                                        val selId = currentSelectedId
                                        val p0 = pressed[0].position
                                        val p1 = pressed[1].position
                                        val span = hypot(p1.x - p0.x, p1.y - p0.y).coerceAtLeast(12f)
                                        if (pinchInitialSpan <= 0f) {
                                            pinchInitialSpan = span
                                            pinchInitialQ = currentSettings.bands.firstOrNull { it.id == selId }?.q ?: 1.0f
                                        } else {
                                            val scale = (pinchInitialSpan / span).coerceIn(0.15f, 6.5f)
                                            val nextQ = (pinchInitialQ * scale).coerceIn(EqConstants.MIN_Q, EqConstants.MAX_Q)
                                            currentOnUpdate(selId) { it.copy(q = nextQ) }
                                        }
                                    } else if (!usedMultiTouch) {
                                        val pos = pressed[0].position
                                        if (hypot(pos.x - downPos.x, pos.y - downPos.y) > viewConfiguration.touchSlop) {
                                            moved = true
                                        }
                                    }
                                }

                                val tapDuration = System.currentTimeMillis() - downTimeMs
                                if (!moved && !usedMultiTouch && tapDuration < 320L &&
                                    downPos.x in plotLeft..plotRight && downPos.y in plotTop..plotBottom
                                ) {
                                    val addFreq = posToFreq(downPos.x)
                                    val addGain = posToGain(downPos.y)
                                    currentOnAdd(addFreq, addGain)
                                }
                            }
                        }
                    }
            ) {
                val plotLeft = leftPadPx
                val plotRight = (size.width - rightPadPx).coerceAtLeast(plotLeft + 40f)
                val plotTop = topPadPx
                val plotBottom = (size.height - bottomPadPx).coerceAtLeast(plotTop + 40f)
                val plotW = plotRight - plotLeft
                val plotH = plotBottom - plotTop
                val zeroY = plotTop + plotH * 0.5f

                fun dbToY(db: Float): Float {
                    val norm = 0.5f - (db / (2f * EqConstants.MAX_GAIN_DB))
                    return (plotTop + norm * plotH).coerceIn(plotTop, plotBottom)
                }

                fun rtaDbToY(rtaDb: Float): Float {
                    val clamped = rtaDb.coerceIn(RtaBus.MIN_DB, RtaBus.MAX_DB)
                    val norm = (RtaBus.MAX_DB - clamped) / (RtaBus.MAX_DB - RtaBus.MIN_DB)
                    return (plotTop + norm * plotH).coerceIn(plotTop, plotBottom)
                }

                // 1. Horizontal Gain Grid Lines (-12, -6, 0, +6, +12 dB)
                axisPaint.color = labelColorArgb
                axisPaint.textAlign = Paint.Align.RIGHT
                val dbMarkers = intArrayOf(12, 6, 0, -6, -12)
                for (db in dbMarkers) {
                    val y = dbToY(db.toFloat())
                    drawLine(
                        color = if (db == 0) zeroLineColor else gridLineColor,
                        start = Offset(plotLeft, y),
                        end = Offset(plotRight, y),
                        strokeWidth = if (db == 0) 1.3.dp.toPx() else 0.75.dp.toPx()
                    )
                    val txt = if (db > 0) "+$db" else "$db"
                    drawContext.canvas.nativeCanvas.drawText(
                        txt,
                        plotLeft - 5.dp.toPx(),
                        y + 3.dp.toPx(),
                        axisPaint
                    )
                }

                // 2. Vertical Log-Frequency Grid Lines
                val freqMarkers = listOf(
                    20f to "20",
                    50f to "50",
                    100f to "100",
                    200f to "200",
                    500f to "500",
                    1000f to "1k",
                    2000f to "2k",
                    5000f to "5k",
                    10000f to "10k",
                    20000f to "20k"
                )
                axisPaint.textAlign = Paint.Align.CENTER
                for ((fHz, label) in freqMarkers) {
                    val x = plotLeft + EqResponse.freqToNorm(fHz) * plotW
                    drawLine(
                        color = gridLineColor,
                        start = Offset(x, plotTop),
                        end = Offset(x, plotBottom),
                        strokeWidth = 0.75.dp.toPx()
                    )
                    if (fHz != 20f && fHz != 20000f) {
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            x,
                            size.height - 6.dp.toPx(),
                            axisPaint
                        )
                    }
                }

                // 3. Real-Time Analyzer (Pre-EQ ghost + Post-EQ spectrum + Peak hold)
                val seq = rtaFrame.sequence
                if (settings.rtaMode != RtaMode.OFF && seq >= 0L) {
                    val pts = RtaBus.POINT_COUNT
                    if (settings.rtaMode == RtaMode.PRE_POST) {
                        rtaPrePath.reset()
                        for (i in 0 until pts) {
                            val x = plotLeft + (i.toFloat() / (pts - 1)) * plotW
                            val y = rtaDbToY(rtaFrame.preDb[i])
                            if (i == 0) rtaPrePath.moveTo(x, y) else rtaPrePath.lineTo(x, y)
                        }
                        drawPath(
                            path = rtaPrePath,
                            color = rtaPreColor,
                            style = Stroke(
                                width = 1.1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                            )
                        )
                    }

                    rtaPostPath.reset()
                    rtaPostFillPath.reset()
                    rtaPeakPath.reset()
                    for (i in 0 until pts) {
                        val x = plotLeft + (i.toFloat() / (pts - 1)) * plotW
                        val y = rtaDbToY(rtaFrame.postDb[i])
                        val py = rtaDbToY(rtaFrame.postPeakDb[i])
                        if (i == 0) {
                            rtaPostPath.moveTo(x, y)
                            rtaPostFillPath.moveTo(x, plotBottom)
                            rtaPostFillPath.lineTo(x, y)
                            rtaPeakPath.moveTo(x, py)
                        } else {
                            rtaPostPath.lineTo(x, y)
                            rtaPostFillPath.lineTo(x, y)
                            rtaPeakPath.lineTo(x, py)
                        }
                    }
                    rtaPostFillPath.lineTo(plotRight, plotBottom)
                    rtaPostFillPath.close()

                    drawPath(
                        path = rtaPostFillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(rtaFillTopColor, Color.Transparent),
                            startY = plotTop,
                            endY = plotBottom
                        )
                    )
                    drawPath(
                        path = rtaPostPath,
                        color = rtaStrokeColor,
                        style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = rtaPeakPath,
                        color = rtaStrokeColor.copy(alpha = 0.32f),
                        style = Stroke(width = 0.9.dp.toPx())
                    )
                }

                // 4. Selected Band Individual Response Fill & Bell Outline
                val selBand = settings.bands.firstOrNull { it.id == selectedBandId }
                if (selBand != null && selBand.isEffectivelyActive) {
                    val selColor = eqAccent
                    EqResponse.computeSingleBandCurveDb(selBand, freqGrid, sampleRateHz, selectedBandCurveBuf)
                    bandPath.reset()
                    bandFillPath.reset()
                    for (i in freqGrid.indices) {
                        val x = plotLeft + (i.toFloat() / (freqGrid.size - 1)) * plotW
                        val y = dbToY(selectedBandCurveBuf[i])
                        if (i == 0) {
                            bandPath.moveTo(x, y)
                            bandFillPath.moveTo(x, zeroY)
                            bandFillPath.lineTo(x, y)
                        } else {
                            bandPath.lineTo(x, y)
                            bandFillPath.lineTo(x, y)
                        }
                    }
                    bandFillPath.lineTo(plotRight, zeroY)
                    bandFillPath.close()

                    drawPath(
                        path = bandFillPath,
                        color = selColor.copy(alpha = if (settings.enabled) 0.16f else 0.07f)
                    )
                    drawPath(
                        path = bandPath,
                        color = selColor.copy(alpha = if (settings.enabled) 0.65f else 0.30f),
                        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // 5. Combined Master EQ Response Curve
                EqResponse.computeCombinedCurveDb(
                    bands = settings.bands,
                    frequenciesHz = freqGrid,
                    sampleRateHz = sampleRateHz,
                    preampOffsetDb = 0f,
                    out = combinedCurveBuf
                )
                combinedPath.reset()
                combinedFillPath.reset()
                for (i in freqGrid.indices) {
                    val x = plotLeft + (i.toFloat() / (freqGrid.size - 1)) * plotW
                    val y = dbToY(combinedCurveBuf[i])
                    if (i == 0) {
                        combinedPath.moveTo(x, y)
                        combinedFillPath.moveTo(x, zeroY)
                        combinedFillPath.lineTo(x, y)
                    } else {
                        combinedPath.lineTo(x, y)
                        combinedFillPath.lineTo(x, y)
                    }
                }
                combinedFillPath.lineTo(plotRight, zeroY)
                combinedFillPath.close()

                drawPath(
                    path = combinedFillPath,
                    color = onSurfaceColor.copy(alpha = if (settings.enabled) 0.08f else 0.03f)
                )
                drawPath(
                    path = combinedPath,
                    color = if (settings.enabled) onSurfaceColor else onSurfaceColor.copy(alpha = 0.38f),
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // 6. Draggable Band Nodes
                var draggedBand: EqBand? = null
                var draggedOffset = Offset.Zero
                for (band in settings.bands) {
                    val isSel = band.id == selectedBandId
                    val color = bandColorFor(band.id, sortedBandIds, bandPalette)
                    val nx = EqResponse.freqToNorm(band.freqHz)
                    val x = plotLeft + nx * plotW
                    val ny = if (band.type.usesGain) {
                        0.5f - (band.gainDb / (2f * EqConstants.MAX_GAIN_DB))
                    } else {
                        val qNorm = (ln(band.q.coerceIn(0.25f, 8f) / 0.25f) / ln(8f / 0.25f)).toFloat()
                        0.82f - qNorm * 0.64f
                    }
                    val y = (plotTop + ny * plotH).coerceIn(plotTop, plotBottom)
                    val center = Offset(x, y)
                    if (band.id == activeDragBandId) {
                        draggedBand = band
                        draggedOffset = center
                    }

                    val radius = if (isSel) 11.5.dp.toPx() else 9.dp.toPx()
                    if (isSel) {
                        drawCircle(
                            color = eqAccent.copy(alpha = 0.24f),
                            radius = radius + 5.dp.toPx(),
                            center = center
                        )
                    }

                    if (band.enabled) {
                        drawCircle(
                            color = color,
                            radius = radius,
                            center = center
                        )
                        if (isSel) {
                            drawCircle(
                                color = eqAccent,
                                radius = radius,
                                center = center,
                                style = Stroke(width = 1.6.dp.toPx())
                            )
                        }
                        nodeLabelPaint.color = nodeLabelColorFor(color).toArgb()
                    } else {
                        drawCircle(
                            color = NomaSurfaceContainer,
                            radius = radius,
                            center = center
                        )
                        drawCircle(
                            color = color.copy(alpha = 0.55f),
                            radius = radius,
                            center = center,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                        nodeLabelPaint.color = color.copy(alpha = 0.8f).toArgb()
                    }

                    drawContext.canvas.nativeCanvas.drawText(
                        band.id.toString(),
                        center.x,
                        center.y + 3.5.dp.toPx(),
                        nodeLabelPaint
                    )
                }

                // 7. Live Floating Tooltip Pill While Actively Dragging a Node
                val activeB = draggedBand
                if (activeB != null) {
                    val info = buildString {
                        append(formatFreq(activeB.freqHz))
                        if (activeB.type.usesGain) {
                            append(" · ")
                            append(formatSignedDb(activeB.gainDb))
                        }
                        append(" · Q ")
                        append(String.format(Locale.US, "%.2f", activeB.q))
                    }
                    val pillW = tooltipPaint.measureText(info) + 18.dp.toPx()
                    val pillH = 22.dp.toPx()
                    val pillX = (draggedOffset.x - pillW / 2f).coerceIn(plotLeft, plotRight - pillW)
                    val aboveY = draggedOffset.y - 22.dp.toPx() - pillH
                    val pillY = if (aboveY >= plotTop) aboveY else draggedOffset.y + 20.dp.toPx()

                    drawRoundRect(
                        color = onSurfaceColor.copy(alpha = 0.92f),
                        topLeft = Offset(pillX, pillY),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
                    )
                    tooltipPaint.color = tooltipTextArgb
                    drawContext.canvas.nativeCanvas.drawText(
                        info,
                        pillX + pillW / 2f,
                        pillY + pillH * 0.68f,
                        tooltipPaint
                    )
                }
            }
        }
    }
}

// ── Mode Switcher Pill (Parametric | Graphic) ────────────────────────────────

@Composable
private fun EqModeSwitcherPill(
    mode: EqMode,
    onSelectMode: (EqMode) -> Unit
) {
    val modes = EqMode.entries
    val selectedIndex = modes.indexOf(mode).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(CircleShape)
            .background(NomaSurfaceContainer)
            .border(1.dp, NomaOutlineVariant.copy(alpha = 0.28f), CircleShape)
            .padding(4.dp)
    ) {
        val segWidth = maxWidth / modes.size
        val offset by animateDpAsState(
            targetValue = segWidth * selectedIndex,
            animationSpec = spring(
                stiffness = Spring.StiffnessMediumLow,
                dampingRatio = Spring.DampingRatioNoBouncy
            ),
            label = "eq_mode_pill"
        )

        Box(
            modifier = Modifier
                .offset(x = offset)
                .width(segWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(NomaOnSurface)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            modes.forEach { entry ->
                val isSel = entry == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            onSelectMode(entry)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = entry.label,
                        fontSize = 12.5.sp,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSel) NomaOnPrimary else NomaOnSurfaceVariant
                    )
                }
            }
        }
    }
}

// ── 2b. 10-Band Graphic EQ Card with Embedded Live RTA + Curve ───────────────

@Composable
private fun GraphicEqualizerCard(
    cardStyle: SurfaceCardStyle,
    settings: EqSettings,
    rtaFrame: RtaFrame,
    sampleRateHz: Int,
    onUpdateBandGain: (bandId: Int, gainDb: Float) -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val geqMinFreq = EqConstants.GEQ_FREQUENCIES_HZ.first()
    val geqMaxFreq = EqConstants.GEQ_FREQUENCIES_HZ.last()
    val curveGrid = remember {
        EqResponse.logFrequencyGrid(
            pointCount = EqResponse.DEFAULT_CURVE_POINTS,
            minFreqHz = geqMinFreq,
            maxFreqHz = geqMaxFreq
        )
    }
    val combinedCurveBuf = remember { FloatArray(EqResponse.DEFAULT_CURVE_POINTS) }

    val combinedPath = remember { Path() }
    val combinedFillPath = remember { Path() }
    val rtaPostPath = remember { Path() }
    val rtaPostFillPath = remember { Path() }
    val rtaPeakPath = remember { Path() }
    val rtaPrePath = remember { Path() }

    var activeBandId by remember { mutableStateOf<Int?>(null) }

    val currentSettings by rememberUpdatedState(settings)
    val currentOnUpdate by rememberUpdatedState(onUpdateBandGain)

    val effectivePreampDb = remember(settings.geqBands, settings.preampAuto, settings.preampManualDb, sampleRateHz) {
        EqResponse.effectivePreampDb(settings, sampleRateHz)
    }

    val labelColorArgb = NomaOnSurfaceVariant.copy(alpha = 0.78f).toArgb()
    val tooltipTextArgb = NomaOnPrimary.toArgb()
    val axisPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 9.5.sp.toPx() }
            typeface = Typeface.MONOSPACE
        }
    }
    val tooltipPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 10.5.sp.toPx() }
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
    }

    val onSurfaceColor = NomaOnSurface
    val gridLineColor = NomaOutlineVariant.copy(alpha = 0.22f)
    val zeroLineColor = NomaOutlineVariant.copy(alpha = 0.58f)
    val railColor = NomaOutlineVariant.copy(alpha = 0.30f)
    val rtaFillTopColor = NomaEqRtaFillTop
    val rtaStrokeColor = NomaEqRtaStroke
    val rtaPreColor = NomaEqRtaPreStroke
    val bandPalette = NomaEqBandColors
    val eqAccent = NomaEqAccent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(cardStyle.fillBrush)
            .border(1.dp, cardStyle.borderBrush, RoundedCornerShape(18.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "10-Band  ·  RTA ${settings.rtaMode.label}",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant
            )
            Text(
                text = "Headroom ${formatSignedDb(effectivePreampDb)}",
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(316.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(NomaSurfaceLow)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
        ) {
            val leftPadPx = with(density) { 30.dp.toPx() }
            val rightPadPx = with(density) { 12.dp.toPx() }
            val topPadPx = with(density) { 18.dp.toPx() }
            val bottomPadPx = with(density) { 26.dp.toPx() }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val plotLeft = leftPadPx
                            val plotRight = (size.width - rightPadPx).coerceAtLeast(plotLeft + 40f)
                            val plotTop = topPadPx
                            val plotBottom = (size.height - bottomPadPx).coerceAtLeast(plotTop + 40f)
                            val plotW = plotRight - plotLeft
                            val plotH = plotBottom - plotTop
                            val bandCount = EqConstants.GEQ_FREQUENCIES_HZ.size
                            val colStep = plotW / bandCount.toFloat()

                            fun xToBandIndex(x: Float): Int =
                                ((x - plotLeft) / colStep).toInt().coerceIn(0, bandCount - 1)

                            fun yToGain(y: Float): Float {
                                val norm = ((y - plotTop) / plotH).coerceIn(0f, 1f)
                                return ((0.5f - norm) * 2f * EqConstants.MAX_GAIN_DB)
                                    .coerceIn(EqConstants.MIN_GAIN_DB, EqConstants.MAX_GAIN_DB)
                            }

                            var lastBandIdx = -1
                            var wasSnappedZero = false

                            fun applyPointer(pos: Offset) {
                                val idx = xToBandIndex(pos.x)
                                val band = currentSettings.geqBands.getOrNull(idx) ?: return
                                activeBandId = band.id
                                val rawGain = yToGain(pos.y)
                                val snappedZero = abs(rawGain) < 0.55f
                                if (snappedZero && (!wasSnappedZero || idx != lastBandIdx)) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                lastBandIdx = idx
                                wasSnappedZero = snappedZero
                                val finalGain = if (snappedZero) 0f else rawGain
                                currentOnUpdate(band.id, finalGain)
                            }

                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val initIdx = xToBandIndex(down.position.x)
                            wasSnappedZero = abs(currentSettings.geqBands.getOrNull(initIdx)?.gainDb ?: 0f) < 0.05f
                            lastBandIdx = initIdx
                            applyPointer(down.position)

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.firstOrNull { it.pressed }
                                    event.changes.forEach { it.consume() }
                                    if (pressed == null) break
                                    applyPointer(pressed.position)
                                }
                            } finally {
                                activeBandId = null
                            }
                        }
                    }
            ) {
                val plotLeft = leftPadPx
                val plotRight = (size.width - rightPadPx).coerceAtLeast(plotLeft + 40f)
                val plotTop = topPadPx
                val plotBottom = (size.height - bottomPadPx).coerceAtLeast(plotTop + 40f)
                val plotW = plotRight - plotLeft
                val plotH = plotBottom - plotTop
                val zeroY = plotTop + plotH * 0.5f
                val bandCount = EqConstants.GEQ_FREQUENCIES_HZ.size
                val colStep = plotW / bandCount.toFloat()
                val firstColX = plotLeft + colStep * 0.5f
                val lastColX = plotLeft + colStep * (bandCount - 0.5f)
                val colSpanW = (lastColX - firstColX).coerceAtLeast(1f)

                fun dbToY(db: Float): Float {
                    val norm = 0.5f - (db / (2f * EqConstants.MAX_GAIN_DB))
                    return (plotTop + norm * plotH).coerceIn(plotTop, plotBottom)
                }

                fun rtaDbToY(rtaDb: Float): Float {
                    val clamped = rtaDb.coerceIn(RtaBus.MIN_DB, RtaBus.MAX_DB)
                    val norm = (RtaBus.MAX_DB - clamped) / (RtaBus.MAX_DB - RtaBus.MIN_DB)
                    return (plotTop + norm * plotH).coerceIn(plotTop, plotBottom)
                }

                // 1. Horizontal Gain Grid Lines (+12, +6, 0, -6, -12 dB)
                axisPaint.color = labelColorArgb
                axisPaint.textAlign = Paint.Align.RIGHT
                val dbMarkers = intArrayOf(12, 6, 0, -6, -12)
                for (db in dbMarkers) {
                    val y = dbToY(db.toFloat())
                    drawLine(
                        color = if (db == 0) zeroLineColor else gridLineColor,
                        start = Offset(plotLeft, y),
                        end = Offset(plotRight, y),
                        strokeWidth = if (db == 0) 1.3.dp.toPx() else 0.75.dp.toPx()
                    )
                    val txt = if (db > 0) "+$db" else "$db"
                    drawContext.canvas.nativeCanvas.drawText(
                        txt,
                        plotLeft - 5.dp.toPx(),
                        y + 3.dp.toPx(),
                        axisPaint
                    )
                }

                // 2. Live RTA Spectrum aligned to the 10 octave columns (31 Hz .. 16 kHz)
                if (settings.rtaMode != RtaMode.OFF && rtaFrame.sequence >= 0L) {
                    val pts = RtaBus.POINT_COUNT
                    val minRtaNorm = EqResponse.freqToNorm(geqMinFreq)
                    val maxRtaNorm = EqResponse.freqToNorm(geqMaxFreq)
                    val startIdx = (minRtaNorm * (pts - 1)).toInt().coerceIn(0, pts - 2)
                    val endIdx = (maxRtaNorm * (pts - 1)).toInt().coerceIn(startIdx + 1, pts - 1)
                    val idxSpan = (endIdx - startIdx).toFloat().coerceAtLeast(1f)

                    if (settings.rtaMode == RtaMode.PRE_POST) {
                        rtaPrePath.reset()
                        for (i in startIdx..endIdx) {
                            val t = (i - startIdx) / idxSpan
                            val x = firstColX + t * colSpanW
                            val y = rtaDbToY(rtaFrame.preDb[i])
                            if (i == startIdx) rtaPrePath.moveTo(x, y) else rtaPrePath.lineTo(x, y)
                        }
                        drawPath(
                            path = rtaPrePath,
                            color = rtaPreColor,
                            style = Stroke(
                                width = 1.1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                            )
                        )
                    }

                    rtaPostPath.reset()
                    rtaPostFillPath.reset()
                    rtaPeakPath.reset()
                    for (i in startIdx..endIdx) {
                        val t = (i - startIdx) / idxSpan
                        val x = firstColX + t * colSpanW
                        val y = rtaDbToY(rtaFrame.postDb[i])
                        val py = rtaDbToY(rtaFrame.postPeakDb[i])
                        if (i == startIdx) {
                            rtaPostPath.moveTo(x, y)
                            rtaPostFillPath.moveTo(x, plotBottom)
                            rtaPostFillPath.lineTo(x, y)
                            rtaPeakPath.moveTo(x, py)
                        } else {
                            rtaPostPath.lineTo(x, y)
                            rtaPostFillPath.lineTo(x, y)
                            rtaPeakPath.lineTo(x, py)
                        }
                    }
                    rtaPostFillPath.lineTo(lastColX, plotBottom)
                    rtaPostFillPath.close()

                    drawPath(
                        path = rtaPostFillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(rtaFillTopColor, Color.Transparent),
                            startY = plotTop,
                            endY = plotBottom
                        )
                    )
                    drawPath(
                        path = rtaPostPath,
                        color = rtaStrokeColor,
                        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = rtaPeakPath,
                        color = rtaStrokeColor.copy(alpha = 0.30f),
                        style = Stroke(width = 0.85.dp.toPx())
                    )
                }

                // 3. Combined Summed EQ Response Curve Behind the Faders
                EqResponse.computeCombinedCurveDb(
                    bands = settings.geqBands,
                    frequenciesHz = curveGrid,
                    sampleRateHz = sampleRateHz,
                    preampOffsetDb = 0f,
                    out = combinedCurveBuf
                )
                combinedPath.reset()
                combinedFillPath.reset()
                for (i in curveGrid.indices) {
                    val x = firstColX + (i.toFloat() / (curveGrid.size - 1)) * colSpanW
                    val y = dbToY(combinedCurveBuf[i])
                    if (i == 0) {
                        combinedPath.moveTo(x, y)
                        combinedFillPath.moveTo(x, zeroY)
                        combinedFillPath.lineTo(x, y)
                    } else {
                        combinedPath.lineTo(x, y)
                        combinedFillPath.lineTo(x, y)
                    }
                }
                combinedFillPath.lineTo(lastColX, zeroY)
                combinedFillPath.close()

                drawPath(
                    path = combinedFillPath,
                    color = onSurfaceColor.copy(alpha = if (settings.enabled) 0.07f else 0.03f)
                )
                drawPath(
                    path = combinedPath,
                    color = if (settings.enabled) onSurfaceColor.copy(alpha = 0.72f) else onSurfaceColor.copy(alpha = 0.30f),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // 4. 10 Vertical Fader Columns + Bottom Frequency Labels
                axisPaint.color = labelColorArgb
                axisPaint.textAlign = Paint.Align.CENTER
                var activeBand: EqBand? = null
                var activeOffset = Offset.Zero

                settings.geqBands.forEachIndexed { idx, band ->
                    val x = plotLeft + colStep * (idx + 0.5f)
                    val y = dbToY(band.gainDb)
                    val isDragging = band.id == activeBandId
                    val shade = bandPalette.getOrElse(idx) { onSurfaceColor }

                    // Vertical rail
                    drawLine(
                        color = railColor,
                        start = Offset(x, plotTop),
                        end = Offset(x, plotBottom),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    // Center-out active gain bar
                    if (abs(band.gainDb) > 0.05f) {
                        drawLine(
                            color = if (isDragging) eqAccent else shade.copy(alpha = if (settings.enabled) 0.85f else 0.35f),
                            start = Offset(x, zeroY),
                            end = Offset(x, y),
                            strokeWidth = 3.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Thumb handle
                    val thumbR = if (isDragging) 8.5.dp.toPx() else 6.5.dp.toPx()
                    if (isDragging) {
                        activeBand = band
                        activeOffset = Offset(x, y)
                        drawCircle(
                            color = eqAccent.copy(alpha = 0.24f),
                            radius = thumbR + 5.dp.toPx(),
                            center = Offset(x, y)
                        )
                    }
                    drawCircle(
                        color = if (isDragging) eqAccent else shade,
                        radius = thumbR,
                        center = Offset(x, y)
                    )
                    if (isDragging) {
                        drawCircle(
                            color = onSurfaceColor,
                            radius = thumbR,
                            center = Offset(x, y),
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                    }

                    // Bottom frequency label
                    val freqLabel = EqConstants.GEQ_LABELS.getOrElse(idx) { "${band.freqHz.roundToInt()}" }
                    drawContext.canvas.nativeCanvas.drawText(
                        freqLabel,
                        x,
                        size.height - 7.dp.toPx(),
                        axisPaint
                    )
                }

                // 5. Floating Readout Pill Only While Actively Dragging a Fader
                val dragging = activeBand
                if (dragging != null) {
                    val info = "${formatFreq(dragging.freqHz)} · ${formatSignedDb(dragging.gainDb)}"
                    val pillW = tooltipPaint.measureText(info) + 18.dp.toPx()
                    val pillH = 22.dp.toPx()
                    val pillX = (activeOffset.x - pillW / 2f).coerceIn(plotLeft, plotRight - pillW)
                    val aboveY = activeOffset.y - 18.dp.toPx() - pillH
                    val pillY = if (aboveY >= plotTop) aboveY else activeOffset.y + 18.dp.toPx()

                    drawRoundRect(
                        color = onSurfaceColor.copy(alpha = 0.92f),
                        topLeft = Offset(pillX, pillY),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
                    )
                    tooltipPaint.color = tooltipTextArgb
                    drawContext.canvas.nativeCanvas.drawText(
                        info,
                        pillX + pillW / 2f,
                        pillY + pillH * 0.68f,
                        tooltipPaint
                    )
                }
            }
        }
    }
}

/**
 * Maps bands in ascending [EqBand.id] order (Band 1 -> Band N) smoothly across the full
 * lightest-to-darkest [palette] ramp without modulo wrap-around.
 */
private fun bandColorFor(bandId: Int, sortedBandIds: IntArray, palette: List<Color>): Color {
    if (palette.isEmpty()) return Color.Gray
    if (palette.size == 1 || sortedBandIds.size <= 1) return palette.first()
    var rank = sortedBandIds.binarySearch(bandId)
    if (rank < 0) rank = (bandId - 1).coerceIn(0, sortedBandIds.lastIndex)
    val t = (rank.toFloat() / (sortedBandIds.size - 1).toFloat()).coerceIn(0f, 1f)
    val scaled = t * (palette.size - 1)
    val lo = scaled.toInt().coerceIn(0, palette.lastIndex)
    val hi = (lo + 1).coerceAtMost(palette.lastIndex)
    val frac = (scaled - lo).coerceIn(0f, 1f)
    return lerp(palette[lo], palette[hi], frac)
}

/** Picks ink or white for the band numeral based on the node's luminance. */
private fun nodeLabelColorFor(fill: Color): Color =
    if (fill.luminance() > 0.40f) NomaEqNodeDarkInk else NomaEqNodeLightInk

// ── 3. Selected Band Inspector Card ──────────────────────────────────────────

@Composable
private fun SelectedBandCard(
    cardStyle: SurfaceCardStyle,
    bands: List<EqBand>,
    selectedBand: EqBand,
    canAddBand: Boolean,
    canDeleteBand: Boolean,
    onSelectBand: (Int) -> Unit,
    onAddBandQuick: () -> Unit,
    onUpdateBand: ((EqBand) -> EqBand) -> Unit,
    onEditNumeric: (EditableBandParam) -> Unit,
    onDeleteBand: () -> Unit
) {
    val bandPalette = NomaEqBandColors
    val accent = NomaEqAccent
    val orderedBands = remember(bands) { bands.sortedBy { it.id } }
    val sortedBandIds = remember(orderedBands) {
        IntArray(orderedBands.size) { orderedBands[it].id }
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
        // Band selector strip (1..N + Add button)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            orderedBands.forEach { band ->
                val isSelected = band.id == selectedBand.id
                val dotColor = if (isSelected) accent else bandColorFor(band.id, sortedBandIds, bandPalette)
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) NomaOnSurface else NomaSurfaceContainer)
                        .clickable { onSelectBand(band.id) }
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (band.enabled) dotColor else dotColor.copy(alpha = 0.35f))
                    )
                    Text(
                        text = "${band.id}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) NomaOnPrimary else NomaOnSurface
                    )
                }
            }

            if (canAddBand) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(NomaSurfaceContainer)
                        .clickable(onClick = onAddBandQuick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add band",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        // Band Header + Active Toggle + Delete
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = "Band ${selectedBand.id} · ${selectedBand.type.label}",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = NomaOnSurface
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (selectedBand.enabled) "Active" else "Bypassed",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selectedBand.enabled) NomaOnPrimary else NomaOnSurfaceVariant,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selectedBand.enabled) NomaOnSurface else NomaSurfaceContainer)
                        .clickable { onUpdateBand { it.copy(enabled = !it.enabled) } }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )

                if (canDeleteBand) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(NomaSurfaceContainer)
                            .clickable(onClick = onDeleteBand),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete band",
                            tint = NomaOnSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        // Filter Type Pill Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EqFilterType.entries.forEach { type ->
                val isSelected = selectedBand.type == type
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) NomaOnSurface else NomaSurfaceLow)
                        .border(
                            1.dp,
                            if (isSelected) NomaOnSurface else NomaOutlineVariant.copy(alpha = 0.25f),
                            CircleShape
                        )
                        .clickable { onUpdateBand { it.copy(type = type) } }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = type.shortLabel,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) NomaOnPrimary else NomaOnSurfaceVariant
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.6.dp)
                .background(NomaOutlineVariant.copy(alpha = 0.25f))
        )

        // Parameter 1: Frequency (log slider + fine steppers + tap-to-type)
        val freqNorm = EqResponse.freqToNorm(selectedBand.freqHz)
        BandParameterControlRow(
            label = "Frequency",
            valueText = formatFreq(selectedBand.freqHz),
            sliderValue = freqNorm,
            onSliderChange = { norm ->
                onUpdateBand { it.copy(freqHz = EqResponse.normToFreq(norm)) }
            },
            onStepMinus = {
                val stepped = (selectedBand.freqHz / 1.03f).coerceAtLeast(EqConstants.MIN_FREQ_HZ)
                onUpdateBand { it.copy(freqHz = stepped) }
            },
            onStepPlus = {
                val stepped = (selectedBand.freqHz * 1.03f).coerceAtMost(EqConstants.MAX_FREQ_HZ)
                onUpdateBand { it.copy(freqHz = stepped) }
            },
            onTapValue = { onEditNumeric(EditableBandParam.FREQ) }
        )

        // Parameter 2: Gain (only for Peak / Low Shelf / High Shelf)
        if (selectedBand.type.usesGain) {
            val gainNorm = ((selectedBand.gainDb - EqConstants.MIN_GAIN_DB) /
                (EqConstants.MAX_GAIN_DB - EqConstants.MIN_GAIN_DB)).coerceIn(0f, 1f)
            BandParameterControlRow(
                label = "Gain",
                valueText = formatSignedDb(selectedBand.gainDb),
                sliderValue = gainNorm,
                onSliderChange = { norm ->
                    val raw = EqConstants.MIN_GAIN_DB + norm * (EqConstants.MAX_GAIN_DB - EqConstants.MIN_GAIN_DB)
                    val snapped = if (abs(raw) < 0.15f) 0f else raw
                    onUpdateBand { it.copy(gainDb = snapped) }
                },
                onStepMinus = {
                    val next = ((selectedBand.gainDb - 0.2f) * 10f).roundToInt() / 10f
                    onUpdateBand { it.copy(gainDb = next) }
                },
                onStepPlus = {
                    val next = ((selectedBand.gainDb + 0.2f) * 10f).roundToInt() / 10f
                    onUpdateBand { it.copy(gainDb = next) }
                },
                onTapValue = { onEditNumeric(EditableBandParam.GAIN) }
            )
        }

        // Parameter 3: Q Factor (log-scaled slider 0.1..18)
        val qLogRatio = ln(EqConstants.MAX_Q / EqConstants.MIN_Q)
        val qNorm = (ln(selectedBand.q.coerceIn(EqConstants.MIN_Q, EqConstants.MAX_Q) / EqConstants.MIN_Q) / qLogRatio)
            .coerceIn(0f, 1f)
        BandParameterControlRow(
            label = "Q Factor",
            valueText = String.format(Locale.US, "%.2f", selectedBand.q),
            sliderValue = qNorm,
            onSliderChange = { norm ->
                val qVal = (EqConstants.MIN_Q * (EqConstants.MAX_Q / EqConstants.MIN_Q).pow(norm)).toFloat()
                onUpdateBand { it.copy(q = qVal) }
            },
            onStepMinus = {
                val next = (selectedBand.q - 0.05f).coerceAtLeast(EqConstants.MIN_Q)
                onUpdateBand { it.copy(q = next) }
            },
            onStepPlus = {
                val next = (selectedBand.q + 0.05f).coerceAtMost(EqConstants.MAX_Q)
                onUpdateBand { it.copy(q = next) }
            },
            onTapValue = { onEditNumeric(EditableBandParam.Q) }
        )
    }
}

@Composable
private fun BandParameterControlRow(
    label: String,
    valueText: String,
    sliderValue: Float,
    onSliderChange: (Float) -> Unit,
    onStepMinus: () -> Unit,
    onStepPlus: () -> Unit,
    onTapValue: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(NomaSurfaceContainer)
                        .clickable(onClick = onStepMinus),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "Decrease $label",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(14.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(NomaSurfaceLow)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                        .clickable(onClick = onTapValue)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = valueText,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(NomaSurfaceContainer)
                        .clickable(onClick = onStepPlus),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Increase $label",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Slider(
            value = sliderValue,
            onValueChange = onSliderChange,
            colors = SliderDefaults.colors(
                thumbColor = NomaOnSurface,
                activeTrackColor = NomaOnSurface,
                inactiveTrackColor = NomaSurfaceContainer
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
        )
    }
}

// ── 4. Analyzer & Preamp Headroom Card ───────────────────────────────────────

@Composable
private fun AnalyzerAndPreampCard(
    cardStyle: SurfaceCardStyle,
    settings: EqSettings,
    sampleRateHz: Int,
    onSelectRtaMode: (RtaMode) -> Unit,
    onPreampChange: (auto: Boolean, manualDb: Float) -> Unit,
    onResetFlat: () -> Unit
) {
    val rtaModes = RtaMode.entries
    val selectedRtaIndex = rtaModes.indexOf(settings.rtaMode).coerceAtLeast(0)
    val autoDb = remember(settings.mode, settings.bands, settings.geqBands, sampleRateHz) {
        EqResponse.computeAutoPreampDb(settings.activeBands, sampleRateHz)
    }
    val totalPreampDb = remember(autoDb, settings.preampAuto, settings.preampManualDb) {
        (if (settings.preampAuto) autoDb else 0f) + settings.preampManualDb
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
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Analyzer & Headroom",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface
            )

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NomaSurfaceContainer)
                    .clickable(onClick = onResetFlat)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Reset Flat",
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Reset Flat",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurfaceVariant
                )
            }
        }

        // 3-Way Segmented Pill for RTA Mode (Off | Post-EQ | Pre + Post)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(CircleShape)
                .background(NomaSurfaceContainer)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.28f), CircleShape)
                .padding(4.dp)
        ) {
            val segWidth = maxWidth / rtaModes.size
            val offset by animateDpAsState(
                targetValue = segWidth * selectedRtaIndex,
                animationSpec = spring(
                    stiffness = Spring.StiffnessMediumLow,
                    dampingRatio = Spring.DampingRatioNoBouncy
                ),
                label = "rta_mode_pill"
            )

            Box(
                modifier = Modifier
                    .offset(x = offset)
                    .width(segWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(NomaOnSurface)
            )

            Row(modifier = Modifier.fillMaxSize()) {
                rtaModes.forEach { mode ->
                    val isSel = mode == settings.rtaMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                onSelectRtaMode(mode)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 12.sp,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSel) NomaOnPrimary else NomaOnSurfaceVariant
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.6.dp)
                .background(NomaOutlineVariant.copy(alpha = 0.25f))
        )

        // Auto-Preamp Headroom Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto Headroom",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface
                )
                Text(
                    text = if (settings.preampAuto) {
                        "Compensating ${formatSignedDb(autoDb)} · Total ${formatSignedDb(totalPreampDb)}"
                    } else {
                        "Manual preamp only · Total ${formatSignedDb(totalPreampDb)}"
                    },
                    fontSize = 11.5.sp,
                    color = NomaOnSurfaceVariant
                )
            }

            Switch(
                checked = settings.preampAuto,
                onCheckedChange = { onPreampChange(it, settings.preampManualDb) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = NomaOnPrimary,
                    checkedTrackColor = NomaOnSurface,
                    uncheckedThumbColor = NomaOnSurfaceVariant,
                    uncheckedTrackColor = NomaSurfaceContainer,
                    uncheckedBorderColor = NomaOutlineVariant.copy(alpha = 0.45f)
                )
            )
        }

        // Manual Preamp Trim Slider
        val manualNorm = ((settings.preampManualDb - EqConstants.MIN_PREAMP_DB) /
            (EqConstants.MAX_PREAMP_DB - EqConstants.MIN_PREAMP_DB)).coerceIn(0f, 1f)
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Preamp Trim",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = NomaOnSurfaceVariant
                )
                Text(
                    text = formatSignedDb(settings.preampManualDb),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onPreampChange(settings.preampAuto, 0f) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            Slider(
                value = manualNorm,
                onValueChange = { norm ->
                    val raw = EqConstants.MIN_PREAMP_DB + norm * (EqConstants.MAX_PREAMP_DB - EqConstants.MIN_PREAMP_DB)
                    val snapped = if (abs(raw) < 0.2f) 0f else (raw * 10f).roundToInt() / 10f
                    onPreampChange(settings.preampAuto, snapped)
                },
                colors = SliderDefaults.colors(
                    thumbColor = NomaOnSurface,
                    activeTrackColor = NomaOnSurface,
                    inactiveTrackColor = NomaSurfaceContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
            )
        }
    }
}

// ── 5. Presets Card (Built-In Flat + User Saved Presets) ─────────────────────

@Composable
private fun PresetsSectionCard(
    cardStyle: SurfaceCardStyle,
    activeMode: EqMode,
    activePresetId: String?,
    isFlat: Boolean,
    userPresets: List<EqPreset>,
    onApplyFlat: () -> Unit,
    onApplyPreset: (EqPreset) -> Unit,
    onOpenSaveDialog: () -> Unit,
    onRenamePreset: (EqPreset) -> Unit,
    onDeletePreset: (EqPreset) -> Unit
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Presets",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface
            )

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NomaOnSurface)
                    .clickable(onClick = onOpenSaveDialog)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.BookmarkBorder,
                    contentDescription = "Save Preset",
                    tint = NomaOnPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Save Current",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnPrimary
                )
            }
        }

        // Built-in Flat row + User presets list
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(NomaSurfaceLow)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            val flatSelected = activePresetId == EqConstants.PRESET_FLAT_ID || (activePresetId == null && isFlat)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onApplyFlat)
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Flat (Reference)",
                        fontSize = 13.sp,
                        fontWeight = if (flatSelected) FontWeight.Bold else FontWeight.Medium,
                        color = NomaOnSurface
                    )
                    Text(
                        text = if (activeMode == EqMode.GRAPHIC) {
                            "10 bands · 0.0 dB neutral response"
                        } else {
                            "8 bands · 0.0 dB neutral response"
                        },
                        fontSize = 11.sp,
                        color = NomaOnSurfaceVariant
                    )
                }

                if (flatSelected) {
                    Text(
                        text = "Active",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnPrimary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(NomaOnSurface)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            userPresets.forEach { preset ->
                val isSelected = activePresetId == preset.id
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.6.dp)
                        .background(NomaOutlineVariant.copy(alpha = 0.24f))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onApplyPreset(preset) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = preset.name,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = NomaOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val activeCount = preset.bands.count { it.isEffectivelyActive }
                        Text(
                            text = "${preset.mode.shortLabel} · ${preset.bands.size} bands · $activeCount active",
                            fontSize = 11.sp,
                            color = NomaOnSurfaceVariant
                        )
                    }

                    if (isSelected) {
                        Text(
                            text = "Active",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnPrimary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(NomaOnSurface)
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(NomaSurfaceContainer)
                            .clickable { onRenamePreset(preset) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Rename preset",
                            tint = NomaOnSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(NomaSurfaceContainer)
                            .clickable { onDeletePreset(preset) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete preset",
                            tint = NomaDestructive,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

// ── Dialogs (Numeric Entry + Save / Rename Preset) ───────────────────────────

@Composable
private fun NumericValueDialog(
    cardStyle: SurfaceCardStyle,
    title: String,
    unit: String,
    rangeHint: String,
    initialValue: String,
    allowSigned: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit
) {
    val focusManager = LocalFocusManager.current
    var draft by remember(initialValue) { mutableStateOf(initialValue) }

    fun submit() {
        val parsed = draft.trim().replace(',', '.').toFloatOrNull()
        if (parsed != null && parsed.isFinite()) {
            focusManager.clearFocus()
            onConfirm(parsed)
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
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface
            )
            Text(
                text = if (unit.isNotEmpty()) "Range: $rangeHint $unit" else "Range: $rangeHint",
                fontSize = 12.sp,
                color = NomaOnSurfaceVariant
            )

            OutlinedTextField(
                value = draft,
                onValueChange = { raw ->
                    draft = raw.filter { ch ->
                        ch.isDigit() || ch == '.' || ch == ',' || (allowSigned && (ch == '-' || ch == '+'))
                    }
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface
                ),
                suffix = if (unit.isNotEmpty()) {
                    { Text(unit, fontSize = 12.sp, color = NomaOnSurfaceVariant) }
                } else null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (allowSigned) KeyboardType.Decimal else KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NomaSurfaceLow,
                    unfocusedContainerColor = NomaSurfaceLow,
                    focusedBorderColor = NomaOnSurface,
                    unfocusedBorderColor = NomaOutlineVariant.copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            )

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
                    Text("Cancel", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NomaOnSurface)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(NomaOnSurface)
                        .clickable { submit() }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Apply", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NomaOnPrimary)
                }
            }
        }
    }
}

@Composable
private fun PresetNameDialog(
    cardStyle: SurfaceCardStyle,
    title: String,
    confirmLabel: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var draft by remember(initialName) { mutableStateOf(initialName) }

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
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface
            )

            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = {
                    Text(
                        text = "e.g. HD 600 Warm, IEM Vocal...",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 13.sp,
                        color = NomaOnSurfaceVariant
                    )
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 14.sp,
                    color = NomaOnSurface
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (draft.isNotBlank()) onConfirm(draft)
                }),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NomaSurfaceLow,
                    unfocusedContainerColor = NomaSurfaceLow,
                    focusedBorderColor = NomaOnSurface,
                    unfocusedBorderColor = NomaOutlineVariant.copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            )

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
                    Text("Cancel", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NomaOnSurface)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (draft.isNotBlank()) NomaOnSurface else NomaSurfaceContainer)
                        .clickable(enabled = draft.isNotBlank()) { onConfirm(draft) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = confirmLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (draft.isNotBlank()) NomaOnPrimary else NomaOnSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun formatFreq(freqHz: Float): String =
    if (freqHz >= 1000f) {
        String.format(Locale.US, "%.2f kHz", freqHz / 1000f)
    } else {
        "${freqHz.roundToInt()} Hz"
    }

private fun formatSignedDb(db: Float): String {
    val clean = if (abs(db) < 0.05f) 0f else db
    return if (clean > 0f) {
        String.format(Locale.US, "+%.1f dB", clean)
    } else {
        String.format(Locale.US, "%.1f dB", clean)
    }
}
