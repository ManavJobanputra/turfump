package com.turfump.core.score

import com.turfump.core.engine.Verdict
import com.turfump.core.rules.RuleConfig
import kotlinx.serialization.Serializable

/** One scored delivery. [override] holds the reason when a human replaced the engine's verdict. */
@Serializable
data class BallEntry(val verdict: Verdict, val override: String? = null)

@Serializable
data class InningsSummary(
    val battingTeam: String,
    val runs: Int,
    val wickets: Int,
    val legalBalls: Int,
    val wides: Int,
    val noBalls: Int,
    val byes: Int,
    val reviewsLeft: Int,
) {
    val overs: String get() = "${legalBalls / 6}.${legalBalls % 6}"
}

@Serializable
enum class ResultKind { IN_PROGRESS, TEAM_A_WON, TEAM_B_WON, TIE }

/**
 * Event-sourced scorecard: the match state is always recomputed from the ball log,
 * so an override anywhere in the log fixes every number after it.
 */
class Match(val rules: RuleConfig, val teamA: String, val teamB: String) {
    private val log = mutableListOf(mutableListOf<BallEntry>(), mutableListOf<BallEntry>())
    private val reviewsUsed = intArrayOf(0, 0)

    val innings: Int get() = if (isInningsOver(0)) 1 else 0

    fun balls(inningsIndex: Int): List<BallEntry> = log[inningsIndex]

    fun record(verdict: Verdict): Int {
        check(result() == ResultKind.IN_PROGRESS) { "match is over" }
        val i = innings
        log[i] += BallEntry(verdict)
        return log[i].lastIndex
    }

    /** Replaces one ball's verdict, keeping the reason on the scorecard. */
    fun override(inningsIndex: Int, ballIndex: Int, verdict: Verdict, reason: String) {
        require(reason.isNotBlank()) { "an override needs a reason" }
        log[inningsIndex][ballIndex] = BallEntry(verdict, reason)
    }

    /** True when the batting side may still review; consumes one review. */
    fun useReview(): Boolean {
        val i = innings
        if (reviewsUsed[i] >= rules.reviewsPerInnings) return false
        reviewsUsed[i]++
        return true
    }

    fun summary(i: Int): InningsSummary {
        var runs = 0
        var wickets = 0
        var legal = 0
        var wides = 0
        var noBalls = 0
        var byes = 0
        for (b in log[i]) {
            val v = b.verdict
            runs += v.totalRuns
            if (v.wicket != null) wickets++
            if (v.legal) legal++
            wides += v.extras.wides
            noBalls += v.extras.noBalls
            byes += v.extras.byes
        }
        return InningsSummary(if (i == 0) teamA else teamB, runs, wickets, legal, wides, noBalls, byes, rules.reviewsPerInnings - reviewsUsed[i])
    }

    /** Free hit applies to the next ball after a no-ball, if the rules use free hits. */
    fun freeHitNext(): Boolean = log[innings].lastOrNull()?.verdict?.freeHitNext == true

    private val maxWickets get() = if (rules.lastManStands) rules.players else rules.players - 1

    private fun isInningsOver(i: Int): Boolean {
        val s = summary(i)
        if (s.legalBalls >= rules.overs * 6 || s.wickets >= maxWickets) return true
        return i == 1 && s.runs >= target()
    }

    fun target(): Int = summary(0).runs + 1

    fun result(): ResultKind {
        if (!isInningsOver(0) || !isInningsOver(1)) return ResultKind.IN_PROGRESS
        val a = summary(0).runs
        val b = summary(1).runs
        return when {
            b > a -> ResultKind.TEAM_B_WON
            a > b -> ResultKind.TEAM_A_WON
            else -> ResultKind.TIE
        }
    }

    /** Runs per over the chasing side needs from here, or null outside a chase. */
    fun requiredRate(): Double? {
        if (innings != 1 || result() != ResultKind.IN_PROGRESS) return null
        val s = summary(1)
        val left = rules.overs * 6 - s.legalBalls
        return if (left <= 0) null else (target() - s.runs) * 6.0 / left
    }
}
