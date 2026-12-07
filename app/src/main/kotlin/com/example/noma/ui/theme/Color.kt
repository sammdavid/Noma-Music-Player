package com.example.noma.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

enum class NomaThemeMode {
    LIGHT,
    DARK,
    AMOLED
}

data class NomaColorPalette(
    val background: Color,
    val surface: Color,
    val surfaceLowest: Color,
    val surfaceLow: Color,
    val surfaceContainer: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val cardSurface: Color,
    val primary: Color,
    val primaryContainer: Color,
    val onPrimary: Color,
    val onPrimaryContainer: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val tertiary: Color,
    val outline: Color,
    val outlineVariant: Color
)

private val LightNomaPalette = NomaColorPalette(
    background = Color(0xFFFBF9F9),
    surface = Color(0xFFFBF9F9),
    surfaceLowest = Color(0xFFFFFFFF),
    surfaceLow = Color(0xFFF5F3F3),
    surfaceContainer = Color(0xFFEFEDED),
    surfaceHigh = Color(0xFFE9E8E7),
    surfaceHighest = Color(0xFFE3E2E2),
    cardSurface = Color.White.copy(alpha = 0.90f),
    primary = Color(0xFF5C5C5C),
    primaryContainer = Color(0xFF747474),
    onPrimary = Color(0xFFFFFFFF),
    onPrimaryContainer = Color(0xFFFEFCFC),
    onSurface = Color(0xFF2B2B2A),
    onSurfaceVariant = Color(0xFF5A5C5C),
    tertiary = Color(0xFF5C5C5C),
    outline = Color(0xFF747878),
    outlineVariant = Color(0xFFC4C7C7)
)

private val DarkNomaPalette = NomaColorPalette(
    background = Color(0xFF121316),
    surface = Color(0xFF121316),
    surfaceLowest = Color(0xFF1C1E22),
    surfaceLow = Color(0xFF181A1E),
    surfaceContainer = Color(0xFF23252A),
    surfaceHigh = Color(0xFF2A2D33),
    surfaceHighest = Color(0xFF33363D),
    cardSurface = Color(0xFF1C1E22).copy(alpha = 0.92f),
    primary = Color(0xFFC8CACD),
    primaryContainer = Color(0xFF2A2D33),
    onPrimary = Color(0xFF121316),
    onPrimaryContainer = Color(0xFFF2F2F2),
    onSurface = Color(0xFFF2F2F2),
    onSurfaceVariant = Color(0xFFA6A8AD),
    tertiary = Color(0xFFB4B6BA),
    outline = Color(0xFF7C7F85),
    outlineVariant = Color(0xFF34373E)
)

private val AmoledNomaPalette = NomaColorPalette(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceLowest = Color(0xFF0C0C0E),
    surfaceLow = Color(0xFF0A0A0C),
    surfaceContainer = Color(0xFF161619),
    surfaceHigh = Color(0xFF1E1E22),
    surfaceHighest = Color(0xFF28282D),
    cardSurface = Color(0xFF0E0E11).copy(alpha = 0.94f),
    primary = Color(0xFFD0D2D6),
    primaryContainer = Color(0xFF1E1E22),
    onPrimary = Color(0xFF000000),
    onPrimaryContainer = Color(0xFFF5F5F5),
    onSurface = Color(0xFFF5F5F5),
    onSurfaceVariant = Color(0xFFA0A2A7),
    tertiary = Color(0xFFB4B6BA),
    outline = Color(0xFF75787E),
    outlineVariant = Color(0xFF26262B)
)

var currentNomaThemeMode by mutableStateOf(NomaThemeMode.LIGHT)
    private set

fun applyNomaThemeMode(mode: NomaThemeMode) {
    currentNomaThemeMode = mode
}

private val activePalette: NomaColorPalette
    get() = when (currentNomaThemeMode) {
        NomaThemeMode.LIGHT -> LightNomaPalette
        NomaThemeMode.DARK -> DarkNomaPalette
        NomaThemeMode.AMOLED -> AmoledNomaPalette
    }

private val lyricsActivePalette: NomaColorPalette
    get() = when (currentNomaThemeMode) {
        NomaThemeMode.AMOLED -> AmoledNomaPalette
        NomaThemeMode.DARK, NomaThemeMode.LIGHT -> DarkNomaPalette
    }

val NomaBackground: Color get() = activePalette.background
val NomaSurface: Color get() = activePalette.surface
val NomaSurfaceLowest: Color get() = activePalette.surfaceLowest
val NomaSurfaceLow: Color get() = activePalette.surfaceLow
val NomaSurfaceContainer: Color get() = activePalette.surfaceContainer
val NomaSurfaceHigh: Color get() = activePalette.surfaceHigh
val NomaSurfaceHighest: Color get() = activePalette.surfaceHighest
val NomaCardSurface: Color get() = activePalette.cardSurface
val NomaPrimary: Color get() = activePalette.primary
val NomaPrimaryContainer: Color get() = activePalette.primaryContainer
val NomaOnPrimary: Color get() = activePalette.onPrimary
val NomaOnPrimaryContainer: Color get() = activePalette.onPrimaryContainer
val NomaOnSurface: Color get() = activePalette.onSurface
val NomaOnSurfaceVariant: Color get() = activePalette.onSurfaceVariant
val NomaTertiary: Color get() = activePalette.tertiary
val NomaOutline: Color get() = activePalette.outline
val NomaOutlineVariant: Color get() = activePalette.outlineVariant

// Player Lyrics overlay tokens (always dark/AMOLED even when app is in Light mode)
val NomaLyricsBackground: Color get() = lyricsActivePalette.background
val NomaLyricsSurface: Color get() = lyricsActivePalette.surfaceContainer
val NomaLyricsOnSurface: Color get() = lyricsActivePalette.onSurface
val NomaLyricsOnSurfaceVariant: Color get() = lyricsActivePalette.onSurfaceVariant
val NomaLyricsOutlineVariant: Color get() = lyricsActivePalette.outlineVariant

// Theme selector preview swatches & semantic status tokens
val NomaLightSwatch = LightNomaPalette.background
val NomaLightSwatchBorder = LightNomaPalette.outlineVariant
val NomaDarkSwatch = DarkNomaPalette.background
val NomaDarkSwatchBorder = DarkNomaPalette.outlineVariant
val NomaAmoledSwatch = AmoledNomaPalette.background
val NomaAmoledSwatchBorder = AmoledNomaPalette.outlineVariant
val NomaDestructive = Color(0xFFE53935)

// Parametric Equalizer band nodes: restrained graphite ramp (repeats across bands).
// Band identity comes from the node numeral, not hue; the selected band gets the
// single sage accent below so the graph stays calm against the paper/charcoal shell.
private val LightEqBandColors: List<Color> = listOf(
    Color(0xFF6B665E), // Warm graphite, lightest
    Color(0xFF5C574F),
    Color(0xFF4D4841),
    Color(0xFF3E3A34),
    Color(0xFF2F2C27)  // Near-ink, darkest
)

private val DarkEqBandColors: List<Color> = listOf(
    Color(0xFFD6D2CA), // Warm graphite, lightest
    Color(0xFFBDB8B0),
    Color(0xFFA49F97),
    Color(0xFF8B867E),
    Color(0xFF726D66)  // Darkest
)

val NomaEqBandColors: List<Color>
    get() = when (currentNomaThemeMode) {
        NomaThemeMode.LIGHT -> LightEqBandColors
        NomaThemeMode.DARK, NomaThemeMode.AMOLED -> DarkEqBandColors
    }

/** Selected-band halo, outline, and individual response curve. Matches the RTA sage. */
val NomaEqAccent: Color
    get() = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
        Color(0xFF2F5E4E)
    } else {
        Color(0xFF8CD4BA)
    }
val NomaEqRtaFillTop: Color
    get() = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
        Color(0xFF3E6B5C).copy(alpha = 0.26f)
    } else {
        Color(0xFF7AB8A2).copy(alpha = 0.24f)
    }
val NomaEqRtaStroke: Color
    get() = if (currentNomaThemeMode == NomaThemeMode.LIGHT) {
        Color(0xFF2F5E4E).copy(alpha = 0.62f)
    } else {
        Color(0xFF8CD4BA).copy(alpha = 0.65f)
    }
val NomaEqRtaPreStroke: Color
    get() = activePalette.outline.copy(alpha = 0.48f)

val primaryLight = Color(0xFF5C5C5C)
val primaryContainerLight = Color(0xFF747474)
val secondaryLight = Color(0xFF5C5C5C)
val tertiaryLight = Color(0xFF5C5C5C)

val primaryDark = Color(0xFFB7CBBE)
val primaryContainerDark = Color(0xFF2E4036)
val secondaryDark = Color(0xFFC7C6C6)
val tertiaryDark = Color(0xFF95D4B3)
