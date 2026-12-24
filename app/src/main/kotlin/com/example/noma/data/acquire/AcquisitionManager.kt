package com.example.noma.data.acquire

import android.content.Context
import android.util.Log
import com.example.noma.service.AcquisitionService
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * @deprecated Legacy single-item state kept for existing callback tests and service callbacks.
 * The Download Queue is driven by [AcquisitionManager.queue].
 */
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
 * App-scoped coordinator for the Download Queue: enqueueing Deezer tracks, finding sources
 * with yt-dlp, and running one foreground acquisition at a time in [AcquisitionService].
 */
object AcquisitionManager {

    private const val TAG = "AcquisitionManager"
    private const val PREFS_NAME = "noma_acquire_prefs"
    private const val KEY_FORMAT = "format_preference"
    private const val KEY_ALLOW_MOBILE_DATA = "allow_mobile_data"
    const val JOB_PROCESS_ID = "noma-acquire-job"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nextItemId = AtomicLong(1L)

    private val _queue = MutableStateFlow<List<DownloadQueueItem>>(emptyList())

    /** Active, queued, failed, needs-source, and completed rows in the Download Queue. */
    val queue: StateFlow<List<DownloadQueueItem>> = _queue.asStateFlow()

    private val _state = MutableStateFlow<AcquireState>(AcquireState.Idle)
    val state: StateFlow<AcquireState> = _state.asStateFlow()

    private val _pendingMetered = MutableStateFlow<MeteredDownloadRequest?>(null)

    /** Non-null while a download is waiting for the user to allow mobile data. */
    val pendingMetered: StateFlow<MeteredDownloadRequest?> = _pendingMetered.asStateFlow()

    private var workerJob: Job? = null
    private var activeItemId: String? = null
    private var activeJob: AcquisitionJob? = null
    private var activeCompletion: CompletableDeferred<Unit>? = null
    private var meteredDecision: CompletableDeferred<Boolean>? = null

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

    // ── Download Queue ────────────────────────────────────────────────────────

    /**
     * Adds [target] to the Download Queue (or returns the existing row if it is already
     * queued/active) and kicks off sequential processing.
     */
    fun enqueue(context: Context, target: AcquireTarget): String {
        val appContext = context.applicationContext
        val existing = _queue.value.firstOrNull { it.target.deezerTrackId == target.deezerTrackId }
        if (existing != null) {
            ensureWorker(appContext)
            return existing.id
        }
        val item = DownloadQueueItem(
            id = "${target.deezerTrackId}-${nextItemId.getAndIncrement()}",
            target = target,
            status = DownloadItemStatus.Queued
        )
        _queue.update { it + item }
        ensureWorker(appContext)
        return item.id
    }

    /** User picked a manual fallback source/format for a row waiting on [DownloadItemStatus.NeedsSource]. */
    fun chooseSource(
        context: Context,
        itemId: String,
        candidate: AudioCandidate,
        format: AudioFormatPreference
    ) {
        val appContext = context.applicationContext
        setPreferredFormat(appContext, format)
        _queue.update { list ->
            list.map { item ->
                if (item.id == itemId && item.status is DownloadItemStatus.NeedsSource) {
                    item.copy(
                        status = DownloadItemStatus.Queued,
                        selectedCandidate = candidate,
                        selectedFormat = format
                    )
                } else {
                    item
                }
            }
        }
        ensureWorker(appContext)
    }

    /** Cancels/removes one queue row (active, queued, failed, or awaiting source). */
    fun cancelItem(context: Context, itemId: String) {
        val item = _queue.value.firstOrNull { it.id == itemId } ?: return
        val appContext = context.applicationContext
        if (_pendingMetered.value?.itemId == itemId) {
            _pendingMetered.value = null
            val decision = meteredDecision
            meteredDecision = null
            decision?.complete(false)
        }
        if (item.status is DownloadItemStatus.Active && activeItemId == itemId) {
            if (activeJob != null) {
                requestCancel()
                AcquisitionService.cancel(appContext)
            } else {
                AudioSourceRepository.cancelSearch()
            }
        }
        removeItem(itemId)
    }

    /** Removes every completed row from the queue. Downloaded files stay in the library. */
    fun clearCompleted() {
        _queue.update { list -> list.filterNot { it.status is DownloadItemStatus.Completed } }
    }

    private fun updateItem(id: String, transform: (DownloadQueueItem) -> DownloadQueueItem) {
        _queue.update { list ->
            list.map { item -> if (item.id == id) transform(item) else item }
        }
    }

    private fun removeItem(id: String) {
        _queue.update { list -> list.filterNot { it.id == id } }
    }

    @Synchronized
    private fun ensureWorker(context: Context) {
        if (workerJob?.isActive == true) return
        val appContext = context.applicationContext
        workerJob = scope.launch { processQueue(appContext) }
    }

    private suspend fun processQueue(context: Context) {
        try {
            while (true) {
                val next = _queue.value.firstOrNull { it.status is DownloadItemStatus.Queued } ?: break
                processItem(context, next.id)
            }
        } finally {
            synchronized(this) {
                workerJob = null
                if (_queue.value.any { it.status is DownloadItemStatus.Queued }) {
                    workerJob = scope.launch { processQueue(context) }
                }
            }
        }
    }

    private suspend fun processItem(context: Context, itemId: String) {
        val appContext = context.applicationContext
        val initial = _queue.value.firstOrNull { it.id == itemId } ?: return
        if (initial.status !is DownloadItemStatus.Queued) return
        activeItemId = itemId
        try {
            if (initial.selectedCandidate == null) {
                val existingId = runCatching {
                    LibraryImporter.findExistingTrack(appContext, initial.target)?.id
                }.getOrNull()
                if (_queue.value.none { it.id == itemId }) return
                if (existingId != null) {
                    val display = "${initial.target.artist} - ${initial.target.title}"
                    updateItem(itemId) {
                        it.copy(
                            status = DownloadItemStatus.Completed(
                                songId = existingId,
                                displayTitle = display,
                                alreadyInLibrary = true
                            )
                        )
                    }
                    return
                }

                updateItem(itemId) {
                    it.copy(
                        status = DownloadItemStatus.Active(
                            progress = 0f,
                            phase = AcquisitionPhase.Downloading,
                            statusLine = AcquireStateHelper.STATUS_FETCHING
                        )
                    )
                }
                _state.value = AcquireState.Searching(initial.target)

                val ranked = try {
                    val raw = AudioSourceRepository.searchCandidates(appContext, initial.target)
                    TrackMatcher.rank(initial.target, raw)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Throwable) {
                    if (AudioSourceRepository.isCancellation(e)) return
                    if (_queue.value.any { it.id == itemId }) {
                        updateItem(itemId) {
                            it.copy(
                                status = DownloadItemStatus.Failed(
                                    AudioSourceRepository.describeError(e)
                                )
                            )
                        }
                    }
                    return
                }

                if (_queue.value.none { it.id == itemId }) return
                if (ranked.isEmpty()) {
                    updateItem(itemId) {
                        it.copy(status = DownloadItemStatus.Failed("No matching audio sources found"))
                    }
                    return
                }

                val auto = TrackMatcher.pickAutoCandidate(initial.target, ranked)
                if (auto == null) {
                    updateItem(itemId) {
                        it.copy(status = DownloadItemStatus.NeedsSource(ranked))
                    }
                    return
                }
                updateItem(itemId) {
                    it.copy(
                        selectedCandidate = auto.candidate,
                        selectedFormat = preferredFormat(appContext)
                    )
                }
            }

            val current = _queue.value.firstOrNull { it.id == itemId } ?: return
            val candidate = current.selectedCandidate ?: return
            val format = current.selectedFormat ?: preferredFormat(appContext)

            if (AcquireNetworkPolicy.shouldWarn(
                    allowMobileData = isMobileDataAllowed(appContext),
                    isMetered = AcquireNetworkPolicy.isOnMeteredNetwork(appContext)
                )
            ) {
                val decision = CompletableDeferred<Boolean>()
                meteredDecision = decision
                _pendingMetered.value = MeteredDownloadRequest(
                    target = current.target,
                    candidate = candidate,
                    format = format,
                    itemId = itemId
                )
                val allowed = try {
                    decision.await()
                } finally {
                    if (meteredDecision === decision) meteredDecision = null
                    if (_pendingMetered.value?.itemId == itemId) _pendingMetered.value = null
                }
                if (_queue.value.none { it.id == itemId }) return
                if (!allowed) {
                    removeItem(itemId)
                    return
                }
            }

            if (_queue.value.none { it.id == itemId }) return
            val job = AcquisitionJob(current.target, candidate, format)
            val completion = CompletableDeferred<Unit>()
            activeJob = job
            activeCompletion = completion
            cancelRequested = false
            updateItem(itemId) {
                it.copy(
                    status = DownloadItemStatus.Active(
                        progress = 0f,
                        phase = AcquisitionPhase.Downloading,
                        statusLine = AcquireStateHelper.STATUS_PREPARING
                    ),
                    selectedCandidate = candidate,
                    selectedFormat = format
                )
            }
            _state.value = AcquireState.Acquiring(
                job,
                0f,
                AcquisitionPhase.Downloading,
                AcquireStateHelper.STATUS_PREPARING
            )
            AcquisitionService.start(appContext, job)
            completion.await()
        } finally {
            if (activeItemId == itemId) {
                activeItemId = null
                activeJob = null
                activeCompletion = null
            }
        }
    }

    /** User confirmed they want to download over mobile data despite the Wi-Fi-only setting. */
    fun confirmPendingMetered(context: Context) {
        _pendingMetered.value = null
        val decision = meteredDecision
        meteredDecision = null
        decision?.complete(true)
    }

    fun dismissPendingMetered() {
        _pendingMetered.value = null
        val decision = meteredDecision
        meteredDecision = null
        decision?.complete(false)
    }

    // ── Service callbacks ─────────────────────────────────────────────────────

    internal fun requestCancel() {
        cancelRequested = true
        killRunningProcess()
    }

    internal fun isCancelRequested(): Boolean = cancelRequested

    internal fun isCurrentJob(job: AcquisitionJob): Boolean {
        if (activeJob == job) return true
        val current = _state.value
        return current is AcquireState.Acquiring && current.job == job
    }

    /** True if a newer acquisition job is active, so late callbacks from an old job are ignored. */
    private fun isStaleJob(job: AcquisitionJob): Boolean {
        val current = _state.value
        return current is AcquireState.Acquiring && current.job != job
    }

    internal fun onProgress(job: AcquisitionJob, progress: Float, phase: AcquisitionPhase, line: String) {
        val clamped = progress.coerceIn(0f, 1f)
        val current = _state.value as? AcquireState.Acquiring
        if (current != null && current.job == job) {
            val status = line.trim().ifBlank { current.statusLine }
            if (current.progress != clamped || current.phase != phase || current.statusLine != status) {
                _state.value = current.copy(progress = clamped, phase = phase, statusLine = status)
            }
        }
        if (activeJob != job) return
        val id = activeItemId ?: return
        _queue.update { list ->
            list.map { item ->
                val active = item.status as? DownloadItemStatus.Active
                if (item.id == id && active != null) {
                    val status = line.trim().ifBlank { active.statusLine }
                    if (active.progress == clamped && active.phase == phase && active.statusLine == status) {
                        item
                    } else {
                        item.copy(status = active.copy(progress = clamped, phase = phase, statusLine = status))
                    }
                } else {
                    item
                }
            }
        }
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
        if (activeJob == job) {
            activeItemId?.let { id ->
                updateItem(id) {
                    it.copy(
                        status = DownloadItemStatus.Completed(
                            songId = outcome.songId,
                            displayTitle = outcome.displayTitle
                        )
                    )
                }
            }
            activeCompletion?.complete(Unit)
        }
    }

    internal fun onDuplicate(job: AcquisitionJob, existingSongId: Long) {
        if (isStaleJob(job)) return
        _state.value = AcquireState.AlreadyInLibrary(job.target, existingSongId)
        if (activeJob == job) {
            activeItemId?.let { id ->
                updateItem(id) {
                    it.copy(
                        status = DownloadItemStatus.Completed(
                            songId = existingSongId,
                            displayTitle = "${job.target.artist} - ${job.target.title}",
                            alreadyInLibrary = true
                        )
                    )
                }
            }
            activeCompletion?.complete(Unit)
        }
    }

    internal fun onFailed(job: AcquisitionJob, message: String) {
        if (isStaleJob(job)) return
        _state.value = AcquireState.Failed(job, message)
        if (activeJob == job) {
            activeItemId?.let { id ->
                updateItem(id) { it.copy(status = DownloadItemStatus.Failed(message)) }
            }
            activeCompletion?.complete(Unit)
        }
    }

    internal fun onCancelled(job: AcquisitionJob) {
        if (isStaleJob(job)) return
        cancelRequested = false
        _state.value = AcquireState.Cancelled(job)
        if (activeJob == job) {
            activeItemId?.let { id -> removeItem(id) }
            activeCompletion?.complete(Unit)
        }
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
