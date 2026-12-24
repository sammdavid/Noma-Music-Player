package com.example.noma.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOutlineVariant

/**
 * Minimalist hairline playback scrubber matching [WaveformScrubber]'s height and gesture ergonomics
 * without registering an [com.example.noma.player.AudioSpectrumBus] observer.
 */
@Composable
fun MinimalScrubber(
    progress: Float,
    modifier: Modifier = Modifier,
    containerHeight: Dp = 32.dp,
    playedColor: Color = NomaOnSurface,
    unplayedColor: Color = NomaOutlineVariant.copy(alpha = 0.4f),
    onScrubbing: ((isScrubbing: Boolean, progress: Float) -> Unit)? = null,
    onSeek: (Float) -> Unit
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }

    val targetFraction = if (isDragging) dragFraction else progress.coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (isDragging) snap() else tween(durationMillis = 120, easing = LinearEasing),
        label = "minimal_scrubber_progress"
    )
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 5.dp else 3.dp,
        animationSpec = tween(durationMillis = 140),
        label = "minimal_scrubber_track_height"
    )
    val thumbSize by animateDpAsState(
        targetValue = if (isDragging) 14.dp else 10.dp,
        animationSpec = tween(durationMillis = 140),
        label = "minimal_scrubber_thumb_size"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(containerHeight)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek(fraction)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onScrubbing?.invoke(true, dragFraction)
                    },
                    onDragEnd = {
                        val finalFraction = dragFraction
                        isDragging = false
                        onScrubbing?.invoke(false, finalFraction)
                        onSeek(finalFraction)
                    },
                    onDragCancel = {
                        isDragging = false
                        onScrubbing?.invoke(false, progress.coerceIn(0f, 1f))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onScrubbing?.invoke(true, dragFraction)
                    }
                )
            }
    ) {
        val totalWidth = size.width
        if (totalWidth <= 0f) return@Canvas
        val centerY = size.height / 2f
        val trackHeightPx = trackHeight.toPx()
        val trackTop = centerY - trackHeightPx / 2f
        val trackCorner = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)

        val clampedFraction = animatedFraction.coerceIn(0f, 1f)
        val thumbRadius = thumbSize.toPx() / 2f
        val thumbCenterX = (clampedFraction * totalWidth)
            .coerceIn(thumbRadius, (totalWidth - thumbRadius).coerceAtLeast(thumbRadius))

        drawRoundRect(
            color = unplayedColor,
            topLeft = Offset(0f, trackTop),
            size = Size(totalWidth, trackHeightPx),
            cornerRadius = trackCorner
        )

        val playedWidth = (clampedFraction * totalWidth).coerceIn(0f, totalWidth)
        if (playedWidth > 0f) {
            drawRoundRect(
                color = playedColor,
                topLeft = Offset(0f, trackTop),
                size = Size(playedWidth, trackHeightPx),
                cornerRadius = trackCorner
            )
        }

        drawCircle(
            color = playedColor,
            radius = thumbRadius,
            center = Offset(thumbCenterX, centerY)
        )
    }
}
