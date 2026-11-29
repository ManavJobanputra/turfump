package com.turfump.core.scene

import com.turfump.core.geom.Vec2
import com.turfump.core.geom.Vec3
import com.turfump.core.rules.Mode
import com.turfump.core.rules.Panel
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Measured layout of one box or open turf, in world coordinates (see [Vec3]).
 * Every venue is measured at setup; nothing here assumes a standard size.
 *
 * The back net is the wall behind the bowler that the batter hits straight into;
 * the front net is the wall behind the striker and keeper.
 */
@Serializable
data class BoxGeometry(
    val mode: Mode = Mode.BOX,
    /** Middle stump to middle stump. Box pitches are usually shorter than 20.12 m. */
    @SerialName("pitch_length_m") val pitchLengthM: Double = 16.0,
    @SerialName("crease_offset_m") val creaseOffsetM: Double = 1.22,
    /** Distance of each painted wide line from the middle-stump line. */
    @SerialName("wide_half_width_m") val wideHalfWidthM: Double = 0.9,
    @SerialName("stump_half_width_m") val stumpHalfWidthM: Double = 0.1143,
    @SerialName("stump_height_m") val stumpHeightM: Double = 0.711,
    /** Gap from the striker's stumps back to the front net (or rope). */
    @SerialName("behind_striker_m") val behindStrikerM: Double = 3.0,
    /** Gap from the bowler's stumps to the back net (or rope). */
    @SerialName("behind_bowler_m") val behindBowlerM: Double = 4.0,
    /** Side nets (or rope) sit at y = ±halfWidth. */
    @SerialName("half_width_m") val halfWidthM: Double = 6.0,
    @SerialName("roof_height_m") val roofHeightM: Double? = 7.0,
    /** Distance of the underarm line from the striker's stumps, if painted. */
    @SerialName("underarm_line_m") val underarmLineM: Double? = null,
    @SerialName("ball_radius_m") val ballRadiusM: Double = 0.0325,
) {
    val frontNetX get() = -behindStrikerM
    val backNetX get() = pitchLengthM + behindBowlerM
    val strikerCreaseX get() = creaseOffsetM
    val bowlerCreaseX get() = pitchLengthM - creaseOffsetM

    fun contains(p: Vec3): Boolean =
        p.x in frontNetX..backNetX && abs(p.y) <= halfWidthM && (roofHeightM == null || p.z <= roofHeightM)

    /** Box mode only: which net or roof a point is within [tol] metres of, if any. */
    fun panelNear(p: Vec3, tol: Double = 0.35): Panel? {
        if (mode != Mode.BOX) return null
        val roof = roofHeightM
        return when {
            roof != null && p.z >= roof - tol -> Panel.ROOF
            p.x >= backNetX - tol -> Panel.BACK_NET
            p.x <= frontNetX + tol -> Panel.FRONT_NET
            abs(p.y) >= halfWidthM - tol -> Panel.SIDE_NET
            else -> null
        }
    }

    /** Open mode only: true once the ball is past the rope. */
    fun beyondBoundary(p: Vec3): Boolean =
        mode == Mode.OPEN && (p.x < frontNetX || p.x > backNetX || abs(p.y) > halfWidthM)

    fun inStumps(y: Double, z: Double): Boolean = abs(y) <= stumpHalfWidthM + ballRadiusM && z <= stumpHeightM + ballRadiusM

    /** Floor points the calibration screen asks the user to tap, in order. */
    fun landmarks(): List<Landmark> = listOf(
        Landmark("striker_stump_left", Vec2(0.0, stumpHalfWidthM)),
        Landmark("striker_stump_right", Vec2(0.0, -stumpHalfWidthM)),
        Landmark("striker_crease_left", Vec2(strikerCreaseX, wideHalfWidthM)),
        Landmark("striker_crease_right", Vec2(strikerCreaseX, -wideHalfWidthM)),
        Landmark("bowler_stump_left", Vec2(pitchLengthM, stumpHalfWidthM)),
        Landmark("bowler_stump_right", Vec2(pitchLengthM, -stumpHalfWidthM)),
        Landmark("bowler_crease_left", Vec2(bowlerCreaseX, wideHalfWidthM)),
        Landmark("bowler_crease_right", Vec2(bowlerCreaseX, -wideHalfWidthM)),
    )
}

@Serializable
data class Landmark(val name: String, val world: Vec2)
