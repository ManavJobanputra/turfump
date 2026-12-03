package com.turfump.core.delivery

import com.turfump.core.delivery.DeliveryStateMachine.State
import com.turfump.core.geom.Vec3
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DeliveryStateMachineTest {
    private val p = Vec3(0.0, 0.0, 0.0)

    @Test
    fun `normal delivery walks every state`() {
        val m = DeliveryStateMachine()
        assertTrue(m.accept(DeliveryEvent.Release(0, p)))
        assertEquals(State.IN_FLIGHT, m.state)
        assertTrue(m.accept(DeliveryEvent.Bounce(400, p)))
        assertEquals(State.BOUNCED, m.state)
        assertTrue(m.accept(DeliveryEvent.ReachedStriker(900, p)))
        assertEquals(State.AT_BATTER, m.state)
        assertTrue(m.accept(DeliveryEvent.RunAttempt(1000)))
        assertEquals(State.IN_PLAY, m.state)
        assertTrue(m.accept(DeliveryEvent.BallDead(3000)))
        assertEquals(State.DEAD, m.state)
        assertEquals(5, m.events.size)
    }

    @Test
    fun `rejects events out of order or before release`() {
        val m = DeliveryStateMachine()
        assertFalse(m.accept(DeliveryEvent.Bounce(10, p)))
        assertTrue(m.accept(DeliveryEvent.Release(100, p)))
        assertFalse(m.accept(DeliveryEvent.Bounce(50, p)))
        assertFalse(m.accept(DeliveryEvent.Release(200, p)))
        assertTrue(m.accept(DeliveryEvent.BatContact(300, p, true)))
        assertEquals(State.IN_PLAY, m.state)
        assertTrue(m.accept(DeliveryEvent.BallDead(400)))
        assertFalse(m.accept(DeliveryEvent.Bounce(500, p)))
        m.reset()
        assertEquals(State.IDLE, m.state)
        assertTrue(m.events.isEmpty())
    }
}
