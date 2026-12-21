package com.example.noma.ui.components

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.currentNomaThemeMode

/** Shared foreground tokens for continuous dark ambient collection screens (Album, Playlist, Artist). */
val CollectionAmbientBg = Color(0xFF000000)
val CollectionAmbientOnSurface = Color(0xFFF5F5F5)
val CollectionAmbientOnSurfaceVariant = Color(0xFFA8AAB0)
val CollectionAmbientMuted = Color(0xFF7C7F86)
val CollectionAmbientCardFill = Color.White.copy(alpha = 0.09f)
val CollectionAmbientCardBorder = Color.White.copy(alpha = 0.14f)
val CollectionAmbientDivider = Color.White.copy(alpha = 0.08f)
val CollectionAmbientSolidButton = Color(0xFF222429)

/**
 * Full-screen continuous blurred-artwork ambient backdrop for Album, Playlist, and Artist screens.
 * Matches NowPlayingScreen's frosted artwork atmosphere while keeping the scrim slightly calmer
 * and deeper so tracklists and metadata stay effortless to read across Light, Dark, and AMOLED.
 */
@Composable
fun CollectionAmbientBackdrop(
    artworkModel: Any?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val appThemeMode = currentNomaThemeMode

    // Keep status & nav bar icons crisp white while the dark ambient collection screen is visible
    DisposableEffect(view, appThemeMode) {
        val window = (view.context as? Activity)?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            val restoreLight = currentNomaThemeMode == NomaThemeMode.LIGHT
            controller?.isAppearanceLightStatusBars = restoreLight
            controller?.isAppearanceLightNavigationBars = restoreLight
        }
    }

    val scrimBrush = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to Color.Black.copy(alpha = 0.35f),
                0.30f to Color.Black.copy(alpha = 0.55f),
                0.55f to Color.Black.copy(alpha = 0.72f),
                0.78f to Color.Black.copy(alpha = 0.82f),
                1.00f to Color.Black.copy(alpha = 0.88f)
            )
        )
    }
    val subtleColorFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.60f) })
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CollectionAmbientBg)
    ) {
        if (artworkModel != null) {
            val blurRequest = remember(artworkModel) {
                ImageRequest.Builder(context)
                    .data(artworkModel)
                    .size(128, 128)
                    .build()
            }
            AsyncImage(
                model = blurRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = subtleColorFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.35f
                        scaleY = 1.35f
                        alpha = 0.14f
                    }
                    .blur(radius = 70.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimBrush)
        )
    }
}

/**
 * Computes a 0f..1f collapse fraction for collection screens (Album, Playlist, Artist)
 * as the hero artwork scrolls up behind the top bar.
 */
@Composable
fun rememberCollectionCollapseFraction(
    listState: LazyListState,
    fadeStartDp: Dp = 150.dp,
    fadeEndDp: Dp = 240.dp
): State<Float> {
    val density = LocalDensity.current
    val startPx = with(density) { fadeStartDp.toPx() }
    val endPx = with(density) { fadeEndDp.toPx() }
    val spanPx = (endPx - startPx).coerceAtLeast(1f)
    return remember(listState, startPx, spanPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                ((listState.firstVisibleItemScrollOffset - startPx) / spanPx).coerceIn(0f, 1f)
            }
        }
    }
}

/**
 * Collapsing top bar for Album, Playlist, and Artist detail screens.
 *
 * - At rest over the hero image (`collapseFraction == 0f`), renders crisp floating circular buttons
 *   with full 48dp touch targets over a transparent bar.
 * - As the user scrolls (`collapseFraction -> 1f`), fades in an opaque [NomaBackground] bar
 *   covering the status bar + header row with a bottom hairline divider and the collection title,
 *   preventing scrolled content from colliding with the status bar or floating icons.
 */
@Composable
fun CollectionTopBar(
    title: String,
    collapseFraction: Float,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    darkHeroAtRest: Boolean = false,
    alwaysDark: Boolean = false,
    showCollapsedHeader: Boolean = true,
    trailingContent: (@Composable BoxScope.(pillAlpha: Float) -> Unit)? = null
) {
    val clamped = if (showCollapsedHeader) collapseFraction.coerceIn(0f, 1f) else 0f
    val pillAlpha = (1f - clamped).coerceIn(0f, 1f)
    val titleAlpha = ((clamped - 0.35f) / 0.65f).coerceIn(0f, 1f)
    val bgColor = if (alwaysDark) Color(0xFF0A0B0E) else NomaBackground
    val dividerColor = if (alwaysDark) Color.White else NomaOutlineVariant
    val titleColor = if (alwaysDark) CollectionAmbientOnSurface else NomaOnSurface

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(bgColor.copy(alpha = if (alwaysDark) 0.88f * clamped else clamped))
            .drawBehind {
                if (clamped > 0.05f) {
                    drawLine(
                        color = dividerColor.copy(alpha = (if (alwaysDark) 0.12f else 0.28f) * clamped),
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 48dp touch target wrapping a 40dp visual pill
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                val isLight = currentNomaThemeMode == NomaThemeMode.LIGHT
                val useDarkPill = alwaysDark || darkHeroAtRest
                val backPillBg = when {
                    useDarkPill -> Color(0x78000000).copy(alpha = 0.48f * pillAlpha)
                    isLight -> NomaCardSurface.copy(alpha = pillAlpha)
                    else -> NomaBackground.copy(alpha = 0.82f * pillAlpha)
                }
                val backPillBorder = when {
                    useDarkPill -> Color.White.copy(alpha = 0.18f * pillAlpha)
                    isLight -> Color.Black.copy(alpha = 0.08f * pillAlpha)
                    else -> NomaOutlineVariant.copy(alpha = 0.35f * pillAlpha)
                }
                val backIconTint = when {
                    alwaysDark -> Color.White
                    darkHeroAtRest -> lerp(Color.White, NomaOnSurface, clamped)
                    else -> NomaOnSurface
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .then(
                            if (isLight && !useDarkPill && pillAlpha > 0.05f) {
                                Modifier.shadow(
                                    elevation = (4f * pillAlpha).dp,
                                    shape = CircleShape,
                                    clip = false,
                                    ambientColor = Color.Black.copy(alpha = 0.09f * pillAlpha),
                                    spotColor = Color.Black.copy(alpha = 0.07f * pillAlpha)
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clip(CircleShape)
                        .background(backPillBg)
                        .border(
                            width = if (isLight || useDarkPill) 0.75.dp else 1.dp,
                            color = backPillBorder,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = backIconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = titleAlpha }
            )

            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(contentAlignment = Alignment.Center) {
                    trailingContent(pillAlpha)
                }
            } else {
                Spacer(modifier = Modifier.width(12.dp))
            }
        }
    }
}
