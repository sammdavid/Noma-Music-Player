package com.example.noma.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long?
)

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class UpdateAvailable(val currentVersion: String, val release: AppReleaseInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object AppUpdateChecker {
    private const val GITHUB_LATEST_RELEASE_API =
        "https://api.github.com/repos/sammdavid/Noma-Music-Player/releases/latest"
    private const val PREFS_NAME = "noma_app_updates"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_LAST_CHECK_VERSION = "last_check_version"
    private const val KEY_SKIPPED_TAG = "skipped_tag"
    private const val KEY_CACHED_RELEASE_JSON = "cached_release_v1"
    private const val AUTO_CHECK_COOLDOWN_MS = 15L * 60L * 1000L

    private val json = Json { ignoreUnknownKeys = true }

    fun getInstalledVersionName(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName?.takeIf { it.isNotBlank() } ?: "1.0"
        }.getOrDefault("1.0")
    }

    fun isVersionSkipped(context: Context, tagName: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_SKIPPED_TAG, null) == tagName
    }

    fun skipVersion(context: Context, tagName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SKIPPED_TAG, tagName)
            .apply()
    }

    fun getCachedAvailableUpdate(context: Context): UpdateCheckResult.UpdateAvailable? {
        val currentVersion = getInstalledVersionName(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CACHED_RELEASE_JSON, null) ?: return null
        val cached = deserializeCachedRelease(raw) ?: run {
            prefs.edit().remove(KEY_CACHED_RELEASE_JSON).apply()
            return null
        }
        return if (compareVersions(cached.versionName, currentVersion) > 0) {
            UpdateCheckResult.UpdateAvailable(currentVersion, cached)
        } else {
            prefs.edit().remove(KEY_CACHED_RELEASE_JSON).apply()
            AppUpdateDownloader.cleanupStaleApks(context)
            null
        }
    }

    suspend fun checkForUpdate(
        context: Context,
        respectCooldown: Boolean = true
    ): UpdateCheckResult {
        val currentVersion = getInstalledVersionName(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (respectCooldown) {
            val lastCheck = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
            val lastVersion = prefs.getString(KEY_LAST_CHECK_VERSION, null)
            if (lastVersion == currentVersion && now - lastCheck < AUTO_CHECK_COOLDOWN_MS) {
                return getCachedAvailableUpdate(context) ?: UpdateCheckResult.UpToDate(currentVersion)
            }
        }

        return withContext(Dispatchers.IO) {
            try {
                val conn = (URL(GITHUB_LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Noma-Android/$currentVersion")
                }

                val code = conn.responseCode
                if (code !in 200..299) {
                    val msg = if (code == 404) {
                        "No published GitHub releases yet"
                    } else {
                        "GitHub returned HTTP $code"
                    }
                    conn.disconnect()
                    return@withContext UpdateCheckResult.Error(msg)
                }

                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                conn.disconnect()

                prefs.edit()
                    .putLong(KEY_LAST_CHECK_MS, now)
                    .putString(KEY_LAST_CHECK_VERSION, currentVersion)
                    .apply()

                val release = parseLatestReleaseJson(body)
                    ?: return@withContext UpdateCheckResult.Error("Invalid release response")

                if (compareVersions(release.versionName, currentVersion) > 0) {
                    prefs.edit().putString(KEY_CACHED_RELEASE_JSON, serializeCachedRelease(release)).apply()
                    UpdateCheckResult.UpdateAvailable(currentVersion, release)
                } else {
                    prefs.edit().remove(KEY_CACHED_RELEASE_JSON).apply()
                    AppUpdateDownloader.cleanupStaleApks(context)
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            } catch (e: Exception) {
                UpdateCheckResult.Error(e.message ?: "Unable to reach GitHub")
            }
        }
    }

    fun openDownloadOrRelease(context: Context, release: AppReleaseInfo) {
        val targetUrl = release.apkDownloadUrl ?: release.htmlUrl
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    internal fun parseLatestReleaseJson(jsonText: String): AppReleaseInfo? {
        return runCatching {
            val obj = json.parseToJsonElement(jsonText).jsonObject
            val draft = obj["draft"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false
            val prerelease = obj["prerelease"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false
            if (draft || prerelease) return null

            val tagName = obj["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (tagName.isEmpty()) return null

            val htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull?.trim()
                ?: "https://github.com/sammdavid/Noma-Music-Player/releases/latest"
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                ?: tagName
            val body = obj["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

            var apkUrl: String? = null
            var apkSize: Long? = null
            val assets = obj["assets"]?.jsonArray
            if (assets != null) {
                for (el in assets) {
                    val asset = el.jsonObject
                    val assetName = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (assetName.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull
                        apkSize = asset["size"]?.jsonPrimitive?.longOrNull
                        break
                    }
                }
            }

            AppReleaseInfo(
                tagName = tagName,
                versionName = normalizeVersion(tagName),
                title = name,
                releaseNotes = body,
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
                apkSizeBytes = apkSize
            )
        }.getOrNull()
    }

    internal fun serializeCachedRelease(release: AppReleaseInfo): String {
        return buildJsonObject {
            put("tagName", release.tagName)
            put("versionName", release.versionName)
            put("title", release.title)
            put("releaseNotes", release.releaseNotes)
            put("htmlUrl", release.htmlUrl)
            release.apkDownloadUrl?.let { put("apkDownloadUrl", it) }
            release.apkSizeBytes?.let { put("apkSizeBytes", it) }
        }.toString()
    }

    internal fun deserializeCachedRelease(raw: String): AppReleaseInfo? {
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            val tagName = obj["tagName"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return null
            val versionName = obj["versionName"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: normalizeVersion(tagName)
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: tagName
            val releaseNotes = obj["releaseNotes"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val htmlUrl = obj["htmlUrl"]?.jsonPrimitive?.contentOrNull
                ?: "https://github.com/sammdavid/Noma-Music-Player/releases/latest"
            val apkDownloadUrl = obj["apkDownloadUrl"]?.jsonPrimitive?.contentOrNull
            val apkSizeBytes = obj["apkSizeBytes"]?.jsonPrimitive?.longOrNull
            AppReleaseInfo(
                tagName = tagName,
                versionName = versionName,
                title = title,
                releaseNotes = releaseNotes,
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkDownloadUrl,
                apkSizeBytes = apkSizeBytes
            )
        }.getOrNull()
    }

    internal fun normalizeVersion(raw: String): String {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .trim()
    }

    /**
     * Compares two dot-separated semantic versions (e.g. "1.2.0" vs "1.0").
     * Returns > 0 if [latest] is newer than [current], 0 if equal, < 0 if older.
     */
    internal fun compareVersions(latest: String, current: String): Int {
        val a = normalizeVersion(latest).split('.').map { it.toIntOrNull() ?: 0 }
        val b = normalizeVersion(current).split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }
}
