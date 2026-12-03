package com.turfump.app.camera

/** A ball candidate in image pixels for one frame. */
data class Detection(val u: Double, val v: Double, val confidence: Double, val radiusPx: Double)

/** A camera frame in YUV_420_888 layout, copied out of the ImageProxy so detectors stay testable. */
class YuvFrame(
    val width: Int,
    val height: Int,
    val y: ByteArray,
    val yRowStride: Int,
    val u: ByteArray,
    val v: ByteArray,
    val uvRowStride: Int,
    val uvPixelStride: Int,
    val timestampNanos: Long,
) {
    fun luma(x: Int, yy: Int): Int = y[yy * yRowStride + x].toInt() and 0xFF
    fun cb(x: Int, yy: Int): Int = u[(yy / 2) * uvRowStride + (x / 2) * uvPixelStride].toInt() and 0xFF
    fun cr(x: Int, yy: Int): Int = v[(yy / 2) * uvRowStride + (x / 2) * uvPixelStride].toInt() and 0xFF
}

interface BallDetector : AutoCloseable {
    /** Returns the most likely ball in [frame], or null. Called on the analysis thread. */
    fun detect(frame: YuvFrame): Detection?
    override fun close() {}
}
