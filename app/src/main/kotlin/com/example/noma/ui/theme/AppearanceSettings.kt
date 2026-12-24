package com.example.noma.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class NowPlayingScrubberStyle {
    WAVEFORM,
    MINIMAL
}

data class NomaAppearanceSettings(
    val followSystemTheme: Boolean = false,
    val systemDarkMode: NomaThemeMode = NomaThemeMode.DARK,
    val nowPlayingScrubberStyle: NowPlayingScrubberStyle = NowPlayingScrubberStyle.WAVEFORM,
    val nowPlayingImmersiveEnabled: Boolean = true,
    val nowPlayingImmersiveDelaySec: Int = DEFAULT_IMMERSIVE_DELAY_SEC,
    val dockAutoMerge: Boolean = true
) {
    companion object {
        const val MIN_IMMERSIVE_DELAY_SEC = 1
        const val MAX_IMMERSIVE_DELAY_SEC = 10
        const val DEFAULT_IMMERSIVE_DELAY_SEC = 2

        fun normalizeSystemDarkMode(mode: NomaThemeMode): NomaThemeMode =
            if (mode == NomaThemeMode.AMOLED) NomaThemeMode.AMOLED else NomaThemeMode.DARK

        fun parseSystemDarkMode(raw: String?): NomaThemeMode {
            val parsed = raw?.let { runCatching { NomaThemeMode.valueOf(it) }.getOrNull() }
            return normalizeSystemDarkMode(parsed ?: NomaThemeMode.DARK)
        }

        fun parseScrubberStyle(raw: String?): NowPlayingScrubberStyle {
            return raw?.let { runCatching { NowPlayingScrubberStyle.valueOf(it) }.getOrNull() }
                ?: NowPlayingScrubberStyle.WAVEFORM
        }

        fun clampImmersiveDelaySec(seconds: Int): Int =
            seconds.coerceIn(MIN_IMMERSIVE_DELAY_SEC, MAX_IMMERSIVE_DELAY_SEC)
    }
}

fun resolveEffectiveThemeMode(
    manualMode: NomaThemeMode,
    appearance: NomaAppearanceSettings,
    isSystemDark: Boolean
): NomaThemeMode {
    if (!appearance.followSystemTheme) return manualMode
    return if (isSystemDark) {
        NomaAppearanceSettings.normalizeSystemDarkMode(appearance.systemDarkMode)
    } else {
        NomaThemeMode.LIGHT
    }
}

var currentNomaAppearance by mutableStateOf(NomaAppearanceSettings())
    private set

fun applyNomaAppearance(settings: NomaAppearanceSettings) {
    currentNomaAppearance = settings
}
