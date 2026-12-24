package com.example.noma.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.noma.data.RecommendedTrack
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutline
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaPrimary
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.PlusJakartaSansFamily

/**
 * Reusable inline 30-second Deezer preview track row used by:
 * - Online Discovery Search (All, Tracks)
 * - Unified Artist Page (Online Top 5 Tracks)
 * - Unified Album Detail Page (Online Deezer Album tracklist)
 *
 * The play/pause toggle lives on the artwork (no separate trailing play button or
 * visualizer); the trailing action is only the download/Acquire button.
 */
@Composable
fun OnlinePreviewTrackRow(
    track: RecommendedTrack,
    isPreviewing: Boolean,
    previewProgress: Float,
    isBuffering: Boolean,
    showDivider: Boolean,
    onTogglePreview: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIndex: Int? = null,
    showArtwork: Boolean = true,
    showAlbumInSubtitle: Boolean = true,
    horizontalMargin: Dp = 20.dp,
    alwaysDark: Boolean = false,
    onAcquire: (() -> Unit)? = null
) {
    val hasPreview = !track.previewUrl.isNullOrBlank()
    val durationLabel = remember(track.durationSec) {
        if (track.durationSec > 0) {
            "%d:%02d".format(track.durationSec / 60, track.durationSec % 60)
        } else {
            null
        }
    }

    val titleColor = if (alwaysDark) CollectionAmbientOnSurface else NomaOnSurface
    val subtitleColor = if (alwaysDark) CollectionAmbientOnSurfaceVariant else NomaOnSurfaceVariant
    val actionTint = if (alwaysDark) CollectionAmbientOnSurfaceVariant else NomaOnSurfaceVariant
    val indexColor = if (alwaysDark) CollectionAmbientMuted else NomaOutline
    val rowHighlight = if (alwaysDark) CollectionAmbientCardFill else NomaPrimary.copy(alpha = 0.06f)
    val artworkBackground = if (alwaysDark) CollectionAmbientSolidButton else NomaSurfaceContainer
    val dividerColor = if (alwaysDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        NomaOutlineVariant.copy(alpha = 0.28f)
    }
    val badgeBackground = if (alwaysDark) {
        Color.White.copy(alpha = 0.12f)
    } else {
        NomaSurfaceContainer.copy(alpha = 0.7f)
    }
    val badgeTextColor = if (alwaysDark) {
        CollectionAmbientOnSurfaceVariant
    } else {
        NomaOnSurfaceVariant.copy(alpha = 0.65f)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isPreviewing) rowHighlight else Color.Transparent)
                .clickable(enabled = hasPreview, onClick = onTogglePreview)
                .padding(horizontal = horizontalMargin, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIndex != null) {
                Box(
                    modifier = Modifier.width(26.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "$leadingIndex",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = indexColor
                    )
                }
            }

            if (showArtwork) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(artworkBackground),
                    contentAlignment = Alignment.Center
                ) {
                    if (track.coverUrl != null) {
                        AsyncImage(
                            model = track.coverUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = subtitleColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (hasPreview) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Color.Black.copy(alpha = if (isPreviewing) 0.46f else 0.28f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPreviewing && isBuffering) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                if (isPreviewing) {
                                    val ringTrack = Color.White.copy(alpha = 0.35f)
                                    Canvas(modifier = Modifier.size(36.dp)) {
                                        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                                        drawArc(
                                            color = ringTrack,
                                            startAngle = -90f,
                                            sweepAngle = 360f,
                                            useCenter = false,
                                            style = stroke
                                        )
                                        drawArc(
                                            color = Color.White,
                                            startAngle = -90f,
                                            sweepAngle = (previewProgress.coerceIn(0f, 1f) * 360f),
                                            useCenter = false,
                                            style = stroke
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPreviewing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (isPreviewing) "Stop preview" else "Play 30s preview",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 14.sp,
                    fontWeight = if (isPreviewing) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (hasPreview) titleColor else titleColor.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val subtitle = buildString {
                    append(track.artist)
                    if (showAlbumInSubtitle && track.album.isNotBlank()) {
                        append(" · ${track.album}")
                    }
                    if (durationLabel != null) {
                        append(" · $durationLabel")
                    }
                }
                Text(
                    text = subtitle,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 12.sp,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            if (!hasPreview) {
                Text(
                    text = "No preview",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = badgeTextColor,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeBackground)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }

            if (onAcquire != null) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onAcquire),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Acquire this track",
                        tint = actionTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalMargin)
                    .height(0.6.dp)
                    .background(dividerColor)
            )
        }
    }
}
