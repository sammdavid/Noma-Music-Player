package com.example.noma.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.noma.data.Song
import com.example.noma.player.AudioSpectrumBus
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOutlineVariant
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates a realistic, deterministic audio envelope waveform profile based on the song's signature.
 *
 * Each song produces a unique, repeatable landscape of dynamic peaks (verses, choruses, drops, transients)
 * with zero disk I/O, zero audio decoding overhead, and instantaneous 0ms computation.
 */
fun generateTrackWaveform(
    songId: Long,
    songDuration: Long,
    songTitle: String,
    barCount: Int,
    minHeightDp: Float,
    maxHeightDp: Float
): List<Float> {
    if (barCount <= 0) return emptyList()

    // 64-bit deterministic seed based on song unique properties
    val seed = (songId xor (songDuration shl 16) xor songTitle.hashCode().toLong())
    val random = Random(seed)

    // Musical macro phases (intro, verses, choruses, drops)
    val phase1 = random.nextDouble() * 2.0 * PI
    val phase2 = random.nextDouble() * 2.0 * PI
    val phase3 = random.nextDouble() * 2.0 * PI
    val freq1 = 2.5 + random.nextDouble() * 2.0  // Musical progression cycle
    val freq2 = 5.0 + random.nextDouble() * 3.0  // Chorus/verse rhythm variation

    val heights = ArrayList<Float>(barCount)
    val heightRange = (maxHeightDp - minHeightDp).coerceAtLeast(1f)

    for (i in 0 until barCount) {
        val t = if (barCount > 1) i.toFloat() / (barCount - 1) else 0.5f

        // 1. Intro ramp (first 8% of track)
        val introRamp = when {
            t < 0.08f -> (t / 0.08f) * 0.7f + 0.3f
            else -> 1.0f
        }

        // 2. Outro fade (last 8% of track)
        val outroFade = when {
            t > 0.92f -> ((1.0f - t) / 0.08f) * 0.7f + 0.3f
            else -> 1.0f
        }

        // 3. Macro musical structure: dynamics across the whole piece
        val macroWave = (
            sin(t * PI * freq1 + phase1) * 0.5 +
            cos(t * PI * freq2 + phase2) * 0.3 +
            sin(t * PI * 11.0 + phase3) * 0.2
        ).toFloat() // Range approx -1.0 .. 1.0

        val normalizedMacro = (macroWave + 1f) * 0.5f // 0.0 .. 1.0

        // 4. Micro transients: acoustic variance from beat to beat
        val transientJitter = 0.55f + random.nextFloat() * 0.45f

        // Occasional percussive transient spike
        val percussiveSpike = if (random.nextFloat() > 0.85f) 0.25f else 0.0f

        // 5. Combined amplitude envelope
        val amplitude = ((0.35f + 0.55f * normalizedMacro) * transientJitter + percussiveSpike)
            .coerceIn(0.12f, 1.0f) * introRamp * outroFade

        val barHeight = minHeightDp + amplitude * heightRange
        heights.add(barHeight)
    }

    return heights
}

/**
 * Interactive waveform audio seeker displaying a continuous, sub-pixel smooth
 * played vs. unplayed fill that glides seamlessly across bars at 60/120fps.
 */
@Composable
fun WaveformScrubber(
    song: Song?,
    progress: Float,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    barCount: Int = 46,
    barWidth: Dp = 3.dp,
    containerHeight: Dp = 32.dp,
    minBarHeight: Dp = 5.dp,
    maxBarHeight: Dp = 28.dp,
    playedColor: Color = NomaOnSurface,
    unplayedColor: Color = NomaOutlineVariant.copy(alpha = 0.4f),
    showPlayhead: Boolean = false,
    onScrubbing: ((isScrubbing: Boolean, progress: Float) -> Unit)? = null,
    onSeek: (Float) -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, isPlaying) {
        var registered = false
        fun updateRegistration(started: Boolean) {
            val want = isPlaying && started
            if (want && !registered) {
                AudioSpectrumBus.registerObserver()
                registered = true
            } else if (!want && registered) {
                AudioSpectrumBus.unregisterObserver()
                registered = false
            }
        }
        updateRegistration(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> updateRegistration(true)
                Lifecycle.Event.ON_STOP -> updateRegistration(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            updateRegistration(false)
        }
    }

    // Live smoothed EQ levels (0f..1f) per bar, mutated in-place for zero GC/recomposition
    val eqLevels = remember(barCount) { FloatArray(barCount) }
    var drawTick by remember { mutableLongStateOf(0L) }

    // Display-refresh-rate smoothing loop: fast attack, smooth release down to 0 when paused
    LaunchedEffect(isPlaying, barCount) {
        var lastNanos = 0L
        var hasEnergy = true
        while (isPlaying || hasEnergy) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = nanos
                val targets = AudioSpectrumBus.latestBands
                val srcCount = targets.size
                var anyActive = false
                for (i in 0 until barCount) {
                    val target = if (isPlaying && srcCount > 0) {
                        val srcIdx = ((i.toFloat() / barCount) * srcCount).toInt().coerceIn(0, srcCount - 1)
                        targets[srcIdx]
                    } else {
                        0f
                    }
                    val current = eqLevels[i]
                    val rate = if (target > current) 24f else 7.5f
                    val alpha = 1f - exp(-rate * dt)
                    val next = current + (target - current) * alpha
                    val settled = if (next < 0.002f) 0f else next
                    eqLevels[i] = settled
                    if (settled > 0.005f) anyActive = true
                }
                hasEnergy = anyActive
                drawTick++
            }
        }
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    // Instant optimistic progress when dragging; smooth interpolated progress when playing
    val targetProgress = if (isDragging) dragProgress else progress.coerceIn(0f, 1f)
    val smoothProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = if (isDragging) snap() else tween(durationMillis = 120, easing = LinearEasing),
        label = "waveform_smooth_progress"
    )

    val density = LocalDensity.current
    val barWidthPx = with(density) { barWidth.toPx() }
    val playheadWidthPx = with(density) { (barWidth * 1.8f).toPx() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(containerHeight)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                    dragProgress = fraction
                    onScrubbing?.invoke(false, fraction)
                    onSeek(fraction)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                        dragProgress = fraction
                        onScrubbing?.invoke(true, fraction)
                    },
                    onDragEnd = {
                        isDragging = false
                        onScrubbing?.invoke(false, dragProgress)
                        onSeek(dragProgress)
                    },
                    onDragCancel = {
                        isDragging = false
                        onScrubbing?.invoke(false, progress)
                    },
                    onHorizontalDrag = { change, _ ->
                        val fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                        dragProgress = fraction
                        onScrubbing?.invoke(true, fraction)
                    }
                )
            }
    ) {
        // Read frame tick inside draw scope so only Canvas redraws at 60/120fps
        @Suppress("UNUSED_VARIABLE")
        val tick = drawTick

        val totalWidth = size.width
        val canvasHeight = size.height
        val count = barCount
        if (count <= 0) return@Canvas

        val spacing = if (count > 1) {
            (totalWidth - (count * barWidthPx)) / (count - 1)
        } else 0f

        val cornerRadius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
        val minDp = minBarHeight.value
        val rangeDp = (maxBarHeight.value - minDp).coerceAtLeast(1f)
        val fillWidth = totalWidth * smoothProgress

        // Single-pass bar drawing: only the straddling bar uses clipRect
        for (i in 0 until count) {
            val x = i * (barWidthPx + spacing)
            val heightDp = minDp + eqLevels[i] * rangeDp
            val h = heightDp * density.density
            val y = (canvasHeight - h) / 2f
            val topLeft = Offset(x, y)
            val barSize = Size(barWidthPx, h)

            when {
                x + barWidthPx <= fillWidth -> {
                    drawRoundRect(
                        color = playedColor,
                        topLeft = topLeft,
                        size = barSize,
                        cornerRadius = cornerRadius
                    )
                }
                x >= fillWidth -> {
                    drawRoundRect(
                        color = unplayedColor,
                        topLeft = topLeft,
                        size = barSize,
                        cornerRadius = cornerRadius
                    )
                }
                else -> {
                    drawRoundRect(
                        color = unplayedColor,
                        topLeft = topLeft,
                        size = barSize,
                        cornerRadius = cornerRadius
                    )
                    clipRect(left = x, top = 0f, right = fillWidth, bottom = canvasHeight) {
                        drawRoundRect(
                            color = playedColor,
                            topLeft = topLeft,
                            size = barSize,
                            cornerRadius = cornerRadius
                        )
                    }
                }
            }
        }

        // Layer 3: Playhead pill (if enabled)
        if (showPlayhead && fillWidth > 0f) {
            val maxH = maxBarHeight.value * density.density
            val playheadX = (fillWidth - playheadWidthPx / 2f).coerceIn(0f, totalWidth - playheadWidthPx)
            drawRoundRect(
                color = playedColor,
                topLeft = Offset(playheadX, (canvasHeight - maxH) / 2f),
                size = Size(playheadWidthPx, maxH),
                cornerRadius = CornerRadius(playheadWidthPx / 2f, playheadWidthPx / 2f)
            )
        }
    }
}
