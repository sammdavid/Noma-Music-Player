package com.example.noma.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.noma.data.AppReleaseInfo
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import java.util.Locale

@Composable
fun AppUpdateDialog(
    currentVersion: String,
    release: AppReleaseInfo,
    onDownload: () -> Unit,
    onSkipVersion: () -> Unit,
    onDismiss: () -> Unit
) {
    val sizeLabel = release.apkSizeBytes?.let { bytes ->
        if (bytes > 0L) String.format(Locale.US, " · %.1f MB", bytes / (1024f * 1024f)) else ""
    }.orEmpty()

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(NomaBackground)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(NomaOnSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = NomaOnPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Update Available",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = NomaOnSurface
                    )
                    Text(
                        text = "v$currentVersion → ${release.tagName}$sizeLabel",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = NomaOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (release.title.isNotBlank() && release.title != release.tagName) {
                Text(
                    text = release.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface
                )
            }

            if (release.releaseNotes.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(NomaSurfaceContainer)
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    MarkdownText(
                        markdown = release.releaseNotes,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = NomaOnSurfaceVariant,
                        headingColor = NomaOnSurface
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(NomaCardSurface)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.4f), CircleShape)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Later",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(NomaOnSurface)
                        .clickable(onClick = onDownload)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (release.apkDownloadUrl != null) "Download APK" else "View Release",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnPrimary
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .clickable(onClick = onSkipVersion)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Skip ${release.tagName}",
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant
                )
            }
        }
    }
}
