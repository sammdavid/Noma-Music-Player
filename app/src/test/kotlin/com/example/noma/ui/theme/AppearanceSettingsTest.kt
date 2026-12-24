package com.example.noma.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class AppearanceSettingsTest {

    @Test
    fun resolveEffectiveThemeMode_manualModeUsedWhenFollowSystemOff() {
        val settings = NomaAppearanceSettings(
            followSystemTheme = false,
            systemDarkMode = NomaThemeMode.AMOLED
        )
        assertEquals(NomaThemeMode.LIGHT, resolveEffectiveThemeMode(NomaThemeMode.LIGHT, settings, isSystemDark = true))
        assertEquals(NomaThemeMode.DARK, resolveEffectiveThemeMode(NomaThemeMode.DARK, settings, isSystemDark = false))
        assertEquals(NomaThemeMode.AMOLED, resolveEffectiveThemeMode(NomaThemeMode.AMOLED, settings, isSystemDark = false))
    }

    @Test
    fun resolveEffectiveThemeMode_followSystemRespectsDarkPreference() {
        val darkPref = NomaAppearanceSettings(followSystemTheme = true, systemDarkMode = NomaThemeMode.DARK)
        val amoledPref = NomaAppearanceSettings(followSystemTheme = true, systemDarkMode = NomaThemeMode.AMOLED)

        assertEquals(NomaThemeMode.LIGHT, resolveEffectiveThemeMode(NomaThemeMode.AMOLED, darkPref, isSystemDark = false))
        assertEquals(NomaThemeMode.DARK, resolveEffectiveThemeMode(NomaThemeMode.LIGHT, darkPref, isSystemDark = true))
        assertEquals(NomaThemeMode.LIGHT, resolveEffectiveThemeMode(NomaThemeMode.DARK, amoledPref, isSystemDark = false))
        assertEquals(NomaThemeMode.AMOLED, resolveEffectiveThemeMode(NomaThemeMode.LIGHT, amoledPref, isSystemDark = true))
    }

    @Test
    fun parsersAndClamps_handleInvalidAndOutOfRangeValues() {
        assertEquals(NomaThemeMode.DARK, NomaAppearanceSettings.parseSystemDarkMode(null))
        assertEquals(NomaThemeMode.DARK, NomaAppearanceSettings.parseSystemDarkMode("LIGHT"))
        assertEquals(NomaThemeMode.DARK, NomaAppearanceSettings.parseSystemDarkMode("UNKNOWN"))
        assertEquals(NomaThemeMode.AMOLED, NomaAppearanceSettings.parseSystemDarkMode("AMOLED"))

        assertEquals(NowPlayingScrubberStyle.WAVEFORM, NomaAppearanceSettings.parseScrubberStyle(null))
        assertEquals(NowPlayingScrubberStyle.WAVEFORM, NomaAppearanceSettings.parseScrubberStyle("BAD"))
        assertEquals(NowPlayingScrubberStyle.MINIMAL, NomaAppearanceSettings.parseScrubberStyle("MINIMAL"))

        assertEquals(1, NomaAppearanceSettings.clampImmersiveDelaySec(0))
        assertEquals(1, NomaAppearanceSettings.clampImmersiveDelaySec(-5))
        assertEquals(5, NomaAppearanceSettings.clampImmersiveDelaySec(5))
        assertEquals(10, NomaAppearanceSettings.clampImmersiveDelaySec(42))
    }
}
