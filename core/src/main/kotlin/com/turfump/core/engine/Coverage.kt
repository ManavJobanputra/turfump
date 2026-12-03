package com.turfump.core.engine

import com.turfump.core.roles.Role
import com.turfump.core.roles.Role.CAM1_STRIKER_SIDE
import com.turfump.core.roles.Role.CAM2_BOWLER_SIDE
import com.turfump.core.roles.Role.CAM3_BEHIND_STRIKER
import com.turfump.core.roles.Role.CAM4_CORNER
import com.turfump.core.roles.Role.DRS

/**
 * Which calls the engine may make with the cameras currently online.
 * A call whose cameras are missing is switched to manual instead of guessed.
 */
data class Coverage(val online: Set<Role>) {
    private val cams get() = online.filter { it.isCamera && it != DRS }

    fun supports(call: CallType): Boolean = when (call) {
        CallType.WIDE -> CAM3_BEHIND_STRIKER in online && (CAM1_STRIKER_SIDE in online || CAM2_BOWLER_SIDE in online)
        CallType.NO_BALL_HEIGHT -> CAM1_STRIKER_SIDE in online
        CallType.NO_BALL_ACTION -> CAM2_BOWLER_SIDE in online || DRS in online
        CallType.NO_BALL_UNDERARM_LINE, CallType.NO_BALL_BOUNCES -> cams.size >= 2
        CallType.BOWLED -> CAM3_BEHIND_STRIKER in online && CAM1_STRIKER_SIDE in online
        CallType.CAUGHT, CallType.ONE_TIP_ONE_HAND -> CAM4_CORNER in online && cams.size >= 2
        CallType.RUN_OUT_STRIKER_END, CallType.STUMPED -> CAM1_STRIKER_SIDE in online
        CallType.RUN_OUT_BOWLER_END -> CAM2_BOWLER_SIDE in online
        CallType.LBW -> CAM3_BEHIND_STRIKER in online && CAM1_STRIKER_SIDE in online
        CallType.RUNS, CallType.DEAD_BALL -> cams.size >= 2
    }

    fun manualCalls(): List<CallType> = CallType.entries.filterNot { supports(it) }

    companion object {
        val FULL = Coverage(setOf(CAM1_STRIKER_SIDE, CAM2_BOWLER_SIDE, CAM3_BEHIND_STRIKER, CAM4_CORNER, DRS))
    }
}
