package com.turfump.core.net

import com.turfump.core.delivery.DeliveryEvent
import com.turfump.core.geom.Vec3
import com.turfump.core.roles.Role
import com.turfump.core.rules.Presets
import com.turfump.core.scene.BoxGeometry
import com.turfump.core.track.BallObservation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProtocolTest {
    @Test
    fun `messages round trip as single JSON lines`() {
        val msgs = listOf(
            Msg.Hello(DeviceInfo("p1", "Pixel", 58.0, 60, 240), "TURF42"),
            Msg.Welcome(Role.CAM3_BEHIND_STRIKER, Presets.UNDERARM, BoxGeometry(), 9001),
            Msg.Balls(listOf(BallObservation("cam3", 123, 10.5, 20.25, 0.9))),
            Msg.Event(DeliveryEvent.Bounce(99, Vec3(4.0, 0.1, 0.03)), Role.CAM1_STRIKER_SIDE),
            Msg.ReviewRequest(7, "Team A"),
        )
        for (m in msgs) {
            val line = Wire.encode(m)
            assertFalse('\n' in line)
            assertEquals(m, Wire.decode(line))
        }
    }

    @Test
    fun `type tag is readable`() {
        assertTrue(Wire.encode(Msg.BallDeadSignal(5)).contains("\"type\":\"ball_dead\""))
    }

    @Test
    fun `detection batch stays small`() {
        val batch = Msg.Balls(List(6) { BallObservation("cam1", it * 16_666_666L, 900.0 + it, 500.0, 0.8) })
        assertTrue(Wire.encode(batch).length < 700)
    }
}
