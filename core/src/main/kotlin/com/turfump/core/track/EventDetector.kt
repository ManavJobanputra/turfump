package com.turfump.core.track

import com.turfump.core.geom.Vec3
import com.turfump.core.rules.Panel
import com.turfump.core.scene.BoxGeometry
import kotlin.math.acos
import kotlin.math.abs

/** Impacts found in a 3D track. */
sealed class TrackEvent {
    abstract val tNanos: Long
    abstract val pos: Vec3

    data class Bounce(override val tNanos: Long, override val pos: Vec3) : TrackEvent()
    data class PanelHit(override val tNanos: Long, override val pos: Vec3, val panel: Panel) : TrackEvent()
    data class BoundaryCrossed(override val tNanos: Long, override val pos: Vec3) : TrackEvent()

    /**
     * A sharp change in direction away from floor and nets: a bat, pad or body contact.
     * [speedRatio] is exit speed over entry speed; a bat sends the ball away fast, a pad deadens it.
     */
    data class Deflection(
        override val tNanos: Long,
        override val pos: Vec3,
        val angleDeg: Double,
        val audioConfirmed: Boolean,
        val speedRatio: Double = 0.0,
    ) : TrackEvent()
}

/**
 * Finds bounces, net hits and deflections from velocity changes along a fused track.
 * A bounce is a flip of vertical velocity near the floor; a net hit is a flip of the normal velocity
 * at a wall plane; anything else sharp is a deflection, confirmed when a bat-like audio spike lines up.
 */
class EventDetector(
    private val box: BoxGeometry,
    private val floorTolM: Double = 0.2,
    private val minDeflectionDeg: Double = 25.0,
    private val audioTolNanos: Long = 15_000_000,
    private val window: Int = 3,
) {
    fun detect(track: List<TrackPoint>, audioSpikes: List<Long> = emptyList()): List<TrackEvent> {
        if (track.size < 2 * window + 1) return emptyList()
        val events = ArrayList<TrackEvent>()
        var i = window
        while (i < track.size - window) {
            val before = velocity(track, i - window, i)
            val after = velocity(track, i, i + window)
            val p = track[i].pos
            var event = classify(track[i].tNanos, p, before, after, audioSpikes)
            if (event is TrackEvent.Deflection) {
                // The window first trips before the impact; slide to the sample with the sharpest turn
                // so the exit velocity is measured wholly after contact.
                val best = (i..minOf(i + window, track.size - window - 1))
                    .mapNotNull { j -> classify(track[j].tNanos, track[j].pos, velocity(track, j - window, j), velocity(track, j, j + window), audioSpikes) as? TrackEvent.Deflection }
                    .maxByOrNull { it.angleDeg }
                if (best != null) {
                    event = best
                    i = track.indexOfFirst { it.tNanos == best.tNanos }
                }
            }
            if (event != null) {
                events += event
                i += window // one impact per window
            } else {
                i++
            }
        }
        if (box.mode == com.turfump.core.rules.Mode.OPEN) {
            track.firstOrNull { box.beyondBoundary(it.pos) }?.let { events += TrackEvent.BoundaryCrossed(it.tNanos, it.pos) }
        }
        return events.sortedBy { it.tNanos }
    }

    private fun classify(t: Long, p: Vec3, before: Vec3, after: Vec3, audio: List<Long>): TrackEvent? {
        if (p.z <= floorTolM + box.ballRadiusM && before.z < -0.3 && after.z > 0.2) return TrackEvent.Bounce(t, p)
        box.panelNear(p)?.let { panel ->
            val flipped = when (panel) {
                Panel.ROOF -> before.z > 0.2 && after.z < -0.2
                Panel.BACK_NET -> before.x > 0.3 && after.x < 0.0
                Panel.FRONT_NET -> before.x < -0.3 && after.x > 0.0
                Panel.SIDE_NET -> abs(before.y) > 0.3 && before.y * after.y < 0
                else -> false
            }
            if (flipped) return TrackEvent.PanelHit(t, p, panel)
        }
        val sb = before.norm()
        val sa = after.norm()
        if (sb < 1.0 || sa < 0.5) return null
        val cos = ((before dot after) / (sb * sa)).coerceIn(-1.0, 1.0)
        val angle = Math.toDegrees(acos(cos))
        if (angle < minDeflectionDeg || p.z <= floorTolM + box.ballRadiusM) return null
        val audioHit = audio.any { abs(it - t) <= audioTolNanos }
        return TrackEvent.Deflection(t, p, angle, audioHit, sa / sb)
    }

    private fun velocity(track: List<TrackPoint>, from: Int, to: Int): Vec3 {
        val a = track[from]
        val b = track[to]
        val dt = (b.tNanos - a.tNanos) / 1e9
        return if (dt <= 0) Vec3.ZERO else (b.pos - a.pos) / dt
    }
}
