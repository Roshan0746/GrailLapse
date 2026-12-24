package com.roshan.graillapse.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Size

data class CameraLensInfo(
    val cameraId: String,
    val label: String,
    val focalLengthMm: Float,
    val facing: Int,
    val minExposureNs: Long,
    val maxExposureNs: Long,
    val minIso: Int,
    val maxIso: Int,
    val minFocusDistanceDiopters: Float,
    val supportsManualSensor: Boolean,
    val supportsRaw: Boolean,
    val maxJpegSize: Size,
    val previewSize: Size,
    val sensorOrientation: Int
)

/**
 * Probes real Camera2 hardware capabilities on the device so every shutter, ISO,
 * focus, and RAW request is strictly clamped to supported sensor limits.
 */
object CapabilityProbe {

    fun probeBackLenses(context: Context): List<CameraLensInfo> {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val lenses = mutableListOf<CameraLensInfo>()

        for (id in manager.cameraIdList) {
            val chars = runCatching { manager.getCameraCharacteristics(id) }.getOrNull() ?: continue
            val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: continue
            if (facing != CameraCharacteristics.LENS_FACING_BACK) continue

            val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
            val supportsManual = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
            val supportsRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)

            val expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            val minExp = expRange?.lower ?: 100_000L
            val maxExp = expRange?.upper ?: 1_000_000_000L

            val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            val minIso = isoRange?.lower ?: 50
            val maxIso = isoRange?.upper ?: 3200

            var minFocusDist = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
            // Logical multi-cam fix (Realme/OnePlus/ColorOS): check physical sub-camera IDs for true minFocusDistance
            if (minFocusDist <= 0f && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                for (physId in chars.physicalCameraIds) {
                    val pChars = runCatching { manager.getCameraCharacteristics(physId) }.getOrNull() ?: continue
                    val pDist = pChars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
                    if (pDist > minFocusDist) minFocusDist = pDist
                }
            }
            // If lens has active AF motor modes (AUTO/CONTINUOUS), never lock out manual focus at 0f!
            if (minFocusDist <= 0f) {
                val afModes = chars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: IntArray(0)
                val hasMovingAf = afModes.any {
                    it == CameraCharacteristics.CONTROL_AF_MODE_AUTO ||
                        it == CameraCharacteristics.CONTROL_AF_MODE_CONTINUOUS_PICTURE ||
                        it == CameraCharacteristics.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                }
                if (hasMovingAf) {
                    minFocusDist = 10.0f
                }
            }
            val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            val focal = focalLengths?.firstOrNull() ?: 4.5f

            val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val jpegSizes = streamMap?.getOutputSizes(ImageFormat.JPEG).orEmpty()
            val maxJpeg = jpegSizes
                .filter { it.width <= 4096 && it.height <= 3072 }
                .maxByOrNull { it.width.toLong() * it.height.toLong() }
                ?: jpegSizes.maxByOrNull { it.width.toLong() * it.height.toLong() }
                ?: Size(1920, 1080)

            val previewSizes = streamMap?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
            val previewSize = previewSizes
                .filter { it.width in 640..1920 && it.height in 480..1080 }
                .maxByOrNull { it.width.toLong() * it.height.toLong() }
                ?: Size(1280, 720)

            val orientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90

            val label = when {
                focal < 2.9f -> "UW ${String.format("%.1f", focal)}mm"
                focal > 6.5f -> "TELE ${String.format("%.1f", focal)}mm"
                else -> "MAIN ${String.format("%.1f", focal)}mm"
            }

            lenses.add(
                CameraLensInfo(
                    cameraId = id,
                    label = label,
                    focalLengthMm = focal,
                    facing = facing,
                    minExposureNs = minExp,
                    maxExposureNs = maxExp,
                    minIso = minIso,
                    maxIso = maxIso,
                    minFocusDistanceDiopters = minFocusDist,
                    supportsManualSensor = supportsManual,
                    supportsRaw = supportsRaw,
                    maxJpegSize = maxJpeg,
                    previewSize = previewSize,
                    sensorOrientation = orientation
                )
            )
        }

        // Fallback if no back lens reported
        if (lenses.isEmpty() && manager.cameraIdList.isNotEmpty()) {
            val id = manager.cameraIdList.first()
            lenses.add(
                CameraLensInfo(
                    cameraId = id,
                    label = "CAM 0",
                    focalLengthMm = 4.5f,
                    facing = CameraCharacteristics.LENS_FACING_BACK,
                    minExposureNs = 100_000L,
                    maxExposureNs = 1_000_000_000L,
                    minIso = 50,
                    maxIso = 3200,
                    minFocusDistanceDiopters = 0f,
                    supportsManualSensor = false,
                    supportsRaw = false,
                    maxJpegSize = Size(1920, 1080),
                    previewSize = Size(1280, 720),
                    sensorOrientation = 90
                )
            )
        }

        return lenses.sortedBy { it.focalLengthMm }
    }
}
