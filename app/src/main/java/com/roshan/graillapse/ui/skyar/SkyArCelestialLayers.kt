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
import kotlin.math.sqrt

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
private val MwCyan = Color(0xFF38BDF8)

private const val MW_HALF_SPAN_DEG = 80f
private const val MW_WIDTH_SCALE = 1.65f
private const val MW_MAX_VERTS = 48 * 6 * 2 // 48 segments * 6 vertices * 2 floats

// Pre-allocated native paint & color filters for zero per-frame allocations at 120Hz
private val mwMeshPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
    alpha = 235
}
private val mwVertsBuffer = FloatArray(MW_MAX_VERTS)
private val mwTexsBuffer = FloatArray(MW_MAX_VERTS)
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
                    0f, 0f, 0f, 0.42f, 0f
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
                    0f, 0f, 0f, 0.42f, 0f
                )
            )
        )
    }
)

/**
 * Elevation-aware Sun 24h arc (10-min samples), hourly haloed labels,
 * vertical Sunrise/Sunset meridian beams, and real solar photosphere RGBA texture.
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
        aboveColor = SunAmber.copy(alpha = 0.88f),
        aboveStrokePx = 3.dp.toPx(),
        belowColor = SunCivilRed.copy(alpha = 0.36f),
        belowStrokePx = 1.6.dp.toPx(),
        splitByHorizon = true,
        dashedAbove = false,
        dashedBelow = true
    )

    drawCrossingBeams(measurer, scene.sunCrossings, basis, SunGoldenCore, dashed = false, tracker = tracker)

    val sunPt = SkyArProjection.projectOffset(scene.sunNow.azDeg, scene.sunNow.altDeg, basis, marginFactor = 0.15f)
    if (sunPt != null) {
        val alt = scene.sunNow.altDeg
        val coreR = SkyArProjection.angularRadiusPx(0.27f * 4.6f, hFovDeg, basis.widthPx)
            .coerceIn(12.dp.toPx(), 20.dp.toPx())
        drawPhotosphereSun(sunPt, coreR, alt, sunBitmap)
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
            fontSizeSp = 9f,
            tracker = tracker,
            preferUp = false,
            skipIfCrowded = false
        )
    }

    // Lower-priority hourly Sun ticks drawn after primary Sun label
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
                    bold = above,
                    tracker = tracker,
                    preferUp = true,
                    skipIfCrowded = true
                )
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
            drawCircle(SunNoonHalo.copy(alpha = 0.24f), coreR * 2.1f, center)
            drawCircle(SunNoonHalo.copy(alpha = 0.45f), coreR * 1.45f, center)
        }
        alt >= 0f -> {
            drawCircle(SunGoldenGlow.copy(alpha = 0.24f), coreR * 2.6f, center)
            drawCircle(SunGoldenGlow.copy(alpha = 0.44f), coreR * 1.65f, center)
        }
        alt >= -6f -> {
            drawCircle(SunCivilRed.copy(alpha = 0.28f), coreR * 1.85f, center)
        }
        else -> {
            drawDashedRing(center, coreR * 1.18f, SunGhost.copy(alpha = 0.72f), 1.3.dp.toPx())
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
        val r = if (alt < -6f) coreR * 0.94f else coreR
        val ovalPath = Path().apply {
            addOval(Rect(center.x - r, center.y - r, center.x + r, center.y + r))
        }
        clipPath(ovalPath) {
            tmpDstRect.set(center.x - r * 1.04f, center.y - r * 1.04f, center.x + r * 1.04f, center.y + r * 1.04f)
            drawContext.canvas.nativeCanvas.drawBitmap(sunBitmap, null, tmpDstRect, texPaint)
        }
    } else {
        val fallbackColor = when {
            alt > 20f -> SunNoonCore
            alt >= 0f -> SunGoldenCore
            alt >= -6f -> SunCivilRed
            else -> SunGhost.copy(alpha = 0.42f)
        }
        drawCircle(fallbackColor, coreR, center)
    }
}

/**
 * True angular-size Moon with 3-way scale (REAL 0.52° / 2.5× / GUIDE 4.5×),
 * real lunar surface RGBA texture, terminator phase shadow, 3-tier altitude tint, & rise/set beams.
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
        aboveColor = MoonHighColor.copy(alpha = 0.74f),
        aboveStrokePx = 2.5.dp.toPx(),
        belowColor = MoonGhost.copy(alpha = 0.34f),
        belowStrokePx = 1.4.dp.toPx(),
        splitByHorizon = true,
        dashedAbove = false,
        dashedBelow = true
    )

    drawCrossingBeams(measurer, scene.moonCrossings, basis, MoonLowTint.copy(alpha = 0.72f), dashed = true, tracker = tracker)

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
        val waxing = scene.moonPhaseAngleDeg in 0f..180f

        drawTexturedMoon(moonPt, discR, alt, scene.moonIllum, waxing, scaleMode, litColor, moonBitmap)

        val pct = (scene.moonIllum * 100f).toInt()
        val labelOffset = if (scaleMode == MoonScaleMode.REAL) discR + 22.dp.toPx() else discR + 14.dp.toPx()
        drawHaloText(
            measurer = measurer,
            text = String.format(Locale.US, "MOON %d%% • %.2f°", pct, scene.moonAngularDiamDeg),
            center = moonPt + Offset(0f, labelOffset),
            textColor = litColor.copy(alpha = if (alt < 0f) 0.85f else 1f),
            fontSizeSp = 8.5f,
            tracker = tracker,
            preferUp = false,
            skipIfCrowded = false
        )
    }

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
                    bold = false,
                    tracker = tracker,
                    preferUp = false,
                    skipIfCrowded = true
                )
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
        drawDashedRing(center, (discR + 10.dp.toPx()).coerceAtLeast(15.dp.toPx()), litColor.copy(alpha = 0.65f), 1.dp.toPx())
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
        drawDashedRing(center, discR + 2.dp.toPx(), MoonGhost.copy(alpha = 0.78f), 1.1.dp.toPx())
    } else {
        drawCircle(litColor.copy(alpha = 0.65f), discR, center, style = Stroke(0.9.dp.toPx()))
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
 * True J2000 Milky Way rendered with the real photorealistic RGBA WebP band curved smoothly
 * along the 3D Galactic Plane (zero flat grey polygons), delicate cyan coordinate spine,
 * Sgr A* core badge placed 28dp below the bulge, sidereal 24h path, and 12 bright catalog stars.
 */
internal fun DrawScope.drawMilkyWayAndStarsLayer(
    measurer: TextMeasurer,
    scene: SkyArScene,
    basis: CameraBasis3D,
    calibrateMode: Boolean,
    textures: SkyArTextures,
    tracker: LabelRectTracker
) {
    // 1) Real curved photorealistic Milky Way RGBA band centered on Sgr A* (l = 0°, u = 0.5)
    drawCurvedMilkyWayTexture(scene.galacticRibbon, basis, textures)

    // Delicate cyan Galactic Plane spine line over the texture
    drawClippedSkyCurve(
        coords = scene.galacticPlane,
        basis = basis,
        aboveColor = MwCyan.copy(alpha = 0.36f),
        aboveStrokePx = 1.2.dp.toPx(),
        splitByHorizon = true,
        dashedAbove = false,
        dashedBelow = true
    )

    // 2) Sidereal Sgr A* Core 24h path + rise/set horizon beams
    drawClippedSkyCurve(
        coords = scene.galacticCorePath24h,
        basis = basis,
        aboveColor = MwCyan.copy(alpha = 0.50f),
        aboveStrokePx = 1.5.dp.toPx(),
        belowColor = MwIndigo.copy(alpha = 0.22f),
        belowStrokePx = 1.dp.toPx(),
        splitByHorizon = true,
        dashedAbove = true,
        dashedBelow = true
    )
    drawCrossingBeams(measurer, scene.galacticCoreCrossings, basis, MwCyan.copy(alpha = 0.72f), dashed = true, tracker = tracker)

    // 3) Galactic Core (Sgr A*) subtle reticle + badge placed 28dp BELOW bulge so core stays unobstructed
    SkyArProjection.projectOffset(scene.galacticCore.azDeg, scene.galacticCore.altDeg, basis, 0.14f)?.let { gcPt ->
        drawCircle(MwCyan.copy(alpha = 0.55f), 8.dp.toPx(), gcPt, style = Stroke(1.1.dp.toPx()))
        drawCircle(MwCyan, 2.5.dp.toPx(), gcPt)
        drawFrostedPillTag(
            measurer = measurer,
            text = String.format(Locale.US, "MW CORE  %03d° / %+02d°", scene.galacticCore.azDeg.toInt(), scene.galacticCore.altDeg.toInt()),
            center = gcPt + Offset(0f, 28.dp.toPx()),
            textColor = MwCyan,
            bgColor = Color(0xC20B0D14),
            borderColor = MwCyan.copy(alpha = 0.45f),
            fontSizeSp = 8.2f,
            tracker = tracker,
            preferUp = false,
            skipIfCrowded = false
        )
    }

    // 4) Sidereal hourly labels (lower priority, skipped if colliding)
    scene.galacticCorePath24h.forEach { p ->
        if (p.label.isNotEmpty() && p.altDeg > -5f) {
            SkyArProjection.projectOffset(p.azDeg, p.altDeg, basis, 0.06f)?.let { pt ->
                drawCircle(MwCyan.copy(alpha = 0.65f), 2.dp.toPx(), pt)
                drawHaloText(
                    measurer = measurer,
                    text = p.label,
                    center = pt + Offset(0f, -11.dp.toPx()),
                    textColor = MwCyan.copy(alpha = 0.82f),
                    fontSizeSp = 7.5f,
                    bold = false,
                    tracker = tracker,
                    preferUp = true,
                    skipIfCrowded = true
                )
            }
        }
    }

    // 5) 12 offline bright catalog stars (Polaris, Sirius, Vega, etc.)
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
                    bold = star.name == "Polaris" || calibrateMode,
                    tracker = tracker,
                    preferUp = false,
                    skipIfCrowded = true
                )
            }
        }
    }
}

/**
 * Maps skyar_milkyway_band.webp onto the true J2000 Galactic Plane (-80°..+80° in 5° steps)
 * using explicit UV coordinates via Canvas.drawVertices so Sgr A* stays locked at u = 0.5
 * even when half the arch extends behind the camera near plane.
 */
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
    var vIdx = 0

    for (i in 0 until stations.size - 1) {
        if (vIdx + 12 > MW_MAX_VERTS) break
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

        // Triangle 1: nA, sA, nB
        writeVertex(vIdx, pNA.x, pNA.y, uA, 0f)
        writeVertex(vIdx + 2, pSA.x, pSA.y, uA, bmpH)
        writeVertex(vIdx + 4, pNB.x, pNB.y, uB, 0f)
        // Triangle 2: nB, sA, sB
        writeVertex(vIdx + 6, pNB.x, pNB.y, uB, 0f)
        writeVertex(vIdx + 8, pSA.x, pSA.y, uA, bmpH)
        writeVertex(vIdx + 10, pSB.x, pSB.y, uB, bmpH)
        vIdx += 12
    }

    if (vIdx > 0) {
        mwMeshPaint.shader = shader
        drawContext.canvas.nativeCanvas.drawVertices(
            AndroidCanvas.VertexMode.TRIANGLES,
            vIdx,
            mwVertsBuffer,
            0,
            mwTexsBuffer,
            0,
            null,
            0,
            null,
            0,
            0,
            mwMeshPaint
        )
    }
}

private fun writeVertex(index: Int, x: Float, y: Float, u: Float, v: Float) {
    mwVertsBuffer[index] = x
    mwVertsBuffer[index + 1] = y
    mwTexsBuffer[index] = u
    mwTexsBuffer[index + 1] = v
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
                fontSizeSp = 7.5f,
                tracker = tracker,
                preferUp = false,
                skipIfCrowded = false
            )
        }
    }
}
