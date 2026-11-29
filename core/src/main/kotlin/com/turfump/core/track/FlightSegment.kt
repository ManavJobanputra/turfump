package com.turfump.core.track

import com.turfump.core.geom.LinAlg
import com.turfump.core.geom.Vec3
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * One free-flight piece of the ball's path between impacts, fitted per axis with a quadratic in time
 * (gravity on z, a small drag term on x and y). Times are seconds from [t0Nanos].
 */
class FlightSegment private constructor(
    val t0Nanos: Long,
    val t1Nanos: Long,
    private val cx: DoubleArray,
    private val cy: DoubleArray,
    private val cz: DoubleArray,
    val rmsErrorM: Double,
) {
    private fun s(t: Long) = (t - t0Nanos) / 1e9

    fun positionAt(tNanos: Long): Vec3 {
        val s = s(tNanos)
        return Vec3(eval(cx, s), eval(cy, s), eval(cz, s))
    }

    fun velocityAt(tNanos: Long): Vec3 {
        val s = s(tNanos)
        return Vec3(cx[1] + 2 * cx[2] * s, cy[1] + 2 * cy[2] * s, cz[1] + 2 * cz[2] * s)
    }

    /**
     * First time the fitted path crosses x = [x], searching up to [extendNanos] past the segment end
     * so a crossing hidden by the batter can still be projected.
     */
    fun timeAtX(x: Double, extendNanos: Long = 0): Long? {
        val a = cx[2]
        val b = cx[1]
        val c = cx[0] - x
        val roots = if (abs(a) < 1e-9) {
            if (abs(b) < 1e-9) emptyList() else listOf(-c / b)
        } else {
            val disc = b * b - 4 * a * c
            if (disc < 0) emptyList() else listOf((-b - sqrt(disc)) / (2 * a), (-b + sqrt(disc)) / (2 * a))
        }
        val maxS = s(t1Nanos + extendNanos)
        return roots.filter { it >= -1e-6 && it <= maxS }.minOrNull()?.let { t0Nanos + (it * 1e9).toLong() }
    }

    companion object {
        private fun eval(c: DoubleArray, s: Double) = c[0] + c[1] * s + c[2] * s * s

        fun fit(points: List<TrackPoint>): FlightSegment? {
            if (points.size < 2) return null
            val t0 = points.first().tNanos
            val ss = points.map { (it.tNanos - t0) / 1e9 }
            val quadratic = points.size >= 4
            val rows = ss.map { if (quadratic) doubleArrayOf(1.0, it, it * it) else doubleArrayOf(1.0, it) }
            fun axis(sel: (Vec3) -> Double): DoubleArray {
                val sol = LinAlg.leastSquares(rows, points.map { sel(it.pos) }.toDoubleArray())
                return if (quadratic) sol else doubleArrayOf(sol[0], sol[1], 0.0)
            }
            val cx = axis { it.x }
            val cy = axis { it.y }
            val cz = axis { it.z }
            val seg = FlightSegment(t0, points.last().tNanos, cx, cy, cz, 0.0)
            val rms = sqrt(points.sumOf { val d = seg.positionAt(it.tNanos) - it.pos; d dot d } / points.size)
            return FlightSegment(t0, points.last().tNanos, cx, cy, cz, rms)
        }
    }
}
