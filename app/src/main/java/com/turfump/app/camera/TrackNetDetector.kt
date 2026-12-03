package com.turfump.app.camera

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * TrackNet-style detector: a heatmap network fed several consecutive frames, so a small, blurred
 * ball is found from its motion. Expects `assets/tracknet.tflite` with an NHWC float input of
 * 3×frames channels (RGB per frame, oldest first) and a single-channel heatmap output for the
 * newest frame. Fine-tune on turf footage before use; see tools/README.md.
 */
class TrackNetDetector private constructor(
    private val interpreter: Interpreter,
    private val threshold: Float,
) : BallDetector {
    private val inShape = interpreter.getInputTensor(0).shape() // [1, H, W, C]
    private val inH = inShape[1]
    private val inW = inShape[2]
    private val frames = inShape[3] / 3
    private val outShape = interpreter.getOutputTensor(0).shape() // [1, H, W, 1] or [1, H, W]
    private val outH = outShape[1]
    private val outW = outShape[2]
    private val history = ArrayDeque<FloatArray>()
    private val input = ByteBuffer.allocateDirect(4 * inH * inW * frames * 3).order(ByteOrder.nativeOrder())
    private val output = ByteBuffer.allocateDirect(4 * outH * outW).order(ByteOrder.nativeOrder())

    override fun detect(frame: YuvFrame): Detection? {
        history.addLast(toRgb(frame))
        while (history.size > frames) history.removeFirst()
        if (history.size < frames) return null
        input.rewind()
        for (y in 0 until inH) for (x in 0 until inW) for (f in history) {
            val i = (y * inW + x) * 3
            input.putFloat(f[i]); input.putFloat(f[i + 1]); input.putFloat(f[i + 2])
        }
        output.rewind()
        interpreter.run(input, output)
        output.rewind()
        val heat = output.asFloatBuffer()
        var best = -1f
        var bi = 0
        for (i in 0 until outH * outW) {
            val v = heat.get(i)
            if (v > best) { best = v; bi = i }
        }
        if (best < threshold) return null
        val u = (bi % outW + 0.5) * frame.width / outW
        val v = (bi / outW + 0.5) * frame.height / outH
        return Detection(u, v, best.toDouble().coerceIn(0.0, 1.0), 3.0 * frame.width / outW)
    }

    /** Nearest-neighbour resize of the YUV frame to the network size, as RGB in 0..1. */
    private fun toRgb(f: YuvFrame): FloatArray {
        val out = FloatArray(inH * inW * 3)
        for (y in 0 until inH) {
            val sy = y * f.height / inH
            for (x in 0 until inW) {
                val sx = x * f.width / inW
                val yy = f.luma(sx, sy) - 16
                val cb = f.cb(sx, sy) - 128
                val cr = f.cr(sx, sy) - 128
                val i = (y * inW + x) * 3
                out[i] = ((1.164f * yy + 1.596f * cr) / 255f).coerceIn(0f, 1f)
                out[i + 1] = ((1.164f * yy - 0.392f * cb - 0.813f * cr) / 255f).coerceIn(0f, 1f)
                out[i + 2] = ((1.164f * yy + 2.017f * cb) / 255f).coerceIn(0f, 1f)
            }
        }
        return out
    }

    override fun close() = interpreter.close()

    companion object {
        const val ASSET = "tracknet.tflite"

        /** Loads the model if it is bundled; returns null so callers fall back to [ColorMotionDetector]. */
        fun loadOrNull(context: Context, threshold: Float = 0.5f, threads: Int = 4): TrackNetDetector? = runCatching {
            val fd = context.assets.openFd(ASSET)
            val model: MappedByteBuffer = FileInputStream(fd.fileDescriptor).channel
                .map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
            TrackNetDetector(Interpreter(model, Interpreter.Options().setNumThreads(threads)), threshold)
        }.getOrNull()
    }
}
