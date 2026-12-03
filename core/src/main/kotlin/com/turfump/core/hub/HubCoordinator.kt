package com.turfump.core.hub

import com.turfump.core.delivery.DeliveryEvent
import com.turfump.core.engine.BatterPose
import com.turfump.core.engine.Coverage
import com.turfump.core.engine.DecisionEngine
import com.turfump.core.engine.DeliveryRecord
import com.turfump.core.engine.Verdict
import com.turfump.core.geom.CameraModel
import com.turfump.core.net.Msg
import com.turfump.core.roles.Role
import com.turfump.core.rules.RuleConfig
import com.turfump.core.scene.BoxGeometry
import com.turfump.core.score.Match
import com.turfump.core.track.BallObservation
import com.turfump.core.track.EventDetector
import com.turfump.core.track.TrackEvent
import com.turfump.core.track.TrackFusion
import com.turfump.core.track.TrackPoint

/**
 * Runs on the hub phone. Collects events from every camera for the current delivery; when the
 * ball is dead it fuses the track, finds impacts, asks the engine for a verdict, scores it and
 * returns the messages to broadcast. Reviews re-run the engine with the DRS phone's track added.
 */
class HubCoordinator(
    val rules: RuleConfig,
    val box: BoxGeometry,
    teamA: String,
    teamB: String,
) {
    val match = Match(rules, teamA, teamB)
    private val engine = DecisionEngine(rules, box)
    private val cameras = HashMap<Role, CameraModel>()
    private val online = HashSet<Role>()

    private val observations = ArrayList<BallObservation>()
    private val external = ArrayList<DeliveryEvent>()
    private val audio = ArrayList<Long>()
    private var batter: BatterPose? = null

    /** Delivery id → (innings, ball index, record) for reviews. */
    private val history = HashMap<Int, Triple<Int, Int, DeliveryRecord>>()
    private var nextId = 1

    fun setOnline(role: Role, isOnline: Boolean) {
        if (isOnline) online += role else online -= role
    }

    fun coverage(): Coverage = Coverage(online.filter { it == Role.DRS || it in cameras }.toSet())

    /** Handles one incoming message; returns messages to broadcast to every phone. */
    fun handle(msg: Msg): List<Msg> = when (msg) {
        is Msg.Calibration -> {
            cameras[msg.role] = msg.camera
            online += msg.role
            listOf(score("READY"))
        }
        is Msg.Balls -> { observations += msg.observations; emptyList() }
        is Msg.Event -> { external += msg.event; emptyList() }
        is Msg.AudioSpike -> { audio += msg.tNanos; emptyList() }
        is Msg.Batter -> { batter = msg.pose; emptyList() }
        is Msg.BallDeadSignal -> finishDelivery()
        is Msg.ClipTrack -> review(msg.deliveryId, msg.observations, fromDrs = true)
        is Msg.Override -> override(msg.deliveryId, msg.verdict, msg.reason)
        else -> emptyList()
    }

    private val cameraModels: Map<String, CameraModel> get() = cameras.values.associateBy { it.id }

    /** Turns raw observations and external events into one delivery record. */
    fun buildRecord(obs: List<BallObservation>, extra: List<DeliveryEvent>, spikes: List<Long>, runsCompleted: Int = 0): DeliveryRecord {
        val track: List<TrackPoint> = TrackFusion(cameraModels).fuse(obs)
        val impacts = EventDetector(box).detect(track, spikes)
        val events = ArrayList<DeliveryEvent>()
        val release = extra.filterIsInstance<DeliveryEvent.Release>().firstOrNull()
            ?: track.firstOrNull()?.let { DeliveryEvent.Release(it.tNanos, it.pos) }
        release?.let { events += it }
        var contact = false
        // Bat and pad contacts happen before the ball passes the stumps; later direction changes are
        // the keeper, a fielder or tracking noise behind the batter.
        val passedStumpsT = track.firstOrNull { it.pos.x <= 0.0 }?.tNanos ?: Long.MAX_VALUE
        for (e in impacts) {
            events += when (e) {
                is TrackEvent.Bounce -> DeliveryEvent.Bounce(e.tNanos, e.pos)
                is TrackEvent.PanelHit -> DeliveryEvent.PanelHit(e.tNanos, e.pos, e.panel)
                is TrackEvent.BoundaryCrossed -> DeliveryEvent.BoundaryCrossed(e.tNanos, e.pos)
                is TrackEvent.Deflection -> {
                    val nearBatter = e.pos.x < box.strikerCreaseX + 1.5 && e.pos.x > -0.3 && e.tNanos - 30_000_000 <= passedStumpsT && !contact
                    if (nearBatter) contact = true
                    when {
                        !nearBatter -> continue
                        e.audioConfirmed || e.speedRatio > 0.6 || e.pos.z > 0.9 -> DeliveryEvent.BatContact(e.tNanos, e.pos, e.audioConfirmed)
                        else -> DeliveryEvent.PadImpact(e.tNanos, e.pos)
                    }
                }
            }
        }
        if (!contact) track.firstOrNull { it.pos.x <= 0.0 }?.let { events += DeliveryEvent.ReachedStriker(it.tNanos, it.pos) }
        events += extra.filter { it !is DeliveryEvent.Release }
        return DeliveryRecord(events.sortedBy { it.tNanos }, track, batter, runsCompleted)
    }

    private fun runsFrom(extra: List<DeliveryEvent>): Int {
        // Each completed run grounds both batters, one at each end, after the run attempt began.
        val attempt = extra.filterIsInstance<DeliveryEvent.RunAttempt>().firstOrNull() ?: return 0
        val groundings = extra.filterIsInstance<DeliveryEvent.BatterGrounded>().count { it.tNanos > attempt.tNanos }
        return (groundings + 1) / 2
    }

    private fun finishDelivery(): List<Msg> {
        if (match.result() != com.turfump.core.score.ResultKind.IN_PROGRESS) return listOf(score("MATCH OVER"))
        // A stray "ball dead" with nothing tracked must not add a ball to the over.
        if (observations.isEmpty() && external.isEmpty()) return listOf(score("NO DELIVERY SEEN"))
        val record = buildRecord(observations.toList(), external.toList(), audio.toList(), runsFrom(external))
        val verdict = engine.decide(record, coverage(), match.freeHitNext())
        val innings = match.innings
        val index = match.record(verdict)
        val id = nextId++
        history[id] = Triple(innings, index, record)
        observations.clear(); external.clear(); audio.clear()
        val out = mutableListOf<Msg>(Msg.VerdictMsg(id, verdict, com.turfump.core.agents.ReviewExplainer.explain(verdict)))
        out += score(verdict.banner(), verdict)
        // A close call goes to the DRS phone automatically; without one it stays "check pending"
        // until a captain reviews or a human overrides.
        if (verdict.needsReview && Role.DRS in online) out += clipOrRecheck(id, record)
        return out
    }

    /** Captain's review: ask the DRS phone for its high-speed track. */
    fun requestReview(deliveryId: Int): List<Msg> {
        val (_, _, record) = history[deliveryId] ?: return emptyList()
        if (!match.useReview()) return listOf(score("NO REVIEWS LEFT"))
        return clipOrRecheck(deliveryId, record)
    }

    /**
     * Asks the DRS phone for its high-speed track. With no DRS phone online the review is
     * re-checked straight away from the main cameras, so it never waits on a phone that isn't there.
     */
    private fun clipOrRecheck(id: Int, record: DeliveryRecord): List<Msg> {
        if (Role.DRS !in online) return review(id, emptyList(), fromDrs = false)
        val t0 = record.track.firstOrNull()?.tNanos ?: 0
        val t1 = record.track.lastOrNull()?.tNanos ?: 0
        return listOf(Msg.ClipRequest(id, t0 - 500_000_000, t1 + 500_000_000), score("CHECKING REVIEW"))
    }

    private fun review(id: Int, clip: List<BallObservation>, fromDrs: Boolean): List<Msg> {
        val (innings, index, old) = history[id] ?: return emptyList()
        val externals = old.events.filter {
            it !is DeliveryEvent.Bounce && it !is DeliveryEvent.PanelHit && it !is DeliveryEvent.BatContact &&
                it !is DeliveryEvent.PadImpact && it !is DeliveryEvent.ReachedStriker && it !is DeliveryEvent.BoundaryCrossed
        }
        // Raw detections are not kept after a delivery, so the stored 3D track is re-projected into each
        // calibrated camera and fused together with the DRS phone's high-speed detections.
        val reprojected = old.track.flatMap { tp -> cameras.values.mapNotNull { cam -> cam.project(tp.pos)?.let { BallObservation(cam.id, tp.tNanos, it.x, it.y, 0.8) } } }
        val record = buildRecord(reprojected + clip, externals, emptyList(), old.runsCompleted).copy(batter = old.batter)
        val verdict = engine.decide(record, coverage())
        match.override(innings, index, verdict.copy(needsReview = false), if (fromDrs) "DRS review" else "Review (main cameras)")
        history[id] = Triple(innings, index, record)
        val source = if (fromDrs) "Review (DRS): " else "Review (main cameras): "
        return listOf(Msg.VerdictMsg(id, verdict, source + com.turfump.core.agents.ReviewExplainer.explain(verdict)), score("REVIEW: " + verdict.copy(needsReview = false).banner()))
    }

    private fun override(id: Int, verdict: Verdict, reason: String): List<Msg> {
        val (innings, index, _) = history[id] ?: return emptyList()
        match.override(innings, index, verdict, reason)
        return listOf(score("OVERRIDE: " + verdict.banner()))
    }

    fun score(banner: String, last: Verdict? = null): Msg.Score {
        val i = match.innings
        return Msg.Score(
            current = match.summary(i),
            target = if (i == 1) match.target() else null,
            requiredRate = match.requiredRate(),
            banner = banner,
            manualCalls = (last?.manualCalls ?: coverage().manualCalls()).map { it.label },
        )
    }
}
