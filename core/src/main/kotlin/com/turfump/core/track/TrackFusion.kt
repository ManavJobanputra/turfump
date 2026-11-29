package com.turfump.core.track

import com.turfump.core.geom.CameraModel
import com.turfump.core.geom.Triangulation
import com.turfump.core.geom.Vec2

/**
 * Fuses per-camera 2D detections into a 3D track. Cameras are not frame-locked, so each camera's
 * 2D track is linearly interpolated to a common time grid before triangulating.
 */
class TrackFusion(
    private val cameras: Map<String, CameraModel>,
    private val stepNanos: Long = 8_333_333,
    private val maxGapNanos: Long = 40_000_000,
    private val minConfidence: Double = 0.3,
    private val maxErrorPx: Double = 12.0,
) {
    fun fuse(observations: List<BallObservation>): List<TrackPoint> {
        val perCam = observations
            .filter { it.confidence >= minConfidence && it.cameraId in cameras }
            .groupBy { it.cameraId }
            .mapValues { (_, v) -> v.sortedBy { it.tNanos } }
        if (perCam.size < 2) return emptyList()
        val start = perCam.values.minOf { it.first().tNanos }
        val end = perCam.values.maxOf { it.last().tNanos }
        val out = ArrayList<TrackPoint>()
        var t = start
        while (t <= end) {
            val views = perCam.mapNotNull { (id, obs) -> interpolate(obs, t)?.let { cameras.getValue(id) to it } }
            triangulateRobust(views)?.let { out += TrackPoint(t, it.point, it.rmsErrorPx, it.views) }
            t += stepNanos
        }
        return out
    }

    private fun triangulateRobust(views: List<Pair<CameraModel, Vec2>>): com.turfump.core.geom.Triangulated? {
        if (views.size < 2) return null
        val all = Triangulation.triangulate(views) ?: return null
        if (all.rmsErrorPx <= maxErrorPx) return all
        if (views.size < 3) return null
        // Drop the single view that best explains the error (a false detection on one phone).
        return views.indices
            .mapNotNull { skip -> Triangulation.triangulate(views.filterIndexed { i, _ -> i != skip }) }
            .filter { it.rmsErrorPx <= maxErrorPx }
            .minByOrNull { it.rmsErrorPx }
    }

    private fun interpolate(obs: List<BallObservation>, t: Long): Vec2? {
        var lo = 0
        var hi = obs.size - 1
        if (t < obs[lo].tNanos || t > obs[hi].tNanos) return null
        while (hi - lo > 1) {
            val mid = (lo + hi) / 2
            if (obs[mid].tNanos <= t) lo = mid else hi = mid
        }
        val a = obs[lo]
        val b = obs[hi]
        if (a.tNanos == t) return Vec2(a.u, a.v)
        if (b.tNanos == t) return Vec2(b.u, b.v)
        if (b.tNanos - a.tNanos > maxGapNanos) return null
        val f = (t - a.tNanos).toDouble() / (b.tNanos - a.tNanos)
        return Vec2(a.u + (b.u - a.u) * f, a.v + (b.v - a.v) * f)
    }
}
