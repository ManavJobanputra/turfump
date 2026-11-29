package com.turfump.core.sim

import com.turfump.core.geom.CameraModel
import com.turfump.core.geom.Vec3
import com.turfump.core.scene.BoxGeometry
import com.turfump.core.track.BallObservation
import kotlin.random.Random

/** Ground-truth sample of a simulated ball. */
data class SimSample(val tNanos: Long, val pos: Vec3)

/** A bat contact the simulator applies when the ball first reaches [atX]. */
data class SimBat(val atX: Double, val outVelocity: Vec3)

/**
 * Simple physics for a tennis ball in a box: gravity, floor bounces with restitution and friction,
 * net rebounds, and an optional bat contact. Used for the setup "test throw", demo mode and tests.
 */
class BallSimulator(
    private val box: BoxGeometry,
    private val floorRestitution: Double = 0.65,
    private val floorFriction: Double = 0.85,
    private val netRestitution: Double = 0.3,
    private val dtNanos: Long = 1_000_000,
) {
    fun simulate(release: Vec3, velocity: Vec3, durationNanos: Long, bat: SimBat? = null, startNanos: Long = 0): List<SimSample> {
        val out = ArrayList<SimSample>()
        var p = release
        var v = velocity
        var batUsed = bat == null
        val dt = dtNanos / 1e9
        val r = box.ballRadiusM
        var t = startNanos
        while (t <= startNanos + durationNanos) {
            out += SimSample(t, p)
            v = Vec3(v.x, v.y, v.z - 9.81 * dt)
            var n = p + v * dt
            if (!batUsed && bat != null && p.x > bat.atX && n.x <= bat.atX) {
                n = Vec3(bat.atX, n.y, n.z)
                v = bat.outVelocity
                batUsed = true
            }
            if (n.z < r && v.z < 0) {
                n = Vec3(n.x, n.y, r)
                v = Vec3(v.x * floorFriction, v.y * floorFriction, -v.z * floorRestitution)
                if (kotlin.math.abs(v.z) < 0.3) v = Vec3(v.x, v.y, 0.0)
            }
            if (box.mode == com.turfump.core.rules.Mode.BOX) {
                val roof = box.roofHeightM
                if (roof != null && n.z > roof - r && v.z > 0) v = Vec3(v.x, v.y, -v.z * netRestitution)
                if (n.x > box.backNetX - r && v.x > 0) v = Vec3(-v.x * netRestitution, v.y, v.z)
                if (n.x < box.frontNetX + r && v.x < 0) v = Vec3(-v.x * netRestitution, v.y, v.z)
                if (kotlin.math.abs(n.y) > box.halfWidthM - r && n.y * v.y > 0) v = Vec3(v.x, -v.y * netRestitution, v.z)
            }
            p = n
            t += dtNanos
        }
        return out
    }

    /** What a camera would report: projections at its own frame rate and phase, with pixel noise. */
    fun observe(
        samples: List<SimSample>,
        camera: CameraModel,
        fps: Double = 60.0,
        phaseNanos: Long = 0,
        noisePx: Double = 0.7,
        random: Random = Random(1),
    ): List<BallObservation> {
        if (samples.isEmpty()) return emptyList()
        val frame = (1e9 / fps).toLong()
        val start = samples.first().tNanos
        val out = ArrayList<BallObservation>()
        var t = start + phaseNanos
        while (t <= samples.last().tNanos) {
            val idx = ((t - start) / dtNanos).toInt().coerceIn(0, samples.lastIndex)
            val px = camera.project(samples[idx].pos)
            if (px != null && camera.inFrame(px)) {
                out += BallObservation(
                    camera.id, samples[idx].tNanos,
                    px.x + random.nextDouble(-noisePx, noisePx),
                    px.y + random.nextDouble(-noisePx, noisePx),
                    0.9,
                )
            }
            t += frame
        }
        return out
    }
}
