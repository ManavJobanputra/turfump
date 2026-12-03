package com.turfump.app.session

import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.turfump.app.BuildConfig
import com.turfump.app.agents.AgentClient
import com.turfump.app.audio.AudioSpikeListener
import com.turfump.app.camera.BallDetector
import com.turfump.app.camera.CameraController
import com.turfump.app.camera.ColorMotionDetector
import com.turfump.app.camera.PoseEstimator
import com.turfump.app.camera.PoseGeometry
import com.turfump.app.camera.TrackNetDetector
import com.turfump.app.drs.ClipAnalyzer
import com.turfump.app.drs.HighSpeedRecorder
import com.turfump.app.health.HealthMonitor
import com.turfump.app.net.HubServer
import com.turfump.app.net.PeerClient
import com.turfump.app.sync.SyncClient
import com.turfump.app.sync.SyncServer
import com.turfump.core.agents.Language
import com.turfump.core.geom.Calibration
import com.turfump.core.geom.CameraModel
import com.turfump.core.geom.FloorCorrespondence
import com.turfump.core.hub.HubCoordinator
import com.turfump.core.net.DeviceInfo
import com.turfump.core.net.Msg
import com.turfump.core.roles.Role
import com.turfump.core.roles.RoleAssigner
import com.turfump.core.rules.Presets
import com.turfump.core.track.BallObservation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Runs one phone's part of the match. The hub phone hosts the server, the clock and the
 * [HubCoordinator]; every other phone joins by QR and plays the role the hub gives it.
 * All umpiring happens on the hub with no internet; the cloud agents are optional extras.
 */
class MatchSession(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(SessionState(myDeviceId = UUID.randomUUID().toString().take(8)))
    val state: StateFlow<SessionState> = _state

    private val agents = AgentClient(BuildConfig.AGENT_SERVER_URL)
    private val health by lazy { HealthMonitor(context, _state.value.myDeviceId) }

    // Hub side
    private var server: HubServer? = null
    private var syncServer: SyncServer? = null
    private var hub: HubCoordinator? = null
    private var lastObservationAt = 0L
    private var deliveryOpen = false
    private var demo: Demo? = null

    // Phone side
    private var peer: PeerClient? = null
    private var sync: SyncClient? = null
    private var camera: CameraController? = null
    private var detector: BallDetector? = null
    private var pose: PoseEstimator? = null
    private var audio: AudioSpikeListener? = null
    private var drs: HighSpeedRecorder? = null
    private var myCamera: CameraModel? = null
    private val outbox = ConcurrentLinkedQueue<BallObservation>()

    private fun set(f: (SessionState) -> SessionState) = _state.update(f)

    fun info(): DeviceInfo {
        val hs = runCatching { HighSpeedRecorder(context).let { if (it.configure()) it.fps else 0 } }.getOrDefault(0)
        return DeviceInfo(_state.value.myDeviceId, Build.MODEL ?: "phone", benchmarkFps(), 60, hs)
    }

    /** Quick setup benchmark: how many 1080p frames per second the fallback detector manages here. */
    private fun benchmarkFps(): Double {
        val d = ColorMotionDetector()
        val w = 1920; val h = 1080
        val f = com.turfump.app.camera.YuvFrame(w, h, ByteArray(w * h) { 90 }, w, ByteArray(w * h / 4) { 110.toByte() }, ByteArray(w * h / 4) { 100 }, w / 2, 1, 0)
        val start = SystemClock.elapsedRealtimeNanos()
        repeat(10) { d.detect(f) }
        val secs = (SystemClock.elapsedRealtimeNanos() - start) / 1e9
        return if (secs <= 0) 999.0 else 10 / secs
    }

    // ---------------------------------------------------------------- hub

    fun createMatch(teamA: String, teamB: String) {
        val code = (1..6).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".random() }.joinToString("")
        val me = info()
        val srv = HubServer(scope, code,
            onJoin = { d -> set { s -> s.copy(devices = s.devices.filter { it.deviceId != d.deviceId } + d) } },
            onLeave = { id -> onPhoneLost(id) },
            onMessage = { id, m -> onHubMessage(id, m) },
        ).also { it.start() }
        val ss = SyncServer(scope).also { it.start() }
        server = srv; syncServer = ss
        val host = localIp()
        set {
            it.copy(
                screen = Screen.LOBBY, isHub = true, teamA = teamA.ifBlank { "Team A" }, teamB = teamB.ifBlank { "Team B" },
                matchCode = code, devices = listOf(me),
                joinUri = "turfump://join?host=$host&port=${srv.port}&sync=${ss.port}&code=$code",
            )
        }
        startDeadBallWatch()
    }

    fun assignRoles() {
        val s = _state.value
        val a = RoleAssigner.assign(s.devices)
        val note = if (a.reducedMode) "Manual today: " + a.manualCalls.joinToString { it.label } else null
        set { it.copy(roles = a.roles, reducedModeNote = note, myRole = a.roles[s.myDeviceId], screen = Screen.RULES) }
    }

    suspend fun parseRules(text: String, preset: String) {
        val r = agents.rulebook(text, preset)
        set { it.copy(rules = r.config, ruleCard = r.card, ruleSource = r.source, unrecognisedRules = r.unrecognised, captainsApproved = emptySet()) }
    }

    fun usePreset(name: String) {
        val c = Presets.ALL[name] ?: return
        set { it.copy(rules = c, ruleCard = com.turfump.core.agents.RuleCard.lines(c), ruleSource = "preset", unrecognisedRules = emptyList(), captainsApproved = emptySet()) }
    }

    fun updateBox(box: com.turfump.core.scene.BoxGeometry) = set { it.copy(box = box.copy(mode = it.rules.mode)) }

    fun approve(team: String) {
        set { it.copy(captainsApproved = it.captainsApproved + team) }
        val s = _state.value
        if (s.rulesApproved && hub == null) startMatch()
    }

    private fun startMatch() {
        val s = _state.value
        val box = s.box.copy(mode = s.rules.mode)
        hub = HubCoordinator(s.rules, box, s.teamA, s.teamB)
        val sp = syncServer?.port ?: 0
        for ((id, role) in s.roles) {
            if (id != s.myDeviceId) server?.send(id, Msg.Welcome(role, s.rules, box, sp))
        }
        set { it.copy(box = box, screen = nextScreenFor(it.myRole)) }
    }

    private fun nextScreenFor(role: Role?): Screen = when (role) {
        Role.CAM1_STRIKER_SIDE, Role.CAM2_BOWLER_SIDE, Role.CAM3_BEHIND_STRIKER, Role.CAM4_CORNER -> Screen.CALIBRATE
        Role.DRS -> Screen.CALIBRATE
        else -> Screen.SCOREBOARD
    }

    private fun onHubMessage(deviceId: String, m: Msg) {
        val h = hub ?: return
        when (m) {
            is Msg.Balls -> if (m.observations.isNotEmpty()) { lastObservationAt = SystemClock.elapsedRealtime(); deliveryOpen = true }
            is Msg.HealthReport -> if (HealthMonitor.needsReplacement(m.health)) onPhoneLost(deviceId)
            is Msg.ReviewRequest -> { broadcast(h.requestReview(m.deliveryId)); return }
            is Msg.Calibration -> set { it.copy(calibrated = it.calibrated + m.role) }
            else -> Unit
        }
        broadcast(h.handle(m))
    }

    /** Sends hub output to every phone and applies it locally. */
    private fun broadcast(out: List<Msg>) {
        for (m in out) {
            server?.broadcast(m)
            onPeerMessage(m)
        }
    }

    private fun onPhoneLost(id: String) {
        val s = _state.value
        val role = s.roles[id] ?: return
        hub?.setOnline(role, false)
        val remaining = s.devices.filter { it.deviceId != id }
        val a = RoleAssigner.assign(remaining)
        set { it.copy(devices = remaining, roles = a.roles, message = "${role.label} left; roles re-planned",
            reducedModeNote = if (a.reducedMode) "Manual today: " + a.manualCalls.joinToString { c -> c.label } else null) }
        for ((dev, r) in a.roles) if (s.roles[dev] != r) server?.send(dev, Msg.AssignRole(dev, r))
    }

    /** Ends a delivery automatically once no phone has seen the ball for 1.5 s. */
    private fun startDeadBallWatch() = scope.launch {
        while (isActive) {
            delay(250)
            if (deliveryOpen && SystemClock.elapsedRealtime() - lastObservationAt > 1_500) {
                deliveryOpen = false
                ballDead()
            }
        }
    }

    fun ballDead() {
        val t = SystemClock.elapsedRealtimeNanos()
        if (_state.value.isHub) broadcast(hub?.handle(Msg.BallDeadSignal(t)) ?: emptyList())
        else peer?.send(Msg.BallDeadSignal(sync?.toHub(t) ?: t))
    }

    fun review(team: String) {
        val id = _state.value.lastVerdict?.deliveryId ?: return
        if (_state.value.isHub) broadcast(hub?.requestReview(id) ?: emptyList()) else peer?.send(Msg.ReviewRequest(id, team))
    }

    fun override(verdict: com.turfump.core.engine.Verdict, reason: String) {
        val id = _state.value.lastVerdict?.deliveryId ?: return
        val m = Msg.Override(id, verdict, reason)
        if (_state.value.isHub) broadcast(hub?.handle(m) ?: emptyList()) else peer?.send(m)
    }

    // ---------------------------------------------------------------- demo

    fun startDemo() {
        val box = _state.value.box
        val d = Demo(box)
        demo = d
        hub = HubCoordinator(_state.value.rules, box, _state.value.teamA, _state.value.teamB)
        broadcast(d.setupMessages().flatMap { hub!!.handle(it) })
        set { it.copy(isHub = true, screen = Screen.SCOREBOARD, message = "Demo: four virtual phones", calibrated = d.cameras.keys) }
    }

    fun demoDelivery(kind: Demo.Kind) {
        val d = demo ?: return
        val h = hub ?: return
        broadcast(d.delivery(kind).flatMap { h.handle(it) })
    }

    // ---------------------------------------------------------------- phone

    suspend fun join(uri: String): Boolean {
        val u = Uri.parse(uri)
        val host = u.getQueryParameter("host") ?: return false
        val port = u.getQueryParameter("port")?.toIntOrNull() ?: return false
        val syncPort = u.getQueryParameter("sync")?.toIntOrNull() ?: return false
        val code = u.getQueryParameter("code") ?: return false
        val p = PeerClient(scope, { onPeerMessage(it) }, { set { it.copy(message = "Lost the hub. Rejoin by scanning the QR.") } })
        runCatching { p.connect(host, port, code, info()) }.onFailure {
            set { s -> s.copy(message = "Could not reach the hub: ${it.message}") }
            return false
        }
        peer = p
        sync = SyncClient(scope, host, syncPort).also { it.start() }
        set { it.copy(screen = Screen.LOBBY, matchCode = code, isHub = false) }
        scope.launch { while (isActive) { delay(500); set { it.copy(syncUncertaintyUs = sync?.estimate?.uncertainty()?.div(1000)) } } }
        scope.launch {
            while (isActive) {
                delay(5_000)
                p.send(Msg.HealthReport(health.snapshot(sync?.estimate?.uncertainty())))
            }
        }
        return true
    }

    private fun onPeerMessage(m: Msg) {
        when (m) {
            is Msg.Welcome -> set { it.copy(myRole = m.role, rules = m.rules, box = m.box, screen = nextScreenFor(m.role)) }
            is Msg.AssignRole -> if (m.deviceId == _state.value.myDeviceId) set { it.copy(myRole = m.role, screen = nextScreenFor(m.role)) }
            is Msg.Score -> set { it.copy(score = m) }
            is Msg.VerdictMsg -> {
                set { it.copy(lastVerdict = m) }
                scope.launch {
                    val line = agents.commentary(m.verdict, m.deliveryId, Language.HINGLISH)
                    set { it.copy(commentary = line) }
                }
            }
            is Msg.ClipRequest -> if (_state.value.myRole == Role.DRS) analyseClip(m)
            else -> Unit
        }
    }

    /** Taps on the calibration screen: floor landmarks in order, in analysis-image pixels. */
    fun submitCalibration(points: List<FloorCorrespondence>): Boolean {
        val s = _state.value
        val role = s.myRole ?: return false
        val k = camera?.intrinsics ?: return false
        val result = runCatching { Calibration.solve(role.name.lowercase(), k, points) }.getOrNull() ?: return false
        myCamera = result.camera
        set { it.copy(calibrationErrorPx = result.rmsErrorPx) }
        if (result.rmsErrorPx > 6.0) {
            set { it.copy(message = "Calibration is off by %.1f px. Re-tap the points carefully.".format(result.rmsErrorPx)) }
            return false
        }
        send(Msg.Calibration(result.camera, role, result.rmsErrorPx))
        set { it.copy(screen = if (role == Role.DRS) Screen.DRS else Screen.CAMERA, calibrated = it.calibrated + role) }
        return true
    }

    /** Analysis-image size the calibration taps are measured in, once the camera is bound. */
    fun analysisSize(): Pair<Int, Int>? = camera?.intrinsics?.let { it.width to it.height }

    private fun send(m: Msg) {
        if (_state.value.isHub) onHubMessage(_state.value.myDeviceId, m) else peer?.send(m)
    }

    private fun toHub(local: Long): Long = if (_state.value.isHub) local else sync?.toHub(local) ?: local

    /** Starts the camera for calibration preview and, once calibrated, live detection. */
    fun startCamera(owner: LifecycleOwner, preview: PreviewView) {
        val role = _state.value.myRole ?: return
        val cam = camera ?: CameraController(context).also { camera = it }
        val det = detector ?: (TrackNetDetector.loadOrNull(context) ?: ColorMotionDetector()).also { detector = it }
        if (pose == null) pose = PoseEstimator.loadOrNull(context)
        set { it.copy(detectorName = if (det is TrackNetDetector) "TrackNet" else "Colour + motion") }
        val camId = role.name.lowercase()
        var count = 0
        var windowStart = SystemClock.elapsedRealtime()
        cam.bind(owner, preview) { frame ->
            if (myCamera == null) return@bind
            health.frameProcessed()
            det.detect(frame)?.let { d -> outbox += BallObservation(camId, toHub(frame.timestampNanos), d.u, d.v, d.confidence); count++ }
            if (role == Role.CAM1_STRIKER_SIDE) maybeBatterPose(frame)
            val now = SystemClock.elapsedRealtime()
            if (now - windowStart >= 1000) {
                val rate = count * 1000.0 / (now - windowStart)
                count = 0; windowStart = now
                set { it.copy(detectionsPerSecond = rate) }
            }
        }
        // Batch detections every 50 ms: a few hundred bytes per send.
        scope.launch {
            while (isActive) {
                delay(50)
                val batch = generateSequence { outbox.poll() }.toList()
                if (batch.isNotEmpty()) send(Msg.Balls(batch))
            }
        }
        if (audio == null) audio = AudioSpikeListener { t, strength -> send(Msg.AudioSpike(toHub(t), strength, role)) }.also { it.start() }
    }

    private var lastPoseAt = 0L

    private fun maybeBatterPose(frame: com.turfump.app.camera.YuvFrame) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPoseAt < 1_000) return
        lastPoseAt = now
        val p = pose ?: return
        val cam = myCamera ?: return
        val k = p.estimate(frame)
        PoseGeometry.batterPose(cam, k, _state.value.box.strikerCreaseX * 0.5)?.let { send(Msg.Batter(it, toHub(frame.timestampNanos))) }
    }

    fun startDrs(): Boolean {
        val r = HighSpeedRecorder(context)
        if (!r.configure()) {
            set { it.copy(message = "This phone has no 120/240 fps mode. It can be a normal camera instead.") }
            return false
        }
        r.start()
        drs = r
        return true
    }

    private fun analyseClip(req: Msg.ClipRequest) = scope.launch(Dispatchers.IO) {
        val r = drs ?: return@launch
        val offset = (sync?.estimate?.offset() ?: 0)
        val from = req.fromNanos - offset
        val to = req.toNanos - offset
        val segs = r.segmentsFor(from, to)
        val obs = ClipAnalyzer(ColorMotionDetector(), "drs").analyze(segs, from, to) { toHub(it) }
        send(Msg.ClipTrack(req.deliveryId, obs))
    }

    fun clearMessage() = set { it.copy(message = null) }

    fun stop() {
        camera?.shutdown(); audio?.stop(); drs?.stop()
        peer?.close(); sync?.close(); server?.close(); syncServer?.close()
        detector?.close(); pose?.close()
    }

    @Suppress("DEPRECATION")
    private fun localIp(): String {
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
        val ip = wifi?.connectionInfo?.ipAddress ?: 0
        if (ip != 0) return "%d.%d.%d.%d".format(ip and 0xff, ip shr 8 and 0xff, ip shr 16 and 0xff, ip shr 24 and 0xff)
        // Hotspot host: fall back to the first site-local address.
        return java.net.NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .firstOrNull { !it.isLoopbackAddress && it is java.net.Inet4Address && it.isSiteLocalAddress }?.hostAddress ?: "192.168.43.1"
    }
}
