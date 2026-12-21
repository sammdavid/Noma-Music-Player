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
    background = Color(0xFFF3F1F0),
    surface = Color(0xFFF3F1F0),
    surfaceLowest = Color(0xFFFFFFFF),
    surfaceLow = Color(0xFFFAF9F8),
    surfaceContainer = Color(0xFFEAE8E6),
    surfaceHigh = Color(0xFFE3E1DE),
    surfaceHighest = Color(0xFFDBD9D6),
    cardSurface = Color.White.copy(alpha = 0.96f),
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
    surfaceLowest = Color(0xFF0C0C0C),
    surfaceLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF161616),
    surfaceHigh = Color(0xFF1E1E1E),
    surfaceHighest = Color(0xFF282828),
    cardSurface = Color(0xFF0E0E0E).copy(alpha = 0.94f),
    primary = Color(0xFFD2D2D2),
    primaryContainer = Color(0xFF1E1E1E),
    onPrimary = Color(0xFF000000),
    onPrimaryContainer = Color(0xFFF5F5F5),
    onSurface = Color(0xFFF5F5F5),
    onSurfaceVariant = Color(0xFFA2A2A2),
    tertiary = Color(0xFFB6B6B6),
    outline = Color(0xFF787878),
    outlineVariant = Color(0xFF262626)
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

// Parametric Equalizer band nodes: 10-step monotonic warm graphite ramp
// ordered strictly from lightest (Band 1) to darkest (Band 10) with no wrap-around.
// Band identity comes from the node numeral + lightness step; the selected band gets
// the single sage accent below so the graph stays calm against the paper/charcoal shell.
private val LightEqBandColors: List<Color> = listOf(
    Color(0xFF7A746B), // Band 1: Lightest warm stone (≥ 4.5:1 with white ink)
    Color(0xFF706A62), // Band 2
    Color(0xFF666159), // Band 3
    Color(0xFF5C5750), // Band 4
    Color(0xFF524E48), // Band 5
    Color(0xFF48443F), // Band 6
    Color(0xFF3E3A36), // Band 7
    Color(0xFF33302C), // Band 8
    Color(0xFF292623), // Band 9
    Color(0xFF1E1C19)  // Band 10: Darkest near-ink
)

private val DarkEqBandColors: List<Color> = listOf(
    Color(0xFFE8E4DC), // Band 1: Lightest warm alabaster
    Color(0xFFD8D3CB), // Band 2
    Color(0xFFC7C2BA), // Band 3
    Color(0xFFB6B1A9), // Band 4
    Color(0xFFA5A098), // Band 5
    Color(0xFF948F88), // Band 6
    Color(0xFF837E78), // Band 7
    Color(0xFF726E68), // Band 8
    Color(0xFF625E59), // Band 9
    Color(0xFF524E4A)  // Band 10: Darkest warm slate
)

val NomaEqBandColors: List<Color>
    get() = when (currentNomaThemeMode) {
        NomaThemeMode.LIGHT -> LightEqBandColors
        NomaThemeMode.DARK, NomaThemeMode.AMOLED -> DarkEqBandColors
    }

val NomaEqNodeDarkInk = Color(0xFF1B1C1C)
val NomaEqNodeLightInk = Color(0xFFFFFFFF)

/** Monochrome minimalist Equalizer surface, ink, hairline border, and RTA tokens. */
val NomaEqInk: Color
    get() = when (currentNomaThemeMode) {
        NomaThemeMode.LIGHT -> Color(0xFF1A1A1A)
        NomaThemeMode.DARK -> Color(0xFFF2F2F2)
        NomaThemeMode.AMOLED -> Color(0xFFFFFFFF)
    }

val NomaEqOnInk: Color
    get() = when (currentNomaThemeMode) {
        NomaThemeMode.LIGHT -> Color(0xFFFFFFFF)
        NomaThemeMode.DARK -> Color(0xFF121316)
        NomaThemeMode.AMOLED -> Color(0xFF000000)
    }

val NomaEqBorder: Color
    get() = when (currentNomaThemeMode) {
        NomaThemeMode.LIGHT -> Color(0xFFD4CFC6)
        NomaThemeMode.DARK -> Color(0xFF34373E)
        NomaThemeMode.AMOLED -> Color(0xFF282828)
    }

val NomaEqHairline: Color
    get() = when (currentNomaThemeMode) {
        NomaThemeMode.LIGHT -> Color(0xFFE5E5E5)
        NomaThemeMode.DARK -> Color(0xFF2A2D33)
        NomaThemeMode.AMOLED -> Color(0xFF1F1F1F)
    }

/** Selected-band halo, outline, and individual response curve (strict monochrome). */
val NomaEqAccent: Color
    get() = NomaEqInk

val NomaEqRtaFillTop: Color
    get() = when (currentNomaThemeMode) {
        NomaThemeMode.LIGHT -> Color(0xFF1A1A1A).copy(alpha = 0.14f)
        NomaThemeMode.DARK -> Color(0xFFE8E4DC).copy(alpha = 0.16f)
        NomaThemeMode.AMOLED -> Color(0xFFFFFFFF).copy(alpha = 0.16f)
    }

val NomaEqRtaStroke: Color
    get() = when (currentNomaThemeMode) {
        NomaThemeMode.LIGHT -> Color(0xFF1A1A1A).copy(alpha = 0.42f)
        NomaThemeMode.DARK -> Color(0xFFE8E4DC).copy(alpha = 0.46f)
        NomaThemeMode.AMOLED -> Color(0xFFFFFFFF).copy(alpha = 0.46f)
    }

val NomaEqRtaPreStroke: Color
    get() = when (currentNomaThemeMode) {
        NomaThemeMode.LIGHT -> Color(0xFF1A1A1A).copy(alpha = 0.72f)
        NomaThemeMode.DARK -> Color(0xFFE8E4DC).copy(alpha = 0.78f)
        NomaThemeMode.AMOLED -> Color(0xFFFFFFFF).copy(alpha = 0.78f)
    }

val primaryLight = Color(0xFF5C5C5C)
val primaryContainerLight = Color(0xFF747474)
val secondaryLight = Color(0xFF5C5C5C)
val tertiaryLight = Color(0xFF5C5C5C)

val primaryDark = Color(0xFFB7CBBE)
val primaryContainerDark = Color(0xFF2E4036)
val secondaryDark = Color(0xFFC7C6C6)
val tertiaryDark = Color(0xFF95D4B3)
