package com.example.noma.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.noma.ui.theme.NomaOnSurface
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val PausedBar1 = 0.38f
private const val PausedBar2 = 0.78f
private const val PausedBar3 = 0.52f

@Composable
fun AnimatedEqualizerBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = NomaOnSurface
) {
    val bar1 = remember { Animatable(PausedBar1) }
    val bar2 = remember { Animatable(PausedBar2) }
    val bar3 = remember { Animatable(PausedBar3) }

    val targetAlpha by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.65f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "eq_bars_alpha"
    )

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            coroutineScope {
                launch {
                    var up = true
                    while (isActive) {
                        bar1.animateTo(
                            targetValue = if (up) 1.0f else 0.25f,
                            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                        )
                        up = !up
                    }
                }
                launch {
                    var up = false
                    while (isActive) {
                        bar2.animateTo(
                            targetValue = if (up) 0.95f else 0.22f,
                            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
                        )
                        up = !up
                    }
                }
                launch {
                    var up = true
                    while (isActive) {
                        bar3.animateTo(
                            targetValue = if (up) 0.90f else 0.35f,
                            animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
                        )
                        up = !up
                    }
                }
            }
        } else {
            // Smoothly settle from current live heights to calm staggered resting bars
            coroutineScope {
                launch {
                    bar1.animateTo(PausedBar1, tween(durationMillis = 320, easing = FastOutSlowInEasing))
                }
                launch {
                    bar2.animateTo(PausedBar2, tween(durationMillis = 320, easing = FastOutSlowInEasing))
                }
                launch {
                    bar3.animateTo(PausedBar3, tween(durationMillis = 320, easing = FastOutSlowInEasing))
                }
            }
        }
    }

    val effectiveColor = color.copy(alpha = color.alpha * targetAlpha)

    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        BarItem(bar1.value, effectiveColor)
        BarItem(bar2.value, effectiveColor)
        BarItem(bar3.value, effectiveColor)
    }
}

@Composable
private fun BarItem(fraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .width(2.5.dp)
            .fillMaxHeight(fraction.coerceIn(0.12f, 1f))
            .clip(RoundedCornerShape(50))
            .background(color)
    )
}
