package com.turfump.app.camera

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * The cheap fallback detector for weak phones: a tennis-ball colour mask (yellow-green or pink in
 * YCbCr) ANDed with frame-to-frame motion, then the most ball-like blob. Works on a subsampled grid
 * so it keeps up at 60 fps on budget phones. A TrackNet model replaces it when available.
 */
class ColorMotionDetector(
    private val step: Int = 2,
    private val minLuma: Int = 90,
    private val motionThreshold: Int = 18,
    private val minAreaPx: Int = 6,
    private val maxAreaPx: Int = 2500,
    private val ballColours: List<ChromaBox> = listOf(ChromaBox.YELLOW_GREEN, ChromaBox.PINK),
) : BallDetector {

    /** A rectangle in (Cb, Cr) chroma space. */
    data class ChromaBox(val cbMin: Int, val cbMax: Int, val crMin: Int, val crMax: Int) {
        fun contains(cb: Int, cr: Int) = cb in cbMin..cbMax && cr in crMin..crMax

        companion object {
            /** Fluorescent tennis-ball yellow: low blue chroma, red chroma near neutral. */
            val YELLOW_GREEN = ChromaBox(20, 110, 105, 160)
            val PINK = ChromaBox(120, 175, 160, 230)
        }
    }

    private var previous: ByteArray? = null
    private var prevW = 0
    private var prevH = 0

    override fun detect(frame: YuvFrame): Detection? {
        val gw = frame.width / step
        val gh = frame.height / step
        val grid = ByteArray(gw * gh)
        for (gy in 0 until gh) for (gx in 0 until gw) grid[gy * gw + gx] = frame.luma(gx * step, gy * step).toByte()
        val prev = previous.takeIf { prevW == gw && prevH == gh }
        previous = grid; prevW = gw; prevH = gh

        val mask = BooleanArray(gw * gh)
        for (gy in 0 until gh) for (gx in 0 until gw) {
            val i = gy * gw + gx
            val l = grid[i].toInt() and 0xFF
            if (l < minLuma) continue
            val moving = prev == null || abs(l - (prev[i].toInt() and 0xFF)) >= motionThreshold
            if (!moving) continue
            val cb = frame.cb(gx * step, gy * step)
            val cr = frame.cr(gx * step, gy * step)
            if (ballColours.any { it.contains(cb, cr) }) mask[i] = true
        }
        if (prev == null) return null
        return bestBlob(mask, gw, gh)
    }

    private fun bestBlob(mask: BooleanArray, w: Int, h: Int): Detection? {
        val seen = BooleanArray(mask.size)
        val stack = IntArray(mask.size)
        var best: Detection? = null
        for (start in mask.indices) {
            if (!mask[start] || seen[start]) continue
            var top = 0
            stack[top++] = start
            seen[start] = true
            var n = 0; var sx = 0.0; var sy = 0.0
            var minX = Int.MAX_VALUE; var maxX = 0; var minY = Int.MAX_VALUE; var maxY = 0
            while (top > 0) {
                val i = stack[--top]
                val x = i % w; val y = i / w
                n++; sx += x; sy += y
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
                for ((dx, dy) in NEIGHBOURS) {
                    val nx = x + dx; val ny = y + dy
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue
                    val j = ny * w + nx
                    if (mask[j] && !seen[j]) { seen[j] = true; stack[top++] = j }
                }
            }
            val area = n * step * step
            if (area < minAreaPx || area > maxAreaPx) continue
            // Ball-likeness: fill of the bounding circle and aspect ratio (motion blur stretches it a bit).
            val bw = (maxX - minX + 1).toDouble(); val bh = (maxY - minY + 1).toDouble()
            val aspect = minOf(bw, bh) / maxOf(bw, bh)
            val r = maxOf(bw, bh) / 2
            val fill = (n / (PI * r * r)).coerceAtMost(1.0)
            val score = (0.5 * aspect + 0.5 * fill).coerceIn(0.0, 1.0)
            if (best == null || score > best.confidence) {
                best = Detection((sx / n + 0.5) * step, (sy / n + 0.5) * step, score, sqrt(area / PI))
            }
        }
        return best
    }

    private companion object {
        val NEIGHBOURS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    }
}
