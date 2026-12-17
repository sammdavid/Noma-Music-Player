package com.example.noma.ui.equalizer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.example.noma.audio.rta.RtaBus
import com.example.noma.audio.rta.RtaFrame
import kotlin.math.exp

/**
 * Display-rate spectrum smoother. The audio side publishes raw targets at irregular buffer
 * cadence; this state eases toward them once per display frame using time-based exponential
 * smoothing, so motion stays continuous at 60/90/120 Hz regardless of audio buffer timing.
 * Reading [tick] inside a draw scope invalidates only that draw, never recomposition.
 */
class RtaRenderState {
    val post = FloatArray(RtaBus.POINT_COUNT) { RtaBus.MIN_DB }
    val peak = FloatArray(RtaBus.POINT_COUNT) { RtaBus.MIN_DB }
    val pre = FloatArray(RtaBus.POINT_COUNT) { RtaBus.MIN_DB }
    private val peakAgeSec = FloatArray(RtaBus.POINT_COUNT)

    var tick by mutableLongStateOf(0L)
        private set

    var hasData = false
        private set

    private var lastNanos = 0L

    fun reset() {
        post.fill(RtaBus.MIN_DB)
        peak.fill(RtaBus.MIN_DB)
        pre.fill(RtaBus.MIN_DB)
        peakAgeSec.fill(0f)
        hasData = false
        lastNanos = 0L
        tick++
    }

    fun step(nowNanos: Long, frame: RtaFrame) {
        val dt = if (lastNanos == 0L) 0.016f else ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.1f)
        lastNanos = nowNanos

        val attackA = 1f - exp(-dt / ATTACK_TAU_SEC)
        val releaseA = 1f - exp(-dt / RELEASE_TAU_SEC)
        val preAttackA = 1f - exp(-dt / (ATTACK_TAU_SEC * 1.5f))
        val preReleaseA = 1f - exp(-dt / (RELEASE_TAU_SEC * 1.2f))
        val seeded = hasData
        val live = frame.sequence > 0L

        for (i in post.indices) {
            val tPost = frame.postDb[i]
            val tPre = frame.preDb[i]
            if (!seeded && live) {
                post[i] = tPost
                pre[i] = tPre
            } else {
                post[i] += (tPost - post[i]) * (if (tPost >= post[i]) attackA else releaseA)
                pre[i] += (tPre - pre[i]) * (if (tPre >= pre[i]) preAttackA else preReleaseA)
            }

            if (post[i] >= peak[i]) {
                peak[i] = post[i]
                peakAgeSec[i] = 0f
            } else {
                peakAgeSec[i] += dt
                if (peakAgeSec[i] > PEAK_HOLD_SEC) {
                    peak[i] = (peak[i] - PEAK_DECAY_DB_PER_SEC * dt).coerceAtLeast(post[i])
                }
            }
        }
        if (live) hasData = true
        tick++
    }

    private companion object {
        const val ATTACK_TAU_SEC = 0.045f
        const val RELEASE_TAU_SEC = 0.16f
        const val PEAK_HOLD_SEC = 0.6f
        const val PEAK_DECAY_DB_PER_SEC = 24f
    }
}

/** Drives [RtaRenderState] once per display frame while [active] is true. */
@Composable
fun rememberRtaRenderState(active: Boolean): RtaRenderState {
    val state = remember { RtaRenderState() }
    LaunchedEffect(active) {
        if (!active) {
            state.reset()
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos { nanos -> state.step(nanos, RtaBus.frame.value) }
        }
    }
    return state
}
