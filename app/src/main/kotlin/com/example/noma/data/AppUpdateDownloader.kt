package com.example.noma.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long) : UpdateDownloadState
    data class NeedsInstallPermission(val apkFile: File) : UpdateDownloadState
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

object AppUpdateDownloader {

    private const val UPDATES_DIR_NAME = "updates"
    private const val MAX_REDIRECTS = 5
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val BUFFER_SIZE = 16 * 1024

    internal fun apkFileName(tagName: String): String {
        val sanitized = tagName.trim()
            .replace(Regex("\\.\\.+"), "_")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_', '.')
            .ifEmpty { "latest" }
        return "noma-$sanitized.apk"
    }

    internal fun calculateProgress(bytesDownloaded: Long, totalBytes: Long): Float? {
        if (totalBytes <= 0L) return null
        return (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    }

    fun updatesDir(context: Context): File = File(context.cacheDir, UPDATES_DIR_NAME)

    fun cleanupStaleApks(context: Context, keepFileName: String? = null) {
        val dir = updatesDir(context)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.name != keepFileName) {
                runCatching { file.delete() }
            }
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val downloadUrl = release.apkDownloadUrl?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("No APK attached to this release"))

        val dir = updatesDir(context).apply { mkdirs() }
        val fileName = apkFileName(release.tagName)
        val targetFile = File(dir, fileName)
        val tempFile = File(dir, "$fileName.tmp")

        // Reuse an already-downloaded complete APK for this exact release
        val expectedSize = release.apkSizeBytes
        if (targetFile.exists() && targetFile.length() > 0L &&
            (expectedSize == null || expectedSize <= 0L || targetFile.length() == expectedSize)
        ) {
            val total = targetFile.length()
            onProgress(total, total)
            return@withContext Result.success(targetFile)
        }

        cleanupStaleApks(context, keepFileName = fileName)
        if (tempFile.exists()) {
            tempFile.delete()
        }

        var conn: HttpURLConnection? = null
        try {
            conn = openFollowingRedirects(downloadUrl, AppUpdateChecker.getInstalledVersionName(context))
            val responseCode = conn.responseCode
            if (responseCode !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("Download failed (HTTP $responseCode)")
                )
            }

            val contentLength = conn.contentLengthLong.takeIf { it > 0L }
                ?: expectedSize?.takeIf { it > 0L }
                ?: -1L

            var downloaded = 0L
            var lastEmitMs = 0L
            onProgress(0L, contentLength)

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 50L || (contentLength > 0L && downloaded >= contentLength)) {
                            lastEmitMs = now
                            onProgress(downloaded, contentLength)
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded <= 0L) {
                tempFile.delete()
                return@withContext Result.failure(IllegalStateException("Downloaded file was empty"))
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val finalTotal = if (contentLength > 0L) contentLength else downloaded
            onProgress(finalTotal, finalTotal)
            Result.success(targetFile)
        } catch (e: CancellationException) {
            runCatching { tempFile.delete() }
            throw e
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    private fun openFollowingRedirects(initialUrl: String, currentVersion: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("User-Agent", "Noma-Android/$currentVersion")
            }
            val code = connection.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return connection
            }
        }
        throw IllegalStateException("Too many redirects while downloading update")
    }
}
