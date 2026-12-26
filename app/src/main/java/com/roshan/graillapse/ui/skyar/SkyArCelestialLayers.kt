package com.roshan.graillapse.ui.skyar

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.roshan.graillapse.ar.CameraBasis3D
import com.roshan.graillapse.ar.GalacticRibbonPoint
import com.roshan.graillapse.ar.HorizonCrossing
import com.roshan.graillapse.ar.SkyArProjection
import com.roshan.graillapse.ar.SkyArScene
import com.roshan.graillapse.ar.Vec3
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

private val SunAmber = Color(0xFFFF9F0A)
private val SunLabelBright = Color(0xFFFFE082)
private val SunNoonHalo = Color(0xFFFFC24B)
private val SunGoldenCore = Color(0xFFFF8C1A)
private val SunGoldenGlow = Color(0xFFFF5A1F)
private val SunCivilRed = Color(0xFFC94A32)
private val SunGhost = Color(0xFF6B5054)

private val MoonLabelBright = Color(0xFFF1F5F9)
private val MoonHighColor = Color(0xFFE8EDF6)
private val MoonLowTint = Color(0xFFF0D9B5)
private val MoonGhost = Color(0xFF635D66)

private val MwIndigo = Color(0xFF6366F1)
private val MwCyan = Color(0xFF7DD3FC)

private const val MW_HALF_SPAN_DEG = 80f
// Increased 1.45x over previous 1.65f (~2.39f) so Sagittarius core & dust lanes pop boldly
private const val MW_WIDTH_SCALE = 2.39f
private const val MW_MAX_VERTS = 48 * 6 * 2

// Pre-allocated native paints & vertex/UV buffers for zero per-frame allocations at 120Hz
private val mwMeshPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
private val mwVertsAbove = FloatArray(MW_MAX_VERTS)
private val mwTexsAbove = FloatArray(MW_MAX_VERTS)
private val mwVertsBelow = FloatArray(MW_MAX_VERTS)
private val mwTexsBelow = FloatArray(MW_MAX_VERTS)
private val texPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
private val tmpDstRect = RectF()

private val sunGoldenFilter = ColorMatrixColorFilter(
    ColorMatrix(
        floatArrayOf(
            1.08f, 0f, 0f, 0f, 18f,
            0f, 0.72f, 0f, 0f, 0f,
            0f, 0f, 0.36f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)
private val sunTwilightFilter = ColorMatrixColorFilter(
    ColorMatrix(
        floatArrayOf(
            0.95f, 0f, 0f, 0f, 10f,
            0f, 0.42f, 0f, 0f, 0f,
            0f, 0f, 0.28f, 0f, 0f,
            0f, 0f, 0f, 0.88f, 0f
        )
    )
)
private val sunGhostFilter = ColorMatrixColorFilter(
    ColorMatrix().apply { setSaturation(0.22f) }.apply {
        postConcat(
            ColorMatrix(
                floatArrayOf(
                    0.82f, 0f, 0f, 0f, 16f,
                    0f, 0.58f, 0f, 0f, 0f,
                    0f, 0f, 0.60f, 0f, 4f,
                    0f, 0f, 0f, 0.45f, 0f
                )
            )
        )
    }
)
private val moonWarmFilter = ColorMatrixColorFilter(
    ColorMatrix(
        floatArrayOf(
            0.98f, 0f, 0f, 0f, 6f,
            0f, 0.88f, 0f, 0f, 2f,
            0f, 0f, 0.72f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)
private val moonGhostFilter = ColorMatrixColorFilter(
    ColorMatrix().apply { setSaturation(0.18f) }.apply {
        postConcat(
            ColorMatrix(
                floatArrayOf(
                    0.76f, 0f, 0f, 0f, 10f,
                    0f, 0.68f, 0f, 0f, 2f,
                    0f, 0f, 0.74f, 0f, 6f,
                    0f, 0f, 0f, 0.45f, 0f
                )
            )
        )
    }
)

private fun isTooCloseToCrossings(pt: Offset, crossingPts: List<Offset>, minDistPx: Float): Boolean {
    for (i in 0 until crossingPts.size) {
        val c = crossingPts[i]
        if (hypot(pt.x - c.x, pt.y - c.y) < minDistPx) return true
    }
    return false
}

/**
 * Bold elevation-aware Sun 24h arc (4.5dp above / 2.5dp dashed below),
 * exact round-hour 13.5sp crisp halo labels, RISE/SET pills, and >=68dp real photosphere Sun.
 */
internal fun DrawScope.drawSunLayer(
    measurer: TextMeasurer,
    scene: SkyArScene,
    basis: CameraBasis3D,
    hFovDeg: Float,
    sunBitmap: Bitmap?,
    tracker: LabelRectTracker
) {
    drawClippedSkyCurve(
        coords = scene.sunPath24h,
        basis = basis,
        aboveColor = SunAmber.copy(alpha = 0.94f),
        aboveStrokePx = 4.5.dp.toPx(),
        belowColor = SunCivilRed.copy(alpha = 0.62f),
        belowStrokePx = 2.5.dp.toPx(),
        splitByHorizon = true,
        dashedAbove = false,
        dashedBelow = true
    )

    val crossingPts = drawCrossingBeams(
        measurer = measurer,
        crossings = scene.sunCrossings,
        basis = basis,
        color = SunGoldenCore,
        dashed = false,
        tracker = tracker
    )

    val sunPt = SkyArProjection.projectOffset(scene.sunNow.azDeg, scene.sunNow.altDeg, basis, marginFactor = 0.15f)
    if (sunPt != null) {
        val alt = scene.sunNow.altDeg
        // Minimum visible Sun diameter: 68dp (radius >= 34dp)
        val coreR = SkyArProjection.angularRadiusPx(0.27f * 7.5f, hFovDeg, basis.widthPx)
            .coerceAtLeast(34.dp.toPx())
            .coerceAtMost(46.dp.toPx())
        drawPhotosphereSun(sunPt, coreR, alt, sunBitmap)
        val tagColor = when {
            alt > -6f -> SunLabelBright
            else -> Color(0xFFD1B3B8)
        }
        drawHaloText(
            measurer = measurer,
            text = String.format(Locale.US, "SUN %+.0f°", alt),
            center = sunPt + Offset(0f, coreR + 18.dp.toPx()),
            textColor = tagColor,
            fontSizeSp = 13.5f,
            bold = true,
            tracker = tracker,
            preferUp = false,
            skipIfCrowded = false
        )
    }

    // Deduplicated round-hour ticks skipped within 42dp of RISE/SET pills
    val seenHours = HashSet<String>(24)
    val minCrossDist = 42.dp.toPx()
    val dotR = 5.5.dp.toPx()
    scene.sunPath24h.forEach { p ->
        if (p.label.isNotEmpty() && p.altDeg > -20f && seenHours.add(p.label)) {
            val pt = SkyArProjection.projectOffset(p.azDeg, p.altDeg, basis, marginFactor = 0.08f)
            if (pt != null) {
                val above = p.altDeg >= 0f
                drawCircle(
                    color = if (above) SunAmber else SunCivilRed.copy(alpha = 0.78f),
                    radius = dotR,
                    center = pt
                )
                drawCircle(
                    color = Color(0xCC06070A),
                    radius = dotR,
                    center = pt,
                    style = Stroke(1.2.dp.toPx())
                )
                if (!isTooCloseToCrossings(pt, crossingPts, minCrossDist)) {
                    drawHaloText(
                        measurer = measurer,
                        text = p.label,
                        center = pt + Offset(0f, -18.dp.toPx()),
                        textColor = if (above) SunLabelBright else Color(0xFFE0A496),
                        fontSizeSp = 13.5f,
                        bold = true,
                        tracker = tracker,
                        preferUp = true,
                        skipIfCrowded = true
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawPhotosphereSun(
    center: Offset,
    coreR: Float,
    alt: Float,
    sunBitmap: Bitmap?
) {
    when {
        alt > 20f -> {
            drawCircle(SunNoonHalo.copy(alpha = 0.22f), coreR * 1.9f, center)
            drawCircle(SunNoonHalo.copy(alpha = 0.42f), coreR * 1.38f, center)
        }
        alt >= 0f -> {
            drawCircle(SunGoldenGlow.copy(alpha = 0.24f), coreR * 2.15f, center)
            drawCircle(SunGoldenGlow.copy(alpha = 0.44f), coreR * 1.48f, center)
        }
        alt >= -6f -> {
            drawCircle(SunCivilRed.copy(alpha = 0.28f), coreR * 1.65f, center)
        }
        else -> {
            drawDashedRing(center, coreR * 1.12f, SunGhost.copy(alpha = 0.82f), 1.8.dp.toPx())
        }
    }

    if (sunBitmap != null && !sunBitmap.isRecycled) {
        texPaint.colorFilter = when {
            alt > 20f -> null
            alt >= 0f -> sunGoldenFilter
            alt >= -6f -> sunTwilightFilter
            else -> sunGhostFilter
        }
        texPaint.alpha = 255
        val r = if (alt < -6f) coreR * 0.96f else coreR
        val ovalPath = Path().apply {
            addOval(Rect(center.x - r, center.y - r, center.x + r, center.y + r))
        }
        clipPath(ovalPath) {
            tmpDstRect.set(center.x - r * 1.04f, center.y - r * 1.04f, center.x + r * 1.04f, center.y + r * 1.04f)
            drawContext.canvas.nativeCanvas.drawBitmap(sunBitmap, null, tmpDstRect, texPaint)
        }
    } else {
        val fallbackColor = when {
            alt > 20f -> SunLabelBright
            alt >= 0f -> SunGoldenCore
            alt >= -6f -> SunCivilRed
            else -> SunGhost.copy(alpha = 0.45f)
        }
        drawCircle(fallbackColor, coreR, center)
    }
}

/**
 * Bold Moon 24h arc (4dp above / 2.5dp dashed below), exact round-hour 13.5sp crisp halo labels,
 * REAL 0.52° (with 24dp locator ring), 2.5× VIEW (>=48dp), GUIDE (>=72dp), real lunar texture & phase shadow.
 */
internal fun DrawScope.drawMoonLayer(
    measurer: TextMeasurer,
    scene: SkyArScene,
    basis: CameraBasis3D,
    hFovDeg: Float,
    scaleMode: MoonScaleMode,
    moonBitmap: Bitmap?,
    tracker: LabelRectTracker
) {
    drawClippedSkyCurve(
        coords = scene.moonPath24h,
        basis = basis,
        aboveColor = MoonHighColor.copy(alpha = 0.88f),
        aboveStrokePx = 4.dp.toPx(),
        belowColor = MoonGhost.copy(alpha = 0.56f),
        belowStrokePx = 2.5.dp.toPx(),
        splitByHorizon = true,
        dashedAbove = false,
        dashedBelow = true
    )

    val crossingPts = drawCrossingBeams(
        measurer = measurer,
        crossings = scene.moonCrossings,
        basis = basis,
        color = MoonLowTint.copy(alpha = 0.88f),
        dashed = true,
        tracker = tracker
    )

    val moonPt = SkyArProjection.projectOffset(scene.moonNow.azDeg, scene.moonNow.altDeg, basis, marginFactor = 0.15f)
    if (moonPt != null) {
        val alt = scene.moonNow.altDeg
        val realRadiusPx = SkyArProjection.angularRadiusPx(
            scene.moonAngularDiamDeg.coerceIn(0.45f, 0.60f) * 0.5f,
            hFovDeg,
            basis.widthPx
        ).coerceAtLeast(3.5.dp.toPx())
        val discR = when (scaleMode) {
            MoonScaleMode.REAL -> realRadiusPx
            MoonScaleMode.VIEW -> (realRadiusPx * scaleMode.multiplier).coerceAtLeast(24.dp.toPx()) // 48dp min diam
            MoonScaleMode.GUIDE -> (realRadiusPx * scaleMode.multiplier).coerceAtLeast(36.dp.toPx()) // 72dp min diam
        }
        val litColor = when {
            alt > 20f -> MoonLabelBright
            alt >= 0f -> MoonLowTint
            else -> MoonGhost.copy(alpha = 0.45f)
        }
        val waxing = scene.moonPhaseAngleDeg in 0f..180f

        drawTexturedMoon(moonPt, discR, alt, scene.moonIllum, waxing, scaleMode, litColor, moonBitmap)

        val pct = (scene.moonIllum * 100f).toInt()
        val labelOffset = if (scaleMode == MoonScaleMode.REAL) 24.dp.toPx() + 18.dp.toPx() else discR + 18.dp.toPx()
        drawHaloText(
            measurer = measurer,
            text = String.format(Locale.US, "MOON %d%% • %.2f°", pct, scene.moonAngularDiamDeg),
            center = moonPt + Offset(0f, labelOffset),
            textColor = if (alt >= 0f) MoonLabelBright else Color(0xFFBDB6C2),
            fontSizeSp = 13.5f,
            bold = true,
            tracker = tracker,
            preferUp = false,
            skipIfCrowded = false
        )
    }

    val seenHours = HashSet<String>(24)
    val minCrossDist = 42.dp.toPx()
    val dotR = 5.5.dp.toPx()
    scene.moonPath24h.forEach { p ->
        if (p.label.isNotEmpty() && p.altDeg > -14f && seenHours.add(p.label)) {
            val pt = SkyArProjection.projectOffset(p.azDeg, p.altDeg, basis, marginFactor = 0.08f)
            if (pt != null) {
                val above = p.altDeg >= 0f
                drawCircle(
                    color = if (above) MoonLabelBright else MoonGhost.copy(alpha = 0.78f),
                    radius = dotR,
                    center = pt
                )
                drawCircle(
                    color = Color(0xCC06070A),
                    radius = dotR,
                    center = pt,
                    style = Stroke(1.2.dp.toPx())
                )
                if (!isTooCloseToCrossings(pt, crossingPts, minCrossDist)) {
                    drawHaloText(
                        measurer = measurer,
                        text = p.label,
                        center = pt + Offset(0f, 18.dp.toPx()),
                        textColor = if (above) MoonLabelBright else Color(0xFFC2BBC6),
                        fontSizeSp = 13.5f,
                        bold = true,
                        tracker = tracker,
                        preferUp = false,
                        skipIfCrowded = true
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawTexturedMoon(
    center: Offset,
    discR: Float,
    alt: Float,
    illum: Float,
    waxing: Boolean,
    scaleMode: MoonScaleMode,
    litColor: Color,
    moonBitmap: Bitmap?
) {
    if (scaleMode == MoonScaleMode.REAL) {
        drawDashedRing(center, 24.dp.toPx(), litColor.copy(alpha = 0.85f), 1.6.dp.toPx())
    }

    val ovalRect = Rect(center.x - discR, center.y - discR, center.x + discR, center.y + discR)
    val fullOval = Path().apply { addOval(ovalRect) }
    val litPhase = buildMoonPhasePath(center, discR, illum, waxing)

    if (moonBitmap != null && !moonBitmap.isRecycled) {
        texPaint.colorFilter = when {
            alt > 20f -> null
            alt >= 0f -> moonWarmFilter
            else -> moonGhostFilter
        }
        texPaint.alpha = 255
        clipPath(fullOval) {
            tmpDstRect.set(
                center.x - discR * 1.03f,
                center.y - discR * 1.03f,
                center.x + discR * 1.03f,
                center.y + discR * 1.03f
            )
            drawContext.canvas.nativeCanvas.drawBitmap(moonBitmap, null, tmpDstRect, texPaint)

            if (illum < 0.99f) {
                val shadowPath = Path().apply { op(fullOval, litPhase, PathOperation.Difference) }
                drawPath(
                    path = shadowPath,
                    color = if (alt < 0f) Color(0x8806070B) else Color(0xD806070B)
                )
            }
        }
    } else {
        drawCircle(color = Color(0xCC181A20), radius = discR, center = center)
        drawPath(path = litPhase, color = litColor)
    }

    if (alt < 0f) {
        drawDashedRing(center, discR + 3.dp.toPx(), MoonGhost.copy(alpha = 0.84f), 1.5.dp.toPx())
    } else {
        drawCircle(litColor.copy(alpha = 0.72f), discR, center, style = Stroke(1.2.dp.toPx()))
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
        path.arcTo(termOval, 90f, if (k > 0f) 180f else -180f, forceMoveTo = false)
    } else {
        path.arcTo(oval, 90f, 180f, forceMoveTo = true)
        path.arcTo(termOval, -90f, if (k > 0f) 180f else -180f, forceMoveTo = false)
    }
    path.close()
    return path
}

/**
 * True J2000 Milky Way rendered with the real photorealistic RGBA WebP band (1.45× wider,
 * 0.95 alpha above / 0.60 below horizon), delicate cyan spine, 11.5sp MW CORE pill below bulge,
 * sidereal 24h path, and 12 bright catalog stars.
 */
internal fun DrawScope.drawMilkyWayAndStarsLayer(
    measurer: TextMeasurer,
    scene: SkyArScene,
    basis: CameraBasis3D,
    calibrateMode: Boolean,
    textures: SkyArTextures,
    tracker: LabelRectTracker
) {
    drawCurvedMilkyWayTexture(scene.galacticRibbon, basis, textures)

    drawClippedSkyCurve(
        coords = scene.galacticPlane,
        basis = basis,
        aboveColor = MwCyan.copy(alpha = 0.48f),
        aboveStrokePx = 1.6.dp.toPx(),
        belowColor = MwIndigo.copy(alpha = 0.34f),
        belowStrokePx = 1.2.dp.toPx(),
        splitByHorizon = true,
        dashedAbove = false,
        dashedBelow = true
    )

    drawClippedSkyCurve(
        coords = scene.galacticCorePath24h,
        basis = basis,
        aboveColor = MwCyan.copy(alpha = 0.62f),
        aboveStrokePx = 2.2.dp.toPx(),
        belowColor = MwIndigo.copy(alpha = 0.36f),
        belowStrokePx = 1.6.dp.toPx(),
        splitByHorizon = true,
        dashedAbove = true,
        dashedBelow = true
    )

    val crossingPts = drawCrossingBeams(
        measurer = measurer,
        crossings = scene.galacticCoreCrossings,
        basis = basis,
        color = MwCyan,
        dashed = true,
        tracker = tracker
    )

    SkyArProjection.projectOffset(scene.galacticCore.azDeg, scene.galacticCore.altDeg, basis, 0.14f)?.let { gcPt ->
        drawCircle(MwCyan.copy(alpha = 0.72f), 11.dp.toPx(), gcPt, style = Stroke(1.5.dp.toPx()))
        drawCircle(MwCyan, 3.5.dp.toPx(), gcPt)
        drawFrostedPillTag(
            measurer = measurer,
            text = String.format(Locale.US, "MW CORE  %03d° / %+02d°", scene.galacticCore.azDeg.toInt(), scene.galacticCore.altDeg.toInt()),
            center = gcPt + Offset(0f, 34.dp.toPx()),
            textColor = MwCyan,
            bgColor = Color(0xCC0B0D14),
            borderColor = MwCyan.copy(alpha = 0.55f),
            fontSizeSp = 11.5f,
            tracker = tracker,
            preferUp = false,
            skipIfCrowded = false
        )
    }

    val seenHours = HashSet<String>(24)
    val minCrossDist = 42.dp.toPx()
    scene.galacticCorePath24h.forEach { p ->
        if (p.label.isNotEmpty() && p.altDeg > -5f && seenHours.add(p.label)) {
            SkyArProjection.projectOffset(p.azDeg, p.altDeg, basis, 0.06f)?.let { pt ->
                drawCircle(MwCyan.copy(alpha = 0.85f), 4.dp.toPx(), pt)
                if (!isTooCloseToCrossings(pt, crossingPts, minCrossDist)) {
                    drawHaloText(
                        measurer = measurer,
                        text = p.label,
                        center = pt + Offset(0f, -16.dp.toPx()),
                        textColor = MwCyan,
                        fontSizeSp = 12.5f,
                        bold = true,
                        tracker = tracker,
                        preferUp = true,
                        skipIfCrowded = true
                    )
                }
            }
        }
    }

    scene.brightStars.forEach { star ->
        val sPt = SkyArProjection.projectOffset(star.azDeg, star.altDeg, basis, marginFactor = 0.08f)
        if (sPt != null && star.altDeg > -8f) {
            val col = Color(star.colorHex)
            drawCircle(col.copy(alpha = 0.34f), 8.5.dp.toPx(), sPt)
            drawCircle(col, 3.6.dp.toPx(), sPt)
            val showLabel = calibrateMode || star.altDeg > 2f
            if (showLabel) {
                drawHaloText(
                    measurer = measurer,
                    text = star.name.uppercase(Locale.US),
                    center = sPt + Offset(0f, 16.dp.toPx()),
                    textColor = col,
                    fontSizeSp = 11.5f,
                    bold = star.name == "Polaris" || calibrateMode,
                    tracker = tracker,
                    preferUp = false,
                    skipIfCrowded = true
                )
            }
        }
    }
}

private fun DrawScope.drawCurvedMilkyWayTexture(
    ribbon: List<GalacticRibbonPoint>,
    basis: CameraBasis3D,
    textures: SkyArTextures
) {
    val bmp = textures.milkyWay ?: return
    val shader = textures.milkyWayShader ?: return
    if (bmp.isRecycled || ribbon.size < 2) return

    val stations = ArrayList<Pair<Float, GalacticRibbonPoint>>(34)
    for (i in ribbon.indices) {
        val p = ribbon[i]
        if (p.galacticLonDeg >= 360f - MW_HALF_SPAN_DEG && p.galacticLonDeg < 360f) {
            stations.add((p.galacticLonDeg - 360f) to p)
        }
    }
    for (i in ribbon.indices) {
        val p = ribbon[i]
        if (p.galacticLonDeg in 0f..MW_HALF_SPAN_DEG) {
            stations.add(p.galacticLonDeg to p)
        }
    }
    if (stations.size < 2) return

    val bmpW = bmp.width.toFloat()
    val bmpH = bmp.height.toFloat()
    var aboveIdx = 0
    var belowIdx = 0

    for (i in 0 until stations.size - 1) {
        val (lA, a) = stations[i]
        val (lB, b) = stations[i + 1]

        val cAW = SkyArProjection.altAzToWorld(a.center.azDeg, a.center.altDeg)
        val nAW = widenEdge(cAW, SkyArProjection.altAzToWorld(a.northEdge.azDeg, a.northEdge.altDeg), MW_WIDTH_SCALE)
        val sAW = widenEdge(cAW, SkyArProjection.altAzToWorld(a.southEdge.azDeg, a.southEdge.altDeg), MW_WIDTH_SCALE)

        val cBW = SkyArProjection.altAzToWorld(b.center.azDeg, b.center.altDeg)
        val nBW = widenEdge(cBW, SkyArProjection.altAzToWorld(b.northEdge.azDeg, b.northEdge.altDeg), MW_WIDTH_SCALE)
        val sBW = widenEdge(cBW, SkyArProjection.altAzToWorld(b.southEdge.azDeg, b.southEdge.altDeg), MW_WIDTH_SCALE)

        val nACam = SkyArProjection.worldToCamera(nAW, basis)
        val sACam = SkyArProjection.worldToCamera(sAW, basis)
        val nBCam = SkyArProjection.worldToCamera(nBW, basis)
        val sBCam = SkyArProjection.worldToCamera(sBW, basis)

        if (nACam.z <= SkyArProjection.NEAR_Z || sACam.z <= SkyArProjection.NEAR_Z ||
            nBCam.z <= SkyArProjection.NEAR_Z || sBCam.z <= SkyArProjection.NEAR_Z
        ) {
            continue
        }

        val pNA = SkyArProjection.projectCameraPoint(nACam, basis)
        val pSA = SkyArProjection.projectCameraPoint(sACam, basis)
        val pNB = SkyArProjection.projectCameraPoint(nBCam, basis)
        val pSB = SkyArProjection.projectCameraPoint(sBCam, basis)

        val maxSpan = basis.widthPx * 1.6f
        if (abs(pNA.x - pNB.x) > maxSpan || abs(pSA.x - pSB.x) > maxSpan ||
            abs(pNA.y - pNB.y) > maxSpan * 1.6f || abs(pSA.y - pSB.y) > maxSpan * 1.6f
        ) {
            continue
        }

        val uA = ((lA + MW_HALF_SPAN_DEG) / (MW_HALF_SPAN_DEG * 2f)) * bmpW
        val uB = ((lB + MW_HALF_SPAN_DEG) / (MW_HALF_SPAN_DEG * 2f)) * bmpW
        val isAbove = a.center.altDeg >= 0f || b.center.altDeg >= 0f

        if (isAbove && aboveIdx + 12 <= MW_MAX_VERTS) {
            writeQuad(mwVertsAbove, mwTexsAbove, aboveIdx, pNA, pSA, pNB, pSB, uA, uB, bmpH)
            aboveIdx += 12
        } else if (!isAbove && belowIdx + 12 <= MW_MAX_VERTS) {
            writeQuad(mwVertsBelow, mwTexsBelow, belowIdx, pNA, pSA, pNB, pSB, uA, uB, bmpH)
            belowIdx += 12
        }
    }

    val nc = drawContext.canvas.nativeCanvas
    mwMeshPaint.shader = shader
    if (belowIdx > 0) {
        mwMeshPaint.alpha = 153 // 0.60f below horizon
        nc.drawVertices(AndroidCanvas.VertexMode.TRIANGLES, belowIdx, mwVertsBelow, 0, mwTexsBelow, 0, null, 0, null, 0, 0, mwMeshPaint)
    }
    if (aboveIdx > 0) {
        mwMeshPaint.alpha = 242 // 0.95f above horizon
        nc.drawVertices(AndroidCanvas.VertexMode.TRIANGLES, aboveIdx, mwVertsAbove, 0, mwTexsAbove, 0, null, 0, null, 0, 0, mwMeshPaint)
    }
}

private fun writeQuad(
    verts: FloatArray,
    texs: FloatArray,
    idx: Int,
    pNA: Offset,
    pSA: Offset,
    pNB: Offset,
    pSB: Offset,
    uA: Float,
    uB: Float,
    bmpH: Float
) {
    verts[idx] = pNA.x; verts[idx + 1] = pNA.y; texs[idx] = uA; texs[idx + 1] = 0f
    verts[idx + 2] = pSA.x; verts[idx + 3] = pSA.y; texs[idx + 2] = uA; texs[idx + 3] = bmpH
    verts[idx + 4] = pNB.x; verts[idx + 5] = pNB.y; texs[idx + 4] = uB; texs[idx + 5] = 0f
    verts[idx + 6] = pNB.x; verts[idx + 7] = pNB.y; texs[idx + 6] = uB; texs[idx + 7] = 0f
    verts[idx + 8] = pSA.x; verts[idx + 9] = pSA.y; texs[idx + 8] = uA; texs[idx + 9] = bmpH
    verts[idx + 10] = pSB.x; verts[idx + 11] = pSB.y; texs[idx + 10] = uB; texs[idx + 11] = bmpH
}

private fun widenEdge(center: Vec3, edge: Vec3, scale: Float): Vec3 {
    val x = center.x + (edge.x - center.x) * scale
    val y = center.y + (edge.y - center.y) * scale
    val z = center.z + (edge.z - center.z) * scale
    val len = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f)
    return Vec3(x / len, y / len, z / len)
}

private fun DrawScope.drawCrossingBeams(
    measurer: TextMeasurer,
    crossings: List<HorizonCrossing>,
    basis: CameraBasis3D,
    color: Color,
    dashed: Boolean,
    tracker: LabelRectTracker
): List<Offset> {
    val dash = if (dashed) PathEffect.dashPathEffect(floatArrayOf(12f, 10f)) else null
    val placed = ArrayList<Offset>(crossings.size)
    crossings.forEach { c ->
        val topCam = SkyArProjection.worldToCamera(SkyArProjection.altAzToWorld(c.azDeg, 18f), basis)
        val botCam = SkyArProjection.worldToCamera(SkyArProjection.altAzToWorld(c.azDeg, 0f), basis)
        val seg = SkyArProjection.clipAndProjectSegment(topCam, botCam, basis)
        if (seg != null) {
            drawLine(
                color = color.copy(alpha = 0.78f),
                start = seg.first,
                end = seg.second,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = dash
            )
            val pillCenter = seg.second + Offset(0f, 32.dp.toPx())
            placed.add(pillCenter)
            drawFrostedPillTag(
                measurer = measurer,
                text = "${c.label} ${c.timeStr}",
                center = pillCenter,
                textColor = color,
                bgColor = Color(0xD80D0F14),
                borderColor = color.copy(alpha = 0.65f),
                fontSizeSp = 11.5f,
                tracker = tracker,
                preferUp = false,
                skipIfCrowded = false
            )
        }
    }
    return placed
}
