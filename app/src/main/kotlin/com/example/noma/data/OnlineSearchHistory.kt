package com.example.noma.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class SearchHistoryType(val label: String) {
    ARTIST("Artist"),
    ALBUM("Album"),
    TRACK("Track")
}

/** One item the user looked up from online search (persisted for the Search empty state). */
@Serializable
data class SearchHistoryItem(
    val type: SearchHistoryType,
    val id: Long,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val durationSec: Int = 0,
    val coverUrl: String? = null
)

/**
 * Persists the last artists, albums, and tracks the user opened from search.
 * Preview URLs are intentionally never stored because Deezer preview tokens expire.
 */
object OnlineSearchHistoryRepository {
    private const val PREFS_NAME = "noma_online_browse_history_v1"
    private const val KEY_ITEMS = "recent_items"
    internal const val MAX_ITEMS = 12

    private val json = Json { ignoreUnknownKeys = true }

    fun getRecentItems(context: Context): List<SearchHistoryItem> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ITEMS, null)
        return decode(raw)
    }

    fun recordArtist(context: Context, artist: DeezerArtistSummary): List<SearchHistoryItem> =
        record(
            context,
            SearchHistoryItem(
                type = SearchHistoryType.ARTIST,
                id = artist.id,
                title = artist.name,
                coverUrl = artist.pictureUrl ?: artist.pictureXlUrl
            )
        )

    fun recordAlbum(context: Context, album: DeezerAlbumSummary): List<SearchHistoryItem> =
        record(
            context,
            SearchHistoryItem(
                type = SearchHistoryType.ALBUM,
                id = album.id,
                title = album.title,
                artist = album.artistName,
                coverUrl = album.coverUrl ?: album.coverBigUrl
            )
        )

    fun recordTrack(context: Context, track: RecommendedTrack): List<SearchHistoryItem> =
        record(
            context,
            SearchHistoryItem(
                type = SearchHistoryType.TRACK,
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationSec = track.durationSec,
                coverUrl = track.coverUrl
            )
        )

    fun recordItem(context: Context, item: SearchHistoryItem): List<SearchHistoryItem> =
        record(context, item)

    fun record(context: Context, item: SearchHistoryItem): List<SearchHistoryItem> {
        if (item.id <= 0L || item.title.isBlank()) return getRecentItems(context)
        val updated = mergeRecent(getRecentItems(context), item)
        save(context, updated)
        return updated
    }

    fun clear(context: Context): List<SearchHistoryItem> {
        save(context, emptyList())
        return emptyList()
    }

    internal fun mergeRecent(
        existing: List<SearchHistoryItem>,
        item: SearchHistoryItem,
        maxItems: Int = MAX_ITEMS
    ): List<SearchHistoryItem> =
        (listOf(item) + existing.filterNot { it.type == item.type && it.id == item.id })
            .take(maxItems.coerceAtLeast(1))

    internal fun encode(items: List<SearchHistoryItem>): String = json.encodeToString(items)

    internal fun decode(raw: String?): List<SearchHistoryItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<SearchHistoryItem>>(raw) }
            .getOrDefault(emptyList())
    }

    private fun save(context: Context, items: List<SearchHistoryItem>) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, encode(items))
            .apply()
    }
}
