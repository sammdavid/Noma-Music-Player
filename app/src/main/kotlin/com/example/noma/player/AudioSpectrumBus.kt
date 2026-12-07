package com.example.noma.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lock-free in-process bus for real-time 52-band audio frequency magnitudes (0f..1f).
 * Updated by [com.example.noma.service.AudioSpectrumAnalyzer] on ExoPlayer's audio thread
 * using a pre-allocated double buffer so steady-state updates make zero heap allocations.
 */
object AudioSpectrumBus {
    const val BAND_COUNT = 52

    private val observerCount = AtomicInteger(0)
    private val bufA = FloatArray(BAND_COUNT)
    private val bufB = FloatArray(BAND_COUNT)
    private var writeToA = false

    private val _bands = MutableStateFlow(bufA)
    val bands: StateFlow<FloatArray> = _bands.asStateFlow()

    @Volatile
    var latestBands: FloatArray = bufA
        private set

    val hasActiveObservers: Boolean
        get() = observerCount.get() > 0 || _bands.subscriptionCount.value > 0

    fun registerObserver() {
        observerCount.incrementAndGet()
    }

    fun unregisterObserver() {
        observerCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
    }

    fun publish(newBands: FloatArray) {
        val target = if (writeToA) bufA else bufB
        writeToA = !writeToA
        System.arraycopy(newBands, 0, target, 0, BAND_COUNT.coerceAtMost(newBands.size))
        latestBands = target
        if (_bands.subscriptionCount.value > 0) {
            _bands.value = target
        }
    }

    fun clear() {
        val target = if (writeToA) bufA else bufB
        writeToA = !writeToA
        target.fill(0f)
        latestBands = target
        if (_bands.subscriptionCount.value > 0) {
            _bands.value = target
        }
    }
}
