package com.roshan.graillapse.engine

import android.os.SystemClock
import kotlinx.coroutines.delay

/**
 * Zero-drift absolute-deadline scheduler driven by monotonic SystemClock.elapsedRealtime().
 * Prevents cumulative drift over multi-hour Holy Grail runs and auto-stretches the interval
 * cleanly whenever exposure + disk write exceeds the nominal interval.
 */
class ZeroDriftScheduler(
    private val baseIntervalMs: Long,
    private val safetyWriteBufferMs: Long = 350L
) {
    private var nextDeadlineMs: Long = 0L
    var effectiveIntervalMs: Long = baseIntervalMs
        private set
    var lateCount: Int = 0
        private set

    fun start(initialNowMs: Long = SystemClock.elapsedRealtime()) {
        effectiveIntervalMs = baseIntervalMs
        lateCount = 0
        nextDeadlineMs = initialNowMs
    }

    /**
     * Suspends until the next shot deadline, calling [onTick] periodically for smooth UI countdown.
     */
    suspend fun awaitNextShot(
        isActive: () -> Boolean,
        onTick: (remainingMs: Long) -> Unit
    ): Boolean {
        while (isActive()) {
            val now = SystemClock.elapsedRealtime()
            val remaining = nextDeadlineMs - now
            if (remaining <= 0L) {
                onTick(0L)
                return true
            }
            onTick(remaining)
            delay(minOf(remaining, 120L))
        }
        return false
    }

    /**
     * Advances the absolute deadline after a frame finishes capturing and saving.
     * If the frame overran its budget, auto-stretches cleanly instead of double-triggering.
     */
    fun advanceAfterCapture(
        exposureNs: Long,
        captureCompletedAtMs: Long = SystemClock.elapsedRealtime()
    ) {
        val rawExpMs = exposureNs / 1_000_000L
        val exposureMs = rawExpMs + safetyWriteBufferMs
        val proactiveBufferMs = if (rawExpMs > (effectiveIntervalMs * 0.72).toLong()) {
            rawExpMs + 1_200L
        } else {
            exposureMs
        }
        val desiredInterval = maxOf(baseIntervalMs, exposureMs, proactiveBufferMs)

        if (desiredInterval > effectiveIntervalMs) {
            effectiveIntervalMs = desiredInterval
        }

        val scheduledNext = nextDeadlineMs + effectiveIntervalMs
        if (captureCompletedAtMs >= scheduledNext) {
            lateCount += 1
            // Reset cleanly to avoid burst catch-up frames
            nextDeadlineMs = captureCompletedAtMs + effectiveIntervalMs
        } else {
            nextDeadlineMs = scheduledNext
        }
    }

    fun remainingMs(nowMs: Long = SystemClock.elapsedRealtime()): Long =
        (nextDeadlineMs - nowMs).coerceAtLeast(0L)
}
