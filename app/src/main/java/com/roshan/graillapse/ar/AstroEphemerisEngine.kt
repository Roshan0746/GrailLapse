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

data class GalacticRibbonPoint(
    val galacticLonDeg: Float,
    val center: SkyCoord,
    val northEdge: SkyCoord,
    val southEdge: SkyCoord,
    val halfWidthDeg: Float
)

data class HorizonCrossing(
    val label: String,
    val azDeg: Float,
    val timeStr: String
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
    val sunCrossings: List<HorizonCrossing>,
    val moonNow: SkyCoord,
    val moonPath24h: List<SkyCoord>,
    val moonCrossings: List<HorizonCrossing>,
    val moonIllum: Float,
    val moonPhaseAngleDeg: Float,
    val moonAngularDiamDeg: Float,
    val moonDistKm: Float,
    val galacticCore: SkyCoord,
    val galacticPlane: List<SkyCoord>,
    val galacticRibbon: List<GalacticRibbonPoint>,
    val galacticCorePath24h: List<SkyCoord>,
    val galacticCoreCrossings: List<HorizonCrossing>,
    val decCircles: Map<Int, List<SkyCoord>>,
    val raMeridians: Map<Int, List<SkyCoord>>,
    val northCelestialPole: SkyCoord,
    val southCelestialPole: SkyCoord,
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
 * Pure offline high-precision Astronomical Ephemeris Engine (zero network, zero external libs).
 *
 * Ephemeris equations adapted from Jean Meeus ("Astronomical Algorithms", 2nd ed.) and
 * cross-checked against cosinekitty/astronomy (MIT License, Copyright (c) 2019-2025 Don Cross).
 *
 * Precision target: ~±1 arcminute for Sun, Moon (topocentric + parallax + refraction),
 * twilight transitions, phase illumination, Milky Way Galactic Core + Plane, and J2000 stars.
 *
 * MIT License (adapted equations reference):
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software
 * and associated documentation files (the "Software"), to deal in the Software without restriction,
 * including without limitation the rights to use, copy, modify, merge, publish, distribute,
 * sublicense, and/or sell copies of the Software.
 */
object AstroEphemerisEngine {

    private const val PREFS = "graillapse_sky_brain"
    private const val KEY_LAT = "cached_lat"
    private const val KEY_LON = "cached_lon"
    private const val KEY_LABEL = "cached_label"
    private const val DEFAULT_LAT = 19.1136
    private const val DEFAULT_LON = 72.8697
    private const val DEFAULT_LABEL = "MUMBAI"
    private const val EARTH_RADIUS_KM = 6378.14
    private const val MOON_RADIUS_KM = 1737.4

    private val BRIGHT_STARS = listOf(
        StarCatalogEntry("Polaris", 2.530301, 89.26411, 0xFFFFF4D6),
        StarCatalogEntry("Sirius", 6.752481, -16.71612, 0xFFB8DCFF),
        StarCatalogEntry("Canopus", 6.399197, -52.69566, 0xFFFFF8E8),
        StarCatalogEntry("Arcturus", 14.261021, 19.18241, 0xFFFFC178),
        StarCatalogEntry("Vega", 18.615649, 38.78369, 0xFFCBE4FF),
        StarCatalogEntry("Capella", 5.278155, 45.99799, 0xFFFFE59E),
        StarCatalogEntry("Rigel", 5.242298, -8.20164, 0xFFAAD4FF),
        StarCatalogEntry("Procyon", 7.655033, 5.22499, 0xFFFFF5DB),
        StarCatalogEntry("Betelgeuse", 5.919529, 7.40706, 0xFFFF9B6A),
        StarCatalogEntry("Altair", 19.846388, 8.86832, 0xFFE8F1FF),
        StarCatalogEntry("Antares", 16.490128, -26.43200, 0xFFFF825C),
        StarCatalogEntry("Deneb", 20.690532, 45.28034, 0xFFD9EBFF)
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
        val moonSample = moonFullSample(timeMs, latDeg, lonDeg)

        val fmtHour12 = SimpleDateFormat("hh:00 a", Locale.US)
        val fmtHour24 = SimpleDateFormat("HH:mm", Locale.US)

        // Snap startDayMs to an exact round top-of-hour so ticks read 07:00 am, 08:00 am, never 6:44 am
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = timeMs - 12L * 3600_000L
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val startDayMs = cal.timeInMillis

        // 1) Sun & Moon sampled every 10 minutes across 24h (145 pts)
        val sunPath = ArrayList<SkyCoord>(145)
        val moonPath = ArrayList<SkyCoord>(145)
        val sunCrossings = ArrayList<HorizonCrossing>(2)
        val moonCrossings = ArrayList<HorizonCrossing>(2)

        var sunsetMs = 0L
        var blueHourMs = 0L
        var moonriseMs = 0L

        var prevSun = sunAltAz(startDayMs, latDeg, lonDeg)
        var prevMoon = moonFullSample(startDayMs, latDeg, lonDeg).coord

        for (step in 0..144) {
            val t = startDayMs + step * 10L * 60_000L
            val label = if (step % 6 == 0) fmtHour12.format(Date(t)).lowercase(Locale.US) else ""
            val s = sunAltAz(t, latDeg, lonDeg).copy(label = label, timeMs = t)
            val m = moonFullSample(t, latDeg, lonDeg).coord.copy(label = label, timeMs = t)
            sunPath.add(s)
            moonPath.add(m)

            if (step > 0) {
                val sunThresh = -0.833f
                if (prevSun.altDeg < sunThresh && s.altDeg >= sunThresh) {
                    val f = ((sunThresh - prevSun.altDeg) / (s.altDeg - prevSun.altDeg).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                    val tc = t - ((1f - f) * 10L * 60_000L).toLong()
                    val az = lerpAz(prevSun.azDeg, s.azDeg, f)
                    if (sunCrossings.none { it.label == "RISE" }) {
                        sunCrossings.add(HorizonCrossing("RISE", az, fmtHour24.format(Date(tc))))
                    }
                }
                if (prevSun.altDeg >= sunThresh && s.altDeg < sunThresh) {
                    val f = ((prevSun.altDeg - sunThresh) / (prevSun.altDeg - s.altDeg).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                    val tc = t - ((1f - f) * 10L * 60_000L).toLong()
                    val az = lerpAz(prevSun.azDeg, s.azDeg, f)
                    if (sunsetMs == 0L) sunsetMs = tc
                    if (sunCrossings.none { it.label == "SET" }) {
                        sunCrossings.add(HorizonCrossing("SET", az, fmtHour24.format(Date(tc))))
                    }
                }
                if (blueHourMs == 0L && prevSun.altDeg >= -4.0f && s.altDeg < -4.0f) {
                    val f = ((prevSun.altDeg - (-4.0f)) / (prevSun.altDeg - s.altDeg).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                    blueHourMs = t - ((1f - f) * 10L * 60_000L).toLong()
                }
                if (prevMoon.altDeg < 0f && m.altDeg >= 0f) {
                    val f = ((-prevMoon.altDeg) / (m.altDeg - prevMoon.altDeg).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                    val tc = t - ((1f - f) * 10L * 60_000L).toLong()
                    val az = lerpAz(prevMoon.azDeg, m.azDeg, f)
                    if (moonriseMs == 0L) moonriseMs = tc
                    if (moonCrossings.none { it.label == "RISE" }) {
                        moonCrossings.add(HorizonCrossing("RISE", az, fmtHour24.format(Date(tc))))
                    }
                }
                if (prevMoon.altDeg >= 0f && m.altDeg < 0f) {
                    val f = ((prevMoon.altDeg) / (prevMoon.altDeg - m.altDeg).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                    val tc = t - ((1f - f) * 10L * 60_000L).toLong()
                    val az = lerpAz(prevMoon.azDeg, m.azDeg, f)
                    if (moonCrossings.none { it.label == "SET" }) {
                        moonCrossings.add(HorizonCrossing("SET", az, fmtHour24.format(Date(tc))))
                    }
                }
            }
            prevSun = s
            prevMoon = m
        }

        // 2) Sidereal Galactic Core (Sgr A*) 24h path sampled every 15 minutes (97 pts)
        val corePath = ArrayList<SkyCoord>(97)
        val coreCrossings = ArrayList<HorizonCrossing>(2)
        var mwPeakMs = timeMs
        var bestMwAlt = -999f
        var prevGc = galacticCoreAltAz(startDayMs, latDeg, lonDeg)

        for (step in 0..96) {
            val t = startDayMs + step * 15L * 60_000L
            val label = if (step % 4 == 0) fmtHour12.format(Date(t)).lowercase(Locale.US) else ""
            val gc = galacticCoreAltAz(t, latDeg, lonDeg).copy(label = label, timeMs = t)
            corePath.add(gc)
            if (gc.altDeg > bestMwAlt) {
                bestMwAlt = gc.altDeg
                mwPeakMs = t
            }
            if (step > 0) {
                if (prevGc.altDeg < 0f && gc.altDeg >= 0f && coreCrossings.none { it.label == "MW↑" }) {
                    val f = ((-prevGc.altDeg) / (gc.altDeg - prevGc.altDeg).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                    val tc = t - ((1f - f) * 15L * 60_000L).toLong()
                    coreCrossings.add(HorizonCrossing("MW↑", lerpAz(prevGc.azDeg, gc.azDeg, f), fmtHour24.format(Date(tc))))
                }
                if (prevGc.altDeg >= 0f && gc.altDeg < 0f && coreCrossings.none { it.label == "MW↓" }) {
                    val f = (prevGc.altDeg / (prevGc.altDeg - gc.altDeg).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                    val tc = t - ((1f - f) * 15L * 60_000L).toLong()
                    coreCrossings.add(HorizonCrossing("MW↓", lerpAz(prevGc.azDeg, gc.azDeg, f), fmtHour24.format(Date(tc))))
                }
            }
            prevGc = gc
        }

        // 3) True J2000 Galactic Plane & Ribbon swept every 5° (73 pts)
        val ribbon = galacticRibbonAltAz(timeMs, latDeg, lonDeg)
        val plane = ribbon.map { it.center }
        val core = galacticCoreAltAz(timeMs, latDeg, lonDeg).copy(label = "MW CORE", timeMs = timeMs)

        // 4) Real Celestial Equatorial Grid (Dec -60..+60, RA every 2h, NCP/SCP)
        val decCircles = buildDecCircles(timeMs, latDeg, lonDeg)
        val raMeridians = buildRaMeridians(timeMs, latDeg, lonDeg)
        val (ncpAz, ncpAlt) = raDecToAltAz(0.0, 90.0, timeMs, latDeg, lonDeg, applyRefraction = false)
        val (scpAz, scpAlt) = raDecToAltAz(0.0, -90.0, timeMs, latDeg, lonDeg, applyRefraction = false)

        val stars = BRIGHT_STARS.map { star ->
            val (raDate, decDate) = precessJ2000ToDate(star.raHours * 15.0, star.decDeg, timeMs)
            val (az, alt) = raDecToAltAz(raDate, decDate, timeMs, latDeg, lonDeg, applyRefraction = true)
            BrightStarPos(star.name, az, alt, star.colorHex)
        }

        return SkyArScene(
            timeMs = timeMs,
            locationLabel = locLabel,
            sunNow = sunNow.copy(label = "SUN", timeMs = timeMs),
            sunPath24h = sunPath,
            sunCrossings = sunCrossings,
            moonNow = moonSample.coord.copy(label = "MOON", timeMs = timeMs),
            moonPath24h = moonPath,
            moonCrossings = moonCrossings,
            moonIllum = moonSample.illum,
            moonPhaseAngleDeg = moonSample.elongDeg,
            moonAngularDiamDeg = moonSample.angularDiamDeg,
            moonDistKm = moonSample.distKm,
            galacticCore = core,
            galacticPlane = plane,
            galacticRibbon = ribbon,
            galacticCorePath24h = corePath,
            galacticCoreCrossings = coreCrossings,
            decCircles = decCircles,
            raMeridians = raMeridians,
            northCelestialPole = SkyCoord(ncpAz, ncpAlt, "NCP"),
            southCelestialPole = SkyCoord(scpAz, scpAlt, "SCP"),
            brightStars = stars,
            sunsetTimeStr = if (sunsetMs > 0L) fmtHour24.format(Date(sunsetMs)) else "--:--",
            blueHourStr = if (blueHourMs > 0L) fmtHour24.format(Date(blueHourMs)) else "--:--",
            moonriseStr = if (moonriseMs > 0L) fmtHour24.format(Date(moonriseMs)) else "--:--",
            mwPeakStr = fmtHour24.format(Date(mwPeakMs))
        )
    }

    private fun lerpAz(a: Float, b: Float, t: Float): Float {
        val diff = ((b - a + 540f) % 360f) - 180f
        return ((a + diff * t) % 360f + 360f) % 360f
    }

    private data class MoonSample(
        val coord: SkyCoord,
        val illum: Float,
        val elongDeg: Float,
        val angularDiamDeg: Float,
        val distKm: Float
    )

    private fun wrap360(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    private fun julianDayUt(timeMs: Long): Double = (timeMs / 86_400_000.0) + 2440587.5

    // Approximate ΔT (TT - UT) in seconds for 2020..2050 (Espenak & Meeus polynomial)
    private fun julianCenturiesTt(jdUt: Double): Double {
        val year = 2000.0 + (jdUt - 2451545.0) / 365.25
        val t = year - 2000.0
        val deltaTSec = 62.92 + 0.32217 * t + 0.005589 * t * t
        val jdTt = jdUt + deltaTSec / 86_400.0
        return (jdTt - 2451545.0) / 36525.0
    }

    /**
     * Mean + nutation-corrected Greenwich Apparent Sidereal Time (GAST) in degrees.
     * Matches Meeus Ch. 12 & 22 (< 0.1 arcsec accuracy).
     */
    private fun gastDeg(jdUt: Double): Double {
        val d = jdUt - 2451545.0
        val t = d / 36525.0
        val gmst = 280.46061837 +
            360.98564736629 * d +
            0.000387933 * t * t -
            (t * t * t) / 38710000.0
        val (dPsiDeg, dEpsDeg) = nutationDeg(t)
        val epsRad = Math.toRadians(meanObliquityDeg(t) + dEpsDeg)
        return wrap360(gmst + dPsiDeg * cos(epsRad))
    }

    private fun meanObliquityDeg(t: Double): Double =
        23.439291111 - (46.8150 * t + 0.00059 * t * t - 0.001813 * t * t * t) / 3600.0

    // Low-order IAU 1980 nutation in longitude (Δψ) and obliquity (Δε) in degrees (< 0.5")
    private fun nutationDeg(t: Double): Pair<Double, Double> {
        val omega = Math.toRadians(wrap360(125.04452 - 1934.136261 * t))
        val lSun = Math.toRadians(wrap360(280.4665 + 36000.7698 * t))
        val lMoon = Math.toRadians(wrap360(218.3165 + 481267.8813 * t))
        val dPsiArcsec = -17.20 * sin(omega) - 1.32 * sin(2.0 * lSun) - 0.23 * sin(2.0 * lMoon) + 0.21 * sin(2.0 * omega)
        val dEpsArcsec = 9.20 * cos(omega) + 0.57 * cos(2.0 * lSun) + 0.10 * cos(2.0 * lMoon) - 0.09 * cos(2.0 * omega)
        return (dPsiArcsec / 3600.0) to (dEpsArcsec / 3600.0)
    }

    /**
     * Bennett's empirical atmospheric refraction formula (standard 1010 hPa, 10°C),
     * accurate to ~0.07 arcmin down to the horizon.
     */
    private fun refractionDeg(trueAltDeg: Double): Double {
        if (trueAltDeg < -2.0 || trueAltDeg > 89.9) return 0.0
        val arg = Math.toRadians(trueAltDeg + 7.31 / (trueAltDeg + 4.4))
        val rArcmin = 1.0 / kotlin.math.tan(arg)
        return (rArcmin / 60.0).coerceAtLeast(0.0)
    }

    /**
     * Precesses J2000 equatorial coordinates to equinox-of-date (Meeus Ch. 21).
     */
    private fun precessJ2000ToDate(ra2000Deg: Double, dec2000Deg: Double, timeMs: Long): Pair<Double, Double> {
        val t = julianCenturiesTt(julianDayUt(timeMs))
        val zeta = Math.toRadians((2306.2181 * t + 0.30188 * t * t + 0.017998 * t * t * t) / 3600.0)
        val z = Math.toRadians((2306.2181 * t + 1.09468 * t * t + 0.018203 * t * t * t) / 3600.0)
        val theta = Math.toRadians((2004.3109 * t - 0.42665 * t * t - 0.041833 * t * t * t) / 3600.0)

        val ra0 = Math.toRadians(ra2000Deg)
        val dec0 = Math.toRadians(dec2000Deg)
        val a = cos(dec0) * sin(ra0 + zeta)
        val b = cos(theta) * cos(dec0) * cos(ra0 + zeta) - sin(theta) * sin(dec0)
        val c = sin(theta) * cos(dec0) * cos(ra0 + zeta) + cos(theta) * sin(dec0)

        val raDate = wrap360(Math.toDegrees(atan2(a, b) + z))
        val decDate = Math.toDegrees(asin(c.coerceIn(-1.0, 1.0)))
        return raDate to decDate
    }

    private fun raDecToAltAz(
        raDeg: Double,
        decDeg: Double,
        timeMs: Long,
        latDeg: Double,
        lonDeg: Double,
        applyRefraction: Boolean = true
    ): Pair<Float, Float> {
        val jd = julianDayUt(timeMs)
        val lstDeg = gastDeg(jd) + lonDeg
        val haRad = Math.toRadians(wrap360(lstDeg - raDeg))
        val decRad = Math.toRadians(decDeg)
        val latRad = Math.toRadians(latDeg)

        val sinAlt = (sin(decRad) * sin(latRad) + cos(decRad) * cos(latRad) * cos(haRad)).coerceIn(-1.0, 1.0)
        val trueAltDeg = Math.toDegrees(asin(sinAlt))
        val finalAlt = if (applyRefraction) trueAltDeg + refractionDeg(trueAltDeg) else trueAltDeg

        val y = -cos(decRad) * cos(latRad) * sin(haRad)
        val x = sin(decRad) - sin(latRad) * sinAlt
        val azDeg = wrap360(Math.toDegrees(atan2(y, x)))
        return azDeg.toFloat() to finalAlt.toFloat()
    }

    /**
     * Sub-arcminute apparent solar position (Meeus Ch. 25, including equation of center,
     * nutation, aberration, and atmospheric refraction).
     */
    private fun sunEclipticAndDistance(t: Double): Triple<Double, Double, Double> {
        val l0 = wrap360(280.46646 + 36000.76983 * t + 0.0003032 * t * t)
        val mDeg = wrap360(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
        val mRad = Math.toRadians(mDeg)
        val ecc = 0.016708634 - 0.000042037 * t - 0.0000001267 * t * t

        val eqCenter = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(mRad) +
            (0.019993 - 0.000101 * t) * sin(2.0 * mRad) +
            0.000289 * sin(3.0 * mRad)

        val trueLon = l0 + eqCenter
        val trueAnomRad = Math.toRadians(mDeg + eqCenter)
        val distAu = (1.000001018 * (1.0 - ecc * ecc)) / (1.0 + ecc * cos(trueAnomRad))

        val omegaRad = Math.toRadians(wrap360(125.04 - 1934.136 * t))
        val apparentLon = wrap360(trueLon - 0.00569 - 0.00478 * sin(omegaRad))
        val (_, dEpsDeg) = nutationDeg(t)
        val obliqDeg = meanObliquityDeg(t) + dEpsDeg + 0.00256 * cos(omegaRad)
        return Triple(apparentLon, obliqDeg, distAu)
    }

    private fun sunAltAz(timeMs: Long, latDeg: Double, lonDeg: Double): SkyCoord {
        val t = julianCenturiesTt(julianDayUt(timeMs))
        val (lambdaDeg, obliqDeg, distAu) = sunEclipticAndDistance(t)
        val lamRad = Math.toRadians(lambdaDeg)
        val epsRad = Math.toRadians(obliqDeg)

        val raDeg = wrap360(Math.toDegrees(atan2(cos(epsRad) * sin(lamRad), cos(lamRad))))
        val decDeg = Math.toDegrees(asin((sin(epsRad) * sin(lamRad)).coerceIn(-1.0, 1.0)))
        val (az, altGeo) = raDecToAltAz(raDeg, decDeg, timeMs, latDeg, lonDeg, applyRefraction = false)

        // Tiny solar horizontal parallax (~8.794"/distAu) + atmospheric refraction
        val parallaxDeg = (8.794 / 3600.0 / distAu) * cos(Math.toRadians(altGeo.toDouble()))
        val topoAlt = altGeo.toDouble() - parallaxDeg
        val finalAlt = topoAlt + refractionDeg(topoAlt)
        return SkyCoord(az, finalAlt.toFloat())
    }

    /**
     * Multi-term ELP2000-truncated lunar position with topocentric parallax correction
     * and phase illumination (Meeus Ch. 47 & 48 — ~±1–2 arcmin precision).
     */
    private fun moonFullSample(timeMs: Long, latDeg: Double, lonDeg: Double): MoonSample {
        val jdUt = julianDayUt(timeMs)
        val t = julianCenturiesTt(jdUt)

        val lp = wrap360(218.3164477 + 481267.88123421 * t - 0.0015786 * t * t + (t * t * t) / 538841.0)
        val d = Math.toRadians(wrap360(297.8501921 + 445267.1114034 * t - 0.0018819 * t * t))
        val m = Math.toRadians(wrap360(357.5291092 + 35999.0502909 * t - 0.0001536 * t * t))
        val mp = Math.toRadians(wrap360(134.9633964 + 477198.8675055 * t + 0.0087414 * t * t))
        val f = Math.toRadians(wrap360(93.2720950 + 483202.0175233 * t - 0.0036539 * t * t))
        val eCorr = 1.0 - 0.002516 * t - 0.0000074 * t * t

        // Dominant periodic terms in longitude (1e-6 deg)
        val sumL = 6288774.0 * sin(mp) +
            1274027.0 * sin(2.0 * d - mp) +
            658314.0 * sin(2.0 * d) +
            213618.0 * sin(2.0 * mp) -
            185116.0 * eCorr * sin(m) -
            114332.0 * sin(2.0 * f) +
            58793.0 * sin(2.0 * d - 2.0 * mp) +
            57066.0 * eCorr * sin(2.0 * d - m - mp) +
            53322.0 * sin(2.0 * d + mp) +
            45758.0 * eCorr * sin(2.0 * d - m) -
            40923.0 * eCorr * sin(m - mp) -
            34720.0 * sin(d) -
            30383.0 * eCorr * sin(m + mp) +
            15327.0 * sin(2.0 * d - 2.0 * f) -
            12528.0 * sin(mp + 2.0 * f) +
            10980.0 * sin(mp - 2.0 * f)

        // Dominant periodic terms in latitude (1e-6 deg)
        val sumB = 5128122.0 * sin(f) +
            280602.0 * sin(mp + f) +
            277693.0 * sin(mp - f) +
            173237.0 * sin(2.0 * d - f) +
            55413.0 * sin(2.0 * d - mp + f) +
            46271.0 * sin(2.0 * d - mp - f) +
            32573.0 * sin(2.0 * d + f) +
            17198.0 * sin(2.0 * mp + f) +
            9266.0 * sin(2.0 * d + mp - f) +
            8822.0 * sin(2.0 * mp - f)

        // Dominant periodic terms in distance (km)
        val sumR = -20905355.0 * cos(mp) -
            3699111.0 * cos(2.0 * d - mp) -
            2955968.0 * cos(2.0 * d) -
            569925.0 * cos(2.0 * mp) +
            48888.0 * eCorr * cos(m) -
            3149.0 * cos(2.0 * f) +
            246158.0 * cos(2.0 * d - 2.0 * mp) -
            152138.0 * eCorr * cos(2.0 * d - m - mp) -
            170733.0 * cos(2.0 * d + mp)

        val (dPsiDeg, dEpsDeg) = nutationDeg(t)
        val lonEclDeg = wrap360(lp + sumL / 1_000_000.0 + dPsiDeg)
        val latEclRad = Math.toRadians(sumB / 1_000_000.0)
        val lonEclRad = Math.toRadians(lonEclDeg)
        val distKm = 385000.56 + sumR / 1000.0
        val obliq = Math.toRadians(meanObliquityDeg(t) + dEpsDeg)

        val sinRa = sin(lonEclRad) * cos(obliq) - kotlin.math.tan(latEclRad) * sin(obliq)
        val cosRa = cos(lonEclRad)
        val raDeg = wrap360(Math.toDegrees(atan2(sinRa, cosRa)))
        val decDeg = Math.toDegrees(
            asin((sin(latEclRad) * cos(obliq) + cos(latEclRad) * sin(obliq) * sin(lonEclRad)).coerceIn(-1.0, 1.0))
        )
        val (az, altGeo) = raDecToAltAz(raDeg, decDeg, timeMs, latDeg, lonDeg, applyRefraction = false)

        // Topocentric horizontal parallax (~0.95° max — critical for ±1' Moon altitude!)
        val hpRad = asin((EARTH_RADIUS_KM / distKm).coerceIn(-1.0, 1.0))
        val altGeoRad = Math.toRadians(altGeo.toDouble())
        val parallaxDeg = Math.toDegrees(asin((sin(hpRad) * cos(altGeoRad)).coerceIn(-1.0, 1.0)))
        val topoAlt = altGeo.toDouble() - parallaxDeg
        val finalAlt = topoAlt + refractionDeg(topoAlt)

        // Illumination fraction from apparent elongation
        val (sunLonDeg, _, sunDistAu) = sunEclipticAndDistance(t)
        val elongDeg = wrap360(lonEclDeg - sunLonDeg)
        val psiRad = Math.toRadians(elongDeg)
        val rSunKm = sunDistAu * 149_597_870.7
        val phaseAngle = atan2(rSunKm * sin(psiRad), distKm - rSunKm * cos(psiRad))
        val illum = ((1.0 + cos(phaseAngle)) * 0.5).toFloat().coerceIn(0f, 1f)
        // True apparent lunar angular diameter (~0.49° apogee .. ~0.56° perigee)
        val angularDiamDeg = Math.toDegrees(2.0 * kotlin.math.atan(MOON_RADIUS_KM / distKm)).toFloat()
        return MoonSample(
            coord = SkyCoord(az, finalAlt.toFloat()),
            illum = illum,
            elongDeg = elongDeg.toFloat(),
            angularDiamDeg = angularDiamDeg,
            distKm = distKm.toFloat()
        )
    }

    private fun galacticCoreAltAz(timeMs: Long, latDeg: Double, lonDeg: Double): SkyCoord {
        // Sgr A* J2000: RA = 17h 45m 40.04s (266.41683°), Dec = -29° 00' 28.1" (-29.00781°)
        val (raDate, decDate) = precessJ2000ToDate(266.41683, -29.00781, timeMs)
        val (az, alt) = raDecToAltAz(raDate, decDate, timeMs, latDeg, lonDeg, applyRefraction = true)
        return SkyCoord(az, alt)
    }

    private fun galacticToEquatorialJ2000(lDeg: Double, bDeg: Double): Pair<Double, Double> {
        // IAU J2000 Galactic North Pole: alphaGP = 192.85948°, deltaGP = +27.12825°, lNCP = 122.93192°
        val alphaGp = Math.toRadians(192.85948)
        val deltaGp = Math.toRadians(27.12825)
        val lNcp = Math.toRadians(122.93192)
        val l = Math.toRadians(lDeg)
        val b = Math.toRadians(bDeg)

        val sinDec = (sin(b) * sin(deltaGp) + cos(b) * cos(deltaGp) * cos(lNcp - l)).coerceIn(-1.0, 1.0)
        val dec2000 = Math.toDegrees(asin(sinDec))
        val y = cos(b) * sin(lNcp - l)
        val x = sin(b) * cos(deltaGp) - cos(b) * sin(deltaGp) * cos(lNcp - l)
        val ra2000 = wrap360(Math.toDegrees(alphaGp + atan2(y, x)))
        return ra2000 to dec2000
    }

    private fun galacticRibbonHalfWidthDeg(lDeg: Float): Float {
        // Distance from Galactic Center (l = 0° / 360°)
        val distFromCore = kotlin.math.abs(((lDeg + 180f) % 360f) - 180f)
        return when {
            distFromCore <= 20f -> 12f - (distFromCore / 20f) * 2.5f // Core Bulge ±9.5°..±12°
            distFromCore <= 140f -> 9.0f - ((distFromCore - 20f) / 120f) * 2.2f // Side arms ±6.8°..±9°
            else -> 6.0f // Outer anticenter band
        }
    }

    private fun galacticRibbonAltAz(timeMs: Long, latDeg: Double, lonDeg: Double): List<GalacticRibbonPoint> {
        val pts = ArrayList<GalacticRibbonPoint>(73)
        for (lDeg in 0..360 step 5) {
            val l = lDeg.toDouble()
            val hw = galacticRibbonHalfWidthDeg(lDeg.toFloat())
            val (cRa0, cDec0) = galacticToEquatorialJ2000(l, 0.0)
            val (cRa, cDec) = precessJ2000ToDate(cRa0, cDec0, timeMs)
            val (cAz, cAlt) = raDecToAltAz(cRa, cDec, timeMs, latDeg, lonDeg, applyRefraction = true)

            val (nRa0, nDec0) = galacticToEquatorialJ2000(l, hw.toDouble())
            val (nRa, nDec) = precessJ2000ToDate(nRa0, nDec0, timeMs)
            val (nAz, nAlt) = raDecToAltAz(nRa, nDec, timeMs, latDeg, lonDeg, applyRefraction = true)

            val (sRa0, sDec0) = galacticToEquatorialJ2000(l, -hw.toDouble())
            val (sRa, sDec) = precessJ2000ToDate(sRa0, sDec0, timeMs)
            val (sAz, sAlt) = raDecToAltAz(sRa, sDec, timeMs, latDeg, lonDeg, applyRefraction = true)

            pts.add(
                GalacticRibbonPoint(
                    galacticLonDeg = lDeg.toFloat(),
                    center = SkyCoord(cAz, cAlt),
                    northEdge = SkyCoord(nAz, nAlt),
                    southEdge = SkyCoord(sAz, sAlt),
                    halfWidthDeg = hw
                )
            )
        }
        return pts
    }

    private fun buildDecCircles(timeMs: Long, latDeg: Double, lonDeg: Double): Map<Int, List<SkyCoord>> {
        val map = LinkedHashMap<Int, List<SkyCoord>>(5)
        for (dec in listOf(-60, -30, 0, 30, 60)) {
            val list = ArrayList<SkyCoord>(73)
            for (ra in 0..360 step 5) {
                val (az, alt) = raDecToAltAz(ra.toDouble(), dec.toDouble(), timeMs, latDeg, lonDeg, applyRefraction = false)
                list.add(SkyCoord(az, alt))
            }
            map[dec] = list
        }
        return map
    }

    private fun buildRaMeridians(timeMs: Long, latDeg: Double, lonDeg: Double): Map<Int, List<SkyCoord>> {
        val map = LinkedHashMap<Int, List<SkyCoord>>(12)
        for (raH in 0 until 24 step 2) {
            val list = ArrayList<SkyCoord>(37)
            for (dec in -85..85 step 5) {
                val (az, alt) = raDecToAltAz(raH * 15.0, dec.toDouble(), timeMs, latDeg, lonDeg, applyRefraction = false)
                list.add(SkyCoord(az, alt))
            }
            map[raH] = list
        }
        return map
    }
}
