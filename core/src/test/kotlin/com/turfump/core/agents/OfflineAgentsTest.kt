package com.turfump.core.agents

import com.turfump.core.engine.CallType
import com.turfump.core.engine.Decision
import com.turfump.core.engine.Extras
import com.turfump.core.engine.Verdict
import com.turfump.core.engine.Wicket
import com.turfump.core.engine.WicketKind
import com.turfump.core.rules.Bowling
import com.turfump.core.rules.NetCatch
import com.turfump.core.rules.Panel
import com.turfump.core.rules.Presets
import com.turfump.core.rules.RoofOutcome
import com.turfump.core.rules.RuleValidator
import com.turfump.core.score.BallEntry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OfflineAgentsTest {
    @Test
    fun `parses the Hinglish example from the plan`() {
        val r = OfflineRulebook.parse("one tip one hand out, net se catch not out, roof pe dead ball, 5 over")
        val c = r.config
        assertEquals(5, c.overs)
        assertTrue(c.catches.oneTipOneHand)
        assertEquals(NetCatch.NOT_OUT, c.catches.offSideNet)
        assertEquals(RoofOutcome.DEAD_BALL, c.catches.offRoof)
        assertTrue(r.unrecognised.isEmpty(), r.unrecognised.toString())
        assertTrue(RuleValidator.validate(c).isEmpty())
    }

    @Test
    fun `more rules and unknown clauses`() {
        val r = OfflineRulebook.parse("6 players, underarm compulsory; back net 6; side net 2; 2 reviews; toss winner bats")
        assertEquals(6, r.config.players)
        assertEquals(Bowling.UNDERARM_COMPULSORY, r.config.bowling)
        assertEquals(6, r.config.zoneFor(Panel.BACK_NET)?.runs)
        assertEquals(2, r.config.zoneFor(Panel.SIDE_NET)?.runs)
        assertEquals(2, r.config.reviewsPerInnings)
        assertEquals(listOf("toss winner bats"), r.unrecognised)
    }

    @Test
    fun `net catch out is understood`() {
        assertEquals(NetCatch.OUT, OfflineRulebook.parse("net catch out").config.catches.offSideNet)
    }

    @Test
    fun `rule card summarises in plain words`() {
        val lines = RuleCard.lines(Presets.UNDERARM)
        assertTrue("Underarm bowling only" in lines)
        assertTrue("One tip, one hand: out" in lines)
        assertTrue("Back net: 4 runs" in lines, lines.toString())
    }

    private fun verdict(wicket: WicketKind? = null, runs: Int = 0, decisions: List<Decision> = emptyList(), review: Boolean = false) =
        Verdict(decisions, runs, Extras(), wicket?.let { Wicket(it) }, true, false, review, emptyList())

    @Test
    fun `commentary is stable and language aware`() {
        val v = verdict(runs = 4)
        assertEquals(Commentary.line(v, 3), Commentary.line(v, 3))
        assertTrue(Commentary.line(v, 3).contains("4"))
        assertTrue(Commentary.line(verdict(WicketKind.BOWLED), 1, Language.HINGLISH).contains("bowled"))
    }

    @Test
    fun `explainer uses the engine evidence`() {
        val d = Decision(CallType.CAUGHT, false, 0.93, evidence = listOf("not out: ball touched the side net before the catch"))
        assertEquals("Not out: ball touched the side net before the catch (Caught, 93% sure)", ReviewExplainer.explain(verdict(decisions = listOf(d))))
    }

    @Test
    fun `stats pick up repeated dismissals`() {
        val balls = listOf(BallEntry(verdict(WicketKind.ONE_TIP_ONE_HAND)), BallEntry(verdict(WicketKind.ONE_TIP_ONE_HAND)), BallEntry(verdict(runs = 1)))
        assertTrue("Out 2 times by one tip one hand" in Stats.insights(balls))
    }
}
