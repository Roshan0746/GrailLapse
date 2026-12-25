package com.roshan.graillapse.engine

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import java.util.Locale

data class PreflightReport(
    val freeStorageMb: Long,
    val batteryPercent: Int,
    val thermalHeadroom: Float?,
    val ready: Boolean,
    val summary: String
)

/**
 * Lightweight hardware preflight check for storage, battery, and API 30+ thermal headroom.
 */
object HardwarePreflight {
    fun run(context: Context, store: SessionStore): PreflightReport {
        val freeMb = runCatching { store.freeStorageMb() }.getOrElse {
            runCatching {
                val stat = StatFs(context.filesDir.absolutePath)
                (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
            }.getOrDefault(0L)
        }
        val batPct = runCatching { LapseForegroundService.readBatteryPercent(context) }.getOrDefault(100)
        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val valF = pm?.getThermalHeadroom(0) ?: Float.NaN
                if (valF.isNaN() || valF < 0f) null else valF
            }.getOrNull()
        } else {
            null
        }

        val issues = mutableListOf<String>()
        if (freeMb < 1024L) issues.add("Low storage (${freeMb}MB)")
        if (batPct < 15) issues.add("Low battery ($batPct%)")
        if (headroom != null && headroom >= 0.90f) issues.add("High thermal load")

        val summary = if (issues.isEmpty()) {
            val therm = headroom?.let { String.format(Locale.US, " • TH %.0f%%", (1f - it).coerceIn(0f, 1f) * 100f) } ?: ""
            "READY • ${freeMb / 1024f.coerceAtLeast(1f)}GB • BAT $batPct%$therm"
        } else {
            issues.joinToString(" • ")
        }

        return PreflightReport(
            freeStorageMb = freeMb,
            batteryPercent = batPct,
            thermalHeadroom = headroom,
            ready = issues.isEmpty(),
            summary = summary
        )
    }
}
