package com.turfump.core.agents

import com.turfump.core.rules.Bowling
import com.turfump.core.rules.Mode
import com.turfump.core.rules.NetCatch
import com.turfump.core.rules.RoofOutcome
import com.turfump.core.rules.RuleConfig
import com.turfump.core.rules.UnderarmLine

/** Plain-English summary both captains approve before the toss. */
object RuleCard {
    fun lines(c: RuleConfig): List<String> = buildList {
        add("${c.overs} overs, ${c.players} a side" + if (c.lastManStands) ", last man stands" else "")
        add(if (c.mode == Mode.BOX) "Box: nets and roof in play" else "Open turf: boundary rope")
        add(if (c.bowling == Bowling.UNDERARM_COMPULSORY) "Underarm bowling only" else "Any bowling action")
        add("Wide: ${c.wide.runs} run" + (if (c.wide.rebowl) ", re-bowled" else "") + if (c.wide.aboveHead) ", also above head height" else "")
        add("No-ball: full toss above ${c.noBall.fullTossAbove.name.lowercase()}" + if (c.noBall.freeHit) ", free hit next ball" else "")
        when (c.noBall.underarmLine) {
            UnderarmLine.MUST_BOUNCE_AFTER -> add("Ball must bounce after the underarm line")
            UnderarmLine.MUST_REACH -> add("Ball must reach the underarm line")
            UnderarmLine.NONE -> Unit
        }
        c.noBall.maxBounces?.let { add("Most $it bounce(s) before the batter") }
        if (c.catches.oneTipOneHand) add("One tip, one hand: out")
        if (c.mode == Mode.BOX) {
            add("Catch off the side net: " + if (c.catches.offSideNet == NetCatch.OUT) "out" else "not out")
            add("Roof: " + if (c.catches.offRoof == RoofOutcome.DEAD_BALL) "dead ball" else "play on")
        }
        for (z in c.zones) {
            val what = z.runs?.let { "$it runs" } ?: z.result!!.name.lowercase().replace('_', ' ')
            add("${z.panel.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }}: $what")
        }
        add(if (c.lbw) "LBW in play" else "No LBW")
        add("${c.reviewsPerInnings} review(s) per innings")
    }
}
