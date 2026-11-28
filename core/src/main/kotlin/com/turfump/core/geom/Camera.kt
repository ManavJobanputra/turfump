package com.turfump.core.geom

import kotlinx.serialization.Serializable

/** Pinhole intrinsics in pixels for the resolution the camera streams at. */
@Serializable
data class Intrinsics(
    val fx: Double,
    val fy: Double,
    val cx: Double,
    val cy: Double,
    val width: Int,
    val height: Int,
) {
    val k: Mat3 get() = Mat3(listOf(fx, 0.0, cx, 0.0, fy, cy, 0.0, 0.0, 1.0))

    companion object {
        /** From the lens focal length and sensor size reported in Camera2 metadata. */
        fun fromPhysical(focalMm: Double, sensorWidthMm: Double, sensorHeightMm: Double, width: Int, height: Int) =
            Intrinsics(
                fx = focalMm / sensorWidthMm * width,
                fy = focalMm / sensorHeightMm * height,
                cx = width / 2.0,
                cy = height / 2.0,
                width = width,
                height = height,
            )
    }
}

/** World-to-camera transform: Xc = R·Xw + t. Camera looks down its +z axis. */
@Serializable
data class CameraPose(val rotation: Mat3, val translation: Vec3) {
    fun toCamera(w: Vec3): Vec3 = rotation * w + translation
    fun center(): Vec3 = -(rotation.transpose() * translation)

    companion object {
        /** Pose of a camera at [eye] looking at [target], with world +z as up. */
        fun lookAt(eye: Vec3, target: Vec3): CameraPose {
            val forward = (target - eye).normalized()
            val right = (forward cross Vec3(0.0, 0.0, 1.0)).normalized()
            val down = forward cross right
            val r = Mat3.fromRows(right, down, forward)
            return CameraPose(r, -(r * eye))
        }
    }
}

@Serializable
data class CameraModel(val id: String, val intrinsics: Intrinsics, val pose: CameraPose) {
    /** Pixel for a world point, or null when the point is behind the camera. */
    fun project(w: Vec3): Vec2? {
        val c = pose.toCamera(w)
        if (c.z <= 1e-6) return null
        return Vec2(intrinsics.fx * c.x / c.z + intrinsics.cx, intrinsics.fy * c.y / c.z + intrinsics.cy)
    }

    fun inFrame(p: Vec2): Boolean = p.x in 0.0..intrinsics.width.toDouble() && p.y in 0.0..intrinsics.height.toDouble()

    /** Rows of the 3x4 projection matrix P = K[R|t]. */
    fun projectionRows(): Array<DoubleArray> {
        val k = intrinsics.k
        val r = pose.rotation
        val t = pose.translation
        return Array(3) { i ->
            DoubleArray(4) { j ->
                (0 until 3).sumOf { m -> k[i, m] * if (j < 3) r[m, j] else listOf(t.x, t.y, t.z)[m] }
            }
        }
    }

    /** Unit direction in world space of the ray through a pixel. */
    fun ray(p: Vec2): Vec3 {
        val dirCam = Vec3((p.x - intrinsics.cx) / intrinsics.fx, (p.y - intrinsics.cy) / intrinsics.fy, 1.0)
        return (pose.rotation.transpose() * dirCam).normalized()
    }

    /** Where a pixel's ray meets the horizontal plane z = height, if it does in front of the camera. */
    fun pixelOnPlane(p: Vec2, height: Double = 0.0): Vec3? {
        val o = pose.center()
        val d = ray(p)
        if (kotlin.math.abs(d.z) < 1e-9) return null
        val s = (height - o.z) / d.z
        return if (s > 0) o + d * s else null
    }
}
