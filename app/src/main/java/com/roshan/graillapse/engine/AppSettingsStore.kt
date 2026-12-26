package com.roshan.graillapse.engine

import android.content.Context

data class AppSettings(
    val defaultStartDelaySec: Int = 3,
    val defaultCaptureRaw: Boolean = false,
    val autoLockFocusOnRec: Boolean = true,
    val autoWbRampDefault: Boolean = false,
    val cloudDampingLevel: String = "BALANCED", // LOW, BALANCED, HIGH
    val tripodBumpSensitivity: String = "MEDIUM", // OFF, LOW, MEDIUM, HIGH
    val lowBatteryStopPct: Int = 5,
    val lowStorageStopMb: Long = 400L,
    val hapticFeedbackEnabled: Boolean = true,
    val oledAutoDimSec: Int = 60, // 0 = OFF
    val defaultExportFps: Int = 60,
    val defaultExportCodec: ExportCodec = ExportCodec.H264,
    val defaultExportRes: ExportResolution = ExportResolution.FHD_1080P,
    val defaultDeflickerStrength: Float = 0.70f,
    val defaultAdaptiveBlur: Boolean = true,
    val horizonCalibrationDeg: Float = 0f,
    val skyArAzimuthOffsetDeg: Float = 0f
) {
    val bumpThresholdDeg: Float
        get() = when (tripodBumpSensitivity) {
            "OFF" -> -1f
            "LOW" -> 4.0f
            "HIGH" -> 1.2f
            else -> 2.2f
        }
}

class AppSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("graillapse_settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val codecName = prefs.getString("default_export_codec", ExportCodec.H264.name) ?: ExportCodec.H264.name
        val resName = prefs.getString("default_export_res", ExportResolution.FHD_1080P.name) ?: ExportResolution.FHD_1080P.name
        return AppSettings(
            defaultStartDelaySec = prefs.getInt("default_start_delay", 3),
            defaultCaptureRaw = prefs.getBoolean("default_capture_raw", false),
            autoLockFocusOnRec = prefs.getBoolean("auto_lock_focus_rec", true),
            autoWbRampDefault = prefs.getBoolean("auto_wb_ramp_default", false),
            cloudDampingLevel = prefs.getString("cloud_damping_level", "BALANCED") ?: "BALANCED",
            tripodBumpSensitivity = prefs.getString("tripod_bump_sens", "MEDIUM") ?: "MEDIUM",
            lowBatteryStopPct = prefs.getInt("low_battery_stop_pct", 5),
            lowStorageStopMb = prefs.getLong("low_storage_stop_mb", 400L),
            hapticFeedbackEnabled = prefs.getBoolean("haptic_feedback", true),
            oledAutoDimSec = prefs.getInt("oled_auto_dim_sec", 60),
            defaultExportFps = prefs.getInt("default_export_fps", 60),
            defaultExportCodec = runCatching { ExportCodec.valueOf(codecName) }.getOrDefault(ExportCodec.H264),
            defaultExportRes = runCatching { ExportResolution.valueOf(resName) }.getOrDefault(ExportResolution.FHD_1080P),
            defaultDeflickerStrength = prefs.getFloat("default_deflicker_strength", 0.70f),
            defaultAdaptiveBlur = prefs.getBoolean("default_adaptive_blur", true),
            horizonCalibrationDeg = prefs.getFloat("horizon_cal_deg", 0f),
            skyArAzimuthOffsetDeg = prefs.getFloat("sky_ar_azimuth_offset", 0f)
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putInt("default_start_delay", settings.defaultStartDelaySec)
            .putBoolean("default_capture_raw", settings.defaultCaptureRaw)
            .putBoolean("auto_lock_focus_rec", settings.autoLockFocusOnRec)
            .putBoolean("auto_wb_ramp_default", settings.autoWbRampDefault)
            .putString("cloud_damping_level", settings.cloudDampingLevel)
            .putString("tripod_bump_sens", settings.tripodBumpSensitivity)
            .putInt("low_battery_stop_pct", settings.lowBatteryStopPct)
            .putLong("low_storage_stop_mb", settings.lowStorageStopMb)
            .putBoolean("haptic_feedback", settings.hapticFeedbackEnabled)
            .putInt("oled_auto_dim_sec", settings.oledAutoDimSec)
            .putInt("default_export_fps", settings.defaultExportFps)
            .putString("default_export_codec", settings.defaultExportCodec.name)
            .putString("default_export_res", settings.defaultExportRes.name)
            .putFloat("default_deflicker_strength", settings.defaultDeflickerStrength)
            .putBoolean("default_adaptive_blur", settings.defaultAdaptiveBlur)
            .putFloat("horizon_cal_deg", settings.horizonCalibrationDeg)
            .putFloat("sky_ar_azimuth_offset", settings.skyArAzimuthOffsetDeg)
            .apply()
    }

    fun reset(): AppSettings {
        prefs.edit().clear().apply()
        return AppSettings()
    }
}
