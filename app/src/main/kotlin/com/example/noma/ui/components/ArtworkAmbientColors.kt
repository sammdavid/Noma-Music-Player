package com.example.noma.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.currentNomaThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class DockGlassStyle(
    val fillBrush: Brush,
    val borderBrush: Brush,
    val activeTabFill: Color,
    val activeTabIconTint: Color,
    val shadowElevationDp: Dp,
    val ambientShadowColor: Color,
    val spotShadowColor: Color
)

data class MiniPlayerStyle(
    val fillTopColor: Color,
    val fillBottomColor: Color,
    val borderTopColor: Color,
    val borderBottomColor: Color,
    val titleColor: Color,
    val subtitleColor: Color,
    val iconTint: Color,
    val playButtonBg: Color,
    val playButtonIconTint: Color,
    val shadowElevationDp: Dp,
    val ambientShadowColor: Color,
    val spotShadowColor: Color
) {
    val fillBrush: Brush = Brush.verticalGradient(listOf(fillTopColor, fillBottomColor))
    val borderBrush: Brush = Brush.verticalGradient(listOf(borderTopColor, borderBottomColor))
}

val CollectionDarkMiniPlayerStyle = MiniPlayerStyle(
    fillTopColor = Color(0xFF22242B),
    fillBottomColor = Color(0xFF13151A),
    borderTopColor = Color.White.copy(alpha = 0.12f),
    borderBottomColor = Color.White.copy(alpha = 0.03f),
    titleColor = Color(0xFFF5F5F5),
    subtitleColor = Color(0xFFA8AAB0),
    iconTint = Color(0xFFF5F5F5),
    playButtonBg = Color.White,
    playButtonIconTint = Color(0xFF111113),
    shadowElevationDp = 10.dp,
    ambientShadowColor = Color(0x40000000),
    spotShadowColor = Color(0x33000000)
)

fun lerpMiniPlayerStyle(
    start: MiniPlayerStyle,
    stop: MiniPlayerStyle,
    fraction: Float
): MiniPlayerStyle {
    val f = fraction.coerceIn(0f, 1f)
    if (f <= 0.001f) return start
    if (f >= 0.999f) return stop
    return MiniPlayerStyle(
        fillTopColor = lerp(start.fillTopColor, stop.fillTopColor, f),
        fillBottomColor = lerp(start.fillBottomColor, stop.fillBottomColor, f),
        borderTopColor = lerp(start.borderTopColor, stop.borderTopColor, f),
        borderBottomColor = lerp(start.borderBottomColor, stop.borderBottomColor, f),
        titleColor = lerp(start.titleColor, stop.titleColor, f),
        subtitleColor = lerp(start.subtitleColor, stop.subtitleColor, f),
        iconTint = lerp(start.iconTint, stop.iconTint, f),
        playButtonBg = lerp(start.playButtonBg, stop.playButtonBg, f),
        playButtonIconTint = lerp(start.playButtonIconTint, stop.playButtonIconTint, f),
        shadowElevationDp = lerp(start.shadowElevationDp, stop.shadowElevationDp, f),
        ambientShadowColor = lerp(start.ambientShadowColor, stop.ambientShadowColor, f),
        spotShadowColor = lerp(start.spotShadowColor, stop.spotShadowColor, f)
    )
}

data class SurfaceCardStyle(
    val fillBrush: Brush,
    val borderBrush: Brush,
    val borderWidth: Dp,
    val shadowElevationDp: Dp,
    val ambientShadowColor: Color,
    val spotShadowColor: Color
)

@Composable
fun rememberDockGlassStyle(): DockGlassStyle {
    val mode = currentNomaThemeMode
    return remember(mode) {
        when (mode) {
            NomaThemeMode.LIGHT -> DockGlassStyle(
                fillBrush = Brush.verticalGradient(
                    listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFECECF1)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(
                        Color(0x0D000000),
                        Color(0x20000000)
                    )
                ),
                activeTabFill = Color(0xFF111113).copy(alpha = 0.09f),
                activeTabIconTint = Color(0xFF111113),
                shadowElevationDp = 14.dp,
                ambientShadowColor = Color(0x28000000),
                spotShadowColor = Color(0x22000000)
            )
            NomaThemeMode.DARK -> DockGlassStyle(
                fillBrush = Brush.verticalGradient(
                    listOf(
                        Color(0xFF282B34),
                        Color(0xFF1A1C22)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.045f),
                        Color.White.copy(alpha = 0.012f)
                    )
                ),
                activeTabFill = Color.White.copy(alpha = 0.10f),
                activeTabIconTint = NomaOnSurface,
                shadowElevationDp = 8.dp,
                ambientShadowColor = Color(0x33000000),
                spotShadowColor = Color(0x26000000)
            )
            NomaThemeMode.AMOLED -> DockGlassStyle(
                fillBrush = Brush.verticalGradient(
                    listOf(
                        Color(0xFF1F1F1F),
                        Color(0xFF111111)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.045f),
                        Color.White.copy(alpha = 0.012f)
                    )
                ),
                activeTabFill = Color.White.copy(alpha = 0.11f),
                activeTabIconTint = NomaOnSurface,
                shadowElevationDp = 8.dp,
                ambientShadowColor = Color(0x33000000),
                spotShadowColor = Color(0x26000000)
            )
        }
    }
}

@Composable
fun rememberMiniPlayerStyle(): MiniPlayerStyle {
    val mode = currentNomaThemeMode
    val dockStyle = rememberDockGlassStyle()
    return remember(mode, dockStyle) {
        when (mode) {
            NomaThemeMode.LIGHT -> MiniPlayerStyle(
                fillTopColor = Color(0xFFFFFFFF),
                fillBottomColor = Color(0xFFECECF1),
                borderTopColor = Color(0x0D000000),
                borderBottomColor = Color(0x20000000),
                titleColor = Color(0xFF111113),
                subtitleColor = Color(0xFF636369),
                iconTint = Color(0xFF111113),
                playButtonBg = Color(0xFF111113),
                playButtonIconTint = Color(0xFFFFFFFF),
                shadowElevationDp = 14.dp,
                ambientShadowColor = Color(0x28000000),
                spotShadowColor = Color(0x22000000)
            )
            NomaThemeMode.DARK -> MiniPlayerStyle(
                fillTopColor = Color(0xFF282B34),
                fillBottomColor = Color(0xFF1A1C22),
                borderTopColor = Color.White.copy(alpha = 0.045f),
                borderBottomColor = Color.White.copy(alpha = 0.012f),
                titleColor = NomaOnSurface,
                subtitleColor = NomaOnSurfaceVariant,
                iconTint = NomaOnSurface,
                playButtonBg = NomaOnSurface,
                playButtonIconTint = NomaOnPrimary,
                shadowElevationDp = dockStyle.shadowElevationDp,
                ambientShadowColor = dockStyle.ambientShadowColor,
                spotShadowColor = dockStyle.spotShadowColor
            )
            NomaThemeMode.AMOLED -> MiniPlayerStyle(
                fillTopColor = Color(0xFF1F1F1F),
                fillBottomColor = Color(0xFF111111),
                borderTopColor = Color.White.copy(alpha = 0.045f),
                borderBottomColor = Color.White.copy(alpha = 0.012f),
                titleColor = NomaOnSurface,
                subtitleColor = NomaOnSurfaceVariant,
                iconTint = NomaOnSurface,
                playButtonBg = NomaOnSurface,
                playButtonIconTint = NomaOnPrimary,
                shadowElevationDp = dockStyle.shadowElevationDp,
                ambientShadowColor = dockStyle.ambientShadowColor,
                spotShadowColor = dockStyle.spotShadowColor
            )
        }
    }
}

@Composable
fun rememberHomeCardStyle(): SurfaceCardStyle {
    val mode = currentNomaThemeMode
    return remember(mode) {
        when (mode) {
            NomaThemeMode.LIGHT -> SurfaceCardStyle(
                fillBrush = Brush.verticalGradient(
                    listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFF4F4F7)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(
                        Color(0x12000000),
                        Color(0x24000000)
                    )
                ),
                borderWidth = 0.85.dp,
                shadowElevationDp = 12.dp,
                ambientShadowColor = Color(0x2C000000),
                spotShadowColor = Color(0x24000000)
            )
            NomaThemeMode.DARK -> SurfaceCardStyle(
                fillBrush = Brush.verticalGradient(
                    listOf(
                        Color(0xFF1F2127),
                        Color(0xFF15171C)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.045f),
                        Color.White.copy(alpha = 0.012f)
                    )
                ),
                borderWidth = 1.dp,
                shadowElevationDp = 0.dp,
                ambientShadowColor = Color.Transparent,
                spotShadowColor = Color.Transparent
            )
            NomaThemeMode.AMOLED -> SurfaceCardStyle(
                fillBrush = Brush.verticalGradient(
                    listOf(
                        Color(0xFF131313),
                        Color(0xFF0A0A0A)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.045f),
                        Color.White.copy(alpha = 0.012f)
                    )
                ),
                borderWidth = 1.dp,
                shadowElevationDp = 0.dp,
                ambientShadowColor = Color.Transparent,
                spotShadowColor = Color.Transparent
            )
        }
    }
}

/**
 * Applies the architectural elevated surface treatment (soft diffuse drop shadow in Light mode,
 * clean fill + hairline border across all themes).
 */
@Composable
fun Modifier.nomaCardSurface(
    cardStyle: SurfaceCardStyle,
    shape: Shape
): Modifier = this
    .then(
        if (cardStyle.shadowElevationDp > 0.dp) {
            Modifier.shadow(
                elevation = cardStyle.shadowElevationDp,
                shape = shape,
                clip = false,
                ambientColor = cardStyle.ambientShadowColor,
                spotColor = cardStyle.spotShadowColor
            )
        } else {
            Modifier
        }
    )
    .clip(shape)
    .background(cardStyle.fillBrush)
    .border(cardStyle.borderWidth, cardStyle.borderBrush, shape)

/**
 * Adds a subtle, airy contact shadow ONLY in Light mode so white pills, inputs, and artwork
 * frames lift crisply off the architectural stone canvas without affecting Dark or AMOLED modes.
 */
@Composable
fun Modifier.nomaLightShadow(
    shape: Shape,
    elevation: Dp = 6.dp,
    ambientAlpha: Float = 0.16f,
    spotAlpha: Float = 0.13f
): Modifier = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
    this.shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = Color.Black.copy(alpha = ambientAlpha),
        spotColor = Color.Black.copy(alpha = spotAlpha)
    )
} else {
    this
}

data class ArtworkAmbientPalette(
    val primary: Color,
    val secondary: Color
)

private val DefaultAmbientPalette = ArtworkAmbientPalette(
    primary = Color(0xFF6B707B),
    secondary = Color(0xFF3E4149)
)

private val artworkPaletteCache = ConcurrentHashMap<String, ArtworkAmbientPalette>()

/**
 * Extracts and caches dominant/vibrant colors from [artworkUri] off the main thread using
 * AndroidX Palette so frosted ambient gradients scroll at a locked 120fps on all API levels.
 */
@Composable
fun rememberArtworkAmbientPalette(artworkUri: Uri?): ArtworkAmbientPalette {
    val context = LocalContext.current
    val key = artworkUri?.toString()
    var palette by remember(key) {
        mutableStateOf(if (key != null) artworkPaletteCache[key] ?: DefaultAmbientPalette else DefaultAmbientPalette)
    }

    LaunchedEffect(key) {
        if (artworkUri == null || key == null) {
            palette = DefaultAmbientPalette
            return@LaunchedEffect
        }
        val cached = artworkPaletteCache[key]
        if (cached != null) {
            palette = cached
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(64, 64)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult
                val bitmap = result?.drawable?.toBitmap() ?: return@runCatching null
                val p = Palette.from(bitmap).maximumColorCount(12).generate()
                val primaryInt = p.vibrantSwatch?.rgb
                    ?: p.lightVibrantSwatch?.rgb
                    ?: p.mutedSwatch?.rgb
                    ?: p.dominantSwatch?.rgb
                val secondaryInt = p.darkMutedSwatch?.rgb
                    ?: p.darkVibrantSwatch?.rgb
                    ?: p.mutedSwatch?.rgb
                    ?: primaryInt
                if (primaryInt != null && secondaryInt != null) {
                    ArtworkAmbientPalette(
                        primary = Color(primaryInt),
                        secondary = Color(secondaryInt)
                    )
                } else {
                    null
                }
            }.getOrNull()
        }
        if (extracted != null) {
            if (artworkPaletteCache.size > 160) {
                artworkPaletteCache.clear()
            }
            artworkPaletteCache[key] = extracted
            palette = extracted
        }
    }

    return palette
}

/**
 * Theme-adaptive frosted ambient card brush for horizontal rows (Recently Played) and mini decks (Jump Back In).
 */
@Composable
fun rememberFrostedArtworkCardBrush(
    artworkPalette: ArtworkAmbientPalette,
    vertical: Boolean = false
): Pair<Brush, Brush> {
    val mode = currentNomaThemeMode
    return remember(artworkPalette, mode, vertical) {
        val fillColors = when (mode) {
            NomaThemeMode.LIGHT -> listOf(
                lerp(Color(0xFFFFFFFF), artworkPalette.primary, 0.18f),
                lerp(Color(0xFFF4F4F8), artworkPalette.secondary, 0.11f)
            )
            NomaThemeMode.DARK -> listOf(
                lerp(Color(0xFF1D1F25), artworkPalette.primary, 0.24f),
                lerp(Color(0xFF13151A), artworkPalette.secondary, 0.15f)
            )
            NomaThemeMode.AMOLED -> listOf(
                lerp(Color(0xFF121316), artworkPalette.primary, 0.24f),
                lerp(Color(0xFF08090B), artworkPalette.secondary, 0.14f)
            )
        }
        val borderColors = when (mode) {
            NomaThemeMode.LIGHT -> listOf(
                lerp(Color(0x14000000), artworkPalette.primary.copy(alpha = 0.22f), 0.35f),
                lerp(Color(0x22000000), artworkPalette.secondary.copy(alpha = 0.24f), 0.30f)
            )
            NomaThemeMode.DARK, NomaThemeMode.AMOLED -> listOf(
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.025f)
            )
        }
        val fill = if (vertical) Brush.verticalGradient(fillColors) else Brush.horizontalGradient(fillColors)
        val border = Brush.verticalGradient(borderColors)
        fill to border
    }
}
