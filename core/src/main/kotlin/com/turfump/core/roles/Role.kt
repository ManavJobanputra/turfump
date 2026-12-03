package com.turfump.core.roles

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Where a phone sits and what it does during a match. */
@Serializable
enum class Role(val label: String, val isCamera: Boolean) {
    @SerialName("cam1") CAM1_STRIKER_SIDE("Cam 1 · side-on, striker's crease", true),
    @SerialName("cam2") CAM2_BOWLER_SIDE("Cam 2 · side-on, bowler's crease", true),
    @SerialName("cam3") CAM3_BEHIND_STRIKER("Cam 3 · high, behind striker", true),
    @SerialName("cam4") CAM4_CORNER("Cam 4 · high, wide corner", true),
    @SerialName("drs") DRS("DRS · high-speed, behind bowler", true),
    @SerialName("scoreboard") SCOREBOARD("Scoreboard", false),
    @SerialName("spare") SPARE("Spare", false),
}
