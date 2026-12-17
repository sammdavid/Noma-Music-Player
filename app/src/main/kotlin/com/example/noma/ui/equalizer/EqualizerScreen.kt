package com.example.noma.ui.equalizer

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Paint
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import com.example.noma.R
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
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaDestructive
import com.example.noma.ui.theme.NomaEqAccent
import com.example.noma.ui.theme.NomaEqBandColors
import com.example.noma.ui.theme.NomaEqBorder
import com.example.noma.ui.theme.NomaEqHairline
import com.example.noma.ui.theme.NomaEqInk
import com.example.noma.ui.theme.NomaEqNodeDarkInk
import com.example.noma.ui.theme.NomaEqNodeLightInk
import com.example.noma.ui.theme.NomaEqOnInk
import com.example.noma.ui.theme.NomaEqRtaFillTop
import com.example.noma.ui.theme.NomaEqRtaPreStroke
import com.example.noma.ui.theme.NomaEqRtaStroke
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaSurfaceLow
import com.example.noma.ui.theme.NomaSurfaceLowest
import com.example.noma.ui.theme.PlusJakartaSansFamily
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class EditableBandParam(val title: String, val unit: String, val hint: String) {
    FREQ("Frequency", "Hz", "20 – 20000"),
    GAIN("Gain", "dB", "-15.0 – +15.0"),
    Q("Width (Q)", "", "0.10 – 18.00")
}

private val TabularStyle = TextStyle(
    fontFamily = PlusJakartaSansFamily,
    fontFeatureSettings = "tnum"
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun EqualizerScreen(
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    // Force landscape orientation & hide top status bar while this screen is active; restore on exit
    DisposableEffect(context) {
        val activity = context.findActivity()
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val insetsController = activity?.window?.let { win ->
            WindowCompat.getInsetsController(win, win.decorView)
        }
        insetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController?.hide(WindowInsetsCompat.Type.statusBars())
        RtaBus.registerScreenObserver()
        onDispose {
            RtaBus.unregisterScreenObserver()
            insetsController?.show(WindowInsetsCompat.Type.statusBars())
            activity?.requestedOrientation = previousOrientation
        }
    }

    val plusJakartaTypeface = remember(context) {
        ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.DEFAULT
    }

    val settings by (playerViewModel?.eqSettings ?: EqualizerState.settings).collectAsStateWithLifecycle()
    val userPresets by (playerViewModel?.eqUserPresets ?: EqualizerState.userPresets).collectAsStateWithLifecycle()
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
    var pendingDeleteBand by remember { mutableStateOf<EqBand?>(null) }
    var editingNumericParam by remember { mutableStateOf<EditableBandParam?>(null) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var renamingPreset by remember { mutableStateOf<EqPreset?>(null) }

    // Auto-dismiss Undo Band toast after 4 seconds
    LaunchedEffect(undoDeletedBand) {
        if (undoDeletedBand != null) {
            delay(4_000L)
            undoDeletedBand = null
        }
    }

    val selectedBand = settings.bands.firstOrNull { it.id == selectedBandId } ?: settings.bands.firstOrNull()
    val sampleRateHz = EqualizerState.currentSampleRateHz

    val activePresetLabel = remember(settings.activePresetId, settings.isFlat, userPresets) {
        when {
            settings.activePresetId == EqConstants.PRESET_FLAT_ID -> "Flat (Reference)"
            settings.activePresetId != null ->
                userPresets.firstOrNull { it.id == settings.activePresetId }?.name ?: "Custom"
            settings.isFlat -> "Flat (Reference)"
            else -> "Custom"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NomaBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ── Shared Top Bar (Both PEQ & GEQ) ──────────────────────────────
            EqualizerTopBar(
                activeMode = settings.mode,
                activePresetLabel = activePresetLabel,
                activePresetId = settings.activePresetId,
                isFlat = settings.isFlat,
                isRoutingToPc = companionState.isRoutingToPc,
                userPresets = userPresets,
                onBack = onBack,
                onSelectMode = { mode ->
                    if (settings.mode != mode) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        EqualizerState.setMode(mode)
                    }
                },
                onApplyFlat = { EqualizerState.applyPreset(EqConstants.PRESET_FLAT_ID) },
                onApplyPreset = { EqualizerState.applyPreset(it.id) },
                onRenamePreset = { renamingPreset = it },
                onDeletePreset = { preset ->
                    EqualizerState.deleteUserPreset(preset.id)
                    Toast.makeText(context, "Deleted \"${preset.name}\"", Toast.LENGTH_SHORT).show()
                }
            )

            // ── Main Content Area + Bottom Control Strip ─────────────────────
            if (settings.mode == EqMode.PARAMETRIC) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    // Left/Center: Graph Header Bar (zero overlap) + Interactive PEQ Graph Canvas
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(NomaSurfaceLowest)
                    ) {
                        GraphHeaderBar(
                            eqEnabled = settings.enabled,
                            rtaMode = settings.rtaMode,
                            onToggleEq = { enabled ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                EqualizerState.setEnabled(enabled)
                            },
                            onSelectRtaMode = { mode ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                EqualizerState.setRtaMode(mode)
                            }
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            PeqGraphCanvas(
                                settings = settings,
                                sampleRateHz = sampleRateHz,
                                selectedBandId = selectedBandId,
                                typeface = plusJakartaTypeface,
                                onSelectBand = { selectedBandId = it },
                                onUpdateBand = { id, transform ->
                                    if (!settings.enabled) EqualizerState.setEnabled(true)
                                    EqualizerState.updateBand(id, transform)
                                },
                                onRequestDeleteBand = { id ->
                                    if (settings.bands.size <= 1) {
                                        Toast.makeText(context, "At least 1 band is required", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val target = settings.bands.firstOrNull { it.id == id }
                                        if (target != null) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            pendingDeleteBand = target
                                        }
                                    }
                                }
                            )

                            val deleted = undoDeletedBand
                            if (deleted != null) {
                                UndoBandToast(
                                    band = deleted,
                                    onUndo = {
                                        EqualizerState.restoreBand(deleted)
                                        selectedBandId = deleted.id
                                        undoDeletedBand = null
                                    },
                                    onDismiss = { undoDeletedBand = null },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 26.dp)
                                )
                            }
                        }
                    }

                    // Hairline divider between Graph and Band Selector
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(1.dp)
                            .background(NomaEqHairline)
                    )

                    // Right Column: Band Selector with per-band On/Off switches (long-press row to delete)
                    PeqBandSelectorColumn(
                        bands = settings.bands,
                        selectedBandId = selectedBandId,
                        canAddBand = settings.bands.size < EqConstants.MAX_BANDS,
                        onSelectBand = { selectedBandId = it },
                        onToggleBandEnabled = { bandId, enabled ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            EqualizerState.updateBand(bandId) { it.copy(enabled = enabled) }
                        },
                        onAddBand = {
                            val addedId = EqualizerState.addBand(freqHz = 1000f, gainDb = 0f)
                            if (addedId != null) {
                                if (!settings.enabled) EqualizerState.setEnabled(true)
                                selectedBandId = addedId
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onRequestDeleteBand = { band ->
                            if (settings.bands.size <= 1) {
                                Toast.makeText(context, "At least 1 band is required", Toast.LENGTH_SHORT).show()
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                pendingDeleteBand = band
                            }
                        }
                    )
                }

                // Hairline top border above bottom strip
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(NomaEqHairline)
                )

                // Compact Single-Row PEQ Bottom Control Strip (Acronym Shape + Half-Donuts + Preamp + Actions)
                if (selectedBand != null) {
                    PeqBottomControlStrip(
                        selectedBand = selectedBand,
                        settings = settings,
                        onUpdateBand = { transform ->
                            if (!settings.enabled) EqualizerState.setEnabled(true)
                            EqualizerState.updateBand(selectedBand.id, transform)
                        },
                        onEditNumeric = { param -> editingNumericParam = param },
                        onPreampChange = { auto, manual -> EqualizerState.setPreamp(auto, manual) },
                        onResetFlat = {
                            EqualizerState.resetToFlat()
                            Toast.makeText(context, "Reset PEQ to Flat", Toast.LENGTH_SHORT).show()
                        },
                        onOpenSavePreset = { showSavePresetDialog = true }
                    )
                }
            } else {
                // ── Mode 2: GEQ (Full-Width 10-Band Graphic Equalizer) ───────
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(NomaSurfaceLowest)
                ) {
                    GraphHeaderBar(
                        eqEnabled = settings.enabled,
                        rtaMode = settings.rtaMode,
                        onToggleEq = { enabled ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            EqualizerState.setEnabled(enabled)
                        },
                        onSelectRtaMode = { mode ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            EqualizerState.setRtaMode(mode)
                        }
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        GeqGraphCanvas(
                            settings = settings,
                            sampleRateHz = sampleRateHz,
                            typeface = plusJakartaTypeface,
                            onUpdateBandGain = { bandId, gainDb ->
                                if (!settings.enabled) EqualizerState.setEnabled(true)
                                EqualizerState.updateGeqBandGain(bandId, gainDb)
                            }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(NomaEqHairline)
                )

                GeqBottomControlStrip(
                    settings = settings,
                    onPreampChange = { auto, manual -> EqualizerState.setPreamp(auto, manual) },
                    onResetFlat = {
                        EqualizerState.resetToFlat()
                        Toast.makeText(context, "Reset GEQ to Flat", Toast.LENGTH_SHORT).show()
                    },
                    onOpenSavePreset = { showSavePresetDialog = true }
                )
            }
        }

        // Exact numeric entry dialog for PEQ knobs
        val paramToEdit = editingNumericParam
        if (paramToEdit != null && selectedBand != null) {
            val initialText = when (paramToEdit) {
                EditableBandParam.FREQ -> selectedBand.freqHz.roundToInt().toString()
                EditableBandParam.GAIN -> String.format(Locale.US, "%.1f", selectedBand.gainDb)
                EditableBandParam.Q -> String.format(Locale.US, "%.2f", selectedBand.q)
            }
            NumericValueDialog(
                title = "Band ${String.format(Locale.US, "%02d", selectedBand.id)} / ${paramToEdit.title}",
                unit = paramToEdit.unit,
                rangeHint = paramToEdit.hint,
                initialValue = initialText,
                allowSigned = paramToEdit == EditableBandParam.GAIN,
                onDismiss = { editingNumericParam = null },
                onConfirm = { parsed ->
                    if (!settings.enabled) EqualizerState.setEnabled(true)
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
                title = "Save Preset",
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

        val bandToDelete = pendingDeleteBand
        if (bandToDelete != null) {
            DeleteBandConfirmDialog(
                band = bandToDelete,
                onDismiss = { pendingDeleteBand = null },
                onConfirmDelete = {
                    val removed = EqualizerState.removeBand(bandToDelete.id)
                    pendingDeleteBand = null
                    if (removed != null) {
                        undoDeletedBand = removed
                    }
                }
            )
        }
    }
}

// ── Shared Top Bar ───────────────────────────────────────────────────────────

@Composable
private fun EqualizerTopBar(
    activeMode: EqMode,
    activePresetLabel: String,
    activePresetId: String?,
    isFlat: Boolean,
    isRoutingToPc: Boolean,
    userPresets: List<EqPreset>,
    onBack: () -> Unit,
    onSelectMode: (EqMode) -> Unit,
    onApplyFlat: () -> Unit,
    onApplyPreset: (EqPreset) -> Unit,
    onRenamePreset: (EqPreset) -> Unit,
    onDeletePreset: (EqPreset) -> Unit
) {
    var presetMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NomaBackground)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .padding(horizontal = 12.dp)
        ) {
            // Left: Back arrow + NOMA / Equalizer breadcrumb
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = NomaEqInk,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "NOMA",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = NomaOnSurfaceVariant
                    )
                    Text(
                        text = "/",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = NomaEqBorder
                    )
                    Text(
                        text = "Equalizer",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaEqInk
                    )
                }

                if (isRoutingToPc) {
                    Text(
                        text = "LOCAL EQ",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.4.sp,
                        color = NomaOnSurfaceVariant,
                        modifier = Modifier
                            .border(1.dp, NomaEqBorder, RoundedCornerShape(3.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            // Center: Underlined PEQ | GEQ text tab switcher
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                EqMode.entries.forEach { mode ->
                    val isSelected = mode == activeMode
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelectMode(mode) }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.shortLabel,
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 12.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.6.sp,
                            color = if (isSelected) NomaEqInk else NomaOnSurfaceVariant
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .width(34.dp)
                                    .height(2.dp)
                                    .background(NomaEqInk)
                            )
                        }
                    }
                }
            }

            // Right: Preset selector dropdown
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                Row(
                    modifier = Modifier
                        .height(26.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(NomaSurfaceLowest)
                        .border(1.dp, NomaEqBorder, RoundedCornerShape(4.dp))
                        .clickable { presetMenuExpanded = true }
                        .padding(start = 9.dp, end = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = activePresetLabel,
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = NomaEqInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 156.dp)
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Select preset",
                        tint = NomaOnSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }

                DropdownMenu(
                    expanded = presetMenuExpanded,
                    onDismissRequest = { presetMenuExpanded = false },
                    modifier = Modifier
                        .background(NomaSurfaceLowest)
                        .border(1.dp, NomaEqBorder, RoundedCornerShape(4.dp))
                        .widthIn(min = 210.dp)
                ) {
                    val flatSelected = activePresetId == EqConstants.PRESET_FLAT_ID || (activePresetId == null && isFlat)
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Flat (Reference)",
                                    fontFamily = PlusJakartaSansFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = NomaEqInk
                                )
                                if (flatSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = NomaEqInk,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        },
                        onClick = {
                            presetMenuExpanded = false
                            onApplyFlat()
                        }
                    )

                    userPresets.forEach { preset ->
                        val isSel = activePresetId == preset.id
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .height(0.75.dp)
                                .background(NomaEqHairline)
                        )
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = preset.name,
                                            fontFamily = PlusJakartaSansFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = NomaEqInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = preset.mode.shortLabel,
                                            fontFamily = PlusJakartaSansFamily,
                                            fontSize = 9.5.sp,
                                            color = NomaOnSurfaceVariant
                                        )
                                    }
                                    if (isSel) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = NomaEqInk,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .clickable {
                                                presetMenuExpanded = false
                                                onRenamePreset(preset)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Rename",
                                            tint = NomaOnSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .clickable {
                                                presetMenuExpanded = false
                                                onDeletePreset(preset)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Delete",
                                            tint = NomaDestructive,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            },
                            onClick = {
                                presetMenuExpanded = false
                                onApplyPreset(preset)
                            }
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(NomaEqHairline)
        )
    }
}

// ── Shared Graph Header Bar (Sits Above Visualizer — Zero Overlap) ───────────

@Composable
private fun GraphHeaderBar(
    eqEnabled: Boolean,
    rtaMode: RtaMode,
    onToggleEq: (Boolean) -> Unit,
    onSelectRtaMode: (RtaMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .padding(start = 32.dp, end = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Compact rectangular EQ On/Off toggle (aligned with graph left border)
        Row(
            modifier = Modifier
                .height(24.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(NomaBackground)
                .border(1.dp, NomaEqBorder, RoundedCornerShape(4.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onToggleEq(!eqEnabled) }
                .padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "EQ",
                style = TextStyle(
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 10.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                color = if (eqEnabled) NomaEqInk else NomaOnSurfaceVariant
            )
            RectangularToggleSwitch(
                checked = eqEnabled,
                onCheckedChange = onToggleEq,
                width = 26.dp,
                height = 14.dp
            )
        }

        // Right: Segmented analyzer toggle (Off | Post | Pre + Post, aligned with graph right border)
        Row(
            modifier = Modifier
                .height(24.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(NomaBackground)
                .border(1.dp, NomaEqBorder, RoundedCornerShape(4.dp))
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val labels = listOf(
                RtaMode.OFF to "Off",
                RtaMode.POST to "Post",
                RtaMode.PRE_POST to "Pre + Post"
            )
            labels.forEach { (mode, label) ->
                val isSelected = rtaMode == mode
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.5.dp))
                        .background(if (isSelected) NomaEqInk else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelectRtaMode(mode) }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = TextStyle(
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 10.sp,
                            lineHeight = 10.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        color = if (isSelected) NomaEqOnInk else NomaOnSurfaceVariant
                    )
                }
            }
        }
    }
}

// ── Mode 1: PEQ Interactive Graph Canvas ─────────────────────────────────────

@Composable
private fun PeqGraphCanvas(
    settings: EqSettings,
    sampleRateHz: Int,
    selectedBandId: Int,
    typeface: Typeface,
    onSelectBand: (Int) -> Unit,
    onUpdateBand: (Int, (EqBand) -> EqBand) -> Unit,
    onRequestDeleteBand: (Int) -> Unit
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

    val rtaState = rememberRtaRenderState(settings.rtaMode != RtaMode.OFF)
    // Cached curves: recomputed only when bands / sample rate change, never per frame
    remember(settings.bands, sampleRateHz) {
        EqResponse.computeCombinedCurveDb(settings.bands, freqGrid, sampleRateHz, 0f, combinedCurveBuf)
        Unit
    }
    val cachedSelBand = settings.bands.firstOrNull { it.id == selectedBandId }
    remember(cachedSelBand, sampleRateHz) {
        if (cachedSelBand != null) {
            EqResponse.computeSingleBandCurveDb(cachedSelBand, freqGrid, sampleRateHz, selectedBandCurveBuf)
        }
        Unit
    }

    val currentSettings by rememberUpdatedState(settings)
    val currentSelectedId by rememberUpdatedState(selectedBandId)
    val currentOnSelect by rememberUpdatedState(onSelectBand)
    val currentOnUpdate by rememberUpdatedState(onUpdateBand)
    val currentOnRequestDelete by rememberUpdatedState(onRequestDeleteBand)

    val labelColorArgb = NomaOnSurfaceVariant.copy(alpha = 0.78f).toArgb()
    val tooltipTextArgb = NomaEqOnInk.toArgb()

    val axisPaint = remember(density, typeface) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 9.sp.toPx() }
            this.typeface = typeface
            fontFeatureSettings = "tnum"
        }
    }
    val nodeLabelPaint = remember(density, typeface) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 9.5.sp.toPx() }
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            textAlign = Paint.Align.CENTER
        }
    }
    val tooltipPaint = remember(density, typeface) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 10.sp.toPx() }
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            textAlign = Paint.Align.CENTER
        }
    }

    val inkColor = NomaEqInk
    val gridLineColor = NomaEqHairline
    val zeroLineColor = NomaEqBorder
    val rtaFillTopColor = NomaEqRtaFillTop
    val rtaStrokeColor = NomaEqRtaStroke
    val rtaPreColor = NomaEqRtaPreStroke
    val bandPalette = NomaEqBandColors
    val eqAccent = NomaEqAccent
    val surfaceLowest = NomaSurfaceLowest
    val sortedBandIds = remember(settings.bands) {
        IntArray(settings.bands.size) { settings.bands[it].id }.apply { sort() }
    }

    val leftPadPx = with(density) { 32.dp.toPx() }
    val rightPadPx = with(density) { 12.dp.toPx() }
    val topPadPx = with(density) { 11.dp.toPx() }
    val bottomPadPx = with(density) { 22.dp.toPx() }
    val hitRadiusPx = with(density) { 22.dp.toPx() }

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
                            val qNorm = ln(band.q.coerceIn(0.25f, 8f) / 0.25f) / ln(8f / 0.25f)
                            0.82f - qNorm * 0.64f
                        }
                        val y = (plotTop + ny * plotH).coerceIn(plotTop, plotBottom)
                        return Offset(x, y)
                    }

                    fun posToFreq(x: Float): Float =
                        EqResponse.normToFreq(((x - plotLeft) / plotW).coerceIn(0f, 1f))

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
                                        currentOnRequestDelete(targetId)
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
                        var pinchInitialSpan = 0f
                        var pinchInitialQ = 1.0f

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            event.changes.forEach { it.consume() }
                            if (pressed.isEmpty()) break

                            if (pressed.size >= 2) {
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
                            }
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
        rtaState.tick // subscribe draw (not recomposition) to per-frame spectrum updates

        fun dbToY(db: Float): Float {
            val norm = 0.5f - (db / (2f * EqConstants.MAX_GAIN_DB))
            return (plotTop + norm * plotH).coerceIn(plotTop, plotBottom)
        }

        fun rtaDbToY(rtaDb: Float): Float {
            val clamped = rtaDb.coerceIn(RtaBus.MIN_DB, RtaBus.MAX_DB)
            val norm = (RtaBus.MAX_DB - clamped) / (RtaBus.MAX_DB - RtaBus.MIN_DB)
            return (plotTop + norm * plotH).coerceIn(plotTop, plotBottom)
        }

        // 1. Horizontal Gain Grid Lines (+15, +10, +5, 0, -5, -10, -15 dB) + Plot Border Frame
        axisPaint.color = labelColorArgb
        axisPaint.textAlign = Paint.Align.RIGHT
        val axisCenterOffset = -(axisPaint.ascent() + axisPaint.descent()) * 0.5f
        val dbMarkers = intArrayOf(15, 10, 5, 0, -5, -10, -15)
        for (db in dbMarkers) {
            val y = dbToY(db.toFloat())
            drawLine(
                color = if (db == 0) zeroLineColor else gridLineColor,
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = if (db == 0) 1.dp.toPx() else 0.75.dp.toPx()
            )
            val txt = if (db > 0) "+$db" else "$db"
            drawContext.canvas.nativeCanvas.drawText(
                txt,
                plotLeft - 6.dp.toPx(),
                y + axisCenterOffset,
                axisPaint
            )
        }

        // Crisp 1dp plot frame (including left border separating Y-axis labels from graph)
        drawRect(
            color = zeroLineColor,
            topLeft = Offset(plotLeft, plotTop),
            size = Size(plotW, plotH),
            style = Stroke(width = 1.dp.toPx())
        )

        // 2. Vertical Log-Frequency Grid Lines (20 Hz .. 20 kHz)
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
                    plotBottom + bottomPadPx * 0.52f + axisCenterOffset,
                    axisPaint
                )
            }
        }

        // 3. Real-Time Analyzer (Post-EQ fill & curve + Peak hold + Foreground Pre-EQ ghost)
        if (settings.rtaMode != RtaMode.OFF && rtaState.hasData) {
            val pts = RtaBus.POINT_COUNT
            buildSmoothRtaPath(
                valuesDb = rtaState.post,
                startIdx = 0,
                endIdx = pts - 1,
                startX = plotLeft,
                spanW = plotW,
                dbToY = ::rtaDbToY,
                strokePath = rtaPostPath,
                fillPath = rtaPostFillPath,
                fillBaselineY = plotBottom
            )
            buildSmoothRtaPath(
                valuesDb = rtaState.peak,
                startIdx = 0,
                endIdx = pts - 1,
                startX = plotLeft,
                spanW = plotW,
                dbToY = ::rtaDbToY,
                strokePath = rtaPeakPath
            )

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
                style = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = rtaPeakPath,
                color = rtaStrokeColor.copy(alpha = 0.28f),
                style = Stroke(width = 0.8.dp.toPx())
            )

            if (settings.rtaMode == RtaMode.PRE_POST) {
                buildSmoothRtaPath(
                    valuesDb = rtaState.pre,
                    startIdx = 0,
                    endIdx = pts - 1,
                    startX = plotLeft,
                    spanW = plotW,
                    dbToY = ::rtaDbToY,
                    strokePath = rtaPrePath
                )
                drawPath(
                    path = rtaPrePath,
                    color = rtaPreColor,
                    style = Stroke(
                        width = 1.35.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )
                )
            }
        }

        // 4. Selected Band Individual Response Curve
        val selBand = settings.bands.firstOrNull { it.id == selectedBandId }
        if (selBand != null && selBand.isEffectivelyActive) {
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
                color = eqAccent.copy(alpha = if (settings.enabled) 0.08f else 0.03f)
            )
            drawPath(
                path = bandPath,
                color = eqAccent.copy(alpha = if (settings.enabled) 0.42f else 0.18f),
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                )
            )
        }

        // 5. Combined Master EQ Response Curve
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
            color = inkColor.copy(alpha = if (settings.enabled) 0.07f else 0.025f)
        )
        drawPath(
            path = combinedPath,
            color = if (settings.enabled) inkColor else inkColor.copy(alpha = 0.34f),
            style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // 6. Draggable Band Nodes
        var draggedBand: EqBand? = null
        var draggedOffset = Offset.Zero
        for (band in settings.bands) {
            val isSel = band.id == selectedBandId
            val color = if (isSel) inkColor else bandColorFor(band.id, sortedBandIds, bandPalette)
            val nx = EqResponse.freqToNorm(band.freqHz)
            val x = plotLeft + nx * plotW
            val ny = if (band.type.usesGain) {
                0.5f - (band.gainDb / (2f * EqConstants.MAX_GAIN_DB))
            } else {
                val qNorm = ln(band.q.coerceIn(0.25f, 8f) / 0.25f) / ln(8f / 0.25f)
                0.82f - qNorm * 0.64f
            }
            val y = (plotTop + ny * plotH).coerceIn(plotTop, plotBottom)
            val center = Offset(x, y)
            if (band.id == activeDragBandId) {
                draggedBand = band
                draggedOffset = center
            }

            val radius = if (isSel) 10.5.dp.toPx() else 8.5.dp.toPx()
            if (isSel) {
                drawCircle(
                    color = inkColor.copy(alpha = 0.14f),
                    radius = radius + 4.5.dp.toPx(),
                    center = center
                )
            }

            if (band.enabled) {
                drawCircle(color = color, radius = radius, center = center)
                if (isSel) {
                    drawCircle(
                        color = surfaceLowest,
                        radius = radius + 1.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
                nodeLabelPaint.color = nodeLabelColorFor(color).toArgb()
            } else {
                drawCircle(color = surfaceLowest, radius = radius, center = center)
                drawCircle(
                    color = color.copy(alpha = 0.55f),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 1.25.dp.toPx())
                )
                nodeLabelPaint.color = color.copy(alpha = 0.78f).toArgb()
            }

            val nodeCenterOffset = -(nodeLabelPaint.ascent() + nodeLabelPaint.descent()) * 0.5f
            drawContext.canvas.nativeCanvas.drawText(
                band.id.toString(),
                center.x,
                center.y + nodeCenterOffset,
                nodeLabelPaint
            )
        }

        // 7. Live Floating Readout Tooltip While Dragging
        val activeB = draggedBand
        if (activeB != null) {
            val info = buildString {
                append(formatFreq(activeB.freqHz))
                if (activeB.type.usesGain) {
                    append("  ")
                    append(formatSignedDb(activeB.gainDb))
                }
                append("  Q ")
                append(String.format(Locale.US, "%.2f", activeB.q))
            }
            val pillW = tooltipPaint.measureText(info) + 16.dp.toPx()
            val pillH = 20.dp.toPx()
            val pillX = (draggedOffset.x - pillW / 2f).coerceIn(plotLeft, plotRight - pillW)
            val aboveY = draggedOffset.y - 18.dp.toPx() - pillH
            val pillY = if (aboveY >= plotTop) aboveY else draggedOffset.y + 18.dp.toPx()

            drawRoundRect(
                color = inkColor.copy(alpha = 0.94f),
                topLeft = Offset(pillX, pillY),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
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

// ── Mode 1: Right Column Band Selector ───────────────────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PeqBandSelectorColumn(
    bands: List<EqBand>,
    selectedBandId: Int,
    canAddBand: Boolean,
    onSelectBand: (Int) -> Unit,
    onToggleBandEnabled: (Int, Boolean) -> Unit,
    onAddBand: () -> Unit,
    onRequestDeleteBand: (EqBand) -> Unit
) {
    val orderedBands = remember(bands) { bands.sortedBy { it.id } }

    Column(
        modifier = Modifier
            .width(116.dp)
            .fillMaxHeight()
            .background(NomaBackground)
    ) {
        // Header: Bands (N/10) — height matches GraphHeaderBar (34.dp) for clean horizontal alignment
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Bands",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaEqInk
            )
            Text(
                text = "${bands.size}/${EqConstants.MAX_BANDS}",
                style = TabularStyle,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(NomaEqHairline)
        )

        // Hairline-divided scrollable vertical band list (band number + consistent on/off switch)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            orderedBands.forEach { band ->
                val isSelected = band.id == selectedBandId
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .background(if (isSelected) NomaSurfaceContainer else Color.Transparent)
                        .combinedClickable(
                            onClick = { onSelectBand(band.id) },
                            onLongClick = { onRequestDeleteBand(band) }
                        )
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(NomaEqInk)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = String.format(Locale.US, "%02d", band.id),
                            style = TabularStyle,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (band.enabled) {
                                NomaEqInk
                            } else {
                                NomaOnSurfaceVariant.copy(alpha = 0.55f)
                            }
                        )

                        RectangularToggleSwitch(
                            checked = band.enabled,
                            onCheckedChange = { enabled -> onToggleBandEnabled(band.id, enabled) },
                            width = 26.dp,
                            height = 14.dp
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(NomaEqHairline)
                )
            }
        }

        // Bottom action: + Add Band
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(NomaEqHairline)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .background(NomaSurfaceLowest)
                .clickable(enabled = canAddBand, onClick = onAddBand)
                .alpha(if (canAddBand) 1f else 0.4f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Add Band",
                tint = NomaEqInk,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = "Add Band",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaEqInk
            )
        }
    }
}

// ── Mode 1: PEQ Compact Single-Row Bottom Control Strip ──────────────────────

@Composable
private fun PeqBottomControlStrip(
    selectedBand: EqBand,
    settings: EqSettings,
    onUpdateBand: ((EqBand) -> EqBand) -> Unit,
    onEditNumeric: (EditableBandParam) -> Unit,
    onPreampChange: (auto: Boolean, manualDb: Float) -> Unit,
    onResetFlat: () -> Unit,
    onOpenSavePreset: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var shapeMenuExpanded by remember { mutableStateOf(false) }

    val gainNorm = ((selectedBand.gainDb - EqConstants.MIN_GAIN_DB) /
        (EqConstants.MAX_GAIN_DB - EqConstants.MIN_GAIN_DB)).coerceIn(0f, 1f)
    val freqNorm = EqResponse.freqToNorm(selectedBand.freqHz)
    val qLogRatio = ln(EqConstants.MAX_Q / EqConstants.MIN_Q)
    val qNorm = (ln(selectedBand.q.coerceIn(EqConstants.MIN_Q, EqConstants.MAX_Q) / EqConstants.MIN_Q) / qLogRatio)
        .coerceIn(0f, 1f)
    val preampNorm = preampDbToNorm(settings.preampManualDb)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(NomaBackground)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Compact Shape acronym dropdown (no "SHAPE" label text)
        Box {
            Row(
                modifier = Modifier
                    .height(28.dp)
                    .widthIn(min = 68.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(NomaSurfaceLowest)
                    .border(1.dp, NomaEqBorder, RoundedCornerShape(4.dp))
                    .clickable { shapeMenuExpanded = true }
                    .padding(start = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = selectedBand.type.acronym,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaEqInk
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Filter shape",
                    tint = NomaOnSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
            }

            DropdownMenu(
                expanded = shapeMenuExpanded,
                onDismissRequest = { shapeMenuExpanded = false },
                modifier = Modifier
                    .background(NomaSurfaceLowest)
                    .border(1.dp, NomaEqBorder, RoundedCornerShape(4.dp))
            ) {
                EqFilterType.entries.forEach { type ->
                    val isSel = selectedBand.type == type
                    DropdownMenuItem(
                        text = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = type.acronym,
                                    fontFamily = PlusJakartaSansFamily,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = NomaEqInk,
                                    modifier = Modifier.width(44.dp)
                                )
                                Text(
                                    text = type.label,
                                    fontFamily = PlusJakartaSansFamily,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSel) NomaEqInk else NomaOnSurfaceVariant
                                )
                            }
                        },
                        onClick = {
                            shapeMenuExpanded = false
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateBand { it.copy(type = type) }
                        }
                    )
                }
            }
        }

        // Half-donut rotary knobs: GAIN, FREQ, Q
        HalfDonutKnob(
            label = "GAIN",
            valueText = if (selectedBand.type.usesGain) formatSignedDb(selectedBand.gainDb) else "--",
            value = gainNorm,
            bipolarCenter = 0.5f,
            enabled = selectedBand.type.usesGain,
            onValueChange = { norm ->
                val raw = EqConstants.MIN_GAIN_DB + norm * (EqConstants.MAX_GAIN_DB - EqConstants.MIN_GAIN_DB)
                val snapped = if (abs(raw) < 0.22f) 0f else (raw * 10f).roundToInt() / 10f
                if (snapped == 0f && abs(selectedBand.gainDb) >= 0.05f) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onUpdateBand { it.copy(gainDb = snapped) }
            },
            onDoubleTapReset = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdateBand { it.copy(gainDb = 0f) }
            },
            onTapValue = { if (selectedBand.type.usesGain) onEditNumeric(EditableBandParam.GAIN) }
        )

        HalfDonutKnob(
            label = "FREQ",
            valueText = formatFreqCompact(selectedBand.freqHz),
            value = freqNorm,
            bipolarCenter = null,
            enabled = true,
            onValueChange = { norm ->
                onUpdateBand { it.copy(freqHz = EqResponse.normToFreq(norm)) }
            },
            onDoubleTapReset = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdateBand { it.copy(freqHz = 1000f) }
            },
            onTapValue = { onEditNumeric(EditableBandParam.FREQ) }
        )

        HalfDonutKnob(
            label = "Q",
            valueText = String.format(Locale.US, "%.2f", selectedBand.q),
            value = qNorm,
            bipolarCenter = null,
            enabled = true,
            onValueChange = { norm ->
                val qVal = EqConstants.MIN_Q * (EqConstants.MAX_Q / EqConstants.MIN_Q).pow(norm)
                onUpdateBand { it.copy(q = qVal) }
            },
            onDoubleTapReset = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdateBand { it.copy(q = 1.0f) }
            },
            onTapValue = { onEditNumeric(EditableBandParam.Q) }
        )

        Box(
            modifier = Modifier
                .width(1.dp)
                .height(30.dp)
                .background(NomaEqHairline)
        )

        // Preamp Trim half-donut (0.0 dB centered at 12 o'clock) + Auto toggle
        HalfDonutKnob(
            label = "PREAMP",
            valueText = formatSignedDb(settings.preampManualDb),
            value = preampNorm,
            bipolarCenter = 0.5f,
            enabled = true,
            onValueChange = { norm ->
                val raw = normToPreampDb(norm)
                val snapped = if (abs(raw) < 0.25f) 0f else (raw * 10f).roundToInt() / 10f
                if (snapped == 0f && abs(settings.preampManualDb) >= 0.05f) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onPreampChange(settings.preampAuto, snapped)
            },
            onDoubleTapReset = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPreampChange(settings.preampAuto, 0f)
            },
            onTapValue = { onPreampChange(settings.preampAuto, 0f) }
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPreampChange(!settings.preampAuto, settings.preampManualDb)
            }
        ) {
            Text(
                text = "AUTO",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp,
                color = NomaOnSurfaceVariant
            )
            RectangularToggleSwitch(
                checked = settings.preampAuto,
                onCheckedChange = { onPreampChange(it, settings.preampManualDb) },
                width = 28.dp,
                height = 15.dp
            )
        }

        // Right-aligned actions: Reset Flat + Save Preset
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MonochromeActionButton(
                text = "Reset Flat",
                primary = false,
                onClick = onResetFlat
            )
            MonochromeActionButton(
                text = "Save Preset",
                primary = true,
                onClick = onOpenSavePreset
            )
        }
    }
}

// ── Half-Donut (180° Arc) Rotary Control ─────────────────────────────────────

@Composable
private fun HalfDonutKnob(
    label: String,
    valueText: String,
    value: Float,
    bipolarCenter: Float?,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onDoubleTapReset: () -> Unit,
    onTapValue: () -> Unit
) {
    val density = LocalDensity.current
    val dragRangePx = with(density) { 120.dp.toPx() }
    val currentVal by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val trackColor = NomaEqHairline
    val activeColor = NomaEqInk
    val thumbColor = NomaEqInk

    Column(
        modifier = Modifier
            .width(68.dp)
            .padding(top = 4.dp)
            .alpha(if (enabled) 1f else 0.35f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(60.dp)
                .height(29.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(onDoubleTap = { onDoubleTapReset() })
                }
                .pointerInput(enabled, dragRangePx) {
                    if (!enabled) return@pointerInput
                    var dragStartVal = 0f
                    var accumDeltaY = 0f
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragStartVal = currentVal
                            accumDeltaY = 0f
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            accumDeltaY -= dragAmount
                            val next = (dragStartVal + accumDeltaY / dragRangePx).coerceIn(0f, 1f)
                            currentOnChange(next)
                        }
                    )
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 3.dp.toPx()
                val diameter = (size.width - strokeW * 2f).coerceAtMost((size.height - strokeW) * 2f)
                val arcLeft = (size.width - diameter) * 0.5f
                val arcTop = size.height - diameter * 0.5f - strokeW * 0.5f
                val arcSize = Size(diameter, diameter)

                // Background 180-degree track
                drawArc(
                    color = trackColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(arcLeft, arcTop),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                )

                val clamped = value.coerceIn(0f, 1f)
                if (bipolarCenter != null) {
                    val startAngle = 180f + bipolarCenter * 180f
                    val sweepAngle = (clamped - bipolarCenter) * 180f
                    drawArc(
                        color = activeColor,
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        topLeft = Offset(arcLeft, arcTop),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                    )
                } else {
                    drawArc(
                        color = activeColor,
                        startAngle = 180f,
                        sweepAngle = clamped * 180f,
                        useCenter = false,
                        topLeft = Offset(arcLeft, arcTop),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                    )
                }

                // Indicator dot on arc perimeter
                val angleRad = (180.0 + clamped * 180.0) * PI / 180.0
                val radius = diameter * 0.5f
                val cx = arcLeft + radius
                val cy = arcTop + radius
                val dotX = cx + (radius * cos(angleRad)).toFloat()
                val dotY = cy + (radius * sin(angleRad)).toFloat()
                drawCircle(
                    color = thumbColor,
                    radius = 2.5.dp.toPx(),
                    center = Offset(dotX, dotY)
                )
            }

            Text(
                text = label,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 6.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.25.sp,
                color = NomaOnSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 1.dp)
            )
        }

        Text(
            text = valueText,
            style = TabularStyle,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaEqInk,
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(3.dp))
                .clickable(enabled = enabled, onClick = onTapValue)
                .padding(horizontal = 3.dp, vertical = 1.dp)
        )
    }
}

// ── Mode 2: Full-Width 10-Band GEQ Canvas with Mixer-Style Caps ──────────────

@Composable
private fun GeqGraphCanvas(
    settings: EqSettings,
    sampleRateHz: Int,
    typeface: Typeface,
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

    val rtaState = rememberRtaRenderState(settings.rtaMode != RtaMode.OFF)
    remember(settings.geqBands, settings.geqCompensated, sampleRateHz) {
        EqResponse.computeCombinedCurveDb(
            settings.effectiveBands(sampleRateHz),
            curveGrid,
            sampleRateHz,
            0f,
            combinedCurveBuf
        )
        Unit
    }

    val currentSettings by rememberUpdatedState(settings)
    val currentOnUpdate by rememberUpdatedState(onUpdateBandGain)

    val labelColorArgb = NomaOnSurfaceVariant.copy(alpha = 0.80f).toArgb()
    val tooltipTextArgb = NomaEqOnInk.toArgb()

    val axisPaint = remember(density, typeface) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 9.sp.toPx() }
            this.typeface = typeface
            fontFeatureSettings = "tnum"
        }
    }
    val tooltipPaint = remember(density, typeface) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 10.sp.toPx() }
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            textAlign = Paint.Align.CENTER
        }
    }

    val inkColor = NomaEqInk
    val onInkColor = NomaEqOnInk
    val gridLineColor = NomaEqHairline
    val zeroLineColor = NomaEqBorder
    val railColor = NomaEqBorder.copy(alpha = 0.72f)
    val rtaFillTopColor = NomaEqRtaFillTop
    val rtaStrokeColor = NomaEqRtaStroke
    val rtaPreColor = NomaEqRtaPreStroke

    val leftPadPx = with(density) { 32.dp.toPx() }
    val rightPadPx = with(density) { 12.dp.toPx() }
    val topPadPx = with(density) { 11.dp.toPx() }
    val bottomPadPx = with(density) { 22.dp.toPx() }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var lastTapTimeMs = 0L
                var lastTapIdx = -1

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
                        val snappedZero = abs(rawGain) < 0.45f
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
                    val nowMs = System.currentTimeMillis()
                    val initIdx = xToBandIndex(down.position.x)

                    // Double-tap a band column -> reset that band to 0.0 dB
                    if (nowMs - lastTapTimeMs < 300L && lastTapIdx == initIdx) {
                        lastTapTimeMs = 0L
                        lastTapIdx = -1
                        val band = currentSettings.geqBands.getOrNull(initIdx)
                        if (band != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnUpdate(band.id, 0f)
                        }
                        do {
                            val ev = awaitPointerEvent()
                            ev.changes.forEach { it.consume() }
                        } while (ev.changes.any { it.pressed })
                        return@awaitEachGesture
                    }
                    lastTapTimeMs = nowMs
                    lastTapIdx = initIdx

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
        rtaState.tick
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

        // 1. Horizontal Gain Grid Lines (+15, +10, +5, 0, -5, -10, -15 dB) + Plot Border Frame
        axisPaint.color = labelColorArgb
        axisPaint.textAlign = Paint.Align.RIGHT
        val axisCenterOffset = -(axisPaint.ascent() + axisPaint.descent()) * 0.5f
        val dbMarkers = intArrayOf(15, 10, 5, 0, -5, -10, -15)
        for (db in dbMarkers) {
            val y = dbToY(db.toFloat())
            drawLine(
                color = if (db == 0) zeroLineColor else gridLineColor,
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = if (db == 0) 1.dp.toPx() else 0.75.dp.toPx()
            )
            val txt = if (db > 0) "+$db" else "$db"
            drawContext.canvas.nativeCanvas.drawText(
                txt,
                plotLeft - 6.dp.toPx(),
                y + axisCenterOffset,
                axisPaint
            )
        }

        // Crisp 1dp plot frame (including left border separating Y-axis labels from graph)
        drawRect(
            color = zeroLineColor,
            topLeft = Offset(plotLeft, plotTop),
            size = Size(plotW, plotH),
            style = Stroke(width = 1.dp.toPx())
        )

        // 2. Live Monochrome RTA Spectrum aligned to 31 Hz .. 16 kHz
        if (settings.rtaMode != RtaMode.OFF && rtaState.hasData) {
            val pts = RtaBus.POINT_COUNT
            val minRtaNorm = EqResponse.freqToNorm(geqMinFreq)
            val maxRtaNorm = EqResponse.freqToNorm(geqMaxFreq)
            val startIdx = (minRtaNorm * (pts - 1)).toInt().coerceIn(0, pts - 2)
            val endIdx = (maxRtaNorm * (pts - 1)).toInt().coerceIn(startIdx + 1, pts - 1)

            buildSmoothRtaPath(
                valuesDb = rtaState.post,
                startIdx = startIdx,
                endIdx = endIdx,
                startX = firstColX,
                spanW = colSpanW,
                dbToY = ::rtaDbToY,
                strokePath = rtaPostPath,
                fillPath = rtaPostFillPath,
                fillBaselineY = plotBottom
            )
            buildSmoothRtaPath(
                valuesDb = rtaState.peak,
                startIdx = startIdx,
                endIdx = endIdx,
                startX = firstColX,
                spanW = colSpanW,
                dbToY = ::rtaDbToY,
                strokePath = rtaPeakPath
            )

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
                style = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = rtaPeakPath,
                color = rtaStrokeColor.copy(alpha = 0.28f),
                style = Stroke(width = 0.8.dp.toPx())
            )

            if (settings.rtaMode == RtaMode.PRE_POST) {
                buildSmoothRtaPath(
                    valuesDb = rtaState.pre,
                    startIdx = startIdx,
                    endIdx = endIdx,
                    startX = firstColX,
                    spanW = colSpanW,
                    dbToY = ::rtaDbToY,
                    strokePath = rtaPrePath
                )
                drawPath(
                    path = rtaPrePath,
                    color = rtaPreColor,
                    style = Stroke(
                        width = 1.35.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )
                )
            }
        }

        // 3. Subtle Combined Response Curve behind the faders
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
            color = inkColor.copy(alpha = if (settings.enabled) 0.05f else 0.02f)
        )
        drawPath(
            path = combinedPath,
            color = if (settings.enabled) inkColor.copy(alpha = 0.50f) else inkColor.copy(alpha = 0.22f),
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // 4. 10 Hairline Vertical Fader Tracks + Mixer-Style 24x12 Rectangular Fader Caps
        axisPaint.color = labelColorArgb
        axisPaint.textAlign = Paint.Align.CENTER
        var activeBand: EqBand? = null
        var activeOffset = Offset.Zero

        val capW = 24.dp.toPx()
        val capH = 12.dp.toPx()
        val capCorner = 2.dp.toPx()
        val notchW = 10.dp.toPx()

        settings.geqBands.forEachIndexed { idx, band ->
            val x = plotLeft + colStep * (idx + 0.5f)
            val y = dbToY(band.gainDb)
            val isDragging = band.id == activeBandId

            // Thicker vertical mixer fader track (matching reference style)
            drawLine(
                color = railColor,
                start = Offset(x, plotTop + 2.dp.toPx()),
                end = Offset(x, plotBottom - 2.dp.toPx()),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Active gain segment from 0 dB to cap
            if (abs(band.gainDb) > 0.05f) {
                drawLine(
                    color = inkColor.copy(alpha = if (settings.enabled) 0.72f else 0.30f),
                    start = Offset(x, zeroY),
                    end = Offset(x, y),
                    strokeWidth = 3.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            if (isDragging) {
                activeBand = band
                activeOffset = Offset(x, y)
                // Subtle focus frame around active cap
                drawRoundRect(
                    color = inkColor.copy(alpha = 0.16f),
                    topLeft = Offset(x - capW * 0.5f - 3.dp.toPx(), y - capH * 0.5f - 3.dp.toPx()),
                    size = Size(capW + 6.dp.toPx(), capH + 6.dp.toPx()),
                    cornerRadius = CornerRadius(capCorner + 2.dp.toPx(), capCorner + 2.dp.toPx())
                )
            }

            // Mixer-style rectangular fader cap (24 x 12)
            drawRoundRect(
                color = if (settings.enabled) inkColor else inkColor.copy(alpha = 0.55f),
                topLeft = Offset(x - capW * 0.5f, y - capH * 0.5f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(capCorner, capCorner)
            )

            // Subtle horizontal center notch on the cap
            drawLine(
                color = onInkColor.copy(alpha = 0.78f),
                start = Offset(x - notchW * 0.5f, y),
                end = Offset(x + notchW * 0.5f, y),
                strokeWidth = 1.1.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Frequency label along X-axis (vertically centered in bottom margin)
            val freqLabel = EqConstants.GEQ_LABELS.getOrElse(idx) { "${band.freqHz.roundToInt()}" }
            drawContext.canvas.nativeCanvas.drawText(
                freqLabel,
                x,
                plotBottom + bottomPadPx * 0.52f + axisCenterOffset,
                axisPaint
            )
        }

        // 5. Floating Readout Tooltip While Dragging a Fader
        val dragging = activeBand
        if (dragging != null) {
            val info = "${formatFreqCompact(dragging.freqHz)}  ${formatSignedDb(dragging.gainDb)}"
            val pillW = tooltipPaint.measureText(info) + 16.dp.toPx()
            val pillH = 20.dp.toPx()
            val pillX = (activeOffset.x - pillW / 2f).coerceIn(plotLeft, plotRight - pillW)
            val aboveY = activeOffset.y - 16.dp.toPx() - pillH
            val pillY = if (aboveY >= plotTop) aboveY else activeOffset.y + 16.dp.toPx()

            drawRoundRect(
                color = inkColor.copy(alpha = 0.94f),
                topLeft = Offset(pillX, pillY),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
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

// ── Mode 2: GEQ Single-Row Bottom Control Strip ──────────────────────────────

@Composable
private fun GeqBottomControlStrip(
    settings: EqSettings,
    onPreampChange: (auto: Boolean, manualDb: Float) -> Unit,
    onResetFlat: () -> Unit,
    onOpenSavePreset: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val preampNorm = preampDbToNorm(settings.preampManualDb)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(NomaBackground)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Preamp half-donut (0.0 dB centered) + AUTO toggle (matches PEQ)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HalfDonutKnob(
                label = "PREAMP",
                valueText = formatSignedDb(settings.preampManualDb),
                value = preampNorm,
                bipolarCenter = 0.5f,
                enabled = true,
                onValueChange = { norm ->
                    val raw = normToPreampDb(norm)
                    val snapped = if (abs(raw) < 0.25f) 0f else (raw * 10f).roundToInt() / 10f
                    if (snapped == 0f && abs(settings.preampManualDb) >= 0.05f) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onPreampChange(settings.preampAuto, snapped)
                },
                onDoubleTapReset = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPreampChange(settings.preampAuto, 0f)
                },
                onTapValue = { onPreampChange(settings.preampAuto, 0f) }
            )

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(30.dp)
                    .background(NomaEqHairline)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPreampChange(!settings.preampAuto, settings.preampManualDb)
                }
            ) {
                Text(
                    text = "AUTO",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp,
                    color = NomaOnSurfaceVariant
                )
                RectangularToggleSwitch(
                    checked = settings.preampAuto,
                    onCheckedChange = { onPreampChange(it, settings.preampManualDb) },
                    width = 28.dp,
                    height = 15.dp
                )
            }
        }

        // Right-aligned actions: Reset Flat (secondary) + Save Preset (primary)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MonochromeActionButton(
                text = "Reset Flat",
                primary = false,
                onClick = onResetFlat
            )
            MonochromeActionButton(
                text = "Save Preset",
                primary = true,
                onClick = onOpenSavePreset
            )
        }
    }
}

// ── Shared Minimalist Monochrome Primitives ──────────────────────────────────

@Composable
private fun RectangularToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    width: Dp = 30.dp,
    height: Dp = 16.dp,
    inverted: Boolean = false
) {
    val trackBg = when {
        inverted && checked -> NomaEqOnInk
        inverted && !checked -> NomaEqOnInk.copy(alpha = 0.22f)
        !inverted && checked -> NomaEqInk
        else -> NomaSurfaceContainer
    }
    val borderColor = when {
        inverted -> NomaEqOnInk.copy(alpha = if (checked) 0.9f else 0.45f)
        checked -> NomaEqInk
        else -> NomaEqBorder
    }
    val thumbColor = when {
        inverted && checked -> NomaEqInk
        inverted && !checked -> NomaEqOnInk.copy(alpha = 0.85f)
        !inverted && checked -> NomaEqOnInk
        else -> NomaOnSurfaceVariant
    }

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(3.dp))
            .background(trackBg)
            .border(1.dp, borderColor, RoundedCornerShape(3.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(height - 4.dp)
                .clip(RoundedCornerShape(1.5.dp))
                .background(thumbColor)
        )
    }
}

@Composable
private fun MonochromeActionButton(
    text: String,
    primary: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (primary) NomaEqInk else NomaSurfaceLowest)
            .border(
                width = 1.dp,
                color = if (primary) NomaEqInk else NomaEqBorder,
                shape = RoundedCornerShape(4.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (primary) NomaEqOnInk else NomaEqInk,
            maxLines = 1
        )
    }
}

@Composable
private fun UndoBandToast(
    band: EqBand,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(NomaBackground)
            .border(1.dp, NomaEqBorder, RoundedCornerShape(4.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Removed Band ${String.format(Locale.US, "%02d", band.id)} (${formatFreqCompact(band.freqHz)})",
            style = TabularStyle,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = NomaEqInk
        )
        Text(
            text = "Undo",
            fontFamily = PlusJakartaSansFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = NomaEqOnInk,
            modifier = Modifier
                .clip(RoundedCornerShape(3.dp))
                .background(NomaEqInk)
                .clickable(onClick = onUndo)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Dismiss",
            tint = NomaOnSurfaceVariant,
            modifier = Modifier
                .size(14.dp)
                .clickable(onClick = onDismiss)
        )
    }
}

// ── Dialogs (Numeric Entry + Save / Rename Preset) ───────────────────────────

@Composable
private fun NumericValueDialog(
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
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(NomaBackground)
                .border(1.dp, NomaEqBorder, RoundedCornerShape(6.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = NomaEqInk
            )
            Text(
                text = if (unit.isNotEmpty()) "Range: $rangeHint $unit" else "Range: $rangeHint",
                style = TabularStyle,
                fontSize = 11.5.sp,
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
                textStyle = TabularStyle.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaEqInk
                ),
                suffix = if (unit.isNotEmpty()) {
                    {
                        Text(
                            text = unit,
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 11.5.sp,
                            color = NomaOnSurfaceVariant
                        )
                    }
                } else null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (allowSigned) KeyboardType.Decimal else KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                shape = RoundedCornerShape(4.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NomaSurfaceLowest,
                    unfocusedContainerColor = NomaSurfaceLowest,
                    focusedBorderColor = NomaEqInk,
                    unfocusedBorderColor = NomaEqBorder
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
                        .height(34.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(NomaSurfaceLowest)
                        .border(1.dp, NomaEqBorder, RoundedCornerShape(4.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancel",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaEqInk
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(NomaEqInk)
                        .clickable { submit() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Apply",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaEqOnInk
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetNameDialog(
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
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(NomaBackground)
                .border(1.dp, NomaEqBorder, RoundedCornerShape(6.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = NomaEqInk
            )

            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = {
                    Text(
                        text = "e.g. HD 600 Warm, IEM Vocal",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.5.sp,
                        color = NomaOnSurfaceVariant
                    )
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 13.5.sp,
                    color = NomaEqInk
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (draft.isNotBlank()) onConfirm(draft)
                }),
                shape = RoundedCornerShape(4.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NomaSurfaceLowest,
                    unfocusedContainerColor = NomaSurfaceLowest,
                    focusedBorderColor = NomaEqInk,
                    unfocusedBorderColor = NomaEqBorder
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
                        .height(34.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(NomaSurfaceLowest)
                        .border(1.dp, NomaEqBorder, RoundedCornerShape(4.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancel",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaEqInk
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (draft.isNotBlank()) NomaEqInk else NomaSurfaceLow)
                        .clickable(enabled = draft.isNotBlank()) { onConfirm(draft) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = confirmLabel,
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (draft.isNotBlank()) NomaEqOnInk else NomaOnSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DeleteBandConfirmDialog(
    band: EqBand,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(NomaBackground)
                .border(1.dp, NomaEqBorder, RoundedCornerShape(6.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Delete Band ${String.format(Locale.US, "%02d", band.id)}?",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = NomaEqInk
            )
            Text(
                text = "${band.type.acronym} · ${formatFreqCompact(band.freqHz)} · ${formatSignedDb(band.gainDb)}",
                style = TabularStyle,
                fontSize = 11.5.sp,
                color = NomaOnSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(NomaSurfaceLowest)
                        .border(1.dp, NomaEqBorder, RoundedCornerShape(4.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancel",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaEqInk
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(NomaDestructive)
                        .clickable(onClick = onConfirmDelete),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Delete",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaEqNodeLightInk
                    )
                }
            }
        }
    }
}

// ── Helpers ──────────────────────────────────────────────────────────────────

/**
 * Piece-wise linear preamp mapping that places 0.0 dB dead-center at norm = 0.5f:
 * [0.0..0.5] maps [MIN_PREAMP_DB..0.0], [0.5..1.0] maps [0.0..MAX_PREAMP_DB].
 */
private fun preampDbToNorm(db: Float): Float {
    val clamped = db.coerceIn(EqConstants.MIN_PREAMP_DB, EqConstants.MAX_PREAMP_DB)
    return if (clamped <= 0f) {
        0.5f * (1f - clamped / EqConstants.MIN_PREAMP_DB)
    } else {
        0.5f + 0.5f * (clamped / EqConstants.MAX_PREAMP_DB)
    }.coerceIn(0f, 1f)
}

private fun normToPreampDb(norm: Float): Float {
    val n = norm.coerceIn(0f, 1f)
    return if (n <= 0.5f) {
        EqConstants.MIN_PREAMP_DB * (1f - n * 2f)
    } else {
        EqConstants.MAX_PREAMP_DB * ((n - 0.5f) * 2f)
    }.coerceIn(EqConstants.MIN_PREAMP_DB, EqConstants.MAX_PREAMP_DB)
}

/**
 * Builds a C1-smooth quadratic Bezier curve through [valuesDb] from [startIdx]..[endIdx]
 * using midpoint interpolation, optionally populating a closed [fillPath] down to [fillBaselineY].
 */
private inline fun buildSmoothRtaPath(
    valuesDb: FloatArray,
    startIdx: Int,
    endIdx: Int,
    startX: Float,
    spanW: Float,
    dbToY: (Float) -> Float,
    strokePath: Path,
    fillPath: Path? = null,
    fillBaselineY: Float = 0f
) {
    strokePath.reset()
    fillPath?.reset()
    val idxSpan = (endIdx - startIdx).toFloat().coerceAtLeast(1f)

    var prevX = startX
    var prevY = dbToY(valuesDb[startIdx])
    strokePath.moveTo(prevX, prevY)
    if (fillPath != null) {
        fillPath.moveTo(prevX, fillBaselineY)
        fillPath.lineTo(prevX, prevY)
    }

    val lastIdx = valuesDb.lastIndex
    for (i in (startIdx + 1)..endIdx) {
        val x = startX + ((i - startIdx) / idxSpan) * spanW
        val smoothedVal = valuesDb[(i - 1).coerceAtLeast(0)] * 0.22f +
            valuesDb[i] * 0.56f +
            valuesDb[(i + 1).coerceAtMost(lastIdx)] * 0.22f
        val y = dbToY(smoothedVal)
        val midX = (prevX + x) * 0.5f
        val midY = (prevY + y) * 0.5f
        strokePath.quadraticTo(prevX, prevY, midX, midY)
        fillPath?.quadraticTo(prevX, prevY, midX, midY)
        prevX = x
        prevY = y
    }

    strokePath.lineTo(prevX, prevY)
    if (fillPath != null) {
        fillPath.lineTo(prevX, prevY)
        fillPath.lineTo(prevX, fillBaselineY)
        fillPath.close()
    }
}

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

private fun nodeLabelColorFor(fill: Color): Color =
    if (fill.luminance() > 0.40f) NomaEqNodeDarkInk else NomaEqNodeLightInk

private fun formatFreq(freqHz: Float): String =
    if (freqHz >= 1000f) {
        String.format(Locale.US, "%.2f kHz", freqHz / 1000f)
    } else {
        "${freqHz.roundToInt()} Hz"
    }

private fun formatFreqCompact(freqHz: Float): String =
    when {
        freqHz >= 10_000f -> String.format(Locale.US, "%.1fk", freqHz / 1000f)
        freqHz >= 1_000f -> String.format(Locale.US, "%.2fk", freqHz / 1000f)
        else -> "${freqHz.roundToInt()} Hz"
    }

private fun formatSignedDb(db: Float): String {
    val clean = if (abs(db) < 0.05f) 0f else db
    return if (clean > 0f) {
        String.format(Locale.US, "+%.1f dB", clean)
    } else {
        String.format(Locale.US, "%.1f dB", clean)
    }
}
