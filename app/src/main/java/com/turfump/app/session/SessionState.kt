package com.turfump.app.session

import com.turfump.core.net.DeviceInfo
import com.turfump.core.net.Msg
import com.turfump.core.roles.Role
import com.turfump.core.rules.Presets
import com.turfump.core.rules.RuleConfig
import com.turfump.core.scene.BoxGeometry

enum class Screen { HOME, LOBBY, RULES, CALIBRATE, CAMERA, SCOREBOARD, DRS }

/** Everything the screens draw. Immutable; the session publishes a new copy on each change. */
data class SessionState(
    val screen: Screen = Screen.HOME,
    val isHub: Boolean = false,
    val myDeviceId: String = "",
    val myRole: Role? = null,
    val teamA: String = "Team A",
    val teamB: String = "Team B",
    val matchCode: String = "",
    /** turfump://join?host=…&port=…&code=… shown as a QR on the hub. */
    val joinUri: String = "",
    val devices: List<DeviceInfo> = emptyList(),
    val roles: Map<String, Role> = emptyMap(),
    val reducedModeNote: String? = null,
    val rules: RuleConfig = Presets.MUMBAI_BOX,
    val box: BoxGeometry = BoxGeometry(),
    val ruleCard: List<String> = emptyList(),
    val ruleSource: String = "",
    val unrecognisedRules: List<String> = emptyList(),
    val captainsApproved: Set<String> = emptySet(),
    val calibrated: Set<Role> = emptySet(),
    val calibrationErrorPx: Double? = null,
    val syncUncertaintyUs: Long? = null,
    val score: Msg.Score? = null,
    val lastVerdict: Msg.VerdictMsg? = null,
    val commentary: String = "",
    val detectorName: String = "",
    val detectionsPerSecond: Double = 0.0,
    val message: String? = null,
) {
    val rulesApproved get() = captainsApproved.containsAll(listOf(teamA, teamB))
}
