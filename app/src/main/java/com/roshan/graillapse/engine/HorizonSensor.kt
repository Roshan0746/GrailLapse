package com.roshan.graillapse.engine

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Gimbal-lock-free Camera Horizon Leveler & Tripod Bump Detector.
 *
 * Uses the gravity vector projected directly onto the display-rotated screen plane:
 * - Zero gimbal lock when held upright (camera pointing at horizon) or tilted up at stars.
 * - Prefers TYPE_GRAVITY -> TYPE_ROTATION_VECTOR (gravity row) -> TYPE_ACCELEROMETER.
 * - Properly handles Surface.ROTATION_0, ROTATION_90, ROTATION_180, and ROTATION_270.
 */
class HorizonSensor(context: Context) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

    private val gravitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val rotMatrix = FloatArray(9)
    private var smoothedRollDeg = 0f
    private var baselineRollDeg: Float? = null
    private var lastRawRollDeg = 0f

    var calibrationOffsetDeg: Float = 0f
    var bumpThresholdDeg: Float = 2.2f

    private val _rollDegrees = MutableStateFlow(0f)
    val rollDegrees: StateFlow<Float> = _rollDegrees.asStateFlow()

    private val _tripodBumped = MutableStateFlow(false)
    val tripodBumped: StateFlow<Boolean> = _tripodBumped.asStateFlow()

    fun start() {
        val sensor = gravitySensor ?: rotationSensor ?: accelSensor ?: return
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    fun lockTripodBaseline() {
        baselineRollDeg = smoothedRollDeg
        _tripodBumped.value = false
    }

    fun clearTripodBaseline() {
        baselineRollDeg = null
        _tripodBumped.value = false
    }

    fun calibrateZero(): Float {
        calibrationOffsetDeg = lastRawRollDeg
        smoothedRollDeg = 0f
        _rollDegrees.value = 0f
        return calibrationOffsetDeg
    }

    fun resetCalibration() {
        calibrationOffsetDeg = 0f
    }

    @Suppress("DEPRECATION")
    private fun currentDisplayRotation(): Int {
        return runCatching {
            windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }.getOrDefault(Surface.ROTATION_0)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return

        // Extract gravity vector in device sensor coordinates (X right, Y up, Z out of screen)
        val gx: Float
        val gy: Float
        val gz: Float
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                gx = event.values[0]
                gy = event.values[1]
                gz = event.values[2]
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                // Third row of R (indices 6, 7, 8) is the world +Z (up) vector in device coords.
                // Gravity points down, so use the same sign convention as TYPE_GRAVITY (+g up).
                gx = rotMatrix[6]
                gy = rotMatrix[7]
                gz = rotMatrix[8]
            }
            else -> return
        }

        // Rotate (gx, gy) from natural portrait sensor frame into current display screen frame
        val (sx, sy) = when (currentDisplayRotation()) {
            Surface.ROTATION_90 -> -gy to gx     // Landscape-left (top of phone on left)
            Surface.ROTATION_180 -> -gx to -gy   // Upside-down portrait
            Surface.ROTATION_270 -> gy to -gx    // Landscape-right (top of phone on right)
            else -> gx to gy                     // Natural portrait
        }

        // If phone is nearly flat on a table (gravity mostly in Z), avoid wild atan2 jitter
        val planarMag = sqrt(sx * sx + sy * sy)
        val totalMag = sqrt(sx * sx + sy * sy + gz * gz).coerceAtLeast(1e-4f)
        if (planarMag / totalMag < 0.15f) {
            return
        }

        // Screen-plane angle relative to upright +Y (0° when level, +deg clockwise tilt)
        val rawDeg = Math.toDegrees(atan2(sx.toDouble(), sy.toDouble())).toFloat()
        lastRawRollDeg = rawDeg

        val adjusted = rawDeg - calibrationOffsetDeg
        // Low-pass filter for buttery smooth 120Hz spirit gauge needle
        smoothedRollDeg = smoothedRollDeg * 0.80f + adjusted * 0.20f
        _rollDegrees.value = smoothedRollDeg.coerceIn(-45f, 45f)

        val base = baselineRollDeg
        val thresh = bumpThresholdDeg
        if (base != null && thresh > 0f && abs(smoothedRollDeg - base) > thresh) {
            _tripodBumped.value = true
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
