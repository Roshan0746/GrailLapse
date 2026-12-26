package com.roshan.graillapse.ar

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.SizeF
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.sqrt

enum class MagHealth(val label: String) {
    NORMAL("NORMAL"),
    ELEVATED("ELEVATED"),
    INTERFERENCE("BIAS!")
}

data class ArOrientationState(
    val azimuthDeg: Float = 180f,
    val pitchDeg: Float = 10f,
    val rollDeg: Float = 0f,
    val magMicroTesla: Float = 45f,
    val magHealth: MagHealth = MagHealth.NORMAL,
    val gyroLocked: Boolean = false
)

/**
 * Anti-Drift Sensor Fusion for Offline Sky AR:
 * - Monitors magnetic field (µT): NORMAL (<65), ELEVATED (65..75), INTERFERENCE (>75),
 *   throttled to ~4 Hz or delta >= 1.0 µT so Compose never recomposes unnecessarily.
 * - Remaps coordinate axes dynamically for ROTATION_0 / ROTATION_90 / ROTATION_180 / ROTATION_270.
 * - Pre-lock: TYPE_ROTATION_VECTOR with shortest-angle SLERP smoothing.
 * - Post-lock: switches to TYPE_GAME_ROTATION_VECTOR (Gyro + Accel, immune to tripod metal bias)
 *   anchored seamlessly to the calibrated azimuth offset.
 */
class ArOrientationTracker(
    context: Context,
    initialAzimuthOffsetDeg: Float = 0f,
    initialDisplayRotation: Int = Surface.ROTATION_0
) : SensorEventListener {

    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gameRotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val magSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val rawRotMat = FloatArray(9)
    private val remappedRotMat = FloatArray(9)
    private val orientAngles = FloatArray(3)

    private var smoothAz = 180f
    private var smoothPitch = 10f
    private var smoothRoll = 0f
    private var hasSeed = false

    @Volatile private var displayRotation: Int = initialDisplayRotation
    @Volatile var azimuthOffsetDeg: Float = initialAzimuthOffsetDeg
    @Volatile private var gyroHoldActive: Boolean = false
    @Volatile private var gameAnchorDeltaDeg: Float = 0f
    @Volatile private var lastRawGameAzDeg: Float = 0f

    private var lastMagEmitMs: Long = 0L
    private var lastMagUt: Float = -100f
    private var lastMagHealth: MagHealth = MagHealth.NORMAL

    private val _state = MutableStateFlow(ArOrientationState())
    val state: StateFlow<ArOrientationState> = _state.asStateFlow()

    fun updateDisplayRotation(rotation: Int) {
        displayRotation = rotation
    }

    fun start() {
        rotSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gameRotSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        magSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    fun engageGyroHold(targetAzimuthDeg: Float? = null): Float {
        if (targetAzimuthDeg != null) {
            val currentTrueAz = wrap360(smoothAz)
            val delta = wrap180(targetAzimuthDeg - currentTrueAz)
            azimuthOffsetDeg = wrap180(azimuthOffsetDeg + delta)
            smoothAz = wrap360(targetAzimuthDeg)
        }
        gameAnchorDeltaDeg = wrap180(smoothAz - lastRawGameAzDeg)
        gyroHoldActive = true
        _state.value = _state.value.copy(azimuthDeg = smoothAz, gyroLocked = true)
        return azimuthOffsetDeg
    }

    fun releaseGyroHold() {
        gyroHoldActive = false
        _state.value = _state.value.copy(gyroLocked = false)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        when (event.sensor.type) {
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val uT = sqrt(x * x + y * y + z * z)
                val health = when {
                    uT > 75f -> MagHealth.INTERFERENCE
                    uT >= 65f -> MagHealth.ELEVATED
                    else -> MagHealth.NORMAL
                }
                val nowMs = System.currentTimeMillis()
                // Throttle UI emissions to ~4 Hz (250ms) OR meaningful >= 1.0 µT change / health change
                if (health != lastMagHealth ||
                    nowMs - lastMagEmitMs >= 250L ||
                    abs(uT - lastMagUt) >= 1.0f
                ) {
                    lastMagEmitMs = nowMs
                    lastMagUt = uT
                    lastMagHealth = health
                    _state.value = _state.value.copy(magMicroTesla = uT, magHealth = health)
                }
            }

            Sensor.TYPE_ROTATION_VECTOR -> {
                if (gyroHoldActive && gameRotSensor != null) return
                val (rawAz, pitch, roll) = extractCameraAngles(event.values)
                val az = wrap360(rawAz + azimuthOffsetDeg)
                updateSmoothed(az, pitch, roll)
            }

            Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                val (rawAz, pitch, roll) = extractCameraAngles(event.values)
                lastRawGameAzDeg = rawAz
                if (!gyroHoldActive) return
                val az = wrap360(rawAz + gameAnchorDeltaDeg)
                updateSmoothed(az, pitch, roll)
            }
        }
    }

    private fun extractCameraAngles(rotVec: FloatArray): Triple<Float, Float, Float> {
        SensorManager.getRotationMatrixFromVector(rawRotMat, rotVec)
        // Remap rear-camera (-Z look axis) for current display rotation
        val (worldAxisX, worldAxisY) = when (displayRotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Z to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Z
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Z to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Z
        }
        SensorManager.remapCoordinateSystem(rawRotMat, worldAxisX, worldAxisY, remappedRotMat)
        SensorManager.getOrientation(remappedRotMat, orientAngles)
        val az = wrap360(Math.toDegrees(orientAngles[0].toDouble()).toFloat())
        val pitch = (-Math.toDegrees(orientAngles[1].toDouble()).toFloat()).coerceIn(-89f, 89f)
        val roll = Math.toDegrees(orientAngles[2].toDouble()).toFloat()
        return Triple(az, pitch, roll)
    }

    private fun updateSmoothed(az: Float, pitch: Float, roll: Float) {
        if (!hasSeed) {
            smoothAz = az
            smoothPitch = pitch
            smoothRoll = roll
            hasSeed = true
        } else {
            val alpha = 0.22f
            smoothAz = wrap360(smoothAz + wrap180(az - smoothAz) * alpha)
            smoothPitch += (pitch - smoothPitch) * alpha
            smoothRoll += wrap180(roll - smoothRoll) * alpha
        }
        _state.value = _state.value.copy(
            azimuthDeg = smoothAz,
            pitchDeg = smoothPitch,
            rollDeg = smoothRoll
        )
    }

    companion object {
        fun wrap360(deg: Float): Float = ((deg % 360f) + 360f) % 360f

        fun wrap180(deg: Float): Float {
            var d = wrap360(deg)
            if (d > 180f) d -= 360f
            return d
        }

        /**
         * Queries real Camera2 horizontal & vertical FOV from focal length + physical sensor size,
         * matching portrait or landscape orientation from [displayRotation].
         * Fallback: 62°H / 48°V (portrait) or 76°H / 58°V (landscape).
         */
        fun probeCameraFov(
            context: Context,
            cameraId: String?,
            displayRotation: Int = Surface.ROTATION_0
        ): Pair<Float, Float> {
            val isLandscape = displayRotation == Surface.ROTATION_90 || displayRotation == Surface.ROTATION_270
            val fallback = if (isLandscape) 76f to 58f else 62f to 48f
            if (cameraId.isNullOrBlank()) return fallback
            return runCatching {
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val chars = cm.getCameraCharacteristics(cameraId)
                val focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
                val size: SizeF? = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                if (focal != null && focal > 0f && size != null && size.width > 0f && size.height > 0f) {
                    val shortSide = minOf(size.width, size.height)
                    val longSide = maxOf(size.width, size.height)
                    val widthSensor = if (isLandscape) longSide else shortSide
                    val heightSensor = if (isLandscape) shortSide else longSide
                    val hFov = Math.toDegrees(2.0 * atan((widthSensor / (2.0 * focal)))).toFloat().coerceIn(30f, 120f)
                    val vFov = Math.toDegrees(2.0 * atan((heightSensor / (2.0 * focal)))).toFloat().coerceIn(25f, 120f)
                    hFov to vFov
                } else {
                    fallback
                }
            }.getOrDefault(fallback)
        }
    }
}
