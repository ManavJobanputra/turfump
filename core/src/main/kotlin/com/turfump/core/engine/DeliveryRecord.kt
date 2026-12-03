package com.turfump.core.engine

import com.turfump.core.delivery.DeliveryEvent
import com.turfump.core.track.TrackPoint
import kotlinx.serialization.Serializable

@Serializable
enum class Handedness { RIGHT, LEFT }

/** Batter body heights (metres) from pose while standing upright, and where they stood. */
@Serializable
data class BatterPose(
    val waistZ: Double,
    val shoulderZ: Double,
    val headZ: Double,
    /** Batter's body centre (y) when the ball reached them. */
    val centerY: Double = 0.0,
    val handedness: Handedness = Handedness.RIGHT,
    val confidence: Double = 0.9,
)

/** Everything the engine reads about one delivery. */
@Serializable
data class DeliveryRecord(
    val events: List<DeliveryEvent>,
    val track: List<TrackPoint> = emptyList(),
    val batter: BatterPose? = null,
    /** Runs completed by running, counted by the hub from batter crossings. */
    val runsCompleted: Int = 0,
) {
    inline fun <reified T : DeliveryEvent> all(): List<T> = events.filterIsInstance<T>()
    inline fun <reified T : DeliveryEvent> first(): T? = events.firstOrNull { it is T } as T?
}
