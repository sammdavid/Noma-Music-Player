package com.example.noma.audio.eq

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin

/**
 * Compensates for inter-band overlap in the 10-band octave Graphic EQ so that the cascaded
 * response at each band's center frequency matches the user's slider setting rather than
 * overshooting when neighboring bands are boosted or cut together.
 *
 * Uses a pre-inverted 10x10 coupling matrix plus 4 exact residual refinement steps against
 * the true RBJ peaking biquad transfer function.
 */
object GeqCompensator {
    private const val BAND_COUNT = 10
    private const val MAX_INTERNAL_GAIN_DB = 22f
    private const val MAX_ITERATIONS = 4
    private const val CONVERGENCE_DB = 0.02

    private val centerFreqs: DoubleArray = DoubleArray(BAND_COUNT) { i ->
        EqConstants.GEQ_FREQUENCIES_HZ[i].toDouble()
    }

    // Cached inverse coupling matrix for 48 kHz (used as the Jacobian preconditioner for all rates)
    private val inverseCoupling48k: Array<DoubleArray> by lazy {
        val sr = 48_000
        val refGain = 6.0f
        val matrix = Array(BAND_COUNT) { DoubleArray(BAND_COUNT) }
        for (j in 0 until BAND_COUNT) {
            val band = EqBand(
                id = j + 1,
                type = EqFilterType.PEAK,
                freqHz = EqConstants.GEQ_FREQUENCIES_HZ[j],
                gainDb = refGain,
                q = EqConstants.GEQ_BAND_Q,
                enabled = true
            )
            val coeffs = BiquadCoeffs.fromBand(band, sr)
            for (i in 0 until BAND_COUNT) {
                val w = 2.0 * PI * centerFreqs[i] / sr.toDouble()
                val magSq = coeffs.magnitudeSquaredAt(cos(w), sin(w), cos(2.0 * w), sin(2.0 * w))
                val db = 10.0 * log10(magSq.coerceAtLeast(1e-12))
                matrix[i][j] = db / refGain.toDouble()
            }
        }
        invertMatrix(matrix)
    }

    /**
     * Returns compensated [EqBand] gains for the 10-band GEQ so the cascaded response at each
     * center frequency matches the input [bands]' target gains.
     */
    fun solveCompensatedBands(
        bands: List<EqBand>,
        sampleRateHz: Int = 48_000
    ): List<EqBand> {
        if (bands.size != BAND_COUNT || bands.none { it.isEffectivelyActive }) {
            return bands
        }

        val sr = sampleRateHz.coerceAtLeast(8_000)
        val targets = DoubleArray(BAND_COUNT) { i ->
            if (bands[i].enabled) bands[i].gainDb.toDouble() else 0.0
        }
        val gains = targets.copyOf()
        val inv = inverseCoupling48k

        val cosW = DoubleArray(BAND_COUNT)
        val sinW = DoubleArray(BAND_COUNT)
        val cos2W = DoubleArray(BAND_COUNT)
        val sin2W = DoubleArray(BAND_COUNT)
        val srD = sr.toDouble()
        for (i in 0 until BAND_COUNT) {
            val f = centerFreqs[i].coerceAtMost(srD * 0.49)
            val w = 2.0 * PI * f / srD
            cosW[i] = cos(w)
            sinW[i] = sin(w)
            cos2W[i] = cos(2.0 * w)
            sin2W[i] = sin(2.0 * w)
        }

        val error = DoubleArray(BAND_COUNT)
        val coeffs = arrayOfNulls<BiquadCoeffs>(BAND_COUNT)

        for (iter in 0 until MAX_ITERATIONS) {
            for (j in 0 until BAND_COUNT) {
                val g = gains[j].toFloat()
                coeffs[j] = if (abs(g) > 1e-3f) {
                    BiquadCoeffs.fromBand(
                        bands[j].copy(gainDb = g, enabled = true),
                        sr
                    )
                } else {
                    null
                }
            }

            var maxAbsErr = 0.0
            for (i in 0 until BAND_COUNT) {
                var magSq = 1.0
                for (j in 0 until BAND_COUNT) {
                    val c = coeffs[j] ?: continue
                    magSq *= c.magnitudeSquaredAt(cosW[i], sinW[i], cos2W[i], sin2W[i])
                }
                val actualDb = 10.0 * log10(magSq.coerceAtLeast(1e-12))
                val e = targets[i] - actualDb
                error[i] = e
                val ae = abs(e)
                if (ae > maxAbsErr) maxAbsErr = ae
            }

            if (maxAbsErr < CONVERGENCE_DB) break

            for (i in 0 until BAND_COUNT) {
                var delta = 0.0
                val row = inv[i]
                for (j in 0 until BAND_COUNT) {
                    delta += row[j] * error[j]
                }
                gains[i] = (gains[i] + delta).coerceIn(
                    -MAX_INTERNAL_GAIN_DB.toDouble(),
                    MAX_INTERNAL_GAIN_DB.toDouble()
                )
            }
        }

        return bands.mapIndexed { idx, band ->
            val solved = gains[idx].toFloat()
            band.copy(gainDb = if (abs(solved) < 1e-3f) 0f else solved, enabled = true)
        }
    }

    /** Gauss-Jordan inversion with partial pivoting for small dense matrices. */
    private fun invertMatrix(src: Array<DoubleArray>): Array<DoubleArray> {
        val n = src.size
        val a = Array(n) { i -> src[i].copyOf() }
        val inv = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 1.0 else 0.0 } }

        for (col in 0 until n) {
            var pivotRow = col
            var bestAbs = abs(a[col][col])
            for (row in (col + 1) until n) {
                val cand = abs(a[row][col])
                if (cand > bestAbs) {
                    bestAbs = cand
                    pivotRow = row
                }
            }
            if (pivotRow != col) {
                val tmpA = a[col]; a[col] = a[pivotRow]; a[pivotRow] = tmpA
                val tmpI = inv[col]; inv[col] = inv[pivotRow]; inv[pivotRow] = tmpI
            }
            val pivot = a[col][col].takeIf { abs(it) > 1e-9 } ?: 1.0
            for (k in 0 until n) {
                a[col][k] /= pivot
                inv[col][k] /= pivot
            }
            for (row in 0 until n) {
                if (row == col) continue
                val factor = a[row][col]
                if (abs(factor) < 1e-12) continue
                for (k in 0 until n) {
                    a[row][k] -= factor * a[col][k]
                    inv[row][k] -= factor * inv[col][k]
                }
            }
        }
        return inv
    }
}
