package com.turfump.core.rules

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Box (nets + roof) or open mini-ground with a boundary rope. */
@Serializable
enum class Mode {
    @SerialName("box") BOX,
    @SerialName("open") OPEN,
}

@Serializable
enum class Bowling {
    @SerialName("any") ANY,
    @SerialName("underarm_compulsory") UNDERARM_COMPULSORY,
}

/** Body landmark a full toss is measured against. */
@Serializable
enum class HeightRef {
    @SerialName("waist") WAIST,
    @SerialName("shoulder") SHOULDER,
    @SerialName("head") HEAD,
}

/** What the painted underarm line means at this venue. */
@Serializable
enum class UnderarmLine {
    /** No underarm line in play. */
    @SerialName("none") NONE,

    /** The first bounce must land between the line and the batter. */
    @SerialName("must_bounce_after") MUST_BOUNCE_AFTER,

    /** The ball only has to reach the line (rolling is fine). */
    @SerialName("must_reach") MUST_REACH,
}

@Serializable
enum class NetCatch {
    @SerialName("out") OUT,
    @SerialName("not_out") NOT_OUT,
}

@Serializable
enum class RoofOutcome {
    @SerialName("dead_ball") DEAD_BALL,
    @SerialName("play_on") PLAY_ON,
}

/** Surfaces the ball can hit. Nets in box mode, rope in open mode. */
@Serializable
enum class Panel {
    @SerialName("back_net") BACK_NET,
    @SerialName("front_net") FRONT_NET,
    @SerialName("side_net") SIDE_NET,
    @SerialName("roof") ROOF,
    @SerialName("boundary_ground") BOUNDARY_GROUND,
    @SerialName("boundary_full") BOUNDARY_FULL,
}

@Serializable
enum class ZoneResult {
    @SerialName("dead_ball") DEAD_BALL,
    @SerialName("out") OUT,
}

@Serializable
data class WideRule(
    /** "painted" uses the calibrated wide lines; "distance" uses [distanceM] from the middle stump. */
    val lines: String = "painted",
    @SerialName("distance_m") val distanceM: Double? = null,
    @SerialName("above_head") val aboveHead: Boolean = true,
    val runs: Int = 1,
    val rebowl: Boolean = true,
)

@Serializable
data class NoBallRule(
    @SerialName("full_toss_above") val fullTossAbove: HeightRef = HeightRef.WAIST,
    @SerialName("underarm_line") val underarmLine: UnderarmLine = UnderarmLine.NONE,
    /** Most bounces allowed before the ball reaches the batter; null = no limit. */
    @SerialName("max_bounces") val maxBounces: Int? = null,
    val runs: Int = 1,
    val rebowl: Boolean = true,
    @SerialName("free_hit") val freeHit: Boolean = false,
)

@Serializable
data class CatchRule(
    @SerialName("one_tip_one_hand") val oneTipOneHand: Boolean = true,
    @SerialName("off_side_net") val offSideNet: NetCatch = NetCatch.NOT_OUT,
    @SerialName("off_roof") val offRoof: RoofOutcome = RoofOutcome.DEAD_BALL,
)

/** Runs or a result for the first surface the ball hits after leaving the bat. */
@Serializable
data class Zone(
    val panel: Panel,
    val runs: Int? = null,
    val result: ZoneResult? = null,
)

@Serializable
data class RuleConfig(
    val mode: Mode = Mode.BOX,
    val bowling: Bowling = Bowling.ANY,
    val overs: Int = 6,
    val players: Int = 7,
    val wide: WideRule = WideRule(),
    @SerialName("no_ball") val noBall: NoBallRule = NoBallRule(),
    val catches: CatchRule = CatchRule(),
    val zones: List<Zone> = emptyList(),
    val lbw: Boolean = false,
    @SerialName("reviews_per_innings") val reviewsPerInnings: Int = 1,
    @SerialName("last_man_stands") val lastManStands: Boolean = false,
) {
    fun zoneFor(panel: Panel): Zone? = zones.firstOrNull { it.panel == panel }
}
