package com.example.noma.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.noma.ui.theme.NomaPrimary
import com.example.noma.ui.theme.NomaPrimaryContainer
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.currentNomaThemeMode

@Composable
fun TrackArtwork(
    artworkUri: Uri?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 36.dp,
    contentDescription: String? = null,
    colorFilter: ColorFilter? = null,
    remoteImageUrl: String? = null,
    showLightFrame: Boolean = true,
    frameShape: Shape? = null
) {
    var remoteFailed by remember(remoteImageUrl) { mutableStateOf(false) }
    val themeMode = currentNomaThemeMode
    val isLight = themeMode == NomaThemeMode.LIGHT
    val fallbackBrush = remember(themeMode) {
        if (themeMode == NomaThemeMode.LIGHT) {
            Brush.linearGradient(colors = listOf(Color(0xFFE4E4E8), Color(0xFFD1D1D7)))
        } else {
            Brush.linearGradient(colors = listOf(NomaPrimaryContainer, NomaPrimary))
        }
    }

    Box(
        modifier = modifier.background(fallbackBrush),
        contentAlignment = Alignment.Center
    ) {
        when {
            remoteImageUrl != null && !remoteFailed -> {
                AsyncImage(
                    model = remoteImageUrl,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    onError = { remoteFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            }
            artworkUri != null -> {
                AsyncImage(
                    model = artworkUri,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = contentDescription,
                    tint = if (isLight) Color(0xFF636369) else Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(iconSize)
                )
            }
        }

        // Crisp print-edge hairline overlay on Light mode so bright covers never bleed into light surfaces
        if (isLight && showLightFrame) {
            if (frameShape != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(0.75.dp, Color.Black.copy(alpha = 0.08f), frameShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                color = Color.Black.copy(alpha = 0.07f),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                )
            }
        }
    }
}
