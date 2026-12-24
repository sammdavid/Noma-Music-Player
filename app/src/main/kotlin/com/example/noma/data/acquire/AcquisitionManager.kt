package com.example.noma.data.acquire

import android.content.Context
import android.util.Log
import com.example.noma.service.AcquisitionService
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Everything the Acquire screen needs to render, owned by [AcquisitionManager]. */
sealed interface AcquireState {
    data object Idle : AcquireState
    data class Searching(val target: AcquireTarget) : AcquireState
    data class Candidates(
        val target: AcquireTarget,
        val candidates: List<ScoredCandidate>,
        val existingSongId: Long?
    ) : AcquireState

    data class NoCandidates(val target: AcquireTarget, val existingSongId: Long?) : AcquireState
    data class SearchFailed(val target: AcquireTarget, val message: String) : AcquireState
    data class Acquiring(
        val job: AcquisitionJob,
        val progress: Float,
        val phase: AcquisitionPhase,
        val statusLine: String
    ) : AcquireState

    data class Imported(
        val job: AcquisitionJob,
        val songId: Long,
        val displayTitle: String,
        val tagsApplied: Boolean,
        val note: String?,
        val metadataProvider: String? = null,
        val savedTo: String = DownloadDirectory.DEFAULT_RELATIVE_PATH
    ) : AcquireState

    data class AlreadyInLibrary(val target: AcquireTarget, val existingSongId: Long) : AcquireState
    data class Failed(val job: AcquisitionJob, val message: String) : AcquireState
    data class Cancelled(val job: AcquisitionJob) : AcquireState
}

/**
 * App-scoped coordinator for the Deezer → candidate → yt-dlp acquisition workflow.
 * Candidate search runs here; the actual download/import runs in [AcquisitionService]
 * (foreground) and reports progress back through the `on*` callbacks below.
 */
object AcquisitionManager {

    private const val TAG = "AcquisitionManager"
    private const val PREFS_NAME = "noma_acquire_prefs"
    private const val KEY_FORMAT = "format_preference"
    private const val KEY_ALLOW_MOBILE_DATA = "allow_mobile_data"
    const val JOB_PROCESS_ID = "noma-acquire-job"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<AcquireState>(AcquireState.Idle)
    val state: StateFlow<AcquireState> = _state.asStateFlow()

    private val _pendingMetered = MutableStateFlow<MeteredDownloadRequest?>(null)

    /** Non-null while a download is waiting for the user to allow mobile data. */
    val pendingMetered: StateFlow<MeteredDownloadRequest?> = _pendingMetered.asStateFlow()

    private var searchJob: Job? = null
    private var searchGeneration = 0L

    @Volatile
    private var cancelRequested = false

    /** Wired by PlayerViewModel so a finished import immediately reloads the library. */
    var onLibraryChanged: (() -> Unit)? = null

    fun preferredFormat(context: Context): AudioFormatPreference {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FORMAT, null)
        return AudioFormatPreference.entries.firstOrNull { it.name == raw } ?: AudioFormatPreference.ORIGINAL
    }

    fun setPreferredFormat(context: Context, format: AudioFormatPreference) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FORMAT, format.name)
            .apply()
    }

    /** Whether acquisitions may run over mobile data without asking first. Default: Wi-Fi only. */
    fun isMobileDataAllowed(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ALLOW_MOBILE_DATA, false)

    fun setMobileDataAllowed(context: Context, allowed: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ALLOW_MOBILE_DATA, allowed)
            .apply()
    }

    // ── Candidate search ──────────────────────────────────────────────────────

    fun search(context: Context, target: AcquireTarget) {
        val ctx = context.applicationContext
        searchJob?.cancel()
        AudioSourceRepository.cancelSearch()
        _pendingMetered.value = null
        val generation = ++searchGeneration
        _state.value = AcquireState.Searching(target)
        searchJob = scope.launch {
            var existingSongId: Long? = null
            try {
                existingSongId = runCatching { LibraryImporter.findExistingTrack(ctx, target)?.id }.getOrNull()
                val raw = AudioSourceRepository.searchCandidates(ctx, target)
                val ranked = TrackMatcher.rank(target, raw)
                if (isCurrentSearch(target, generation)) {
                    when {
                        existingSongId != null -> {
                            _state.value = AcquireState.AlreadyInLibrary(target, existingSongId)
                        }
                        ranked.isEmpty() -> {
                            _state.value = AcquireState.NoCandidates(target, existingSongId)
                        }
                        else -> {
                            val auto = TrackMatcher.pickAutoCandidate(target, ranked)
                            if (auto == null) {
                                _state.value = AcquireState.Candidates(target, ranked, existingSongId)
                            } else {
                                val format = preferredFormat(ctx)
                                if (AcquireNetworkPolicy.shouldWarn(
                                        allowMobileData = isMobileDataAllowed(ctx),
                                        isMetered = AcquireNetworkPolicy.isOnMeteredNetwork(ctx)
                                    )
                                ) {
                                    // Keep the manual list underneath the warning so cancelling
                                    // still leaves the user with a way to pick a source.
                                    _state.value = AcquireState.Candidates(target, ranked, existingSongId)
                                    _pendingMetered.value = MeteredDownloadRequest(target, auto.candidate, format)
                                } else {
                                    startAcquireNow(ctx, target, auto.candidate, format)
                                }
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                if (AudioSourceRepository.isCancellation(e)) {
                    // Killed on purpose (new search / screen closed): leave the state to the caller.
                    return@launch
                }
                Log.w(TAG, "Candidate search failed", e)
                if (isCurrentSearch(target, generation)) {
                    _state.value = AcquireState.SearchFailed(
                        target = target,
                        message = AudioSourceRepository.describeError(e)
                    )
                }
            }
        }
    }

    fun cancelSearch() {
        searchGeneration++
        searchJob?.cancel()
        searchJob = null
        AudioSourceRepository.cancelSearch()
        _pendingMetered.value = null
        if (_state.value is AcquireState.Searching) {
            _state.value = AcquireState.Idle
        }
    }

    /** Called when the screen is disposed: stop a pending search and clear finished states. */
    fun clearIfNotAcquiring() {
        if (_state.value is AcquireState.Acquiring) return
        cancelSearch()
        _state.value = AcquireState.Idle
    }

    private fun isCurrentSearch(target: AcquireTarget, generation: Long): Boolean {
        if (generation != searchGeneration) return false
        val current = _state.value
        return current is AcquireState.Searching && current.target == target
    }

    // ── Acquisition ───────────────────────────────────────────────────────────

    /**
     * Starts (or queues a mobile-data confirmation for) an acquisition the user picked manually.
     * When Wi-Fi only is active and the device is on mobile data, [pendingMetered] is set instead.
     */
    fun startAcquire(
        context: Context,
        target: AcquireTarget,
        candidate: AudioCandidate,
        format: AudioFormatPreference
    ) {
        if (_state.value is AcquireState.Acquiring) return
        val ctx = context.applicationContext
        if (AcquireNetworkPolicy.shouldWarn(
                allowMobileData = isMobileDataAllowed(ctx),
                isMetered = AcquireNetworkPolicy.isOnMeteredNetwork(ctx)
            )
        ) {
            _pendingMetered.value = MeteredDownloadRequest(target, candidate, format)
            return
        }
        startAcquireNow(ctx, target, candidate, format)
    }

    /** User confirmed they want to download over mobile data despite the Wi-Fi-only setting. */
    fun confirmPendingMetered(context: Context) {
        val request = _pendingMetered.value ?: return
        _pendingMetered.value = null
        startAcquireNow(context.applicationContext, request.target, request.candidate, request.format)
    }

    fun dismissPendingMetered() {
        _pendingMetered.value = null
    }

    private fun startAcquireNow(
        context: Context,
        target: AcquireTarget,
        candidate: AudioCandidate,
        format: AudioFormatPreference
    ) {
        if (_state.value is AcquireState.Acquiring) return
        val appContext = context.applicationContext
        setPreferredFormat(appContext, format)
        val job = AcquisitionJob(target = target, candidate = candidate, format = format)
        cancelRequested = false
        _state.value = AcquireState.Acquiring(
            job,
            0f,
            AcquisitionPhase.Downloading,
            AcquireStateHelper.STATUS_PREPARING
        )
        AcquisitionService.start(appContext, job)
    }

    fun cancelAcquire(context: Context) {
        if (_state.value !is AcquireState.Acquiring) return
        requestCancel()
        AcquisitionService.cancel(context.applicationContext)
    }

    /** Marks the running job as user-cancelled and kills the yt-dlp process. */
    internal fun requestCancel() {
        cancelRequested = true
        killRunningProcess()
    }

    internal fun isCancelRequested(): Boolean = cancelRequested

    internal fun isCurrentJob(job: AcquisitionJob): Boolean {
        val current = _state.value
        return current is AcquireState.Acquiring && current.job == job
    }

    /** True if a newer acquisition job is active, so late callbacks from an old job are ignored. */
    private fun isStaleJob(job: AcquisitionJob): Boolean {
        val current = _state.value
        return current is AcquireState.Acquiring && current.job != job
    }

    internal fun onProgress(job: AcquisitionJob, progress: Float, phase: AcquisitionPhase, line: String) {
        val current = _state.value as? AcquireState.Acquiring ?: return
        if (current.job != job) return
        val clamped = progress.coerceIn(0f, 1f)
        val status = line.trim().ifBlank { current.statusLine }
        if (current.progress == clamped && current.phase == phase && current.statusLine == status) return
        _state.value = current.copy(
            progress = clamped,
            phase = phase,
            statusLine = status
        )
    }

    internal fun onImported(job: AcquisitionJob, outcome: LibraryImporter.ImportOutcome.Imported) {
        if (isStaleJob(job)) return
        _state.value = AcquireState.Imported(
            job = job,
            songId = outcome.songId,
            displayTitle = outcome.displayTitle,
            tagsApplied = outcome.tagsApplied,
            note = outcome.note,
            metadataProvider = outcome.metadataProvider,
            savedTo = outcome.savedTo
        )
        runCatching { onLibraryChanged?.invoke() }
            .onFailure { Log.w(TAG, "library refresh callback failed", it) }
    }

    internal fun onDuplicate(job: AcquisitionJob, existingSongId: Long) {
        if (isStaleJob(job)) return
        _state.value = AcquireState.AlreadyInLibrary(job.target, existingSongId)
    }

    internal fun onFailed(job: AcquisitionJob, message: String) {
        if (isStaleJob(job)) return
        _state.value = AcquireState.Failed(job, message)
    }

    internal fun onCancelled(job: AcquisitionJob) {
        if (isStaleJob(job)) return
        cancelRequested = false
        _state.value = AcquireState.Cancelled(job)
    }

    /** Kills the running yt-dlp download process (used by the service cancel action). */
    internal fun killRunningProcess() {
        runCatching { YoutubeDL.getInstance().destroyProcessById(JOB_PROCESS_ID) }
            .onFailure { Log.w(TAG, "Failed to kill acquisition process", it) }
    }

    // ── yt-dlp request construction (pure-ish, kept here for testability) ────

    internal fun buildDownloadRequest(job: AcquisitionJob, stagingDir: File): YoutubeDLRequest {
        val request = YoutubeDLRequest(job.candidate.watchUrl)
        request.addOption("--no-playlist")
        request.addOption("--newline")
        request.addOption("--no-color")
        request.addOption("--no-mtime")
        request.addOption("--no-warnings")
        request.addOption("--socket-timeout", "15")
        request.addOption("-o", File(stagingDir, "audio.%(ext)s").absolutePath)
        when (job.format) {
            AudioFormatPreference.ORIGINAL -> {
                // Keep the best available audio stream untouched (no lossy re-encode).
                request.addOption("-f", "bestaudio[ext=m4a]/bestaudio[ext=webm]/bestaudio/best")
            }
            AudioFormatPreference.OPUS -> {
                request.addOption("-f", "bestaudio/best")
                request.addOption("-x")
                request.addOption("--audio-format", "opus")
                request.addOption("--audio-quality", "0")
            }
            AudioFormatPreference.AAC -> {
                request.addOption("-f", "bestaudio/best")
                request.addOption("-x")
                request.addOption("--audio-format", "aac")
                request.addOption("--audio-quality", "0")
            }
            AudioFormatPreference.MP3 -> {
                request.addOption("-f", "bestaudio/best")
                request.addOption("-x")
                request.addOption("--audio-format", "mp3")
                request.addOption("--audio-quality", "0")
            }
        }
        return request
    }
}
