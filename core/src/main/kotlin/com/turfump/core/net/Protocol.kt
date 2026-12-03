package com.turfump.core.net

import com.turfump.core.delivery.DeliveryEvent
import com.turfump.core.engine.BatterPose
import com.turfump.core.engine.Verdict
import com.turfump.core.geom.CameraModel
import com.turfump.core.roles.Role
import com.turfump.core.rules.RuleConfig
import com.turfump.core.scene.BoxGeometry
import com.turfump.core.score.InningsSummary
import com.turfump.core.track.BallObservation
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What a phone reports about itself when it joins. */
@Serializable
data class DeviceInfo(
    val deviceId: String,
    val model: String,
    /** Frames per second of ball detection this phone sustained in the setup benchmark. */
    val benchmarkFps: Double,
    val maxRecordFps: Int,
    val highSpeedFps: Int = 0,
    val batteryPct: Int = 100,
)

@Serializable
data class Health(
    val deviceId: String,
    val batteryPct: Int,
    val temperatureC: Double,
    val droppedFramesPct: Double,
    val syncUncertaintyUs: Long,
)

/**
 * Messages between phones and the hub, sent as one JSON object per line over TCP.
 * Phones send events, never live video: a detection is a few bytes.
 */
@Serializable
sealed class Msg {
    @Serializable @SerialName("hello")
    data class Hello(val device: DeviceInfo, val matchCode: String) : Msg()

    @Serializable @SerialName("welcome")
    data class Welcome(val role: Role, val rules: RuleConfig, val box: BoxGeometry, val syncPort: Int) : Msg()

    @Serializable @SerialName("role")
    data class AssignRole(val deviceId: String, val role: Role) : Msg()

    @Serializable @SerialName("calibration")
    data class Calibration(val camera: CameraModel, val role: Role, val rmsErrorPx: Double) : Msg()

    @Serializable @SerialName("balls")
    data class Balls(val observations: List<BallObservation>) : Msg()

    @Serializable @SerialName("event")
    data class Event(val event: DeliveryEvent, val source: Role) : Msg()

    @Serializable @SerialName("batter")
    data class Batter(val pose: BatterPose, val tNanos: Long) : Msg()

    @Serializable @SerialName("audio_spike")
    data class AudioSpike(val tNanos: Long, val strength: Double, val source: Role) : Msg()

    @Serializable @SerialName("health")
    data class HealthReport(val health: Health) : Msg()

    @Serializable @SerialName("verdict")
    data class VerdictMsg(val deliveryId: Int, val verdict: Verdict, val reason: String) : Msg()

    @Serializable @SerialName("score")
    data class Score(
        val current: InningsSummary,
        val target: Int?,
        val requiredRate: Double?,
        val banner: String,
        val manualCalls: List<String>,
    ) : Msg()

    @Serializable @SerialName("review")
    data class ReviewRequest(val deliveryId: Int, val team: String) : Msg()

    @Serializable @SerialName("clip_request")
    data class ClipRequest(val deliveryId: Int, val fromNanos: Long, val toNanos: Long) : Msg()

    @Serializable @SerialName("clip_track")
    data class ClipTrack(val deliveryId: Int, val observations: List<BallObservation>) : Msg()

    @Serializable @SerialName("override")
    data class Override(val deliveryId: Int, val verdict: Verdict, val reason: String) : Msg()

    @Serializable @SerialName("ball_dead")
    data class BallDeadSignal(val tNanos: Long) : Msg()

    @Serializable @SerialName("bye")
    data class Bye(val deviceId: String) : Msg()
}

object Wire {
    val json = Json {
        classDiscriminator = "type"
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(m: Msg): String = json.encodeToString(Msg.serializer(), m)

    fun decode(line: String): Msg = json.decodeFromString(Msg.serializer(), line)
}
