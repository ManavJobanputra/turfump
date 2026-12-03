package com.turfump.app.session

import com.turfump.core.delivery.DeliveryEvent
import com.turfump.core.engine.BatterPose
import com.turfump.core.geom.CameraModel
import com.turfump.core.geom.CameraPose
import com.turfump.core.geom.Intrinsics
import com.turfump.core.geom.Vec3
import com.turfump.core.net.Msg
import com.turfump.core.roles.Role
import com.turfump.core.scene.BoxGeometry
import com.turfump.core.sim.BallSimulator
import com.turfump.core.sim.SimBat
import kotlin.random.Random

/**
 * Demo mode: four virtual phones around a simulated box, so the whole pipeline (fusion, engine,
 * scoring, scoreboard) can be tried on one phone with no turf booked.
 */
class Demo(private val box: BoxGeometry) {
    enum class Kind(val label: String) { DOT("Dot ball"), WIDE("Wide"), FOUR("Back-net four"), CATCH("Edge and catch"), RANDOM("Random") }

    private val k = Intrinsics(1400.0, 1400.0, 960.0, 540.0, 1920, 1080)
    val cameras: Map<Role, CameraModel> = mapOf(
        Role.CAM1_STRIKER_SIDE to CameraModel("cam1", k, CameraPose.lookAt(Vec3(1.2, box.halfWidthM - 0.2, 1.4), Vec3(3.0, 0.0, 0.3))),
        Role.CAM2_BOWLER_SIDE to CameraModel("cam2", k, CameraPose.lookAt(Vec3(box.bowlerCreaseX, box.halfWidthM - 0.2, 1.4), Vec3(box.pitchLengthM + 1.0, 0.0, 0.5))),
        Role.CAM3_BEHIND_STRIKER to CameraModel("cam3", k, CameraPose.lookAt(Vec3(box.frontNetX + 0.2, 0.0, 2.8), Vec3(box.pitchLengthM / 2, 0.0, 0.3))),
        Role.CAM4_CORNER to CameraModel("cam4", k, CameraPose.lookAt(Vec3(box.backNetX - 0.5, -box.halfWidthM + 0.2, 2.8), Vec3(4.0, 0.0, 0.5))),
    )
    private val sim = BallSimulator(box)
    private var clock = 0L
    private val rnd = Random(System.currentTimeMillis())

    fun setupMessages(): List<Msg> =
        cameras.map { (role, cam) -> Msg.Calibration(cam, role, 0.5) } + Msg.Batter(BatterPose(0.95, 1.4, 1.7), 0)

    /** Messages the four phones would send for one delivery, ending with ball dead. */
    fun delivery(kind: Kind): List<Msg> {
        val k = if (kind == Kind.RANDOM) Kind.entries.filter { it != Kind.RANDOM }.random(rnd) else kind
        val start = clock
        clock += 5_000_000_000
        val release = Vec3(box.bowlerCreaseX, 0.1, 0.5)
        val vy = if (k == Kind.WIDE) -1.5 - rnd.nextDouble(0.3) else rnd.nextDouble(-0.08, 0.08)
        val bat = when (k) {
            Kind.FOUR -> SimBat(0.6, Vec3(22.0, rnd.nextDouble(-0.5, 0.5), 3.0))
            Kind.CATCH -> SimBat(0.6, Vec3(6.0, 4.0, 5.0))
            else -> null
        }
        val samples = sim.simulate(release, Vec3(-14.0, vy, 3.0), 2_400_000_000, bat, start)
        val msgs = ArrayList<Msg>()
        cameras.values.forEachIndexed { i, c -> msgs += Msg.Balls(sim.observe(samples, c, 60.0, i * 4_000_000L, random = rnd)) }
        if (k == Kind.FOUR || k == Kind.CATCH) {
            val contact = samples.zipWithNext().first { (a, b) -> b.pos.x > a.pos.x }.first.tNanos
            msgs += Msg.AudioSpike(contact, 0.8, Role.CAM1_STRIKER_SIDE)
            if (k == Kind.CATCH) {
                msgs += Msg.Event(DeliveryEvent.Catch(contact + 700_000_000, Vec3(6.0, 3.5, 2.5), 2, false, 0.92), Role.CAM4_CORNER)
            }
        }
        msgs += Msg.BallDeadSignal(start + 2_400_000_000)
        return msgs
    }
}
