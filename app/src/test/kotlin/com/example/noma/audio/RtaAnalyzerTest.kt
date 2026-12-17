package com.example.noma.audio

import androidx.media3.common.C
import com.example.noma.audio.eq.EqResponse
import com.example.noma.audio.rta.RtaAnalyzer
import com.example.noma.audio.rta.RtaBus
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

class RtaAnalyzerTest {

    private fun peakFor(freqHz: Double): Pair<Int, Float> {
        var published: FloatArray? = null
        var clock = 100L
        val rta = RtaAnalyzer(
            isActiveProvider = { true },
            onPublish = { raw, _ -> published = raw.copyOf() },
            tiltDbPerOctave = 0f,
            emitIntervalMs = 10L,
            clockMs = { clock }
        )
        rta.flush(48_000, 2, C.ENCODING_PCM_FLOAT)

        val frames = 8192
        val b = ByteBuffer.allocate(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (n in 0 until frames) {
            val s = sin(2.0 * PI * freqHz * n / 48_000.0).toFloat()
            b.putFloat(s)
            b.putFloat(s)
        }
        b.flip()
        clock += 50L
        rta.handleBuffer(b)

        val spectrum = assertNotNull(published).let { published!! }
        var maxIdx = 0
        var maxDb = -200f
        for (i in spectrum.indices) {
            if (spectrum[i] > maxDb) {
                maxDb = spectrum[i]
                maxIdx = i
            }
        }
        return maxIdx to maxDb
    }

    @Test
    fun lowFrequencySinePeaksAtCorrectPointNearZeroDbfs() {
        for (hz in listOf(60.0, 100.0, 150.0)) {
            val (idx, db) = peakFor(hz)
            val expected = (EqResponse.freqToNorm(hz.toFloat()) * (RtaBus.POINT_COUNT - 1)).roundToInt()
            assertTrue("$hz Hz: peak idx $idx, expected ~$expected", abs(idx - expected) <= 3)
            assertTrue("$hz Hz: peak $db dBFS should be near 0", db > -4f)
        }
    }

    @Test
    fun midAndHighFrequencySinePeaksAtCorrectPoint() {
        for (hz in listOf(1000.0, 5000.0, 12000.0)) {
            val (idx, db) = peakFor(hz)
            val expected = (EqResponse.freqToNorm(hz.toFloat()) * (RtaBus.POINT_COUNT - 1)).roundToInt()
            assertTrue("$hz Hz: peak idx $idx, expected ~$expected", abs(idx - expected) <= 3)
            assertTrue("$hz Hz: peak $db dBFS should be near 0", db > -4f)
        }
    }
}
