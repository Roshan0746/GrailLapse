package com.roshan.graillapse.studio

import com.roshan.graillapse.engine.FrameMeta
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log2

/**
 * 2-Pass Holy Grail Deflicker Engine (v5.5.0 — LRTimelapse-style on-device).
 *
 * Pass 1 (Exposure-Step Boundary Compensation):
 *   Reads each frame's realized camera EV = log2((exposureNs / 1e9) * iso) and measured sky luma.
 *   Detects discrete shutter/ISO ramp step boundaries (|deltaCameraEv| > 0.03 EV) and models
 *   the true continuous scene brightness = log2(luma) - cameraEv so hardware step jumps
 *   don't pollute the smoothing window.
 *
 * Pass 2 (Rolling Median + Gaussian Reference Curve):
 *   Crushes isolated single-frame spikes (headlights, flashes) via rolling median, then fits
 *   a smooth Gaussian reference luminance curve and computes per-frame micro-exposure EV
 *   compensation (±0.85 EV clamped) for the OpenGL ES 3.0 export shader.
 */
object DeflickerAnalyzer {

    fun computeEvCorrections(
        telemetry: List<FrameMeta>,
        frameCount: Int,
        strength: Float
    ): FloatArray {
        val corrections = FloatArray(frameCount)
        if (frameCount <= 2 || telemetry.isEmpty() || strength <= 0.01f) {
            return corrections
        }

        // Build per-frame measured luma and realized camera EV
        val logLuma = FloatArray(frameCount)
        val cameraEv = FloatArray(frameCount)
        val baseExp = telemetry.firstOrNull()?.exposureNs?.coerceAtLeast(1L) ?: 10_000_000L
        val baseIso = telemetry.firstOrNull()?.iso?.coerceAtLeast(1) ?: 100
        val baseExposureProduct = (baseExp / 1_000_000_000.0) * baseIso

        for (i in 0 until frameCount) {
            val meta = telemetry.getOrNull(i)
            val luma = meta?.luma?.takeIf { it > 0.5f } ?: 100f
            logLuma[i] = log2(luma)

            val expNs = meta?.exposureNs?.takeIf { it > 0L } ?: baseExp
            val iso = meta?.iso?.takeIf { it > 0 } ?: baseIso
            val prod = (expNs / 1_000_000_000.0) * iso
            cameraEv[i] = if (prod > 0.0 && baseExposureProduct > 0.0) {
                log2(prod / baseExposureProduct).toFloat()
            } else {
                0f
            }
        }

        // Pass 1: Continuous scene brightness in EV = log2(luma) - realizedCameraEv
        // Removing discrete camera step jumps exposes true smooth twilight curve
        val sceneEv = FloatArray(frameCount) { i -> logLuma[i] - cameraEv[i] }

        // Step 1a: Rolling median (window = 9) to crush single-frame headlight/flash spikes
        val medianScene = FloatArray(frameCount)
        val halfMed = 4
        for (i in 0 until frameCount) {
            val from = (i - halfMed).coerceAtLeast(0)
            val to = (i + halfMed).coerceAtMost(frameCount - 1)
            val window = sceneEv.sliceArray(from..to).sorted()
            medianScene[i] = window[window.size / 2]
        }

        // Step 1b: Reconstruct smooth Holy Grail target luma curve in log2 space
        // Smooth both the continuous scene curve and the resulting target luma
        val sigma = 7.5
        val radius = 18
        val smoothScene = FloatArray(frameCount)
        for (i in 0 until frameCount) {
            var wSum = 0.0
            var vSum = 0.0
            val from = (i - radius).coerceAtLeast(0)
            val to = (i + radius).coerceAtMost(frameCount - 1)
            for (j in from..to) {
                val d = (j - i).toDouble()
                val w = exp(-(d * d) / (2.0 * sigma * sigma))
                wSum += w
                vSum += w * medianScene[j]
            }
            smoothScene[i] = if (wSum > 0.0) (vSum / wSum).toFloat() else medianScene[i]
        }

        // Pass 2: Smooth the camera-adjusted target log-luma to absorb step boundaries
        val rawTargetLogLuma = FloatArray(frameCount) { i -> smoothScene[i] + cameraEv[i] }
        val finalTargetLogLuma = FloatArray(frameCount)
        val stepSigma = 6.0
        val stepRadius = 14
        for (i in 0 until frameCount) {
            var wSum = 0.0
            var vSum = 0.0
            val from = (i - stepRadius).coerceAtLeast(0)
            val to = (i + stepRadius).coerceAtMost(frameCount - 1)
            for (j in from..to) {
                val d = (j - i).toDouble()
                val w = exp(-(d * d) / (2.0 * stepSigma * stepSigma))
                wSum += w
                vSum += w * rawTargetLogLuma[j]
            }
            finalTargetLogLuma[i] = if (wSum > 0.0) (vSum / wSum).toFloat() else rawTargetLogLuma[i]
        }

        // Detect step-boundary boost: give slightly stronger weight right on camera EV steps
        val clampedStrength = strength.coerceIn(0f, 1f)
        for (i in 0 until frameCount) {
            val isStepBoundary = i > 0 && abs(cameraEv[i] - cameraEv[i - 1]) > 0.03f
            val localWeight = if (isStepBoundary) (clampedStrength * 1.08f).coerceAtMost(1f) else clampedStrength
            val deltaEv = (finalTargetLogLuma[i] - logLuma[i]).coerceIn(-0.95f, 0.95f)
            corrections[i] = (deltaEv * localWeight).coerceIn(-0.85f, 0.85f)
        }

        return corrections
    }
}
