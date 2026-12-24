package com.roshan.graillapse.studio

import com.roshan.graillapse.engine.SpeedRampType
import kotlin.math.PI
import kotlin.math.cos

/**
 * Time-remapping / speed ramp curves that map normalized output progress t in [0, 1]
 * to normalized source frame index u in [0, 1].
 */
object SpeedRampCurve {

    /**
     * Generates a monotonically increasing normalized sample array of length [outputFrames].
     * Each element is in [0f, sourceCount - 1f] so callers can blend/interpolate cleanly.
     */
    fun buildFrameMap(
        sourceCount: Int,
        outputFrames: Int,
        rampType: SpeedRampType,
        customStartSpeed: Float = 0.6f,
        customMidSpeed: Float = 1.6f,
        customEndSpeed: Float = 0.7f
    ): FloatArray {
        if (sourceCount <= 1 || outputFrames <= 1) {
            return FloatArray(outputFrames.coerceAtLeast(1)) { 0f }
        }

        val speeds = FloatArray(outputFrames)
        for (i in 0 until outputFrames) {
            val t = i.toFloat() / (outputFrames - 1).toFloat()
            speeds[i] = when (rampType) {
                SpeedRampType.LINEAR -> 1f
                SpeedRampType.EASE_IN_OUT -> {
                    // Slow start & end, smooth peak in the middle
                    0.45f + 1.1f * (0.5f - 0.5f * cos(2f * PI.toFloat() * t))
                }
                SpeedRampType.FAST_MIDDLE -> {
                    // Pronounced slow-mo edges with fast middle rush
                    val bell = 0.5f - 0.5f * cos(2f * PI.toFloat() * t)
                    0.35f + 2.15f * bell * bell
                }
                SpeedRampType.CUSTOM -> {
                    if (t < 0.5f) {
                        val k = t * 2f
                        lerp(customStartSpeed.coerceIn(0.25f, 3f), customMidSpeed.coerceIn(0.25f, 3f), k)
                    } else {
                        val k = (t - 0.5f) * 2f
                        lerp(customMidSpeed.coerceIn(0.25f, 3f), customEndSpeed.coerceIn(0.25f, 3f), k)
                    }
                }
            }
        }

        // Integrate speed curve to produce monotonic positions in [0, sourceCount - 1]
        val cumulative = FloatArray(outputFrames)
        var acc = 0f
        for (i in 1 until outputFrames) {
            acc += (speeds[i - 1] + speeds[i]) * 0.5f
            cumulative[i] = acc
        }
        val total = acc.coerceAtLeast(1e-5f)
        val maxIdx = (sourceCount - 1).toFloat()
        for (i in 0 until outputFrames) {
            cumulative[i] = (cumulative[i] / total) * maxIdx
        }
        return cumulative
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
