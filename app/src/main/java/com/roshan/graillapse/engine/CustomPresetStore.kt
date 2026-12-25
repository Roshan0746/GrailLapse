package com.roshan.graillapse.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class CustomPreset(
    val id: String,
    val name: String,
    val intervalMs: Long,
    val targetShots: Int,
    val startExposureNs: Long,
    val maxExposureNs: Long,
    val baseIso: Int,
    val maxIso: Int,
    val wbKelvin: Int,
    val focusDistanceDiopters: Float,
    val rampDirection: RampDirection,
    val targetLuma: Float,
    val createdAtMs: Long = System.currentTimeMillis()
)

/**
 * Persists user-saved custom presets as clean JSON inside SharedPreferences.
 * Zero external dependencies.
 */
object CustomPresetStore {
    private const val PREF_NAME = "graillapse_custom_presets"
    private const val KEY_LIST = "presets_json"

    fun list(context: Context): List<CustomPreset> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val dirName = o.optString("rampDirection", RampDirection.DAY_TO_NIGHT.name)
                    val dir = runCatching { RampDirection.valueOf(dirName) }
                        .getOrDefault(RampDirection.DAY_TO_NIGHT)
                    add(
                        CustomPreset(
                            id = o.optString("id", "c_$i"),
                            name = o.optString("name", "Saved Preset"),
                            intervalMs = o.optLong("intervalMs", 4_000L),
                            targetShots = o.optInt("targetShots", 450),
                            startExposureNs = o.optLong("startExposureNs", 4_000_000L),
                            maxExposureNs = o.optLong("maxExposureNs", 4_000_000_000L),
                            baseIso = o.optInt("baseIso", 100),
                            maxIso = o.optInt("maxIso", 1600),
                            wbKelvin = o.optInt("wbKelvin", 0),
                            focusDistanceDiopters = o.optDouble("focusDistanceDiopters", 0.0).toFloat(),
                            rampDirection = dir,
                            targetLuma = o.optDouble("targetLuma", 108.0).toFloat(),
                            createdAtMs = o.optLong("createdAtMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveCurrent(context: Context, name: String, config: SessionConfig): List<CustomPreset> {
        val cleanName = name.trim().take(28).ifEmpty { "My Preset" }
        val item = CustomPreset(
            id = "cp_${System.currentTimeMillis()}",
            name = cleanName,
            intervalMs = config.intervalMs,
            targetShots = config.targetShots,
            startExposureNs = config.startExposureNs,
            maxExposureNs = config.maxExposureNs,
            baseIso = config.baseIso,
            maxIso = config.maxIso,
            wbKelvin = config.wbKelvin,
            focusDistanceDiopters = config.focusDistanceDiopters,
            rampDirection = config.rampDirection,
            targetLuma = config.targetLuma
        )
        val next = listOf(item) + list(context)
        writeAll(context, next)
        return next
    }

    fun delete(context: Context, id: String): List<CustomPreset> {
        val next = list(context).filterNot { it.id == id }
        writeAll(context, next)
        return next
    }

    private fun writeAll(context: Context, items: List<CustomPreset>) {
        val arr = JSONArray()
        items.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("intervalMs", p.intervalMs)
                    put("targetShots", p.targetShots)
                    put("startExposureNs", p.startExposureNs)
                    put("maxExposureNs", p.maxExposureNs)
                    put("baseIso", p.baseIso)
                    put("maxIso", p.maxIso)
                    put("wbKelvin", p.wbKelvin)
                    put("focusDistanceDiopters", p.focusDistanceDiopters.toDouble())
                    put("rampDirection", p.rampDirection.name)
                    put("targetLuma", p.targetLuma.toDouble())
                    put("createdAtMs", p.createdAtMs)
                }
            )
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, arr.toString())
            .apply()
    }
}
