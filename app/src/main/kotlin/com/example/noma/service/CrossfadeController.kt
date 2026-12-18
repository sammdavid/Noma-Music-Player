package com.example.noma.service

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Pure crossfade math, kept separate so it can be unit-tested on the JVM. */
object CrossfadeMath {
    const val MIN_DURATION_MS = 1_000
    const val MAX_DURATION_MS = 12_000
    const val DEFAULT_DURATION_MS = 5_000
    const val MANUAL_FADE_IN_MS = 300L

    /** Equal-power fade-out gain; [progress] 0 = start of fade, 1 = end. */
    fun fadeOutGain(progress: Float): Float =
        cos(progress.coerceIn(0f, 1f) * (PI / 2).toFloat())

    /** Equal-power fade-in gain; [progress] 0 = start of fade, 1 = end. */
    fun fadeInGain(progress: Float): Float =
        sin(progress.coerceIn(0f, 1f) * (PI / 2).toFloat())

    /** Whether the current track can crossfade into the next one at all. */
    fun isEligible(durationMs: Long, hasNext: Boolean, repeatMode: Int, configuredMs: Int): Boolean {
        if (!hasNext || durationMs <= 0 || repeatMode == Player.REPEAT_MODE_ONE) return false
        return durationMs >= 2L * configuredMs
    }

    /** Whether the overlap should begin now. */
    fun shouldStartOverlap(positionMs: Long, durationMs: Long, configuredMs: Int): Boolean =
        durationMs - positionMs <= configuredMs
}

/**
 * True-overlap crossfade. The main [player] (the only one the MediaSession, queue and UI
 * know about) jumps to the next item at volume 0 and fades in, while a short-lived "ghost"
 * ExoPlayer, pre-loaded with the outgoing item, keeps playing it from the same position
 * and fades out. Runs on the main looper.
 */
class CrossfadeController(
    private val player: Player,
    private val prefs: SharedPreferences,
    private val ghostFactory: () -> ExoPlayer
) : Player.Listener {

    private enum class State { IDLE, ARMED, HANDOFF, FADING }

    private val handler = Handler(Looper.getMainLooper())
    private var ghost: ExoPlayer? = null
    private var state = State.IDLE

    private var enabled = false
    private var durationMs = CrossfadeMath.DEFAULT_DURATION_MS

    private var armedIndex = -1
    private var abandonedIndex = -1
    private var fadeElapsedMs = 0L
    private var handoffElapsedMs = 0L
    private var lastTickMs = 0L
    private var selfChange = false

    private var manualFadeStartMs = 0L
    private var manualFadeLengthMs = 0L
    private var lastVolume = 1f

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PREF_ENABLED || key == PREF_DURATION) loadPrefs()
    }

    private val ticker = object : Runnable {
        override fun run() {
            val delay = tick()
            if (enabled && (player.playWhenReady || state >= State.HANDOFF)) {
                handler.postDelayed(this, delay)
            }
        }
    }

    init {
        loadPrefs()
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        player.addListener(this)
    }

    private fun loadPrefs() {
        enabled = prefs.getBoolean(PREF_ENABLED, false)
        durationMs = prefs.getInt(PREF_DURATION, CrossfadeMath.DEFAULT_DURATION_MS)
            .coerceIn(CrossfadeMath.MIN_DURATION_MS, CrossfadeMath.MAX_DURATION_MS)
        if (enabled) {
            // A changed duration invalidates any prepared ghost.
            if (state == State.ARMED) disarm()
            if (player.playWhenReady) startTicker()
        } else {
            stopTicker()
            cancelAll()
        }
    }

    private fun startTicker() {
        handler.removeCallbacks(ticker)
        lastTickMs = SystemClock.elapsedRealtime()
        handler.post(ticker)
    }

    private fun stopTicker() = handler.removeCallbacks(ticker)

    private fun setVolume(v: Float) {
        if (v != lastVolume) {
            lastVolume = v
            player.volume = v
        }
    }

    // ── Ghost lifecycle ─────────────────────────────────────────────────────

    private fun stopGhost() {
        ghost?.run {
            playWhenReady = false
            stop()
            clearMediaItems()
        }
    }

    private fun disarm() {
        stopGhost()
        state = State.IDLE
    }

    /** Abort any overlap/armed state and restore the main player to full volume. */
    private fun cancelAll() {
        stopGhost()
        state = State.IDLE
        manualFadeLengthMs = 0
        setVolume(1f)
    }

    // ── Ticking ─────────────────────────────────────────────────────────────

    private fun tick(): Long {
        val now = SystemClock.elapsedRealtime()
        val delta = now - lastTickMs
        lastTickMs = now
        return when (state) {
            State.IDLE -> tickIdle()
            State.ARMED -> tickArmed()
            State.HANDOFF -> tickHandoff(if (player.playWhenReady) delta else 0L)
            State.FADING -> tickFading(if (player.playWhenReady) delta else 0L)
        }
    }

    private fun tickIdle(): Long {
        var delay = IDLE_POLL_MS

        // Short fade-in after a manual skip.
        var gain = 1f
        if (manualFadeLengthMs > 0) {
            val elapsed = SystemClock.elapsedRealtime() - manualFadeStartMs
            if (elapsed >= manualFadeLengthMs) {
                manualFadeLengthMs = 0
            } else {
                gain = CrossfadeMath.fadeInGain(elapsed.toFloat() / manualFadeLengthMs)
                delay = FADE_POLL_MS
            }
        }
        setVolume(gain)

        val duration = player.duration
        if (!CrossfadeMath.isEligible(duration, player.hasNextMediaItem(), player.repeatMode, durationMs)) {
            return delay
        }
        val remaining = duration - player.currentPosition
        val armAt = durationMs + PREP_MS
        if (remaining <= armAt) {
            if (player.currentMediaItemIndex != abandonedIndex) arm(duration)
            delay = FADE_POLL_MS
        } else if (remaining - armAt < IDLE_POLL_MS + 100) {
            delay = FADE_POLL_MS
        }
        return delay
    }

    private fun arm(duration: Long) {
        val item = player.currentMediaItem ?: return
        val g = ghost ?: ghostFactory().also { ghost = it }
        g.volume = 1f
        g.playWhenReady = false
        g.setMediaItem(item, (duration - durationMs).coerceAtLeast(0L))
        g.prepare()
        armedIndex = player.currentMediaItemIndex
        state = State.ARMED
    }

    private fun tickArmed(): Long {
        val duration = player.duration
        if (player.currentMediaItemIndex != armedIndex ||
            !CrossfadeMath.isEligible(duration, player.hasNextMediaItem(), player.repeatMode, durationMs)
        ) {
            disarm()
            return FADE_POLL_MS
        }
        val position = player.currentPosition
        if (CrossfadeMath.shouldStartOverlap(position, duration, durationMs)) {
            val ready = ghost?.playbackState == Player.STATE_READY
            when {
                ready -> startOverlap()
                duration - position <= durationMs / 2 -> {
                    // Ghost never got ready in time; fall back to a normal transition.
                    abandonedIndex = armedIndex
                    disarm()
                }
            }
        }
        return FADE_POLL_MS
    }

    /**
     * Starts the ghost silently on the same audio, then equal-power blends main -> ghost over
     * a few tens of ms. Only once the main player is silent do we switch it to the next item.
     * This avoids the click of an instant mute plus an instant full-volume start.
     */
    private fun startOverlap() {
        val g = ghost ?: return
        g.seekTo(player.currentPosition)
        g.volume = 0f
        g.playWhenReady = player.playWhenReady

        handoffElapsedMs = 0
        lastTickMs = SystemClock.elapsedRealtime()
        state = State.HANDOFF
    }

    private fun tickHandoff(deltaMs: Long): Long {
        handoffElapsedMs += deltaMs
        val p = handoffElapsedMs.toFloat() / HANDOFF_MS
        val g = ghost
        if (g == null) {
            cancelAll()
            return FADE_POLL_MS
        }
        if (p < 1f) {
            g.volume = CrossfadeMath.fadeInGain(p)
            setVolume(CrossfadeMath.fadeOutGain(p))
        } else {
            g.volume = 1f
            selfChange = true
            setVolume(0f)
            player.seekToNextMediaItem()
            handler.post { selfChange = false }
            fadeElapsedMs = 0
            state = State.FADING
        }
        return HANDOFF_POLL_MS
    }

    private fun tickFading(deltaMs: Long): Long {
        fadeElapsedMs += deltaMs
        val progress = fadeElapsedMs.toFloat() / durationMs
        val g = ghost
        if (progress >= 1f || g == null || g.playbackState == Player.STATE_ENDED) {
            stopGhost()
            state = State.IDLE
            setVolume(1f)
        } else {
            g.volume = CrossfadeMath.fadeOutGain(progress)
            setVolume(CrossfadeMath.fadeInGain(progress))
        }
        return FADE_POLL_MS
    }

    // ── Player events ───────────────────────────────────────────────────────

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        ghost?.playWhenReady = playWhenReady && state >= State.HANDOFF
        if (!enabled) return
        if (playWhenReady) {
            startTicker()
        } else if (state < State.HANDOFF) {
            stopTicker()
            // Paused mid manual fade: restore full volume so resume isn't silent.
            manualFadeLengthMs = 0
            setVolume(1f)
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (!enabled || selfChange) return
        // Any item change we didn't cause (skip, tap, natural end, queue edit).
        stopGhost()
        state = State.IDLE
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
            manualFadeStartMs = SystemClock.elapsedRealtime()
            manualFadeLengthMs = CrossfadeMath.MANUAL_FADE_IN_MS
            setVolume(0f)
            if (player.playWhenReady) startTicker()
        } else {
            manualFadeLengthMs = 0
            setVolume(1f)
        }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        if (!enabled || selfChange) return
        if (reason == Player.DISCONTINUITY_REASON_SEEK &&
            oldPosition.mediaItemIndex == newPosition.mediaItemIndex
        ) {
            // Seek inside the current track: drop any overlap/prepared ghost.
            abandonedIndex = -1
            cancelAll()
            if (player.playWhenReady) startTicker()
        }
    }

    fun release() {
        stopTicker()
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        player.removeListener(this)
        ghost?.release()
        ghost = null
        player.volume = 1f
    }

    companion object {
        const val PREF_ENABLED = "crossfade_enabled"
        const val PREF_DURATION = "crossfade_duration_ms"
        private const val IDLE_POLL_MS = 500L
        private const val FADE_POLL_MS = 50L
        private const val PREP_MS = 4_000L
        private const val HANDOFF_MS = 100L
        private const val HANDOFF_POLL_MS = 10L
    }
}
