package com.turfump.core.roles

import com.turfump.core.engine.CallType
import com.turfump.core.net.DeviceInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RoleAssignerTest {
    private fun d(id: String, fps: Double, hs: Int = 0, rec: Int = 60) = DeviceInfo(id, "m", fps, rec, hs)

    @Test
    fun `six phones fill every role`() {
        val a = RoleAssigner.assign(listOf(d("a", 120.0, 240), d("b", 60.0), d("c", 55.0), d("d", 50.0), d("e", 45.0), d("f", 20.0, rec = 30)))
        assertEquals(Role.DRS, a.roles["a"])
        assertEquals(Role.SCOREBOARD, a.roles["f"])
        assertEquals(setOf(Role.CAM1_STRIKER_SIDE, Role.CAM2_BOWLER_SIDE, Role.CAM3_BEHIND_STRIKER, Role.CAM4_CORNER), a.roles.filterKeys { it in "bcde" }.values.toSet())
        assertEquals("a", a.hubDeviceId)
        assertFalse(a.reducedMode, a.manualCalls.toString())
    }

    @Test
    fun `three phones run reduced mode with the right cameras`() {
        val a = RoleAssigner.assign(listOf(d("a", 60.0), d("b", 50.0), d("c", 40.0)), wantScoreboard = false)
        assertEquals(setOf(Role.CAM1_STRIKER_SIDE, Role.CAM3_BEHIND_STRIKER, Role.CAM4_CORNER), a.roles.values.toSet())
        assertTrue(a.reducedMode)
        assertTrue(CallType.RUN_OUT_BOWLER_END in a.manualCalls)
        assertFalse(CallType.WIDE in a.manualCalls)
    }

    @Test
    fun `high-speed phone stays a camera when cameras are short`() {
        val a = RoleAssigner.assign(listOf(d("a", 100.0, 240), d("b", 60.0), d("c", 50.0), d("board", 10.0)))
        assertFalse(Role.DRS in a.roles.values)
    }

    @Test
    fun `losing a phone re-plans`() {
        val all = listOf(d("a", 120.0, 240), d("b", 60.0), d("c", 55.0), d("d", 50.0), d("e", 45.0), d("f", 20.0))
        val a = RoleAssigner.reassignAfterLoss(all, "b")
        assertFalse("b" in a.roles)
        assertTrue(a.roles.values.contains(Role.CAM1_STRIKER_SIDE))
    }
}
