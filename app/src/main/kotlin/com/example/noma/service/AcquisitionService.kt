package com.example.noma.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.noma.MainActivity
import com.example.noma.R
import com.example.noma.data.acquire.AcquireStateHelper
import com.example.noma.data.acquire.AcquisitionJob
import com.example.noma.data.acquire.AcquisitionManager
import com.example.noma.data.acquire.AcquisitionPhase
import com.example.noma.data.acquire.AudioSourceRepository
import com.example.noma.data.acquire.LibraryImporter
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Foreground host for one yt-dlp acquisition job (download → import into the library).
 * Progress/cancel/failure are published through [AcquisitionManager.state].
 */
class AcquisitionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var running: Boolean = false

    @Volatile
    private var activeJob: AcquisitionJob? = null

    @Volatile
    private var pendingJob: AcquisitionJob? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action ?: ACTION_START) {
            ACTION_CANCEL -> {
                AcquisitionManager.requestCancel()
                if (!running) {
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }

        val job = intent?.getStringExtra(EXTRA_JOB)?.let { raw ->
            runCatching { Json.decodeFromString<AcquisitionJob>(raw) }.getOrNull()
        } ?: return START_NOT_STICKY

        if (running) {
            // A cancelled job may still be cleaning up; queue this one instead of dropping it.
            pendingJob = job
            return START_NOT_STICKY
        }
        startJob(job)
        return START_NOT_STICKY
    }

    private fun startJob(job: AcquisitionJob) {
        running = true
        activeJob = job
        startForegroundCompat(
            buildProgressNotification(
                job,
                0f,
                AcquisitionPhase.Downloading,
                AcquireStateHelper.STATUS_PREPARING
            )
        )
        scope.launch { runJob(job) }
    }

    override fun onDestroy() {
        val current = activeJob
        if (current != null && AcquisitionManager.isCurrentJob(current)) {
            AcquisitionManager.onFailed(current, "Download was interrupted")
        }
        activeJob = null
        pendingJob = null
        AcquisitionManager.killRunningProcess()
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun runJob(job: AcquisitionJob) {
        val stagingRoot = File(cacheDir, "acquire").apply { mkdirs() }
        // Anything still here is from a previous job that was killed mid-download.
        stagingRoot.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
        val stagingDir = File(stagingRoot, "job_${System.currentTimeMillis()}").apply { mkdirs() }

        try {
            val ctx = applicationContext
            AudioSourceRepository.ensureRuntime(ctx)
            val request = AcquisitionManager.buildDownloadRequest(job, stagingDir)
            var lastNotifyAt = 0L
            var lastNotifiedPercent = -1
            var lastNotifiedStatus = ""
            val response = YoutubeDL.getInstance().execute(
                request = request,
                processId = AcquisitionManager.JOB_PROCESS_ID,
                // Keep stderr separate: the library puts stderr into the exception message on failure.
                redirectErrorStream = false
            ) { progress, _, line ->
                val fraction = (progress / 100f).coerceIn(0f, 1f)
                val cleanLine = AcquireStateHelper.cleanStatusLine(line)
                AcquisitionManager.onProgress(job, fraction, AcquisitionPhase.Downloading, cleanLine)
                val percent = (fraction * 100f).toInt()
                val now = SystemClock.elapsedRealtime()
                val statusChanged = cleanLine.isNotEmpty() && cleanLine != lastNotifiedStatus
                if (statusChanged || percent >= lastNotifiedPercent + 2 || now - lastNotifyAt >= 500L) {
                    if (cleanLine.isNotEmpty()) lastNotifiedStatus = cleanLine
                    lastNotifiedPercent = percent
                    lastNotifyAt = now
                    notifyProgress(job, fraction, AcquisitionPhase.Downloading, lastNotifiedStatus)
                }
            }
            Log.d(TAG, "yt-dlp finished in ${response.elapsedTime}ms (exit ${response.exitCode})")

            if (AcquisitionManager.isCancelRequested()) {
                AcquisitionManager.onCancelled(job)
                return
            }
            val produced = findProducedAudioFile(stagingDir)
            if (!LibraryImporter.isValidAudioFile(produced)) {
                AcquisitionManager.onFailed(job, "The download did not produce a valid audio file")
                postCompletionNotification(
                    title = "Download failed",
                    text = "${job.target.title} — no audio file was produced"
                )
                return
            }

            AcquisitionManager.onProgress(
                job,
                1f,
                AcquisitionPhase.Importing,
                AcquireStateHelper.STATUS_IMPORTING
            )
            notifyProgress(job, 1f, AcquisitionPhase.Importing, AcquireStateHelper.STATUS_IMPORTING)

            when (val outcome = LibraryImporter.importAudio(ctx, job.target, produced!!)) {
                is LibraryImporter.ImportOutcome.Imported -> {
                    AcquisitionManager.onImported(job, outcome)
                    postCompletionNotification(
                        title = "Added to your library",
                        text = outcome.displayTitle
                    )
                }
                is LibraryImporter.ImportOutcome.Duplicate -> {
                    AcquisitionManager.onDuplicate(job, outcome.existingSongId)
                }
                is LibraryImporter.ImportOutcome.InvalidFile -> {
                    AcquisitionManager.onFailed(job, outcome.message)
                    postCompletionNotification("Download failed", "${job.target.title} — ${outcome.message}")
                }
                is LibraryImporter.ImportOutcome.Failed -> {
                    AcquisitionManager.onFailed(job, outcome.message)
                    postCompletionNotification("Import failed", "${job.target.title} — ${outcome.message}")
                }
            }
        } catch (e: Throwable) {
            when {
                AcquisitionManager.isCancelRequested() || AudioSourceRepository.isCancellation(e) -> {
                    AcquisitionManager.onCancelled(job)
                }
                else -> {
                    val message = describeFailure(e)
                    Log.w(TAG, "Acquisition failed", e)
                    AcquisitionManager.onFailed(job, message)
                    postCompletionNotification("Download failed", "${job.target.title} — $message")
                }
            }
        } finally {
            runCatching { stagingDir.deleteRecursively() }
            if (activeJob == job) activeJob = null
            val next = pendingJob
            pendingJob = null
            if (next != null && next != job) {
                startJob(next)
            } else {
                running = false
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun describeFailure(e: Throwable): String {
        val text = AudioSourceRepository.describeError(e)
        return text.ifBlank { "Acquisition failed" }
    }

    private fun findProducedAudioFile(stagingDir: File): File? =
        stagingDir.listFiles()
            ?.filter { it.isFile && it.length() > 0L }
            ?.filterNot { f ->
                val name = f.name.lowercase()
                name.endsWith(".part") || name.endsWith(".ytdl") || name.endsWith(".temp") ||
                    name.endsWith(".json") || name.endsWith(".jpg") || name.endsWith(".png") ||
                    name.endsWith(".webp") || name.endsWith(".description")
            }
            ?.maxByOrNull { it.length() }

    // ── Notifications ─────────────────────────────────────────────────────────

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Track acquisition",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Downloads and imports for tracks in your Download Queue"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
    }

    private fun notifyProgress(job: AcquisitionJob, fraction: Float, phase: AcquisitionPhase, line: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildProgressNotification(job, fraction, phase, line))
    }

    private fun buildProgressNotification(
        job: AcquisitionJob,
        fraction: Float,
        phase: AcquisitionPhase,
        line: String
    ): Notification {
        val percent = (fraction.coerceIn(0f, 1f) * 100f).toInt()
        val status = line.trim().ifBlank { AcquireStateHelper.STATUS_FETCHING }
        val title = when (phase) {
            AcquisitionPhase.Downloading -> "Acquiring ${job.target.title}"
            AcquisitionPhase.Importing -> "Adding to library"
        }
        val text = when (phase) {
            AcquisitionPhase.Downloading ->
                if (percent > 0) "$status · $percent%" else status
            AcquisitionPhase.Importing -> "${job.target.artist} · ${AcquireStateHelper.STATUS_IMPORTING}"
        }
        val cancelIntent = Intent(this, AcquisitionService::class.java).apply { action = ACTION_CANCEL }
        val cancelPending = PendingIntent.getService(
            this,
            2,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppPendingIntent())
            .setProgress(100, percent, fraction <= 0f && phase == AcquisitionPhase.Downloading)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "Cancel", cancelPending)
            .build()
    }

    private fun postCompletionNotification(title: String, text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppPendingIntent())
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(COMPLETION_NOTIFICATION_ID, notification) }
            .onFailure { Log.w(TAG, "Could not post completion notification", it) }
    }

    private fun openAppPendingIntent(): PendingIntent {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_DOWNLOAD_QUEUE
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_DOWNLOAD_QUEUE, true)
        }
        return PendingIntent.getActivity(
            this,
            3,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val TAG = "AcquisitionService"
        private const val CHANNEL_ID = "noma_acquire_channel"
        private const val NOTIFICATION_ID = 1101
        private const val COMPLETION_NOTIFICATION_ID = 1102
        private const val EXTRA_JOB = "acquire_job"
        const val EXTRA_OPEN_DOWNLOAD_QUEUE = "open_download_queue"
        const val ACTION_OPEN_DOWNLOAD_QUEUE = "com.example.noma.action.OPEN_DOWNLOAD_QUEUE"
        private const val ACTION_START = "com.example.noma.action.ACQUIRE_START"
        private const val ACTION_CANCEL = "com.example.noma.action.ACQUIRE_CANCEL"

        private val json = Json { ignoreUnknownKeys = true }

        fun start(context: Context, job: AcquisitionJob) {
            val intent = Intent(context, AcquisitionService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_JOB, json.encodeToString(AcquisitionJob.serializer(), job))
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context) {
            val intent = Intent(context, AcquisitionService::class.java).apply { action = ACTION_CANCEL }
            runCatching { context.startService(intent) }
        }
    }
}
