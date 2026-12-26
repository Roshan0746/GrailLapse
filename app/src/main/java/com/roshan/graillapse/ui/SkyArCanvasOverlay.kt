package com.roshan.graillapse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.roshan.graillapse.ar.ArOrientationState
import com.roshan.graillapse.ar.SkyArProjection
import com.roshan.graillapse.ar.SkyArScene
import com.roshan.graillapse.ui.skyar.LabelRectTracker
import com.roshan.graillapse.ui.skyar.MoonScaleMode
import com.roshan.graillapse.ui.skyar.SkyArTextureCache
import com.roshan.graillapse.ui.skyar.SkyArTextures
import com.roshan.graillapse.ui.skyar.drawAltAzDome
import com.roshan.graillapse.ui.skyar.drawEquatorialGrid
import com.roshan.graillapse.ui.skyar.drawMilkyWayAndStarsLayer
import com.roshan.graillapse.ui.skyar.drawMoonLayer
import com.roshan.graillapse.ui.skyar.drawSunLayer

private val CrosshairAmber = Color(0xFFFF9F0A)

/**
 * Thin 120Hz Compose Canvas orchestrator for GrailLapse's 3D Spherical Celestial Dome AR.
 * Decodes RGBA sky textures once off the main thread and delegates rendering to compact helpers
 * under ui/skyar/ so ART register counts stay safe.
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
    val context = LocalContext.current
    val measurer = rememberTextMeasurer()
    val labelTracker = remember { LabelRectTracker() }
    val textures by produceState(
        initialValue = SkyArTextureCache.peek() ?: SkyArTextures(),
        key1 = context
    ) {
        value = SkyArTextureCache.loadOnce(context)
    }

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
        labelTracker.reset()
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
            drawAltAzDome(measurer = measurer, basis = basis, tracker = labelTracker)
        }

        // 2) Real Celestial Equatorial Grid (cyan RA/Dec) + Real Milky Way RGBA Band + 12 Stars
        if (showMilkyWay) {
            drawEquatorialGrid(measurer = measurer, scene = scene, basis = basis, tracker = labelTracker)
            drawMilkyWayAndStarsLayer(
                measurer = measurer,
                scene = scene,
                basis = basis,
                calibrateMode = calibrateMode,
                textures = textures,
                tracker = labelTracker
            )
        }

        // 3) Elevation-aware Sun Arc (10-min), Rise/Set Beams & Real Photosphere Sun
        if (showSun) {
            drawSunLayer(
                measurer = measurer,
                scene = scene,
                basis = basis,
                hFovDeg = hFovDeg,
                sunBitmap = textures.sun,
                tracker = labelTracker
            )
        }

        // 4) True Angular-Size Real Moon Texture, Terminator Shadow & 3-Tier Tint
        if (showMoon) {
            drawMoonLayer(
                measurer = measurer,
                scene = scene,
                basis = basis,
                hFovDeg = hFovDeg,
                scaleMode = moonScaleMode,
                moonBitmap = textures.moon,
                tracker = labelTracker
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
