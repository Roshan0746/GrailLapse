package com.roshan.graillapse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.ar.ArOrientationState
import com.roshan.graillapse.ar.SkyArProjection
import com.roshan.graillapse.ar.SkyArScene
import com.roshan.graillapse.ar.SkyCoord
import com.roshan.graillapse.ui.theme.GeistMono
import kotlin.math.abs

private val ArSunAmber = Color(0xFFFF9F0A)
private val ArMoonSilver = Color(0xFFE5E7EB)
private val ArMwIndigo = Color(0xFF818CF8)
private val ArMwCyan = Color(0xFF38BDF8)
private val ArNorthRed = Color(0xFFEF4444)

@Composable
fun SkyArCanvasOverlay(
    scene: SkyArScene,
    orientation: ArOrientationState,
    hFovDeg: Float,
    vFovDeg: Float,
    showSun: Boolean,
    showMoon: Boolean,
    showMilkyWay: Boolean,
    calibrateMode: Boolean,
    onHorizontalScrubDeltaHours: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    if (size.width > 0) {
                        val deltaHrs = -(dragAmount / size.width.toFloat()) * 16f
                        onHorizontalScrubDeltaHours(deltaHrs)
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val camAz = orientation.azimuthDeg
        val camPitch = orientation.pitchDeg
        val camRoll = orientation.rollDeg

        // 1) Altitude dashed rings (-15°, +30°, +60°) & Horizon 0° line
        drawAltitudeRing(-15f, Color.White.copy(alpha = 0.14f), true, camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h)
        drawAltitudeRing(30f, Color.White.copy(alpha = 0.18f), true, camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h)
        drawAltitudeRing(60f, Color.White.copy(alpha = 0.18f), true, camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h)
        drawAltitudeRing(0f, Color(0xFF22C55E).copy(alpha = 0.55f), false, camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h)

        // Cardinal compass labels along 0° horizon
        val cardinals = listOf(
            0f to "N", 45f to "NE", 90f to "E", 135f to "SE",
            180f to "S", 225f to "SW", 270f to "W", 315f to "NW"
        )
        cardinals.forEach { (az, lbl) ->
            val pt = SkyArProjection.projectOffset(az, 0f, camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h)
            if (pt != null) {
                val isNorth = lbl == "N"
                drawLabelTag(
                    measurer = measurer,
                    text = lbl,
                    center = pt,
                    textColor = if (isNorth) ArNorthRed else Color.White,
                    bgColor = if (isNorth) ArNorthRed.copy(alpha = 0.20f) else Color(0xAA0E0F11)
                )
            }
        }

        // 2) Milky Way dust plane + Galactic Core + Bright J2000 stars
        if (showMilkyWay) {
            drawSkyPath(scene.galacticPlane, ArMwIndigo.copy(alpha = 0.28f), 14.dp.toPx(), camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h)
            drawSkyPath(scene.galacticPlane, ArMwCyan.copy(alpha = 0.65f), 2.2.dp.toPx(), camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h)

            val gcPt = SkyArProjection.projectOffset(
                scene.galacticCore.azDeg, scene.galacticCore.altDeg,
                camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h
            )
            if (gcPt != null) {
                drawCircle(ArMwIndigo.copy(alpha = 0.35f), 20.dp.toPx(), gcPt)
                drawCircle(ArMwCyan, 6.dp.toPx(), gcPt)
                drawLabelTag(measurer, "MW CORE", gcPt + Offset(0f, -24.dp.toPx()), ArMwCyan, Color(0xCC0E0F11))
            }

            scene.brightStars.forEach { star ->
                val sPt = SkyArProjection.projectOffset(
                    star.azDeg, star.altDeg, camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h
                )
                if (sPt != null && star.altDeg > -5f) {
                    val col = Color(star.colorHex)
                    drawCircle(col.copy(alpha = 0.32f), 7.dp.toPx(), sPt)
                    drawCircle(col, 3.dp.toPx(), sPt)
                    if (calibrateMode || star.name == "Polaris" || star.name == "Sirius" || star.name == "Vega") {
                        drawLabelTag(measurer, star.name.uppercase(), sPt + Offset(0f, 15.dp.toPx()), col, Color(0x990E0F11))
                    }
                }
            }
        }

        // 3) Sun 24h path + hourly ticks + glowing disc
        if (showSun) {
            drawSkyPath(scene.sunPath24h, ArSunAmber.copy(alpha = 0.72f), 2.5.dp.toPx(), camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h)
            scene.sunPath24h.forEach { p ->
                if (p.label.isNotEmpty() && p.altDeg > -12f) {
                    val pt = SkyArProjection.projectOffset(p.azDeg, p.altDeg, camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h)
                    if (pt != null) {
                        drawCircle(ArSunAmber, 3.dp.toPx(), pt)
                        drawLabelTag(measurer, p.label, pt + Offset(0f, -15.dp.toPx()), ArSunAmber, Color(0x990E0F11))
                    }
                }
            }
            val sunPt = SkyArProjection.projectOffset(
                scene.sunNow.azDeg, scene.sunNow.altDeg, camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h
            )
            if (sunPt != null) {
                drawCircle(ArSunAmber.copy(alpha = 0.25f), 26.dp.toPx(), sunPt)
                drawCircle(ArSunAmber.copy(alpha = 0.55f), 16.dp.toPx(), sunPt)
                drawCircle(ArSunAmber, 10.dp.toPx(), sunPt)
                drawLabelTag(measurer, "SUN", sunPt + Offset(0f, 26.dp.toPx()), ArSunAmber, Color(0xCC0E0F11))
            }
        }

        // 4) Moon 24h path + phase-shaded disc
        if (showMoon) {
            drawSkyPath(scene.moonPath24h, ArMoonSilver.copy(alpha = 0.62f), 2.dp.toPx(), camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h)
            val moonPt = SkyArProjection.projectOffset(
                scene.moonNow.azDeg, scene.moonNow.altDeg, camAz, camPitch, camRoll, hFovDeg, vFovDeg, w, h
            )
            if (moonPt != null) {
                val r = 11.dp.toPx()
                drawCircle(Color(0xFF27272A), r, moonPt)
                val sweep = (scene.moonIllum * 360f).coerceIn(25f, 360f)
                drawArc(
                    color = ArMoonSilver,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = true,
                    topLeft = Offset(moonPt.x - r, moonPt.y - r),
                    size = Size(r * 2f, r * 2f)
                )
                drawCircle(ArMoonSilver, r, moonPt, style = Stroke(1.5.dp.toPx()))
                val pct = (scene.moonIllum * 100f).toInt()
                drawLabelTag(measurer, "MOON $pct%", moonPt + Offset(0f, 22.dp.toPx()), ArMoonSilver, Color(0xCC0E0F11))
            }
        }

        // 5) Center Calibration Crosshair
        if (calibrateMode) {
            val c = Offset(w * 0.5f, h * 0.5f)
            val rad = 26.dp.toPx()
            drawCircle(ArSunAmber, rad, c, style = Stroke(2.dp.toPx()))
            drawLine(ArSunAmber, Offset(c.x - rad * 1.5f, c.y), Offset(c.x + rad * 1.5f, c.y), 1.5.dp.toPx())
            drawLine(ArSunAmber, Offset(c.x, c.y - rad * 1.5f), Offset(c.x, c.y + rad * 1.5f), 1.5.dp.toPx())
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAltitudeRing(
    altDeg: Float,
    color: Color,
    dashed: Boolean,
    camAz: Float,
    camPitch: Float,
    camRoll: Float,
    hFov: Float,
    vFov: Float,
    w: Float,
    h: Float
) {
    val path = Path()
    var started = false
    var prevX = 0f
    for (azStep in 0..360 step 10) {
        val pt = SkyArProjection.projectOffset(azStep.toFloat(), altDeg, camAz, camPitch, camRoll, hFov, vFov, w, h)
        if (pt != null && (!started || abs(pt.x - prevX) < w * 0.65f)) {
            if (!started) {
                path.moveTo(pt.x, pt.y)
                started = true
            } else {
                path.lineTo(pt.x, pt.y)
            }
            prevX = pt.x
        } else {
            started = false
        }
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = if (dashed) 1.dp.toPx() else 1.8.dp.toPx(),
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 10f)) else null
        )
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSkyPath(
    coords: List<SkyCoord>,
    color: Color,
    strokePx: Float,
    camAz: Float,
    camPitch: Float,
    camRoll: Float,
    hFov: Float,
    vFov: Float,
    w: Float,
    h: Float
) {
    val path = Path()
    var started = false
    var prevX = 0f
    coords.forEach { c ->
        val pt = SkyArProjection.projectOffset(c.azDeg, c.altDeg, camAz, camPitch, camRoll, hFov, vFov, w, h)
        if (pt != null && (!started || abs(pt.x - prevX) < w * 0.6f)) {
            if (!started) {
                path.moveTo(pt.x, pt.y)
                started = true
            } else {
                path.lineTo(pt.x, pt.y)
            }
            prevX = pt.x
        } else {
            started = false
        }
    }
    drawPath(path = path, color = color, style = Stroke(width = strokePx, cap = StrokeCap.Round))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLabelTag(
    measurer: TextMeasurer,
    text: String,
    center: Offset,
    textColor: Color,
    bgColor: Color
) {
    val res = measurer.measure(
        text = text,
        style = TextStyle(
            fontFamily = GeistMono,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    )
    val padX = 5.dp.toPx()
    val padY = 2.dp.toPx()
    val boxW = res.size.width + padX * 2f
    val boxH = res.size.height + padY * 2f
    val left = center.x - boxW * 0.5f
    val top = center.y - boxH * 0.5f
    drawRoundRect(
        color = bgColor,
        topLeft = Offset(left, top),
        size = Size(boxW, boxH),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())
    )
    drawText(
        textLayoutResult = res,
        topLeft = Offset(left + padX, top + padY)
    )
}
