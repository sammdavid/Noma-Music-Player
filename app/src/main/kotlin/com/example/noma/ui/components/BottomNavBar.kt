package com.example.noma.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.noma.NomaScreen
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceHigh
import com.example.noma.ui.theme.NomaSurfaceLowest

private val DockHeight = 58.dp
private val StackedPlayerHeight = 60.dp
private val StackGap = 8.dp
private val DockHorizontalPadding = 16.dp
private val SplitGap = 8.dp
private val DockCornerShape = CircleShape

@Composable
fun NomaBottomBar(
    currentScreen: NomaScreen,
    onNavigate: (NomaScreen) -> Unit,
    modifier: Modifier = Modifier,
    isSplitMode: Boolean = false,
    showMiniPlayer: Boolean = true,
    activeSong: Song? = null,
    isPlaying: Boolean = false,
    audioOutput: String = "Phone Speaker",
    onTogglePlayPause: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    onExpandPlayer: () -> Unit = {},
    onHomeClick: () -> Unit = { onNavigate(NomaScreen.Home) }
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var showDevicesSheet by remember { mutableStateOf(false) }

    val activeDeviceIcon = remember(audioOutput, showDevicesSheet) {
        activeAudioOutputIcon(context)
    }
    val glassStyle = rememberDockGlassStyle()
    val miniPlayerStyle = rememberMiniPlayerStyle()

    // 0f = normal stacked state (Media Player above full-width Navbar)
    // 1f = scrolled-down merged state (Media Player glides down into middle of split Navbar)
    val miniPlayerVisible = showMiniPlayer && activeSong != null
    val miniAlpha by animateFloatAsState(
        targetValue = if (miniPlayerVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "MiniPlayerVisibility"
    )
    val shouldMerge = isSplitMode && miniPlayerVisible
    val t by animateFloatAsState(
        targetValue = if (shouldMerge) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 950f
        ),
        label = "DockMergeMorph"
    )

    val containerHeight = if (miniAlpha > 0.02f) {
        StackedPlayerHeight + StackGap + DockHeight
    } else {
        DockHeight
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(containerHeight),
        contentAlignment = Alignment.BottomCenter
    ) {
        val fullWidth = (maxWidth - DockHorizontalPadding * 2).coerceAtLeast(240.dp)
        val unifiedTabWidth = ((fullWidth - 16.dp - 12.dp) / 4f).coerceAtLeast(56.dp)
        val mergedPlayerWidth = (fullWidth - DockHeight * 2 - SplitGap * 2).coerceAtLeast(100.dp)

        val tabStep = unifiedTabWidth + 4.dp
        val unifiedHomeX = with(density) { (tabStep * -1.5f).toPx() }
        val unifiedSearchX = with(density) { (tabStep * -0.5f).toPx() }
        val unifiedLibraryX = with(density) { (tabStep * 0.5f).toPx() }
        val mergedHomeX = with(density) { (-(fullWidth - DockHeight) / 2f).toPx() }

        val unifiedRightX = with(density) { (tabStep * 1.5f).toPx() }
        val mergedRightX = with(density) { ((fullWidth - DockHeight) / 2f).toPx() }

        val stackedOffsetY = with(density) { (-(DockHeight + StackGap)).toPx() }

        // 1. Unified bottom navbar shell (fades out cleanly as media player descends to merge)
        if (t < 0.6f) {
            Box(
                modifier = Modifier
                    .width(fullWidth)
                    .height(DockHeight)
                    .graphicsLayer {
                        val p = (t / 0.45f).coerceIn(0f, 1f)
                        alpha = 1f - p
                        scaleX = 1f - p * 0.04f
                        scaleY = 1f - p * 0.05f
                    }
                    .dockSurface(glassStyle, DockCornerShape)
            )
        }

        // 2. Center Search & Library tabs in normal navbar (clear out before descending media player lands)
        if (t < 0.45f) {
            Box(
                modifier = Modifier
                    .height(DockHeight)
                    .graphicsLayer {
                        val p = (t / 0.35f).coerceIn(0f, 1f)
                        translationX = unifiedSearchX
                        alpha = 1f - p
                        scaleX = 1f - p * 0.25f
                        scaleY = 1f - p * 0.25f
                    },
                contentAlignment = Alignment.Center
            ) {
                NavIconItem(
                    icon = Icons.Default.Search,
                    label = "Search",
                    selected = currentScreen is NomaScreen.Search,
                    activeTabFill = glassStyle.activeTabFill,
                    activeTabIconTint = glassStyle.activeTabIconTint,
                    enabled = !shouldMerge,
                    width = unifiedTabWidth,
                    onClick = { onNavigate(NomaScreen.Search) }
                )
            }
            Box(
                modifier = Modifier
                    .height(DockHeight)
                    .graphicsLayer {
                        val p = (t / 0.35f).coerceIn(0f, 1f)
                        translationX = unifiedLibraryX
                        alpha = 1f - p
                        scaleX = 1f - p * 0.25f
                        scaleY = 1f - p * 0.25f
                    },
                contentAlignment = Alignment.Center
            ) {
                NavIconItem(
                    icon = Icons.Default.LibraryMusic,
                    label = "Library",
                    selected = currentScreen is NomaScreen.Library,
                    activeTabFill = glassStyle.activeTabFill,
                    activeTabIconTint = glassStyle.activeTabIconTint,
                    enabled = !shouldMerge,
                    width = unifiedTabWidth,
                    onClick = { onNavigate(NomaScreen.Library) }
                )
            }
        }

        // 3. Left edge button — Home (full tab in normal state -> 58dp rounded-square tile when merged)
        MorphEdgeButton(
            icon = Icons.Default.Home,
            label = "Home",
            selected = currentScreen is NomaScreen.Home,
            mergeProgress = t,
            unifiedTabWidth = unifiedTabWidth,
            glassStyle = glassStyle,
            translationXPx = { unifiedHomeX + (mergedHomeX - unifiedHomeX) * t },
            onClick = onHomeClick
        )

        // 4. Right edge button — Profile in normal state -> Library tile when merged
        val showLibraryOnRight = t >= 0.5f
        val rightIconAlpha = if (t < 0.5f) {
            (1f - t * 2f).coerceIn(0f, 1f)
        } else {
            ((t - 0.5f) * 2f).coerceIn(0f, 1f)
        }
        MorphEdgeButton(
            icon = if (showLibraryOnRight) Icons.Default.LibraryMusic else Icons.Default.Settings,
            label = if (showLibraryOnRight) "Library" else "Settings",
            selected = if (showLibraryOnRight) {
                currentScreen is NomaScreen.Library
            } else {
                currentScreen is NomaScreen.Settings
            },
            mergeProgress = t,
            unifiedTabWidth = unifiedTabWidth,
            glassStyle = glassStyle,
            translationXPx = { unifiedRightX + (mergedRightX - unifiedRightX) * t },
            iconAlpha = rightIconAlpha,
            onClick = {
                onNavigate(if (shouldMerge) NomaScreen.Library else NomaScreen.Settings)
            }
        )

        // 5. Morphing Media Player:
        //    t = 0f -> full-width media player floating 8dp above the navbar (with output + play + next)
        //    t = 1f -> glides smoothly down into the exact middle slot between Home & Library
        if (activeSong != null && miniAlpha > 0.02f) {
            val currentPlayerWidth = fullWidth + (mergedPlayerWidth - fullWidth) * t
            val currentPlayerHeight = StackedPlayerHeight + (DockHeight - StackedPlayerHeight) * t
            val extrasProgress = (1f - t * 2.1f).coerceIn(0f, 1f)
            val artworkSize = 44.dp - 2.dp * t
            val hideSlidePx = with(density) { 16.dp.toPx() } * (1f - miniAlpha)

            Row(
                modifier = Modifier
                    .width(currentPlayerWidth)
                    .height(currentPlayerHeight)
                    .graphicsLayer {
                        translationY = stackedOffsetY * (1f - t) + hideSlidePx
                        alpha = miniAlpha
                    }
                    .miniPlayerSurface(miniPlayerStyle, DockCornerShape)
                    .clickable(enabled = miniPlayerVisible, onClick = onExpandPlayer)
                    .padding(start = 8.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackArtwork(
                    artworkUri = activeSong.albumArtUri,
                    contentDescription = activeSong.displayTitle,
                    iconSize = 18.dp,
                    frameShape = DockCornerShape,
                    modifier = Modifier
                        .size(artworkSize)
                        .clip(DockCornerShape)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = activeSong.displayTitle,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = miniPlayerStyle.titleColor,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 2000)
                    )
                    Text(
                        text = activeSong.artist,
                        fontSize = 11.5.sp,
                        color = miniPlayerStyle.subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Device output switcher (visible in stacked state, smoothly collapses as player merges)
                if (extrasProgress > 0.02f) {
                    Box(
                        modifier = Modifier
                            .width(44.dp * extrasProgress)
                            .height(48.dp)
                            .graphicsLayer {
                                alpha = extrasProgress
                                scaleX = 0.6f + 0.4f * extrasProgress
                                scaleY = 0.6f + 0.4f * extrasProgress
                            }
                            .clip(CircleShape)
                            .clickable(enabled = !shouldMerge) { showDevicesSheet = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = activeDeviceIcon,
                            contentDescription = "Audio output devices",
                            tint = miniPlayerStyle.iconTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Play / Pause button (48dp touch target wrapping 38dp visual pill)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(miniPlayerStyle.playButtonBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = miniPlayerStyle.playButtonIconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Next track button (visible in stacked state, smoothly collapses as player merges)
                if (extrasProgress > 0.02f) {
                    Box(
                        modifier = Modifier
                            .width(44.dp * extrasProgress)
                            .height(48.dp)
                            .graphicsLayer {
                                alpha = extrasProgress
                                scaleX = 0.6f + 0.4f * extrasProgress
                                scaleY = 0.6f + 0.4f * extrasProgress
                            }
                            .clip(CircleShape)
                            .clickable(enabled = !shouldMerge, onClick = onSkipNext),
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
        }
    }

    if (showDevicesSheet) {
        AudioOutputBottomSheet(
            audioOutput = audioOutput,
            onDismiss = { showDevicesSheet = false }
        )
    }
}

@Composable
private fun Modifier.dockSurface(
    glassStyle: DockGlassStyle,
    shape: Shape = DockCornerShape
): Modifier =
    this
        .graphicsLayer {
            shadowElevation = glassStyle.shadowElevationDp.toPx()
            this.shape = shape
            clip = true
            ambientShadowColor = glassStyle.ambientShadowColor
            spotShadowColor = glassStyle.spotShadowColor
        }
        .background(glassStyle.fillBrush, shape)
        .border(0.75.dp, glassStyle.borderBrush, shape)

@Composable
private fun Modifier.miniPlayerSurface(
    miniPlayerStyle: MiniPlayerStyle,
    shape: Shape = DockCornerShape
): Modifier =
    this
        .graphicsLayer {
            shadowElevation = miniPlayerStyle.shadowElevationDp.toPx()
            this.shape = shape
            clip = true
            ambientShadowColor = miniPlayerStyle.ambientShadowColor
            spotShadowColor = miniPlayerStyle.spotShadowColor
        }
        .background(miniPlayerStyle.fillBrush, shape)
        .border(0.75.dp, miniPlayerStyle.borderBrush, shape)

@Composable
private fun MorphEdgeButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    mergeProgress: Float,
    unifiedTabWidth: Dp,
    glassStyle: DockGlassStyle,
    translationXPx: () -> Float,
    onClick: () -> Unit,
    iconAlpha: Float = 1f
) {
    val labelAlpha = (1f - mergeProgress * 3.0f).coerceIn(0f, 1f)
    val outerWidth = unifiedTabWidth + (DockHeight - unifiedTabWidth) * mergeProgress
    val pillWidth = unifiedTabWidth + (46.dp - unifiedTabWidth) * mergeProgress

    Box(
        modifier = Modifier
            .width(outerWidth)
            .height(DockHeight)
            .graphicsLayer {
                translationX = translationXPx()
            },
        contentAlignment = Alignment.Center
    ) {
        // Detached rounded-square tile surface fades in as navbar splits around the merged player
        if (mergeProgress > 0.01f) {
            Box(
                modifier = Modifier
                    .size(DockHeight)
                    .graphicsLayer {
                        alpha = (mergeProgress * 1.8f).coerceIn(0f, 1f)
                    }
                    .dockSurface(glassStyle, DockCornerShape)
            )
        }

        Row(
            modifier = Modifier
                .width(pillWidth)
                .height(48.dp)
                .clip(DockCornerShape)
                .background(if (selected) glassStyle.activeTabFill else Color.Transparent)
                .selectable(
                    selected = selected,
                    role = Role.Tab,
                    onClick = onClick
                ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) glassStyle.activeTabIconTint else NomaOnSurfaceVariant,
                modifier = Modifier
                    .size(21.dp)
                    .graphicsLayer { alpha = iconAlpha }
            )
        }
    }
}

@Composable
private fun NavIconItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    activeTabFill: Color,
    activeTabIconTint: Color,
    width: Dp,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .width(width)
            .height(48.dp)
            .clip(DockCornerShape)
            .background(if (selected) activeTabFill else Color.Transparent)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.Tab,
                onClick = onClick
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) activeTabIconTint else NomaOnSurfaceVariant,
            modifier = Modifier.size(21.dp)
        )
    }
}
