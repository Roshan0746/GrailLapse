package com.roshan.graillapse.engine

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Real-time Gyro/Accelerometer horizon level & tripod bump detector.
 * Uses TYPE_ROTATION_VECTOR when available, falling back to TYPE_ACCELEROMETER.
 */
class HorizonSensor(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val rotMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private var smoothedRollDeg = 0f
    private var baselineRollDeg: Float? = null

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

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        val rawDeg = when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                SensorManager.getOrientation(rotMatrix, orientation)
                Math.toDegrees(orientation[2].toDouble()).toFloat()
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
            }
            else -> return
        }

        // Low-pass filter for buttery smooth spirit gauge needle
        smoothedRollDeg = smoothedRollDeg * 0.82f + rawDeg * 0.18f
        _rollDegrees.value = smoothedRollDeg.coerceIn(-45f, 45f)

        val base = baselineRollDeg
        if (base != null && abs(smoothedRollDeg - base) > 2.2f) {
            _tripodBumped.value = true
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
