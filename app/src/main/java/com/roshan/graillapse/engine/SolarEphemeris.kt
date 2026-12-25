package com.roshan.graillapse.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SkyPhase(
    val label: String,
    val rampTag: String,
    val evRatePerMin: Float,
    val colorHex: Long
) {
    DAY("DAY TIME", "LOCKED", 0.02f, 0xFFF59E0B),
    GOLDEN("GOLDEN HR", "FAST D→N", 0.14f, 0xFFEA580C),
    TWILIGHT("SUNSET / TWI", "ADAPTIVE", 0.24f, 0xFFD62218),
    BLUE_HOUR("BLUE HR", "FG AUTO", 0.20f, 0xFF38BDF8),
    NAUTICAL("NAUTICAL", "SMOOTH", 0.09f, 0xFF6366F1),
    ASTRO("ASTRO TWI", "SLOW", 0.03f, 0xFF818CF8),
    DARK_NIGHT("DARK NIGHT", "ASTRO LOCK", 0.01f, 0xFF22C55E)
}

data class SkyEvent(
    val minuteOfDay: Int,
    val name: String,
    val subtitle: String,
    val colorHex: Long,
    val key: String
)

data class SkySnapshot(
    val locationLabel: String,
    val nowMinutes: Int,
    val sunElevationDeg: Double,
    val phase: SkyPhase,
    val nextEvent: SkyEvent,
    val afterNextEvent: SkyEvent,
    val minsToNextEvent: Int,
    val moonIllumPct: Double,
    val moonPhaseName: String,
    val moonRiseMin: Int,
    val moonSetMin: Int,
    val darkSkyIdeal: Boolean,
    val shootScoreLabel: String,
    val shootScoreSub: String,
    val darkSummary: String,
    val events: List<SkyEvent>,
    val sunCurveDeg: List<Float>,
    val moonCurveDeg: List<Float>
) {
    val countdownShort: String
        get() = if (minsToNextEvent >= 60) {
            "${minsToNextEvent / 60}h ${minsToNextEvent % 60}m"
        } else {
            "${minsToNextEvent}m"
        }

    val sunElevText: String
        get() = String.format(Locale.US, "%s%.1f°", if (sunElevationDeg >= 0.0) "+" else "", sunElevationDeg)
}

/**
 * Pure offline Solar & Lunar Ephemeris Engine (zero internet, zero API keys).
 * Uses NOAA solar geometry + synodic lunar approximation + cached last-known GPS.
 */
object SolarEphemeris {
    private const val PREFS = "graillapse_sky_brain"
    private const val KEY_LAT = "cached_lat"
    private const val KEY_LON = "cached_lon"
    private const val KEY_LABEL = "cached_label"

    // Safe fallback (Mumbai) if location permission is denied or unavailable
    private const val DEFAULT_LAT = 19.1136
    private const val DEFAULT_LON = 72.8697
    private const val DEFAULT_LABEL = "MUMBAI"

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    fun refreshLocationAndCompute(
        context: Context,
        onResult: (snapshot: SkySnapshot, gotFreshFix: Boolean) -> Unit
    ) {
        if (!hasLocationPermission(context)) {
            onResult(computeNow(context), false)
            return
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            onResult(computeNow(context), false)
            return
        }
        val provider = when {
            runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                LocationManager.GPS_PROVIDER
            runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                LocationManager.NETWORK_PROVIDER
            else -> null
        }
        if (provider == null) {
            onResult(computeNow(context), false)
            return
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun saveAndReply(loc: Location?) {
            if (loc != null) {
                val lbl = String.format(Locale.US, "%.2f°N %.1f°E", loc.latitude, loc.longitude)
                prefs.edit()
                    .putFloat(KEY_LAT, loc.latitude.toFloat())
                    .putFloat(KEY_LON, loc.longitude.toFloat())
                    .putString(KEY_LABEL, lbl)
                    .apply()
                onResult(computeNow(context), true)
            } else {
                onResult(computeNow(context), false)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sig = CancellationSignal()
            runCatching {
                lm.getCurrentLocation(provider, sig, ContextCompat.getMainExecutor(context)) { loc ->
                    saveAndReply(loc)
                }
            }.onFailure {
                onResult(computeNow(context), false)
            }
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(
                    provider,
                    object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            saveAndReply(location)
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                        override fun onProviderEnabled(provider: String) = Unit
                        override fun onProviderDisabled(provider: String) = Unit
                    },
                    Looper.getMainLooper()
                )
            }.onFailure {
                onResult(computeNow(context), false)
            }
        }
    }

    fun computeNow(context: Context): SkySnapshot {
        val (lat, lon, label) = resolveCachedLocation(context)
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val tzOffsetHours = TimeZone.getDefault().getOffset(cal.timeInMillis) / 3_600_000.0
        return computeFor(year, month, day, nowMin, lat, lon, tzOffsetHours, label)
    }

    private fun resolveCachedLocation(context: Context): Triple<Double, Double, String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Best-effort read of last known location without starting GPS radio (zero battery drain)
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val loc = runCatching {
            lm?.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        }.getOrNull()
        if (loc != null) {
            val lbl = String.format(Locale.US, "%.1f°N", loc.latitude)
            prefs.edit()
                .putFloat(KEY_LAT, loc.latitude.toFloat())
                .putFloat(KEY_LON, loc.longitude.toFloat())
                .putString(KEY_LABEL, lbl)
                .apply()
            return Triple(loc.latitude, loc.longitude, lbl)
        }
        val savedLat = prefs.getFloat(KEY_LAT, Float.NaN)
        val savedLon = prefs.getFloat(KEY_LON, Float.NaN)
        if (!savedLat.isNaN() && !savedLon.isNaN()) {
            return Triple(
                savedLat.toDouble(),
                savedLon.toDouble(),
                prefs.getString(KEY_LABEL, "LOCAL") ?: "LOCAL"
            )
        }
        return Triple(DEFAULT_LAT, DEFAULT_LON, DEFAULT_LABEL)
    }

    private fun computeFor(
        year: Int,
        month: Int,
        day: Int,
        nowMin: Int,
        latDeg: Double,
        lonDeg: Double,
        tzHours: Double,
        label: String
    ): SkySnapshot {
        val cal = Calendar.getInstance().apply {
            set(year, month - 1, day, 12, 0, 0)
        }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val curElev = sunElevation(dayOfYear, nowMin.toDouble(), latDeg, lonDeg, tzHours)
        val phase = classifyPhase(curElev)

        // Moon synodic phase approximation relative to known New Moon epoch (2000-01-06 18:14 UTC)
        val daysSinceEpoch = (cal.timeInMillis - 947182440000L) / 86_400_000.0
        val synodic = 29.53058867
        val age = ((daysSinceEpoch % synodic) + synodic) % synodic
        val frac = (1.0 - cos(2.0 * PI * (age / synodic))) / 2.0
        val moonIllumPct = (frac * 100.0).coerceIn(0.0, 100.0)
        val moonPhaseName = when {
            age < 1.8 || age > 27.7 -> "New Moon"
            age < 7.0 -> "Waxing Crescent"
            age < 8.5 -> "First Quarter"
            age < 13.8 -> "Waxing Gibbous"
            age < 15.8 -> "Full Moon"
            age < 21.1 -> "Waning Gibbous"
            age < 22.8 -> "Last Quarter"
            else -> "Waning Crescent"
        }

        // Approximate Moonrise / Moonset shifted by lunar age relative to solar noon
        val moonRiseMin = (((6 * 60) + (age / synodic) * 1440.0).roundToInt() % 1440 + 1440) % 1440
        val moonSetMin = (moonRiseMin + 12 * 60) % 1440

        val events = findCrossings(dayOfYear, latDeg, lonDeg, tzHours, moonRiseMin, moonSetMin, moonPhaseName, moonIllumPct)
        val nextIdx = events.indexOfFirst { it.minuteOfDay > nowMin }
        val nextEv = if (nextIdx >= 0) events[nextIdx] else events.first()
        val afterEv = if (nextIdx >= 0) events[(nextIdx + 1) % events.size] else events.getOrElse(1) { nextEv }
        val minsToNext = if (nextEv.minuteOfDay > nowMin) {
            nextEv.minuteOfDay - nowMin
        } else {
            1440 - nowMin + nextEv.minuteOfDay
        }

        val darkSkyIdeal = moonIllumPct <= 25.0
        val scoreLabel = if (darkSkyIdeal) "DARK SKY IDEAL" else "SUNSET / BLUE HR"
        val scoreSub = if (darkSkyIdeal) {
            "Milky Way & Star Trail optimal"
        } else {
            "Bright moon ${moonIllumPct.roundToInt()}% washes stars"
        }
        val darkSummary = if (darkSkyIdeal) {
            "True Dark: Full night (Moon ${moonIllumPct.roundToInt()}%)"
        } else {
            "True Dark: Short (Moon ↑${format12Short(moonRiseMin)})"
        }

        val sunCurve = ArrayList<Float>(49)
        val moonCurve = ArrayList<Float>(49)
        for (m in 0..1440 step 30) {
            sunCurve.add(sunElevation(dayOfYear, m.toDouble(), latDeg, lonDeg, tzHours).toFloat())
            moonCurve.add(moonElevationApprox(moonRiseMin, moonSetMin, m))
        }

        return SkySnapshot(
            locationLabel = label,
            nowMinutes = nowMin,
            sunElevationDeg = curElev,
            phase = phase,
            nextEvent = nextEv,
            afterNextEvent = afterEv,
            minsToNextEvent = minsToNext,
            moonIllumPct = moonIllumPct,
            moonPhaseName = moonPhaseName,
            moonRiseMin = moonRiseMin,
            moonSetMin = moonSetMin,
            darkSkyIdeal = darkSkyIdeal,
            shootScoreLabel = scoreLabel,
            shootScoreSub = scoreSub,
            darkSummary = darkSummary,
            events = events,
            sunCurveDeg = sunCurve,
            moonCurveDeg = moonCurve
        )
    }

    private fun sunElevation(
        dayOfYear: Int,
        localMinutes: Double,
        latDeg: Double,
        lonDeg: Double,
        tzHours: Double
    ): Double {
        val hour = localMinutes / 60.0
        val gamma = (2.0 * PI / 365.0) * (dayOfYear - 1 + (hour - 12.0) / 24.0)
        val eqTime = 229.18 * (
            0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma) -
                0.014615 * cos(2.0 * gamma) - 0.040849 * sin(2.0 * gamma)
            )
        val decl = 0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma) -
            0.006758 * cos(2.0 * gamma) + 0.000907 * sin(2.0 * gamma) -
            0.002697 * cos(3.0 * gamma) + 0.00148 * sin(3.0 * gamma)
        val timeOffset = eqTime + 4.0 * lonDeg - 60.0 * tzHours
        val tst = localMinutes + timeOffset
        val ha = ((tst / 4.0) - 180.0) * PI / 180.0
        val lat = latDeg * PI / 180.0
        val cosZ = (sin(lat) * sin(decl) + cos(lat) * cos(decl) * cos(ha)).coerceIn(-1.0, 1.0)
        return 90.0 - (acos(cosZ) * 180.0 / PI)
    }

    private fun moonElevationApprox(riseMin: Int, setMin: Int, m: Int): Float {
        val up = if (riseMin < setMin) m in riseMin..setMin else (m >= riseMin || m <= setMin)
        return if (up) {
            val span = (if (riseMin < setMin) setMin - riseMin else 1440 - riseMin + setMin).coerceAtLeast(1)
            val elapsed = if (m >= riseMin) m - riseMin else 1440 - riseMin + m
            (60.0 * sin((elapsed.toDouble() / span) * PI)).toFloat()
        } else {
            val span = (if (riseMin < setMin) 1440 - setMin + riseMin else riseMin - setMin).coerceAtLeast(1)
            val elapsed = if (riseMin < setMin) {
                if (m >= setMin) m - setMin else 1440 - setMin + m
            } else {
                m - setMin
            }
            (-50.0 * sin((elapsed.toDouble() / span) * PI)).toFloat()
        }
    }

    private fun classifyPhase(elev: Double): SkyPhase = when {
        elev >= 6.0 -> SkyPhase.DAY
        elev >= 0.0 -> SkyPhase.GOLDEN
        elev >= -4.0 -> SkyPhase.TWILIGHT
        elev >= -6.0 -> SkyPhase.BLUE_HOUR
        elev >= -12.0 -> SkyPhase.NAUTICAL
        elev >= -18.0 -> SkyPhase.ASTRO
        else -> SkyPhase.DARK_NIGHT
    }

    private fun findCrossings(
        dayOfYear: Int,
        latDeg: Double,
        lonDeg: Double,
        tzHours: Double,
        moonRiseMin: Int,
        moonSetMin: Int,
        moonPhaseName: String,
        moonIllumPct: Double
    ): List<SkyEvent> {
        data class Target(val elev: Double, val rN: String, val rS: String, val sN: String, val sS: String, val c: Long)
        val targets = listOf(
            Target(-18.0, "Astro twilight", "Night ends • stars fade", "Night time", "Full darkness begins", 0xFF6366F1),
            Target(-12.0, "Nautical twilight", "Horizon faintly visible", "Astro twilight", "Deep blue fades to dark", 0xFF3B82F6),
            Target(-6.0, "Blue hour", "Best dawn FG window", "Nautical twilight", "Blue hour ends", 0xFF38BDF8),
            Target(-4.0, "Golden hour", "Warm light rising", "Blue hour", "Best dusk FG window", 0xFFEA580C),
            Target(0.0, "Sunrise", "Sun crosses horizon", "Sunset", "Civil twilight begins", 0xFFD62218),
            Target(6.0, "Day time", "Golden hour ends", "Golden hour", "Warm low-angle light", 0xFFF59E0B)
        )
        val list = mutableListOf<SkyEvent>()
        var prev = sunElevation(dayOfYear, 0.0, latDeg, lonDeg, tzHours)
        var m = 2
        while (m <= 1440) {
            val cur = sunElevation(dayOfYear, m.toDouble(), latDeg, lonDeg, tzHours)
            for (t in targets) {
                if (prev < t.elev && cur >= t.elev) {
                    list.add(SkyEvent(m % 1440, t.rN, t.rS, t.c, "R${t.elev.toInt()}"))
                } else if (prev >= t.elev && cur < t.elev) {
                    list.add(SkyEvent(m % 1440, t.sN, t.sS, t.c, "S${t.elev.toInt()}"))
                }
            }
            prev = cur
            m += 2
        }
        val pct = moonIllumPct.roundToInt()
        list.add(SkyEvent(moonSetMin, "Moonset", "$moonPhaseName ($pct%)", 0xFF9CA3AF, "MSET"))
        list.add(SkyEvent(moonRiseMin, "Moonrise", "$moonPhaseName ($pct%)", 0xFF9CA3AF, "MRISE"))
        return list.sortedBy { it.minuteOfDay }
    }

    fun format12(mins: Int): String {
        val m = ((mins % 1440) + 1440) % 1440
        val h24 = m / 60
        val mm = m % 60
        val ap = if (h24 >= 12) "pm" else "am"
        val h12 = if (h24 % 12 == 0) 12 else h24 % 12
        return String.format(Locale.US, "%d:%02d %s", h12, mm, ap)
    }

    fun format12Short(mins: Int): String {
        val m = ((mins % 1440) + 1440) % 1440
        val h24 = m / 60
        val mm = m % 60
        val ap = if (h24 >= 12) "p" else "a"
        val h12 = if (h24 % 12 == 0) 12 else h24 % 12
        return String.format(Locale.US, "%d:%02d%s", h12, mm, ap)
    }

    /**
     * Smooth cinematic White Balance (Kelvin) curve driven by sun elevation angle.
     * Prevents jarring AWB jumps while transitioning gracefully through
     * Daylight (5600K) → Golden Hour (4700K) → Sunset (3600K) → Blue Hour (4400K) → Night (3900K).
     */
    fun recommendedWbKelvin(sunElevationDeg: Double): Int {
        val stops = listOf(
            -18.0 to 3800.0,
            -12.0 to 4000.0,
            -6.0 to 4500.0,
            -3.0 to 4100.0,
            0.0 to 3500.0,
            3.0 to 4300.0,
            6.0 to 5000.0,
            15.0 to 5600.0
        )
        if (sunElevationDeg <= stops.first().first) return stops.first().second.roundToInt()
        if (sunElevationDeg >= stops.last().first) return stops.last().second.roundToInt()
        for (i in 0 until stops.lastIndex) {
            val (e0, k0) = stops[i]
            val (e1, k1) = stops[i + 1]
            if (sunElevationDeg in e0..e1) {
                val t = ((sunElevationDeg - e0) / (e1 - e0)).coerceIn(0.0, 1.0)
                // Smoothstep interpolation for invisible frame-to-frame WB transitions
                val s = t * t * (3.0 - 2.0 * t)
                val kelvin = k0 + (k1 - k0) * s
                // Quantize to 25K steps to avoid noisy Camera2 matrix churn
                return ((kelvin / 25.0).roundToInt() * 25).coerceIn(2500, 9000)
            }
        }
        return 5200
    }
}
