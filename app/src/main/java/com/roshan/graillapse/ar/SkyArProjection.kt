package com.roshan.graillapse.ar

import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

data class ProjectedPoint(
    val x: Float,
    val y: Float,
    val visible: Boolean
)

/**
 * Fast spherical-to-screen pinhole projection for 120Hz Compose Canvas Sky AR rendering.
 */
object SkyArProjection {

    fun project(
        azDeg: Float,
        altDeg: Float,
        camAzDeg: Float,
        camPitchDeg: Float,
        camRollDeg: Float,
        hFovDeg: Float,
        vFovDeg: Float,
        widthPx: Float,
        heightPx: Float
    ): ProjectedPoint {
        val dAz = ArOrientationTracker.wrap180(azDeg - camAzDeg)
        val dAlt = altDeg - camPitchDeg

        // Back-hemisphere cull
        if (kotlin.math.abs(dAz) > 95f && kotlin.math.abs(dAlt) < 75f) {
            return ProjectedPoint(0f, 0f, false)
        }

        val rollRad = Math.toRadians(camRollDeg.toDouble()).toFloat()
        val rx = dAz * cos(rollRad) - dAlt * sin(rollRad)
        val ry = dAz * sin(rollRad) + dAlt * cos(rollRad)

        val nx = rx / (hFovDeg * 0.5f).coerceAtLeast(10f)
        val ny = -ry / (vFovDeg * 0.5f).coerceAtLeast(10f)

        val px = widthPx * 0.5f + nx * (widthPx * 0.5f)
        val py = heightPx * 0.5f + ny * (heightPx * 0.5f)
        val inBounds = px in -widthPx * 0.35f..widthPx * 1.35f && py in -heightPx * 0.35f..heightPx * 1.35f
        return ProjectedPoint(px, py, inBounds)
    }

    fun projectOffset(
        azDeg: Float,
        altDeg: Float,
        camAzDeg: Float,
        camPitchDeg: Float,
        camRollDeg: Float,
        hFovDeg: Float,
        vFovDeg: Float,
        widthPx: Float,
        heightPx: Float
    ): Offset? {
        val p = project(azDeg, altDeg, camAzDeg, camPitchDeg, camRollDeg, hFovDeg, vFovDeg, widthPx, heightPx)
        return if (p.visible) Offset(p.x, p.y) else null
    }

    fun focalHalfScale(fovDeg: Float): Float = tan(Math.toRadians(fovDeg * 0.5)).toFloat()
}
