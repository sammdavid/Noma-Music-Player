package com.example.noma.audio.rta

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import com.example.noma.audio.eq.EqConstants
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Dual-resolution Hann-windowed Real-Time Analyzer [TeeAudioProcessor.AudioBufferSink]
 * producing 256 logarithmically spaced spectrum points (20 Hz – 20 kHz) in dBFS.
 *
 * - An 8192-point FFT (~5.9 Hz bins @ 48 kHz) resolves the low end,
 * - a 4096-point FFT (~11.7 Hz bins) covers mid/high frequencies,
 * - the two are blended across [BLEND_START_HZ]..[BLEND_END_HZ].
 *
 * Output is the raw per-buffer target with an optional pink-noise visual tilt centered at
 * 1 kHz. Temporal smoothing and peak-hold are done per display frame in the UI.
 */
@OptIn(UnstableApi::class)
class RtaAnalyzer(
    private val isActiveProvider: () -> Boolean,
    private val onPublish: (smoothedDb: FloatArray, peakHoldDb: FloatArray) -> Unit,
    private val tiltDbPerOctave: Float = 3.0f,
    private val emitIntervalMs: Long = 16L,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() }
) : TeeAudioProcessor.AudioBufferSink {

    private var sampleRateHz = 48_000
    private var channelCount = 2
    private var encoding = C.ENCODING_PCM_16BIT

    private val pointCount = RtaBus.POINT_COUNT

    private val lowBank = FftBank(LOW_FFT_SIZE)
    private val highBank = FftBank(HIGH_FFT_SIZE)

    private val sampleRing = FloatArray(LOW_FFT_SIZE)
    private var ringIndex = 0
    private var samplesAccumulated = 0
    private var wasActive = false

    private val pointWeightLow = FloatArray(pointCount)
    private val pointTiltDb = FloatArray(pointCount)

    private val outDb = FloatArray(pointCount) { RtaBus.MIN_DB }

    private var lastEmitMs = -1_000L

    init {
        recomputeLogBins(sampleRateHz)
    }

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        this.sampleRateHz = if (sampleRateHz > 0) sampleRateHz else 48_000
        this.channelCount = if (channelCount > 0) channelCount else 2
        this.encoding = encoding
        resetBuffers()
        recomputeLogBins(this.sampleRateHz)
    }

    private fun resetBuffers() {
        ringIndex = 0
        samplesAccumulated = 0
        sampleRing.fill(0f)
        outDb.fill(RtaBus.MIN_DB)
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!isActiveProvider()) {
            if (wasActive) {
                wasActive = false
                resetBuffers()
            }
            return
        }
        wasActive = true

        val remaining = buffer.remaining()
        if (remaining <= 0) return

        val ro = buffer.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)
        val channels = channelCount.coerceAtLeast(1)

        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val frameBytes = channels * 2
                var pos = ro.position()
                val limit = ro.limit()
                while (pos + frameBytes <= limit) {
                    var sum = 0f
                    for (ch in 0 until channels) {
                        sum += ro.getShort(pos + ch * 2) / 32768f
                    }
                    pushSample(sum / channels)
                    pos += frameBytes
                }
            }
            C.ENCODING_PCM_24BIT -> {
                val frameBytes = channels * 3
                var pos = ro.position()
                val limit = ro.limit()
                while (pos + frameBytes <= limit) {
                    var sum = 0f
                    for (ch in 0 until channels) {
                        val b0 = ro.get(pos + ch * 3).toInt() and 0xFF
                        val b1 = ro.get(pos + ch * 3 + 1).toInt() and 0xFF
                        val b2 = ro.get(pos + ch * 3 + 2).toInt()
                        val s24 = (b2 shl 16) or (b1 shl 8) or b0
                        sum += s24 / 8388608f
                    }
                    pushSample(sum / channels)
                    pos += frameBytes
                }
            }
            C.ENCODING_PCM_32BIT -> {
                val frameBytes = channels * 4
                var pos = ro.position()
                val limit = ro.limit()
                while (pos + frameBytes <= limit) {
                    var sum = 0f
                    for (ch in 0 until channels) {
                        sum += ro.getInt(pos + ch * 4) / 2147483648f
                    }
                    pushSample(sum / channels)
                    pos += frameBytes
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                val frameBytes = channels * 4
                var pos = ro.position()
                val limit = ro.limit()
                while (pos + frameBytes <= limit) {
                    var sum = 0f
                    for (ch in 0 until channels) {
                        sum += ro.getFloat(pos + ch * 4)
                    }
                    pushSample((sum / channels).coerceIn(-1f, 1f))
                    pos += frameBytes
                }
            }
            else -> return
        }

        val now = clockMs()
        if (samplesAccumulated >= HIGH_FFT_SIZE / 2 && now - lastEmitMs >= emitIntervalMs) {
            lastEmitMs = now
            computeAndEmit()
        }
    }

    private fun pushSample(sample: Float) {
        sampleRing[ringIndex] = if (sample.isFinite()) sample else 0f
        ringIndex = (ringIndex + 1) and (LOW_FFT_SIZE - 1)
        if (samplesAccumulated < LOW_FFT_SIZE) samplesAccumulated++
    }

    private fun computeAndEmit() {
        // Skip the long FFT only if no point needs it (never in practice for 20 Hz+ points).
        lowBank.analyze(sampleRing, ringIndex)
        highBank.analyze(sampleRing, ringIndex)

        for (p in 0 until pointCount) {
            val wLow = pointWeightLow[p]
            val mag = when {
                wLow >= 1f -> lowBank.pointMagnitude(p)
                wLow <= 0f -> highBank.pointMagnitude(p)
                else -> lowBank.pointMagnitude(p) * wLow + highBank.pointMagnitude(p) * (1f - wLow)
            }
            val rawDb = 20f * log10(mag.coerceAtLeast(1e-6f)) + pointTiltDb[p]
            outDb[p] = rawDb.coerceIn(RtaBus.MIN_DB, RtaBus.MAX_DB)
        }
        onPublish(outDb, outDb)
    }

    private fun recomputeLogBins(sr: Int) {
        val minF = EqConstants.MIN_FREQ_HZ.toDouble()
        val maxF = EqConstants.MAX_FREQ_HZ.toDouble()
        val nyquist = (sr / 2.0).coerceAtLeast(4000.0)
        val ratio = maxF / minF
        val invLn2 = 1.0 / ln(2.0)

        lowBank.configurePoints(pointCount, minF, ratio, nyquist)
        highBank.configurePoints(pointCount, minF, ratio, nyquist)

        for (p in 0 until pointCount) {
            val tMid = p.toDouble() / (pointCount - 1).toDouble()
            val fMid = minF * ratio.pow(tMid)

            pointWeightLow[p] = when {
                fMid <= BLEND_START_HZ -> 1f
                fMid >= BLEND_END_HZ -> 0f
                else -> (1.0 - (fMid - BLEND_START_HZ) / (BLEND_END_HZ - BLEND_START_HZ)).toFloat()
            }

            val octavesFrom1k = ln(fMid / 1000.0) * invLn2
            pointTiltDb[p] = (octavesFrom1k * tiltDbPerOctave).toFloat()
        }
    }

    /** One Hann-windowed FFT resolution with its per-point log-frequency bin mapping. */
    private class FftBank(val fftSize: Int) {
        val halfFft = fftSize / 2
        private val stageCount = Integer.numberOfTrailingZeros(fftSize)

        private val hannWindow = FloatArray(fftSize) { i ->
            (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
        }
        private val bitReversedIndices = IntArray(fftSize).apply {
            for (i in 0 until fftSize) {
                this[i] = Integer.reverse(i) ushr (32 - stageCount)
            }
        }
        private val stageWLenRe = FloatArray(stageCount) { s ->
            cos(-2.0 * PI / (1 shl (s + 1))).toFloat()
        }
        private val stageWLenIm = FloatArray(stageCount) { s ->
            sin(-2.0 * PI / (1 shl (s + 1))).toFloat()
        }

        private val real = FloatArray(fftSize)
        private val imag = FloatArray(fftSize)
        private val magnitudes = FloatArray(halfFft)

        private var binCenters = FloatArray(0)
        private var binStarts = IntArray(0)
        private var binEnds = IntArray(0)

        fun configurePoints(pointCount: Int, minF: Double, ratio: Double, nyquist: Double) {
            binCenters = FloatArray(pointCount)
            binStarts = IntArray(pointCount)
            binEnds = IntArray(pointCount)
            for (p in 0 until pointCount) {
                val tMid = p.toDouble() / (pointCount - 1).toDouble()
                val tLow = ((p - 0.5).coerceAtLeast(0.0)) / (pointCount - 1).toDouble()
                val tHigh = ((p + 0.5).coerceAtMost((pointCount - 1).toDouble())) / (pointCount - 1).toDouble()

                val fMid = minF * ratio.pow(tMid)
                val fLow = minF * ratio.pow(tLow)
                val fHigh = minF * ratio.pow(tHigh)

                val clampedMid = fMid.coerceAtMost(nyquist * 0.99)
                binCenters[p] = ((clampedMid / nyquist) * halfFft).toFloat().coerceIn(1f, (halfFft - 2).toFloat())
                val bLo = ((fLow / nyquist) * halfFft).toInt().coerceIn(1, halfFft - 1)
                val bHi = ((fHigh / nyquist) * halfFft).toInt().coerceIn(bLo, halfFft - 1)
                binStarts[p] = bLo
                binEnds[p] = bHi
            }
        }

        /** Windows the newest [fftSize] samples of the circular [ring] and computes magnitudes. */
        fun analyze(ring: FloatArray, ringIndex: Int) {
            val ringMask = ring.size - 1
            val offset = ring.size - fftSize
            for (i in 0 until fftSize) {
                val idx = (ringIndex + offset + i) and ringMask
                val rev = bitReversedIndices[i]
                real[rev] = ring[idx] * hannWindow[i]
                imag[rev] = 0f
            }
            fftInPlace()

            // Hann coherent gain is 0.5, so 4 / fftSize normalizes a 1.0 peak sine to 0 dBFS
            val scale = 4f / fftSize.toFloat()
            for (k in 0 until halfFft) {
                val re = real[k]
                val im = imag[k]
                magnitudes[k] = sqrt(re * re + im * im) * scale
            }
        }

        fun pointMagnitude(p: Int): Float {
            val start = binStarts[p]
            val end = binEnds[p]
            if (start >= end) {
                val center = binCenters[p]
                val lo = center.toInt().coerceIn(1, halfFft - 2)
                val frac = (center - lo).coerceIn(0f, 1f)
                return magnitudes[lo] * (1f - frac) + magnitudes[lo + 1] * frac
            }
            var maxMag = 0f
            var sumSq = 0f
            val span = (end - start + 1).coerceAtLeast(1)
            for (k in start..end) {
                val m = magnitudes[k]
                if (m > maxMag) maxMag = m
                sumSq += m * m
            }
            val rms = sqrt(sumSq / span)
            return maxMag * 0.65f + rms * 0.35f
        }

        private fun fftInPlace() {
            val n = fftSize
            for (s in 0 until stageCount) {
                val len = 1 shl (s + 1)
                val halfLen = len shr 1
                val wLenRe = stageWLenRe[s]
                val wLenIm = stageWLenIm[s]

                var i = 0
                while (i < n) {
                    var wRe = 1f
                    var wIm = 0f
                    for (k in 0 until halfLen) {
                        val uRe = real[i + k]
                        val uIm = imag[i + k]
                        val vIdx = i + k + halfLen
                        val vRe = real[vIdx] * wRe - imag[vIdx] * wIm
                        val vIm = real[vIdx] * wIm + imag[vIdx] * wRe

                        real[i + k] = uRe + vRe
                        imag[i + k] = uIm + vIm
                        real[vIdx] = uRe - vRe
                        imag[vIdx] = uIm - vIm

                        val nextWRe = wRe * wLenRe - wIm * wLenIm
                        wIm = wRe * wLenIm + wIm * wLenRe
                        wRe = nextWRe
                    }
                    i += len
                }
            }
        }
    }

    companion object {
        const val LOW_FFT_SIZE = 8192
        const val HIGH_FFT_SIZE = 4096
        const val BLEND_START_HZ = 200.0
        const val BLEND_END_HZ = 400.0
    }
}
