package com.example.noma.audio.eq

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class EqFilterType(val label: String, val shortLabel: String, val usesGain: Boolean) {
    PEAK("Peak (Bell)", "Bell", true),
    LOW_SHELF("Low Shelf", "Low Shelf", true),
    HIGH_SHELF("High Shelf", "High Shelf", true),
    HIGH_PASS("High-Pass", "Low Cut", false),
    LOW_PASS("Low-Pass", "High Cut", false)
}

@Serializable
enum class RtaMode(val label: String) {
    OFF("Off"),
    POST("Post-EQ"),
    PRE_POST("Pre + Post")
}

@Serializable
data class EqBand(
    val id: Int,
    val type: EqFilterType = EqFilterType.PEAK,
    val freqHz: Float = 1000f,
    val gainDb: Float = 0f,
    val q: Float = 1.0f,
    val enabled: Boolean = true
) {
    val isEffectivelyActive: Boolean
        get() = enabled && (!type.usesGain || abs(gainDb) > 1e-3f)

    fun sanitized(): EqBand = copy(
        id = id.coerceIn(1, EqConstants.MAX_BANDS),
        freqHz = freqHz.takeIf { it.isFinite() }?.coerceIn(EqConstants.MIN_FREQ_HZ, EqConstants.MAX_FREQ_HZ) ?: 1000f,
        gainDb = if (type.usesGain) {
            gainDb.takeIf { it.isFinite() }?.coerceIn(EqConstants.MIN_GAIN_DB, EqConstants.MAX_GAIN_DB) ?: 0f
        } else {
            0f
        },
        q = q.takeIf { it.isFinite() }?.coerceIn(EqConstants.MIN_Q, EqConstants.MAX_Q) ?: 1.0f
    )
}

@Serializable
data class EqPreset(
    val id: String,
    val name: String,
    val bands: List<EqBand>,
    val preampAuto: Boolean = true,
    val preampManualDb: Float = 0f
)

@Serializable
data class EqSettings(
    val enabled: Boolean = false,
    val bands: List<EqBand> = EqConstants.defaultBands(),
    val preampAuto: Boolean = true,
    val preampManualDb: Float = 0f,
    val rtaMode: RtaMode = RtaMode.POST,
    val activePresetId: String? = EqConstants.PRESET_FLAT_ID
) {
    val activeBandCount: Int
        get() = bands.count { it.isEffectivelyActive }

    val isFlat: Boolean
        get() = bands.none { it.isEffectivelyActive }

    fun sanitized(): EqSettings {
        val usedIds = HashSet<Int>()
        val cleanedBands = bands.take(EqConstants.MAX_BANDS).map { raw ->
            val clean = raw.sanitized()
            val finalId = if (usedIds.add(clean.id)) {
                clean.id
            } else {
                (1..EqConstants.MAX_BANDS).first { usedIds.add(it) }
            }
            clean.copy(id = finalId)
        }
        return copy(
            bands = if (cleanedBands.isEmpty()) EqConstants.defaultBands() else cleanedBands,
            preampManualDb = preampManualDb.takeIf { it.isFinite() }
                ?.coerceIn(EqConstants.MIN_PREAMP_DB, EqConstants.MAX_PREAMP_DB) ?: 0f
        )
    }
}

object EqConstants {
    const val MAX_BANDS = 10
    const val DEFAULT_BAND_COUNT = 8

    const val MIN_FREQ_HZ = 20f
    const val MAX_FREQ_HZ = 20_000f

    const val MIN_GAIN_DB = -18f
    const val MAX_GAIN_DB = 18f

    const val MIN_Q = 0.1f
    const val MAX_Q = 18.0f

    const val MIN_PREAMP_DB = -18f
    const val MAX_PREAMP_DB = 12f

    const val PRESET_FLAT_ID = "builtin_flat"

    fun defaultBands(): List<EqBand> = listOf(
        EqBand(id = 1, type = EqFilterType.LOW_SHELF, freqHz = 60f, gainDb = 0f, q = 0.71f, enabled = true),
        EqBand(id = 2, type = EqFilterType.PEAK, freqHz = 150f, gainDb = 0f, q = 1.0f, enabled = true),
        EqBand(id = 3, type = EqFilterType.PEAK, freqHz = 400f, gainDb = 0f, q = 1.0f, enabled = true),
        EqBand(id = 4, type = EqFilterType.PEAK, freqHz = 1000f, gainDb = 0f, q = 1.0f, enabled = true),
        EqBand(id = 5, type = EqFilterType.PEAK, freqHz = 2500f, gainDb = 0f, q = 1.0f, enabled = true),
        EqBand(id = 6, type = EqFilterType.PEAK, freqHz = 6000f, gainDb = 0f, q = 1.0f, enabled = true),
        EqBand(id = 7, type = EqFilterType.HIGH_SHELF, freqHz = 12000f, gainDb = 0f, q = 0.71f, enabled = true),
        EqBand(id = 8, type = EqFilterType.PEAK, freqHz = 16000f, gainDb = 0f, q = 1.0f, enabled = true)
    )
}
