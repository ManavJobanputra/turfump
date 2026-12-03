package com.turfump.app.camera

import android.content.Context
import com.turfump.core.engine.BatterPose
import com.turfump.core.geom.CameraModel
import com.turfump.core.geom.Vec2
import com.turfump.core.geom.Vec3
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/** COCO-17 keypoints in image pixels with scores. */
data class Keypoints(val points: List<Vec2>, val scores: List<Float>) {
    fun get(i: Int, minScore: Float = 0.3f): Vec2? = if (scores[i] >= minScore) points[i] else null

    companion object {
        const val NOSE = 0
        const val L_SHOULDER = 5
        const val R_SHOULDER = 6
        const val L_WRIST = 9
        const val R_WRIST = 10
        const val L_HIP = 11
        const val R_HIP = 12
    }
}

/**
 * Single-person pose with a MoveNet-style model (`assets/movenet.tflite`, uint8 input,
 * output [1,1,17,3] as y, x, score). Used for batter heights and the bowler's arm at release.
 */
class PoseEstimator private constructor(private val interpreter: Interpreter) : AutoCloseable {
    private val size = interpreter.getInputTensor(0).shape()[1]
    private val input = ByteBuffer.allocateDirect(size * size * 3).order(ByteOrder.nativeOrder())
    private val output = Array(1) { Array(1) { Array(17) { FloatArray(3) } } }

    fun estimate(frame: YuvFrame): Keypoints {
        input.rewind()
        for (y in 0 until size) for (x in 0 until size) {
            val sx = x * frame.width / size
            val sy = y * frame.height / size
            val l = frame.luma(sx, sy) - 16
            val cb = frame.cb(sx, sy) - 128
            val cr = frame.cr(sx, sy) - 128
            input.put((1.164f * l + 1.596f * cr).toInt().coerceIn(0, 255).toByte())
            input.put((1.164f * l - 0.392f * cb - 0.813f * cr).toInt().coerceIn(0, 255).toByte())
            input.put((1.164f * l + 2.017f * cb).toInt().coerceIn(0, 255).toByte())
        }
        input.rewind()
        interpreter.run(input, output)
        val kp = output[0][0]
        return Keypoints(
            kp.map { Vec2(it[1].toDouble() * frame.width, it[0].toDouble() * frame.height) },
            kp.map { it[2] },
        )
    }

    override fun close() = interpreter.close()

    companion object {
        const val ASSET = "movenet.tflite"

        fun loadOrNull(context: Context): PoseEstimator? = runCatching {
            val fd = context.assets.openFd(ASSET)
            val model = FileInputStream(fd.fileDescriptor).channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
            PoseEstimator(Interpreter(model))
        }.getOrNull()
    }
}

/** Turns 2D keypoints from a calibrated side-on camera into metric heights. */
object PoseGeometry {
    /**
     * Height of a keypoint, intersecting its pixel ray with the vertical plane x = [planeX]
     * (the batter stands roughly on the crease, square to the side-on camera).
     */
    fun heightAt(camera: CameraModel, px: Vec2, planeX: Double): Vec3? {
        val o = camera.pose.center()
        val d = camera.ray(px)
        if (kotlin.math.abs(d.x) < 1e-6) return null
        val s = (planeX - o.x) / d.x
        return if (s > 0) o + d * s else null
    }

    fun batterPose(camera: CameraModel, k: Keypoints, planeX: Double): BatterPose? {
        fun mid(a: Int, b: Int): Vec2? {
            val p = k.get(a); val q = k.get(b)
            return when {
                p != null && q != null -> Vec2((p.x + q.x) / 2, (p.y + q.y) / 2)
                else -> p ?: q
            }
        }
        val hip = mid(Keypoints.L_HIP, Keypoints.R_HIP)?.let { heightAt(camera, it, planeX) } ?: return null
        val shoulder = mid(Keypoints.L_SHOULDER, Keypoints.R_SHOULDER)?.let { heightAt(camera, it, planeX) } ?: return null
        val nose = k.get(Keypoints.NOSE)?.let { heightAt(camera, it, planeX) } ?: return null
        val conf = listOf(Keypoints.NOSE, Keypoints.L_HIP, Keypoints.R_HIP, Keypoints.L_SHOULDER, Keypoints.R_SHOULDER).map { k.scores[it] }.average()
        // Top of the head sits about 0.12 m above the nose.
        return BatterPose(waistZ = hip.z, shoulderZ = shoulder.z, headZ = nose.z + 0.12, centerY = hip.y, confidence = conf)
    }

    /** True when either wrist is above its shoulder: an overarm or round-arm release. */
    fun wristAboveShoulder(k: Keypoints): Boolean? {
        val pairs = listOf(Keypoints.L_WRIST to Keypoints.L_SHOULDER, Keypoints.R_WRIST to Keypoints.R_SHOULDER)
        val seen = pairs.mapNotNull { (w, s) -> val wp = k.get(w); val sp = k.get(s); if (wp != null && sp != null) wp.y < sp.y else null }
        return if (seen.isEmpty()) null else seen.any { it }
    }
}
