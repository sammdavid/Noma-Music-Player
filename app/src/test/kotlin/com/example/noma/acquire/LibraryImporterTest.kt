package com.example.noma.acquire

import com.example.noma.data.EnrichedTrackMetadata
import com.example.noma.data.acquire.AcquireTarget
import com.example.noma.data.acquire.LibraryImporter
import com.example.noma.data.acquire.LibraryImporter.ExistingTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LibraryImporterTest {

    private val target = AcquireTarget(
        deezerTrackId = 42L,
        title = "Blinding Lights",
        artist = "The Weeknd",
        album = "After Hours",
        durationSec = 200
    )

    @Test
    fun sanitizeFileNameKeepsReadableNameAndExtension() {
        assertEquals("The Weeknd - Blinding Lights.m4a", LibraryImporter.sanitizeFileName("Blinding Lights", "The Weeknd", "m4a"))
        assertEquals("Track_Only.mp3", LibraryImporter.sanitizeFileName("Track/Only", "", "mp3"))
        assertEquals("track.m4a", LibraryImporter.sanitizeFileName("   ", "   ", "m4a"))
        assertTrue(LibraryImporter.sanitizeFileName("a".repeat(300), "b", "opus").length <= 125)
        assertFalse(LibraryImporter.sanitizeFileName("Bad:Name?", "Art*ist", "m4a").contains(":"))
    }

    @Test
    fun mimeTypes() {
        assertEquals("audio/mp4", LibraryImporter.mimeTypeForExtension("m4a"))
        assertEquals("audio/mpeg", LibraryImporter.mimeTypeForExtension("MP3"))
        assertEquals("audio/ogg", LibraryImporter.mimeTypeForExtension("opus"))
        assertEquals("audio/webm", LibraryImporter.mimeTypeForExtension("webm"))
        assertEquals("audio/flac", LibraryImporter.mimeTypeForExtension("flac"))
    }

    @Test
    fun rejectsMissingOrTooSmallFile() {
        assertFalse(LibraryImporter.isValidAudioFile(null))
        val tiny = File.createTempFile("acquire-test", ".m4a").apply {
            writeBytes(ByteArray(10))
            deleteOnExit()
        }
        assertFalse(LibraryImporter.isValidAudioFile(tiny))
        tiny.writeBytes(ByteArray(4096))
        assertTrue(LibraryImporter.isValidAudioFile(tiny))
    }

    @Test
    fun duplicateFoundByTitleArtistDuration() {
        val existing = listOf(
            ExistingTrack(1L, "Different Song", "The Weeknd", 200_000L),
            ExistingTrack(2L, "Blinding Lights", "The Weeknd", 201_000L),
            ExistingTrack(3L, "Blinding Lights", "Some Cover Band", 200_000L),
            ExistingTrack(4L, "Blinding Lights", "The Weeknd", 320_000L)
        )
        val duplicate = LibraryImporter.findDuplicate(existing, target)
        assertNotNull(duplicate)
        assertEquals(2L, duplicate!!.id)
        assertNull(LibraryImporter.findDuplicate(existing, target.copy(title = "Save Your Tears")))
        assertNull(LibraryImporter.findDuplicate(existing, target.copy(artist = "Nobody")))
    }

    @Test
    fun exactProvenanceIdWinsOverMetadataMatch() {
        val existing = listOf(
            ExistingTrack(2L, "Blinding Lights", "The Weeknd", 201_000L),
            ExistingTrack(9L, "Blinding Lights (Remaster)", "The Weeknd", 200_000L)
        )
        val duplicate = LibraryImporter.findDuplicate(existing, target, knownAcquiredSongId = 9L)
        assertEquals(9L, duplicate?.id)
        assertEquals(2L, LibraryImporter.findDuplicate(existing, target, knownAcquiredSongId = 123L)?.id)
    }

    @Test
    fun duplicateSurvivesTitleNoiseAndDiacritics() {
        val existing = listOf(ExistingTrack(5L, "Beyoncé - Halo (Official Video)", "Beyonce", 261_000L))
        val t = AcquireTarget(7L, "Halo", "Beyoncé", "", 260)
        assertEquals(5L, LibraryImporter.findDuplicate(existing, t)?.id)
    }

    @Test
    fun writeFailureMapping() {
        assertEquals(
            "Not enough storage space to import this track",
            LibraryImporter.describeWriteFailure(Exception("write failed: ENOSPC (No space left on device)"))
        )
        assertTrue(LibraryImporter.describeWriteFailure(SecurityException("nope")).contains("permission"))
        assertTrue(LibraryImporter.describeWriteFailure(Exception("boom")).contains("boom"))
        assertEquals("Import failed", LibraryImporter.describeWriteFailure(Exception()))
    }

    @Test
    fun enrichmentMetadataFillsTagsAndFallsBackToTarget() {
        val enrichment = EnrichedTrackMetadata(
            provider = "Apple Music",
            title = "Blinding Lights",
            artist = "The Weeknd",
            album = "After Hours",
            albumArtist = "The Weeknd",
            releaseDate = "2020-03-20",
            genre = "Pop",
            trackNumber = "1",
            coverUrl = "https://example.com/cover.jpg"
        )
        val merged = LibraryImporter.mergeAcquireMetadata(target, enrichment)
        assertEquals("Blinding Lights", merged.title)
        assertEquals("The Weeknd", merged.artist)
        assertEquals("After Hours", merged.album)
        assertEquals("The Weeknd", merged.albumArtist)
        assertEquals("2020-03-20", merged.date)
        assertEquals("Pop", merged.genre)
        assertEquals("1", merged.trackNumber)

        val partial = LibraryImporter.mergeAcquireMetadata(
            target,
            enrichment.copy(
                title = "",
                artist = "",
                album = "",
                albumArtist = "",
                releaseDate = null,
                genre = null,
                trackNumber = null
            )
        )
        assertEquals("Blinding Lights", partial.title)
        assertEquals("The Weeknd", partial.artist)
        assertEquals("After Hours", partial.album)
        assertEquals("The Weeknd", partial.albumArtist)
        assertEquals("", partial.date)
        assertEquals("", partial.genre)
        assertEquals("", partial.trackNumber)

        val targetOnly = LibraryImporter.mergeAcquireMetadata(target, null)
        assertEquals("Blinding Lights", targetOnly.title)
        assertEquals("After Hours", targetOnly.album)
        assertEquals("The Weeknd", targetOnly.albumArtist)
        assertEquals("", targetOnly.genre)
    }

    @Test
    fun upgradesDeezerCoverVariantsToHighResolution() {
        assertEquals(
            "https://cdn-images.dzcdn.net/images/cover/abc/1000x1000-000000-80-0-0.jpg",
            LibraryImporter.upgradeCoverUrl("https://cdn-images.dzcdn.net/images/cover/abc/250x250-000000-80-0-0.jpg")
        )
        assertEquals(
            "https://cdn-images.dzcdn.net/images/cover/abc/1000x1000-000000-80-0-0.jpg",
            LibraryImporter.upgradeCoverUrl("https://cdn-images.dzcdn.net/images/cover/abc/500x500-000000-80-0-0.jpg")
        )
        assertEquals(
            "https://example.com/cover.jpg",
            LibraryImporter.upgradeCoverUrl("https://example.com/cover.jpg")
        )
        assertNull(LibraryImporter.upgradeCoverUrl(null))
        assertNull(LibraryImporter.upgradeCoverUrl("  "))
    }
}
