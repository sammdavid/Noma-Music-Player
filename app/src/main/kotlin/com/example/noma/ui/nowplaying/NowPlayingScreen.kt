package com.example.noma.ui.nowplaying

import android.app.Activity
import android.widget.Toast
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOn
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ShuffleOn
import androidx.media3.common.Player
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.noma.NomaScreen
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.player.PlayerViewModel
import com.example.noma.ui.components.AudioOutputBottomSheet
import com.example.noma.ui.components.MinimalScrubber
import com.example.noma.ui.components.TrackOptionsBottomSheet
import com.example.noma.ui.components.WaveformScrubber
import com.example.noma.ui.components.activeAudioOutputIcon
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaPrimary
import com.example.noma.ui.theme.NomaPrimaryContainer
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.NowPlayingScrubberStyle
import com.example.noma.ui.theme.currentNomaAppearance
import com.example.noma.ui.theme.currentNomaThemeMode
import kotlinx.coroutines.delay

private val HorizontalMargin = 24.dp
// Outer horizontal padding for 48dp IconButton rows so 22dp outer glyphs align flush to HorizontalMargin (11 + 13 = 24dp)
private val TransportRowHorizontalPadding = 11.dp
private val NowPlayingBg = Color(0xFF000000)
private val NowPlayingOnSurface = Color(0xFFF5F5F5)
private val NowPlayingOnSurfaceVariant = Color(0xFFA8AAB0)
private val NowPlayingOutline = Color(0xFF7C7F86)

// Snappy, modern fluid easing curve
private val FluidEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

@Composable
fun NowPlayingScreen(
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel? = null,
    onOpenQueue: () -> Unit = {},
    onNavigate: (NomaScreen) -> Unit = {}
) {
    val currentSong by playerViewModel?.currentSong?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }
    val isPlayingState by playerViewModel?.isPlaying?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val audioOutput by playerViewModel?.audioOutput?.collectAsStateWithLifecycle() ?: remember { mutableStateOf("Phone Speaker") }
    val isShuffle by playerViewModel?.isShuffleEnabled?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val repeatMode by playerViewModel?.repeatMode?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(Player.REPEAT_MODE_OFF) }

    val context = LocalContext.current
    val view = LocalView.current
    val appThemeMode = currentNomaThemeMode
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

    var showAudioOutputSheet by remember { mutableStateOf(false) }
    var showTrackOptionsSheet by remember { mutableStateOf(false) }
    var showLyricsOverlay by remember { mutableStateOf(false) }
    val activeDeviceIcon = remember(audioOutput, showAudioOutputSheet) { activeAudioOutputIcon(context) }

    val userPlaylists by playerViewModel?.userPlaylists?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptyList()) }
    val favoriteSongIds by playerViewModel?.favoriteSongIds?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptyList()) }
    val isFavorite = currentSong?.id?.let { it in favoriteSongIds } == true

    // Dual mode: starts in Normal mode, auto-morphs to Immersive mode after configured delay when enabled
    val appearance = currentNomaAppearance
    val immersiveEnabled = appearance.nowPlayingImmersiveEnabled
    val immersiveDelayMs = appearance.nowPlayingImmersiveDelaySec * 1000L
    var isImmersive by remember { mutableStateOf(false) }

    LaunchedEffect(isImmersive, immersiveEnabled, immersiveDelayMs) {
        if (!immersiveEnabled) {
            isImmersive = false
        } else if (!isImmersive) {
            delay(immersiveDelayMs)
            isImmersive = true
        }
    }

    // Snappy, highly responsive 320ms fluid transition
    val morphFraction by animateFloatAsState(
        targetValue = if (immersiveEnabled && isImmersive) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FluidEasing),
        label = "immersive_morph"
    )

    val activeSong = currentSong

    // Interactive swipe-down-to-dismiss state (supports quick flicks + short drag)
    var rawDragOffsetY by remember { mutableFloatStateOf(0f) }
    var lastDragDelta by remember { mutableFloatStateOf(0f) }
    var isDraggingDown by remember { mutableStateOf(false) }
    val animatedDragOffsetY by animateFloatAsState(
        targetValue = rawDragOffsetY,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "now_playing_swipe_down"
    )
    val effectiveOffsetY = if (isDraggingDown) rawDragOffsetY else animatedDragOffsetY
    val dismissThresholdPx = with(LocalDensity.current) { 80.dp.toPx() }
    val flickVelocityPx = with(LocalDensity.current) { 8.dp.toPx() }

    // Full-screen locked layout with dynamic ambient artwork background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = effectiveOffsetY
            }
            .clipToBounds()
            .background(NowPlayingBg)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        isDraggingDown = true
                        lastDragDelta = 0f
                    },
                    onDragEnd = {
                        isDraggingDown = false
                        if (rawDragOffsetY > dismissThresholdPx || (rawDragOffsetY > 24f && lastDragDelta > flickVelocityPx)) {
                            onBack()
                        } else {
                            rawDragOffsetY = 0f
                        }
                    },
                    onDragCancel = {
                        isDraggingDown = false
                        rawDragOffsetY = 0f
                    },
                    onVerticalDrag = { _, dragAmount ->
                        lastDragDelta = dragAmount
                        rawDragOffsetY = (rawDragOffsetY + dragAmount).coerceAtLeast(0f)
                    }
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (immersiveEnabled) {
                    isImmersive = !isImmersive
                }
            }
    ) {
        // ── Ambient Background Layer (Downsampled Blurred Album Artwork) ──
        if (activeSong?.albumArtUri != null) {
            val blurRequest = remember(activeSong.albumArtUri) {
                ImageRequest.Builder(context)
                    .data(activeSong.albumArtUri)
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

        // Ambient Frosted Gradient Scrim (unified AMOLED/Dark frosted backdrop across all themes)
        val ambientBgColor = NowPlayingBg
        val ambientScrimBrush = remember(ambientBgColor) {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to ambientBgColor.copy(alpha = 0.42f),
                    0.22f to ambientBgColor.copy(alpha = 0.26f),
                    0.48f to ambientBgColor.copy(alpha = 0.42f),
                    0.66f to ambientBgColor.copy(alpha = 0.56f),
                    0.84f to ambientBgColor.copy(alpha = 0.66f),
                    1.00f to ambientBgColor.copy(alpha = 0.74f)
                )
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ambientScrimBrush)
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val topBarSlotHeight = 56.dp
            val topBarToArtworkGap = 12.dp
            val baseTopBarHeight = statusBarHeight + topBarSlotHeight
            val animatedTopHeight = lerp(baseTopBarHeight, 0.dp, morphFraction)
            val animatedTopGap = lerp(topBarToArtworkGap, 0.dp, morphFraction)

            // Cap artwork height on compact / 3-button-nav screens so bottom controls never clip
            val normalArtHeight = (maxWidth - HorizontalMargin * 2)
                .coerceAtMost((maxHeight - baseTopBarHeight - topBarToArtworkGap - 256.dp).coerceAtLeast(180.dp))
            val immersiveArtHeight = (maxWidth / 0.78f)
                .coerceAtMost((maxHeight - 280.dp).coerceAtLeast(220.dp))
            val currentArtHeight = lerp(normalArtHeight, immersiveArtHeight, morphFraction)

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // ── Section 1: Minimal Top Navigation Bar (32dp circles aligned to 24dp rail) ──
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(animatedTopHeight)
                        .graphicsLayer {
                            // Rapid fade out so the buttons disappear while still fully round
                            alpha = (1f - morphFraction * 2.2f).coerceIn(0f, 1f)
                            translationY = -morphFraction * 14f
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .padding(top = statusBarHeight, start = 16.dp, end = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 48dp touch target wrapping 32dp circular collapse button (16 + 8 = 24dp rail)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(enabled = morphFraction < 0.2f, onClick = onBack),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(NowPlayingBg.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Collapse",
                                    tint = NowPlayingOnSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Understated uppercase tracker label
                        Text(
                            text = "NOW PLAYING",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 3.sp,
                            color = NowPlayingOnSurface
                        )

                        // 48dp touch target wrapping 32dp circular 3-dot track options button (16 + 8 = 24dp rail)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(enabled = morphFraction < 0.2f && activeSong != null) {
                                    showTrackOptionsSheet = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(NowPlayingBg.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Track options",
                                    tint = NowPlayingOnSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(animatedTopGap))

                // ── Section 2: Artwork with Seamless Gradient Dissolve Blend ─────────
                // Normal mode: Inset square aligned to the 24dp rail with 20dp rounded corners
                // Immersive mode: Full-bleed edge-to-edge (0dp margins & corners) dissolving into backdrop
                val artHorizontalMargin = lerp(HorizontalMargin, 0.dp, morphFraction)
                val artCornerRadius = lerp(20.dp, 0.dp, morphFraction)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = artHorizontalMargin)
                        .height(currentArtHeight)
                        .shadow(
                            elevation = (8f * (1f - morphFraction)).dp,
                            shape = RoundedCornerShape(artCornerRadius)
                        )
                        .clip(RoundedCornerShape(artCornerRadius))
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            drawContent()
                            if (morphFraction > 0.01f) {
                                // Smooth gradient mask that dissolves the bottom into the ambient background
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.00f to Color.Black,
                                            0.58f to Color.Black,
                                            0.76f to Color.Black.copy(alpha = 1f - morphFraction * 0.40f),
                                            0.90f to Color.Black.copy(alpha = 1f - morphFraction * 0.82f),
                                            1.00f to Color.Black.copy(alpha = 1f - morphFraction)
                                        )
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (immersiveEnabled) {
                                isImmersive = !isImmersive
                            }
                        }
                ) {
                    if (activeSong?.albumArtUri != null) {
                        AsyncImage(
                            model = activeSong.albumArtUri,
                            contentDescription = activeSong.displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(NomaPrimaryContainer, NomaPrimary)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = "Cover Art",
                                tint = NomaOnPrimary.copy(alpha = 0.7f),
                                modifier = Modifier.size(64.dp)
                            )
                        }
                    }
                }

                // ── Bottom Content Column (unified 24dp visual rail across text, scrubber & buttons) ─
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.weight(0.4f))

                    // ── Section 3: Track Information ──────────────────────────────────
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = HorizontalMargin),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = activeSong?.displayTitle ?: "No Song Selected",
                            fontSize = 22.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = NowPlayingOnSurface,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 2000)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = activeSong?.artist ?: "Unknown Artist",
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Medium,
                            color = NowPlayingOnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!activeSong?.album.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = activeSong.album,
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Normal,
                                color = NowPlayingOnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(0.5f))

                    // ── Section 4: Playback Scrubber (isolated 10 Hz scope) ──
                    NowPlayingScrubberSection(
                        activeSong = activeSong,
                        isPlaying = isPlayingState,
                        playerViewModel = playerViewModel,
                        scrubberStyle = appearance.nowPlayingScrubberStyle,
                        modifier = Modifier.padding(horizontal = HorizontalMargin)
                    )

                    Spacer(modifier = Modifier.weight(0.6f))

                    // ── Section 5: Tactile Transport Controls (5 equal 48dp columns, outer glyphs on 24dp rail) ─
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TransportRowHorizontalPadding),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Far Left: Shuffle toggle (22dp glyph flush to 24dp rail)
                        IconButton(
                            onClick = { playerViewModel?.toggleShuffle() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isShuffle) Icons.Default.ShuffleOn else Icons.Default.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (isShuffle) NowPlayingOnSurface else NowPlayingOutline,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // Center Left: Previous track
                        IconButton(
                            onClick = { playerViewModel?.skipPrevious() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = "Previous Track",
                                tint = NowPlayingOnSurface,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        // Center Hero: Open, unboxed Play/Pause icon
                        IconButton(
                            onClick = { playerViewModel?.togglePlayPause() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlayingState) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlayingState) "Pause" else "Play",
                                tint = NowPlayingOnSurface,
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        // Center Right: Next track
                        IconButton(
                            onClick = { playerViewModel?.skipNext() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Next Track",
                                tint = NowPlayingOnSurface,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        // Far Right: Repeat cycle toggle (22dp glyph flush to 24dp rail)
                        IconButton(
                            onClick = { playerViewModel?.cycleRepeatMode() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            val repeatIcon = when (repeatMode) {
                                Player.REPEAT_MODE_ONE -> Icons.Default.RepeatOne
                                Player.REPEAT_MODE_ALL -> Icons.Default.RepeatOn
                                else -> Icons.Default.Repeat
                            }
                            Icon(
                                imageVector = repeatIcon,
                                contentDescription = "Repeat",
                                tint = if (repeatMode != Player.REPEAT_MODE_OFF) NowPlayingOnSurface else NowPlayingOutline,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(0.4f))

                    // ── Section 6: Secondary Utility Row (locked directly to Prev / Play / Next columns) ─
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TransportRowHorizontalPadding)
                            .padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(modifier = Modifier.size(48.dp))

                        // Lyrics action (aligned directly under Previous)
                        IconButton(
                            onClick = { showLyricsOverlay = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = KaraokeMicIcon,
                                contentDescription = "Lyrics",
                                tint = NowPlayingOnSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Queue Maker action (aligned directly under Play/Pause)
                        IconButton(
                            onClick = onOpenQueue,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = "Queue Maker",
                                tint = NowPlayingOnSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Audio Output Device selector action (aligned directly under Next)
                        IconButton(
                            onClick = { showAudioOutputSheet = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = activeDeviceIcon,
                                contentDescription = "Audio Output Device",
                                tint = NowPlayingOnSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.size(48.dp))
                    }
                }
            }
        }

        if (showAudioOutputSheet) {
            AudioOutputBottomSheet(
                audioOutput = audioOutput,
                onDismiss = { showAudioOutputSheet = false }
            )
        }

        if (showTrackOptionsSheet && activeSong != null) {
            TrackOptionsBottomSheet(
                song = activeSong,
                userPlaylists = userPlaylists,
                isFavorite = isFavorite,
                onDismiss = { showTrackOptionsSheet = false },
                onToggleFavorite = {
                    playerViewModel?.toggleFavorite(activeSong.id)
                    Toast.makeText(
                        context,
                        if (isFavorite) "Removed from Favorites" else "Added to Favorites",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onPlayNext = {
                    playerViewModel?.playNext(activeSong)
                    Toast.makeText(context, "Playing next: ${activeSong.displayTitle}", Toast.LENGTH_SHORT).show()
                },
                onAddToQueue = {
                    playerViewModel?.addToQueue(activeSong)
                    Toast.makeText(context, "Added to queue: ${activeSong.displayTitle}", Toast.LENGTH_SHORT).show()
                },
                onAddToPlaylist = { targetPl ->
                    val updatedIds = (targetPl.songIds + activeSong.id).distinct()
                    playerViewModel?.updatePlaylistSongs(targetPl.id, updatedIds)
                    Toast.makeText(context, "Added to \"${targetPl.name}\"", Toast.LENGTH_SHORT).show()
                },
                onGoToAlbum = { albumName ->
                    onNavigate(NomaScreen.Album(albumName))
                },
                onGoToArtist = { artistName ->
                    onNavigate(NomaScreen.Artist(artistName))
                },
                onOpenMetadataEditor = {
                    onNavigate(NomaScreen.MetadataUtility(initialSongId = activeSong.id))
                }
            )
        }

        AnimatedVisibility(
            visible = showLyricsOverlay,
            enter = slideInVertically(
                initialOffsetY = { it / 6 },
                animationSpec = tween(durationMillis = 260, easing = FluidEasing)
            ) + fadeIn(animationSpec = tween(durationMillis = 220)),
            exit = slideOutVertically(
                targetOffsetY = { it / 6 },
                animationSpec = tween(durationMillis = 220, easing = FluidEasing)
            ) + fadeOut(animationSpec = tween(durationMillis = 180))
        ) {
            LyricsOverlayScreen(
                song = activeSong,
                positionFlow = playerViewModel?.currentPosition,
                onSeekToMs = { ms -> playerViewModel?.seekToMs(ms) },
                onClose = { showLyricsOverlay = false }
            )
        }
    }
}

@Composable
private fun NowPlayingScrubberSection(
    activeSong: Song?,
    isPlaying: Boolean,
    playerViewModel: PlayerViewModel?,
    scrubberStyle: NowPlayingScrubberStyle,
    modifier: Modifier = Modifier
) {
    val progress by playerViewModel?.progress?.collectAsStateWithLifecycle() ?: remember { mutableFloatStateOf(0f) }
    val currentPosition by playerViewModel?.currentPosition?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val totalDurationMs = activeSong?.duration ?: 0L
    val effectivePosMs = if (isScrubbing) (scrubFraction * totalDurationMs).toLong() else currentPosition
    val remainingMs = (totalDurationMs - effectivePosMs).coerceAtLeast(0L)
    val elapsedMinutes = (effectivePosMs / 1000) / 60
    val elapsedSeconds = (effectivePosMs / 1000) % 60
    val remMinutes = (remainingMs / 1000) / 60
    val remSeconds = (remainingMs / 1000) % 60

    Column(modifier = modifier.fillMaxWidth()) {
        when (scrubberStyle) {
            NowPlayingScrubberStyle.WAVEFORM -> {
                WaveformScrubber(
                    song = activeSong,
                    progress = progress,
                    isPlaying = isPlaying,
                    barCount = 52,
                    barWidth = 3.dp,
                    containerHeight = 32.dp,
                    minBarHeight = 5.dp,
                    maxBarHeight = 28.dp,
                    playedColor = NowPlayingOnSurface,
                    unplayedColor = NowPlayingOnSurface.copy(alpha = 0.20f),
                    showPlayhead = false,
                    onScrubbing = { scrubbing, fraction ->
                        isScrubbing = scrubbing
                        scrubFraction = fraction
                    },
                    onSeek = { fraction -> playerViewModel?.seekTo(fraction) }
                )
            }
            NowPlayingScrubberStyle.MINIMAL -> {
                MinimalScrubber(
                    progress = progress,
                    containerHeight = 32.dp,
                    playedColor = NowPlayingOnSurface,
                    unplayedColor = NowPlayingOnSurface.copy(alpha = 0.20f),
                    onScrubbing = { scrubbing, fraction ->
                        isScrubbing = scrubbing
                        scrubFraction = fraction
                    },
                    onSeek = { fraction -> playerViewModel?.seekTo(fraction) }
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "%02d:%02d".format(elapsedMinutes, elapsedSeconds),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = NowPlayingOnSurface
            )
            Text(
                text = "-%02d:%02d".format(remMinutes, remSeconds),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = NowPlayingOnSurfaceVariant
            )
        }
    }
}

/** Handheld stage/karaoke microphone icon for the Lyrics action. */
private val KaraokeMicIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "KaraokeMic",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Round ball grille
        path(fill = SolidColor(Color.Black)) {
            moveTo(12.29f, 6.01f)
            arcTo(4.3f, 4.3f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17.99f, 11.71f)
            close()
        }
        // Tapered handheld handle with collar gap
        path(fill = SolidColor(Color.Black)) {
            moveTo(12.45f, 8.01f)
            lineTo(15.99f, 11.55f)
            lineTo(6.26f, 19.36f)
            arcTo(1.15f, 1.15f, 0f, isMoreThanHalf = false, isPositiveArc = true, 4.64f, 17.74f)
            close()
        }
    }.build()
}
