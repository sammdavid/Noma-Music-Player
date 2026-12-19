package com.example.noma.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.noma.ui.theme.NomaOnSurface

@Composable
fun AnimatedEqualizerBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = NomaOnSurface
) {
    if (isPlaying) {
        LiveEqualizerBars(modifier = modifier, color = color)
    } else {
        // Staggered static bars when paused so it reads as a paused equalizer rather than an ellipsis ("...")
        val pausedHeights = listOf(0.38f, 0.78f, 0.52f)
        val pausedColor = color.copy(alpha = 0.65f)
        Row(
            modifier = modifier.height(14.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            pausedHeights.forEach { fraction ->
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .fillMaxHeight(fraction)
                        .clip(RoundedCornerShape(50))
                        .background(pausedColor)
                )
            }
        }
    }
}

@Composable
private fun LiveEqualizerBars(
    modifier: Modifier,
    color: Color
) {
    val transition = rememberInfiniteTransition(label = "eq_bars")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_bar_1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 560, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_bar_2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_bar_3"
    )

    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        BarItem(bar1, color)
        BarItem(bar2, color)
        BarItem(bar3, color)
    }
}

@Composable
private fun BarItem(fraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .width(2.5.dp)
            .fillMaxHeight(fraction)
            .clip(RoundedCornerShape(50))
            .background(color)
    )
}
