package com.turfump.core.hub

import com.turfump.core.engine.BatterPose
import com.turfump.core.geom.CameraModel
import com.turfump.core.geom.CameraPose
import com.turfump.core.geom.Intrinsics
import com.turfump.core.geom.Vec3
import com.turfump.core.net.Msg
import com.turfump.core.roles.Role
import com.turfump.core.rules.Presets
import com.turfump.core.scene.BoxGeometry
import com.turfump.core.sim.BallSimulator
import com.turfump.core.sim.SimBat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class HubCoordinatorTest {
    private val box = BoxGeometry()
    private val k = Intrinsics(1400.0, 1400.0, 960.0, 540.0, 1920, 1080)
    private val cams = mapOf(
        Role.CAM1_STRIKER_SIDE to CameraModel("cam1", k, CameraPose.lookAt(Vec3(1.2, 5.8, 1.4), Vec3(3.0, 0.0, 0.3))),
        Role.CAM2_BOWLER_SIDE to CameraModel("cam2", k, CameraPose.lookAt(Vec3(14.8, 5.8, 1.4), Vec3(17.0, 0.0, 0.5))),
        Role.CAM3_BEHIND_STRIKER to CameraModel("cam3", k, CameraPose.lookAt(Vec3(-2.8, 0.0, 2.8), Vec3(8.0, 0.0, 0.3))),
        Role.CAM4_CORNER to CameraModel("cam4", k, CameraPose.lookAt(Vec3(19.5, -5.8, 2.8), Vec3(4.0, 0.0, 0.5))),
    )
    private val sim = BallSimulator(box)

    private fun hub() = HubCoordinator(Presets.MUMBAI_BOX, box, "Sharks", "Tigers").also { h ->
        cams.forEach { (role, cam) -> h.handle(Msg.Calibration(cam, role, 0.8)) }
        h.handle(Msg.Batter(BatterPose(0.95, 1.4, 1.7), 0))
    }

    private fun bowl(h: HubCoordinator, vy: Double, bat: SimBat? = null, start: Long = 0): List<Msg> {
        val s = sim.simulate(Vec3(14.8, 0.1, 0.5), Vec3(-14.0, vy, 3.0), 2_400_000_000, bat, start)
        cams.values.forEachIndexed { i, c -> h.handle(Msg.Balls(sim.observe(s, c, 60.0, i * 4_000_000L, random = Random(i)))) }
        return h.handle(Msg.BallDeadSignal(start + 2_400_000_000))
    }

    @Test
    fun `wide delivery flows from detections to the scoreboard`() {
        val h = hub()
        val out = bowl(h, vy = -1.5)
        val verdict = out.filterIsInstance<Msg.VerdictMsg>().single().verdict
        assertEquals(1, verdict.extras.wides, verdict.decisions.toString())
        val score = out.filterIsInstance<Msg.Score>().last()
        assertEquals(1, score.current.runs)
        assertEquals(0, score.current.legalBalls)
        assertEquals("WIDE +1", score.banner)
    }

    @Test
    fun `straight hit into the back net scores four`() {
        val h = hub()
        val out = bowl(h, vy = -0.05, bat = SimBat(0.6, Vec3(22.0, 0.0, 3.0)))
        val verdict = out.filterIsInstance<Msg.VerdictMsg>().single().verdict
        assertEquals(4, verdict.batRuns, verdict.decisions.toString())
        assertEquals(4, h.match.summary(0).runs)
        assertEquals(1, h.match.summary(0).legalBalls)
    }

    @Test
    fun `missing cameras are listed as manual on the scoreboard`() {
        val h = HubCoordinator(Presets.MUMBAI_BOX, box, "A", "B")
        h.handle(Msg.Calibration(cams.getValue(Role.CAM3_BEHIND_STRIKER), Role.CAM3_BEHIND_STRIKER, 1.0))
        val score = h.handle(Msg.Calibration(cams.getValue(Role.CAM4_CORNER), Role.CAM4_CORNER, 1.0)).single() as Msg.Score
        assertTrue("Wide" in score.manualCalls, score.manualCalls.toString())
    }

    @Test
    fun `review uses up a review and re-decides from the DRS track`() {
        val h = hub()
        bowl(h, vy = -1.5)
        h.handle(Msg.Calibration(cams.getValue(Role.CAM3_BEHIND_STRIKER).copy(id = "drs"), Role.DRS, 1.0))
        val req = h.requestReview(1)
        assertTrue(req.first() is Msg.ClipRequest)
        val out = h.handle(Msg.ClipTrack(1, emptyList()))
        assertTrue(out.filterIsInstance<Msg.VerdictMsg>().single().reason.startsWith("Review"))
        assertEquals("DRS review", h.match.balls(0)[0].override)
        assertEquals("NO REVIEWS LEFT", (h.requestReview(1).single() as Msg.Score).banner)
    }

    @Test
    fun `review without a DRS phone is re-checked at once`() {
        val h = hub()
        bowl(h, vy = -1.5)
        val out = h.requestReview(1)
        assertTrue(out.none { it is Msg.ClipRequest })
        assertTrue(out.filterIsInstance<Msg.VerdictMsg>().single().reason.startsWith("Review (main cameras)"))
        assertEquals("Review (main cameras)", h.match.balls(0)[0].override)
    }

    @Test
    fun `ball dead with nothing tracked does not add a ball`() {
        val h = hub()
        val out = h.handle(Msg.BallDeadSignal(5))
        assertEquals("NO DELIVERY SEEN", (out.single() as Msg.Score).banner)
        assertEquals(0, h.match.balls(0).size)
    }
}
