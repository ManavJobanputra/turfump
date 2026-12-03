package com.turfump.core.engine

import com.turfump.core.delivery.End
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class CallType(val label: String) {
    @SerialName("wide") WIDE("Wide"),
    @SerialName("no_ball_height") NO_BALL_HEIGHT("No-ball (height)"),
    @SerialName("no_ball_action") NO_BALL_ACTION("No-ball (action)"),
    @SerialName("no_ball_underarm_line") NO_BALL_UNDERARM_LINE("No-ball (underarm line)"),
    @SerialName("no_ball_bounces") NO_BALL_BOUNCES("No-ball (bounces)"),
    @SerialName("bowled") BOWLED("Bowled"),
    @SerialName("caught") CAUGHT("Caught"),
    @SerialName("one_tip_one_hand") ONE_TIP_ONE_HAND("One-tip-one-hand"),
    @SerialName("run_out_striker") RUN_OUT_STRIKER_END("Run out (striker's end)"),
    @SerialName("run_out_bowler") RUN_OUT_BOWLER_END("Run out (bowler's end)"),
    @SerialName("stumped") STUMPED("Stumped"),
    @SerialName("lbw") LBW("LBW"),
    @SerialName("dead_ball") DEAD_BALL("Dead ball"),
    @SerialName("runs") RUNS("Runs"),
}

/**
 * One judged question about a delivery. [given] says whether the call was made (wide given, batter out);
 * [margin] is how far the evidence was from the line, in metres or milliseconds.
 */
@Serializable
data class Decision(
    val type: CallType,
    val given: Boolean,
    val confidence: Double,
    val margin: Double? = null,
    val evidence: List<String> = emptyList(),
    val manual: Boolean = false,
)

@Serializable
enum class WicketKind {
    @SerialName("bowled") BOWLED,
    @SerialName("caught") CAUGHT,
    @SerialName("one_tip_one_hand") ONE_TIP_ONE_HAND,
    @SerialName("run_out") RUN_OUT,
    @SerialName("stumped") STUMPED,
    @SerialName("lbw") LBW,
    @SerialName("zone_out") ZONE_OUT,
}

@Serializable
data class Wicket(val kind: WicketKind, val end: End = End.STRIKER)

@Serializable
data class Extras(val wides: Int = 0, val noBalls: Int = 0, val byes: Int = 0) {
    val total get() = wides + noBalls + byes
}

/** The engine's full answer for one delivery. */
@Serializable
data class Verdict(
    val decisions: List<Decision>,
    val batRuns: Int,
    val extras: Extras,
    val wicket: Wicket?,
    /** Counts towards the over. False for a re-bowled wide or no-ball, or a dead ball. */
    val legal: Boolean,
    val deadBall: Boolean,
    val needsReview: Boolean,
    val manualCalls: List<CallType>,
    val freeHitNext: Boolean = false,
) {
    val totalRuns get() = batRuns + extras.total

    /** Short banner text for the scoreboard, e.g. "WIDE +1" or "OUT · one-tip catch". */
    fun banner(): String = when {
        needsReview -> "CHECK PENDING"
        deadBall -> "DEAD BALL"
        wicket != null -> "OUT · " + wicket.kind.name.lowercase().replace('_', ' ')
        extras.wides > 0 -> "WIDE +${totalRuns}"
        extras.noBalls > 0 -> "NO-BALL +${totalRuns}"
        totalRuns == 0 -> "DOT"
        else -> "$totalRuns RUN" + if (totalRuns == 1) "" else "S"
    }
}
