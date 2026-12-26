package com.roshan.graillapse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.roshan.graillapse.ar.ArOrientationState
import com.roshan.graillapse.ar.SkyArProjection
import com.roshan.graillapse.ar.SkyArScene
import com.roshan.graillapse.ui.skyar.MoonScaleMode
import com.roshan.graillapse.ui.skyar.drawAltAzDome
import com.roshan.graillapse.ui.skyar.drawEquatorialGrid
import com.roshan.graillapse.ui.skyar.drawMilkyWayAndStarsLayer
import com.roshan.graillapse.ui.skyar.drawMoonLayer
import com.roshan.graillapse.ui.skyar.drawSunLayer

private val CrosshairAmber = Color(0xFFFF9F0A)

/**
 * Thin 120Hz Compose Canvas orchestrator for GrailLapse's 3D Spherical Celestial Dome AR.
 * Delegates rendering to compact modular draw helpers under ui/skyar/ so ART register counts stay safe.
 */
@Composable
fun SkyArCanvasOverlay(
    scene: SkyArScene,
    orientation: ArOrientationState,
    hFovDeg: Float,
    vFovDeg: Float,
    showSun: Boolean,
    showMoon: Boolean,
    showMilkyWay: Boolean,
    showDome: Boolean = true,
    moonScaleMode: MoonScaleMode = MoonScaleMode.VIEW,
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
        val basis = SkyArProjection.buildBasis(
            camAzDeg = orientation.azimuthDeg,
            camPitchDeg = orientation.pitchDeg,
            camRollDeg = orientation.rollDeg,
            hFovDeg = hFovDeg,
            widthPx = w,
            heightPx = h
        )

        // 1) Full 3D Spherical Alt-Az Dome Grid + Circular Horizon Badges
        if (showDome) {
            drawAltAzDome(measurer = measurer, basis = basis)
        }

        // 2) Real Celestial Equatorial Grid (cyan RA/Dec) + Milky Way Ribbon + Great Rift + 12 Stars
        if (showMilkyWay) {
            drawEquatorialGrid(measurer = measurer, scene = scene, basis = basis)
            drawMilkyWayAndStarsLayer(
                measurer = measurer,
                scene = scene,
                basis = basis,
                calibrateMode = calibrateMode
            )
        }

        // 3) Elevation-aware Sun Arc (10-min), Rise/Set Beams & 4-Tier Dynamic Disc
        if (showSun) {
            drawSunLayer(measurer = measurer, scene = scene, basis = basis, hFovDeg = hFovDeg)
        }

        // 4) True Angular-Size Moon (REAL 0.52° / 2.5× / GUIDE), Phase Shadow & 3-Tier Tint
        if (showMoon) {
            drawMoonLayer(
                measurer = measurer,
                scene = scene,
                basis = basis,
                hFovDeg = hFovDeg,
                scaleMode = moonScaleMode
            )
        }

        // 5) Center Calibration Crosshair
        if (calibrateMode) {
            val c = Offset(w * 0.5f, h * 0.5f)
            val rad = 26.dp.toPx()
            drawCircle(CrosshairAmber, rad, c, style = Stroke(2.dp.toPx()))
            drawLine(CrosshairAmber, Offset(c.x - rad * 1.5f, c.y), Offset(c.x + rad * 1.5f, c.y), 1.5.dp.toPx())
            drawLine(CrosshairAmber, Offset(c.x, c.y - rad * 1.5f), Offset(c.x, c.y + rad * 1.5f), 1.5.dp.toPx())
        }
    }
}
