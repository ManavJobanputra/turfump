package com.turfump.core.geom

import kotlin.math.abs
import kotlin.math.sqrt

/** Small dense linear algebra helpers; matrices here are tiny (at most 9x9). */
object LinAlg {
    /** AᵀA for an m×n matrix given as rows. */
    fun gram(rows: List<DoubleArray>): Array<DoubleArray> {
        val n = rows.first().size
        val out = Array(n) { DoubleArray(n) }
        for (r in rows) for (i in 0 until n) for (j in i until n) out[i][j] += r[i] * r[j]
        for (i in 0 until n) for (j in 0 until i) out[i][j] = out[j][i]
        return out
    }

    /**
     * Eigen decomposition of a symmetric matrix with cyclic Jacobi rotations.
     * Returns eigenvalues ascending and the matching eigenvectors.
     */
    fun symmetricEigen(input: Array<DoubleArray>, maxSweeps: Int = 100): Pair<DoubleArray, Array<DoubleArray>> {
        val n = input.size
        val a = Array(n) { input[it].copyOf() }
        val v = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 1.0 else 0.0 } }
        repeat(maxSweeps) {
            var off = 0.0
            for (p in 0 until n) for (q in p + 1 until n) off += a[p][q] * a[p][q]
            if (off < 1e-30) return@repeat
            for (p in 0 until n) for (q in p + 1 until n) {
                if (abs(a[p][q]) < 1e-300) continue
                val theta = (a[q][q] - a[p][p]) / (2 * a[p][q])
                val t = (if (theta >= 0) 1.0 else -1.0) / (abs(theta) + sqrt(theta * theta + 1))
                val c = 1 / sqrt(t * t + 1)
                val s = t * c
                for (k in 0 until n) {
                    val akp = a[k][p]
                    val akq = a[k][q]
                    a[k][p] = c * akp - s * akq
                    a[k][q] = s * akp + c * akq
                }
                for (k in 0 until n) {
                    val apk = a[p][k]
                    val aqk = a[q][k]
                    a[p][k] = c * apk - s * aqk
                    a[q][k] = s * apk + c * aqk
                }
                for (k in 0 until n) {
                    val vkp = v[k][p]
                    val vkq = v[k][q]
                    v[k][p] = c * vkp - s * vkq
                    v[k][q] = s * vkp + c * vkq
                }
            }
        }
        val order = (0 until n).sortedBy { a[it][it] }
        val values = DoubleArray(n) { a[order[it]][order[it]] }
        val vectors = Array(n) { idx -> DoubleArray(n) { k -> v[k][order[idx]] } }
        return values to vectors
    }

    /** Unit vector x minimising |Ax| (the homogeneous least-squares solution). */
    fun nullVector(rows: List<DoubleArray>): DoubleArray = symmetricEigen(gram(rows)).second[0]

    /** Solves the normal equations for min |Ax - b|. */
    fun leastSquares(rows: List<DoubleArray>, b: DoubleArray): DoubleArray {
        val n = rows.first().size
        val ata = gram(rows)
        val atb = DoubleArray(n)
        rows.forEachIndexed { i, r -> for (j in 0 until n) atb[j] += r[j] * b[i] }
        return solve(ata, atb)
    }

    /** Gaussian elimination with partial pivoting. */
    fun solve(aIn: Array<DoubleArray>, bIn: DoubleArray): DoubleArray {
        val n = bIn.size
        val a = Array(n) { aIn[it].copyOf() }
        val b = bIn.copyOf()
        for (col in 0 until n) {
            val piv = (col until n).maxBy { abs(a[it][col]) }
            require(abs(a[piv][col]) > 1e-14) { "system is singular" }
            a[col] = a[piv].also { a[piv] = a[col] }
            b[col] = b[piv].also { b[piv] = b[col] }
            for (r in col + 1 until n) {
                val f = a[r][col] / a[col][col]
                for (k in col until n) a[r][k] -= f * a[col][k]
                b[r] -= f * b[col]
            }
        }
        val x = DoubleArray(n)
        for (r in n - 1 downTo 0) {
            var s = b[r]
            for (k in r + 1 until n) s -= a[r][k] * x[k]
            x[r] = s / a[r][r]
        }
        return x
    }
}
