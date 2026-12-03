package com.turfump.core.track

import com.turfump.core.geom.Vec3
import kotlinx.serialization.Serializable

/** A 2D ball detection from one camera, stamped on the shared match clock. */
@Serializable
data class BallObservation(
    val cameraId: String,
    val tNanos: Long,
    val u: Double,
    val v: Double,
    val confidence: Double = 1.0,
)

/** A fused 3D ball position. */
@Serializable
data class TrackPoint(
    val tNanos: Long,
    val pos: Vec3,
    val rmsErrorPx: Double,
    val views: Int,
)

/** Summary of how trustworthy a fused track is around a moment. */
data class TrackQuality(val coverage: Double, val meanViews: Double, val meanErrorPx: Double) {
    /** 0..1 score used by the confidence model. */
    val score: Double
        get() {
            val viewFactor = when {
                meanViews >= 3 -> 1.0
                meanViews >= 2 -> 0.9
                meanViews > 0 -> 0.6
                else -> 0.0
            }
            val e = meanErrorPx / 8.0
            val errorFactor = 1.0 / (1.0 + e * e)
            return (coverage * viewFactor * (0.5 + 0.5 * errorFactor)).coerceIn(0.0, 1.0)
        }

    companion object {
        val NONE = TrackQuality(0.0, 0.0, 0.0)

        /** Quality of [track] within ±[windowNanos] of [t], assuming [expectedStepNanos] sampling. */
        fun around(track: List<TrackPoint>, t: Long, windowNanos: Long = 50_000_000, expectedStepNanos: Long = 8_333_333): TrackQuality {
            val near = track.filter { kotlin.math.abs(it.tNanos - t) <= windowNanos }
            if (near.isEmpty()) return NONE
            val expected = (2 * windowNanos / expectedStepNanos + 1).toDouble()
            return TrackQuality(
                coverage = (near.size / expected).coerceAtMost(1.0),
                meanViews = near.map { it.views }.average(),
                meanErrorPx = near.map { it.rmsErrorPx }.average(),
            )
        }
    }
}
