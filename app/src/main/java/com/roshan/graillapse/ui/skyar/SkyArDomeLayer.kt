package com.roshan.graillapse.ui.skyar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.roshan.graillapse.ar.CameraBasis3D
import com.roshan.graillapse.ar.SkyArProjection
import com.roshan.graillapse.ar.SkyArScene
import com.roshan.graillapse.ar.SkyCoord

private val DomeNorthRed = Color(0xFFEF4444)
private val DomeHorizonGreen = Color(0xFF22C55E)
private val DomeEqCyan = Color(0xFF38BDF8)

private val MAJOR_HORIZON = listOf(
    0f to "N", 45f to "NE", 90f to "E", 135f to "SE",
    180f to "S", 225f to "SW", 270f to "W", 315f to "NW"
)
private val MINOR_HORIZON_AZ = listOf(22.5f, 67.5f, 112.5f, 157.5f, 202.5f, 247.5f, 292.5f, 337.5f)
private val DOME_ALT_RINGS = listOf(-60f, -30f, 30f, 60f)

/**
 * Full 3D Spherical Alt-Az Dome Grid:
 * - Altitude rings at -60°, -30°, 0° (bold horizon), +30°, +60°
 * - Zenith (+90°) and Nadir (-90°) markers
 * - Azimuth meridian ribs every 22.5° (subtle) and 45° (brighter)
 * - Circular frosted major (36dp) & minor (22dp) horizon badges + altitude pills on cardinal ribs
 */
internal fun DrawScope.drawAltAzDome(
    measurer: TextMeasurer,
    basis: CameraBasis3D,
    tracker: LabelRectTracker
) {
    // Meridian ribs every 22.5° (45° brighter, 22.5° subtle)
    for (step in 0 until 16) {
        val az = step * 22.5f
        val isMajor = step % 2 == 0
        val pts = ArrayList<SkyCoord>(37)
        for (alt in -90..90 step 5) {
            pts.add(SkyCoord(az, alt.toFloat()))
        }
        drawClippedSkyCurve(
            coords = pts,
            basis = basis,
            aboveColor = Color.White.copy(alpha = if (isMajor) 0.16f else 0.08f),
            aboveStrokePx = if (isMajor) 1.dp.toPx() else 0.7.dp.toPx(),
            splitByHorizon = false,
            dashedAbove = !isMajor
        )
    }

    // Altitude rings (-60°, -30°, +30°, +60°)
    DOME_ALT_RINGS.forEach { altDeg ->
        val pts = ArrayList<SkyCoord>(73)
        for (az in 0..360 step 5) {
            pts.add(SkyCoord(az.toFloat(), altDeg))
        }
        drawClippedSkyCurve(
            coords = pts,
            basis = basis,
            aboveColor = Color.White.copy(alpha = if (altDeg > 0f) 0.18f else 0.11f),
            aboveStrokePx = 0.9.dp.toPx(),
            splitByHorizon = false,
            dashedAbove = altDeg < 0f
        )
    }

    // Bold 0° Horizon ring
    val horizonPts = ArrayList<SkyCoord>(73)
    for (az in 0..360 step 5) {
        horizonPts.add(SkyCoord(az.toFloat(), 0f))
    }
    drawClippedSkyCurve(
        coords = horizonPts,
        basis = basis,
        aboveColor = DomeHorizonGreen.copy(alpha = 0.65f),
        aboveStrokePx = 2.dp.toPx(),
        splitByHorizon = false,
        dashedAbove = false
    )

    // Major circular horizon badges first so they reserve their screen space
    val majorR = 18.dp.toPx()
    MAJOR_HORIZON.forEach { (az, lbl) ->
        val pt = SkyArProjection.projectOffset(az, 0f, basis, marginFactor = 0.1f)
        if (pt != null) {
            val isNorth = lbl == "N"
            tracker.reserve(Rect(pt.x - majorR, pt.y - majorR, pt.x + majorR, pt.y + majorR))
            drawFrostedCircleBadge(
                measurer = measurer,
                primaryText = lbl,
                secondaryText = "${az.toInt()}°",
                center = pt,
                radiusPx = majorR,
                borderColor = if (isNorth) DomeNorthRed else Color.White.copy(alpha = 0.34f),
                bgColor = if (isNorth) DomeNorthRed.copy(alpha = 0.22f) else Color(0xC20E1016),
                textColor = if (isNorth) Color(0xFFFFB4B4) else Color.White
            )
        }
    }

    // Minor circular horizon badges (22.5°, 67.5°, ...) — 22dp diameter (11dp radius)
    val minorR = 11.dp.toPx()
    MINOR_HORIZON_AZ.forEach { az ->
        val pt = SkyArProjection.projectOffset(az, 0f, basis, marginFactor = 0.08f)
        if (pt != null) {
            tracker.reserve(Rect(pt.x - minorR, pt.y - minorR, pt.x + minorR, pt.y + minorR))
            val txt = if (az % 1f == 0f) "${az.toInt()}°" else String.format(java.util.Locale.US, "%.0f°", az)
            drawFrostedCircleBadge(
                measurer = measurer,
                primaryText = txt,
                secondaryText = null,
                center = pt,
                radiusPx = minorR,
                borderColor = Color.White.copy(alpha = 0.18f),
                bgColor = Color(0x990C0E13)
            )
        }
    }

    // Altitude pills along cardinal meridians (N, E, S, W)
    val cardinalAz = listOf(0f, 90f, 180f, 270f)
    cardinalAz.forEach { az ->
        DOME_ALT_RINGS.forEach { alt ->
            val pt = SkyArProjection.projectOffset(az, alt, basis, marginFactor = 0.05f)
            if (pt != null) {
                val lbl = if (alt > 0f) "+${alt.toInt()}°" else "${alt.toInt()}°"
                drawFrostedPillTag(
                    measurer = measurer,
                    text = lbl,
                    center = pt,
                    textColor = Color.White.copy(alpha = 0.72f),
                    bgColor = Color(0x990C0E13),
                    borderColor = Color.White.copy(alpha = 0.14f),
                    fontSizeSp = 7.5f,
                    tracker = tracker,
                    preferUp = alt > 0f,
                    skipIfCrowded = true
                )
            }
        }
    }

    // Zenith (+90°) and Nadir (-90°) markers
    SkyArProjection.projectOffset(0f, 90f, basis, marginFactor = 0.1f)?.let { zp ->
        drawCircle(Color.White.copy(alpha = 0.55f), 5.dp.toPx(), zp, style = Stroke(1.2.dp.toPx()))
        drawLine(Color.White.copy(alpha = 0.55f), zp + Offset(-8.dp.toPx(), 0f), zp + Offset(8.dp.toPx(), 0f), 1.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.55f), zp + Offset(0f, -8.dp.toPx()), zp + Offset(0f, 8.dp.toPx()), 1.dp.toPx())
        drawHaloText(measurer, "ZENITH +90°", zp + Offset(0f, 14.dp.toPx()), Color.White.copy(alpha = 0.85f), 8.5f, tracker = tracker, skipIfCrowded = true)
    }
    SkyArProjection.projectOffset(0f, -90f, basis, marginFactor = 0.1f)?.let { np ->
        drawCircle(Color.White.copy(alpha = 0.32f), 5.dp.toPx(), np, style = Stroke(1.dp.toPx()))
        drawHaloText(measurer, "NADIR -90°", np + Offset(0f, -14.dp.toPx()), Color.White.copy(alpha = 0.55f), 8f, tracker = tracker, preferUp = true, skipIfCrowded = true)
    }
}

/**
 * Real Celestial Equatorial Grid (Cyan #38BDF8 @ 22% alpha):
 * RA meridians every 2h & Dec circles (-60°, -30°, 0°, +30°, +60°) converging at real Celestial Poles.
 */
internal fun DrawScope.drawEquatorialGrid(
    measurer: TextMeasurer,
    scene: SkyArScene,
    basis: CameraBasis3D,
    tracker: LabelRectTracker
) {
    val gridColor = DomeEqCyan.copy(alpha = 0.22f)
    val eqColor = DomeEqCyan.copy(alpha = 0.34f)

    scene.decCircles.forEach { (dec, coords) ->
        drawClippedSkyCurve(
            coords = coords,
            basis = basis,
            aboveColor = if (dec == 0) eqColor else gridColor,
            aboveStrokePx = if (dec == 0) 1.2.dp.toPx() else 0.75.dp.toPx(),
            splitByHorizon = false,
            dashedAbove = dec != 0
        )
    }
    scene.raMeridians.forEach { (_, coords) ->
        drawClippedSkyCurve(
            coords = coords,
            basis = basis,
            aboveColor = gridColor,
            aboveStrokePx = 0.75.dp.toPx(),
            splitByHorizon = false,
            dashedAbove = false
        )
    }

    SkyArProjection.projectOffset(scene.northCelestialPole.azDeg, scene.northCelestialPole.altDeg, basis, 0.08f)?.let { p ->
        drawCircle(DomeEqCyan.copy(alpha = 0.75f), 4.dp.toPx(), p, style = Stroke(1.2.dp.toPx()))
        drawHaloText(measurer, "NCP", p + Offset(0f, -12.dp.toPx()), DomeEqCyan, 8.5f, tracker = tracker, preferUp = true, skipIfCrowded = true)
    }
    SkyArProjection.projectOffset(scene.southCelestialPole.azDeg, scene.southCelestialPole.altDeg, basis, 0.08f)?.let { p ->
        drawCircle(DomeEqCyan.copy(alpha = 0.55f), 4.dp.toPx(), p, style = Stroke(1.dp.toPx()))
        drawHaloText(measurer, "SCP", p + Offset(0f, 12.dp.toPx()), DomeEqCyan.copy(alpha = 0.75f), 8.5f, tracker = tracker, skipIfCrowded = true)
    }
}
