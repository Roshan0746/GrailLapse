package com.roshan.graillapse.engine

import android.content.Context
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThermalStateLevel(val label: String, val shouldDimPreview: Boolean) {
    COOL("COOL", false),
    WARM("WARM", false),
    HOT("HOT — DIMMING", true),
    CRITICAL("CRITICAL — PAUSE", true)
}

/**
 * Monitors Android PowerManager thermal status (API 29+) so long sunset/4K shoots
 * automatically advise dimming/power-saving before the phone throttles or kills Camera2.
 */
class ThermalGuard(context: Context) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val _thermalLevel = MutableStateFlow(ThermalStateLevel.COOL)
    val thermalLevel: StateFlow<ThermalStateLevel> = _thermalLevel.asStateFlow()

    private val listener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        PowerManager.OnThermalStatusChangedListener { status ->
            _thermalLevel.value = mapStatus(status)
        }
    } else null

    fun start() {
        val activeListener = listener ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                _thermalLevel.value = mapStatus(powerManager.currentThermalStatus)
                powerManager.addThermalStatusListener(activeListener)
            }
        }
    }

    fun stop() {
        val activeListener = listener ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { powerManager.removeThermalStatusListener(activeListener) }
        }
    }

    private fun mapStatus(status: Int): ThermalStateLevel = when {
        status >= PowerManager.THERMAL_STATUS_CRITICAL -> ThermalStateLevel.CRITICAL
        status >= PowerManager.THERMAL_STATUS_SEVERE -> ThermalStateLevel.HOT
        status >= PowerManager.THERMAL_STATUS_MODERATE -> ThermalStateLevel.WARM
        else -> ThermalStateLevel.COOL
    }
}
