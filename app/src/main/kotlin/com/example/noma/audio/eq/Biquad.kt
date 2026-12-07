package com.example.noma.audio.eq

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Normalized RBJ Audio-EQ-Cookbook biquad coefficients (a0 normalized to 1.0):
 * H(z) = (b0 + b1*z^-1 + b2*z^-2) / (1 + a1*z^-1 + a2*z^-2)
 */
data class BiquadCoeffs(
    val b0: Double = 1.0,
    val b1: Double = 0.0,
    val b2: Double = 0.0,
    val a1: Double = 0.0,
    val a2: Double = 0.0
) {
    val isIdentity: Boolean
        get() = b0 == 1.0 && b1 == 0.0 && b2 == 0.0 && a1 == 0.0 && a2 == 0.0

    fun magnitudeSquaredAt(
        cosW: Double,
        sinW: Double,
        cos2W: Double,
        sin2W: Double
    ): Double {
        if (isIdentity) return 1.0
        val numRe = b0 + b1 * cosW + b2 * cos2W
        val numIm = -(b1 * sinW + b2 * sin2W)
        val denRe = 1.0 + a1 * cosW + a2 * cos2W
        val denIm = -(a1 * sinW + a2 * sin2W)
        val numSq = numRe * numRe + numIm * numIm
        val denSq = (denRe * denRe + denIm * denIm).coerceAtLeast(1e-18)
        return numSq / denSq
    }

    companion object {
        val IDENTITY = BiquadCoeffs()

        fun fromBand(band: EqBand, sampleRateHz: Int): BiquadCoeffs {
            if (!band.isEffectivelyActive || sampleRateHz <= 0) return IDENTITY
            return compute(
                type = band.type,
                freqHz = band.freqHz.toDouble(),
                gainDb = band.gainDb.toDouble(),
                q = band.q.toDouble(),
                sampleRateHz = sampleRateHz.toDouble()
            )
        }

        fun compute(
            type: EqFilterType,
            freqHz: Double,
            gainDb: Double,
            q: Double,
            sampleRateHz: Double
        ): BiquadCoeffs {
            if (sampleRateHz <= 0.0) return IDENTITY
            val f0 = freqHz.coerceIn(10.0, sampleRateHz * 0.475)
            val safeQ = q.coerceIn(EqConstants.MIN_Q.toDouble(), EqConstants.MAX_Q.toDouble())
            val clampedGain = gainDb.coerceIn(EqConstants.MIN_GAIN_DB.toDouble(), EqConstants.MAX_GAIN_DB.toDouble())

            if (type.usesGain && kotlin.math.abs(clampedGain) <= 1e-4) {
                return IDENTITY
            }

            val w0 = 2.0 * PI * f0 / sampleRateHz
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * safeQ)

            val b0: Double
            val b1: Double
            val b2: Double
            val a0: Double
            val a1: Double
            val a2: Double

            when (type) {
                EqFilterType.PEAK -> {
                    val a = 10.0.pow(clampedGain / 40.0)
                    b0 = 1.0 + alpha * a
                    b1 = -2.0 * cosW0
                    b2 = 1.0 - alpha * a
                    a0 = 1.0 + alpha / a
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha / a
                }
                EqFilterType.LOW_SHELF -> {
                    val a = 10.0.pow(clampedGain / 40.0)
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                    b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                    b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                    b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                    a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                    a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                    a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
                }
                EqFilterType.HIGH_SHELF -> {
                    val a = 10.0.pow(clampedGain / 40.0)
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                    b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                    b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                    b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                    a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                    a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                    a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
                }
                EqFilterType.HIGH_PASS -> {
                    val onePlusCos = 1.0 + cosW0
                    b0 = onePlusCos * 0.5
                    b1 = -onePlusCos
                    b2 = onePlusCos * 0.5
                    a0 = 1.0 + alpha
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha
                }
                EqFilterType.LOW_PASS -> {
                    val oneMinusCos = 1.0 - cosW0
                    b0 = oneMinusCos * 0.5
                    b1 = oneMinusCos
                    b2 = oneMinusCos * 0.5
                    a0 = 1.0 + alpha
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha
                }
            }

            if (!a0.isFinite() || kotlin.math.abs(a0) < 1e-15) return IDENTITY
            val invA0 = 1.0 / a0
            return BiquadCoeffs(
                b0 = b0 * invA0,
                b1 = b1 * invA0,
                b2 = b2 * invA0,
                a1 = a1 * invA0,
                a2 = a2 * invA0
            )
        }
    }
}

/**
 * Direct Form II Transposed double-precision biquad filter state for one channel.
 * Double state prevents limit cycles and quantization noise on high-Q low-frequency bands.
 */
class BiquadState {
    private var z1: Double = 0.0
    private var z2: Double = 0.0

    fun reset() {
        z1 = 0.0
        z2 = 0.0
    }

    fun process(
        x: Double,
        b0: Double,
        b1: Double,
        b2: Double,
        a1: Double,
        a2: Double
    ): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        if (!y.isFinite()) {
            z1 = 0.0
            z2 = 0.0
            return x
        }
        return y
    }

    fun process(x: Double, coeffs: BiquadCoeffs): Double =
        process(x, coeffs.b0, coeffs.b1, coeffs.b2, coeffs.a1, coeffs.a2)
}
