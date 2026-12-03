package com.turfump.core.delivery

import com.turfump.core.geom.Vec3
import com.turfump.core.rules.Panel
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class End {
    @SerialName("striker") STRIKER,
    @SerialName("bowler") BOWLER,
}

@Serializable
enum class BrokenBy {
    /** The delivery itself hit the stumps (bowled). */
    @SerialName("ball") BALL,
    @SerialName("fielder") FIELDER,
    @SerialName("keeper") KEEPER,
}

/** Everything the hub learns about one delivery, on the shared clock. */
@Serializable
sealed class DeliveryEvent {
    abstract val tNanos: Long

    @Serializable @SerialName("release")
    data class Release(
        override val tNanos: Long,
        val pos: Vec3,
        /** From the bowler's pose: wrist above shoulder at release means not underarm. Null if unseen. */
        val wristAboveShoulder: Boolean? = null,
        val actionConfidence: Double = 0.0,
    ) : DeliveryEvent()

    @Serializable @SerialName("bounce")
    data class Bounce(override val tNanos: Long, val pos: Vec3) : DeliveryEvent()

    @Serializable @SerialName("panel_hit")
    data class PanelHit(override val tNanos: Long, val pos: Vec3, val panel: Panel) : DeliveryEvent()

    @Serializable @SerialName("boundary")
    data class BoundaryCrossed(override val tNanos: Long, val pos: Vec3) : DeliveryEvent()

    /** The ball reached the striker's stumps plane, or would have, without touching bat or pad. */
    @Serializable @SerialName("reached_striker")
    data class ReachedStriker(override val tNanos: Long, val pos: Vec3) : DeliveryEvent()

    @Serializable @SerialName("bat")
    data class BatContact(override val tNanos: Long, val pos: Vec3, val audioConfirmed: Boolean) : DeliveryEvent()

    @Serializable @SerialName("pad")
    data class PadImpact(override val tNanos: Long, val pos: Vec3) : DeliveryEvent()

    @Serializable @SerialName("catch")
    data class Catch(
        override val tNanos: Long,
        val pos: Vec3,
        val hands: Int,
        val juggled: Boolean,
        val confidence: Double,
    ) : DeliveryEvent()

    @Serializable @SerialName("stumps_broken")
    data class StumpsBroken(override val tNanos: Long, val end: End, val by: BrokenBy) : DeliveryEvent()

    /** A batter's bat or foot is grounded behind the popping crease at [end]. */
    @Serializable @SerialName("grounded")
    data class BatterGrounded(override val tNanos: Long, val end: End) : DeliveryEvent()

    /** The batter at [end] has left the crease (nothing grounded behind it). */
    @Serializable @SerialName("ungrounded")
    data class BatterUngrounded(override val tNanos: Long, val end: End) : DeliveryEvent()

    @Serializable @SerialName("run_attempt")
    data class RunAttempt(override val tNanos: Long) : DeliveryEvent()

    @Serializable @SerialName("dead")
    data class BallDead(override val tNanos: Long) : DeliveryEvent()
}
