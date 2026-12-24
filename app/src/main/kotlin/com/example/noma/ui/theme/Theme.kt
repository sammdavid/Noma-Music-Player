package com.example.noma.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun NomaTheme(
    themeMode: NomaThemeMode = currentNomaThemeMode,
    appearance: NomaAppearanceSettings = currentNomaAppearance,
    content: @Composable () -> Unit
) {
    applyNomaThemeMode(themeMode)
    applyNomaAppearance(appearance)
    val isLight = themeMode == NomaThemeMode.LIGHT

    val colorScheme = if (isLight) {
        lightColorScheme(
            primary = NomaPrimary,
            primaryContainer = NomaPrimaryContainer,
            onPrimary = NomaOnPrimary,
            background = NomaBackground,
            surface = NomaSurface,
            onBackground = NomaOnSurface,
            onSurface = NomaOnSurface,
            onSurfaceVariant = NomaOnSurfaceVariant,
            outline = NomaOutline,
            outlineVariant = NomaOutlineVariant
        )
    } else {
        darkColorScheme(
            primary = NomaPrimary,
            primaryContainer = NomaPrimaryContainer,
            onPrimary = NomaOnPrimary,
            background = NomaBackground,
            surface = NomaSurface,
            onBackground = NomaOnSurface,
            onSurface = NomaOnSurface,
            onSurfaceVariant = NomaOnSurfaceVariant,
            outline = NomaOutline,
            outlineVariant = NomaOutlineVariant
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = isLight
                controller.isAppearanceLightNavigationBars = isLight
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
