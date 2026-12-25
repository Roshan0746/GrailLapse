package com.roshan.graillapse.engine

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Real-time Gyro/Accelerometer horizon level & tripod bump detector.
 * Properly remaps coordinate axes for Portrait, Landscape-90, Reverse-Portrait,
 * and Reverse-Landscape using current Display rotation so the leveler line is
 * always accurate in horizontal camera rigs.
 */
class HorizonSensor(context: Context) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val rotMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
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
        val sensor = rotationSensor ?: accelSensor ?: return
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

    private fun currentDisplayRotation(): Int {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                @Suppress("DEPRECATION")
                windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
            } else {
                @Suppress("DEPRECATION")
                windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
            }
        }.getOrDefault(Surface.ROTATION_0)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        val rotation = currentDisplayRotation()

        val rawDeg = when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                val (axisX, axisY) = when (rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(rotMatrix, axisX, axisY, remappedMatrix)
                SensorManager.getOrientation(remappedMatrix, orientation)
                Math.toDegrees(orientation[2].toDouble()).toFloat()
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                val (rx, ry) = when (rotation) {
                    Surface.ROTATION_90 -> ay to -ax
                    Surface.ROTATION_180 -> -ax to -ay
                    Surface.ROTATION_270 -> -ay to ax
                    else -> ax to ay
                }
                Math.toDegrees(atan2(rx.toDouble(), ry.toDouble())).toFloat()
            }
            else -> return
        }

        lastRawRollDeg = rawDeg
        val adjusted = rawDeg - calibrationOffsetDeg

        // Low-pass filter for buttery smooth spirit gauge needle
        smoothedRollDeg = smoothedRollDeg * 0.82f + adjusted * 0.18f
        _rollDegrees.value = smoothedRollDeg.coerceIn(-45f, 45f)

        val base = baselineRollDeg
        val thresh = bumpThresholdDeg
        if (base != null && thresh > 0f && abs(smoothedRollDeg - base) > thresh) {
            _tripodBumped.value = true
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
