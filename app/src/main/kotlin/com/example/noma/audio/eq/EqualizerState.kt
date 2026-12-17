package com.example.noma.audio.eq

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Process-wide equalizer state shared lock-free with [EqAudioProcessor] on the audio thread
 * and observed via [StateFlow] by Compose UI and [com.example.noma.player.PlayerViewModel].
 */
object EqualizerState {
    private const val PREFS_NAME = "noma_eq_prefs"
    private const val KEY_SETTINGS_V1 = "eq_settings_v1"
    private const val KEY_PRESETS_V1 = "eq_user_presets_v1"
    private const val SAVE_DEBOUNCE_MS = 350L

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var initialized = false

    private val _settings = MutableStateFlow(EqSettings())
    val settings: StateFlow<EqSettings> = _settings.asStateFlow()

    private val _userPresets = MutableStateFlow<List<EqPreset>>(emptyList())
    val userPresets: StateFlow<List<EqPreset>> = _userPresets.asStateFlow()

    /** Lock-free immutable snapshot read by [EqAudioProcessor] at the start of each buffer. */
    @Volatile
    var currentSnapshot: EqSettings = _settings.value
        private set

    /** Active audio stream sample rate reported by [EqAudioProcessor] (defaults to 48 kHz). */
    @Volatile
    var currentSampleRateHz: Int = 48_000

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            val loadedSettings = decodeSettingsJson(sp.getString(KEY_SETTINGS_V1, null))
            val loadedPresets = decodePresetsJson(sp.getString(KEY_PRESETS_V1, null))
            currentSnapshot = loadedSettings
            _settings.value = loadedSettings
            _userPresets.value = loadedPresets
            initialized = true
        }
    }

    fun updateSettings(transform: (EqSettings) -> EqSettings) {
        val updated = transform(_settings.value).sanitized()
        if (updated == _settings.value) return
        currentSnapshot = updated
        _settings.value = updated
        scheduleSaveSettings(updated)
    }

    fun setEnabled(enabled: Boolean) {
        updateSettings { it.copy(enabled = enabled) }
    }

    fun setMode(mode: EqMode) {
        updateSettings { it.copy(mode = mode) }
    }

    fun updateGeqBandGain(bandId: Int, gainDb: Float) {
        val clamped = gainDb.takeIf { it.isFinite() }
            ?.coerceIn(EqConstants.MIN_GAIN_DB, EqConstants.MAX_GAIN_DB) ?: 0f
        updateSettings { current ->
            val updated = current.geqBands.map { b ->
                if (b.id == bandId) b.copy(gainDb = clamped) else b
            }
            current.copy(geqBands = updated, activePresetId = null)
        }
    }

    fun setRtaMode(mode: RtaMode) {
        updateSettings { it.copy(rtaMode = mode) }
    }

    fun setPreamp(auto: Boolean, manualDb: Float) {
        updateSettings {
            it.copy(
                preampAuto = auto,
                preampManualDb = manualDb.coerceIn(EqConstants.MIN_PREAMP_DB, EqConstants.MAX_PREAMP_DB),
                activePresetId = null
            )
        }
    }

    fun updateBand(bandId: Int, transform: (EqBand) -> EqBand) {
        updateSettings { current ->
            val updatedBands = current.bands.map { b ->
                if (b.id == bandId) transform(b).sanitized() else b
            }
            current.copy(bands = updatedBands, activePresetId = null)
        }
    }

    fun addBand(
        freqHz: Float,
        gainDb: Float = 0f,
        type: EqFilterType = EqFilterType.PEAK,
        q: Float = 1.0f
    ): Int? {
        val current = _settings.value
        if (current.bands.size >= EqConstants.MAX_BANDS) return null
        val used = current.bands.map { it.id }.toSet()
        val nextId = (1..EqConstants.MAX_BANDS).firstOrNull { it !in used } ?: return null
        val newBand = EqBand(
            id = nextId,
            type = type,
            freqHz = freqHz,
            gainDb = gainDb,
            q = q,
            enabled = true
        ).sanitized()
        val sortedBands = (current.bands + newBand).sortedBy { it.freqHz }
        updateSettings {
            it.copy(bands = sortedBands, activePresetId = null)
        }
        return nextId
    }

    fun removeBand(bandId: Int): EqBand? {
        val current = _settings.value
        if (current.bands.size <= 1) return null
        val removed = current.bands.firstOrNull { it.id == bandId } ?: return null
        updateSettings {
            it.copy(
                bands = it.bands.filterNot { b -> b.id == bandId },
                activePresetId = null
            )
        }
        return removed
    }

    fun restoreBand(band: EqBand) {
        val current = _settings.value
        if (current.bands.size >= EqConstants.MAX_BANDS) return
        val restored = (current.bands.filterNot { it.id == band.id } + band.sanitized())
            .sortedBy { it.freqHz }
        updateSettings {
            it.copy(bands = restored, activePresetId = null)
        }
    }

    fun resetToFlat() {
        updateSettings { current ->
            if (current.mode == EqMode.GRAPHIC) {
                current.copy(
                    geqBands = EqConstants.defaultGeqBands(),
                    preampAuto = true,
                    preampManualDb = 0f,
                    activePresetId = EqConstants.PRESET_FLAT_ID
                )
            } else {
                current.copy(
                    bands = EqConstants.defaultBands(),
                    preampAuto = true,
                    preampManualDb = 0f,
                    activePresetId = EqConstants.PRESET_FLAT_ID
                )
            }
        }
    }

    fun applyPreset(presetId: String) {
        if (presetId == EqConstants.PRESET_FLAT_ID) {
            resetToFlat()
            return
        }
        val preset = _userPresets.value.firstOrNull { it.id == presetId } ?: return
        updateSettings { current ->
            if (preset.mode == EqMode.GRAPHIC) {
                current.copy(
                    mode = EqMode.GRAPHIC,
                    geqBands = preset.bands.map { b -> b.sanitized() },
                    preampAuto = preset.preampAuto,
                    preampManualDb = preset.preampManualDb,
                    activePresetId = preset.id,
                    geqCompensated = preset.geqCompensated
                )
            } else {
                current.copy(
                    mode = EqMode.PARAMETRIC,
                    bands = preset.bands.map { b -> b.sanitized() },
                    preampAuto = preset.preampAuto,
                    preampManualDb = preset.preampManualDb,
                    activePresetId = preset.id
                )
            }
        }
    }

    fun saveUserPreset(name: String): EqPreset? {
        val cleanName = name.trim().take(40)
        if (cleanName.isEmpty()) return null
        val snap = _settings.value
        val preset = EqPreset(
            id = "user_${UUID.randomUUID()}",
            name = cleanName,
            bands = snap.activeBands,
            preampAuto = snap.preampAuto,
            preampManualDb = snap.preampManualDb,
            mode = snap.mode,
            geqCompensated = snap.geqCompensated
        )
        val updatedList = _userPresets.value + preset
        _userPresets.value = updatedList
        savePresetsImmediately(updatedList)
        updateSettings { it.copy(activePresetId = preset.id) }
        return preset
    }

    fun renameUserPreset(presetId: String, newName: String) {
        val cleanName = newName.trim().take(40)
        if (cleanName.isEmpty()) return
        val updatedList = _userPresets.value.map {
            if (it.id == presetId) it.copy(name = cleanName) else it
        }
        _userPresets.value = updatedList
        savePresetsImmediately(updatedList)
    }

    fun deleteUserPreset(presetId: String) {
        val updatedList = _userPresets.value.filterNot { it.id == presetId }
        _userPresets.value = updatedList
        savePresetsImmediately(updatedList)
        if (_settings.value.activePresetId == presetId) {
            updateSettings { it.copy(activePresetId = null) }
        }
    }

    private fun scheduleSaveSettings(snapshot: EqSettings) {
        val sp = prefs ?: return
        saveJob?.cancel()
        saveJob = ioScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            sp.edit().putString(KEY_SETTINGS_V1, encodeSettingsJson(snapshot)).apply()
        }
    }

    private fun savePresetsImmediately(presets: List<EqPreset>) {
        val sp = prefs ?: return
        ioScope.launch {
            sp.edit().putString(KEY_PRESETS_V1, encodePresetsJson(presets)).apply()
        }
    }

    fun encodeSettingsJson(settings: EqSettings): String =
        json.encodeToString(settings.sanitized())

    fun decodeSettingsJson(raw: String?): EqSettings {
        if (raw.isNullOrBlank()) return EqSettings()
        return runCatching { json.decodeFromString<EqSettings>(raw).sanitized() }
            .getOrElse { EqSettings() }
    }

    fun encodePresetsJson(presets: List<EqPreset>): String =
        json.encodeToString(presets)

    fun decodePresetsJson(raw: String?): List<EqPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<EqPreset>>(raw).map { p ->
                p.copy(
                    name = p.name.trim().ifEmpty { "Preset" },
                    bands = p.bands.take(EqConstants.MAX_BANDS).map { it.sanitizedForPresetStorage() }
                        .ifEmpty { EqConstants.defaultBands() },
                    preampManualDb = p.preampManualDb.takeIf { it.isFinite() }
                        ?.coerceIn(EqConstants.MIN_PREAMP_DB, EqConstants.MAX_PREAMP_DB) ?: 0f
                )
            }
        }.getOrElse { emptyList() }
    }
}
