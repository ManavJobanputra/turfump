package com.turfump.core.geom

import kotlinx.serialization.Serializable
import kotlin.math.sqrt

/** One tapped landmark: a known floor point and where it appears in the image. */
@Serializable
data class FloorCorrespondence(val world: Vec2, val pixel: Vec2)

data class CalibrationResult(val camera: CameraModel, val rmsErrorPx: Double, val maxErrorPx: Double)

/**
 * Solves a camera's pose from floor landmarks (stump bases, crease ends) with known intrinsics.
 * Uses a normalised DLT homography and decomposes it with K, which is the planar PnP case.
 */
object Calibration {
    fun solve(id: String, intrinsics: Intrinsics, points: List<FloorCorrespondence>): CalibrationResult {
        require(points.size >= 4) { "need at least 4 floor points, got ${points.size}" }
        val h = homography(points.map { it.world }, points.map { it.pixel })
        val kInv = intrinsics.k.inverse()
        val b1 = kInv * h.col(0)
        val b2 = kInv * h.col(1)
        val b3 = kInv * h.col(2)
        var lambda = 2.0 / (b1.norm() + b2.norm())
        if ((b3 * lambda).z < 0) lambda = -lambda
        val r1 = b1 * lambda
        val r2 = b2 * lambda
        val t = b3 * lambda
        val rotation = nearestRotation(Mat3.fromColumns(r1, r2, r1 cross r2))
        val initial = CameraModel(id, intrinsics, CameraPose(rotation, t))
        val camera = refine(initial, points.map { Vec3(it.world.x, it.world.y, 0.0) to it.pixel })

        val errors = points.map { p ->
            val proj = camera.project(Vec3(p.world.x, p.world.y, 0.0))
            if (proj == null) Double.POSITIVE_INFINITY else (proj - p.pixel).norm()
        }
        val rms = sqrt(errors.sumOf { it * it } / errors.size)
        return CalibrationResult(camera, rms, errors.max())
    }

    /** 3x3 homography mapping world (x, y) to pixel (u, v). */
    fun homography(world: List<Vec2>, pixel: List<Vec2>): Mat3 {
        val (tw, nw) = normalise(world)
        val (tp, np) = normalise(pixel)
        val rows = ArrayList<DoubleArray>()
        for (i in world.indices) {
            val (x, y) = nw[i]
            val (u, v) = np[i]
            rows += doubleArrayOf(-x, -y, -1.0, 0.0, 0.0, 0.0, u * x, u * y, u)
            rows += doubleArrayOf(0.0, 0.0, 0.0, -x, -y, -1.0, v * x, v * y, v)
        }
        val hn = Mat3(LinAlg.nullVector(rows).toList())
        return tp.inverse() * hn * tw
    }

    /** Hartley normalisation: centroid to origin, mean distance √2. */
    private fun normalise(pts: List<Vec2>): Pair<Mat3, List<Pair<Double, Double>>> {
        val cx = pts.sumOf { it.x } / pts.size
        val cy = pts.sumOf { it.y } / pts.size
        val mean = pts.sumOf { sqrt((it.x - cx) * (it.x - cx) + (it.y - cy) * (it.y - cy)) } / pts.size
        val s = if (mean < 1e-12) 1.0 else sqrt(2.0) / mean
        val t = Mat3(listOf(s, 0.0, -s * cx, 0.0, s, -s * cy, 0.0, 0.0, 1.0))
        return t to pts.map { (it.x - cx) * s to (it.y - cy) * s }
    }

    /**
     * Levenberg–Marquardt refinement of the pose against reprojection error.
     * Accepts any 3D landmarks, so stump tops can be added to floor points.
     */
    fun refine(start: CameraModel, points: List<Pair<Vec3, Vec2>>, iterations: Int = 30): CameraModel {
        var cam = start
        var cost = cost(cam, points)
        var mu = 1e-3
        repeat(iterations) {
            val r = residuals(cam, points)
            val eps = 1e-6
            val jac = Array(r.size) { DoubleArray(6) }
            for (p in 0 until 6) {
                val d = DoubleArray(6).also { it[p] = eps }
                val rp = residuals(perturb(cam, d), points)
                for (i in r.indices) jac[i][p] = (rp[i] - r[i]) / eps
            }
            val jtj = LinAlg.gram(jac.toList())
            val jtr = DoubleArray(6) { p -> r.indices.sumOf { jac[it][p] * r[it] } }
            for (i in 0 until 6) jtj[i][i] += mu * (1 + jtj[i][i])
            val step = runCatching { LinAlg.solve(jtj, DoubleArray(6) { -jtr[it] }) }.getOrNull() ?: return cam
            val next = perturb(cam, step)
            val nextCost = cost(next, points)
            if (nextCost < cost) {
                val improvement = cost - nextCost
                cam = next
                cost = nextCost
                mu = maxOf(mu / 10, 1e-9)
                if (improvement < 1e-10) return cam
            } else {
                mu *= 10
            }
        }
        return cam
    }

    private fun residuals(cam: CameraModel, points: List<Pair<Vec3, Vec2>>): DoubleArray {
        val out = DoubleArray(points.size * 2)
        points.forEachIndexed { i, (w, px) ->
            val c = cam.pose.toCamera(w)
            val z = if (c.z > 1e-6) c.z else 1e-6
            out[2 * i] = cam.intrinsics.fx * c.x / z + cam.intrinsics.cx - px.x
            out[2 * i + 1] = cam.intrinsics.fy * c.y / z + cam.intrinsics.cy - px.y
        }
        return out
    }

    private fun cost(cam: CameraModel, points: List<Pair<Vec3, Vec2>>) = residuals(cam, points).sumOf { it * it }

    /** Applies a small rotation (first 3 entries, axis-angle) and translation change. */
    private fun perturb(cam: CameraModel, d: DoubleArray): CameraModel {
        val r = rodrigues(Vec3(d[0], d[1], d[2])) * cam.pose.rotation
        val t = cam.pose.translation + Vec3(d[3], d[4], d[5])
        return cam.copy(pose = CameraPose(r, t))
    }

    fun rodrigues(w: Vec3): Mat3 {
        val theta = w.norm()
        if (theta < 1e-12) return Mat3.IDENTITY
        val k = w / theta
        val c = kotlin.math.cos(theta)
        val s = kotlin.math.sin(theta)
        val v = 1 - c
        return Mat3(
            listOf(
                c + k.x * k.x * v, k.x * k.y * v - k.z * s, k.x * k.z * v + k.y * s,
                k.y * k.x * v + k.z * s, c + k.y * k.y * v, k.y * k.z * v - k.x * s,
                k.z * k.x * v - k.y * s, k.z * k.y * v + k.x * s, c + k.z * k.z * v,
            ),
        )
    }

    /** Closest orthonormal matrix by iterating R ← (R + R⁻ᵀ)/2 (polar decomposition). */
    fun nearestRotation(m: Mat3): Mat3 {
        var r = m
        repeat(30) {
            val invT = r.inverse().transpose()
            r = Mat3(List(9) { i -> (r.m[i] + invT.m[i]) / 2 })
        }
        return r
    }
}
