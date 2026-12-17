package com.example.noma.audio

import androidx.compose.ui.graphics.luminance
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.example.noma.audio.eq.EqBand
import com.example.noma.audio.eq.EqAudioProcessor
import com.example.noma.audio.eq.EqConstants
import com.example.noma.audio.eq.EqFilterType
import com.example.noma.audio.eq.EqMode
import com.example.noma.audio.eq.EqPreset
import com.example.noma.audio.eq.EqResponse
import com.example.noma.audio.eq.EqSettings
import com.example.noma.audio.eq.EqualizerState
import com.example.noma.audio.eq.GeqCompensator
import com.example.noma.audio.rta.RtaAnalyzer
import com.example.noma.audio.rta.RtaBus
import com.example.noma.ui.theme.NomaEqBandColors
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.applyNomaThemeMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class ParametricEqTest {

    @Test
    fun biquadPeakingShelfAndCutResponsesMatchRbjSpec() {
        val sr = 48_000

        // 1. Peaking +6 dB @ 1 kHz
        val peak = EqBand(id = 1, type = EqFilterType.PEAK, freqHz = 1000f, gainDb = 6f, q = 1.0f)
        assertEquals(6.0, EqResponse.bandMagnitudeDbAt(peak, 1000.0, sr), 0.05)
        assertEquals(0.0, EqResponse.bandMagnitudeDbAt(peak, 20.0, sr), 0.05)

        // 2. Low shelf -6 dB @ 120 Hz
        val lowShelf = EqBand(id = 2, type = EqFilterType.LOW_SHELF, freqHz = 120f, gainDb = -6f, q = 0.707f)
        assertEquals(-6.0, EqResponse.bandMagnitudeDbAt(lowShelf, 15.0, sr), 0.08)
        assertEquals(0.0, EqResponse.bandMagnitudeDbAt(lowShelf, 15000.0, sr), 0.05)

        // 3. High shelf +8 dB @ 8 kHz
        val highShelf = EqBand(id = 3, type = EqFilterType.HIGH_SHELF, freqHz = 8000f, gainDb = 8f, q = 0.707f)
        assertEquals(0.0, EqResponse.bandMagnitudeDbAt(highShelf, 40.0, sr), 0.05)
        assertEquals(8.0, EqResponse.bandMagnitudeDbAt(highShelf, 22000.0, sr), 0.15)

        // 4. Butterworth High-Pass & Low-Pass (-3.01 dB at cutoff when Q = 1/sqrt(2))
        val butterQ = (1.0 / sqrt(2.0)).toFloat()
        val hp = EqBand(id = 4, type = EqFilterType.HIGH_PASS, freqHz = 200f, q = butterQ)
        val lp = EqBand(id = 5, type = EqFilterType.LOW_PASS, freqHz = 3000f, q = butterQ)
        assertEquals(-3.01, EqResponse.bandMagnitudeDbAt(hp, 200.0, sr), 0.12)
        assertEquals(-3.01, EqResponse.bandMagnitudeDbAt(lp, 3000.0, sr), 0.12)
    }

    @Test
    fun combinedResponseWithAutoPreampNeverExceedsZeroDb() {
        val sr = 48_000
        val bands = listOf(
            EqBand(id = 1, type = EqFilterType.PEAK, freqHz = 900f, gainDb = 9f, q = 0.8f),
            EqBand(id = 2, type = EqFilterType.PEAK, freqHz = 1100f, gainDb = 8f, q = 0.9f),
            EqBand(id = 3, type = EqFilterType.HIGH_SHELF, freqHz = 8000f, gainDb = 6f, q = 0.71f)
        )
        val autoPreamp = EqResponse.computeAutoPreampDb(bands, sr)
        assertTrue("Auto preamp should be negative for boosts", autoPreamp < -10f)

        val grid = EqResponse.logFrequencyGrid(256)
        val compensated = EqResponse.computeCombinedCurveDb(bands, grid, sr, preampOffsetDb = autoPreamp)
        for (db in compensated) {
            assertTrue("Compensated curve ($db dB) should not exceed 0 dB", db <= 0.05f)
        }
    }

    @Test
    fun eqAudioProcessorBitExactBypassAndAccurateBoostAcrossEncodings() {
        var currentSnap = EqSettings(enabled = false)
        val processor = EqAudioProcessor(
            settingsProvider = { currentSnap },
            onSampleRateConfigured = {}
        )

        // Test 1: Disabled bypass is 100% bit-exact for 16-bit PCM
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        val raw16 = ByteArray(1024) { idx -> (idx * 37 - 50).toByte() }
        val inBuf = ByteBuffer.wrap(raw16.copyOf()).order(ByteOrder.LITTLE_ENDIAN)
        processor.queueInput(inBuf)
        val outBuf = processor.output
        val actual16 = ByteArray(outBuf.remaining())
        outBuf.get(actual16)
        assertArrayEquals(raw16, actual16)

        // Test 2: +6 dB Peak at 1 kHz on -14 dBFS 1 kHz Float sine (48 kHz -> 96 kHz reconfigure)
        for (sr in listOf(48_000, 96_000)) {
            currentSnap = EqSettings(
                enabled = true,
                bands = listOf(EqBand(id = 1, type = EqFilterType.PEAK, freqHz = 1000f, gainDb = 6f, q = 1.0f)),
                preampAuto = false,
                preampManualDb = 0f
            )
            processor.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
            processor.flush()

            val frames = sr / 2 // 0.5 s so biquad settles completely
            val amp = 0.2f // ~ -13.98 dBFS
            val floatBytes = ByteBuffer.allocate(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (n in 0 until frames) {
                val s = (amp * sin(2.0 * PI * 1000.0 * n / sr)).toFloat()
                floatBytes.putFloat(s)
                floatBytes.putFloat(s)
            }
            floatBytes.flip()

            processor.queueInput(floatBytes)
            val out = processor.output.order(ByteOrder.LITTLE_ENDIAN)

            // Measure steady-state RMS over the second half
            val halfStart = frames / 2
            var inSumSq = 0.0
            var outSumSq = 0.0
            var count = 0
            for (n in 0 until frames) {
                val l = out.getFloat()
                val r = out.getFloat()
                assertTrue(l.isFinite() && r.isFinite())
                if (n >= halfStart) {
                    val orig = amp * sin(2.0 * PI * 1000.0 * n / sr)
                    inSumSq += orig * orig
                    outSumSq += l.toDouble() * l.toDouble()
                    count++
                }
            }
            val measuredGainDb = 20.0 * log10(sqrt(outSumSq / count) / sqrt(inSumSq / count))
            assertEquals("Expected +6 dB boost at $sr Hz", 6.0, measuredGainDb, 0.15)
        }

        // Test 3: 24-bit and 32-bit PCM process cleanly without NaN or overflow
        for (enc in listOf(C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT)) {
            processor.configure(AudioProcessor.AudioFormat(48_000, 2, enc))
            processor.flush()
            val bps = if (enc == C.ENCODING_PCM_24BIT) 3 else 4
            val frames = 512
            val buf = ByteBuffer.allocate(frames * 2 * bps).order(ByteOrder.LITTLE_ENDIAN)
            for (n in 0 until frames) {
                val v = sin(2.0 * PI * 1000.0 * n / 48_000.0) * 0.25
                repeat(2) {
                    if (enc == C.ENCODING_PCM_24BIT) {
                        val s24 = (v * 8388608.0).roundToInt()
                        buf.put((s24 and 0xFF).toByte())
                        buf.put(((s24 shr 8) and 0xFF).toByte())
                        buf.put(((s24 shr 16) and 0xFF).toByte())
                    } else {
                        buf.putInt((v * 2147483648.0).toLong().toInt())
                    }
                }
            }
            buf.flip()
            processor.queueInput(buf)
            assertEquals(frames * 2 * bps, processor.output.remaining())
        }
    }

    @Test
    fun settingsAndPresetsJsonRoundTripAndClamping() {
        val outOfRange = EqSettings(
            enabled = true,
            bands = (1..14).map { i ->
                EqBand(
                    id = i,
                    type = if (i == 1) EqFilterType.HIGH_PASS else EqFilterType.PEAK,
                    freqHz = if (i == 1) 2f else 95_000f,
                    gainDb = 45f,
                    q = if (i % 2 == 0) 0.001f else 99f
                )
            },
            preampAuto = false,
            preampManualDb = 50f
        )

        val encoded = EqualizerState.encodeSettingsJson(outOfRange)
        val decoded = EqualizerState.decodeSettingsJson(encoded)

        assertEquals(EqConstants.MAX_BANDS, decoded.bands.size)
        assertEquals(EqConstants.MAX_PREAMP_DB, decoded.preampManualDb, 1e-4f)
        assertEquals(EqConstants.MIN_FREQ_HZ, decoded.bands[0].freqHz, 1e-4f)
        assertEquals(0f, decoded.bands[0].gainDb, 1e-4f) // HIGH_PASS zeroes gain
        assertEquals(EqConstants.MAX_FREQ_HZ, decoded.bands[1].freqHz, 1e-4f)
        assertEquals(EqConstants.MAX_GAIN_DB, decoded.bands[1].gainDb, 1e-4f)
        assertEquals(EqConstants.MIN_Q, decoded.bands[1].q, 1e-4f)

        val presets = listOf(
            EqPreset(id = "p1", name = "  Warm Reference  ", bands = decoded.bands, preampAuto = true, preampManualDb = -1.5f)
        )
        val decodedPresets = EqualizerState.decodePresetsJson(EqualizerState.encodePresetsJson(presets))
        assertEquals(1, decodedPresets.size)
        assertEquals("Warm Reference", decodedPresets[0].name)
    }

    @Test
    fun rtaAnalyzerRespectsActiveGateAndPeaksAt1kHzSine() {
        var active = false
        var publishedPost: FloatArray? = null
        var fakeClock = 100L

        val rta = RtaAnalyzer(
            isActiveProvider = { active },
            onPublish = { smoothed, _ -> publishedPost = smoothed.copyOf() },
            tiltDbPerOctave = 0f,
            emitIntervalMs = 10L,
            clockMs = { fakeClock }
        )
        rta.flush(48_000, 2, C.ENCODING_PCM_FLOAT)

        // Feed 4096 stereo frames of full-scale 1 kHz sine
        fun makeSineBuffer(frames: Int): ByteBuffer {
            val b = ByteBuffer.allocate(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (n in 0 until frames) {
                val s = sin(2.0 * PI * 1000.0 * n / 48_000.0).toFloat()
                b.putFloat(s)
                b.putFloat(s)
            }
            b.flip()
            return b
        }

        // Gate off -> zero FFT work
        rta.handleBuffer(makeSineBuffer(4096))
        assertEquals(null, publishedPost)

        // Gate on -> 1 kHz bin should be the peak near 0 dBFS
        active = true
        fakeClock += 50L
        rta.handleBuffer(makeSineBuffer(4096))
        val spectrum = publishedPost
        assertNotNull(spectrum)
        spectrum!!

        var maxIdx = 0
        var maxDb = -100f
        for (i in spectrum.indices) {
            if (spectrum[i] > maxDb) {
                maxDb = spectrum[i]
                maxIdx = i
            }
        }
        val expectedIdx = (EqResponse.freqToNorm(1000f) * (RtaBus.POINT_COUNT - 1)).roundToInt()
        assertTrue("Expected peak near index $expectedIdx but got $maxIdx", abs(maxIdx - expectedIdx) <= 2)
        assertTrue("Expected peak near 0 dBFS, got $maxDb dBFS", maxDb > -3.5f)
        assertFalse(maxDb.isNaN())
    }

    @Test
    fun eqBandColorsProgressStrictlyFromLightestToDarkestInAllThemes() {
        for (mode in NomaThemeMode.entries) {
            applyNomaThemeMode(mode)
            val ramp = NomaEqBandColors
            assertEquals("Expected 10-band ramp in $mode", EqConstants.MAX_BANDS, ramp.size)
            for (i in 0 until ramp.lastIndex) {
                val lighter = ramp[i].luminance()
                val darker = ramp[i + 1].luminance()
                assertTrue(
                    "Band ${i + 1} (lum=$lighter) must be lighter than Band ${i + 2} (lum=$darker) in $mode",
                    lighter > darker
                )
            }
        }
        applyNomaThemeMode(NomaThemeMode.LIGHT)
    }

    @Test
    fun graphicEqModeIsolationLegacyDecodeAndProcessorSwitching() {
        // 1. Legacy JSON without mode/geqBands decodes cleanly to PARAMETRIC + 10 flat GEQ bands
        val legacyJson = """{"enabled":true,"bands":[{"id":1,"type":"PEAK","freqHz":1000.0,"gainDb":4.0,"q":1.0,"enabled":true}]}"""
        val decoded = EqualizerState.decodeSettingsJson(legacyJson)
        assertEquals(EqMode.PARAMETRIC, decoded.mode)
        assertEquals(10, decoded.geqBands.size)
        assertTrue(decoded.geqBands.all { it.gainDb == 0f && it.type == EqFilterType.PEAK })

        // 2. Switching between PARAMETRIC and GRAPHIC keeps both curves isolated
        val geqBoosted = decoded.copy(
            mode = EqMode.GRAPHIC,
            geqBands = decoded.geqBands.map { b ->
                if (b.freqHz == 1000f) b.copy(gainDb = -6f) else b
            }
        ).sanitized()
        assertEquals(4f, geqBoosted.bands.first().gainDb, 1e-4f)
        assertEquals(-6f, geqBoosted.activeBands.first { it.freqHz == 1000f }.gainDb, 1e-4f)

        // 3. EqAudioProcessor switches cleanly from PEQ (+4 dB @ 1kHz) to GEQ (-6 dB @ 1kHz)
        var snap = geqBoosted.copy(preampAuto = false, preampManualDb = 0f)
        val processor = EqAudioProcessor(settingsProvider = { snap }, onSampleRateConfigured = {})
        val sr = 48_000
        processor.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        processor.flush()

        val frames = sr / 2
        val amp = 0.25f
        val buf = ByteBuffer.allocate(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (n in 0 until frames) {
            val s = (amp * sin(2.0 * PI * 1000.0 * n / sr)).toFloat()
            buf.putFloat(s)
            buf.putFloat(s)
        }
        buf.flip()
        processor.queueInput(buf)
        val out = processor.output.order(ByteOrder.LITTLE_ENDIAN)
        var inSumSq = 0.0
        var outSumSq = 0.0
        var count = 0
        for (n in 0 until frames) {
            val l = out.getFloat()
            out.getFloat()
            assertTrue(l.isFinite())
            if (n >= frames / 2) {
                val orig = amp * sin(2.0 * PI * 1000.0 * n / sr)
                inSumSq += orig * orig
                outSumSq += l.toDouble() * l.toDouble()
                count++
            }
        }
        val measuredDb = 20.0 * log10(sqrt(outSumSq / count) / sqrt(inSumSq / count))
        assertEquals(-6.0, measuredDb, 0.2)
    }

    @Test
    fun legacyPresetGainsUpTo18DbSurviveDecodeWithoutSilentClamping() {
        val legacyPresetsJson = """
            [
              {
                "id": "legacy_1",
                "name": "Extreme Bass Legacy",
                "bands": [
                  {"id": 1, "type": "LOW_SHELF", "freqHz": 60.0, "gainDb": 17.5, "q": 0.71, "enabled": true},
                  {"id": 2, "type": "PEAK", "freqHz": 1000.0, "gainDb": -18.0, "q": 1.0, "enabled": true}
                ],
                "preampAuto": true,
                "preampManualDb": 0.0,
                "mode": "PARAMETRIC"
              }
            ]
        """.trimIndent()

        val decoded = EqualizerState.decodePresetsJson(legacyPresetsJson)
        assertEquals(1, decoded.size)
        assertEquals(17.5f, decoded[0].bands[0].gainDb, 1e-4f)
        assertEquals(-18.0f, decoded[0].bands[1].gainDb, 1e-4f)

        // When applied/sanitized for active engine playback, gains clamp safely to active ±15 dB range
        val clamped = decoded[0].bands.map { it.sanitized() }
        assertEquals(EqConstants.MAX_GAIN_DB, clamped[0].gainDb, 1e-4f)
        assertEquals(EqConstants.MIN_GAIN_DB, clamped[1].gainDb, 1e-4f)
    }

    @Test
    fun geqInteractionCompensationHitsExactTargetGainsAtAllTenCenters() {
        val sr = 48_000
        val targetGains = listOf(0f, 0f, 6f, 12f, 6f, 0f, -6f, -9f, -6f, 0f)
        val rawGeq = EqConstants.defaultGeqBands().mapIndexed { idx, band ->
            band.copy(gainDb = targetGains[idx])
        }

        val compensated = GeqCompensator.solveCompensatedBands(rawGeq, sr)
        val centerFreqs = EqConstants.GEQ_FREQUENCIES_HZ.toFloatArray()
        val measured = EqResponse.computeCombinedCurveDb(compensated, centerFreqs, sr)

        for (i in centerFreqs.indices) {
            assertEquals(
                "Band ${centerFreqs[i]} Hz should match slider ${targetGains[i]} dB (got ${measured[i]} dB)",
                targetGains[i],
                measured[i],
                0.3f
            )
        }
    }
}
