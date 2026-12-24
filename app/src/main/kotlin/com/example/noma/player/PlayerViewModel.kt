package com.example.noma.player

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.noma.audio.eq.EqBand
import com.example.noma.audio.eq.EqFilterType
import com.example.noma.audio.eq.EqMode
import com.example.noma.audio.eq.EqPreset
import com.example.noma.audio.eq.EqSettings
import com.example.noma.audio.eq.EqualizerState
import com.example.noma.audio.eq.RtaMode
import com.example.noma.companion.CompanionBridge
import com.example.noma.companion.RemotePlaybackReport
import com.example.noma.data.DetectedAudioFolder
import com.example.noma.data.EmbeddedMetadataCache
import com.example.noma.data.LyricsRepository
import com.example.noma.data.MusicFolderFilter
import com.example.noma.data.MusicRepository
import com.example.noma.data.RecommendedTrack
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.data.resolveAlbumArtistName
import com.example.noma.data.acquire.AcquisitionManager
import com.example.noma.data.sortedByAlbumTrackOrder
import com.example.noma.service.MusicService
import com.example.noma.ui.theme.NomaAppearanceSettings
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.NowPlayingScrubberStyle
import com.example.noma.ui.theme.applyNomaAppearance
import com.example.noma.ui.theme.applyNomaThemeMode
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLDecoder
import java.util.UUID

enum class RecentlyPlayedType {
    TRACK,
    ALBUM,
    PLAYLIST
}

data class RecentlyPlayedEntry(
    val song: Song,
    val playedAtMs: Long,
    val type: RecentlyPlayedType = RecentlyPlayedType.TRACK,
    val collectionName: String? = null,
    val trackCount: Int = 1,
    val totalDurationMs: Long = song.duration
)

data class JumpBackInAlbum(
    val name: String,
    val artist: String,
    val artworkUri: Uri?,
    val songs: List<Song>
)

data class UserPlaylist(
    val id: String,
    val name: String,
    val songIds: List<Long>,
    val coverUri: String? = null
)

data class SongPlayStats(
    val playCount: Int,
    val lastPlayedAtMs: Long
)

/**
 * App-scoped ViewModel that owns the connection to [MusicService] via a [MediaController].
 * All screens observe this ViewModel for playback state.
 */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    // ── Music library ──────────────────────────────────────────────────────────
    private val repository = MusicRepository(application)
    private val prefs = application.getSharedPreferences("noma_playback_prefs", Context.MODE_PRIVATE)

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    @Volatile
    private var songsById: Map<Long, Song> = emptyMap()

    @Volatile
    private var songsByAlbum: Map<String, List<Song>> = emptyMap()

    private var loadSongsJob: Job? = null
    private var pendingControllerAction: ((MediaController) -> Unit)? = null

    private val _recentlyPlayed = MutableStateFlow<List<RecentlyPlayedEntry>>(emptyList())
    val recentlyPlayed: StateFlow<List<RecentlyPlayedEntry>> = _recentlyPlayed.asStateFlow()

    private val _songPlayStats = MutableStateFlow<Map<Long, SongPlayStats>>(emptyMap())
    val songPlayStats: StateFlow<Map<Long, SongPlayStats>> = _songPlayStats.asStateFlow()

    private val _jumpBackInAlbums = MutableStateFlow<List<JumpBackInAlbum>>(emptyList())
    val jumpBackInAlbums: StateFlow<List<JumpBackInAlbum>> = _jumpBackInAlbums.asStateFlow()

    private val _userPlaylists = MutableStateFlow<List<UserPlaylist>>(emptyList())
    val userPlaylists: StateFlow<List<UserPlaylist>> = _userPlaylists.asStateFlow()

    private val _favoriteSongIds = MutableStateFlow<List<Long>>(emptyList())
    val favoriteSongIds: StateFlow<List<Long>> = _favoriteSongIds.asStateFlow()

    // ── Playback state ─────────────────────────────────────────────────────────
    private val _currentSong = MutableStateFlow<Song?>(null)
    val currentSong: StateFlow<Song?> = _currentSong.asStateFlow()

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()

    private val _currentQueueIndex = MutableStateFlow(-1)
    val currentQueueIndex: StateFlow<Int> = _currentQueueIndex.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isMiniPlayerDismissed = MutableStateFlow(false)
    val isMiniPlayerDismissed: StateFlow<Boolean> = _isMiniPlayerDismissed.asStateFlow()

    private val _isShuffleEnabled = MutableStateFlow(false)
    val isShuffleEnabled: StateFlow<Boolean> = _isShuffleEnabled.asStateFlow()

    /** Media3 Player.REPEAT_MODE_OFF / REPEAT_MODE_ALL / REPEAT_MODE_ONE */
    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    /** Playback progress from 0f (start) to 1f (end). Updated every 500 ms while playing. */
    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    /** Current playback position in milliseconds. */
    private val _currentPosition = MutableStateFlow(0L)
    val currentPosition: StateFlow<Long> = _currentPosition.asStateFlow()

    /** Audio format string, e.g. "24-bit / 96 kHz". */
    private val _audioFormat = MutableStateFlow<String?>(null)
    val audioFormat: StateFlow<String?> = _audioFormat.asStateFlow()

    /** Active audio output route label, e.g. "Phone Speaker", "USB DAC", or BT device name. */
    private val _audioOutput = MutableStateFlow("Phone Speaker")
    val audioOutput: StateFlow<String> = _audioOutput.asStateFlow()

    /** Real-time 52-band frequency spectrum (0f..1f) from ExoPlayer's PCM stream. */
    val spectrumBands: StateFlow<FloatArray> = AudioSpectrumBus.bands

    // ── Parametric Equalizer state ─────────────────────────────────────────────
    private val eqInit = EqualizerState.ensureInitialized(application)
    val eqSettings: StateFlow<EqSettings> = EqualizerState.settings
    val eqUserPresets: StateFlow<List<EqPreset>> = EqualizerState.userPresets

    fun setEqEnabled(enabled: Boolean) = EqualizerState.setEnabled(enabled)
    fun setEqMode(mode: EqMode) = EqualizerState.setMode(mode)
    fun updateEqGeqBandGain(bandId: Int, gainDb: Float) = EqualizerState.updateGeqBandGain(bandId, gainDb)
    fun setEqRtaMode(mode: RtaMode) = EqualizerState.setRtaMode(mode)
    fun setEqPreamp(auto: Boolean, manualDb: Float) = EqualizerState.setPreamp(auto, manualDb)
    fun updateEqBand(bandId: Int, transform: (EqBand) -> EqBand) = EqualizerState.updateBand(bandId, transform)
    fun addEqBand(freqHz: Float, gainDb: Float = 0f, type: EqFilterType = EqFilterType.PEAK, q: Float = 1.0f): Int? =
        EqualizerState.addBand(freqHz, gainDb, type, q)
    fun removeEqBand(bandId: Int): EqBand? = EqualizerState.removeBand(bandId)
    fun restoreEqBand(band: EqBand) = EqualizerState.restoreBand(band)
    fun resetEqToFlat() = EqualizerState.resetToFlat()
    fun applyEqPreset(presetId: String) = EqualizerState.applyPreset(presetId)
    fun saveEqPreset(name: String): EqPreset? = EqualizerState.saveUserPreset(name)
    fun renameEqPreset(presetId: String, newName: String) = EqualizerState.renameUserPreset(presetId, newName)
    fun deleteEqPreset(presetId: String) = EqualizerState.deleteUserPreset(presetId)

    private val _isDockExpanded = MutableStateFlow(false)
    val isDockExpanded: StateFlow<Boolean> = _isDockExpanded.asStateFlow()

    private val _themeMode = MutableStateFlow(readThemeMode().also { applyNomaThemeMode(it) })
    val themeMode: StateFlow<NomaThemeMode> = _themeMode.asStateFlow()

    private val _appearanceSettings =
        MutableStateFlow(readAppearanceSettings().also { applyNomaAppearance(it) })
    val appearanceSettings: StateFlow<NomaAppearanceSettings> = _appearanceSettings.asStateFlow()

    private val _hasCompletedOnboarding =
        MutableStateFlow(prefs.getBoolean(KEY_ONBOARDING_COMPLETED_V1, false))
    val hasCompletedOnboarding: StateFlow<Boolean> = _hasCompletedOnboarding.asStateFlow()

    private val _profileImageUri = MutableStateFlow<Uri?>(readProfileImageUri())
    val profileImageUri: StateFlow<Uri?> = _profileImageUri.asStateFlow()

    private val _userName = MutableStateFlow(readUserName())
    val userName: StateFlow<String> = _userName.asStateFlow()

    private val _musicFolders = MutableStateFlow<List<MusicFolderFilter>>(readMusicFolders())
    val musicFolders: StateFlow<List<MusicFolderFilter>> = _musicFolders.asStateFlow()

    /** ID of the Deezer 30s discovery preview currently playing, or null if none. */
    private val _previewTrackId = MutableStateFlow<Long?>(null)
    val previewTrackId: StateFlow<Long?> = _previewTrackId.asStateFlow()
    private val _previewProgress = MutableStateFlow(0f)
    val previewProgress: StateFlow<Float> = _previewProgress.asStateFlow()
    private val _isPreviewBuffering = MutableStateFlow(false)
    val isPreviewBuffering: StateFlow<Boolean> = _isPreviewBuffering.asStateFlow()
    private var previewPlayer: ExoPlayer? = null
    private var previewProgressJob: Job? = null

    fun setDockExpanded(expanded: Boolean) {
        val target = if (_appearanceSettings.value.dockAutoMerge) expanded else false
        if (_isDockExpanded.value != target) {
            _isDockExpanded.value = target
        }
    }

    fun setThemeMode(mode: NomaThemeMode) {
        if (_themeMode.value != mode) {
            _themeMode.value = mode
            applyNomaThemeMode(mode)
            prefs.edit().putString(KEY_THEME_MODE_V1, mode.name).apply()
        }
    }

    private fun updateAppearance(transform: (NomaAppearanceSettings) -> NomaAppearanceSettings) {
        val current = _appearanceSettings.value
        val updated = transform(current)
        if (updated == current) return
        _appearanceSettings.value = updated
        applyNomaAppearance(updated)
        if (!updated.dockAutoMerge && _isDockExpanded.value) {
            _isDockExpanded.value = false
        }
        prefs.edit()
            .putBoolean(KEY_APPEARANCE_FOLLOW_SYSTEM_V1, updated.followSystemTheme)
            .putString(KEY_APPEARANCE_SYSTEM_DARK_MODE_V1, updated.systemDarkMode.name)
            .putString(KEY_APPEARANCE_NP_SCRUBBER_V1, updated.nowPlayingScrubberStyle.name)
            .putBoolean(KEY_APPEARANCE_NP_IMMERSIVE_ENABLED_V1, updated.nowPlayingImmersiveEnabled)
            .putInt(KEY_APPEARANCE_NP_IMMERSIVE_DELAY_V1, updated.nowPlayingImmersiveDelaySec)
            .putBoolean(KEY_APPEARANCE_DOCK_AUTO_MERGE_V1, updated.dockAutoMerge)
            .apply()
    }

    fun setFollowSystemTheme(enabled: Boolean) = updateAppearance { it.copy(followSystemTheme = enabled) }

    fun setSystemDarkMode(mode: NomaThemeMode) = updateAppearance {
        it.copy(systemDarkMode = NomaAppearanceSettings.normalizeSystemDarkMode(mode))
    }

    fun setNowPlayingScrubberStyle(style: NowPlayingScrubberStyle) =
        updateAppearance { it.copy(nowPlayingScrubberStyle = style) }

    fun setNowPlayingImmersiveEnabled(enabled: Boolean) =
        updateAppearance { it.copy(nowPlayingImmersiveEnabled = enabled) }

    fun setNowPlayingImmersiveDelaySec(seconds: Int) = updateAppearance {
        it.copy(nowPlayingImmersiveDelaySec = NomaAppearanceSettings.clampImmersiveDelaySec(seconds))
    }

    fun setDockAutoMerge(enabled: Boolean) = updateAppearance { it.copy(dockAutoMerge = enabled) }

    fun completeOnboarding() {
        if (!_hasCompletedOnboarding.value) {
            _hasCompletedOnboarding.value = true
            prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED_V1, true).apply()
        }
    }

    fun updateProfileImage(sourceUri: Uri, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val savedUri = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(ctx.filesDir, "profile").apply { mkdirs() }
                    dir.listFiles()?.forEach { it.delete() }
                    val outFile = File(dir, "avatar_${System.currentTimeMillis()}.jpg")
                    ctx.contentResolver.openInputStream(sourceUri)?.use { input ->
                        outFile.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@runCatching null
                    Uri.fromFile(outFile)
                }.getOrNull()
            }
            if (savedUri != null) {
                _profileImageUri.value = savedUri
                prefs.edit().putString(KEY_PROFILE_IMAGE_V1, savedUri.toString()).apply()
                onComplete(true)
            } else {
                onComplete(false)
            }
        }
    }

    fun updateUserName(name: String) {
        val clean = name.trim()
        _userName.value = clean
        prefs.edit().putString(KEY_USER_NAME_V1, clean).apply()
    }

    /** Adds a folder picked via Android's OpenDocumentTree SAF picker and reloads the library. */
    fun addMusicFolderFromTreeUri(
        treeUri: Uri,
        onComplete: (added: MusicFolderFilter?, totalTracks: Int) -> Unit = { _, _ -> }
    ) {
        val parsed = MusicFolderFilter.fromTreeUri(treeUri)
        if (parsed == null) {
            onComplete(null, _songs.value.size)
            return
        }
        val current = _musicFolders.value
        val updated = if (current.any { it.key == parsed.key }) current else current + parsed
        applyMusicFolders(updated) { count -> onComplete(parsed, count) }
    }

    fun toggleMusicFolder(folder: MusicFolderFilter, onComplete: (Int) -> Unit = {}) {
        val current = _musicFolders.value
        val updated = if (current.any { it.key == folder.key }) {
            current.filterNot { it.key == folder.key }
        } else {
            current + folder
        }
        applyMusicFolders(updated, onComplete)
    }

    fun removeMusicFolder(folder: MusicFolderFilter, onComplete: (Int) -> Unit = {}) {
        val updated = _musicFolders.value.filterNot { it.key == folder.key }
        applyMusicFolders(updated, onComplete)
    }

    fun clearMusicFolders(onComplete: (Int) -> Unit = {}) {
        applyMusicFolders(emptyList(), onComplete)
    }

    suspend fun getDetectedAudioFolders(): List<DetectedAudioFolder> {
        return repository.getDetectedAudioFolders()
    }

    private fun applyMusicFolders(folders: List<MusicFolderFilter>, onComplete: (Int) -> Unit = {}) {
        _musicFolders.value = folders
        saveMusicFolders(folders)
        loadSongsJob?.cancel()
        loadSongsJob = viewModelScope.launch {
            val loaded = repository.getSongs(folders)
            applyLoadedLibrary(loaded)
            onComplete(loaded.size)
        }
    }

    private fun saveMusicFolders(folders: List<MusicFolderFilter>) {
        val arr = JSONArray()
        folders.forEach { f ->
            val obj = JSONObject()
            obj.put("volume", f.volume)
            obj.put("relativePath", f.relativePath)
            obj.put("displayName", f.displayName)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_MUSIC_FOLDERS_V1, arr.toString()).apply()
    }

    private fun readMusicFolders(): List<MusicFolderFilter> {
        val raw = prefs.getString(KEY_MUSIC_FOLDERS_V1, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val vol = obj.optString("volume", "primary").ifBlank { "primary" }
                    val rel = MusicFolderFilter.normalizeRelativePath(obj.optString("relativePath", ""))
                    val display = obj.optString("displayName").ifBlank {
                        MusicFolderFilter.formatDisplayName(vol, rel)
                    }
                    add(MusicFolderFilter(vol, rel, display))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun readThemeMode(): NomaThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE_V1, null) ?: return NomaThemeMode.LIGHT
        return runCatching { NomaThemeMode.valueOf(raw) }.getOrDefault(NomaThemeMode.LIGHT)
    }

    private fun readAppearanceSettings(): NomaAppearanceSettings {
        return NomaAppearanceSettings(
            followSystemTheme = prefs.getBoolean(KEY_APPEARANCE_FOLLOW_SYSTEM_V1, false),
            systemDarkMode = NomaAppearanceSettings.parseSystemDarkMode(
                prefs.getString(KEY_APPEARANCE_SYSTEM_DARK_MODE_V1, null)
            ),
            nowPlayingScrubberStyle = NomaAppearanceSettings.parseScrubberStyle(
                prefs.getString(KEY_APPEARANCE_NP_SCRUBBER_V1, null)
            ),
            nowPlayingImmersiveEnabled = prefs.getBoolean(KEY_APPEARANCE_NP_IMMERSIVE_ENABLED_V1, true),
            nowPlayingImmersiveDelaySec = NomaAppearanceSettings.clampImmersiveDelaySec(
                prefs.getInt(
                    KEY_APPEARANCE_NP_IMMERSIVE_DELAY_V1,
                    NomaAppearanceSettings.DEFAULT_IMMERSIVE_DELAY_SEC
                )
            ),
            dockAutoMerge = prefs.getBoolean(KEY_APPEARANCE_DOCK_AUTO_MERGE_V1, true)
        )
    }

    private fun readProfileImageUri(): Uri? {
        val raw = prefs.getString(KEY_PROFILE_IMAGE_V1, null) ?: return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    private fun readUserName(): String {
        return prefs.getString(KEY_USER_NAME_V1, "")?.trim() ?: ""
    }

    private val audioManager = application.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshAudioOutput()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshAudioOutput()
        }
    }

    // ── MediaController ────────────────────────────────────────────────────────
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var remoteProgressJob: Job? = null
    private var activeSourceType: RecentlyPlayedType = RecentlyPlayedType.TRACK
    private var activeSourceName: String? = null

    private val isRoutingToPc: Boolean
        get() = CompanionBridge.state.value.isRoutingToPc

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isRoutingToPc) return
            _isPlaying.value = isPlaying
            if (isPlaying) startProgressTracking() else stopProgressTracking()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (isRoutingToPc) return
            updateCurrentSong(mediaItem)
            controller?.let { syncQueueFromController(it) }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (isRoutingToPc) return
            controller?.let { syncQueueFromController(it) }
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (isRoutingToPc) return
            _audioFormat.value = extractAudioFormat(tracks)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (isRoutingToPc) return
            if (playbackState == Player.STATE_ENDED) {
                _isPlaying.value = false
                stopProgressTracking()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (isRoutingToPc) return
            _isShuffleEnabled.value = shuffleModeEnabled
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            if (isRoutingToPc) return
            _repeatMode.value = repeatMode
        }
    }

    init {
        refreshAudioOutput()
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, null)
        connectToService()
        CompanionBridge.onLibraryMutated = { loadSongs() }
        AcquisitionManager.onLibraryChanged = { loadSongs() }
        CompanionBridge.onRequestRouteToPc = { enable -> setRouteToPc(enable) }
        CompanionBridge.remoteBus.onDesktopStateReported = { report ->
            viewModelScope.launch {
                applyRemoteDesktopState(report)
            }
        }
        viewModelScope.launch {
            combine(_songs, _userPlaylists, _favoriteSongIds, _musicFolders) { songs, playlists, favs, folders ->
                CompanionBridge.updateLibrary(songs, playlists, favs, folders.size)
            }.collect {}
        }
    }

    // ── Connection ─────────────────────────────────────────────────────────────
    private fun connectToService() {
        val ctx = getApplication<Application>()
        val token = SessionToken(ctx, ComponentName(ctx, MusicService::class.java))
        val future = MediaController.Builder(ctx, token).buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                val ctrl = future.get()
                controller = ctrl
                ctrl.addListener(playerListener)
                syncFromController(ctrl)
                pendingControllerAction?.let { action ->
                    pendingControllerAction = null
                    action(ctrl)
                }
            } catch (_: Exception) {
                // Service not available yet; will retry on next user interaction.
            }
        }, ContextCompat.getMainExecutor(ctx))
    }

    // ── Library loading ────────────────────────────────────────────────────────
    /** Call once READ_MEDIA_AUDIO (or READ_EXTERNAL_STORAGE) permission is granted. */
    fun loadSongs() {
        loadSongsJob?.cancel()
        loadSongsJob = viewModelScope.launch {
            val loaded = repository.getSongs(_musicFolders.value)
            val playlists = withContext(Dispatchers.IO) { readUserPlaylists() }
            val favorites = withContext(Dispatchers.IO) { readFavoriteSongIds() }
            _userPlaylists.value = playlists
            _favoriteSongIds.value = favorites
            applyLoadedLibrary(loaded)
            controller?.let { syncFromController(it) }
        }
    }

    /** Re-queries MediaStore after writing tags to an audio file so all UI surfaces refresh immediately. */
    fun refreshLibraryAfterTagEdit(editedSongId: Long) {
        EmbeddedMetadataCache.invalidate(editedSongId)
        LyricsRepository.invalidate(editedSongId)
        loadSongsJob?.cancel()
        loadSongsJob = viewModelScope.launch {
            // Brief settle for MediaStore indexer if scan finished just now
            delay(250L)
            val loaded = repository.getSongs(_musicFolders.value)
            applyLoadedLibrary(loaded)
            val updatedCurrent = songsById[editedSongId]
            if (_currentSong.value?.id == editedSongId && updatedCurrent != null) {
                _currentSong.value = updatedCurrent
            }
        }
    }

    private suspend fun applyLoadedLibrary(loaded: List<Song>) {
        val (idMap, albumMap) = withContext(Dispatchers.Default) {
            val byId = HashMap<Long, Song>(loaded.size)
            val byAlbum = HashMap<String, MutableList<Song>>()
            for (s in loaded) {
                byId[s.id] = s
                if (s.album.isNotBlank()) {
                    byAlbum.getOrPut(s.album) { mutableListOf() }.add(s)
                }
            }
            val orderedByAlbum = byAlbum.mapValues { (_, list) -> list.sortedByAlbumTrackOrder() }
            byId to orderedByAlbum
        }
        songsById = idMap
        songsByAlbum = albumMap
        _songs.value = loaded
        refreshRecentlyPlayed(loaded)
    }

    // ── Playback controls ──────────────────────────────────────────────────────
    /** Play a single song immediately, replacing the current queue. */
    fun play(song: Song) {
        stopPreview()
        _isMiniPlayerDismissed.value = false
        if (isRoutingToPc) {
            activeSourceType = RecentlyPlayedType.TRACK
            activeSourceName = null
            _queue.value = listOf(song)
            _currentQueueIndex.value = 0
            _currentSong.value = song
            _currentPosition.value = 0L
            _progress.value = 0f
            _isPlaying.value = true
            startRemoteProgressInterpolation()
            recordRecentlyPlayed(song, RecentlyPlayedType.TRACK, null)
            CompanionBridge.remoteBus.enqueue(
                action = "handoff_queue",
                songIds = listOf(song.id),
                startIndex = 0,
                positionMs = 0L,
                shuffle = _isShuffleEnabled.value,
                repeatMode = repeatModeToWire(_repeatMode.value)
            )
            return
        }
        val ctrl = controller
        if (ctrl == null) {
            pendingControllerAction = { play(song) }
            return
        }
        activeSourceType = RecentlyPlayedType.TRACK
        activeSourceName = null
        ctrl.setMediaItem(song.toMediaItem())
        ctrl.prepare()
        ctrl.play()
        _currentSong.value = song
        recordRecentlyPlayed(song, RecentlyPlayedType.TRACK, null)
    }

    /** Replace the entire queue and start playing from [startIndex]. */
    fun playQueue(
        songs: List<Song>,
        startIndex: Int = 0,
        sourceType: RecentlyPlayedType = RecentlyPlayedType.TRACK,
        sourceName: String? = null,
        enableShuffle: Boolean? = null
    ) {
        stopPreview()
        if (songs.isEmpty()) return
        _isMiniPlayerDismissed.value = false
        if (isRoutingToPc) {
            activeSourceType = sourceType
            activeSourceName = sourceName
            val resolvedStart = if (enableShuffle == true) {
                songs.indices.random()
            } else {
                startIndex.coerceIn(0, songs.lastIndex)
            }
            if (enableShuffle != null) {
                _isShuffleEnabled.value = enableShuffle
            }
            val targetSong = songs.getOrNull(resolvedStart)
            _queue.value = songs
            _currentQueueIndex.value = resolvedStart
            _currentSong.value = targetSong
            _currentPosition.value = 0L
            _progress.value = 0f
            _isPlaying.value = true
            startRemoteProgressInterpolation()
            if (targetSong != null) {
                recordRecentlyPlayed(targetSong, sourceType, sourceName)
            }
            CompanionBridge.remoteBus.enqueue(
                action = "handoff_queue",
                songIds = songs.map { it.id },
                startIndex = resolvedStart,
                positionMs = 0L,
                shuffle = _isShuffleEnabled.value,
                repeatMode = repeatModeToWire(_repeatMode.value)
            )
            return
        }
        val ctrl = controller
        if (ctrl == null) {
            pendingControllerAction = { playQueue(songs, startIndex, sourceType, sourceName, enableShuffle) }
            return
        }
        activeSourceType = sourceType
        activeSourceName = sourceName
        val resolvedStart = if (enableShuffle == true) {
            songs.indices.random()
        } else {
            startIndex.coerceIn(0, songs.lastIndex)
        }
        if (enableShuffle != null) {
            ctrl.shuffleModeEnabled = enableShuffle
            _isShuffleEnabled.value = enableShuffle
        }
        ctrl.setMediaItems(songs.map { it.toMediaItem() }, resolvedStart, 0L)
        ctrl.prepare()
        ctrl.play()
        val targetSong = songs.getOrNull(resolvedStart)
        _currentSong.value = targetSong
        if (targetSong != null) {
            recordRecentlyPlayed(targetSong, sourceType, sourceName)
        }
        syncQueueFromController(ctrl)
    }

    // ── Queue Maker & Live Queue Operations ───────────────────────────────────
    /** Inserts [song] immediately after the currently playing track. */
    fun playNext(song: Song) {
        insertTracksNext(listOf(song))
    }

    /** Appends [song] to the end of the active queue. */
    fun addToQueue(song: Song) {
        addTracksToQueue(listOf(song))
    }

    /** Inserts [tracks] immediately after the currently playing track in order. */
    fun insertTracksNext(tracks: List<Song>) {
        if (tracks.isEmpty()) return
        val ctrl = controller ?: return
        if (ctrl.mediaItemCount == 0) {
            playQueue(tracks, 0)
            return
        }
        val insertIndex = (ctrl.currentMediaItemIndex + 1).coerceIn(0, ctrl.mediaItemCount)
        ctrl.addMediaItems(insertIndex, tracks.map { it.toMediaItem() })
        syncQueueFromController(ctrl)
    }

    /** Appends [tracks] to the end of the active queue (starts playing if queue was empty). */
    fun addTracksToQueue(tracks: List<Song>) {
        if (tracks.isEmpty()) return
        val ctrl = controller ?: return
        if (ctrl.mediaItemCount == 0) {
            playQueue(tracks, 0)
            return
        }
        ctrl.addMediaItems(tracks.map { it.toMediaItem() })
        syncQueueFromController(ctrl)
    }

    /** Jumps directly to [index] in the live queue and starts playing. */
    fun jumpToQueueIndex(index: Int) {
        stopPreview()
        if (isRoutingToPc) {
            val q = _queue.value
            if (index !in q.indices) return
            _currentQueueIndex.value = index
            _currentSong.value = q[index]
            _currentPosition.value = 0L
            _progress.value = 0f
            _isPlaying.value = true
            startRemoteProgressInterpolation()
            CompanionBridge.remoteBus.enqueue(action = "jump_index", startIndex = index)
            return
        }
        val ctrl = controller ?: return
        if (index !in 0 until ctrl.mediaItemCount) return
        ctrl.seekTo(index, 0L)
        ctrl.prepare()
        ctrl.play()
        syncQueueFromController(ctrl)
    }

    /** Moves a track in the live queue from [fromIndex] to [toIndex]. */
    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val ctrl = controller ?: return
        val count = ctrl.mediaItemCount
        if (fromIndex !in 0 until count || toIndex !in 0 until count || fromIndex == toIndex) return
        ctrl.moveMediaItem(fromIndex, toIndex)
        syncQueueFromController(ctrl)
    }

    /** Removes the track at [index] from the live queue. */
    fun removeFromQueue(index: Int) {
        val ctrl = controller ?: return
        if (index !in 0 until ctrl.mediaItemCount) return
        ctrl.removeMediaItem(index)
        syncQueueFromController(ctrl)
    }

    /** Shuffles only the upcoming tracks after the currently playing song. */
    fun shuffleUpNext() {
        val ctrl = controller ?: return
        val cur = ctrl.currentMediaItemIndex
        val count = ctrl.mediaItemCount
        val start = (cur + 1).coerceAtLeast(0)
        if (start >= count - 1) return

        val upcomingItems = (start until count).map { ctrl.getMediaItemAt(it) }.shuffled()
        ctrl.removeMediaItems(start, count)
        ctrl.addMediaItems(start, upcomingItems)
        syncQueueFromController(ctrl)
    }

    /** Removes all tracks queued after the currently playing song. */
    fun clearUpNext() {
        val ctrl = controller ?: return
        val cur = ctrl.currentMediaItemIndex
        val count = ctrl.mediaItemCount
        val start = (cur + 1).coerceAtLeast(0)
        if (start < count) {
            ctrl.removeMediaItems(start, count)
            syncQueueFromController(ctrl)
        }
    }

    /** Saves the current active queue as a permanent user playlist. */
    fun saveQueueAsPlaylist(name: String): UserPlaylist? {
        val ids = _queue.value.map { it.id }.distinct()
        if (ids.isEmpty()) return null
        return createPlaylist(name, ids)
    }

    private fun syncQueueFromController(ctrl: MediaController) {
        val songMap = songsById
        val count = ctrl.mediaItemCount
        val resolved = ArrayList<Song>(count)
        for (i in 0 until count) {
            val item = ctrl.getMediaItemAt(i)
            val id = item.mediaId.toLongOrNull()
            val matched = if (id != null) songMap[id] else null
            if (matched != null) {
                resolved.add(matched)
            } else {
                // Fallback if a track in queue is outside the current folder filter
                val meta = item.mediaMetadata
                val fallbackUri = item.localConfiguration?.uri ?: Uri.EMPTY
                resolved.add(
                    Song(
                        id = id ?: -(i.toLong() + 1L),
                        title = meta.title?.toString() ?: "Unknown Title",
                        artist = meta.artist?.toString() ?: "Unknown Artist",
                        album = meta.albumTitle?.toString() ?: "Unknown Album",
                        duration = 0L,
                        uri = fallbackUri,
                        albumArtUri = meta.artworkUri,
                        codec = null,
                        bitrate = null
                    )
                )
            }
        }
        _queue.value = resolved
        _currentQueueIndex.value = if (count > 0) ctrl.currentMediaItemIndex.coerceIn(0, count - 1) else -1
    }

    fun togglePlayPause() {
        stopPreview()
        if (isRoutingToPc) {
            val nextPlaying = !_isPlaying.value
            _isPlaying.value = nextPlaying
            if (nextPlaying) {
                _isMiniPlayerDismissed.value = false
                startRemoteProgressInterpolation()
                CompanionBridge.remoteBus.enqueue(action = "play")
            } else {
                stopRemoteProgressInterpolation()
                CompanionBridge.remoteBus.enqueue(action = "pause")
            }
            return
        }
        val ctrl = controller
        if (ctrl == null) {
            pendingControllerAction = { togglePlayPause() }
            return
        }
        if (ctrl.mediaItemCount == 0) {
            prepareDefaultQueueIfEmpty(ctrl)
        }
        if (ctrl.isPlaying) {
            ctrl.pause()
        } else {
            _isMiniPlayerDismissed.value = false
            ctrl.play()
        }
    }

    fun dismissMiniPlayer() {
        _isMiniPlayerDismissed.value = true
        if (isRoutingToPc) {
            _isPlaying.value = false
            stopRemoteProgressInterpolation()
            CompanionBridge.remoteBus.enqueue(action = "pause")
            return
        }
        val ctrl = controller ?: return
        if (ctrl.isPlaying) {
            ctrl.pause()
        }
    }

    fun skipNext() {
        if (isRoutingToPc) {
            val q = _queue.value
            if (q.isNotEmpty()) {
                val nextIdx = (_currentQueueIndex.value + 1).let {
                    if (it in q.indices) it else if (_repeatMode.value != Player.REPEAT_MODE_OFF) 0 else -1
                }
                if (nextIdx in q.indices) {
                    _currentQueueIndex.value = nextIdx
                    _currentSong.value = q[nextIdx]
                    _currentPosition.value = 0L
                    _progress.value = 0f
                }
            }
            CompanionBridge.remoteBus.enqueue(action = "next")
            return
        }
        val ctrl = controller ?: return
        if (ctrl.mediaItemCount == 0) {
            prepareDefaultQueueIfEmpty(ctrl)
        }
        ctrl.seekToNextMediaItem()
    }

    fun skipPrevious() {
        if (isRoutingToPc) {
            if (_currentPosition.value > 3_500L) {
                _currentPosition.value = 0L
                _progress.value = 0f
            } else {
                val q = _queue.value
                val prevIdx = (_currentQueueIndex.value - 1).coerceAtLeast(0)
                if (prevIdx in q.indices) {
                    _currentQueueIndex.value = prevIdx
                    _currentSong.value = q[prevIdx]
                    _currentPosition.value = 0L
                    _progress.value = 0f
                }
            }
            CompanionBridge.remoteBus.enqueue(action = "prev")
            return
        }
        val ctrl = controller ?: return
        if (ctrl.mediaItemCount == 0) {
            prepareDefaultQueueIfEmpty(ctrl)
        }
        ctrl.seekToPreviousMediaItem()
    }

    fun toggleShuffle() {
        if (isRoutingToPc) {
            val next = !_isShuffleEnabled.value
            _isShuffleEnabled.value = next
            CompanionBridge.remoteBus.enqueue(action = "set_shuffle", shuffle = next)
            return
        }
        val ctrl = controller ?: return
        val next = !ctrl.shuffleModeEnabled
        ctrl.shuffleModeEnabled = next
        _isShuffleEnabled.value = next
    }

    fun cycleRepeatMode() {
        if (isRoutingToPc) {
            val next = when (_repeatMode.value) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            _repeatMode.value = next
            CompanionBridge.remoteBus.enqueue(
                action = "set_repeat",
                repeatMode = repeatModeToWire(next)
            )
            return
        }
        val ctrl = controller ?: return
        val next = when (ctrl.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        ctrl.repeatMode = next
        _repeatMode.value = next
    }

    /** Seek to [fraction] (0f–1f) of the total track duration. */
    fun seekTo(fraction: Float) {
        if (isRoutingToPc) {
            val duration = _currentSong.value?.duration ?: 0L
            if (duration > 0L) {
                val clamped = fraction.coerceIn(0f, 1f)
                val targetMs = (clamped * duration).toLong()
                _currentPosition.value = targetMs
                _progress.value = clamped
                CompanionBridge.remoteBus.enqueue(action = "seek", positionMs = targetMs)
            }
            return
        }
        val ctrl = controller ?: return
        val duration = ctrl.duration
        if (duration > 0 && duration != C.TIME_UNSET) {
            val clamped = fraction.coerceIn(0f, 1f)
            val targetMs = (clamped * duration).toLong()
            _currentPosition.value = targetMs
            _progress.value = clamped
            ctrl.seekTo(targetMs)
        }
    }

    /** Seek directly to an absolute timestamp in milliseconds (used by synced lyrics). */
    fun seekToMs(positionMs: Long) {
        if (isRoutingToPc) {
            val duration = _currentSong.value?.duration ?: 0L
            val clampedMs = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
            _currentPosition.value = clampedMs
            if (duration > 0L) {
                _progress.value = (clampedMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            }
            CompanionBridge.remoteBus.enqueue(action = "seek", positionMs = clampedMs)
            return
        }
        val ctrl = controller ?: return
        val duration = ctrl.duration
        val clampedMs = if (duration > 0 && duration != C.TIME_UNSET) {
            positionMs.coerceIn(0L, duration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        _currentPosition.value = clampedMs
        if (duration > 0 && duration != C.TIME_UNSET) {
            _progress.value = (clampedMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        }
        ctrl.seekTo(clampedMs)
    }

    // ── Spotify Connect–style PC Audio Output Handoff & Remote Sync ───────────

    fun setRouteToPc(enable: Boolean) {
        if (enable) {
            val st = CompanionBridge.state.value
            if (!st.isRunning || st.connectedClients.isEmpty()) return

            stopPreview()
            val ctrl = controller
            if (ctrl != null && ctrl.mediaItemCount == 0) {
                prepareDefaultQueueIfEmpty(ctrl)
                syncQueueFromController(ctrl)
            }

            val posMs = (ctrl?.currentPosition?.takeIf { it >= 0L } ?: _currentPosition.value).coerceAtLeast(0L)
            ctrl?.pause()
            stopProgressTracking()

            val queueSongs = _queue.value.ifEmpty {
                listOfNotNull(_currentSong.value ?: _songs.value.firstOrNull())
            }
            val startIdx = _currentQueueIndex.value.takeIf { it in queueSongs.indices } ?: 0
            val activeSong = queueSongs.getOrNull(startIdx)

            CompanionBridge.setRoutingToPc(true)
            val pcName = st.connectedClients.first().name
            _audioOutput.value = "PC · $pcName"
            _queue.value = queueSongs
            _currentQueueIndex.value = startIdx
            _currentSong.value = activeSong
            _currentPosition.value = posMs
            val dur = activeSong?.duration ?: 0L
            if (dur > 0L) {
                _progress.value = (posMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            }
            _isMiniPlayerDismissed.value = false
            _isPlaying.value = true
            startRemoteProgressInterpolation()

            if (queueSongs.isNotEmpty()) {
                CompanionBridge.remoteBus.enqueue(
                    action = "handoff_queue",
                    songIds = queueSongs.map { it.id },
                    startIndex = startIdx,
                    positionMs = posMs,
                    shuffle = _isShuffleEnabled.value,
                    repeatMode = repeatModeToWire(_repeatMode.value)
                )
            }
        } else {
            if (!CompanionBridge.state.value.isRoutingToPc) return
            val wasPlaying = _isPlaying.value
            val posMs = _currentPosition.value.coerceAtLeast(0L)
            val queueSongs = _queue.value
            val idx = _currentQueueIndex.value.coerceAtLeast(0)

            stopRemoteProgressInterpolation()
            CompanionBridge.setRoutingToPc(false)
            CompanionBridge.remoteBus.enqueue(action = "stop_remote")
            refreshAudioOutput()

            val ctrl = controller
            if (ctrl != null && queueSongs.isNotEmpty()) {
                val safeIdx = idx.coerceIn(0, queueSongs.lastIndex)
                ctrl.setMediaItems(queueSongs.map { it.toMediaItem() }, safeIdx, posMs)
                ctrl.prepare()
                if (wasPlaying) {
                    ctrl.play()
                    startProgressTracking()
                } else {
                    ctrl.pause()
                }
                _isPlaying.value = wasPlaying
            } else {
                _isPlaying.value = false
            }
        }
    }

    private fun startRemoteProgressInterpolation() {
        remoteProgressJob?.cancel()
        remoteProgressJob = viewModelScope.launch {
            while (isRoutingToPc && _isPlaying.value) {
                delay(100L)
                if (!isRoutingToPc || !_isPlaying.value) break
                val dur = _currentSong.value?.duration ?: 0L
                if (dur > 0L) {
                    val next = (_currentPosition.value + 100L).coerceAtMost(dur)
                    _currentPosition.value = next
                    _progress.value = (next.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                }
            }
        }
    }

    private fun stopRemoteProgressInterpolation() {
        remoteProgressJob?.cancel()
        remoteProgressJob = null
    }

    private fun applyRemoteDesktopState(report: RemotePlaybackReport) {
        if (!isRoutingToPc || !report.active) return

        report.currentSongId?.let { songId ->
            val matched = songsById[songId]
            if (matched != null && _currentSong.value?.id != songId) {
                _currentSong.value = matched
                val qIdx = _queue.value.indexOfFirst { it.id == songId }
                if (qIdx >= 0) {
                    _currentQueueIndex.value = qIdx
                }
            }
        }

        val wasPlaying = _isPlaying.value
        _isPlaying.value = report.isPlaying
        if (report.isPlaying && !wasPlaying) {
            startRemoteProgressInterpolation()
        } else if (!report.isPlaying && wasPlaying) {
            stopRemoteProgressInterpolation()
        }

        val dur = report.durationMs.takeIf { it > 0L } ?: _currentSong.value?.duration ?: 0L
        val clampedPos = if (dur > 0L) report.positionMs.coerceIn(0L, dur) else report.positionMs.coerceAtLeast(0L)
        _currentPosition.value = clampedPos
        if (dur > 0L) {
            _progress.value = (clampedPos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        }

        _isShuffleEnabled.value = report.shuffle
        _repeatMode.value = wireToRepeatMode(report.repeatMode)
    }

    private fun repeatModeToWire(mode: Int): String = when (mode) {
        Player.REPEAT_MODE_ALL -> "all"
        Player.REPEAT_MODE_ONE -> "one"
        else -> "off"
    }

    private fun wireToRepeatMode(raw: String): Int = when (raw.lowercase()) {
        "all" -> Player.REPEAT_MODE_ALL
        "one" -> Player.REPEAT_MODE_ONE
        else -> Player.REPEAT_MODE_OFF
    }

    // ── Progress tracking ──────────────────────────────────────────────────────
    private fun startProgressTracking() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (true) {
                if (_currentPosition.subscriptionCount.value == 0 && _progress.subscriptionCount.value == 0) {
                    combine(_currentPosition.subscriptionCount, _progress.subscriptionCount) { posSubs, progSubs ->
                        posSubs > 0 || progSubs > 0
                    }.first { it }
                }
                val ctrl = controller
                val duration = ctrl?.duration ?: C.TIME_UNSET
                if (ctrl != null && duration > 0 && duration != C.TIME_UNSET) {
                    val pos = ctrl.currentPosition
                    _currentPosition.value = pos
                    _progress.value = pos.toFloat() / duration.toFloat()
                }
                delay(100L)
            }
        }
    }

    private fun stopProgressTracking() {
        progressJob?.cancel()
        progressJob = null
    }

    // ── Helpers ────────────────────────────────────────────────────────────────
    private fun syncFromController(ctrl: MediaController) {
        val playing = ctrl.isPlaying
        _isPlaying.value = playing
        if (playing) startProgressTracking() else stopProgressTracking()

        val duration = ctrl.duration
        if (duration > 0 && duration != C.TIME_UNSET) {
            val pos = ctrl.currentPosition
            _currentPosition.value = pos
            _progress.value = (pos.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        }

        _audioFormat.value = extractAudioFormat(ctrl.currentTracks)
        _isShuffleEnabled.value = ctrl.shuffleModeEnabled
        _repeatMode.value = ctrl.repeatMode

        val item = ctrl.currentMediaItem
        if (item != null) {
            val id = item.mediaId.toLongOrNull()
            if (id != null) {
                _currentSong.value = songsById[id]
            }
        } else if (ctrl.mediaItemCount == 0 && _songs.value.isNotEmpty()) {
            prepareDefaultQueueIfEmpty(ctrl)
        }
        syncQueueFromController(ctrl)
    }

    private fun prepareDefaultQueueIfEmpty(ctrl: MediaController) {
        val allSongs = _songs.value
        if (allSongs.isEmpty() || ctrl.mediaItemCount > 0) return
        val lastSong = _recentlyPlayed.value.firstOrNull()?.song ?: allSongs.first()
        val startIndex = allSongs.indexOfFirst { it.id == lastSong.id }.coerceAtLeast(0)
        ctrl.setMediaItems(allSongs.map { it.toMediaItem() }, startIndex, 0L)
        ctrl.prepare()
        _currentSong.value = allSongs[startIndex]
    }

    private fun refreshAudioOutput() {
        if (isRoutingToPc) {
            val pcName = CompanionBridge.state.value.connectedClients.firstOrNull()?.name ?: "Desktop"
            _audioOutput.value = "PC · $pcName"
            return
        }
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val bt = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (android.os.Build.VERSION.SDK_INT >= 31 &&
                    (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }
        val usb = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
        }
        val wired = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }
        _audioOutput.value = when {
            bt != null -> bt.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth"
            usb != null -> usb.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB DAC"
            wired != null -> "Wired Headphones"
            else -> "Phone Speaker"
        }
    }

    private fun extractAudioFormat(tracks: Tracks): String? {
        for (group in tracks.groups) {
            if (group.type == C.TRACK_TYPE_AUDIO && group.isSelected) {
                val format = group.getTrackFormat(0)
                val sampleRate = format.sampleRate
                val pcmEncoding = format.pcmEncoding
                val bitDepth = when (pcmEncoding) {
                    C.ENCODING_PCM_24BIT -> "24-bit"
                    C.ENCODING_PCM_32BIT -> "32-bit"
                    C.ENCODING_PCM_FLOAT -> "32-bit Float"
                    C.ENCODING_PCM_16BIT -> "16-bit"
                    else -> null
                }
                val khzStr = if (sampleRate > 0) {
                    if (sampleRate % 1000 == 0) "${sampleRate / 1000} kHz" else "%.1f kHz".format(sampleRate / 1000f)
                } else null

                return when {
                    bitDepth != null && khzStr != null -> "$bitDepth / $khzStr"
                    khzStr != null -> khzStr
                    bitDepth != null -> bitDepth
                    else -> null
                }
            }
        }
        return null
    }

    private fun updateCurrentSong(mediaItem: MediaItem?) {
        if (mediaItem == null) { _currentSong.value = null; return }
        val id = mediaItem.mediaId.toLongOrNull() ?: return
        val matched = songsById[id]
        _currentSong.value = matched
        if (matched != null) {
            // Keep the active album/playlist entry at the top while playing through its tracks
            if (activeSourceType != RecentlyPlayedType.TRACK && activeSourceName != null) {
                recordRecentlyPlayed(matched, activeSourceType, activeSourceName)
            } else {
                recordRecentlyPlayed(matched, RecentlyPlayedType.TRACK, null)
            }
        }
    }

    private data class SavedHistoryRecord(
        val type: RecentlyPlayedType,
        val songId: Long,
        val playedAtMs: Long,
        val collectionName: String?
    )

    private val statsLock = Any()
    private var cachedSongStats: MutableMap<Long, SongPlayStats>? = null
    private val historyLock = Any()
    private var cachedHistory: MutableList<SavedHistoryRecord>? = null

    private fun recordPlayStat(songId: Long, nowMs: Long) {
        val serialized = synchronized(statsLock) {
            val stats = ensureSongStatsLoadedLocked()
            val prev = stats[songId]
            stats[songId] = SongPlayStats(
                playCount = (prev?.playCount ?: 0) + 1,
                lastPlayedAtMs = nowMs
            )
            stats.entries.joinToString("\n") { (id, s) ->
                "$id|${s.playCount}|${s.lastPlayedAtMs}"
            }
        }
        prefs.edit().putString(KEY_SONG_STATS_V1, serialized).apply()
    }

    private fun loadSongStats(): Map<Long, SongPlayStats> = synchronized(statsLock) {
        ensureSongStatsLoadedLocked().toMap()
    }

    private fun ensureSongStatsLoadedLocked(): MutableMap<Long, SongPlayStats> {
        cachedSongStats?.let { return it }
        val map = HashMap<Long, SongPlayStats>()
        val raw = prefs.getString(KEY_SONG_STATS_V1, null)
        if (!raw.isNullOrBlank()) {
            for (line in raw.lines()) {
                val parts = line.split("|")
                val id = parts.getOrNull(0)?.toLongOrNull() ?: continue
                val count = parts.getOrNull(1)?.toIntOrNull() ?: continue
                val ts = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                map[id] = SongPlayStats(count, ts)
            }
        }
        cachedSongStats = map
        return map
    }

    private fun computeJumpBackInAlbums(
        allSongs: List<Song>,
        recentEntries: List<RecentlyPlayedEntry>,
        stats: Map<Long, SongPlayStats>
    ): List<JumpBackInAlbum> {
        if (allSongs.isEmpty()) return emptyList()

        // Exclude any album touched in the top 4 Recently Played items (track or album)
        val recentAlbums = recentEntries.take(4).mapNotNullTo(HashSet()) { entry ->
            entry.collectionName?.takeIf { it.isNotBlank() } ?: entry.song.album.takeIf { it.isNotBlank() }
        }

        val albumsMap = songsByAlbum.ifEmpty {
            allSongs
                .filter { it.album.isNotBlank() }
                .groupBy { it.album }
                .mapValues { (_, list) -> list.sortedByAlbumTrackOrder() }
        }

        return albumsMap.entries
            .asSequence()
            .filter { (albumName, albumSongs) -> albumName !in recentAlbums && albumSongs.size > 3 }
            .map { (albumName, albumSongs) ->
                val lastTouchedMs = albumSongs.maxOfOrNull { stats[it.id]?.lastPlayedAtMs ?: 0L } ?: 0L
                val totalPlays = albumSongs.sumOf { stats[it.id]?.playCount ?: 0 }
                Triple(
                    JumpBackInAlbum(
                        name = albumName,
                        artist = resolveAlbumArtistName(albumSongs),
                        artworkUri = albumSongs.firstNotNullOfOrNull { it.albumArtUri },
                        songs = albumSongs
                    ),
                    lastTouchedMs,
                    totalPlays
                )
            }
            .sortedWith(
                compareBy<Triple<JumpBackInAlbum, Long, Int>>(
                    { it.second }, // oldest/untouched first (0L = never touched)
                    { it.third }   // fewest total plays first
                )
            )
            .take(8)
            .map { it.first }
            .toList()
    }

    private fun recordRecentlyPlayed(
        song: Song,
        type: RecentlyPlayedType,
        collectionName: String?
    ) {
        val now = System.currentTimeMillis()
        recordPlayStat(song.id, now)
        val cleanName = collectionName?.replace("|", " ")?.replace("\n", " ")?.takeIf { it.isNotBlank() }
        val (snapshot, serialized) = synchronized(historyLock) {
            val saved = ensureHistoryLoadedLocked()
            saved.removeAll { existing ->
                when (type) {
                    RecentlyPlayedType.TRACK -> existing.type == RecentlyPlayedType.TRACK && existing.songId == song.id
                    RecentlyPlayedType.ALBUM, RecentlyPlayedType.PLAYLIST ->
                        existing.type == type && existing.collectionName == cleanName
                }
            }
            saved.add(0, SavedHistoryRecord(type, song.id, now, cleanName))
            while (saved.size > 30) {
                saved.removeAt(saved.lastIndex)
            }
            val copy = saved.toList()
            val text = copy.joinToString("\n") { rec ->
                "${rec.type.name}|${rec.songId}|${rec.playedAtMs}|${rec.collectionName.orEmpty()}"
            }
            copy to text
        }
        prefs.edit().putString(KEY_RECENTLY_PLAYED_V2, serialized).apply()
        val allSongs = _songs.value
        val stats = loadSongStats()
        val resolved = resolveRecentlyPlayedList(allSongs, snapshot)
        _songPlayStats.value = stats
        _recentlyPlayed.value = resolved
        _jumpBackInAlbums.value = computeJumpBackInAlbums(allSongs, resolved, stats)
    }

    private suspend fun refreshRecentlyPlayed(allSongs: List<Song>) {
        val (resolved, albums, stats) = withContext(Dispatchers.Default) {
            val history = loadSavedHistory()
            val loadedStats = loadSongStats()
            val resolvedList = resolveRecentlyPlayedList(allSongs, history)
            val jumpBackIn = computeJumpBackInAlbums(allSongs, resolvedList, loadedStats)
            Triple(resolvedList, jumpBackIn, loadedStats)
        }
        _songPlayStats.value = stats
        _recentlyPlayed.value = resolved
        _jumpBackInAlbums.value = albums
    }

    private fun refreshRecentlyPlayedSync(allSongs: List<Song>) {
        val history = loadSavedHistory()
        val stats = loadSongStats()
        val resolvedList = resolveRecentlyPlayedList(allSongs, history)
        _songPlayStats.value = stats
        _recentlyPlayed.value = resolvedList
        _jumpBackInAlbums.value = computeJumpBackInAlbums(allSongs, resolvedList, stats)
    }

    private fun resolveRecentlyPlayedList(
        allSongs: List<Song>,
        records: List<SavedHistoryRecord>
    ): List<RecentlyPlayedEntry> {
        val songMap = songsById.ifEmpty { allSongs.associateBy { it.id } }
        val albumMap = songsByAlbum
        return records.mapNotNull { rec ->
            val song = songMap[rec.songId] ?: return@mapNotNull null
            if (rec.type == RecentlyPlayedType.ALBUM && !rec.collectionName.isNullOrBlank()) {
                val albumSongs = albumMap[rec.collectionName]
                    ?: allSongs.filter { it.album == rec.collectionName }.sortedByAlbumTrackOrder()
                RecentlyPlayedEntry(
                    song = albumSongs.firstOrNull() ?: song,
                    playedAtMs = rec.playedAtMs,
                    type = RecentlyPlayedType.ALBUM,
                    collectionName = rec.collectionName,
                    trackCount = albumSongs.size.coerceAtLeast(1),
                    totalDurationMs = albumSongs.sumOf { it.duration }.takeIf { it > 0L } ?: song.duration
                )
            } else if (rec.type == RecentlyPlayedType.PLAYLIST && !rec.collectionName.isNullOrBlank()) {
                val userPl = _userPlaylists.value.firstOrNull { it.name == rec.collectionName }
                val playlistSongs = when {
                    userPl != null -> userPl.songIds.mapNotNull { songMap[it] }
                    rec.collectionName == "Lossless Hi-Fi" -> allSongs.filter { it.codec in setOf("FLAC", "WAV", "ALAC", "DSD") }
                    rec.collectionName == "All Tracks" -> allSongs
                    rec.collectionName == "Evening Rotation" -> allSongs.take(12)
                    else -> emptyList()
                }
                val coverSong = (playlistSongs.firstOrNull() ?: song).let { base ->
                    val customCover = userPl?.coverUri?.let { Uri.parse(it) }
                    if (customCover != null) base.copy(albumArtUri = customCover) else base
                }
                RecentlyPlayedEntry(
                    song = coverSong,
                    playedAtMs = rec.playedAtMs,
                    type = RecentlyPlayedType.PLAYLIST,
                    collectionName = rec.collectionName,
                    trackCount = playlistSongs.size.coerceAtLeast(1),
                    totalDurationMs = playlistSongs.sumOf { it.duration }.takeIf { it > 0L } ?: song.duration
                )
            } else {
                RecentlyPlayedEntry(
                    song = song,
                    playedAtMs = rec.playedAtMs,
                    type = rec.type,
                    collectionName = rec.collectionName
                )
            }
        }
    }

    private fun loadSavedHistory(): List<SavedHistoryRecord> = synchronized(historyLock) {
        ensureHistoryLoadedLocked().toList()
    }

    private fun ensureHistoryLoadedLocked(): MutableList<SavedHistoryRecord> {
        cachedHistory?.let { return it }
        val loaded = parseSavedHistoryFromPrefs().toMutableList()
        cachedHistory = loaded
        return loaded
    }

    private fun parseSavedHistoryFromPrefs(): List<SavedHistoryRecord> {
        val rawV2 = prefs.getString(KEY_RECENTLY_PLAYED_V2, null)
        if (!rawV2.isNullOrBlank()) {
            return rawV2.lines().mapNotNull { line ->
                val parts = line.split("|", limit = 4)
                val type = runCatching { RecentlyPlayedType.valueOf(parts.getOrNull(0).orEmpty()) }
                    .getOrDefault(RecentlyPlayedType.TRACK)
                val id = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                val ts = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                val name = parts.getOrNull(3)?.takeIf { it.isNotBlank() }
                SavedHistoryRecord(type, id, ts, name)
            }
        }
        // Fallback to v1 track-only history
        val rawV1 = prefs.getString(KEY_RECENTLY_PLAYED, null) ?: return emptyList()
        if (rawV1.isBlank()) return emptyList()
        return rawV1.split(",").mapNotNull { token ->
            val parts = token.split(":")
            val id = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val ts = parts.getOrNull(1)?.toLongOrNull() ?: 0L
            SavedHistoryRecord(RecentlyPlayedType.TRACK, id, ts, null)
        }
    }

    // ── User Playlists & M3U8 Import ──────────────────────────────────────────
    fun createPlaylist(name: String, songIds: List<Long>): UserPlaylist {
        val cleanName = name.trim().ifEmpty { "Untitled Playlist" }
        val playlist = UserPlaylist(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            songIds = songIds.distinct()
        )
        val updated = listOf(playlist) + _userPlaylists.value
        _userPlaylists.value = updated
        saveUserPlaylists(updated)
        return playlist
    }

    fun deletePlaylist(id: String) {
        val updated = _userPlaylists.value.filterNot { it.id == id }
        _userPlaylists.value = updated
        saveUserPlaylists(updated)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val dir = File(getApplication<Application>().filesDir, "playlist_covers")
                dir.listFiles()?.filter { it.name.startsWith("cover_${id}_") }?.forEach { it.delete() }
            }
        }
    }

    fun renamePlaylist(id: String, newName: String) {
        val cleanName = newName.trim().ifEmpty { return }
        val updated = _userPlaylists.value.map { pl ->
            if (pl.id == id) pl.copy(name = cleanName) else pl
        }
        _userPlaylists.value = updated
        saveUserPlaylists(updated)
    }

    fun updatePlaylistSongs(id: String, songIds: List<Long>) {
        val updated = _userPlaylists.value.map { pl ->
            if (pl.id == id) pl.copy(songIds = songIds.distinct()) else pl
        }
        _userPlaylists.value = updated
        saveUserPlaylists(updated)
        refreshRecentlyPlayedSync(_songs.value)
    }

    fun updatePlaylistCover(id: String, sourceUri: Uri, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val savedUriString = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(ctx.filesDir, "playlist_covers").apply { mkdirs() }
                    // Remove any old cover files for this playlist
                    dir.listFiles()?.filter { it.name.startsWith("cover_${id}_") }?.forEach { it.delete() }
                    val outFile = File(dir, "cover_${id}_${System.currentTimeMillis()}.jpg")
                    ctx.contentResolver.openInputStream(sourceUri)?.use { input ->
                        outFile.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@runCatching null
                    Uri.fromFile(outFile).toString()
                }.getOrNull()
            }
            if (savedUriString != null) {
                val updated = _userPlaylists.value.map { pl ->
                    if (pl.id == id) pl.copy(coverUri = savedUriString) else pl
                }
                _userPlaylists.value = updated
                saveUserPlaylists(updated)
                onComplete(true)
            } else {
                onComplete(false)
            }
        }
    }

    fun updatePlaylistCoverBitmap(id: String, bitmap: Bitmap, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val savedUriString = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(ctx.filesDir, "playlist_covers").apply { mkdirs() }
                    dir.listFiles()?.filter { it.name.startsWith("cover_${id}_") }?.forEach { it.delete() }
                    val outFile = File(dir, "cover_${id}_${System.currentTimeMillis()}.jpg")
                    outFile.outputStream().use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    }
                    Uri.fromFile(outFile).toString()
                }.getOrNull()
            }
            if (savedUriString != null) {
                val updated = _userPlaylists.value.map { pl ->
                    if (pl.id == id) pl.copy(coverUri = savedUriString) else pl
                }
                _userPlaylists.value = updated
                saveUserPlaylists(updated)
                onComplete(true)
            } else {
                onComplete(false)
            }
        }
    }

    fun exportM3u8Playlist(uri: Uri, songs: List<Song>, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val success = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = ctx.contentResolver
                    val content = buildString {
                        appendLine("#EXTM3U")
                        songs.forEach { song ->
                            val durationSec = (song.duration / 1000L).coerceAtLeast(0L)
                            appendLine("#EXTINF:$durationSec,${song.artist} - ${song.title}")
                            val path = resolveSongExportPath(ctx, song)
                            appendLine(path)
                        }
                    }
                    resolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                        writer.write(content)
                    } ?: return@runCatching false
                    true
                }.getOrDefault(false)
            }
            onComplete(success)
        }
    }

    private fun resolveSongExportPath(context: Context, song: Song): String {
        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(MediaStore.Audio.Media.RELATIVE_PATH, MediaStore.Audio.Media.DISPLAY_NAME)
        } else {
            @Suppress("DEPRECATION")
            arrayOf(MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DISPLAY_NAME)
        }
        return runCatching {
            context.contentResolver.query(song.uri, projection, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val rel = c.getString(0)?.trimEnd('/') ?: ""
                        val name = c.getString(1) ?: song.displayName ?: "${song.title}.mp3"
                        if (rel.isNotBlank()) "$rel/$name" else name
                    } else {
                        c.getString(0)?.takeIf { it.isNotBlank() }
                            ?: c.getString(1)
                            ?: song.displayName
                            ?: "${song.title}.mp3"
                    }
                } else null
            }
        }.getOrNull() ?: song.displayName ?: "${song.title}.mp3"
    }

    fun importM3u8Playlist(
        uri: Uri,
        onResult: (playlistName: String?, matchedCount: Int, totalEntries: Int) -> Unit
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val librarySongs = _songs.value
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = resolveDisplayName(ctx, uri)
                    val playlistName = fileName
                        ?.replace(Regex("\\.(m3u8|m3u)$", RegexOption.IGNORE_CASE), "")
                        ?.trim()
                        ?.ifEmpty { null }
                        ?: "Imported Playlist"

                    val lines = ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readLines()
                    } ?: emptyList()

                    val byDisplayName = librarySongs
                        .filter { !it.displayName.isNullOrBlank() }
                        .associateBy { it.displayName!!.lowercase() }
                    val byBaseName = librarySongs
                        .filter { !it.displayName.isNullOrBlank() }
                        .associateBy { it.displayName!!.substringBeforeLast('.').lowercase() }
                    val byTitle = librarySongs.associateBy { it.title.trim().lowercase() }

                    var pendingExtInf: String? = null
                    var totalEntries = 0
                    val matchedIds = LinkedHashSet<Long>()

                    for (rawLine in lines) {
                        val line = rawLine.trim().removePrefix("\uFEFF")
                        if (line.isEmpty()) continue
                        if (line.startsWith("#")) {
                            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                                pendingExtInf = line.substringAfter(',', "").trim().takeIf { it.isNotEmpty() }
                            }
                            continue
                        }

                        totalEntries++
                        val normalizedPath = line.replace('\\', '/')
                        val rawFileName = normalizedPath.substringAfterLast('/')
                        val decodedFileName = runCatching {
                            URLDecoder.decode(rawFileName, "UTF-8")
                        }.getOrDefault(rawFileName)
                        val lowerFile = decodedFileName.lowercase()
                        val lowerBase = decodedFileName.substringBeforeLast('.').lowercase()

                        var matched: Song? = byDisplayName[lowerFile]
                            ?: byBaseName[lowerBase]
                            ?: byTitle[lowerBase]

                        if (matched == null && pendingExtInf != null) {
                            val ext = pendingExtInf
                            val extTitle = ext.substringAfter(" - ", ext).trim().lowercase()
                            val extArtist = if (ext.contains(" - ")) ext.substringBefore(" - ").trim().lowercase() else null
                            matched = librarySongs.firstOrNull { song ->
                                val titleMatch = song.title.trim().lowercase() == extTitle
                                val artistMatch = extArtist == null || song.artist.trim().lowercase() == extArtist
                                titleMatch && artistMatch
                            } ?: byTitle[extTitle]
                        }

                        if (matched == null) {
                            matched = librarySongs.firstOrNull { song ->
                                val dn = song.displayName?.substringBeforeLast('.')?.lowercase()
                                (dn != null && (dn == lowerBase || lowerBase.endsWith(dn) || dn.endsWith(lowerBase))) ||
                                    lowerBase.contains(song.title.trim().lowercase())
                            }
                        }

                        if (matched != null) {
                            matchedIds.add(matched.id)
                        }
                        pendingExtInf = null
                    }

                    Triple(playlistName, matchedIds.toList(), totalEntries)
                }.getOrNull()
            }

            if (result == null) {
                onResult(null, 0, 0)
            } else {
                val (playlistName, matchedIds, totalEntries) = result
                if (matchedIds.isNotEmpty()) {
                    createPlaylist(playlistName, matchedIds)
                }
                onResult(playlistName, matchedIds.size, totalEntries)
            }
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun saveUserPlaylists(playlists: List<UserPlaylist>) {
        val arr = JSONArray()
        playlists.forEach { pl ->
            val obj = JSONObject()
            obj.put("id", pl.id)
            obj.put("name", pl.name)
            if (!pl.coverUri.isNullOrBlank()) {
                obj.put("coverUri", pl.coverUri)
            }
            val ids = JSONArray()
            pl.songIds.forEach { ids.put(it) }
            obj.put("songIds", ids)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_USER_PLAYLISTS_V1, arr.toString()).apply()
    }

    fun toggleFavorite(songId: Long) {
        val current = _favoriteSongIds.value
        val updated = if (songId in current) {
            current.filterNot { it == songId }
        } else {
            listOf(songId) + current
        }
        _favoriteSongIds.value = updated
        saveFavoriteSongIds(updated)
    }

    private fun saveFavoriteSongIds(ids: List<Long>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        prefs.edit().putString(KEY_FAVORITE_SONG_IDS_V1, arr.toString()).apply()
    }

    private fun readFavoriteSongIds(): List<Long> {
        val raw = prefs.getString(KEY_FAVORITE_SONG_IDS_V1, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    add(arr.getLong(i))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun readUserPlaylists(): List<UserPlaylist> {
        val raw = prefs.getString(KEY_USER_PLAYLISTS_V1, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() }
                    val name = obj.optString("name").ifEmpty { "Playlist" }
                    val coverUri = obj.optString("coverUri").takeIf { it.isNotBlank() }
                    val idsArr = obj.optJSONArray("songIds") ?: JSONArray()
                    val ids = buildList {
                        for (j in 0 until idsArr.length()) {
                            add(idsArr.getLong(j))
                        }
                    }
                    add(UserPlaylist(id, name, ids, coverUri))
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val KEY_RECENTLY_PLAYED = "recently_played_v1"
        private const val KEY_RECENTLY_PLAYED_V2 = "recently_played_v2"
        private const val KEY_SONG_STATS_V1 = "song_play_stats_v1"
        private const val KEY_USER_PLAYLISTS_V1 = "user_playlists_v1"
        private const val KEY_FAVORITE_SONG_IDS_V1 = "favorite_song_ids_v1"
        private const val KEY_THEME_MODE_V1 = "theme_mode_v1"
        private const val KEY_APPEARANCE_FOLLOW_SYSTEM_V1 = "appearance_follow_system_v1"
        private const val KEY_APPEARANCE_SYSTEM_DARK_MODE_V1 = "appearance_system_dark_mode_v1"
        private const val KEY_APPEARANCE_NP_SCRUBBER_V1 = "appearance_np_scrubber_v1"
        private const val KEY_APPEARANCE_NP_IMMERSIVE_ENABLED_V1 = "appearance_np_immersive_enabled_v1"
        private const val KEY_APPEARANCE_NP_IMMERSIVE_DELAY_V1 = "appearance_np_immersive_delay_v1"
        private const val KEY_APPEARANCE_DOCK_AUTO_MERGE_V1 = "appearance_dock_auto_merge_v1"
        private const val KEY_PROFILE_IMAGE_V1 = "profile_image_v1"
        private const val KEY_USER_NAME_V1 = "user_name_v1"
        private const val KEY_MUSIC_FOLDERS_V1 = "music_folders_v1"
        private const val KEY_ONBOARDING_COMPLETED_V1 = "onboarding_completed_v1"
    }

    private fun Song.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(displayTitle)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(albumArtUri)
                    .build()
            )
            .build()

    fun togglePreview(track: RecommendedTrack) {
        val url = track.previewUrl?.takeIf { it.isNotBlank() } ?: return
        if (_previewTrackId.value == track.id) {
            stopPreview()
            return
        }
        // Pause main local playback without touching its queue or history
        controller?.let { if (it.isPlaying) it.pause() }

        val player = previewPlayer ?: ExoPlayer.Builder(getApplication<Application>())
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .build()
            .also { p ->
                p.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        when (state) {
                            Player.STATE_BUFFERING -> _isPreviewBuffering.value = true
                            Player.STATE_READY -> _isPreviewBuffering.value = false
                            Player.STATE_ENDED -> {
                                stopPreviewTracking()
                                _previewTrackId.value = null
                                _previewProgress.value = 0f
                                _isPreviewBuffering.value = false
                            }
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        stopPreviewTracking()
                        _previewTrackId.value = null
                        _previewProgress.value = 0f
                        _isPreviewBuffering.value = false
                    }
                })
                previewPlayer = p
            }

        stopPreviewTracking()
        _previewProgress.value = 0f
        _isPreviewBuffering.value = true
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.play()
        _previewTrackId.value = track.id
        startPreviewTracking(player)
    }

    private fun startPreviewTracking(player: ExoPlayer) {
        previewProgressJob?.cancel()
        previewProgressJob = viewModelScope.launch {
            while (_previewTrackId.value != null) {
                val durationMs = player.duration.takeIf { it > 0L } ?: 30_000L
                val posMs = player.currentPosition.coerceAtLeast(0L)
                _previewProgress.value = (posMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                delay(100L)
            }
        }
    }

    private fun stopPreviewTracking() {
        previewProgressJob?.cancel()
        previewProgressJob = null
    }

    fun stopPreview() {
        stopPreviewTracking()
        previewPlayer?.stop()
        previewPlayer?.clearMediaItems()
        _previewTrackId.value = null
        _previewProgress.value = 0f
        _isPreviewBuffering.value = false
    }

    // ── Cleanup ────────────────────────────────────────────────────────────────
    override fun onCleared() {
        CompanionBridge.onLibraryMutated = null
        CompanionBridge.onRequestRouteToPc = null
        CompanionBridge.remoteBus.onDesktopStateReported = null
        stopRemoteProgressInterpolation()
        stopPreview()
        previewPlayer?.release()
        previewPlayer = null
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        stopProgressTracking()
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onCleared()
    }
}
