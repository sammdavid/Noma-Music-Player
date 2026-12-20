package com.example.noma.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.currentNomaThemeMode

data class DockGlassStyle(
    val fillBrush: Brush,
    val borderBrush: Brush,
    val activeTabFill: Color
)

data class SurfaceCardStyle(
    val fillBrush: Brush,
    val borderBrush: Brush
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
                        Color(0xFFFAF9F8)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(
                        Color(0xFFE7E5E2),
                        Color(0xFFDDDAD7)
                    )
                ),
                activeTabFill = Color(0xFFEFECE9)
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
                activeTabFill = Color.White.copy(alpha = 0.10f)
            )
            NomaThemeMode.AMOLED -> DockGlassStyle(
                fillBrush = Brush.verticalGradient(
                    listOf(
                        Color(0xFF1F2026),
                        Color(0xFF111216)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.045f),
                        Color.White.copy(alpha = 0.012f)
                    )
                ),
                activeTabFill = Color.White.copy(alpha = 0.11f)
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
                        Color(0xFFF7F6F5)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(
                        Color(0xFFE7E5E2),
                        Color(0xFFDFDDDA)
                    )
                )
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
                )
            )
            NomaThemeMode.AMOLED -> SurfaceCardStyle(
                fillBrush = Brush.verticalGradient(
                    listOf(
                        Color(0xFF131418),
                        Color(0xFF0A0B0E)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.045f),
                        Color.White.copy(alpha = 0.012f)
                    )
                )
            )
        }
    }
}
