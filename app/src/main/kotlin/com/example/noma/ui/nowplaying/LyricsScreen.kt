package com.example.noma.ui.nowplaying

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.noma.data.LyricsRepository
import com.example.noma.data.ParsedLyrics
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.ui.components.TrackArtwork
import com.example.noma.ui.theme.NomaLyricsBackground
import com.example.noma.ui.theme.NomaLyricsOnSurface
import com.example.noma.ui.theme.NomaLyricsOnSurfaceVariant
import com.example.noma.ui.theme.NomaLyricsOutlineVariant
import com.example.noma.ui.theme.NomaLyricsSurface
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.currentNomaThemeMode
import kotlinx.coroutines.flow.StateFlow

private val LyricEase = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

@Composable
fun LyricsOverlayScreen(
    song: Song?,
    positionFlow: StateFlow<Long>?,
    onSeekToMs: (Long) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val density = LocalDensity.current
    var isLoading by remember(song?.id) { mutableStateOf(true) }
    var parsedLyrics by remember(song?.id) { mutableStateOf<ParsedLyrics?>(null) }

    LaunchedEffect(song?.id) {
        isLoading = true
        parsedLyrics = if (song != null) {
            LyricsRepository.loadLyrics(context, song)
        } else {
            null
        }
        isLoading = false
    }

    val listState = rememberLazyListState()
    var activeLineIndex by remember(song?.id, parsedLyrics) { mutableIntStateOf(-1) }

    // Only update Compose state when the active lyric line index actually changes
    LaunchedEffect(parsedLyrics, positionFlow) {
        val lyrics = parsedLyrics
        if (lyrics == null || !lyrics.isSynced || positionFlow == null) {
            activeLineIndex = -1
            return@LaunchedEffect
        }
        positionFlow.collect { posMs ->
            val targetMs = posMs + 150L
            val lines = lyrics.lines
            var lo = 0
            var hi = lines.lastIndex
            var found = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                val t = lines[mid].timeMs ?: Long.MAX_VALUE
                if (t <= targetMs) {
                    found = mid
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            if (activeLineIndex != found) {
                activeLineIndex = found
            }
        }
    }

    // Smooth auto-scroll to keep the active lyric line comfortably centered when not manually dragging
    LaunchedEffect(activeLineIndex) {
        if (activeLineIndex >= 0 && !listState.isScrollInProgress) {
            val offsetPx = with(density) { (-140).dp.roundToPx() }
            listState.animateScrollToItem(index = activeLineIndex, scrollOffset = offsetPx)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NomaLyricsBackground)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        // Same blurred album artwork backdrop as NowPlayingScreen (downsampled to 128x128)
        if (song?.albumArtUri != null) {
            val blurRequest = remember(song.albumArtUri) {
                ImageRequest.Builder(context)
                    .data(song.albumArtUri)
                    .size(128, 128)
                    .build()
            }
            AsyncImage(
                model = blurRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.35f
                        scaleY = 1.35f
                    }
                    .blur(radius = 70.dp)
            )
        }

        // Dark / AMOLED frosted ambient gradient scrim across all app themes
        val isAmoled = currentNomaThemeMode == NomaThemeMode.AMOLED
        val lyricsBgColor = NomaLyricsBackground
        val lyricsScrimBrush = remember(lyricsBgColor, isAmoled) {
            if (isAmoled) {
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to lyricsBgColor.copy(alpha = 0.74f),
                        0.25f to lyricsBgColor.copy(alpha = 0.68f),
                        0.55f to lyricsBgColor.copy(alpha = 0.82f),
                        0.82f to lyricsBgColor.copy(alpha = 0.92f),
                        1.00f to lyricsBgColor.copy(alpha = 0.98f)
                    )
                )
            } else {
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to lyricsBgColor.copy(alpha = 0.68f),
                        0.25f to lyricsBgColor.copy(alpha = 0.62f),
                        0.55f to lyricsBgColor.copy(alpha = 0.76f),
                        0.82f to lyricsBgColor.copy(alpha = 0.88f),
                        1.00f to lyricsBgColor.copy(alpha = 0.95f)
                    )
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(lyricsScrimBrush)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // ── Compact Song Header + Collapse Button ────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackArtwork(
                    artworkUri = song?.albumArtUri,
                    contentDescription = song?.displayTitle,
                    iconSize = 18.dp,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, NomaLyricsOutlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song?.displayTitle ?: "Lyrics",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaLyricsOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song?.artist ?: "",
                        fontSize = 12.sp,
                        color = NomaLyricsOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(NomaLyricsSurface.copy(alpha = 0.72f))
                        .border(1.dp, NomaLyricsOutlineVariant.copy(alpha = 0.45f), CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Close Lyrics",
                        tint = NomaLyricsOnSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // ── Lyrics Body (Full height, no bottom bar) ─────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> {
                        CircularProgressIndicator(
                            color = NomaLyricsOnSurface,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    parsedLyrics == null -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        ) {
                            Text(
                                text = "No lyrics available",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaLyricsOnSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "No embedded lyrics were found in this track's metadata.",
                                fontSize = 13.sp,
                                color = NomaLyricsOnSurfaceVariant
                            )
                        }
                    }
                    else -> {
                        val lyrics = parsedLyrics!!
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    // Soft frosted fade at top and bottom edges
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.00f to Color.Transparent,
                                                0.08f to Color.Black,
                                                0.88f to Color.Black,
                                                1.00f to Color.Transparent
                                            )
                                        ),
                                        blendMode = BlendMode.DstIn
                                    )
                                },
                            contentPadding = PaddingValues(
                                start = 24.dp,
                                end = 24.dp,
                                top = 64.dp,
                                bottom = 180.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            itemsIndexed(
                                items = lyrics.lines,
                                key = { index, line -> "lyric_${index}_${line.timeMs}" }
                            ) { index, line ->
                                val isActive = lyrics.isSynced && index == activeLineIndex
                                val isPast = lyrics.isSynced && activeLineIndex >= 0 && index < activeLineIndex

                                val targetAlpha = when {
                                    !lyrics.isSynced -> 0.88f
                                    isActive -> 1.0f
                                    isPast -> 0.30f
                                    else -> 0.42f
                                }
                                val animatedAlpha by animateFloatAsState(
                                    targetValue = targetAlpha,
                                    animationSpec = tween(durationMillis = 320, easing = LyricEase),
                                    label = "lyric_alpha_$index"
                                )
                                val animatedScale by animateFloatAsState(
                                    targetValue = if (isActive || !lyrics.isSynced) 1.0f else 0.94f,
                                    animationSpec = tween(durationMillis = 340, easing = LyricEase),
                                    label = "lyric_scale_$index"
                                )

                                Text(
                                    text = line.text,
                                    fontSize = if (lyrics.isSynced) 23.sp else 18.sp,
                                    lineHeight = if (lyrics.isSynced) 31.sp else 27.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                                    color = NomaLyricsOnSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            alpha = animatedAlpha
                                            scaleX = animatedScale
                                            scaleY = animatedScale
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                        }
                                        .clip(RoundedCornerShape(10.dp))
                                        .then(
                                            if (line.timeMs != null) {
                                                Modifier.clickable { onSeekToMs(line.timeMs) }
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
