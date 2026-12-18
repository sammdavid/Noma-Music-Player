package com.example.noma.acquire

import com.example.noma.data.acquire.AcquireStateHelper
import com.example.noma.data.acquire.AcquireTarget
import com.example.noma.data.acquire.AudioSourceRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSourceRepositoryTest {

    private val target = AcquireTarget(
        deezerTrackId = 42L,
        title = "Blinding   Lights",
        artist = "The Weeknd",
        album = "After Hours",
        durationSec = 200
    )

    @Test
    fun searchQueryIsBoundedAndClamped() {
        assertEquals("ytsearch10:Blinding Lights The Weeknd", AudioSourceRepository.buildSearchQuery(target))
        assertEquals("ytsearch1:Blinding Lights The Weeknd", AudioSourceRepository.buildSearchQuery(target, 0))
        assertEquals("ytsearch25:Blinding Lights The Weeknd", AudioSourceRepository.buildSearchQuery(target, 999))
    }

    @Test
    fun parsesFlatJsonLinesAndSkipsNoise() {
        val output = listOf(
            """{"id":"abc123XYZ_-","title":"The Weeknd - Blinding Lights (Official Audio)","uploader":"The Weeknd","duration":200,"thumbnails":[{"url":"https://img/small.jpg"},{"url":"https://img/big.jpg"}]}""",
            """not json at all""",
            """{"id":"abc123XYZ_-","title":"Duplicate should be ignored","uploader":"X","duration":10}""",
            """{"id":"def456QWE","title":"Blinding Lights (Live)","channel":"The Weeknd","duration":260.4}""",
            """{"id":"ghi789RTY","title":"","uploader":"Nobody"}""",
            """{"id":"jkl012UIO","title":"No duration track"}"""
        ).joinToString("\n")

        val result = AudioSourceRepository.parseSearchOutput(output)

        assertEquals(3, result.size)
        val first = result[0]
        assertEquals("abc123XYZ_-", first.videoId)
        assertEquals("The Weeknd - Blinding Lights (Official Audio)", first.title)
        assertEquals("The Weeknd", first.uploader)
        assertEquals(200, first.durationSec)
        assertEquals("https://img/big.jpg", first.thumbnailUrl)
        assertEquals("https://www.youtube.com/watch?v=abc123XYZ_-", first.watchUrl)

        assertEquals("def456QWE", result[1].videoId)
        assertEquals("The Weeknd", result[1].uploader)
        assertEquals(260, result[1].durationSec)
        assertEquals(null, result[1].thumbnailUrl)

        assertEquals("jkl012UIO", result[2].videoId)
        assertEquals(0, result[2].durationSec)
        assertEquals("", result[2].uploader)
    }

    @Test
    fun blankOutputYieldsEmptyList() {
        assertTrue(AudioSourceRepository.parseSearchOutput("").isEmpty())
        assertTrue(AudioSourceRepository.parseSearchOutput("  \n\t").isEmpty())
        assertTrue(AudioSourceRepository.parseSearchOutput("garbage\n{\"title\":\"no id\"}").isEmpty())
    }

    @Test
    fun extractsIdFromUrlWhenIdMissing() {
        val line = """{"url":"https://www.youtube.com/watch?v=ZZZ999_abc","title":"Track","duration":100}"""
        val result = AudioSourceRepository.parseSearchOutput(line)
        assertEquals(1, result.size)
        assertEquals("ZZZ999_abc", result.first().videoId)
    }

    @Test
    fun describeErrorTakesLastMeaningfulLineAndStripsAnsi() {
        val e = RuntimeException("line1\n\u001B[31mERROR:\u001B[0m Video unavailable\n  \n")
        assertEquals("Video unavailable", AudioSourceRepository.describeError(e))
        assertEquals("yt-dlp failed", AudioSourceRepository.describeError(RuntimeException()))
    }

    @Test
    fun describeErrorUsesDeepestConcreteCause() {
        val root = IllegalArgumentException("Syntax error in regex")
        val wrapped = RuntimeException("failed to init", root)
        assertEquals("Syntax error in regex", AudioSourceRepository.describeError(wrapped))
        val obfuscated = NoClassDefFoundError("h6.v0")
        assertEquals("h6.v0", AudioSourceRepository.describeError(obfuscated))
    }

    @Test
    fun cancellationDetection() {
        assertTrue(AudioSourceRepository.isCancellation(InterruptedException("x")))
        assertFalse(AudioSourceRepository.isCancellation(RuntimeException("network")))
    }

    @Test
    fun statusLineCleaning() {
        assertEquals(
            "Downloading song",
            AcquireStateHelper.cleanStatusLine("[download]  42.5% of 3.20MiB at 1.0MiB/s ETA 00:02")
        )
        assertEquals("Downloading song", AcquireStateHelper.cleanStatusLine("[download] Destination: audio.webm"))
        assertEquals("Preparing audio", AcquireStateHelper.cleanStatusLine("[ExtractAudio] Destination: audio.opus"))
        assertEquals("Fetching song", AcquireStateHelper.cleanStatusLine("[youtube] qVudRvCCNF8: Downloading webpage"))
        assertEquals("", AcquireStateHelper.cleanStatusLine("  "))
        // Raw process/JSON output must never be exposed to the UI.
        assertEquals("", AcquireStateHelper.cleanStatusLine("\u001B[0m{\"id\":\"abc\",\"title\":\"Noise\"}\u001B[0m"))
        assertEquals("", AcquireStateHelper.cleanStatusLine("\u001B[0mSome informative line\u001B[0m"))
    }
}
