package com.example.noma.ui.components

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.noma.ui.theme.NomaPrimary
import com.example.noma.ui.theme.NomaPrimaryContainer
import com.example.noma.ui.theme.currentNomaThemeMode

@Composable
fun TrackArtwork(
    artworkUri: Uri?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 36.dp,
    contentDescription: String? = null,
    colorFilter: ColorFilter? = null,
    remoteImageUrl: String? = null
) {
    var remoteFailed by remember(remoteImageUrl) { mutableStateOf(false) }
    val themeMode = currentNomaThemeMode
    val fallbackBrush = remember(themeMode) {
        Brush.linearGradient(colors = listOf(NomaPrimaryContainer, NomaPrimary))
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
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}
