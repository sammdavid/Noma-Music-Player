package com.example.noma.acquire

import com.example.noma.data.acquire.AcquireState
import com.example.noma.data.acquire.AcquireTarget
import com.example.noma.data.acquire.AcquisitionJob
import com.example.noma.data.acquire.AcquisitionManager
import com.example.noma.data.acquire.AcquisitionPhase
import com.example.noma.data.acquire.AudioCandidate
import com.example.noma.data.acquire.AudioFormatPreference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AcquisitionManagerTest {

    private val target = AcquireTarget(
        deezerTrackId = 42L,
        title = "Blinding Lights",
        artist = "The Weeknd",
        album = "After Hours",
        durationSec = 200
    )
    private val candidate = AudioCandidate(
        videoId = "abc123XYZ",
        title = "The Weeknd - Blinding Lights (Official Audio)",
        uploader = "The Weeknd",
        durationSec = 200
    )

    private fun job(format: AudioFormatPreference = AudioFormatPreference.ORIGINAL) =
        AcquisitionJob(target, candidate, format)

    @After
    fun tearDown() {
        AcquisitionManager.onCancelled(job())
    }

    @Test
    fun originalFormatKeepsBestStreamWithoutTranscode() {
        val cmd = AcquisitionManager.buildDownloadRequest(job(AudioFormatPreference.ORIGINAL), File("staging"))
            .buildCommand()
        assertTrue(cmd.contains("--no-playlist"))
        assertTrue(cmd.contains("--newline"))
        assertTrue(cmd.contains("-f"))
        assertTrue(cmd.any { it.startsWith("bestaudio") })
        assertFalse(cmd.contains("-x"))
        assertFalse(cmd.contains("--audio-format"))
        val outputIndex = cmd.indexOf("-o")
        assertTrue(outputIndex >= 0 && cmd[outputIndex + 1].endsWith("audio.%(ext)s"))
        assertTrue(cmd.last().startsWith("https://www.youtube.com/watch?v=abc123XYZ"))
    }

    @Test
    fun convertedFormatsUseExtractAudio() {
        val expected = mapOf(
            AudioFormatPreference.OPUS to "opus",
            AudioFormatPreference.AAC to "aac",
            AudioFormatPreference.MP3 to "mp3"
        )
        for ((format, codec) in expected) {
            val cmd = AcquisitionManager.buildDownloadRequest(job(format), File("staging")).buildCommand()
            assertTrue("$format should extract", cmd.contains("-x"))
            val idx = cmd.indexOf("--audio-format")
            assertTrue("$format audio-format", idx >= 0 && cmd[idx + 1] == codec)
            assertTrue(cmd.contains("--audio-quality"))
        }
    }

    @Test
    fun progressUpdatesOnlyApplyToCurrentJob() {
        val current = job()
        val other = job().copy(candidate = candidate.copy(videoId = "other"))
        AcquisitionManager.onProgress(current, 0.4f, AcquisitionPhase.Downloading, "Downloading 40%")
        AcquisitionManager.onProgress(other, 0.8f, AcquisitionPhase.Downloading, "Downloading 80%")
        assertFalse(AcquisitionManager.state.value is AcquireState.Acquiring)
        assertFalse(AcquisitionManager.isCurrentJob(current))
        assertFalse(AcquisitionManager.isCurrentJob(other))
    }

    @Test
    fun cancellationAndFailureTransitions() {
        val j = job()
        AcquisitionManager.onFailed(j, "Video unavailable")
        val failed = AcquisitionManager.state.value
        assertTrue(failed is AcquireState.Failed)
        assertEquals("Video unavailable", (failed as AcquireState.Failed).message)
        assertEquals(j, failed.job)

        AcquisitionManager.onCancelled(j)
        val cancelled = AcquisitionManager.state.value
        assertTrue(cancelled is AcquireState.Cancelled)
        assertEquals(j, (cancelled as AcquireState.Cancelled).job)
        assertFalse(AcquisitionManager.isCancelRequested())
    }

    @Test
    fun duplicateTransitionKeepsTargetAndExistingId() {
        val j = job()
        AcquisitionManager.onDuplicate(j, 55L)
        val state = AcquisitionManager.state.value
        assertTrue(state is AcquireState.AlreadyInLibrary)
        state as AcquireState.AlreadyInLibrary
        assertEquals(55L, state.existingSongId)
        assertEquals(target, state.target)
    }
}
