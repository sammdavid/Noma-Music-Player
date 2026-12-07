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
 * 4096-point Hann-windowed Real-Time Analyzer [TeeAudioProcessor.AudioBufferSink] producing
 * 256 logarithmically spaced spectrum points (20 Hz – 20 kHz) in dBFS with attack/release
 * smoothing, optional pink-noise visual tilt centered at 1 kHz, and peak-hold decay.
 */
@OptIn(UnstableApi::class)
class RtaAnalyzer(
    private val isActiveProvider: () -> Boolean,
    private val onPublish: (smoothedDb: FloatArray, peakHoldDb: FloatArray) -> Unit,
    private val tiltDbPerOctave: Float = 3.0f,
    private val emitIntervalMs: Long = 32L,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() }
) : TeeAudioProcessor.AudioBufferSink {

    private var sampleRateHz = 48_000
    private var channelCount = 2
    private var encoding = C.ENCODING_PCM_16BIT

    private val fftSize = 4096
    private val halfFft = fftSize / 2
    private val pointCount = RtaBus.POINT_COUNT

    private val sampleRing = FloatArray(fftSize)
    private var ringIndex = 0
    private var samplesAccumulated = 0
    private var wasActive = false
    private var hasInitializedSmoothing = false

    private val hannWindow = FloatArray(fftSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
    }
    private val bitReversedIndices = IntArray(fftSize).apply {
        val bits = Integer.numberOfTrailingZeros(fftSize)
        for (i in 0 until fftSize) {
            this[i] = Integer.reverse(i) ushr (32 - bits)
        }
    }
    private val stageCount = Integer.numberOfTrailingZeros(fftSize)
    private val stageWLenRe = FloatArray(stageCount).apply {
        for (s in 0 until stageCount) {
            val len = 1 shl (s + 1)
            this[s] = cos(-2.0 * PI / len).toFloat()
        }
    }
    private val stageWLenIm = FloatArray(stageCount).apply {
        for (s in 0 until stageCount) {
            val len = 1 shl (s + 1)
            this[s] = sin(-2.0 * PI / len).toFloat()
        }
    }

    private val real = FloatArray(fftSize)
    private val imag = FloatArray(fftSize)
    private val magnitudes = FloatArray(halfFft)

    private val binCenters = FloatArray(pointCount)
    private val binStarts = IntArray(pointCount)
    private val binEnds = IntArray(pointCount)
    private val pointTiltDb = FloatArray(pointCount)

    private val smoothedDb = FloatArray(pointCount) { RtaBus.MIN_DB }
    private val peakHoldDb = FloatArray(pointCount) { RtaBus.MIN_DB }
    private val peakHoldAge = IntArray(pointCount)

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
        smoothedDb.fill(RtaBus.MIN_DB)
        peakHoldDb.fill(RtaBus.MIN_DB)
        peakHoldAge.fill(0)
        hasInitializedSmoothing = false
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
        if (samplesAccumulated >= fftSize / 2 && now - lastEmitMs >= emitIntervalMs) {
            lastEmitMs = now
            computeAndEmit()
        }
    }

    private fun pushSample(sample: Float) {
        sampleRing[ringIndex] = if (sample.isFinite()) sample else 0f
        ringIndex = (ringIndex + 1) and (fftSize - 1)
        if (samplesAccumulated < fftSize) samplesAccumulated++
    }

    private fun computeAndEmit() {
        for (i in 0 until fftSize) {
            val idx = (ringIndex + i) and (fftSize - 1)
            val rev = bitReversedIndices[i]
            real[rev] = sampleRing[idx] * hannWindow[i]
            imag[rev] = 0f
        }

        fftInPlace(real, imag)

        // Hann window coherent gain is 0.5, so 4 / fftSize normalizes a 1.0 peak sine to 0 dBFS
        val scale = 4f / fftSize.toFloat()
        for (k in 0 until halfFft) {
            val re = real[k]
            val im = imag[k]
            magnitudes[k] = sqrt(re * re + im * im) * scale
        }

        val attack = 0.58f
        val release = 0.18f
        val holdFrames = 22
        val peakDecayPerFrame = 0.65f

        for (p in 0 until pointCount) {
            val start = binStarts[p]
            val end = binEnds[p]
            val mag = if (start >= end) {
                val center = binCenters[p]
                val lo = center.toInt().coerceIn(1, halfFft - 2)
                val frac = (center - lo).coerceIn(0f, 1f)
                magnitudes[lo] * (1f - frac) + magnitudes[lo + 1] * frac
            } else {
                var maxMag = 0f
                var sumSq = 0f
                val span = (end - start + 1).coerceAtLeast(1)
                for (k in start..end) {
                    val m = magnitudes[k]
                    if (m > maxMag) maxMag = m
                    sumSq += m * m
                }
                val rms = sqrt(sumSq / span)
                maxMag * 0.75f + rms * 0.25f
            }

            val rawDb = 20f * log10(mag.coerceAtLeast(1e-6f)) + pointTiltDb[p]
            val clampedDb = rawDb.coerceIn(RtaBus.MIN_DB, RtaBus.MAX_DB)

            val prev = smoothedDb[p]
            val next = if (!hasInitializedSmoothing) {
                clampedDb
            } else if (clampedDb >= prev) {
                prev + (clampedDb - prev) * attack
            } else {
                prev + (clampedDb - prev) * release
            }
            smoothedDb[p] = next

            if (next >= peakHoldDb[p]) {
                peakHoldDb[p] = next
                peakHoldAge[p] = 0
            } else {
                peakHoldAge[p]++
                if (peakHoldAge[p] > holdFrames) {
                    peakHoldDb[p] = (peakHoldDb[p] - peakDecayPerFrame).coerceAtLeast(next)
                }
            }
        }
        hasInitializedSmoothing = true
        onPublish(smoothedDb, peakHoldDb)
    }

    private fun recomputeLogBins(sr: Int) {
        val minF = EqConstants.MIN_FREQ_HZ.toDouble()
        val maxF = EqConstants.MAX_FREQ_HZ.toDouble()
        val nyquist = (sr / 2.0).coerceAtLeast(4000.0)
        val ratio = maxF / minF
        val invLn2 = 1.0 / ln(2.0)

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

            val octavesFrom1k = ln(fMid / 1000.0) * invLn2
            pointTiltDb[p] = (octavesFrom1k * tiltDbPerOctave).toFloat()
        }
    }

    private fun fftInPlace(re: FloatArray, im: FloatArray) {
        val n = re.size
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
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vIdx = i + k + halfLen
                    val vRe = re[vIdx] * wRe - im[vIdx] * wIm
                    val vIm = re[vIdx] * wIm + im[vIdx] * wRe

                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[vIdx] = uRe - vRe
                    im[vIdx] = uIm - vIm

                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                }
                i += len
            }
        }
    }
}
