package com.turfump.app.camera

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ColorMotionDetectorTest {
    private val w = 320
    private val h = 180

    /** Green turf frame with an optional yellow ball (Y 200, Cb 60, Cr 135) at (bx, by). */
    private fun frame(bx: Int?, by: Int?, r: Int = 5, t: Long = 0): YuvFrame {
        val y = ByteArray(w * h) { 70 }
        val u = ByteArray((w / 2) * (h / 2)) { 110.toByte() }
        val v = ByteArray((w / 2) * (h / 2)) { 100 }
        if (bx != null && by != null) {
            for (yy in by - r..by + r) for (xx in bx - r..bx + r) {
                if ((xx - bx) * (xx - bx) + (yy - by) * (yy - by) > r * r) continue
                y[yy * w + xx] = 200.toByte()
                u[(yy / 2) * (w / 2) + xx / 2] = 60
                v[(yy / 2) * (w / 2) + xx / 2] = 135.toByte()
            }
        }
        return YuvFrame(w, h, y, w, u, v, w / 2, 1, t)
    }

    @Test
    fun `finds a moving yellow ball`() {
        val d = ColorMotionDetector(minAreaPx = 20)
        assertNull(d.detect(frame(null, null)))
        val hit = d.detect(frame(100, 60))
        assertNotNull(hit)
        assertEquals(100.0, hit!!.u, 3.0)
        assertEquals(60.0, hit.v, 3.0)
    }

    @Test
    fun `ignores a ball that is not moving`() {
        val d = ColorMotionDetector(minAreaPx = 20)
        d.detect(frame(100, 60))
        assertNull(d.detect(frame(100, 60)))
    }

    @Test
    fun `ignores a large yellow object`() {
        val d = ColorMotionDetector(minAreaPx = 20, maxAreaPx = 400)
        d.detect(frame(null, null))
        assertNull(d.detect(frame(150, 90, r = 40)))
    }
}
