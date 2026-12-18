package com.example.noma.service

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossfadeMathTest {
    @Test
    fun gainEndpoints() {
        assertEquals(1f, CrossfadeMath.fadeOutGain(0f), 1e-5f)
        assertEquals(0f, CrossfadeMath.fadeOutGain(1f), 1e-5f)
        assertEquals(0f, CrossfadeMath.fadeInGain(0f), 1e-5f)
        assertEquals(1f, CrossfadeMath.fadeInGain(1f), 1e-5f)
    }

    @Test
    fun gainMonotonicAndClamped() {
        var prev = 1f
        for (i in 1..20) {
            val g = CrossfadeMath.fadeOutGain(i / 20f)
            assertTrue(g <= prev)
            prev = g
        }
        assertEquals(0f, CrossfadeMath.fadeOutGain(2f), 1e-5f)
        assertEquals(1f, CrossfadeMath.fadeOutGain(-1f), 1e-5f)
    }

    @Test
    fun equalPower() {
        val o = CrossfadeMath.fadeOutGain(0.3f)
        val i = CrossfadeMath.fadeInGain(0.3f)
        assertEquals(1f, o * o + i * i, 1e-5f)
    }

    @Test
    fun eligibility() {
        val off = Player.REPEAT_MODE_OFF
        assertTrue(CrossfadeMath.isEligible(180_000, true, off, 5000))
        assertFalse(CrossfadeMath.isEligible(180_000, false, off, 5000))
        assertFalse(CrossfadeMath.isEligible(180_000, true, Player.REPEAT_MODE_ONE, 5000))
        assertFalse(CrossfadeMath.isEligible(8_000, true, off, 5000)) // too short
        assertFalse(CrossfadeMath.isEligible(-1, true, off, 5000)) // unknown duration
    }

    @Test
    fun overlapStart() {
        assertTrue(CrossfadeMath.shouldStartOverlap(175_000, 180_000, 5000))
        assertTrue(CrossfadeMath.shouldStartOverlap(178_000, 180_000, 5000))
        assertFalse(CrossfadeMath.shouldStartOverlap(100_000, 180_000, 5000))
    }
}
