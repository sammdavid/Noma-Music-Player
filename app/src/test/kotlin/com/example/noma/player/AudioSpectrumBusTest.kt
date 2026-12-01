package com.example.noma.player

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSpectrumBusTest {

    @After
    fun tearDown() {
        while (AudioSpectrumBus.hasActiveObservers) {
            AudioSpectrumBus.unregisterObserver()
        }
        AudioSpectrumBus.clear()
    }

    @Test
    fun observerRegistration_tracksActiveCountAndNeverGoesNegative() {
        assertFalse(AudioSpectrumBus.hasActiveObservers)

        AudioSpectrumBus.unregisterObserver()
        assertFalse(AudioSpectrumBus.hasActiveObservers)

        AudioSpectrumBus.registerObserver()
        AudioSpectrumBus.registerObserver()
        assertTrue(AudioSpectrumBus.hasActiveObservers)

        AudioSpectrumBus.unregisterObserver()
        assertTrue(AudioSpectrumBus.hasActiveObservers)

        AudioSpectrumBus.unregisterObserver()
        assertFalse(AudioSpectrumBus.hasActiveObservers)
    }

    @Test
    fun publishAndClear_swapDoubleBuffersWithoutAliasing() {
        val input1 = FloatArray(AudioSpectrumBus.BAND_COUNT) { 0.5f }
        AudioSpectrumBus.publish(input1)
        val firstSnap = AudioSpectrumBus.latestBands
        assertEquals(0.5f, firstSnap[0], 0.0001f)

        val input2 = FloatArray(AudioSpectrumBus.BAND_COUNT) { 0.9f }
        AudioSpectrumBus.publish(input2)
        val secondSnap = AudioSpectrumBus.latestBands
        assertNotSame(firstSnap, secondSnap)
        assertEquals(0.9f, secondSnap[0], 0.0001f)

        AudioSpectrumBus.clear()
        val clearedSnap = AudioSpectrumBus.latestBands
        assertNotSame(secondSnap, clearedSnap)
        assertEquals(0f, clearedSnap[0], 0.0001f)
    }
}
