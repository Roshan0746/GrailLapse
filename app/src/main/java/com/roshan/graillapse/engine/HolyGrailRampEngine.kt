package com.roshan.graillapse.engine

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class ExposureParams(
    val exposureNs: Long,
    val iso: Int,
    val cumulativeEvShift: Float
)

/**
 * Closed-loop no-RAW Holy Grail exposure ramping engine (v3.7.0 Butter-Smooth Core).
 * - Actual CaptureResult readback sync so pipeline delay/rounding never drifts
 * - Outlier / single-frame spike rejection (> 0.65 EV from EMA ignored)
 * - Micro-stepping: 1/16 EV (fine), 1/10 EV (normal), 1/6 EV (max catch-up)
 * - +/- 0.18 EV hysteresis deadband + 3-frame confirmation
 * - 2-frame settle cooldown after each ramp step to prevent double-stepping
 * - Monotonic direction lock for Day->Night / Night->Day shoots
 * - Fixed-aperture priority:
 *     * Day -> Night: slow shutter first up to maxExposureNs, then raise ISO up to maxIso
 *     * Night -> Day: drop ISO first down to baseIso, then speed up shutter down to minExposureNs
 */
class HolyGrailRampEngine(
    private val minExposureNs: Long,
    private val maxExposureNs: Long,
    private val baseIso: Int,
    private val maxIso: Int,
    private val deviceMinExposureNs: Long,
    private val deviceMaxExposureNs: Long,
    private val deviceMinIso: Int,
    private val deviceMaxIso: Int,
    private val targetLuma: Float,
    private val direction: RampDirection
) {
    private val emaAlpha = 0.22f
    private val deadbandEv = 0.18f
    private val fineStepEv = 1f / 16f    // 0.0625 EV invisible micro-step
    private val normalStepEv = 1f / 10f  // 0.10 EV smooth twilight step
    private val maxStepEv = 1f / 6f      // 0.167 EV max catch-up step
    private val outlierRejectEv = 0.65f  // reject sudden headlights/flashes/birds
    private val requiredConfirmFrames = 3
    private val settleCooldownFrames = 2

    private var smoothedLuma: Float? = null
    private var confirmCounter: Int = 0
    private var pendingSign: Int = 0 // +1 = brighten, -1 = darken
    private var cooldownRemaining: Int = 0
    private var consecutiveOutliers: Int = 0

    private val effectiveMinExpNs = maxOf(minExposureNs, deviceMinExposureNs)
    private val effectiveMaxExpNs = maxOf(effectiveMinExpNs, minOf(maxExposureNs, deviceMaxExposureNs))
    private val effectiveBaseIso = maxOf(baseIso, deviceMinIso)
    private val effectiveMaxIso = maxOf(effectiveBaseIso, minOf(maxIso, deviceMaxIso))

    var currentExposureNs: Long = effectiveMinExpNs
        private set
    var currentIso: Int = effectiveBaseIso
        private set
    var cumulativeEvShift: Float = 0f
        private set

    fun initialize(startExposureNs: Long, startIso: Int) {
        currentExposureNs = startExposureNs.coerceIn(effectiveMinExpNs, effectiveMaxExpNs)
        currentIso = startIso.coerceIn(effectiveBaseIso, effectiveMaxIso)
        cumulativeEvShift = 0f
        smoothedLuma = null
        confirmCounter = 0
        pendingSign = 0
        cooldownRemaining = 0
        consecutiveOutliers = 0
    }

    /**
     * Syncs the engine with the actual hardware-reported CaptureResult exposure & ISO
     * so Camera2 quantization or delayed pipeline frames never cause drift or jumps.
     */
    fun syncActualExposure(actualExposureNs: Long, actualIso: Int) {
        if (actualExposureNs > 0L && actualIso > 0) {
            currentExposureNs = actualExposureNs.coerceIn(effectiveMinExpNs, effectiveMaxExpNs)
            currentIso = actualIso.coerceIn(effectiveBaseIso, effectiveMaxIso)
        }
    }

    /**
     * Manual live EV nudge (+1 or -1 = +/- 1/6 EV) without pausing the timelapse.
     */
    fun nudge(steps: Int): ExposureParams {
        val deltaEv = steps * maxStepEv
        applyEvStep(deltaEv)
        cooldownRemaining = settleCooldownFrames
        return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
    }

    /**
     * Evaluates the latest trimmed-mean frame luminance and returns updated exposure settings.
     */
    fun onFrameMeasured(measuredLuma: Float): ExposureParams {
        if (direction == RampDirection.NONE || measuredLuma <= 0.1f) {
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
        }

        // Wait for Camera2 pipeline to settle after a ramp step
        if (cooldownRemaining > 0) {
            cooldownRemaining -= 1
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
        }

        val prevEma = smoothedLuma
        if (prevEma != null) {
            val spikeEv = abs(log2((measuredLuma / prevEma.coerceAtLeast(0.5f)).coerceIn(0.05f, 20f)))
            if (spikeEv > outlierRejectEv && consecutiveOutliers < 3) {
                consecutiveOutliers += 1
                return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
            }
        }
        consecutiveOutliers = 0

        val ema = if (prevEma == null) measuredLuma else (emaAlpha * measuredLuma + (1f - emaAlpha) * prevEma)
        smoothedLuma = ema

        val errorEv = log2((targetLuma / ema).coerceIn(0.05f, 20f))

        // Ignore small fluctuations inside deadband
        if (abs(errorEv) < deadbandEv) {
            confirmCounter = 0
            pendingSign = 0
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
        }

        val desiredSign = if (errorEv > 0f) +1 else -1

        // Strict monotonic direction lock for smooth sunset/sunrise ramps
        if (direction == RampDirection.DAY_TO_NIGHT && desiredSign < 0) {
            confirmCounter = 0
            pendingSign = 0
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
        }
        if (direction == RampDirection.NIGHT_TO_DAY && desiredSign > 0) {
            confirmCounter = 0
            pendingSign = 0
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
        }

        if (desiredSign == pendingSign) {
            confirmCounter += 1
        } else {
            pendingSign = desiredSign
            confirmCounter = 1
        }

        if (confirmCounter >= requiredConfirmFrames) {
            val absErr = abs(errorEv)
            val stepMagnitude = when {
                absErr < 0.40f -> fineStepEv
                absErr < 0.90f -> normalStepEv
                else -> maxStepEv
            }
            applyEvStep(desiredSign * stepMagnitude)
            confirmCounter = 0
            cooldownRemaining = settleCooldownFrames
        }

        return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
    }

    private fun applyEvStep(deltaEv: Float) {
        if (abs(deltaEv) < 1e-4f) return
        val factor = 2.0.pow(deltaEv.toDouble())
        val prevExp = currentExposureNs
        val prevIso = currentIso

        if (deltaEv > 0f) {
            // Need brighter image (Day -> Night priority: Shutter first, then ISO)
            val candidateExp = (currentExposureNs * factor).roundToLong()
            if (currentExposureNs < effectiveMaxExpNs) {
                if (candidateExp <= effectiveMaxExpNs) {
                    currentExposureNs = candidateExp
                } else {
                    val consumedFactor = effectiveMaxExpNs.toDouble() / currentExposureNs.toDouble()
                    val remainingFactor = factor / consumedFactor
                    currentExposureNs = effectiveMaxExpNs
                    currentIso = (currentIso * remainingFactor).roundToInt()
                        .coerceIn(effectiveBaseIso, effectiveMaxIso)
                }
            } else {
                currentIso = (currentIso * factor).roundToInt()
                    .coerceIn(effectiveBaseIso, effectiveMaxIso)
            }
        } else {
            // Need darker image (Night -> Day priority: ISO down first, then Shutter faster)
            val candidateIso = (currentIso * factor).roundToInt()
            if (currentIso > effectiveBaseIso) {
                if (candidateIso >= effectiveBaseIso) {
                    currentIso = candidateIso
                } else {
                    val consumedFactor = effectiveBaseIso.toDouble() / currentIso.toDouble()
                    val remainingFactor = factor / consumedFactor
                    currentIso = effectiveBaseIso
                    currentExposureNs = (currentExposureNs * remainingFactor).roundToLong()
                        .coerceIn(effectiveMinExpNs, effectiveMaxExpNs)
                }
            } else {
                currentExposureNs = (currentExposureNs * factor).roundToLong()
                    .coerceIn(effectiveMinExpNs, effectiveMaxExpNs)
            }
        }

        val actualFactor = (currentExposureNs.toDouble() / prevExp.toDouble()) *
            (currentIso.toDouble() / prevIso.toDouble())
        if (actualFactor > 0.0) {
            cumulativeEvShift += log2(actualFactor).toFloat()
        }
    }

    /**
     * Dual-EV closed-loop ramp with gentle Highlight-Clip Auto-Guard.
     * If highClipPct >= 1.5f (sun/sky blowing out), pulls down smoothly (-1/6 EV)
     * with settle cooldown so highlights stay safe without abrupt flicker.
     */
    fun onFrameMeasuredWithClipGuard(
        measuredLuma: Float,
        nightEvBias: Float,
        sunEvBias: Float,
        highClipPct: Float
    ): ExposureParams {
        if (direction == RampDirection.NONE || measuredLuma <= 0.1f) {
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
        }
        if (highClipPct >= 1.5f && cooldownRemaining == 0) {
            applyEvStep(-maxStepEv)
            confirmCounter = 0
            pendingSign = 0
            cooldownRemaining = settleCooldownFrames
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
        }
        val dynamicTarget = adaptiveTargetLuma(targetLuma, measuredLuma, nightEvBias, sunEvBias)
        val errorEv = log2((dynamicTarget / measuredLuma).coerceIn(0.05f, 20f))
        if (abs(errorEv) < deadbandEv) {
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
        }
        return onFrameMeasured(measuredLuma)
    }

    companion object {
        /**
         * Blends target luminance smoothly between Night EV (bright dark-sky)
         * and Sun EV (highlight-safe sunrise/day) based on measured frame luminance.
         */
        fun adaptiveTargetLuma(
            baseTargetLuma: Float,
            measuredLuma: Float,
            nightEvBias: Float,
            sunEvBias: Float
        ): Float {
            val lightFactor = ((measuredLuma - 28f) / 140f).coerceIn(0f, 1f)
            val blendedEv = nightEvBias * (1f - lightFactor) + sunEvBias * lightFactor
            return (baseTargetLuma * 2.0.pow(blendedEv.toDouble()).toFloat()).coerceIn(40f, 195f)
        }
    }
}
