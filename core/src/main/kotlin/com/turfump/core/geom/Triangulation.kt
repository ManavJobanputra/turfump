package com.turfump.core.geom

import kotlin.math.sqrt

data class Triangulated(val point: Vec3, val rmsErrorPx: Double, val views: Int)

/** Linear (DLT) triangulation of one point seen by two or more calibrated cameras. */
object Triangulation {
    fun triangulate(views: List<Pair<CameraModel, Vec2>>): Triangulated? {
        if (views.size < 2) return null
        val rows = ArrayList<DoubleArray>()
        for ((cam, px) in views) {
            val p = cam.projectionRows()
            val scale = 1.0 / cam.intrinsics.fx
            rows += DoubleArray(4) { j -> (px.x * p[2][j] - p[0][j]) * scale }
            rows += DoubleArray(4) { j -> (px.y * p[2][j] - p[1][j]) * scale }
        }
        val x = LinAlg.nullVector(rows)
        if (kotlin.math.abs(x[3]) < 1e-12) return null
        val point = Vec3(x[0] / x[3], x[1] / x[3], x[2] / x[3])
        var sq = 0.0
        for ((cam, px) in views) {
            val proj = cam.project(point) ?: return null
            val d = proj - px
            sq += d.x * d.x + d.y * d.y
        }
        return Triangulated(point, sqrt(sq / views.size), views.size)
    }
}
