package com.roshan.graillapse.ui.skyar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.roshan.graillapse.ar.CameraBasis3D
import com.roshan.graillapse.ar.HorizonCrossing
import com.roshan.graillapse.ar.SkyArProjection
import com.roshan.graillapse.ar.SkyArScene
import com.roshan.graillapse.ar.SkyCoord
import kotlin.math.abs
import kotlin.math.cos
import java.util.Locale

private val SunAmber = Color(0xFFFF9F0A)
private val SunNoonCore = Color(0xFFFFF6D6)
private val SunNoonHalo = Color(0xFFFFC24B)
private val SunGoldenCore = Color(0xFFFF8C1A)
private val SunGoldenGlow = Color(0xFFFF5A1F)
private val SunCivilRed = Color(0xFFC94A32)
private val SunGhost = Color(0xFF6B5054)

private val MoonHighColor = Color(0xFFE8EDF6)
private val MoonLowTint = Color(0xFFF0D9B5)
private val MoonGhost = Color(0xFF635D66)

private val MwIndigo = Color(0xFF6366F1)
private val MwCoreGlow = Color(0xFF93C5FD)
private val MwCyan = Color(0xFF38BDF8)
private val GreatRiftDark = Color(0xFF06070B)

/**
 * Elevation-aware Sun 24h arc (10-min samples), hourly haloed labels,
 * vertical Sunrise/Sunset meridian beams, and 4-tier dynamic altitude Sun disc.
 */
internal fun DrawScope.drawSunLayer(
    measurer: TextMeasurer,
    scene: SkyArScene,
    basis: CameraBasis3D,
    hFovDeg: Float
) {
    // 10-min sampled Sun arc (3dp above horizon, softer dashed below horizon)
    drawClippedSkyCurve(
        coords = scene.sunPath24h,
        basis = basis,
        aboveColor = SunAmber.copy(alpha = 0.88f),
        aboveStrokePx = 3.dp.toPx(),
        belowColor = SunCivilRed.copy(alpha = 0.36f),
        belowStrokePx = 1.6.dp.toPx(),
        splitByHorizon = true,
        dashedAbove = false,
        dashedBelow = true
    )

    // Vertical orange meridian beams at Sunrise & Sunset
    drawCrossingBeams(measurer, scene.sunCrossings, basis, SunGoldenCore, dashed = false)

    // Hourly node dots + haloed tabular labels
    scene.sunPath24h.forEach { p ->
        if (p.label.isNotEmpty() && p.altDeg > -14f) {
            val pt = SkyArProjection.projectOffset(p.azDeg, p.altDeg, basis, marginFactor = 0.08f)
            if (pt != null) {
                val above = p.altDeg >= 0f
                drawCircle(
                    color = if (above) SunAmber else SunCivilRed.copy(alpha = 0.6f),
                    radius = if (above) 3.dp.toPx() else 2.dp.toPx(),
                    center = pt
                )
                drawHaloText(
                    measurer = measurer,
                    text = p.label,
                    center = pt + Offset(0f, -13.dp.toPx()),
                    textColor = if (above) Color(0xFFFFE1A8) else Color(0xFFC98A7A),
                    fontSizeSp = 8.5f,
                    bold = above
                )
            }
        }
    }

    // Dynamic altitude-aware Sun disc
    val sunPt = SkyArProjection.projectOffset(scene.sunNow.azDeg, scene.sunNow.altDeg, basis, marginFactor = 0.15f)
    if (sunPt != null) {
        val alt = scene.sunNow.altDeg
        val coreR = SkyArProjection.angularRadiusPx(0.27f * 3.8f, hFovDeg, basis.widthPx)
            .coerceIn(9.dp.toPx(), 16.dp.toPx())
        when {
            alt > 20f -> {
                drawCircle(SunNoonHalo.copy(alpha = 0.30f), coreR * 2.1f, sunPt)
                drawCircle(SunNoonHalo.copy(alpha = 0.65f), coreR * 1.4f, sunPt)
                drawCircle(SunNoonCore, coreR, sunPt)
            }
            alt >= 0f -> {
                drawCircle(SunGoldenGlow.copy(alpha = 0.24f), coreR * 2.7f, sunPt)
                drawCircle(SunGoldenGlow.copy(alpha = 0.48f), coreR * 1.75f, sunPt)
                drawCircle(SunGoldenCore, coreR * 1.05f, sunPt)
            }
            alt >= -6f -> {
                drawCircle(SunCivilRed.copy(alpha = 0.26f), coreR * 1.9f, sunPt)
                drawCircle(SunCivilRed, coreR * 0.95f, sunPt)
            }
            else -> {
                drawCircle(SunGhost.copy(alpha = 0.45f), coreR * 0.9f, sunPt)
                drawDashedRing(sunPt, coreR * 1.25f, SunGhost.copy(alpha = 0.72f), 1.3.dp.toPx())
            }
        }
        val tagColor = when {
            alt > 20f -> SunNoonCore
            alt >= 0f -> SunGoldenCore
            alt >= -6f -> SunCivilRed
            else -> Color(0xFF9F8488)
        }
        drawHaloText(
            measurer = measurer,
            text = String.format(Locale.US, "SUN %+.0f°", alt),
            center = sunPt + Offset(0f, coreR + 14.dp.toPx()),
            textColor = tagColor,
            fontSizeSp = 9f
        )
    }
}

/**
 * True angular-size Moon with 3-way scale (REAL 0.52° / 2.5× / GUIDE 4.5×),
 * accurate waxing/waning terminator phase shadow, 3-tier altitude tint, and rise/set beams.
 */
internal fun DrawScope.drawMoonLayer(
    measurer: TextMeasurer,
    scene: SkyArScene,
    basis: CameraBasis3D,
    hFovDeg: Float,
    scaleMode: MoonScaleMode
) {
    drawClippedSkyCurve(
        coords = scene.moonPath24h,
        basis = basis,
        aboveColor = MoonHighColor.copy(alpha = 0.74f),
        aboveStrokePx = 2.5.dp.toPx(),
        belowColor = MoonGhost.copy(alpha = 0.34f),
        belowStrokePx = 1.4.dp.toPx(),
        splitByHorizon = true,
        dashedAbove = false,
        dashedBelow = true
    )

    drawCrossingBeams(measurer, scene.moonCrossings, basis, MoonLowTint.copy(alpha = 0.72f), dashed = true)

    scene.moonPath24h.forEach { p ->
        if (p.label.isNotEmpty() && p.altDeg > -10f) {
            val pt = SkyArProjection.projectOffset(p.azDeg, p.altDeg, basis, marginFactor = 0.08f)
            if (pt != null) {
                val above = p.altDeg >= 0f
                drawCircle(
                    color = if (above) MoonHighColor.copy(alpha = 0.9f) else MoonGhost.copy(alpha = 0.6f),
                    radius = 2.2.dp.toPx(),
                    center = pt
                )
                drawHaloText(
                    measurer = measurer,
                    text = p.label,
                    center = pt + Offset(0f, 12.dp.toPx()),
                    textColor = if (above) MoonHighColor.copy(alpha = 0.85f) else MoonGhost.copy(alpha = 0.7f),
                    fontSizeSp = 8f,
                    bold = false
                )
            }
        }
    }

    val moonPt = SkyArProjection.projectOffset(scene.moonNow.azDeg, scene.moonNow.altDeg, basis, marginFactor = 0.15f)
    if (moonPt != null) {
        val alt = scene.moonNow.altDeg
        val realRadiusPx = SkyArProjection.angularRadiusPx(
            scene.moonAngularDiamDeg.coerceIn(0.45f, 0.60f) * 0.5f,
            hFovDeg,
            basis.widthPx
        ).coerceAtLeast(3.5.dp.toPx())
        val discR = (realRadiusPx * scaleMode.multiplier).coerceIn(3.5.dp.toPx(), 32.dp.toPx())

        val litColor = when {
            alt > 20f -> MoonHighColor
            alt >= 0f -> MoonLowTint
            else -> MoonGhost.copy(alpha = 0.42f)
        }

        // Locator outer ring in REAL 0.52° mode so user can easily spot true-size Moon
        if (scaleMode == MoonScaleMode.REAL) {
            drawDashedRing(moonPt, (discR + 10.dp.toPx()).coerceAtLeast(15.dp.toPx()), litColor.copy(alpha = 0.65f), 1.dp.toPx())
        }

        // Dark limb backing
        drawCircle(color = Color(0xCC181A20), radius = discR, center = moonPt)

        // Accurate waxing/waning phase disc via terminator ellipse
        val waxing = scene.moonPhaseAngleDeg in 0f..180f
        val phasePath = buildMoonPhasePath(moonPt, discR, scene.moonIllum, waxing)
        drawPath(path = phasePath, color = litColor)

        if (alt < 0f) {
            drawDashedRing(moonPt, discR + 2.dp.toPx(), MoonGhost.copy(alpha = 0.75f), 1.1.dp.toPx())
        } else {
            drawCircle(litColor.copy(alpha = 0.85f), discR, moonPt, style = Stroke(1.dp.toPx()))
        }

        val pct = (scene.moonIllum * 100f).toInt()
        val labelOffset = (if (scaleMode == MoonScaleMode.REAL) discR + 22.dp.toPx() else discR + 14.dp.toPx())
        drawHaloText(
            measurer = measurer,
            text = String.format(Locale.US, "MOON %d%% • %.2f°", pct, scene.moonAngularDiamDeg),
            center = moonPt + Offset(0f, labelOffset),
            textColor = litColor.copy(alpha = if (alt < 0f) 0.85f else 1f),
            fontSizeSp = 8.5f
        )
    }
}

private fun buildMoonPhasePath(center: Offset, r: Float, illum: Float, waxing: Boolean): Path {
    val path = Path()
    val f = illum.coerceIn(0f, 1f)
    if (f <= 0.01f) return path
    if (f >= 0.99f) {
        path.addOval(Rect(center.x - r, center.y - r, center.x + r, center.y + r))
        return path
    }
    val k = (2f * f - 1f).coerceIn(-1f, 1f)
    val rx = (abs(k) * r).coerceAtLeast(0.5f)
    val oval = Rect(center.x - r, center.y - r, center.x + r, center.y + r)
    val termOval = Rect(center.x - rx, center.y - r, center.x + rx, center.y + r)

    if (waxing) {
        path.arcTo(oval, -90f, 180f, forceMoveTo = true)
        if (k > 0f) {
            path.arcTo(termOval, 90f, 180f, forceMoveTo = false)
        } else {
            path.arcTo(termOval, 90f, -180f, forceMoveTo = false)
        }
    } else {
        path.arcTo(oval, 90f, 180f, forceMoveTo = true)
        if (k > 0f) {
            path.arcTo(termOval, -90f, 180f, forceMoveTo = false)
        } else {
            path.arcTo(termOval, -90f, -180f, forceMoveTo = false)
        }
    }
    path.close()
    return path
}

/**
 * True J2000 Milky Way band (5° galactic longitude ribbon with Core Bulge ±12°,
 * Side Arms ±7..9°, Great Rift dust lane, Sgr A* 24h sidereal path, & 12 bright stars).
 */
internal fun DrawScope.drawMilkyWayAndStarsLayer(
    measurer: TextMeasurer,
    scene: SkyArScene,
    basis: CameraBasis3D,
    calibrateMode: Boolean
) {
    // 1) Layered Milky Way ribbon polygons (clipped against z_cam > 0.08f)
    val ribbon = scene.galacticRibbon
    for (i in 0 until ribbon.size - 1) {
        val a = ribbon[i]
        val b = ribbon[i + 1]
        val distCore = abs(((a.galacticLonDeg + 180f) % 360f) - 180f)
        val isCoreBulge = distCore <= 22f
        val isSideArm = distCore in 20f..140f

        val cA = SkyArProjection.worldToCamera(SkyArProjection.altAzToWorld(a.center.azDeg, a.center.altDeg), basis)
        val cB = SkyArProjection.worldToCamera(SkyArProjection.altAzToWorld(b.center.azDeg, b.center.altDeg), basis)
        val nA = SkyArProjection.worldToCamera(SkyArProjection.altAzToWorld(a.northEdge.azDeg, a.northEdge.altDeg), basis)
        val nB = SkyArProjection.worldToCamera(SkyArProjection.altAzToWorld(b.northEdge.azDeg, b.northEdge.altDeg), basis)
        val sA = SkyArProjection.worldToCamera(SkyArProjection.altAzToWorld(a.southEdge.azDeg, a.southEdge.altDeg), basis)
        val sB = SkyArProjection.worldToCamera(SkyArProjection.altAzToWorld(b.southEdge.azDeg, b.southEdge.altDeg), basis)

        if (cA.z > SkyArProjection.NEAR_Z && cB.z > SkyArProjection.NEAR_Z &&
            nA.z > SkyArProjection.NEAR_Z && nB.z > SkyArProjection.NEAR_Z &&
            sA.z > SkyArProjection.NEAR_Z && sB.z > SkyArProjection.NEAR_Z
        ) {
            val pNA = SkyArProjection.projectCameraPoint(nA, basis)
            val pNB = SkyArProjection.projectCameraPoint(nB, basis)
            val pSA = SkyArProjection.projectCameraPoint(sA, basis)
            val pSB = SkyArProjection.projectCameraPoint(sB, basis)
            if (abs(pNA.x - pNB.x) < basis.widthPx * 1.4f && abs(pSA.x - pSB.x) < basis.widthPx * 1.4f) {
                val quad = Path().apply {
                    moveTo(pNA.x, pNA.y)
                    lineTo(pNB.x, pNB.y)
                    lineTo(pSB.x, pSB.y)
                    lineTo(pSA.x, pSA.y)
                    close()
                }
                val alpha = when {
                    isCoreBulge -> 0.24f
                    isSideArm -> 0.14f
                    else -> 0.08f
                }
                val fill = if (isCoreBulge) MwCoreGlow.copy(alpha = alpha) else MwIndigo.copy(alpha = alpha)
                drawPath(quad, color = fill)
            }
        }
    }

    // Center galactic spine
    drawClippedSkyCurve(
        coords = scene.galacticPlane,
        basis = basis,
        aboveColor = MwCyan.copy(alpha = 0.42f),
        aboveStrokePx = 1.6.dp.toPx(),
        splitByHorizon = true,
        dashedAbove = false,
        dashedBelow = true
    )

    // Subtle Great Rift dark dust lane (l = 350°..60°)
    val riftPts = ribbon.filter { it.galacticLonDeg >= 350f || it.galacticLonDeg <= 60f }.map { it.center }
    if (riftPts.size > 2) {
        drawClippedSkyCurve(
            coords = riftPts,
            basis = basis,
            aboveColor = GreatRiftDark.copy(alpha = 0.36f),
            aboveStrokePx = 7.dp.toPx(),
            splitByHorizon = false,
            dashedAbove = false
        )
    }

    // 2) Sidereal Sgr A* Core 24h path + rise/set horizon beams
    drawClippedSkyCurve(
        coords = scene.galacticCorePath24h,
        basis = basis,
        aboveColor = MwCyan.copy(alpha = 0.56f),
        aboveStrokePx = 1.8.dp.toPx(),
        belowColor = MwIndigo.copy(alpha = 0.24f),
        belowStrokePx = 1.1.dp.toPx(),
        splitByHorizon = true,
        dashedAbove = true,
        dashedBelow = true
    )
    drawCrossingBeams(measurer, scene.galacticCoreCrossings, basis, MwCyan.copy(alpha = 0.72f), dashed = true)

    scene.galacticCorePath24h.forEach { p ->
        if (p.label.isNotEmpty() && p.altDeg > -5f) {
            SkyArProjection.projectOffset(p.azDeg, p.altDeg, basis, 0.06f)?.let { pt ->
                drawCircle(MwCyan.copy(alpha = 0.7f), 2.dp.toPx(), pt)
                drawHaloText(measurer, p.label, pt + Offset(0f, -11.dp.toPx()), MwCyan.copy(alpha = 0.85f), 7.5f, bold = false)
            }
        }
    }

    // 3) Galactic Core (Sgr A*) marker + live AZ / ALT
    SkyArProjection.projectOffset(scene.galacticCore.azDeg, scene.galacticCore.altDeg, basis, 0.14f)?.let { gcPt ->
        drawCircle(MwCoreGlow.copy(alpha = 0.22f), 28.dp.toPx(), gcPt)
        drawCircle(MwIndigo.copy(alpha = 0.42f), 16.dp.toPx(), gcPt)
        drawCircle(MwCyan, 5.dp.toPx(), gcPt)
        drawHaloText(
            measurer = measurer,
            text = String.format(Locale.US, "MW CORE  %03d° / %+02d°", scene.galacticCore.azDeg.toInt(), scene.galacticCore.altDeg.toInt()),
            center = gcPt + Offset(0f, -24.dp.toPx()),
            textColor = MwCyan,
            fontSizeSp = 8.5f
        )
    }

    // 4) All 12 offline bright catalog stars (Polaris, Sirius, Vega, etc.)
    scene.brightStars.forEach { star ->
        val sPt = SkyArProjection.projectOffset(star.azDeg, star.altDeg, basis, marginFactor = 0.08f)
        if (sPt != null && star.altDeg > -8f) {
            val col = Color(star.colorHex)
            drawCircle(col.copy(alpha = 0.28f), 7.dp.toPx(), sPt)
            drawCircle(col, 2.8.dp.toPx(), sPt)
            val showLabel = calibrateMode || star.altDeg > 2f
            if (showLabel) {
                drawHaloText(
                    measurer = measurer,
                    text = star.name.uppercase(Locale.US),
                    center = sPt + Offset(0f, 12.dp.toPx()),
                    textColor = col.copy(alpha = 0.92f),
                    fontSizeSp = 7.8f,
                    bold = star.name == "Polaris" || calibrateMode
                )
            }
        }
    }
}

private fun DrawScope.drawCrossingBeams(
    measurer: TextMeasurer,
    crossings: List<HorizonCrossing>,
    basis: CameraBasis3D,
    color: Color,
    dashed: Boolean
) {
    val dash = if (dashed) PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) else null
    crossings.forEach { c ->
        val topCam = SkyArProjection.worldToCamera(SkyArProjection.altAzToWorld(c.azDeg, 18f), basis)
        val botCam = SkyArProjection.worldToCamera(SkyArProjection.altAzToWorld(c.azDeg, 0f), basis)
        val seg = SkyArProjection.clipAndProjectSegment(topCam, botCam, basis)
        if (seg != null) {
            drawLine(
                color = color.copy(alpha = 0.65f),
                start = seg.first,
                end = seg.second,
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = dash
            )
            drawFrostedPillTag(
                measurer = measurer,
                text = "${c.label} ${c.timeStr}",
                center = seg.second + Offset(0f, 24.dp.toPx()),
                textColor = color,
                bgColor = Color(0xCC0D0F14),
                borderColor = color.copy(alpha = 0.55f),
                fontSizeSp = 7.5f
            )
        }
    }
}
