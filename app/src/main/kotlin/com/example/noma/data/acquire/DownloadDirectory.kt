package com.example.noma.data.acquire

import android.content.Context

/**
 * Persistent preference for the folder where acquired tracks are imported.
 * Paths are stored relative to shared storage and always live under `Music/` so MediaStore
 * scoped-storage rules (API 29+) and the legacy write path behave consistently.
 */
object DownloadDirectory {

    const val PREFS_NAME = "noma_acquire_prefs"
    const val DEFAULT_RELATIVE_PATH = "Music/Noma/"

    private const val KEY_RELATIVE_PATH = "download_directory_v1"
    private const val MAX_NESTED_DEPTH = 4
    private const val MAX_PATH_LENGTH = 120
    private val INVALID_SEGMENT = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

    /** Current normalized folder (with trailing slash), falling back to the default if invalid. */
    fun currentRelativePath(context: Context): String {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RELATIVE_PATH, null)
        return normalize(raw) ?: DEFAULT_RELATIVE_PATH
    }

    fun isCustom(context: Context): Boolean = currentRelativePath(context) != DEFAULT_RELATIVE_PATH

    /** Saves [rawPath] after normalization; returns the saved normalized path or null if invalid. */
    fun save(context: Context, rawPath: String): String? {
        val normalized = normalize(rawPath) ?: return null
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RELATIVE_PATH, normalized)
            .apply()
        return normalized
    }

    /** Restores the default `Music/Noma/` folder. */
    fun reset(context: Context): String {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_RELATIVE_PATH)
            .apply()
        return DEFAULT_RELATIVE_PATH
    }

    /**
     * Normalizes user input into `Music/.../` (or `Music/`).
     * Accepts either a folder name relative to Music ("Noma", "Noma/Opus") or a path that
     * already starts with "Music". Returns null for empty, unsafe, or excessively deep input.
     */
    internal fun normalize(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.replace('\\', '/').trim().trim('/')
        if (cleaned.isEmpty()) return null
        val segments = cleaned.split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableList()
        if (segments.isEmpty()) return null
        if (!segments[0].equals("Music", ignoreCase = true)) {
            segments.add(0, "Music")
        } else {
            segments[0] = "Music"
        }
        if (segments.size > 1 + MAX_NESTED_DEPTH) return null
        val normalizedSegments = ArrayList<String>(segments.size)
        for (segment in segments) {
            if (segment == "." || segment == "..") return null
            if (INVALID_SEGMENT.containsMatchIn(segment)) return null
            val trimmed = segment.trim().trimEnd('.', ' ').ifEmpty { return null }
            normalizedSegments.add(trimmed)
        }
        val normalized = normalizedSegments.joinToString("/") + "/"
        return normalized.takeIf { it.length <= MAX_PATH_LENGTH }
    }

    /** Maps a SAF tree path to a normalized directory if it sits on primary storage inside Music/. */
    internal fun fromTreePath(volume: String, relativePath: String): String? {
        val isPrimary = volume.equals("primary", ignoreCase = true) ||
            volume.equals("external_primary", ignoreCase = true)
        if (!isPrimary) return null
        val cleaned = relativePath.replace('\\', '/').trim().trim('/')
        val first = cleaned.split('/').firstOrNull { it.isNotBlank() } ?: return null
        if (!first.equals("Music", ignoreCase = true)) return null
        return normalize(cleaned)
    }

    /** Human-friendly path for display, without the trailing slash. */
    fun displayPath(relativePath: String): String = relativePath.trimEnd('/').ifEmpty { "Music" }
}
