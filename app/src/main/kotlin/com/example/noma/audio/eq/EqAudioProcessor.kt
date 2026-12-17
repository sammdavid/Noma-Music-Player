package com.example.noma.audio.eq

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Real-time parametric equalizer [AudioProcessor] with:
 * - Up to 10 cascaded RBJ biquad bands in 64-bit double precision
 * - Per-sample linear coefficient interpolation (~8 ms ramp) to eliminate zipper noise while dragging
 * - Smooth ramped internal dry/wet bypass so toggling EQ on/off never causes a sink gap or click,
 *   plus zero-CPU byte-for-byte pass-through once ramped off
 * - Auto-preamp headroom + soft-knee safety ceiling at -0.18 dBFS (0.98 FS)
 * - Native support for 16-bit, 24-bit, 32-bit, and IEEE Float PCM without altering sink format
 */
@OptIn(UnstableApi::class)
class EqAudioProcessor(
    private val settingsProvider: () -> EqSettings = { EqualizerState.currentSnapshot },
    private val onSampleRateConfigured: (Int) -> Unit = { sr -> EqualizerState.currentSampleRateHz = sr }
) : BaseAudioProcessor() {

    private val maxBands = EqConstants.MAX_BANDS
    private val maxChannels = 8

    // Current and target biquad coefficients per slot (id - 1)
    private val curB0 = DoubleArray(maxBands) { 1.0 }
    private val curB1 = DoubleArray(maxBands)
    private val curB2 = DoubleArray(maxBands)
    private val curA1 = DoubleArray(maxBands)
    private val curA2 = DoubleArray(maxBands)

    private val tgtB0 = DoubleArray(maxBands) { 1.0 }
    private val tgtB1 = DoubleArray(maxBands)
    private val tgtB2 = DoubleArray(maxBands)
    private val tgtA1 = DoubleArray(maxBands)
    private val tgtA2 = DoubleArray(maxBands)

    private val slotActive = BooleanArray(maxBands)
    private val states = Array(maxChannels) { Array(maxBands) { BiquadState() } }

    private var curPreampGain = 1.0
    private var tgtPreampGain = 1.0
    private var curWetMix = 0.0
    private var tgtWetMix = 0.0

    private var rampFramesRemaining = 0
    private var lastAppliedSnapshot: EqSettings? = null
    private var needsImmediateSnap = true

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        val supported = enc == C.ENCODING_PCM_16BIT ||
            enc == C.ENCODING_PCM_24BIT ||
            enc == C.ENCODING_PCM_32BIT ||
            enc == C.ENCODING_PCM_FLOAT
        if (!supported || inputAudioFormat.channelCount !in 1..maxChannels || inputAudioFormat.sampleRate <= 0) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        onSampleRateConfigured(inputAudioFormat.sampleRate)
        lastAppliedSnapshot = null
        needsImmediateSnap = true
        return inputAudioFormat
    }

    override fun onFlush() {
        resetFilterStates()
        lastAppliedSnapshot = null
        needsImmediateSnap = true
        rampFramesRemaining = 0
    }

    override fun onReset() {
        resetFilterStates()
        lastAppliedSnapshot = null
        needsImmediateSnap = true
        rampFramesRemaining = 0
    }

    private fun resetFilterStates() {
        for (ch in 0 until maxChannels) {
            for (b in 0 until maxBands) {
                states[ch][b].reset()
            }
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val format = inputAudioFormat
        val channels = format.channelCount
        val bytesPerSample = when (format.encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> {
                val out = replaceOutputBuffer(remaining)
                out.put(inputBuffer)
                out.flip()
                return
            }
        }
        val frameSize = channels * bytesPerSample
        val frameCount = remaining / frameSize
        if (frameCount <= 0) return

        val snapshot = settingsProvider()
        if (snapshot !== lastAppliedSnapshot) {
            updateTargets(snapshot, format.sampleRate, immediate = needsImmediateSnap)
            lastAppliedSnapshot = snapshot
            needsImmediateSnap = false
        }

        // Fast-path 1: EQ disabled and dry/wet crossfade has settled to 0.0 -> 100% bit-exact pass-through
        if (!snapshot.enabled && rampFramesRemaining == 0 && curWetMix == 0.0 && tgtWetMix == 0.0) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        // Fast-path 2: EQ enabled, completely flat (0 active bands, 0 dB preamp), and not ramping
        var anySlotActive = false
        for (s in 0 until maxBands) {
            if (slotActive[s]) {
                anySlotActive = true
                break
            }
        }
        if (snapshot.enabled &&
            rampFramesRemaining == 0 &&
            !anySlotActive &&
            abs(curPreampGain - 1.0) < 1e-6 &&
            abs(curWetMix - 1.0) < 1e-6
        ) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val usableBytes = frameCount * frameSize
        val out = replaceOutputBuffer(usableBytes)
        val inPosStart = inputBuffer.position()

        for (frame in 0 until frameCount) {
            if (rampFramesRemaining > 0) {
                val alpha = 1.0 / rampFramesRemaining.toDouble()
                curPreampGain += (tgtPreampGain - curPreampGain) * alpha
                curWetMix += (tgtWetMix - curWetMix) * alpha
                for (s in 0 until maxBands) {
                    if (slotActive[s]) {
                        curB0[s] += (tgtB0[s] - curB0[s]) * alpha
                        curB1[s] += (tgtB1[s] - curB1[s]) * alpha
                        curB2[s] += (tgtB2[s] - curB2[s]) * alpha
                        curA1[s] += (tgtA1[s] - curA1[s]) * alpha
                        curA2[s] += (tgtA2[s] - curA2[s]) * alpha
                    }
                }
                rampFramesRemaining--
                if (rampFramesRemaining == 0) {
                    snapCurrentToTarget()
                }
            }

            val wet = curWetMix
            val dry = 1.0 - wet
            val preamp = curPreampGain
            val frameOffset = inPosStart + frame * frameSize

            when (format.encoding) {
                C.ENCODING_PCM_16BIT -> {
                    for (ch in 0 until channels) {
                        val off = frameOffset + ch * 2
                        val x = inputBuffer.getShort(off).toDouble() / 32768.0
                        val y = processChannelSample(ch, x, preamp, dry, wet)
                        val scaled = (y * 32768.0).roundToInt().coerceIn(-32768, 32767)
                        out.putShort(scaled.toShort())
                    }
                }
                C.ENCODING_PCM_24BIT -> {
                    for (ch in 0 until channels) {
                        val off = frameOffset + ch * 3
                        val b0 = inputBuffer.get(off).toInt() and 0xFF
                        val b1 = inputBuffer.get(off + 1).toInt() and 0xFF
                        val b2 = inputBuffer.get(off + 2).toInt() // signed MSB
                        val raw24 = (b2 shl 16) or (b1 shl 8) or b0
                        val x = raw24.toDouble() / 8388608.0
                        val y = processChannelSample(ch, x, preamp, dry, wet)
                        val scaled = (y * 8388608.0).roundToInt().coerceIn(-8388608, 8388607)
                        out.put((scaled and 0xFF).toByte())
                        out.put(((scaled shr 8) and 0xFF).toByte())
                        out.put(((scaled shr 16) and 0xFF).toByte())
                    }
                }
                C.ENCODING_PCM_32BIT -> {
                    for (ch in 0 until channels) {
                        val off = frameOffset + ch * 4
                        val x = inputBuffer.getInt(off).toDouble() / 2147483648.0
                        val y = processChannelSample(ch, x, preamp, dry, wet)
                        val scaled = (y * 2147483648.0).coerceIn(-2147483648.0, 2147483647.0).toLong().toInt()
                        out.putInt(scaled)
                    }
                }
                C.ENCODING_PCM_FLOAT -> {
                    for (ch in 0 until channels) {
                        val off = frameOffset + ch * 4
                        val x = inputBuffer.getFloat(off).toDouble()
                        val y = processChannelSample(ch, x, preamp, dry, wet)
                        out.putFloat(y.toFloat())
                    }
                }
            }
        }

        inputBuffer.position(inPosStart + usableBytes)
        out.flip()
    }

    private fun processChannelSample(
        ch: Int,
        x: Double,
        preamp: Double,
        dry: Double,
        wet: Double
    ): Double {
        var acc = x * preamp
        val chStates = states[ch]
        for (s in 0 until maxBands) {
            if (slotActive[s]) {
                acc = chStates[s].process(acc, curB0[s], curB1[s], curB2[s], curA1[s], curA2[s])
            }
        }
        val mixed = dry * x + wet * acc
        return softLimit(mixed)
    }

    /** Transparent below 0.98 FS (-0.18 dBFS), smooth tanh knee approaching +/-1.0 FS. */
    private fun softLimit(sample: Double): Double {
        if (!sample.isFinite()) return 0.0
        val mag = abs(sample)
        if (mag <= 0.98) return sample
        val knee = 0.98 + 0.02 * tanh((mag - 0.98) / 0.02)
        return if (sample >= 0.0) knee else -knee
    }

    private fun updateTargets(snapshot: EqSettings, sampleRateHz: Int, immediate: Boolean) {
        for (s in 0 until maxBands) {
            tgtB0[s] = 1.0
            tgtB1[s] = 0.0
            tgtB2[s] = 0.0
            tgtA1[s] = 0.0
            tgtA2[s] = 0.0
        }

        for (band in snapshot.effectiveBands(sampleRateHz)) {
            val slot = (band.id - 1).coerceIn(0, maxBands - 1)
            val coeffs = BiquadCoeffs.fromBand(band, sampleRateHz)
            tgtB0[slot] = coeffs.b0
            tgtB1[slot] = coeffs.b1
            tgtB2[slot] = coeffs.b2
            tgtA1[slot] = coeffs.a1
            tgtA2[slot] = coeffs.a2
        }

        val preampDb = EqResponse.effectivePreampDb(snapshot, sampleRateHz)
        tgtPreampGain = 10.0.pow(preampDb.toDouble() / 20.0)
        tgtWetMix = if (snapshot.enabled) 1.0 else 0.0

        if (immediate) {
            snapCurrentToTarget()
            rampFramesRemaining = 0
        } else {
            var anyDiff = abs(curPreampGain - tgtPreampGain) > 1e-6 ||
                abs(curWetMix - tgtWetMix) > 1e-6
            for (s in 0 until maxBands) {
                val curIsIdentity = curB0[s] == 1.0 && curB1[s] == 0.0 && curB2[s] == 0.0 &&
                    curA1[s] == 0.0 && curA2[s] == 0.0
                val tgtIsIdentity = tgtB0[s] == 1.0 && tgtB1[s] == 0.0 && tgtB2[s] == 0.0 &&
                    tgtA1[s] == 0.0 && tgtA2[s] == 0.0
                slotActive[s] = !curIsIdentity || !tgtIsIdentity
                if (abs(curB0[s] - tgtB0[s]) > 1e-7 ||
                    abs(curB1[s] - tgtB1[s]) > 1e-7 ||
                    abs(curB2[s] - tgtB2[s]) > 1e-7 ||
                    abs(curA1[s] - tgtA1[s]) > 1e-7 ||
                    abs(curA2[s] - tgtA2[s]) > 1e-7
                ) {
                    anyDiff = true
                }
            }
            // ~8 ms parameter ramp (~384 frames @ 48 kHz)
            rampFramesRemaining = if (anyDiff) (sampleRateHz * 8 / 1000).coerceAtLeast(32) else 0
            if (rampFramesRemaining == 0) {
                snapCurrentToTarget()
            }
        }
    }

    private fun snapCurrentToTarget() {
        curPreampGain = tgtPreampGain
        curWetMix = tgtWetMix
        for (s in 0 until maxBands) {
            curB0[s] = tgtB0[s]
            curB1[s] = tgtB1[s]
            curB2[s] = tgtB2[s]
            curA1[s] = tgtA1[s]
            curA2[s] = tgtA2[s]
            val isIdentity = curB0[s] == 1.0 && curB1[s] == 0.0 && curB2[s] == 0.0 &&
                curA1[s] == 0.0 && curA2[s] == 0.0
            slotActive[s] = !isIdentity
            if (isIdentity && curWetMix == 0.0) {
                for (ch in 0 until maxChannels) {
                    states[ch][s].reset()
                }
            }
        }
    }
}
