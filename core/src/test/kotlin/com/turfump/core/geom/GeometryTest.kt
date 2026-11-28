package com.turfump.core.geom

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class GeometryTest {
    private val k = Intrinsics(1400.0, 1400.0, 960.0, 540.0, 1920, 1080)

    private fun cam(id: String, eye: Vec3, target: Vec3 = Vec3(5.0, 0.0, 0.5)) =
        CameraModel(id, k, CameraPose.lookAt(eye, target))

    @Test
    fun `symmetric eigen recovers known spectrum`() {
        val a = arrayOf(doubleArrayOf(4.0, 1.0, 0.0), doubleArrayOf(1.0, 3.0, 1.0), doubleArrayOf(0.0, 1.0, 2.0))
        val (values, vectors) = LinAlg.symmetricEigen(a)
        for (i in 0 until 3) {
            val v = vectors[i]
            for (r in 0 until 3) {
                val av = (0 until 3).sumOf { a[r][it] * v[it] }
                assertEquals(values[i] * v[r], av, 1e-9)
            }
        }
        assertTrue(values[0] <= values[1] && values[1] <= values[2])
    }

    @Test
    fun `solve and least squares`() {
        val x = LinAlg.solve(arrayOf(doubleArrayOf(2.0, 1.0), doubleArrayOf(1.0, 3.0)), doubleArrayOf(3.0, 5.0))
        assertEquals(0.8, x[0], 1e-12)
        assertEquals(1.4, x[1], 1e-12)
        // fit y = 2t + 1 through exact points
        val rows = (0..4).map { doubleArrayOf(it.toDouble(), 1.0) }
        val fit = LinAlg.leastSquares(rows, DoubleArray(5) { 2.0 * it + 1 })
        assertEquals(2.0, fit[0], 1e-9)
        assertEquals(1.0, fit[1], 1e-9)
    }

    @Test
    fun `lookAt puts the target in the image centre`() {
        val c = cam("a", Vec3(-3.0, 0.0, 2.5))
        val p = c.project(Vec3(5.0, 0.0, 0.5))!!
        assertEquals(960.0, p.x, 1e-6)
        assertEquals(540.0, p.y, 1e-6)
        assertNull(c.project(Vec3(-10.0, 0.0, 2.5)))
        assertEquals(Vec3(-3.0, 0.0, 2.5).x, c.pose.center().x, 1e-9)
    }

    @Test
    fun `world left appears on image left for a camera behind the striker`() {
        val c = cam("a", Vec3(-3.0, 0.0, 2.5))
        val left = c.project(Vec3(5.0, 1.0, 0.5))!!
        assertTrue(left.x < 960.0)
    }

    @Test
    fun `calibration recovers pose from eight floor landmarks`() {
        val truth = cam("side", Vec3(1.2, 6.0, 1.4), Vec3(1.2, 0.0, 0.3))
        val landmarks = listOf(
            Vec2(0.0, 0.11), Vec2(0.0, -0.11), Vec2(1.22, 1.3), Vec2(1.22, -1.3),
            Vec2(16.0, 0.11), Vec2(16.0, -0.11), Vec2(14.78, 1.3), Vec2(14.78, -1.3),
        )
        val rnd = Random(7)
        val pts = landmarks.map { w ->
            val px = truth.project(Vec3(w.x, w.y, 0.0))!!
            FloorCorrespondence(w, Vec2(px.x + rnd.nextDouble(-0.5, 0.5), px.y + rnd.nextDouble(-0.5, 0.5)))
        }
        val result = Calibration.solve("side", k, pts)
        assertTrue(result.rmsErrorPx < 1.0, "rms ${result.rmsErrorPx}")
        val c = result.camera.pose.center()
        val t = truth.pose.center()
        assertTrue((c - t).norm() < 0.1, "centre $c vs $t")
        // a point above the floor must also project correctly
        val top = Vec3(0.0, 0.0, 0.71)
        assertTrue((result.camera.project(top)!! - truth.project(top)!!).norm() < 5.0)
    }

    @Test
    fun `calibration needs four points`() {
        val ex = runCatching { Calibration.solve("x", k, emptyList()) }.exceptionOrNull()
        assertNotNull(ex)
    }

    @Test
    fun `triangulation recovers a ball from two noisy views`() {
        val cams = listOf(cam("behind", Vec3(-3.0, 0.0, 2.8)), cam("side", Vec3(3.0, 6.0, 1.5)), cam("corner", Vec3(12.0, -5.0, 2.8)))
        val ball = Vec3(4.2, 0.4, 0.9)
        val rnd = Random(3)
        val views = cams.map { c -> c to c.project(ball)!!.let { Vec2(it.x + rnd.nextDouble(-1.0, 1.0), it.y + rnd.nextDouble(-1.0, 1.0)) } }
        val two = Triangulation.triangulate(views.take(2))!!
        val three = Triangulation.triangulate(views)!!
        assertTrue((two.point - ball).norm() < 0.03, "two ${two.point}")
        assertTrue((three.point - ball).norm() < 0.03, "three ${three.point}")
        assertEquals(3, three.views)
        assertNull(Triangulation.triangulate(views.take(1)))
    }

    @Test
    fun `pixel back-projects onto the floor`() {
        val c = cam("a", Vec3(-3.0, 0.0, 2.5))
        val floor = Vec3(6.0, -0.8, 0.0)
        val hit = c.pixelOnPlane(c.project(floor)!!)!!
        assertTrue((hit - floor).norm() < 1e-6)
    }
}
