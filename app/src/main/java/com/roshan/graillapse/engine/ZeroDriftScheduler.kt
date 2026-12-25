package com.roshan.graillapse.engine

import android.os.SystemClock
import kotlinx.coroutines.delay

/**
 * Zero-drift absolute-deadline scheduler driven by monotonic SystemClock.elapsedRealtime().
 * - Never double-waits when a long-exposure shot overruns the nominal interval.
 * - Continuously tracks real measured wall-clock cycle time (EMA) so ETA & DONE clock
 *   always match actual shooting speed.
 */
class ZeroDriftScheduler(
    private val baseIntervalMs: Long,
    private val safetyWriteBufferMs: Long = 350L
) {
    private var nextDeadlineMs: Long = 0L
    private var lastShotStartMs: Long = 0L
    private var measuredCycleMs: Long = baseIntervalMs
    var effectiveIntervalMs: Long = baseIntervalMs
        private set
    var lateCount: Int = 0
        private set

    fun start(initialNowMs: Long = SystemClock.elapsedRealtime()) {
        effectiveIntervalMs = baseIntervalMs
        measuredCycleMs = baseIntervalMs
        lateCount = 0
        lastShotStartMs = 0L
        nextDeadlineMs = initialNowMs
    }

    suspend fun awaitNextShot(
        isActive: () -> Boolean,
        onTick: (remainingMs: Long) -> Unit
    ): Boolean {
        while (isActive()) {
            val now = SystemClock.elapsedRealtime()
            val remaining = nextDeadlineMs - now
            if (remaining <= 0L) {
                onTick(0L)
                lastShotStartMs = now
                return true
            }
            onTick(remaining)
            delay(minOf(remaining, 120L))
        }
        return false
    }

    /**
     * Advances the absolute deadline after a frame finishes capturing and saving.
     * If capture took longer than nominal interval, triggers next shot after only
     * [safetyWriteBufferMs] instead of adding another full interval wait, and updates
     * [effectiveIntervalMs] from real measured wall-clock cycle time.
     */
    fun advanceAfterCapture(
        exposureNs: Long,
        captureCompletedAtMs: Long = SystemClock.elapsedRealtime()
    ) {
        val rawExpMs = exposureNs / 1_000_000L
        val exposureBudgetMs = rawExpMs + safetyWriteBufferMs
        val proactiveBufferMs = if (rawExpMs > (baseIntervalMs * 0.72).toLong()) {
            rawExpMs + 1_000L
        } else {
            exposureBudgetMs
        }
        val nominalInterval = maxOf(baseIntervalMs, exposureBudgetMs, proactiveBufferMs)

        // Track real measured capture duration (shot start -> shot saved)
        val shotDurationMs = if (lastShotStartMs > 0L) {
            (captureCompletedAtMs - lastShotStartMs).coerceAtLeast(rawExpMs)
        } else {
            nominalInterval
        }
        val actualCycleMs = maxOf(nominalInterval, shotDurationMs + safetyWriteBufferMs)
        measuredCycleMs = ((measuredCycleMs * 0.65) + (actualCycleMs * 0.35)).toLong()
            .coerceAtLeast(baseIntervalMs)
        effectiveIntervalMs = maxOf(nominalInterval, measuredCycleMs)

        val scheduledNext = nextDeadlineMs + nominalInterval
        if (captureCompletedAtMs >= scheduledNext) {
            lateCount += 1
            // No double-wait! Resume right after minimal write buffer
            nextDeadlineMs = captureCompletedAtMs + safetyWriteBufferMs
        } else {
            nextDeadlineMs = scheduledNext
        }
    }

    fun remainingMs(nowMs: Long = SystemClock.elapsedRealtime()): Long =
        (nextDeadlineMs - nowMs).coerceAtLeast(0L)
}
