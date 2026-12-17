package com.example.noma.audio.eq

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure transfer-function magnitude calculator for UI curve rendering and auto-preamp headroom.
 */
object EqResponse {
    const val DEFAULT_CURVE_POINTS = 256
    private const val REFERENCE_SAMPLE_RATE = 48_000

    /** Returns [pointCount] logarithmically spaced frequencies from 20 Hz to 20 kHz. */
    fun logFrequencyGrid(
        pointCount: Int = DEFAULT_CURVE_POINTS,
        minFreqHz: Float = EqConstants.MIN_FREQ_HZ,
        maxFreqHz: Float = EqConstants.MAX_FREQ_HZ
    ): FloatArray {
        val count = pointCount.coerceAtLeast(2)
        val ratio = (maxFreqHz / minFreqHz).toDouble()
        return FloatArray(count) { i ->
            val t = i.toDouble() / (count - 1).toDouble()
            (minFreqHz * ratio.pow(t)).toFloat()
        }
    }

    /** Normalized [0f..1f] horizontal position for a frequency on a log axis. */
    fun freqToNorm(
        freqHz: Float,
        minFreqHz: Float = EqConstants.MIN_FREQ_HZ,
        maxFreqHz: Float = EqConstants.MAX_FREQ_HZ
    ): Float {
        val clamped = freqHz.coerceIn(minFreqHz, maxFreqHz)
        return (ln(clamped / minFreqHz) / ln(maxFreqHz / minFreqHz)).coerceIn(0f, 1f)
    }

    /** Frequency in Hz for a normalized [0f..1f] horizontal position on a log axis. */
    fun normToFreq(
        norm: Float,
        minFreqHz: Float = EqConstants.MIN_FREQ_HZ,
        maxFreqHz: Float = EqConstants.MAX_FREQ_HZ
    ): Float {
        val t = norm.coerceIn(0f, 1f).toDouble()
        val ratio = (maxFreqHz / minFreqHz).toDouble()
        return (minFreqHz * ratio.pow(t)).toFloat().coerceIn(minFreqHz, maxFreqHz)
    }

    /** Evaluates a single band's magnitude response in dB at [freqHz]. */
    fun bandMagnitudeDbAt(
        band: EqBand,
        freqHz: Double,
        sampleRateHz: Int = REFERENCE_SAMPLE_RATE
    ): Double {
        if (!band.isEffectivelyActive) return 0.0
        val sr = sampleRateHz.coerceAtLeast(8000)
        if (freqHz >= sr * 0.499) return -120.0
        val coeffs = BiquadCoeffs.fromBand(band, sr)
        val w = 2.0 * PI * freqHz / sr.toDouble()
        val magSq = coeffs.magnitudeSquaredAt(cos(w), sin(w), cos(2.0 * w), sin(2.0 * w))
        return 10.0 * log10(magSq.coerceAtLeast(1e-12))
    }

    /** Evaluates a single band's magnitude response curve (dB) across [frequenciesHz]. */
    fun computeSingleBandCurveDb(
        band: EqBand,
        frequenciesHz: FloatArray,
        sampleRateHz: Int = REFERENCE_SAMPLE_RATE,
        out: FloatArray = FloatArray(frequenciesHz.size)
    ): FloatArray {
        if (!band.isEffectivelyActive) {
            out.fill(0f)
            return out
        }
        val sr = sampleRateHz.coerceAtLeast(8000)
        val srD = sr.toDouble()
        val coeffs = BiquadCoeffs.fromBand(band, sr)
        for (i in frequenciesHz.indices) {
            val f = frequenciesHz[i].toDouble().coerceIn(10.0, srD * 0.495)
            val w = 2.0 * PI * f / srD
            val magSq = coeffs.magnitudeSquaredAt(cos(w), sin(w), cos(2.0 * w), sin(2.0 * w))
            out[i] = (10.0 * log10(magSq.coerceAtLeast(1e-12))).toFloat()
        }
        return out
    }

    /** Evaluates the cascaded magnitude response (dB) of all active [bands] across [frequenciesHz]. */
    fun computeCombinedCurveDb(
        bands: List<EqBand>,
        frequenciesHz: FloatArray,
        sampleRateHz: Int = REFERENCE_SAMPLE_RATE,
        preampOffsetDb: Float = 0f,
        out: FloatArray = FloatArray(frequenciesHz.size)
    ): FloatArray {
        val sr = sampleRateHz.coerceAtLeast(8000)
        val srD = sr.toDouble()
        val activeCoeffs = bands.mapNotNull { band ->
            if (band.isEffectivelyActive) BiquadCoeffs.fromBand(band, sr) else null
        }
        if (activeCoeffs.isEmpty()) {
            out.fill(preampOffsetDb)
            return out
        }
        for (i in frequenciesHz.indices) {
            val f = frequenciesHz[i].toDouble().coerceIn(10.0, srD * 0.495)
            val w = 2.0 * PI * f / srD
            val cosW = cos(w)
            val sinW = sin(w)
            val cos2W = cos(2.0 * w)
            val sin2W = sin(2.0 * w)
            var totalMagSq = 1.0
            for (c in activeCoeffs) {
                totalMagSq *= c.magnitudeSquaredAt(cosW, sinW, cos2W, sin2W)
            }
            val db = 10.0 * log10(totalMagSq.coerceAtLeast(1e-12)) + preampOffsetDb
            out[i] = db.toFloat()
        }
        return out
    }

    /**
     * Computes automatic negative preamp gain (<= 0 dB) equal to the negated peak boost
     * of the combined response curve so steady-state boosts cannot exceed 0 dBFS.
     */
    fun computeAutoPreampDb(
        bands: List<EqBand>,
        sampleRateHz: Int = REFERENCE_SAMPLE_RATE
    ): Float {
        if (bands.none { it.isEffectivelyActive }) return 0f
        val grid = DEFAULT_AUTO_GRID
        val curve = computeCombinedCurveDb(bands, grid, sampleRateHz, preampOffsetDb = 0f)
        var maxBoostDb = 0f
        for (db in curve) {
            if (db > maxBoostDb) maxBoostDb = db
        }
        return (-maxBoostDb).coerceIn(-24f, 0f)
    }

    /** Effective total preamp gain (dB) combining optional auto-headroom and manual trim. */
    fun effectivePreampDb(
        settings: EqSettings,
        sampleRateHz: Int = REFERENCE_SAMPLE_RATE
    ): Float {
        val autoDb = if (settings.preampAuto) {
            computeAutoPreampDb(settings.effectiveBands(sampleRateHz), sampleRateHz)
        } else {
            0f
        }
        return (autoDb + settings.preampManualDb).coerceIn(-30f, 12f)
    }

    private val DEFAULT_AUTO_GRID: FloatArray = logFrequencyGrid(DEFAULT_CURVE_POINTS)
}
