package com.example.noma.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineSearchHistoryTest {

    private fun item(id: Long, type: SearchHistoryType = SearchHistoryType.TRACK, title: String = "Track $id") =
        SearchHistoryItem(
            type = type,
            id = id,
            title = title,
            artist = "Artist $id",
            album = "Album $id",
            durationSec = 180,
            coverUrl = "https://cdn.deezer.com/cover/$id.jpg"
        )

    @Test
    fun recordMovesExistingEntryToFrontWithoutDuplicates() {
        val existing = listOf(item(1), item(2), item(3))
        val merged = OnlineSearchHistoryRepository.mergeRecent(existing, item(2, title = "Updated title"))
        assertEquals(listOf(2L, 1L, 3L), merged.map { it.id })
        assertEquals("Updated title", merged.first().title)
        assertEquals(3, merged.size)
    }

    @Test
    fun sameIdOfDifferentTypeIsKeptSeparately() {
        val existing = listOf(item(7, SearchHistoryType.ALBUM, "Album 7"))
        val merged = OnlineSearchHistoryRepository.mergeRecent(
            existing,
            item(7, SearchHistoryType.ARTIST, "Artist 7")
        )
        assertEquals(2, merged.size)
        assertEquals(SearchHistoryType.ARTIST, merged[0].type)
        assertEquals(SearchHistoryType.ALBUM, merged[1].type)
    }

    @Test
    fun historyIsCappedToMaxItems() {
        val existing = (1L..20L).map { item(it) }
        val merged = OnlineSearchHistoryRepository.mergeRecent(existing, item(21L), maxItems = 5)
        assertEquals(5, merged.size)
        assertEquals(21L, merged.first().id)
        assertEquals(listOf(21L, 1L, 2L, 3L, 4L), merged.map { it.id })
    }

    @Test
    fun encodeDecodeRoundTripsAllFields() {
        val items = listOf(
            item(10, SearchHistoryType.ALBUM),
            item(11, SearchHistoryType.ARTIST).copy(album = "", durationSec = 0, coverUrl = null),
            item(12, SearchHistoryType.TRACK)
        )
        val decoded = OnlineSearchHistoryRepository.decode(OnlineSearchHistoryRepository.encode(items))
        assertEquals(items, decoded)
    }

    @Test
    fun decodeHandlesMissingOrMalformedPayloadGracefully() {
        assertTrue(OnlineSearchHistoryRepository.decode(null).isEmpty())
        assertTrue(OnlineSearchHistoryRepository.decode("").isEmpty())
        assertTrue(OnlineSearchHistoryRepository.decode("not json").isEmpty())
        assertTrue(OnlineSearchHistoryRepository.decode("{\"unexpected\":true}").isEmpty())
    }
}
