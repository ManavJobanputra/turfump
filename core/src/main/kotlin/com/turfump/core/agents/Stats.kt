package com.turfump.core.agents

import com.turfump.core.score.BallEntry

/** Post-match insights from the ball log, e.g. "Out 3 times to one-tip catches". */
object Stats {
    fun insights(balls: List<BallEntry>): List<String> = buildList {
        val wickets = balls.mapNotNull { it.verdict.wicket?.kind }
        wickets.groupingBy { it }.eachCount().filter { it.value >= 2 }.forEach { (k, n) ->
            add("Out $n times by ${k.name.lowercase().replace('_', ' ')}")
        }
        val wides = balls.sumOf { it.verdict.extras.wides }
        val noBalls = balls.sumOf { it.verdict.extras.noBalls }
        if (wides + noBalls > 0) add("$wides wide run(s) and $noBalls no-ball run(s) given away")
        val dots = balls.count { it.verdict.legal && it.verdict.totalRuns == 0 && it.verdict.wicket == null }
        val legal = balls.count { it.verdict.legal }
        if (legal > 0) add("Dot-ball rate ${dots * 100 / legal}%")
        val overrides = balls.count { it.override != null }
        if (overrides > 0) add("$overrides call(s) changed by a human override")
        val reviews = balls.count { it.verdict.needsReview }
        if (reviews > 0) add("$reviews close call(s) sent to review")
    }
}
