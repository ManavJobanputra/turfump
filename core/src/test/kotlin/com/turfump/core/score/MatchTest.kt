package com.turfump.core.score

import com.turfump.core.engine.Extras
import com.turfump.core.engine.Verdict
import com.turfump.core.engine.Wicket
import com.turfump.core.engine.WicketKind
import com.turfump.core.rules.Presets
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class MatchTest {
    private fun v(runs: Int = 0, wicket: Boolean = false, wide: Boolean = false, noBall: Boolean = false) = Verdict(
        decisions = emptyList(),
        batRuns = runs,
        extras = Extras(wides = if (wide) 1 else 0, noBalls = if (noBall) 1 else 0),
        wicket = if (wicket) Wicket(WicketKind.BOWLED) else null,
        legal = !wide && !noBall,
        deadBall = false,
        needsReview = false,
        manualCalls = emptyList(),
        freeHitNext = noBall,
    )

    private val rules = Presets.UNDERARM.copy(overs = 1, players = 3)

    @Test
    fun `extras do not count as balls`() {
        val m = Match(rules, "A", "B")
        m.record(v(wide = true))
        m.record(v(4))
        val s = m.summary(0)
        assertEquals(5, s.runs)
        assertEquals(1, s.legalBalls)
        assertEquals("0.1", s.overs)
    }

    @Test
    fun `innings ends after the overs, then chase ends on target`() {
        val m = Match(rules, "A", "B")
        repeat(6) { m.record(v(1)) }
        assertEquals(1, m.innings)
        assertEquals(7, m.target())
        assertEquals(7.0, m.requiredRate()!!, 1e-9)
        m.record(v(4))
        m.record(v(3))
        assertEquals(ResultKind.TEAM_B_WON, m.result())
        assertThrows<IllegalStateException> { m.record(v(1)) }
    }

    @Test
    fun `all out with players minus one wickets`() {
        val m = Match(rules, "A", "B")
        m.record(v(wicket = true))
        m.record(v(wicket = true))
        assertEquals(1, m.innings)
        val lms = Match(rules.copy(lastManStands = true), "A", "B")
        lms.record(v(wicket = true))
        lms.record(v(wicket = true))
        assertEquals(0, lms.innings)
    }

    @Test
    fun `override rewrites history and keeps the reason`() {
        val m = Match(rules, "A", "B")
        val idx = m.record(v(wicket = true))
        m.override(0, idx, v(2), "edge onto pad, not bowled")
        assertEquals(0, m.summary(0).wickets)
        assertEquals(2, m.summary(0).runs)
        assertEquals("edge onto pad, not bowled", m.balls(0)[idx].override)
        assertThrows<IllegalArgumentException> { m.override(0, idx, v(), " ") }
    }

    @Test
    fun `reviews are limited per innings and free hit follows a no-ball`() {
        val m = Match(rules, "A", "B")
        assertTrue(m.useReview())
        assertFalse(m.useReview())
        assertEquals(0, m.summary(0).reviewsLeft)
        m.record(v(noBall = true))
        assertTrue(m.freeHitNext())
        m.record(v())
        assertFalse(m.freeHitNext())
        assertNull(m.requiredRate())
    }
}
