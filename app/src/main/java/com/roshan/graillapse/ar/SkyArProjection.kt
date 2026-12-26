package com.roshan.graillapse.ar

import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

data class Vec3(val x: Float, val y: Float, val z: Float)

data class ProjectedPoint(
    val x: Float,
    val y: Float,
    val zCam: Float,
    val visible: Boolean
)

data class CameraBasis3D(
    val right: Vec3,
    val up: Vec3,
    val forward: Vec3,
    val focalPx: Float,
    val centerX: Float,
    val centerY: Float,
    val widthPx: Float,
    val heightPx: Float
)

/**
 * True 3D spherical-to-camera-space pinhole projection with near-plane frustum clipping
 * (z_cam > 0.08f) so arcs and dome meridians never kink or wrap behind the camera.
 */
object SkyArProjection {

    const val NEAR_Z = 0.08f

    fun focalLengthPx(hFovDeg: Float, widthPx: Float): Float {
        val halfRad = Math.toRadians((hFovDeg * 0.5f).coerceIn(10f, 80f).toDouble())
        return (widthPx * 0.5f) / tan(halfRad).toFloat().coerceAtLeast(0.1f)
    }

    fun angularRadiusPx(angularRadiusDeg: Float, hFovDeg: Float, widthPx: Float): Float {
        val rad = Math.toRadians(angularRadiusDeg.coerceIn(0.05f, 30f).toDouble())
        return (tan(rad) * focalLengthPx(hFovDeg, widthPx)).toFloat()
    }

    /**
     * Converts horizontal (az 0°=N, 90°=E; alt 0°=horizon, +90°=zenith) to ENU unit vector.
     */
    fun altAzToWorld(azDeg: Float, altDeg: Float): Vec3 {
        val az = Math.toRadians(azDeg.toDouble())
        val alt = Math.toRadians(altDeg.toDouble())
        val cosAlt = cos(alt)
        return Vec3(
            x = (cosAlt * sin(az)).toFloat(),
            y = (cosAlt * cos(az)).toFloat(),
            z = sin(alt).toFloat()
        )
    }

    fun buildBasis(
        camAzDeg: Float,
        camPitchDeg: Float,
        camRollDeg: Float,
        hFovDeg: Float,
        widthPx: Float,
        heightPx: Float
    ): CameraBasis3D {
        val forward = altAzToWorld(camAzDeg, camPitchDeg)
        val azRad = Math.toRadians(camAzDeg.toDouble())
        val pitchRad = Math.toRadians(camPitchDeg.toDouble())
        val cosAz = cos(azRad).toFloat()
        val sinAz = sin(azRad).toFloat()
        val cosP = cos(pitchRad).toFloat()
        val sinP = sin(pitchRad).toFloat()

        // Level right/up vectors when roll = 0
        val right0 = Vec3(cosAz, -sinAz, 0f)
        val up0 = Vec3(-sinP * sinAz, -sinP * cosAz, cosP)

        val rRad = Math.toRadians(camRollDeg.toDouble())
        val cr = cos(rRad).toFloat()
        val sr = sin(rRad).toFloat()

        val right = Vec3(
            right0.x * cr + up0.x * sr,
            right0.y * cr + up0.y * sr,
            right0.z * cr + up0.z * sr
        )
        val up = Vec3(
            -right0.x * sr + up0.x * cr,
            -right0.y * sr + up0.y * cr,
            -right0.z * sr + up0.z * cr
        )
        return CameraBasis3D(
            right = right,
            up = up,
            forward = forward,
            focalPx = focalLengthPx(hFovDeg, widthPx),
            centerX = widthPx * 0.5f,
            centerY = heightPx * 0.5f,
            widthPx = widthPx,
            heightPx = heightPx
        )
    }

    fun worldToCamera(w: Vec3, basis: CameraBasis3D): Vec3 = Vec3(
        x = w.x * basis.right.x + w.y * basis.right.y + w.z * basis.right.z,
        y = w.x * basis.up.x + w.y * basis.up.y + w.z * basis.up.z,
        z = w.x * basis.forward.x + w.y * basis.forward.y + w.z * basis.forward.z
    )

    fun projectCameraPoint(cam: Vec3, basis: CameraBasis3D): Offset {
        val invZ = basis.focalPx / cam.z.coerceAtLeast(NEAR_Z)
        return Offset(basis.centerX + cam.x * invZ, basis.centerY - cam.y * invZ)
    }

    /**
     * Clips a 3D camera-space segment against the near plane z_cam > NEAR_Z
     * and returns screen-space endpoints (or null if completely behind camera).
     */
    fun clipAndProjectSegment(
        aCam: Vec3,
        bCam: Vec3,
        basis: CameraBasis3D
    ): Pair<Offset, Offset>? {
        val aIn = aCam.z > NEAR_Z
        val bIn = bCam.z > NEAR_Z
        if (!aIn && !bIn) return null

        val pA: Vec3
        val pB: Vec3
        if (aIn && bIn) {
            pA = aCam
            pB = bCam
        } else if (aIn) {
            val t = (NEAR_Z - aCam.z) / (bCam.z - aCam.z)
            pA = aCam
            pB = Vec3(
                aCam.x + t * (bCam.x - aCam.x),
                aCam.y + t * (bCam.y - aCam.y),
                NEAR_Z
            )
        } else {
            val t = (NEAR_Z - aCam.z) / (bCam.z - aCam.z)
            pA = Vec3(
                aCam.x + t * (bCam.x - aCam.x),
                aCam.y + t * (bCam.y - aCam.y),
                NEAR_Z
            )
            pB = bCam
        }

        val sA = projectCameraPoint(pA, basis)
        val sB = projectCameraPoint(pB, basis)
        // Guard against astronomical off-screen coordinates that overflow Canvas rasterizers
        val limitX = basis.widthPx * 4f
        val limitY = basis.heightPx * 4f
        if ((sA.x < -limitX && sB.x < -limitX) || (sA.x > basis.widthPx + limitX && sB.x > basis.widthPx + limitX)) return null
        if ((sA.y < -limitY && sB.y < -limitY) || (sA.y > basis.heightPx + limitY && sB.y > basis.heightPx + limitY)) return null
        return sA to sB
    }

    fun projectOffset(
        azDeg: Float,
        altDeg: Float,
        basis: CameraBasis3D,
        marginFactor: Float = 0.25f
    ): Offset? {
        val cam = worldToCamera(altAzToWorld(azDeg, altDeg), basis)
        if (cam.z <= NEAR_Z) return null
        val pt = projectCameraPoint(cam, basis)
        val mx = basis.widthPx * marginFactor
        val my = basis.heightPx * marginFactor
        return if (pt.x in -mx..(basis.widthPx + mx) && pt.y in -my..(basis.heightPx + my)) pt else null
    }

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
        val basis = buildBasis(camAzDeg, camPitchDeg, camRollDeg, hFovDeg, widthPx, heightPx)
        val cam = worldToCamera(altAzToWorld(azDeg, altDeg), basis)
        if (cam.z <= NEAR_Z) return ProjectedPoint(0f, 0f, cam.z, false)
        val pt = projectCameraPoint(cam, basis)
        val inBounds = pt.x in -widthPx * 0.35f..widthPx * 1.35f && pt.y in -heightPx * 0.35f..heightPx * 1.35f
        return ProjectedPoint(pt.x, pt.y, cam.z, inBounds)
    }

    fun focalHalfScale(fovDeg: Float): Float = tan(Math.toRadians(fovDeg * 0.5)).toFloat()
}
