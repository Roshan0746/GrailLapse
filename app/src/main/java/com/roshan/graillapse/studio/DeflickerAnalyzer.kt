package com.roshan.graillapse.studio

import com.roshan.graillapse.engine.FrameMeta
import kotlin.math.exp
import kotlin.math.log2

/**
 * Computes per-frame EV deflicker compensation curves from telemetry.csv
 * using a rolling median + Gaussian smoothing pass.
 */
object DeflickerAnalyzer {

    /**
     * Returns a list of per-frame EV adjustments aligned with [frameCount].
     * Positive EV brightens a dipped frame; negative EV tames a bright spike.
     */
    fun computeEvCorrections(
        telemetry: List<FrameMeta>,
        frameCount: Int,
        strength: Float
    ): FloatArray {
        val corrections = FloatArray(frameCount)
        if (frameCount <= 2 || telemetry.isEmpty() || strength <= 0.01f) {
            return corrections
        }

        // Build luma array indexed by frame position
        val lumas = FloatArray(frameCount) { idx ->
            val meta = telemetry.getOrNull(idx)
            meta?.luma?.takeIf { it > 0.5f } ?: 100f
        }

        // Step 1: Rolling median (window = 9) to crush isolated single-frame spikes
        val medianed = FloatArray(frameCount)
        val halfMed = 4
        for (i in 0 until frameCount) {
            val from = (i - halfMed).coerceAtLeast(0)
            val to = (i + halfMed).coerceAtMost(frameCount - 1)
            val window = lumas.sliceArray(from..to).sorted()
            medianed[i] = window[window.size / 2]
        }

        // Step 2: Gaussian smooth (sigma = 5.0) to construct the ideal smooth ramp curve
        val sigma = 7.0
        val radius = 16
        val targetCurve = FloatArray(frameCount)
        for (i in 0 until frameCount) {
            var wSum = 0.0
            var vSum = 0.0
            val from = (i - radius).coerceAtLeast(0)
            val to = (i + radius).coerceAtMost(frameCount - 1)
            for (j in from..to) {
                val d = (j - i).toDouble()
                val w = exp(-(d * d) / (2.0 * sigma * sigma))
                wSum += w
                vSum += w * medianed[j]
            }
            targetCurve[i] = if (wSum > 0.0) (vSum / wSum).toFloat() else medianed[i]
        }

        // Step 3: Compute clamped EV delta scaled by user deflicker strength
        val clampedStrength = strength.coerceIn(0f, 1f)
        for (i in 0 until frameCount) {
            val ratio = (targetCurve[i] / lumas[i].coerceAtLeast(1f)).coerceIn(0.45f, 2.2f)
            val rawEv = log2(ratio)
            corrections[i] = (rawEv * clampedStrength).coerceIn(-0.85f, 0.85f)
        }

        return corrections
    }
}
