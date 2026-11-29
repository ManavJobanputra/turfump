package com.turfump.core.track

import com.turfump.core.geom.CameraModel
import com.turfump.core.geom.CameraPose
import com.turfump.core.geom.Intrinsics
import com.turfump.core.geom.Vec3
import com.turfump.core.rules.Panel
import com.turfump.core.scene.BoxGeometry
import com.turfump.core.sim.BallSimulator
import com.turfump.core.sim.SimBat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class TrackingTest {
    private val box = BoxGeometry()
    private val k = Intrinsics(1400.0, 1400.0, 960.0, 540.0, 1920, 1080)
    private val cams = listOf(
        CameraModel("cam3", k, CameraPose.lookAt(Vec3(-2.8, 0.0, 2.8), Vec3(8.0, 0.0, 0.3))),
        CameraModel("cam1", k, CameraPose.lookAt(Vec3(1.2, 5.8, 1.4), Vec3(3.0, 0.0, 0.3))),
        CameraModel("cam2", k, CameraPose.lookAt(Vec3(14.8, 5.8, 1.4), Vec3(17.0, 0.0, 0.5))),
        CameraModel("cam4", k, CameraPose.lookAt(Vec3(19.5, -5.8, 2.8), Vec3(4.0, 0.0, 0.5))),
    ).associateBy { it.id }
    private val sim = BallSimulator(box)

    /** Underarm delivery: released at the bowler's crease, ~60 km/h, one bounce before the batter. */
    private fun delivery(bat: SimBat? = null, durationNanos: Long = 1_800_000_000) =
        sim.simulate(Vec3(14.8, 0.1, 0.5), Vec3(-14.0, -0.05, 3.0), durationNanos, bat)

    private fun observe(samples: List<com.turfump.core.sim.SimSample>) =
        cams.values.mapIndexed { i, c -> sim.observe(samples, c, 60.0, phaseNanos = i * 5_000_000L, random = Random(i)) }.flatten()

    @Test
    fun `fusion reconstructs the flight within a few centimetres`() {
        val truth = delivery()
        val track = TrackFusion(cams).fuse(observe(truth))
        assertTrue(track.size > 100, "track size ${track.size}")
        val byTime = truth.associateBy { it.tNanos / 1_000_000 }
        val errors = track.mapNotNull { tp -> byTime[tp.tNanos / 1_000_000]?.let { (it.pos - tp.pos).norm() } }
        val median = errors.sorted()[errors.size / 2]
        assertTrue(median < 0.05, "median error $median")
    }

    @Test
    fun `detector finds the bounce near where it happened`() {
        val truth = delivery()
        val trueBounce = truth.zipWithNext().first { (a, b) -> a.pos.z <= box.ballRadiusM + 1e-9 && b.pos.z > a.pos.z }.first
        val track = TrackFusion(cams).fuse(observe(truth))
        val events = EventDetector(box).detect(track)
        val bounce = events.filterIsInstance<TrackEvent.Bounce>().firstOrNull()
        assertNotNull(bounce, "events $events")
        assertTrue(kotlin.math.abs(bounce!!.pos.x - trueBounce.pos.x) < 0.4, "bounce at ${bounce.pos} truth ${trueBounce.pos}")
    }

    @Test
    fun `bat contact shows as a deflection and confirmed by audio`() {
        val truth = delivery(SimBat(0.6, Vec3(12.0, 3.0, 4.0)))
        val contactT = truth.zipWithNext().first { (a, b) -> b.pos.x > a.pos.x }.first.tNanos
        val track = TrackFusion(cams).fuse(observe(truth))
        val events = EventDetector(box).detect(track, audioSpikes = listOf(contactT))
        val defl = events.filterIsInstance<TrackEvent.Deflection>().firstOrNull()
        assertNotNull(defl, "events $events")
        assertTrue(defl!!.audioConfirmed)
        assertTrue(defl.angleDeg > 90)
    }

    @Test
    fun `back net rebound is a panel hit`() {
        val truth = delivery(SimBat(0.6, Vec3(25.0, 0.0, 3.0)), durationNanos = 2_600_000_000)
        val track = TrackFusion(cams).fuse(observe(truth))
        val events = EventDetector(box).detect(track)
        assertTrue(events.any { it is TrackEvent.PanelHit && it.panel == Panel.BACK_NET }, "events $events")
    }

    @Test
    fun `flight segment projects the crease crossing`() {
        val truth = delivery()
        val track = TrackFusion(cams).fuse(observe(truth))
        val pre = track.filter { it.pos.x > 9.0 }
        val seg = FlightSegment.fit(pre)!!
        val t = seg.timeAtX(box.strikerCreaseX, extendNanos = 2_000_000_000)
        assertNotNull(t)
        assertEquals(box.strikerCreaseX, seg.positionAt(t!!).x, 1e-6)
    }

    @Test
    fun `one camera alone gives no 3D track`() {
        val truth = delivery()
        val obs = sim.observe(truth, cams.getValue("cam3"))
        assertTrue(TrackFusion(cams).fuse(obs).isEmpty())
    }

    @Test
    fun `a false detection on one of three phones is rejected`() {
        val truth = delivery()
        val obs = observe(truth).map { if (it.cameraId == "cam4" && it.tNanos in 600_000_000L..750_000_000L) it.copy(u = it.u + 300) else it }
        val track = TrackFusion(cams).fuse(obs)
        val window = track.filter { it.tNanos in 600_000_000L..750_000_000L }
        assertTrue(window.size > 10, "window ${window.size}")
        assertTrue(window.all { it.rmsErrorPx < 12 }, window.joinToString { "${it.views}/${"%.1f".format(it.rmsErrorPx)}" })
        val byTime = truth.associateBy { it.tNanos / 1_000_000 }
        val worst = window.maxOf { (byTime.getValue(it.tNanos / 1_000_000).pos - it.pos).norm() }
        assertTrue(worst < 0.1, "worst error $worst")
    }

    @Test
    fun `quality score falls with fewer views`() {
        val three = TrackQuality(1.0, 3.0, 1.0).score
        val two = TrackQuality(1.0, 2.0, 1.0).score
        val gappy = TrackQuality(0.3, 2.0, 1.0).score
        assertTrue(three > two && two > gappy)
    }
}
