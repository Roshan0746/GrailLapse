package com.roshan.graillapse.engine

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class ExposureParams(
    val exposureNs: Long,
    val iso: Int,
    val cumulativeEvShift: Float,
    val outlierRejected: Boolean = false,
    val autoBrainTag: String = "",
    val isSpikeFrame: Boolean = false,
    val spikeReason: String = ""
)

/**
 * Fail-Proof Auto-Brain Holy Grail Exposure Engine (v5.9.0):
 * 1. 2-Frame Zebra Highlight-Clip Auto-Guard + Sun-Disc Awareness:
 *    Ignores 1-frame passing car headlights, lightning flashes, or tiny sun-disc dots.
 *    Only triggers ZEBRA GUARD when 2 consecutive frames show broad clipping
 *    (highClipPct >= 3.0% with luma >= 155, OR luma >= 205).
 * 2. Pitch-Dark Auto-Rescue (luma <= 24 & lowClipPct >= 35%):
 *    Immediately boosts exposure even in NIGHT_TO_DAY if scene suddenly darkens.
 * 3. Sustained Lighting-Shift Detector + Auto-Quarantine Flagging:
 *    Blocks 1-2 frame flashes (flags them FLASH/CLIP for Export Studio AUTO-SKIP),
 *    while recognizing 3+ consecutive frames at new brightness as a real lighting shift.
 * 4. Soft Directional Bias + 4-Gear Adaptive Stepping:
 *    - Micro (|err| < 0.35 EV): 1/16 EV invisible twilight step
 *    - Smooth (|err| < 0.85 EV): 1/10 EV
 *    - Fast Shift (|err| < 1.50 EV): 1/3 EV (1-frame cooldown)
 *    - Emergency Recovery (|err| >= 1.50 EV): 1/2 EV (1-frame cooldown)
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
    private val emaAlpha = 0.28f
    private val deadbandEv = 0.16f
    private val fineStepEv = 1f / 16f     // 0.0625 EV invisible micro-step
    private val normalStepEv = 1f / 10f   // 0.10 EV smooth twilight step
    private val fastStepEv = 1f / 3f      // 0.333 EV fast cloud/door shift
    private val rescueStepEv = 0.50f      // 0.50 EV emergency recovery
    private val zebraMaxStepEv = 0.65f    // 0.65 EV severe zebra rescue
    private val outlierRejectEv = 0.55f
    private val maxTransientSpikes = 2    // 3rd consecutive frame = real sustained shift
    private val reverseOverrideEv = 0.65f // soft bias threshold for opposite-direction rescue
    private val requiredConfirmFrames = 3
    private val requiredZebraFrames = 2   // 1-frame car headlight / lightning NEVER dips exposure!
    private val settleCooldownFrames = 2

    private var smoothedLuma: Float? = null
    private var confirmCounter: Int = 0
    private var zebraConfirmCounter: Int = 0
    private var pendingSign: Int = 0 // +1 = brighten, -1 = darken
    private var cooldownRemaining: Int = 0
    private var consecutiveOutliers: Int = 0
    private var predictiveAccumulatorEv: Float = 0f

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
    var totalOutliersRejected: Int = 0
        private set

    fun initialize(startExposureNs: Long, startIso: Int, initialEvShift: Float = 0f) {
        currentExposureNs = startExposureNs.coerceIn(effectiveMinExpNs, effectiveMaxExpNs)
        currentIso = startIso.coerceIn(effectiveBaseIso, effectiveMaxIso)
        cumulativeEvShift = initialEvShift
        smoothedLuma = null
        confirmCounter = 0
        zebraConfirmCounter = 0
        pendingSign = 0
        cooldownRemaining = 0
        consecutiveOutliers = 0
        predictiveAccumulatorEv = 0f
        totalOutliersRejected = 0
    }

    fun syncActualExposure(actualExposureNs: Long, actualIso: Int) {
        if (actualExposureNs > 0L && actualIso > 0) {
            currentExposureNs = actualExposureNs.coerceIn(effectiveMinExpNs, effectiveMaxExpNs)
            currentIso = actualIso.coerceIn(effectiveBaseIso, effectiveMaxIso)
        }
    }

    fun nudge(steps: Int): ExposureParams {
        val deltaEv = steps * (1f / 3f)
        applyEvStep(deltaEv)
        cooldownRemaining = 1
        return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift, autoBrainTag = "NUDGE")
    }

    fun onFrameMeasured(
        measuredLuma: Float,
        skyEvPerMin: Float = 0f,
        intervalSec: Float = 4f,
        highClipPct: Float = 0f,
        lowClipPct: Float = 0f
    ): ExposureParams {
        if (direction == RampDirection.NONE || measuredLuma <= 0.1f) {
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
        }

        // Wait for Camera2 pipeline to settle after a ramp step
        if (cooldownRemaining > 0) {
            cooldownRemaining -= 1
            val prev = smoothedLuma
            if (prev != null) {
                smoothedLuma = 0.35f * measuredLuma + 0.65f * prev
            }
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
        }

        // 1. 2-FRAME ZEBRA HIGHLIGHT-CLIP AUTO-GUARD + SUN-DISC AWARENESS
        // Broad white washout (not a tiny sun disc dot in a dark sky).
        // Skip on frame 1 (smoothedLuma == null) so the opening frame is never falsely quarantined.
        val isBroadOverexposure = smoothedLuma != null && (
            (highClipPct >= 3.0f && measuredLuma >= 155f) ||
                (measuredLuma >= 185f && highClipPct >= 1.2f) ||
                measuredLuma >= 205f
            )

        if (isBroadOverexposure) {
            zebraConfirmCounter += 1
            if (zebraConfirmCounter < requiredZebraFrames) {
                // First clipped frame: HOLD exposure (protects against 1-frame car headlight / lightning)
                // and flag frame as a spike candidate for Export Studio AUTO-SKIP.
                totalOutliersRejected += 1
                return ExposureParams(
                    currentExposureNs,
                    currentIso,
                    cumulativeEvShift,
                    outlierRejected = true,
                    autoBrainTag = "FLASH HOLD",
                    isSpikeFrame = true,
                    spikeReason = "CLIP"
                )
            }
            val cutEv = when {
                highClipPct >= 12f || measuredLuma >= 215f -> zebraMaxStepEv
                highClipPct >= 5f || measuredLuma >= 195f -> rescueStepEv
                else -> fastStepEv
            }
            applyEvStep(-cutEv)
            smoothedLuma = measuredLuma
            zebraConfirmCounter = 0
            consecutiveOutliers = 0
            confirmCounter = 0
            pendingSign = 0
            predictiveAccumulatorEv = 0f
            cooldownRemaining = 1
            return ExposureParams(
                currentExposureNs,
                currentIso,
                cumulativeEvShift,
                autoBrainTag = "ZEBRA GUARD"
            )
        } else {
            zebraConfirmCounter = 0
        }

        // 2. PITCH-DARK AUTO-RESCUE (prevents black frames if room/sky suddenly turns dark)
        if (measuredLuma <= 24f && lowClipPct >= 35f) {
            applyEvStep(+rescueStepEv)
            smoothedLuma = measuredLuma
            consecutiveOutliers = 0
            confirmCounter = 0
            pendingSign = 0
            predictiveAccumulatorEv = 0f
            cooldownRemaining = 1
            return ExposureParams(
                currentExposureNs,
                currentIso,
                cumulativeEvShift,
                autoBrainTag = "DARK RESCUE"
            )
        }

        // 3. SMART SUSTAINED-SHIFT DETECTOR (blocks 1-2 frame flashes, flags for quarantine, accepts 3+ frame real shift)
        val prevEma = smoothedLuma
        var shiftAccepted = false
        if (prevEma != null) {
            val spikeEv = abs(log2((measuredLuma / prevEma.coerceAtLeast(0.5f)).coerceIn(0.05f, 20f)))
            if (spikeEv > outlierRejectEv) {
                if (consecutiveOutliers < maxTransientSpikes) {
                    consecutiveOutliers += 1
                    totalOutliersRejected += 1
                    return ExposureParams(
                        currentExposureNs,
                        currentIso,
                        cumulativeEvShift,
                        outlierRejected = true,
                        autoBrainTag = "SPIKE HOLD",
                        isSpikeFrame = true,
                        spikeReason = if (measuredLuma > prevEma) "TORCH/CAR" else "SHADOW"
                    )
                } else {
                    // 3rd consecutive frame at new brightness -> real lighting shift! Snap EMA immediately.
                    smoothedLuma = measuredLuma
                    consecutiveOutliers = 0
                    shiftAccepted = true
                }
            } else {
                consecutiveOutliers = 0
            }
        }

        val ema = if (prevEma == null || shiftAccepted) {
            measuredLuma
        } else {
            emaAlpha * measuredLuma + (1f - emaAlpha) * prevEma
        }
        smoothedLuma = ema

        // Feed-forward sky rate: sky darkening (negative skyEvPerMin) means camera needs +EV
        val desiredCameraFeedForwardEv = (-skyEvPerMin) * (intervalSec.coerceIn(0.5f, 60f) / 60f)
        val alignedFeedForward = when (direction) {
            RampDirection.DAY_TO_NIGHT -> desiredCameraFeedForwardEv.coerceAtLeast(0f)
            RampDirection.NIGHT_TO_DAY -> desiredCameraFeedForwardEv.coerceAtMost(0f)
            RampDirection.AUTO -> desiredCameraFeedForwardEv
            RampDirection.NONE -> 0f
        }.coerceIn(-0.08f, 0.08f)

        val feedbackErrorEv = log2((targetLuma / ema).coerceIn(0.05f, 20f))
        val predictiveBoost = if (abs(alignedFeedForward) > 0.002f &&
            (feedbackErrorEv * alignedFeedForward >= 0f || abs(feedbackErrorEv) < deadbandEv)
        ) {
            predictiveAccumulatorEv = (predictiveAccumulatorEv + alignedFeedForward * 0.45f).coerceIn(-0.18f, 0.18f)
            predictiveAccumulatorEv
        } else {
            predictiveAccumulatorEv *= 0.5f
            0f
        }

        val combinedErrorEv = feedbackErrorEv + predictiveBoost
        val absErr = abs(combinedErrorEv)

        if (absErr < deadbandEv) {
            confirmCounter = 0
            pendingSign = 0
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
        }

        val desiredSign = if (combinedErrorEv > 0f) +1 else -1

        // 4. SOFT DIRECTIONAL BIAS (prevents tiny sunset/sunrise hunting, never traps large real shifts)
        val isReverseDayToNight = direction == RampDirection.DAY_TO_NIGHT && desiredSign < 0
        val isReverseNightToDay = direction == RampDirection.NIGHT_TO_DAY && desiredSign > 0
        if ((isReverseDayToNight || isReverseNightToDay) && absErr < reverseOverrideEv) {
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

        // 4.5. CLOUD / WEATHER-AWARE DAMPING
        // If measured brightness swings rapidly faster than expected solar rate in broad daylight/golden hour,
        // wait extra confirmation frames before ramping so passing clouds don't cause exposure pumping.
        val isRapidVsSolar = abs(skyEvPerMin) <= 0.16f && absErr in 0.20f..0.90f
        val extraCloudConfirm = if (isRapidVsSolar && !shiftAccepted) 2 else 0

        // 5. 4-GEAR ADAPTIVE STEPPING
        val neededConfirm = when {
            shiftAccepted || absErr >= 1.20f -> 1
            absErr >= 0.70f -> 2 + extraCloudConfirm.coerceAtMost(1)
            abs(skyEvPerMin) >= 0.18f && (desiredSign * alignedFeedForward > 0f) -> 2
            else -> requiredConfirmFrames + extraCloudConfirm
        }

        if (confirmCounter < neededConfirm && extraCloudConfirm > 0 && confirmCounter >= 2) {
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift, autoBrainTag = "CLOUD HOLD")
        }

        if (confirmCounter >= neededConfirm) {
            val (stepMagnitude, nextCooldown, tag) = when {
                absErr < 0.35f -> Triple(fineStepEv, settleCooldownFrames, "MICRO")
                absErr < 0.85f -> Triple(normalStepEv, settleCooldownFrames, "SMOOTH")
                absErr < 1.50f -> Triple(fastStepEv, 1, "FAST SYNC")
                else -> Triple(rescueStepEv, 1, "AUTO CATCH-UP")
            }
            applyEvStep(desiredSign * stepMagnitude)
            predictiveAccumulatorEv = 0f
            confirmCounter = 0
            cooldownRemaining = nextCooldown
            return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift, autoBrainTag = tag)
        }

        return ExposureParams(currentExposureNs, currentIso, cumulativeEvShift)
    }

    private fun applyEvStep(deltaEv: Float) {
        if (abs(deltaEv) < 1e-4f) return
        val factor = 2.0.pow(deltaEv.toDouble())
        val prevExp = currentExposureNs
        val prevIso = currentIso

        if (deltaEv > 0f) {
            val candidateExp = (currentExposureNs * factor).roundToLong()
            if (currentExposureNs < effectiveMaxExpNs) {
                if (candidateExp <= effectiveMaxExpNs) {
                    currentExposureNs = candidateExp
                } else {
                    val consumedFactor = effectiveMaxExpNs.toDouble() / currentExposureNs.toDouble()
                    val remainingFactor = factor / consumedFactor
                    currentExposureNs = effectiveMaxExpNs
                    currentIso = snapToIsoStop(
                        rawIso = (currentIso * remainingFactor).roundToInt(),
                        minIso = effectiveBaseIso,
                        maxIso = effectiveMaxIso
                    )
                }
            } else {
                currentIso = snapToIsoStop(
                    rawIso = (currentIso * factor).roundToInt(),
                    minIso = effectiveBaseIso,
                    maxIso = effectiveMaxIso
                )
            }
        } else {
            val candidateIso = (currentIso * factor).roundToInt()
            if (currentIso > effectiveBaseIso) {
                if (candidateIso >= effectiveBaseIso) {
                    currentIso = snapToIsoStop(
                        rawIso = candidateIso,
                        minIso = effectiveBaseIso,
                        maxIso = effectiveMaxIso
                    )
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

    fun onFrameMeasuredWithClipGuard(
        measuredLuma: Float,
        nightEvBias: Float,
        sunEvBias: Float,
        highClipPct: Float,
        skyEvPerMin: Float = 0f,
        intervalSec: Float = 4f,
        lowClipPct: Float = 0f
    ): ExposureParams {
        return onFrameMeasured(
            measuredLuma = measuredLuma,
            skyEvPerMin = skyEvPerMin,
            intervalSec = intervalSec,
            highClipPct = highClipPct,
            lowClipPct = lowClipPct
        )
    }

    companion object {
        val ISO_THIRD_STOPS = intArrayOf(
            50, 64, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640,
            800, 1000, 1250, 1600, 2000, 2500, 3200, 4000, 5000, 6400
        )

        fun snapToIsoStop(rawIso: Int, minIso: Int, maxIso: Int): Int {
            val clamped = rawIso.coerceIn(minIso, maxIso)
            val nearest = ISO_THIRD_STOPS
                .filter { it in minIso..maxIso }
                .minByOrNull { abs(it - clamped) }
            return nearest ?: clamped
        }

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
