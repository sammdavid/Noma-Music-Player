package com.example.noma.service

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import com.example.noma.player.AudioSpectrumBus
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * [TeeAudioProcessor.AudioBufferSink] that taps ExoPlayer's decoded PCM audio stream
 * in-process (no RECORD_AUDIO permission required), computes a 2048-point FFT, and
 * maps the spectrum into 52 logarithmically spaced EQ bands published to [AudioSpectrumBus].
 * Automatically short-circuits when no UI visualizer observer is active.
 */
@OptIn(UnstableApi::class)
class AudioSpectrumAnalyzer : TeeAudioProcessor.AudioBufferSink {

    private var sampleRateHz = 44100
    private var channelCount = 2
    private var encoding = C.ENCODING_PCM_16BIT

    // 2048-point FFT buffers (pre-allocated to avoid GC churn on the audio thread)
    private val fftSize = 2048
    private val halfFft = fftSize / 2
    private val sampleRing = FloatArray(fftSize)
    private var ringIndex = 0
    private var samplesAccumulated = 0
    private var wasObserverActive = false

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
    private val bands = FloatArray(AudioSpectrumBus.BAND_COUNT)

    // Precomputed fractional log-spaced bin ranges for the current sample rate
    private var binCenters = FloatArray(AudioSpectrumBus.BAND_COUNT)
    private var binStarts = IntArray(AudioSpectrumBus.BAND_COUNT)
    private var binEnds = IntArray(AudioSpectrumBus.BAND_COUNT)
    private var lastEmitMs = 0L

    init {
        recomputeBandBins(sampleRateHz)
    }

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        this.sampleRateHz = if (sampleRateHz > 0) sampleRateHz else 44100
        this.channelCount = if (channelCount > 0) channelCount else 2
        this.encoding = encoding
        ringIndex = 0
        samplesAccumulated = 0
        sampleRing.fill(0f)
        recomputeBandBins(this.sampleRateHz)
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!AudioSpectrumBus.hasActiveObservers) {
            if (wasObserverActive) {
                wasObserverActive = false
                samplesAccumulated = 0
            }
            return
        }
        wasObserverActive = true

        val remaining = buffer.remaining()
        if (remaining <= 0) return

        val roBuffer = buffer.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)
        val channels = channelCount.coerceAtLeast(1)

        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val frameBytes = channels * 2
                var pos = roBuffer.position()
                val limit = roBuffer.limit()
                while (pos + frameBytes <= limit) {
                    var sum = 0f
                    for (ch in 0 until channels) {
                        sum += roBuffer.getShort(pos + ch * 2) / 32768f
                    }
                    pushSample(sum / channels)
                    pos += frameBytes
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                val frameBytes = channels * 4
                var pos = roBuffer.position()
                val limit = roBuffer.limit()
                while (pos + frameBytes <= limit) {
                    var sum = 0f
                    for (ch in 0 until channels) {
                        sum += roBuffer.getFloat(pos + ch * 4)
                    }
                    pushSample((sum / channels).coerceIn(-1f, 1f))
                    pos += frameBytes
                }
            }
            C.ENCODING_PCM_24BIT -> {
                val frameBytes = channels * 3
                var pos = roBuffer.position()
                val limit = roBuffer.limit()
                while (pos + frameBytes <= limit) {
                    var sum = 0f
                    for (ch in 0 until channels) {
                        val b0 = roBuffer.get(pos + ch * 3).toInt() and 0xFF
                        val b1 = roBuffer.get(pos + ch * 3 + 1).toInt() and 0xFF
                        val b2 = roBuffer.get(pos + ch * 3 + 2).toInt() // signed high byte
                        val sample = (b2 shl 16) or (b1 shl 8) or b0
                        sum += sample / 8388608f
                    }
                    pushSample(sum / channels)
                    pos += frameBytes
                }
            }
            C.ENCODING_PCM_32BIT -> {
                val frameBytes = channels * 4
                var pos = roBuffer.position()
                val limit = roBuffer.limit()
                while (pos + frameBytes <= limit) {
                    var sum = 0f
                    for (ch in 0 until channels) {
                        sum += roBuffer.getInt(pos + ch * 4) / 2147483648f
                    }
                    pushSample(sum / channels)
                    pos += frameBytes
                }
            }
            else -> return
        }

        val now = SystemClock.elapsedRealtime()
        if (samplesAccumulated >= fftSize / 2 && now - lastEmitMs >= 28L) {
            lastEmitMs = now
            computeAndPublish()
        }
    }

    private fun pushSample(sample: Float) {
        sampleRing[ringIndex] = sample
        ringIndex = (ringIndex + 1) and (fftSize - 1)
        if (samplesAccumulated < fftSize) samplesAccumulated++
    }

    private fun computeAndPublish() {
        // Unroll ring buffer directly into bit-reversed FFT order with Hann window
        for (i in 0 until fftSize) {
            val idx = (ringIndex + i) and (fftSize - 1)
            val rev = bitReversedIndices[i]
            real[rev] = sampleRing[idx] * hannWindow[i]
            imag[rev] = 0f
        }

        fftInPlace(real, imag)

        // Compute normalized magnitude spectrum
        val invN = 2f / fftSize
        for (i in 0 until halfFft) {
            val re = real[i]
            val im = imag[i]
            magnitudes[i] = sqrt(re * re + im * im) * invN
        }

        val count = AudioSpectrumBus.BAND_COUNT
        for (b in 0 until count) {
            val start = binStarts[b]
            val end = binEnds[b]
            val mag = if (start == end) {
                val center = binCenters[b]
                val lo = center.toInt().coerceIn(1, halfFft - 2)
                val frac = (center - lo).coerceIn(0f, 1f)
                magnitudes[lo] * (1f - frac) + magnitudes[lo + 1] * frac
            } else {
                var sumSq = 0f
                var peak = 0f
                val span = (end - start + 1).coerceAtLeast(1)
                for (k in start..end) {
                    val m = magnitudes[k]
                    if (m > peak) peak = m
                    sumSq += m * m
                }
                val rms = sqrt(sumSq / span)
                peak * 0.7f + rms * 0.3f
            }

            // Compensate for music's natural ~3 dB/octave pink-noise roll-off (+24 dB across spectrum)
            val db = 20f * log10(mag + 1e-6f)
            val tiltDb = (b.toFloat() / count) * 24f
            val linear = ((db + tiltDb + 50f) / 44f).coerceIn(0f, 1f)
            bands[b] = linear.pow(1.45f)
        }

        AudioSpectrumBus.publish(bands)
    }

    private fun recomputeBandBins(sr: Int) {
        val count = AudioSpectrumBus.BAND_COUNT
        val minFreq = 36.0
        val maxFreq = (sr * 0.35).coerceAtMost(12500.0).coerceAtLeast(4000.0)
        val nyquist = sr / 2.0
        val ratio = maxFreq / minFreq

        for (b in 0 until count) {
            val fLow = minFreq * ratio.pow(b.toDouble() / count)
            val fHigh = minFreq * ratio.pow((b + 1).toDouble() / count)
            val fMid = sqrt(fLow * fHigh)
            binCenters[b] = ((fMid / nyquist) * halfFft).toFloat().coerceIn(1f, (halfFft - 2).toFloat())
            val binLow = ((fLow / nyquist) * halfFft).toInt().coerceIn(1, halfFft - 1)
            val binHigh = ((fHigh / nyquist) * halfFft).toInt().coerceIn(binLow, halfFft - 1)
            binStarts[b] = binLow
            binEnds[b] = binHigh
        }
    }

    /** In-place iterative radix-2 Cooley-Tukey FFT using precomputed twiddle steps. */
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
