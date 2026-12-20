package com.example.noma.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.noma.data.AppReleaseInfo
import com.example.noma.data.AppUpdateChecker
import com.example.noma.data.AppUpdateDownloader
import com.example.noma.data.UpdateDownloadState
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaEqInk
import com.example.noma.ui.theme.NomaEqOnInk
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaTheme
import com.example.noma.ui.theme.NomaThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private val DialogCardShape = RoundedCornerShape(22.dp)

@Composable
fun AppUpdateDialog(
    currentVersion: String,
    release: AppReleaseInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cardStyle = rememberHomeCardStyle()
    val scope = rememberCoroutineScope()

    var downloadState by remember(release.tagName) {
        mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle)
    }
    var downloadJob by remember(release.tagName) { mutableStateOf<Job?>(null) }

    val sizeLabel = release.apkSizeBytes?.let { bytes ->
        if (bytes > 0L) String.format(Locale.US, " · %.1f MB", bytes / (1024f * 1024f)) else ""
    }.orEmpty()

    fun proceedToInstall(apkFile: File) {
        if (AppUpdateDownloader.canInstallPackages(context)) {
            downloadState = UpdateDownloadState.ReadyToInstall(apkFile)
            val launched = AppUpdateDownloader.launchApkInstaller(context, apkFile)
            if (!launched) {
                downloadState = UpdateDownloadState.Error("Couldn't open the Android installer.")
            }
        } else {
            downloadState = UpdateDownloadState.NeedsInstallPermission(apkFile)
        }
    }

    fun startInAppUpdate() {
        if (release.apkDownloadUrl.isNullOrBlank()) {
            AppUpdateChecker.openDownloadOrRelease(context, release)
            onDismiss()
            return
        }
        downloadJob?.cancel()
        downloadState = UpdateDownloadState.Downloading(
            bytesDownloaded = 0L,
            totalBytes = release.apkSizeBytes ?: -1L
        )
        downloadJob = scope.launch {
            try {
                val result = AppUpdateDownloader.downloadApk(
                    context = context,
                    release = release,
                    onProgress = { downloaded, total ->
                        downloadState = UpdateDownloadState.Downloading(downloaded, total)
                    }
                )
                result.fold(
                    onSuccess = { apkFile -> proceedToInstall(apkFile) },
                    onFailure = { error ->
                        downloadState = UpdateDownloadState.Error(
                            error.message?.takeIf { it.isNotBlank() } ?: "Download failed."
                        )
                    }
                )
            } catch (_: CancellationException) {
                downloadState = UpdateDownloadState.Idle
            }
        }
    }

    // Automatically resume installation after returning from "Install unknown apps" Settings
    DisposableEffect(lifecycleOwner, downloadState) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val current = downloadState
                if (current is UpdateDownloadState.NeedsInstallPermission &&
                    AppUpdateDownloader.canInstallPackages(context)
                ) {
                    proceedToInstall(current.apkFile)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose { downloadJob?.cancel() }
    }

    val isDownloading = downloadState is UpdateDownloadState.Downloading

    Dialog(
        onDismissRequest = {
            if (!isDownloading) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading
        )
    ) {
        AppUpdateDialogCard(
            currentVersion = currentVersion,
            release = release,
            sizeLabel = sizeLabel,
            cardStyle = cardStyle,
            downloadState = downloadState,
            onDismiss = onDismiss,
            onStartUpdate = { startInAppUpdate() },
            onCancelDownload = {
                downloadJob?.cancel()
                downloadJob = null
                downloadState = UpdateDownloadState.Idle
            },
            onOpenInstallPermissionSettings = {
                AppUpdateDownloader.openInstallPermissionSettings(context)
            },
            onInstallReadyApk = { apkFile -> proceedToInstall(apkFile) }
        )
    }
}

@Composable
internal fun AppUpdateDialogCard(
    currentVersion: String,
    release: AppReleaseInfo,
    sizeLabel: String,
    cardStyle: SurfaceCardStyle,
    downloadState: UpdateDownloadState,
    onDismiss: () -> Unit,
    onStartUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onInstallReadyApk: (File) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DialogCardShape)
            .background(cardStyle.fillBrush)
            .border(1.dp, cardStyle.borderBrush, DialogCardShape)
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

        if (release.releaseNotes.isNotBlank() && downloadState is UpdateDownloadState.Idle) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NomaSurfaceContainer.copy(alpha = 0.7f))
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

        when (downloadState) {
            is UpdateDownloadState.Idle -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UpdateSecondaryButton(
                        label = "Remind me later",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    UpdatePrimaryButton(
                        label = if (release.apkDownloadUrl != null) "Update" else "View Release",
                        onClick = onStartUpdate,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            is UpdateDownloadState.Downloading -> {
                val progress = AppUpdateDownloader.calculateProgress(
                    downloadState.bytesDownloaded,
                    downloadState.totalBytes
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Downloading update…",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = NomaOnSurface
                        )
                        Text(
                            text = formatProgressLabel(
                                downloadState.bytesDownloaded,
                                downloadState.totalBytes,
                                progress
                            ),
                            fontSize = 12.sp,
                            color = NomaOnSurfaceVariant
                        )
                    }

                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = NomaEqInk,
                            trackColor = NomaSurfaceContainer,
                            strokeCap = StrokeCap.Round,
                            drawStopIndicator = {}
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = NomaEqInk,
                            trackColor = NomaSurfaceContainer,
                            strokeCap = StrokeCap.Round
                        )
                    }
                }

                UpdateSecondaryButton(
                    label = "Cancel",
                    onClick = onCancelDownload,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            is UpdateDownloadState.NeedsInstallPermission -> {
                Text(
                    text = "Allow NOMA to install updates in Android Settings to finish updating to ${release.tagName}.",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = NomaOnSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UpdateSecondaryButton(
                        label = "Remind me later",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    UpdatePrimaryButton(
                        label = "Allow",
                        onClick = onOpenInstallPermissionSettings,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            is UpdateDownloadState.ReadyToInstall -> {
                Text(
                    text = "Download complete. Tap Install if the prompt didn't appear.",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = NomaOnSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UpdateSecondaryButton(
                        label = "Remind me later",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    UpdatePrimaryButton(
                        label = "Install",
                        onClick = { onInstallReadyApk(downloadState.apkFile) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            is UpdateDownloadState.Error -> {
                Text(
                    text = downloadState.message,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = NomaOnSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UpdateSecondaryButton(
                        label = "Remind me later",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    UpdatePrimaryButton(
                        label = "Retry",
                        onClick = onStartUpdate,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private val PreviewRelease = AppReleaseInfo(
    tagName = "v1.3.0",
    versionName = "1.3.0",
    title = "NOMA v1.3.0",
    releaseNotes = "- Minimalist first-run onboarding\n- In-app APK updates with live progress\n- Faster library scanning",
    htmlUrl = "https://github.com/sammdavid/Noma-Music-Player/releases/tag/v1.3.0",
    apkDownloadUrl = "https://github.com/sammdavid/Noma-Music-Player/releases/download/v1.3.0/Noma-v1.3.0.apk",
    apkSizeBytes = 44_669_338L
)

@Preview(showBackground = true, widthDp = 380)
@Composable
private fun AppUpdateReminderPreview() {
    NomaTheme(themeMode = NomaThemeMode.DARK) {
        val cardStyle = rememberHomeCardStyle()
        Box(
            modifier = Modifier
                .background(NomaBackground)
                .padding(20.dp)
        ) {
            AppUpdateDialogCard(
                currentVersion = "1.2.0",
                release = PreviewRelease,
                sizeLabel = " · 42.6 MB",
                cardStyle = cardStyle,
                downloadState = UpdateDownloadState.Idle,
                onDismiss = {},
                onStartUpdate = {},
                onCancelDownload = {},
                onOpenInstallPermissionSettings = {},
                onInstallReadyApk = {}
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 380)
@Composable
private fun AppUpdateDownloadingPreview() {
    NomaTheme(themeMode = NomaThemeMode.DARK) {
        val cardStyle = rememberHomeCardStyle()
        Box(
            modifier = Modifier
                .background(NomaBackground)
                .padding(20.dp)
        ) {
            AppUpdateDialogCard(
                currentVersion = "1.2.0",
                release = PreviewRelease,
                sizeLabel = " · 42.6 MB",
                cardStyle = cardStyle,
                downloadState = UpdateDownloadState.Downloading(
                    bytesDownloaded = 27_682_406L,
                    totalBytes = 44_669_338L
                ),
                onDismiss = {},
                onStartUpdate = {},
                onCancelDownload = {},
                onOpenInstallPermissionSettings = {},
                onInstallReadyApk = {}
            )
        }
    }
}

@Composable
private fun UpdatePrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(NomaEqInk)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaEqOnInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UpdateSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(NomaCardSurface.copy(alpha = 0.65f))
            .border(1.dp, NomaOutlineVariant.copy(alpha = 0.4f), CircleShape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatProgressLabel(downloaded: Long, total: Long, progress: Float?): String {
    val downloadedMb = downloaded / (1024f * 1024f)
    return if (total > 0L && progress != null) {
        val totalMb = total / (1024f * 1024f)
        val pct = (progress * 100f).roundToInt()
        String.format(Locale.US, "%.1f / %.1f MB · %d%%", downloadedMb, totalMb, pct)
    } else if (downloaded > 0L) {
        String.format(Locale.US, "%.1f MB", downloadedMb)
    } else {
        "Starting…"
    }
}
