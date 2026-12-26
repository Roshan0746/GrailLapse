package com.roshan.graillapse.ar

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class SkyCoord(
    val azDeg: Float,
    val altDeg: Float,
    val label: String = "",
    val timeMs: Long = 0L
)

data class BrightStarPos(
    val name: String,
    val azDeg: Float,
    val altDeg: Float,
    val colorHex: Long
)

data class SkyArScene(
    val timeMs: Long,
    val locationLabel: String,
    val sunNow: SkyCoord,
    val sunPath24h: List<SkyCoord>,
    val moonNow: SkyCoord,
    val moonPath24h: List<SkyCoord>,
    val moonIllum: Float,
    val moonPhaseAngleDeg: Float,
    val galacticCore: SkyCoord,
    val galacticPlane: List<SkyCoord>,
    val brightStars: List<BrightStarPos>,
    val sunsetTimeStr: String,
    val blueHourStr: String,
    val moonriseStr: String,
    val mwPeakStr: String
)

private data class StarCatalogEntry(
    val name: String,
    val raHours: Double,
    val decDeg: Double,
    val colorHex: Long
)

/**
 * Pure offline Meeus Astronomical Ephemeris Engine (zero network, zero external libs).
 * Computes Sun, Moon, Milky Way Galactic Core + Plane, and 12 bright J2000 stars
 * in horizontal Alt/Az coordinates (az 0..360, alt -90..+90).
 */
object AstroEphemerisEngine {

    private const val PREFS = "graillapse_sky_brain"
    private const val KEY_LAT = "cached_lat"
    private const val KEY_LON = "cached_lon"
    private const val KEY_LABEL = "cached_label"
    private const val DEFAULT_LAT = 19.1136
    private const val DEFAULT_LON = 72.8697
    private const val DEFAULT_LABEL = "MUMBAI"

    private val BRIGHT_STARS = listOf(
        StarCatalogEntry("Polaris", 2.5303, 89.264, 0xFFFFF4D6),
        StarCatalogEntry("Sirius", 6.7525, -16.716, 0xFFB8DCFF),
        StarCatalogEntry("Canopus", 6.3992, -52.696, 0xFFFFF8E8),
        StarCatalogEntry("Arcturus", 14.2610, 19.182, 0xFFFFC178),
        StarCatalogEntry("Vega", 18.6156, 38.784, 0xFFCBE4FF),
        StarCatalogEntry("Capella", 5.2781, 45.998, 0xFFFFE59E),
        StarCatalogEntry("Rigel", 5.2423, -8.202, 0xFFAAD4FF),
        StarCatalogEntry("Procyon", 7.6550, 5.225, 0xFFFFF5DB),
        StarCatalogEntry("Betelgeuse", 5.9195, 7.407, 0xFFFF9B6A),
        StarCatalogEntry("Altair", 19.8464, 8.868, 0xFFE8F1FF),
        StarCatalogEntry("Antares", 16.4901, -26.432, 0xFFFF825C),
        StarCatalogEntry("Deneb", 20.6905, 45.280, 0xFFD9EBFF)
    )

    fun readObserver(context: Context): Triple<Double, Double, String> {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lat = p.getFloat(KEY_LAT, DEFAULT_LAT.toFloat()).toDouble()
        val lon = p.getFloat(KEY_LON, DEFAULT_LON.toFloat()).toDouble()
        val lbl = p.getString(KEY_LABEL, DEFAULT_LABEL) ?: DEFAULT_LABEL
        return Triple(lat, lon, lbl)
    }

    fun computeScene(context: Context, timeMs: Long): SkyArScene {
        val (latDeg, lonDeg, locLabel) = readObserver(context)
        val sunNow = sunAltAz(timeMs, latDeg, lonDeg)
        val (moonNow, moonIllum, moonPhase) = moonAltAzAndPhase(timeMs, latDeg, lonDeg)

        val sunPath = ArrayList<SkyCoord>(49)
        val moonPath = ArrayList<SkyCoord>(49)
        val fmtHour = SimpleDateFormat("HH:mm", Locale.US)

        var sunsetMs = 0L
        var blueHourMs = 0L
        var moonriseMs = 0L
        var mwPeakMs = timeMs
        var bestMwAlt = -999f

        val startDayMs = timeMs - 12L * 3600_000L
        var prevSunAlt = sunAltAz(startDayMs, latDeg, lonDeg).altDeg
        var prevMoonAlt = moonAltAzAndPhase(startDayMs, latDeg, lonDeg).first.altDeg

        for (step in 0..48) {
            val t = startDayMs + step * 30L * 60_000L
            val label = if (step % 2 == 0) fmtHour.format(Date(t)) else ""
            val s = sunAltAz(t, latDeg, lonDeg).copy(label = label, timeMs = t)
            val m = moonAltAzAndPhase(t, latDeg, lonDeg).first.copy(label = label, timeMs = t)
            sunPath.add(s)
            moonPath.add(m)

            if (sunsetMs == 0L && prevSunAlt >= 0f && s.altDeg < 0f) sunsetMs = t
            if (blueHourMs == 0L && prevSunAlt >= -4f && s.altDeg < -4f) blueHourMs = t
            if (moonriseMs == 0L && prevMoonAlt < 0f && m.altDeg >= 0f) moonriseMs = t

            val gc = galacticCoreAltAz(t, latDeg, lonDeg)
            if (gc.altDeg > bestMwAlt) {
                bestMwAlt = gc.altDeg
                mwPeakMs = t
            }
            prevSunAlt = s.altDeg
            prevMoonAlt = m.altDeg
        }

        val core = galacticCoreAltAz(timeMs, latDeg, lonDeg).copy(label = "MW CORE", timeMs = timeMs)
        val plane = galacticPlaneAltAz(timeMs, latDeg, lonDeg)
        val stars = BRIGHT_STARS.map { star ->
            val (az, alt) = raDecToAltAz(star.raHours * 15.0, star.decDeg, timeMs, latDeg, lonDeg)
            BrightStarPos(star.name, az, alt, star.colorHex)
        }

        return SkyArScene(
            timeMs = timeMs,
            locationLabel = locLabel,
            sunNow = sunNow.copy(label = "SUN", timeMs = timeMs),
            sunPath24h = sunPath,
            moonNow = moonNow.copy(label = "MOON", timeMs = timeMs),
            moonPath24h = moonPath,
            moonIllum = moonIllum,
            moonPhaseAngleDeg = moonPhase,
            galacticCore = core,
            galacticPlane = plane,
            brightStars = stars,
            sunsetTimeStr = if (sunsetMs > 0L) fmtHour.format(Date(sunsetMs)) else "--:--",
            blueHourStr = if (blueHourMs > 0L) fmtHour.format(Date(blueHourMs)) else "--:--",
            moonriseStr = if (moonriseMs > 0L) fmtHour.format(Date(moonriseMs)) else "--:--",
            mwPeakStr = fmtHour.format(Date(mwPeakMs))
        )
    }

    private fun julianDay(timeMs: Long): Double = (timeMs / 86_400_000.0) + 2440587.5

    private fun gmstDeg(jd: Double): Double {
        val d = jd - 2451545.0
        val gmst = 280.46061837 + 360.98564736629 * d
        return ((gmst % 360.0) + 360.0) % 360.0
    }

    private fun raDecToAltAz(
        raDeg: Double,
        decDeg: Double,
        timeMs: Long,
        latDeg: Double,
        lonDeg: Double
    ): Pair<Float, Float> {
        val jd = julianDay(timeMs)
        val lstDeg = gmstDeg(jd) + lonDeg
        val haRad = Math.toRadians(((lstDeg - raDeg) % 360.0 + 360.0) % 360.0)
        val decRad = Math.toRadians(decDeg)
        val latRad = Math.toRadians(latDeg)

        val sinAlt = (sin(decRad) * sin(latRad) + cos(decRad) * cos(latRad) * cos(haRad)).coerceIn(-1.0, 1.0)
        val altRad = asin(sinAlt)
        val y = -cos(decRad) * cos(latRad) * sin(haRad)
        val x = sin(decRad) - sin(latRad) * sinAlt
        val azDeg = (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
        return azDeg.toFloat() to Math.toDegrees(altRad).toFloat()
    }

    private fun sunAltAz(timeMs: Long, latDeg: Double, lonDeg: Double): SkyCoord {
        val d = julianDay(timeMs) - 2451545.0
        val g = Math.toRadians(((357.529 + 0.98560028 * d) % 360.0 + 360.0) % 360.0)
        val q = ((280.459 + 0.98564736 * d) % 360.0 + 360.0) % 360.0
        val lSun = Math.toRadians((q + 1.915 * sin(g) + 0.020 * sin(2.0 * g)) % 360.0)
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        val raDeg = (Math.toDegrees(atan2(cos(e) * sin(lSun), cos(lSun))) + 360.0) % 360.0
        val decDeg = Math.toDegrees(asin((sin(e) * sin(lSun)).coerceIn(-1.0, 1.0)))
        val (az, alt) = raDecToAltAz(raDeg, decDeg, timeMs, latDeg, lonDeg)
        return SkyCoord(az, alt)
    }

    private fun moonAltAzAndPhase(timeMs: Long, latDeg: Double, lonDeg: Double): Triple<SkyCoord, Float, Float> {
        val d = julianDay(timeMs) - 2451545.0
        val l0 = ((218.316 + 13.176396 * d) % 360.0 + 360.0) % 360.0
        val mMoon = Math.toRadians(((134.963 + 13.064993 * d) % 360.0 + 360.0) % 360.0)
        val fMoon = Math.toRadians(((93.272 + 13.229350 * d) % 360.0 + 360.0) % 360.0)

        val lonEclDeg = l0 + 6.289 * sin(mMoon)
        val latEclRad = Math.toRadians(5.128 * sin(fMoon))
        val lonEclRad = Math.toRadians(lonEclDeg)
        val obliq = Math.toRadians(23.439 - 0.00000036 * d)

        val sinRa = sin(lonEclRad) * cos(obliq) - kotlin.math.tan(latEclRad) * sin(obliq)
        val cosRa = cos(lonEclRad)
        val raDeg = (Math.toDegrees(atan2(sinRa, cosRa)) + 360.0) % 360.0
        val decDeg = Math.toDegrees(
            asin((sin(latEclRad) * cos(obliq) + cos(latEclRad) * sin(obliq) * sin(lonEclRad)).coerceIn(-1.0, 1.0))
        )
        val (az, alt) = raDecToAltAz(raDeg, decDeg, timeMs, latDeg, lonDeg)

        // Phase angle relative to Sun longitude
        val sunG = Math.toRadians(((357.529 + 0.98560028 * d) % 360.0 + 360.0) % 360.0)
        val sunLonDeg = (280.459 + 0.98564736 * d + 1.915 * sin(sunG)) % 360.0
        val elong = ((lonEclDeg - sunLonDeg) % 360.0 + 360.0) % 360.0
        val illum = ((1.0 - cos(Math.toRadians(elong))) * 0.5).toFloat().coerceIn(0f, 1f)
        return Triple(SkyCoord(az, alt), illum, elong.toFloat())
    }

    private fun galacticCoreAltAz(timeMs: Long, latDeg: Double, lonDeg: Double): SkyCoord {
        // Sgr A*: RA = 17h45.6m (266.40°), Dec = -29°00' (-29.0°)
        val (az, alt) = raDecToAltAz(266.40, -29.0, timeMs, latDeg, lonDeg)
        return SkyCoord(az, alt)
    }

    private fun galacticPlaneAltAz(timeMs: Long, latDeg: Double, lonDeg: Double): List<SkyCoord> {
        // J2000 Galactic North Pole: alphaGP = 192.85948°, deltaGP = 27.12825°, lNCP = 122.93192°
        val alphaGp = Math.toRadians(192.85948)
        val deltaGp = Math.toRadians(27.12825)
        val lNcp = Math.toRadians(122.93192)
        val pts = ArrayList<SkyCoord>(25)

        for (lDeg in 0..360 step 15) {
            val l = Math.toRadians(lDeg.toDouble())
            // For b = 0°: sin(delta) = cos(deltaGP) * cos(lNCP - l)
            val sinDec = (cos(deltaGp) * cos(lNcp - l)).coerceIn(-1.0, 1.0)
            val decDeg = Math.toDegrees(asin(sinDec))
            val y = sin(lNcp - l)
            val x = -sin(deltaGp) * cos(lNcp - l)
            val raDeg = (Math.toDegrees(alphaGp + atan2(y, x)) + 360.0) % 360.0
            val (az, alt) = raDecToAltAz(raDeg, decDeg, timeMs, latDeg, lonDeg)
            pts.add(SkyCoord(az, alt))
        }
        return pts
    }
}
