package com.turfump.core.geom

import kotlinx.serialization.Serializable

/** Row-major 3x3 matrix. */
@Serializable
data class Mat3(val m: List<Double>) {
    init {
        require(m.size == 9) { "Mat3 needs 9 values" }
    }

    operator fun get(r: Int, c: Int) = m[r * 3 + c]

    operator fun times(v: Vec3) = Vec3(
        this[0, 0] * v.x + this[0, 1] * v.y + this[0, 2] * v.z,
        this[1, 0] * v.x + this[1, 1] * v.y + this[1, 2] * v.z,
        this[2, 0] * v.x + this[2, 1] * v.y + this[2, 2] * v.z,
    )

    operator fun times(o: Mat3) = Mat3(
        List(9) { i ->
            val r = i / 3
            val c = i % 3
            (0 until 3).sumOf { k -> this[r, k] * o[k, c] }
        },
    )

    fun transpose() = Mat3(List(9) { i -> this[i % 3, i / 3] })

    fun row(r: Int) = Vec3(this[r, 0], this[r, 1], this[r, 2])
    fun col(c: Int) = Vec3(this[0, c], this[1, c], this[2, c])

    fun det(): Double =
        this[0, 0] * (this[1, 1] * this[2, 2] - this[1, 2] * this[2, 1]) -
            this[0, 1] * (this[1, 0] * this[2, 2] - this[1, 2] * this[2, 0]) +
            this[0, 2] * (this[1, 0] * this[2, 1] - this[1, 1] * this[2, 0])

    fun inverse(): Mat3 {
        val d = det()
        require(kotlin.math.abs(d) > 1e-15) { "matrix is singular" }
        val a = this
        return Mat3(
            listOf(
                (a[1, 1] * a[2, 2] - a[1, 2] * a[2, 1]) / d,
                (a[0, 2] * a[2, 1] - a[0, 1] * a[2, 2]) / d,
                (a[0, 1] * a[1, 2] - a[0, 2] * a[1, 1]) / d,
                (a[1, 2] * a[2, 0] - a[1, 0] * a[2, 2]) / d,
                (a[0, 0] * a[2, 2] - a[0, 2] * a[2, 0]) / d,
                (a[0, 2] * a[1, 0] - a[0, 0] * a[1, 2]) / d,
                (a[1, 0] * a[2, 1] - a[1, 1] * a[2, 0]) / d,
                (a[0, 1] * a[2, 0] - a[0, 0] * a[2, 1]) / d,
                (a[0, 0] * a[1, 1] - a[0, 1] * a[1, 0]) / d,
            ),
        )
    }

    companion object {
        val IDENTITY = Mat3(listOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))

        fun fromColumns(a: Vec3, b: Vec3, c: Vec3) = Mat3(listOf(a.x, b.x, c.x, a.y, b.y, c.y, a.z, b.z, c.z))
        fun fromRows(a: Vec3, b: Vec3, c: Vec3) = Mat3(listOf(a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z))
    }
}
