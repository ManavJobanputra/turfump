package com.turfump.core.engine

import com.turfump.core.delivery.BrokenBy
import com.turfump.core.delivery.DeliveryEvent
import com.turfump.core.delivery.DeliveryEvent.BallDead
import com.turfump.core.delivery.DeliveryEvent.BatContact
import com.turfump.core.delivery.DeliveryEvent.Bounce
import com.turfump.core.delivery.DeliveryEvent.Catch
import com.turfump.core.delivery.DeliveryEvent.PanelHit
import com.turfump.core.delivery.DeliveryEvent.Release
import com.turfump.core.delivery.End
import com.turfump.core.geom.Vec3
import com.turfump.core.roles.Role
import com.turfump.core.rules.Panel
import com.turfump.core.rules.Presets
import com.turfump.core.rules.RuleConfig
import com.turfump.core.scene.BoxGeometry
import com.turfump.core.sim.BallSimulator
import com.turfump.core.track.TrackPoint
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DecisionEngineTest {
    private val box = BoxGeometry(underarmLineM = 8.0)
    private val sim = BallSimulator(box)
    private val batter = BatterPose(waistZ = 0.95, shoulderZ = 1.4, headZ = 1.7)

    /** Simulated approach with true positions as a 3-view track, plus its true bounces. */
    private fun approach(vy: Double = -0.05, vz: Double = 3.0, vx: Double = -14.0, y0: Double = 0.1): Pair<List<TrackPoint>, List<Bounce>> {
        val s = sim.simulate(Vec3(14.8, y0, 0.5), Vec3(vx, vy, vz), 1_300_000_000)
        val track = s.filterIndexed { i, _ -> i % 8 == 0 }.map { TrackPoint(it.tNanos, it.pos, 1.0, 3) }
        val bounces = s.zipWithNext().filter { (a, b) -> a.pos.z <= box.ballRadiusM + 1e-9 && b.pos.z > a.pos.z }.map { Bounce(it.first.tNanos, it.first.pos) }
        return track to bounces
    }

    private fun engine(rules: RuleConfig = Presets.UNDERARM) = DecisionEngine(rules, box)

    private fun reached(track: List<TrackPoint>) = DeliveryEvent.ReachedStriker(track.first { it.pos.x <= 0.0 }.tNanos, track.first { it.pos.x <= 0.0 }.pos)

    private fun basic(vy: Double = -0.05, vz: Double = 3.0, extra: List<DeliveryEvent> = emptyList(), y0: Double = 0.1): DeliveryRecord {
        val (track, bounces) = approach(vy, vz, y0 = y0)
        val events = listOf(Release(0, track.first().pos, false, 0.95)) + bounces.filter { it.tNanos < reached(track).tNanos } + reached(track) + extra
        return DeliveryRecord(events.sortedBy { it.tNanos }, track.filter { it.pos.x >= -0.5 }, batter)
    }

    @Test
    fun `straight good-length ball is a legal dot`() {
        val v = engine().decide(basic())
        assertNull(v.wicket)
        assertTrue(v.legal)
        assertEquals(0, v.totalRuns)
        assertFalse(v.decisions.any { it.given }, v.decisions.toString())
        assertEquals("DOT", v.banner())
    }

    @Test
    fun `ball well outside the line is a wide and re-bowled`() {
        val v = engine().decide(basic(vy = -1.4))
        val wide = v.decisions.single { it.type == CallType.WIDE }
        assertTrue(wide.given)
        assertTrue(wide.confidence > 0.85, "conf ${wide.confidence}")
        assertEquals(1, v.extras.wides)
        assertFalse(v.legal)
        assertEquals("WIDE +1", v.banner())
    }

    @Test
    fun `ball on the wide line goes to review instead of a confident call`() {
        // Find a lateral speed that lands right on the line.
        val vy = (1..200).map { -it * 0.01 }.first { vy ->
            val p = BallPath(basic(vy = vy), box).atStumps!!
            kotlin.math.abs(p.y) - box.ballRadiusM >= box.wideHalfWidthM
        }
        val v = engine().decide(basic(vy = vy))
        val wide = v.decisions.single { it.type == CallType.WIDE }
        assertTrue(wide.confidence < 0.85, "conf ${wide.confidence}")
        assertTrue(v.needsReview)
        assertEquals("CHECK PENDING", v.banner())
    }

    @Test
    fun `overarm release under underarm rules is a no-ball`() {
        val r = basic()
        val events = r.events.map { if (it is Release) it.copy(wristAboveShoulder = true) else it }
        val v = engine().decide(r.copy(events = events))
        assertTrue(v.decisions.single { it.type == CallType.NO_BALL_ACTION }.given)
        assertEquals(1, v.extras.noBalls)
        assertFalse(v.legal)
    }

    @Test
    fun `bounce before the underarm line is a no-ball`() {
        val v = engine().decide(basic(vz = 1.0))
        val d = v.decisions.single { it.type == CallType.NO_BALL_UNDERARM_LINE }
        assertTrue(d.given, d.toString())
    }

    @Test
    fun `high full toss above waist is a no-ball`() {
        val (track, _) = approach(vz = 4.6, vx = -17.0)
        val ev = listOf(Release(0, track.first().pos, false, 0.9), reached(track))
        val rules = Presets.MUMBAI_BOX
        val v = DecisionEngine(rules, BoxGeometry()).decide(DeliveryRecord(ev, track.filter { it.pos.x > -0.5 }, batter))
        val d = v.decisions.single { it.type == CallType.NO_BALL_HEIGHT }
        assertTrue(d.given, d.toString())
    }

    @Test
    fun `bowled needs the stumps to break`() {
        val (track, bounces) = approach(vy = -0.05)
        val r = reached(track)
        val ev = listOf(Release(0, track.first().pos, false, 0.95)) + bounces.filter { it.tNanos < r.tNanos } + r +
            DeliveryEvent.StumpsBroken(r.tNanos + 1_000_000, End.STRIKER, BrokenBy.BALL)
        val v = engine().decide(DeliveryRecord(ev, track, batter))
        assertEquals(WicketKind.BOWLED, v.wicket?.kind)
        assertEquals("OUT · bowled", v.banner())
    }

    private fun hitAndCatch(between: List<DeliveryEvent>, hands: Int = 1, juggled: Boolean = false, rules: RuleConfig = Presets.UNDERARM): Verdict {
        val (track, bounces) = approach()
        val contact = track.first { it.pos.x <= 0.6 }
        val pre = bounces.filter { it.tNanos < contact.tNanos }
        val ev = listOf(Release(0, track.first().pos, false, 0.95)) + pre + BatContact(contact.tNanos, contact.pos, true) +
            between + Catch(contact.tNanos + 900_000_000, Vec3(6.0, 2.0, 0.4), hands, juggled, 0.95)
        return DecisionEngine(rules, box).decide(DeliveryRecord(ev.sortedBy { it.tNanos }, track.filter { it.tNanos <= contact.tNanos }, batter, runsCompleted = 1))
    }

    @Test
    fun `clean catch is out and scores nothing`() {
        val v = hitAndCatch(emptyList())
        assertEquals(WicketKind.CAUGHT, v.wicket?.kind)
        assertEquals(0, v.totalRuns)
    }

    @Test
    fun `one tip one hand is out, two hands is not`() {
        val tip = listOf(Bounce(1_300_000_000, Vec3(4.0, 1.0, 0.03)))
        assertEquals(WicketKind.ONE_TIP_ONE_HAND, hitAndCatch(tip).wicket?.kind)
        val two = hitAndCatch(tip, hands = 2)
        assertNull(two.wicket)
        assertTrue(two.decisions.single { it.type == CallType.ONE_TIP_ONE_HAND }.evidence.single().contains("2 hands"))
        assertNull(hitAndCatch(tip, juggled = true).wicket)
    }

    @Test
    fun `side-net catch follows the house rule`() {
        val net = listOf(PanelHit(1_200_000_000, Vec3(4.0, 5.9, 2.0), Panel.SIDE_NET))
        assertNull(hitAndCatch(net).wicket)
        val strict = Presets.UNDERARM.copy(catches = Presets.UNDERARM.catches.copy(offSideNet = com.turfump.core.rules.NetCatch.OUT))
        assertEquals(WicketKind.CAUGHT, hitAndCatch(net, rules = strict).wicket?.kind)
    }

    @Test
    fun `roof hit is a dead ball with no wicket`() {
        val roof = listOf(PanelHit(1_200_000_000, Vec3(4.0, 0.0, 6.9), Panel.ROOF))
        val v = hitAndCatch(roof)
        assertTrue(v.deadBall)
        assertNull(v.wicket)
        assertEquals(0, v.totalRuns)
        assertFalse(v.legal)
    }

    @Test
    fun `back net zone scores four`() {
        val (track, bounces) = approach()
        val contact = track.first { it.pos.x <= 0.6 }
        val ev = listOf(Release(0, track.first().pos, false, 0.95)) + bounces.filter { it.tNanos < contact.tNanos } +
            BatContact(contact.tNanos, contact.pos, true) + PanelHit(contact.tNanos + 800_000_000, Vec3(20.0, 0.0, 2.0), Panel.BACK_NET) +
            BallDead(contact.tNanos + 3_000_000_000)
        val v = engine().decide(DeliveryRecord(ev, track, batter, runsCompleted = 1))
        assertEquals(4, v.batRuns)
        assertEquals("4 RUNS", v.banner())
    }

    @Test
    fun `run out decided by grounding time`() {
        val base = basic(extra = listOf(DeliveryEvent.RunAttempt(1_100_000_000)))
        val out = base.copy(events = (base.events + DeliveryEvent.BatterUngrounded(1_100_000_000, End.BOWLER) +
            DeliveryEvent.StumpsBroken(2_000_000_000, End.BOWLER, BrokenBy.FIELDER) +
            DeliveryEvent.BatterGrounded(2_080_000_000, End.BOWLER)).sortedBy { it.tNanos })
        val v = engine().decide(out)
        assertEquals(WicketKind.RUN_OUT, v.wicket?.kind)
        assertEquals(End.BOWLER, v.wicket?.end)
        val safe = base.copy(events = (base.events + DeliveryEvent.BatterUngrounded(1_100_000_000, End.BOWLER) +
            DeliveryEvent.BatterGrounded(1_900_000_000, End.BOWLER) +
            DeliveryEvent.StumpsBroken(2_000_000_000, End.BOWLER, BrokenBy.FIELDER)).sortedBy { it.tNanos })
        val s = engine().decide(safe)
        assertNull(s.wicket)
        assertEquals(100.0, s.decisions.single { it.type == CallType.RUN_OUT_BOWLER_END }.margin!!, 1e-6)
    }

    @Test
    fun `missing camera turns calls manual instead of guessing`() {
        val coverage = Coverage(setOf(Role.CAM3_BEHIND_STRIKER, Role.CAM4_CORNER))
        val v = engine().decide(basic(vy = -1.4), coverage)
        assertTrue(CallType.WIDE in v.manualCalls)
        assertTrue(v.decisions.none { it.type == CallType.WIDE })
        assertTrue(CallType.RUN_OUT_BOWLER_END in v.manualCalls)
    }

    @Test
    fun `three-phone setup still covers scoring, wides, bowled and catches`() {
        val c = Coverage(setOf(Role.CAM1_STRIKER_SIDE, Role.CAM3_BEHIND_STRIKER, Role.CAM4_CORNER))
        for (t in listOf(CallType.RUNS, CallType.WIDE, CallType.BOWLED, CallType.CAUGHT)) assertTrue(c.supports(t), t.name)
        assertFalse(c.supports(CallType.RUN_OUT_BOWLER_END))
    }

    @Test
    fun `same input gives the same verdict`() {
        val r = basic(vy = -1.0)
        assertEquals(engine().decide(r), engine().decide(r))
    }
}
