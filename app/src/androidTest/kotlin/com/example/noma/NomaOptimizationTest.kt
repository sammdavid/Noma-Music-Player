package com.example.noma

import android.net.Uri
import androidx.media3.common.C
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.noma.data.ArtistImageRepository
import com.example.noma.data.DiscoveryRepository
import com.example.noma.data.EmbeddedMetadataCache
import com.example.noma.data.LyricsRepository
import com.example.noma.data.MusicRepository
import com.example.noma.data.Song
import com.example.noma.data.extractFeaturedArtists
import com.example.noma.data.isAlbumCreatedByArtist
import com.example.noma.player.AudioSpectrumBus
import com.example.noma.service.AudioSpectrumAnalyzer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(AndroidJUnit4::class)
class NomaOptimizationTest {

    @Test
    fun artistUtils_albumCreatorAndFeaturedExtraction_workCorrectly() {
        fun song(id: Long, artist: String, albumArtist: String? = null) = Song(
            id = id,
            title = "Track $id",
            artist = artist,
            album = "Test Album",
            duration = 180_000L,
            uri = Uri.EMPTY,
            albumArtUri = null,
            codec = "FLAC",
            bitrate = 900,
            albumArtist = albumArtist
        )

        val ownAlbum = listOf(
            song(1, "Lead feat. Guest", albumArtist = "Lead"),
            song(2, "Guest", albumArtist = "Lead")
        )
        assertTrue(isAlbumCreatedByArtist(ownAlbum, "Lead"))
        assertFalse(isAlbumCreatedByArtist(ownAlbum, "Guest"))
        assertEquals(listOf("Guest"), extractFeaturedArtists(ownAlbum, "Lead"))
    }

    @Test
    fun audioSpectrumAnalyzer_shortCircuitsWhenNoObserversAndComputesWhenObserved() {
        while (AudioSpectrumBus.hasActiveObservers) {
            AudioSpectrumBus.unregisterObserver()
        }
        AudioSpectrumBus.clear()

        val analyzer = AudioSpectrumAnalyzer()
        analyzer.flush(44100, 2, C.ENCODING_PCM_16BIT)

        // Create >1024 stereo PCM frames (4096+ bytes) with a 440 Hz tone
        val frames = 2048
        val buf = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val sample = (kotlin.math.sin(2.0 * kotlin.math.PI * 440.0 * i / 44100.0) * 16000.0).toInt().toShort()
            buf.putShort(sample)
            buf.putShort(sample)
        }
        buf.flip()

        // 1. No observers -> analyzer skips FFT and bus stays zero
        analyzer.handleBuffer(buf)
        assertTrue(AudioSpectrumBus.latestBands.all { it == 0f })

        // 2. Register observer -> analyzer runs FFT and publishes non-zero bands
        AudioSpectrumBus.registerObserver()
        try {
            buf.rewind()
            analyzer.handleBuffer(buf)
            assertTrue(AudioSpectrumBus.latestBands.any { it > 0f })
        } finally {
            AudioSpectrumBus.unregisterObserver()
            AudioSpectrumBus.clear()
        }
    }

    @Test
    fun embeddedMetadataAndArtistCache_handleDeviceContextSafely() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        ArtistImageRepository.preloadCache(ctx)
        assertNull(ArtistImageRepository.getCached(ctx, ""))
        assertNotNull(MusicRepository(ctx).getDetectedAudioFolders())
        assertNull(EmbeddedMetadataCache.getCached(-99999L))
        assertNull(DiscoveryRepository.getCached("nonexistent_key"))
        LyricsRepository.invalidate(-99999L)
    }
}
