package com.example.noma.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsRepositoryTest {

    @Test
    fun parseLyrics_syncedLrc_parsesSortedLinesWithEnhancedTagsStripped() {
        val raw = """
            [ti:Sample Track]
            [ar:Sample Artist]
            [00:15.50]v1: Second <00:16.00> line   here
            [00:05.10][01:02.00] Chorus line
        """.trimIndent()

        val parsed = LyricsRepository.parseLyrics(raw)
        assertNotNull(parsed)
        assertTrue(parsed!!.isSynced)
        assertEquals(3, parsed.lines.size)

        assertEquals(5_100L, parsed.lines[0].timeMs)
        assertEquals("Chorus line", parsed.lines[0].text)

        assertEquals(15_500L, parsed.lines[1].timeMs)
        assertEquals("Second line here", parsed.lines[1].text)

        assertEquals(62_000L, parsed.lines[2].timeMs)
        assertEquals("Chorus line", parsed.lines[2].text)
    }

    @Test
    fun parseLyrics_plainText_returnsUnsyncedLines() {
        val raw = "Line one\n\nLine two"
        val parsed = LyricsRepository.parseLyrics(raw)
        assertNotNull(parsed)
        assertFalse(parsed!!.isSynced)
        assertEquals(listOf("Line one", "Line two"), parsed.lines.map { it.text })
    }

    @Test
    fun parseLyrics_blankOrMetadataOnly_returnsNull() {
        assertNull(LyricsRepository.parseLyrics("   \n  "))
        assertNull(LyricsRepository.parseLyrics("[ar:Artist]\n[ti:Title]"))
    }
}
