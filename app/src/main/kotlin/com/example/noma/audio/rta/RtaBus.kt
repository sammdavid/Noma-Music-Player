package com.example.noma.audio.rta

import com.example.noma.audio.eq.EqualizerState
import com.example.noma.audio.eq.RtaMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

data class RtaFrame(
    val postDb: FloatArray,
    val postPeakDb: FloatArray,
    val preDb: FloatArray,
    val sequence: Long
)

/**
 * Lock-free in-process bus for high-resolution 256-point log-frequency RTA traces (in dBFS).
 * Strictly gated by [registerScreenObserver] + [EqualizerState] mode so zero FFT work occurs
 * whenever the Equalizer screen is closed or RTA is set to [RtaMode.OFF].
 */
object RtaBus {
    const val POINT_COUNT = 256
    const val MIN_DB = -90f
    const val MAX_DB = 0f

    private val screenObservers = AtomicInteger(0)

    private val postBufA = FloatArray(POINT_COUNT) { MIN_DB }
    private val postBufB = FloatArray(POINT_COUNT) { MIN_DB }
    private var postWriteA = true

    private val peakBufA = FloatArray(POINT_COUNT) { MIN_DB }
    private val peakBufB = FloatArray(POINT_COUNT) { MIN_DB }
    private var peakWriteA = true

    private val preBufA = FloatArray(POINT_COUNT) { MIN_DB }
    private val preBufB = FloatArray(POINT_COUNT) { MIN_DB }
    private var preWriteA = true

    @Volatile
    private var latestPost: FloatArray = postBufA

    @Volatile
    private var latestPeak: FloatArray = peakBufA

    @Volatile
    private var latestPre: FloatArray = preBufA

    private var seqCounter = 0L

    private val _frame = MutableStateFlow(
        RtaFrame(
            postDb = postBufA,
            postPeakDb = peakBufA,
            preDb = preBufA,
            sequence = 0L
        )
    )
    val frame: StateFlow<RtaFrame> = _frame.asStateFlow()

    val isPostActive: Boolean
        get() = screenObservers.get() > 0 && EqualizerState.currentSnapshot.rtaMode != RtaMode.OFF

    val isPreActive: Boolean
        get() = screenObservers.get() > 0 && EqualizerState.currentSnapshot.rtaMode == RtaMode.PRE_POST

    fun registerScreenObserver() {
        screenObservers.incrementAndGet()
    }

    fun unregisterScreenObserver() {
        val remaining = screenObservers.updateAndGet { (it - 1).coerceAtLeast(0) }
        if (remaining == 0) {
            clear()
        }
    }

    fun publishPost(smoothedDb: FloatArray, peakHoldDb: FloatArray) {
        val targetPost = if (postWriteA) postBufA else postBufB
        postWriteA = !postWriteA
        System.arraycopy(smoothedDb, 0, targetPost, 0, POINT_COUNT.coerceAtMost(smoothedDb.size))
        latestPost = targetPost

        val targetPeak = if (peakWriteA) peakBufA else peakBufB
        peakWriteA = !peakWriteA
        System.arraycopy(peakHoldDb, 0, targetPeak, 0, POINT_COUNT.coerceAtMost(peakHoldDb.size))
        latestPeak = targetPeak

        seqCounter++
        _frame.value = RtaFrame(
            postDb = latestPost,
            postPeakDb = latestPeak,
            preDb = latestPre,
            sequence = seqCounter
        )
    }

    fun publishPre(smoothedDb: FloatArray) {
        val targetPre = if (preWriteA) preBufA else preBufB
        preWriteA = !preWriteA
        System.arraycopy(smoothedDb, 0, targetPre, 0, POINT_COUNT.coerceAtMost(smoothedDb.size))
        latestPre = targetPre
    }

    fun clear() {
        val targetPost = if (postWriteA) postBufA else postBufB
        postWriteA = !postWriteA
        targetPost.fill(MIN_DB)
        latestPost = targetPost

        val targetPeak = if (peakWriteA) peakBufA else peakBufB
        peakWriteA = !peakWriteA
        targetPeak.fill(MIN_DB)
        latestPeak = targetPeak

        val targetPre = if (preWriteA) preBufA else preBufB
        preWriteA = !preWriteA
        targetPre.fill(MIN_DB)
        latestPre = targetPre

        seqCounter++
        _frame.value = RtaFrame(
            postDb = latestPost,
            postPeakDb = latestPeak,
            preDb = latestPre,
            sequence = seqCounter
        )
    }
}
