package com.example.noma.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Callback provided by [ThemeTransitionHost] that switches the active [NomaThemeMode]
 * with a full-screen crossfade dissolve. Falls back to `null` outside the host (e.g. Previews).
 */
val LocalThemeSwitcher = staticCompositionLocalOf<((NomaThemeMode) -> Unit)?> { null }

/**
 * Generic crossfade dissolve runner for any theme-affecting mutation (e.g. toggling
 * Follow System Theme or switching the system dark-mode palette).
 */
val LocalThemeTransitionRunner = staticCompositionLocalOf<((() -> Unit) -> Unit)?> { null }

private const val THEME_DISSOLVE_DURATION_MS = 320
private val ThemeDissolveEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/**
 * Wraps the app root to animate [NomaThemeMode] changes with a full-screen crossfade dissolve.
 *
 * Captures the currently rendered frame into a GPU-backed [ImageBitmap] before applying the
 * new theme underneath, then smoothly fades the snapshot out over [THEME_DISSOLVE_DURATION_MS].
 * Because the snapshot sits above the live tree without consuming pointer input, the transition
 * runs at full refresh rate with zero per-frame color recomposition and handles rapid theme taps
 * seamlessly.
 */
@Composable
fun ThemeTransitionHost(
    currentThemeMode: NomaThemeMode,
    onApplyThemeMode: (NomaThemeMode) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val latestThemeMode by rememberUpdatedState(currentThemeMode)
    val latestApplyThemeMode by rememberUpdatedState(onApplyThemeMode)

    val captureLayer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()

    var overlayBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    val overlayAlpha = remember { Animatable(0f) }
    var transitionJob by remember { mutableStateOf<Job?>(null) }

    val runWithDissolve: (() -> Unit) -> Unit = remember {
        { mutation ->
            transitionJob?.cancel()
            transitionJob = scope.launch {
                val snapshot = runCatching {
                    if (captureLayer.size.width > 0 && captureLayer.size.height > 0) {
                        captureLayer.toImageBitmap()
                    } else {
                        null
                    }
                }.getOrNull()

                if (snapshot == null) {
                    overlayBitmap = null
                    mutation()
                    return@launch
                }

                overlayBitmap = snapshot
                overlayAlpha.snapTo(1f)
                mutation()

                // Allow one frame for the new theme to compose and draw underneath before dissolving.
                withFrameNanos { }

                try {
                    overlayAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = THEME_DISSOLVE_DURATION_MS,
                            easing = ThemeDissolveEasing
                        )
                    )
                } finally {
                    if (overlayBitmap === snapshot) {
                        overlayBitmap = null
                    }
                }
            }
        }
    }

    val switchTheme: (NomaThemeMode) -> Unit = remember {
        { targetMode ->
            if (targetMode != latestThemeMode) {
                runWithDissolve { latestApplyThemeMode(targetMode) }
            }
        }
    }

    CompositionLocalProvider(
        LocalThemeSwitcher provides switchTheme,
        LocalThemeTransitionRunner provides runWithDissolve
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .drawWithContent {
                    captureLayer.record {
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(captureLayer)
                }
        ) {
            content()

            val bitmap = overlayBitmap
            if (bitmap != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val alpha = overlayAlpha.value.coerceIn(0f, 1f)
                    if (alpha > 0f) {
                        drawImage(
                            image = bitmap,
                            dstSize = IntSize(
                                width = size.width.roundToInt().coerceAtLeast(1),
                                height = size.height.roundToInt().coerceAtLeast(1)
                            ),
                            alpha = alpha
                        )
                    }
                }
            }
        }
    }
}
