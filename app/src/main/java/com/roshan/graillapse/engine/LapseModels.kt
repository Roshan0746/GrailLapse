package com.roshan.graillapse.engine

import kotlin.math.roundToLong

enum class LapsePresetId(val label: String, val shortTag: String) {
    SUNSET("SUNSET", "D→N"),
    SUNRISE("SUNRISE", "N→D"),
    ASTRO("ASTRO", "NIGHT"),
    CLOUDS("CLOUDS", "DAY"),
    TRAILS("TRAILS", "CITY")
}

enum class RampDirection(val label: String) {
    NONE("Locked"),
    DAY_TO_NIGHT("Day → Night"),
    NIGHT_TO_DAY("Night → Day"),
    AUTO("Auto")
}

enum class CaptureFsmState(val displayLabel: String) {
    IDLE("READY"),
    PRE_DELAY("DELAY"),
    CAPTURING("REC"),
    PAUSED("PAUSED"),
    STOPPING("SAVING"),
    COMPLETED("DONE"),
    ERROR("ERROR")
}

enum class ExportResolution(val label: String, val shortSide: Int, val longSide: Int) {
    FHD_1080P("1080p", 1080, 1920),
    UHD_4K("4K", 2160, 3840)
}

enum class ExportCodec(val label: String, val mimeType: String) {
    H264("H.264", "video/avc"),
    HEVC("HEVC", "video/hevc")
}

enum class AspectPreset(val label: String) {
    ORIGINAL("Original"),
    RATIO_16_9("16:9"),
    RATIO_9_16("9:16")
}

enum class SpeedRampType(val label: String, val fieldGuide: String) {
    LINEAR("Linear", "Constant playback speed from start to finish."),
    EASE_IN_OUT("Ease In-Out", "Starts and ends smoothly, slightly faster in the middle."),
    FAST_MIDDLE("Fast Middle", "Slows down at start & end, speeds through the transition."),
    CUSTOM("Custom", "Uses your two keyframe weights for start, mid, and end speed.")
}

/**
 * Sky-First Fail-Proof Dual-Zone Foreground capture schedule.
 * Primary sky frames are ALWAYS Priority 1 and saved in session/frames/.
 * Optional FG frames are saved separately in session/fg/ so they can never corrupt the main shoot.
 */
enum class DualZoneFgMode(
    val shortLabel: String,
    val everyNSkyShots: Int,
    val guide: String
) {
    OFF("OFF", 0, "Sky only — zero extra shutter load."),
    START_1X("1× START", -1, "Captures 1 clean FG reference frame right at session start."),
    EVERY_15("EVERY 15", 15, "Recommended night mode (~6% load). Safe for long shoots."),
    EVERY_1("EVERY 1", 1, "Sunset/transition mode. Pairs FG every sky shot if budget allows.")
}

enum class StarTrailMode(
    val label: String,
    val guide: String
) {
    COMET("COMET", "Fading comet tail behind moving stars — cinematic motion."),
    FULL_ARC("FULL ARC", "Classic persistent max() arc across the entire night sky."),
    METEOR("METEOR", "Boosts bright transient spikes while keeping trails crisp."),
    CLEAN_PLATE("CLEAN PLATE", "Sigma-Clip stacker — erases airplane & satellite trails + denoises night sky.")
}

data class FgFrameMeta(
    val fgIndex: Int,
    val skyFrameIndex: Int,
    val timestampNs: Long,
    val exposureNs: Long,
    val iso: Int,
    val fileName: String
)

data class LapsePreset(
    val id: LapsePresetId,
    val name: String,
    val fieldGuide: String,
    val intervalMs: Long,
    val targetShots: Int,
    val rampDirection: RampDirection,
    val startExposureNs: Long,
    val minExposureNs: Long,
    val maxExposureNs: Long,
    val baseIso: Int,
    val maxIso: Int,
    val targetLuma: Float,
    val focusInfinity: Boolean,
    val captureRawWhenSupported: Boolean,
    val suggestedTrailWeight: Float,
    val suggestedDeflickerStrength: Float
)

data class SessionConfig(
    val sessionId: String,
    val sessionName: String,
    val presetId: LapsePresetId,
    val cameraId: String,
    val rampDirection: RampDirection,
    val intervalMs: Long,
    val targetShots: Int, // 0 means unlimited until manual stop
    val startDelaySec: Int,
    val startExposureNs: Long,
    val minExposureNs: Long,
    val maxExposureNs: Long,
    val baseIso: Int,
    val maxIso: Int,
    val targetLuma: Float,
    val focusDistanceDiopters: Float, // 0f = infinity
    val awbLocked: Boolean,
    val wbKelvin: Int = 0,
    val captureRaw: Boolean,
    val jpegQuality: Int = 95,
    val evNudgeSteps: Int = 0, // 1 step = 1/3 EV
    val nightEvBias: Float = 0.7f, // Dual-EV bright night target (-1.5..+1.5 EV)
    val sunEvBias: Float = -0.7f,  // Dual-EV highlight-safe sunrise/day target (-1.5..+1.5 EV)
    val fgMode: DualZoneFgMode = DualZoneFgMode.OFF,
    val autoWbRamp: Boolean = false // Solar elevation driven smooth Kelvin WB ramp
)

data class ResumeCheckpoint(
    val config: SessionConfig,
    val nextFrameIndex: Int,
    val lastExposureNs: Long,
    val lastIso: Int,
    val lastWbKelvin: Int,
    val lastEvShift: Float
)

data class FrameMeta(
    val index: Int,
    val fileName: String,
    val timestampNs: Long,
    val exposureNs: Long,
    val iso: Int,
    val luma: Float,
    val evShift: Float
)

data class DeflickerKeyframe(
    val position: Float, // 0f..1f normalized timeline position
    val evOffset: Float  // -1.2f..+1.2f EV trim offset
)

data class RuntimeState(
    val fsmState: CaptureFsmState = CaptureFsmState.IDLE,
    val sessionId: String? = null,
    val shotsCaptured: Int = 0,
    val targetShots: Int = 300,
    val delayRemainingSec: Int = 0,
    val currentExposureNs: Long = 10_000_000L,
    val currentIso: Int = 100,
    val currentLuma: Float = 0f,
    val cumulativeEvShift: Float = 0f,
    val evNudgeSteps: Int = 0,
    val effectiveIntervalMs: Long = 3_000L,
    val lateCount: Int = 0,
    val nextShotInMs: Long = 0L,
    val elapsedMs: Long = 0L,
    val batteryPercent: Int = 100,
    val batteryTempC: Float = 0f,
    val isCharging: Boolean = false,
    val chargerDropped: Boolean = false,
    val freeStorageMb: Long = 0L,
    val lumaHistory: List<Float> = emptyList(),
    val evHistory: List<Float> = emptyList(),
    val shutterHistory: List<Float> = emptyList(),
    val isoHistory: List<Float> = emptyList(),
    val outliersRejected: Int = 0,
    val predictiveEvRate: Float = 0f,
    val currentWbKelvin: Int = 0,
    val fgShotsCaptured: Int = 0,
    val fgGuardNote: String = "",
    val latestFramePath: String = "",
    val spikeFramesCount: Int = 0,
    val statusMessage: String = "Ready to lock focus and start."
)

data class SessionSummary(
    val sessionId: String,
    val name: String,
    val presetId: LapsePresetId,
    val frameCount: Int,
    val targetShots: Int,
    val intervalMs: Long,
    val createdAtMs: Long,
    val folderPath: String,
    val thumbnailPath: String?,
    val completed: Boolean,
    val isExternal: Boolean = false,
    val cameraModel: String = "",
    val defectCount: Int = 0
) {
    val estimated60FpsDurationSec: Float get() = frameCount / 60f
    val estimated30FpsDurationSec: Float get() = frameCount / 30f
}

data class ExportSettings(
    val fps: Int = 60,
    val resolution: ExportResolution = ExportResolution.FHD_1080P,
    val codec: ExportCodec = ExportCodec.H264,
    val bitrateMbps: Int = 28,
    val deflickerStrength: Float = 0.70f,
    val deflickerKeyframes: List<DeflickerKeyframe> = emptyList(),
    val motionBlurTrail: Float = 0.45f,
    val adaptiveMotionBlur: Boolean = true,    // Scale ND blur weight dynamically with speed-ramp velocity
    val softwareNdLinearBlend: Boolean = true, // Gamma-linearized GPU Software ND-Filter blend
    val stabilizeWindShake: Boolean = false,   // Tripod Wind-Shake Micro-Stabilizer pass
    val starTrailLightenBlend: Boolean = false,
    val aspectPreset: AspectPreset = AspectPreset.RATIO_16_9,
    val speedRampType: SpeedRampType = SpeedRampType.LINEAR,
    val customStartSpeed: Float = 0.6f,
    val customMidSpeed: Float = 1.6f,
    val customEndSpeed: Float = 0.7f,
    val exposureTrimEv: Float = 0f,
    val contrast: Float = 1.06f,
    val warmth: Float = 0.04f,
    val sharpen: Float = 0.18f,
    val vignette: Float = 0.12f,
    val kenBurnsZoom: Float = 0.0f, // 0..0.15 smooth zoom across clip
    // 3D .cube LUT import
    val lutPath: String? = null,
    val lutName: String? = null,
    val lutStrength: Float = 0.85f,
    // Dual-Zone FG Blend (Video Tab)
    val dualZoneFgBlend: Boolean = false,
    val dualZoneHorizon: Float = 0.66f, // 0.35..0.85 normalized Y split from top
    // Dedicated Star Trail Studio (Star Trail Tab)
    val starTrailMode: StarTrailMode = StarTrailMode.COMET,
    val starTrailFps: Int = 30,
    val starSpeedMult: Float = 1.0f, // 0.5x..4.0x playback speed
    val cometTailLength: Float = 0.72f, // 0.20..0.98 fade persistence
    val starBrightnessCutoff: Float = 0.16f, // 0.0..0.60 noise/light-pollution floor
    val starTrimStart: Int = 0, // skip bad starting frames
    val starSoftFgMask: Boolean = true, // softly lock ground below horizon
    val skipSpikeFrames: Boolean = true // auto-skip quarantined car/torch/flash spike frames
)

data class ExportProgress(
    val running: Boolean = false,
    val completed: Boolean = false,
    val cancelled: Boolean = false,
    val currentOutputFrame: Int = 0,
    val totalOutputFrames: Int = 0,
    val statusText: String = "",
    val outputUriString: String? = null,
    val errorMessage: String? = null
) {
    val fraction: Float
        get() = if (totalOutputFrames <= 0) 0f
        else (currentOutputFrame.toFloat() / totalOutputFrames).coerceIn(0f, 1f)
}

object ExposureFormat {
    fun formatShutter(exposureNs: Long): String {
        val sec = exposureNs / 1_000_000_000.0
        return when {
            sec >= 1.0 -> String.format("%.1fs", sec)
            sec >= 0.25 -> String.format("%.2fs", sec)
            exposureNs <= 0L -> "1/100"
            else -> {
                val denom = (1_000_000_000.0 / exposureNs).roundToLong().coerceAtLeast(1L)
                "1/$denom"
            }
        }
    }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
        else String.format("%02d:%02d", m, s)
    }

    fun formatEv(ev: Float): String {
        val rounded = if (kotlin.math.abs(ev) < 0.05f) 0f else ev
        return String.format("%+.1f EV", rounded)
    }
}
