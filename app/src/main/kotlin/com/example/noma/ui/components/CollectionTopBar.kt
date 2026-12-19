package com.example.noma.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOutlineVariant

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
    trailingContent: (@Composable BoxScope.(pillAlpha: Float) -> Unit)? = null
) {
    val clamped = collapseFraction.coerceIn(0f, 1f)
    val pillAlpha = (1f - clamped).coerceIn(0f, 1f)
    val titleAlpha = ((clamped - 0.35f) / 0.65f).coerceIn(0f, 1f)
    val bgColor = NomaBackground
    val dividerColor = NomaOutlineVariant

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(bgColor.copy(alpha = clamped))
            .drawBehind {
                if (clamped > 0.05f) {
                    drawLine(
                        color = dividerColor.copy(alpha = 0.28f * clamped),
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
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(NomaBackground.copy(alpha = 0.82f * pillAlpha))
                        .border(
                            width = 1.dp,
                            color = NomaOutlineVariant.copy(alpha = 0.35f * pillAlpha),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = NomaOnSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface,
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
