package com.turfump.core.geom

import kotlinx.serialization.Serializable
import kotlin.math.sqrt

/** Pixel coordinates. */
@Serializable
data class Vec2(val x: Double, val y: Double) {
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(s: Double) = Vec2(x * s, y * s)
    fun norm() = sqrt(x * x + y * y)
}

/**
 * World coordinates in metres. Origin is the base of the middle stump at the striker's end,
 * +x runs down the pitch towards the bowler, +y to the striker's left looking down the pitch, +z up.
 */
@Serializable
data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Double) = Vec3(x * s, y * s, z * s)
    operator fun div(s: Double) = Vec3(x / s, y / s, z / s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)
    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun norm() = sqrt(this dot this)
    fun normalized(): Vec3 {
        val n = norm()
        require(n > 1e-12) { "cannot normalise a zero vector" }
        return this / n
    }

    companion object {
        val ZERO = Vec3(0.0, 0.0, 0.0)
    }
}
