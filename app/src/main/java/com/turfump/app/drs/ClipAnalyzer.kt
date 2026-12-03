package com.turfump.app.drs

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import com.turfump.app.camera.BallDetector
import com.turfump.app.camera.YuvFrame
import com.turfump.core.track.BallObservation

/**
 * Runs the full detector over the review window of the DRS phone's high-speed segments. This takes
 * seconds, not milliseconds, which is fine: it only happens when someone reviews.
 */
class ClipAnalyzer(private val detector: BallDetector, private val cameraId: String) {
    /**
     * [toHub] maps a local elapsed-realtime timestamp to the hub clock.
     * Frames are decoded one by one at the segment's frame interval.
     */
    fun analyze(segments: List<Segment>, fromNanos: Long, toNanos: Long, toHub: (Long) -> Long): List<BallObservation> {
        val out = ArrayList<BallObservation>()
        for (seg in segments) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(seg.file.absolutePath)
                val frameNanos = 1_000_000_000L / seg.fps
                // Recorded high-speed files play back at the capture rate, so media time maps 1:1 to clock time.
                var t = maxOf(fromNanos, seg.startNanos)
                val end = minOf(toNanos, seg.endNanos)
                while (t <= end) {
                    val us = (t - seg.startNanos) / 1_000
                    val bmp = r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST) ?: break
                    detector.detect(toYuv(bmp, t))?.let { d ->
                        out += BallObservation(cameraId, toHub(t), d.u, d.v, d.confidence)
                    }
                    bmp.recycle()
                    t += frameNanos
                }
            } finally {
                r.release()
            }
        }
        return out
    }

    private fun toYuv(b: Bitmap, t: Long): YuvFrame {
        val w = b.width and 1.inv()
        val h = b.height and 1.inv()
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        val y = ByteArray(w * h)
        val u = ByteArray((w / 2) * (h / 2))
        val v = ByteArray((w / 2) * (h / 2))
        for (j in 0 until h) for (i in 0 until w) {
            val c = px[j * w + i]
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val bl = c and 0xFF
            y[j * w + i] = (16 + (66 * r + 129 * g + 25 * bl) / 256).toByte()
            if (j % 2 == 0 && i % 2 == 0) {
                u[(j / 2) * (w / 2) + i / 2] = (128 + (-38 * r - 74 * g + 112 * bl) / 256).toByte()
                v[(j / 2) * (w / 2) + i / 2] = (128 + (112 * r - 94 * g - 18 * bl) / 256).toByte()
            }
        }
        return YuvFrame(w, h, y, w, u, v, w / 2, 1, t)
    }
}
