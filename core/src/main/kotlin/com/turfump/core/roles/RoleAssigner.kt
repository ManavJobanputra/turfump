package com.turfump.core.roles

import com.turfump.core.engine.CallType
import com.turfump.core.engine.Coverage
import com.turfump.core.net.DeviceInfo

data class Assignment(
    val roles: Map<String, Role>,
    val hubDeviceId: String,
    /** Calls that must be made by hand with these phones, shown on the scoreboard. */
    val manualCalls: List<CallType>,
) {
    val reducedMode get() = manualCalls.isNotEmpty()
}

/**
 * Gives each phone the job it can handle. The fastest phone becomes the hub; a phone with
 * 120+ fps high-speed video becomes the DRS phone; camera roles go in the order that buys
 * the most calls (Cam 1, 3, 4 cover scoring, wides, bowled and catches; Cam 2 adds the bowler's end).
 */
object RoleAssigner {
    /** Cameras need roughly real-time detection at 30 fps or better. */
    const val MIN_CAMERA_FPS = 30.0

    private val cameraOrder = listOf(Role.CAM1_STRIKER_SIDE, Role.CAM3_BEHIND_STRIKER, Role.CAM4_CORNER, Role.CAM2_BOWLER_SIDE)

    fun assign(devices: List<DeviceInfo>, wantScoreboard: Boolean = true): Assignment {
        require(devices.isNotEmpty()) { "no phones joined" }
        val roles = LinkedHashMap<String, Role>()
        val pool = devices.sortedByDescending { it.benchmarkFps }.toMutableList()

        // Scoreboard first takes the weakest phone (it only draws numbers), but only if we have spare phones.
        val cameraCapable = pool.count { it.benchmarkFps >= MIN_CAMERA_FPS && it.maxRecordFps >= 60 }
        if (wantScoreboard && pool.size >= 2) {
            val board = pool.last()
            roles[board.deviceId] = Role.SCOREBOARD
            pool.remove(board)
        }

        // DRS: the best high-speed phone, only once three cameras are already possible.
        val drs = pool.filter { it.highSpeedFps >= 120 }.maxByOrNull { it.highSpeedFps * 1000 + it.benchmarkFps }
        if (drs != null && cameraCapable - 1 >= 3) {
            roles[drs.deviceId] = Role.DRS
            pool.remove(drs)
        }

        val cams = pool.filter { it.benchmarkFps >= MIN_CAMERA_FPS && it.maxRecordFps >= 60 }
        cams.zip(cameraOrder).forEach { (d, r) -> roles[d.deviceId] = r }
        pool.filter { it.deviceId !in roles }.forEach { roles[it.deviceId] = Role.SPARE }

        val hub = devices.maxBy { it.benchmarkFps }.deviceId
        val manual = Coverage(roles.values.toSet()).manualCalls()
        return Assignment(roles, hub, manual)
    }

    /** Re-plans after a phone drops out (dead battery, overheating). */
    fun reassignAfterLoss(devices: List<DeviceInfo>, lostDeviceId: String): Assignment =
        assign(devices.filter { it.deviceId != lostDeviceId })
}
