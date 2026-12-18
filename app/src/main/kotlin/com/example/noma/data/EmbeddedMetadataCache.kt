package com.example.noma.data

import android.content.Context
import android.media.MediaMetadataRetriever
import com.kyant.taglib.TagLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CachedEmbeddedMetadata(
    val releaseDate: String? = null,
    val genre: String? = null,
    val bitrateKbps: Int? = null
)

/**
 * Thread-safe bounded LRU cache for lightweight audio metadata read via [MediaMetadataRetriever]
 * (release date, genre, bitrate), avoiding repeated disk/binder overhead across Home & Artist screens.
 */
object EmbeddedMetadataCache {
    private const val MAX_ENTRIES = 256
    private val ISO_DATE_REGEX = Regex("^(\\d{4})[-/](\\d{2})[-/](\\d{2})")
    private val COMPACT_DATE_REGEX = Regex("^(\\d{4})(\\d{2})(\\d{2})")
    private val YEAR_REGEX = Regex("(\\d{4})")
    private val MONTHS = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    private val cache = object : LinkedHashMap<Long, CachedEmbeddedMetadata>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, CachedEmbeddedMetadata>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    fun getCached(songId: Long): CachedEmbeddedMetadata? = synchronized(cache) { cache[songId] }

    fun invalidate(songId: Long) {
        synchronized(cache) { cache.remove(songId) }
    }

    suspend fun getOrLoad(context: Context, song: Song): CachedEmbeddedMetadata {
        getCached(song.id)?.let { return it }

        val loaded = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, song.uri)
                val rawDate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() && !isMp4EpochPlaceholder(it) }
                val rawYear = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() && it != "0" }
                val rawGenre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                val rawBitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toIntOrNull()
                    ?.takeIf { it > 0 }
                    ?.div(1000)

                val tagLibDate = if (rawDate == null) readTagLibReleaseDate(context, song) else null
                val formattedDate = formatReleaseDate(tagLibDate)
                    ?: formatReleaseDate(rawDate)
                    ?: formatReleaseDate(rawYear)
                    ?: song.year?.toString()
                CachedEmbeddedMetadata(
                    releaseDate = formattedDate,
                    genre = rawGenre,
                    bitrateKbps = rawBitrate
                )
            } catch (_: Exception) {
                CachedEmbeddedMetadata(releaseDate = song.year?.toString())
            } finally {
                runCatching { retriever.release() }
            }
        }

        synchronized(cache) { cache[song.id] = loaded }
        return loaded
    }

    private fun isMp4EpochPlaceholder(raw: String): Boolean {
        val compact = raw.trim()
        return compact.startsWith("1904-01-01") || compact.startsWith("19040101")
    }

    private fun readTagLibReleaseDate(context: Context, song: Song): String? {
        return runCatching {
            context.contentResolver.openFileDescriptor(song.uri, "r")?.use { pfd ->
                val map = TagLib.getMetadata(pfd.dup().detachFd(), readPictures = false)?.propertyMap
                    ?: return@use null
                for (key in arrayOf("DATE", "YEAR", "ORIGINALDATE")) {
                    val value = map.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
                        ?.value?.firstOrNull()?.trim()
                    if (!value.isNullOrEmpty() && !isMp4EpochPlaceholder(value)) {
                        return@use value
                    }
                }
                null
            }
        }.getOrNull()
    }

    fun formatReleaseDate(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (isMp4EpochPlaceholder(trimmed)) return null
        val match = ISO_DATE_REGEX.find(trimmed) ?: COMPACT_DATE_REGEX.find(trimmed)
        if (match != null) {
            val (y, m, d) = match.destructured
            val monthIdx = (m.toIntOrNull() ?: 0) - 1
            val dayNum = d.toIntOrNull() ?: 0
            if (monthIdx in 0..11 && dayNum in 1..31) {
                return "${MONTHS[monthIdx]} $dayNum, $y"
            }
        }
        val yearMatch = YEAR_REGEX.find(trimmed)
        return yearMatch?.groupValues?.get(1)?.takeIf { it.toIntOrNull() in 1900..2100 }
    }
}
