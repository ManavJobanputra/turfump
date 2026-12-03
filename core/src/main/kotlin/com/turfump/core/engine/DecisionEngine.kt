package com.turfump.core.engine

import com.turfump.core.delivery.BrokenBy
import com.turfump.core.delivery.DeliveryEvent
import com.turfump.core.delivery.End
import com.turfump.core.rules.Bowling
import com.turfump.core.rules.HeightRef
import com.turfump.core.rules.Mode
import com.turfump.core.rules.NetCatch
import com.turfump.core.rules.Panel
import com.turfump.core.rules.RoofOutcome
import com.turfump.core.rules.RuleConfig
import com.turfump.core.rules.UnderarmLine
import com.turfump.core.rules.ZoneResult
import com.turfump.core.scene.BoxGeometry
import kotlin.math.abs

/**
 * Deterministic umpire: same delivery + same rules = same verdict, every time.
 * It never guesses: a call without its cameras is marked manual, and a close call goes to review.
 */
class DecisionEngine(
    private val rules: RuleConfig,
    private val box: BoxGeometry,
    private val confidence: ConfidenceModel = ConfidenceModel(),
) {
    fun decide(record: DeliveryRecord, coverage: Coverage = Coverage.FULL, freeHit: Boolean = false): Verdict {
        val path = BallPath(record, box)
        val q = path.quality.score
        val decisions = ArrayList<Decision>()
        val manual = coverage.manualCalls().toMutableList()

        fun judge(type: CallType, block: () -> Decision?): Decision? {
            if (!coverage.supports(type)) return null
            return block()?.also { decisions += it }
        }

        // ---- Dead ball: roof, or a zone that kills the ball ----
        val bat = record.first<DeliveryEvent.BatContact>()
        val hits = record.all<DeliveryEvent.PanelHit>()
        val roofHit = hits.firstOrNull { it.panel == Panel.ROOF }
        var dead = false
        judge(CallType.DEAD_BALL) {
            val roofDead = roofHit != null && (rules.catches.offRoof == RoofOutcome.DEAD_BALL || rules.zoneFor(Panel.ROOF)?.result == ZoneResult.DEAD_BALL)
            if (roofDead) {
                dead = true
                Decision(CallType.DEAD_BALL, true, 0.5 + 0.5 * q, evidence = listOf("ball touched the roof net"))
            } else null
        }

        // ---- No-balls ----
        val release = path.release
        if (rules.bowling == Bowling.UNDERARM_COMPULSORY) judge(CallType.NO_BALL_ACTION) {
            val above = release?.wristAboveShoulder ?: return@judge null
            Decision(CallType.NO_BALL_ACTION, above, release.actionConfidence,
                evidence = listOf(if (above) "wrist above shoulder at release: not underarm" else "underarm release"))
        }
        val line = box.underarmLineM
        if (line != null) when (rules.noBall.underarmLine) {
            UnderarmLine.MUST_BOUNCE_AFTER -> judge(CallType.NO_BALL_UNDERARM_LINE) {
                val first = path.bouncesBefore.firstOrNull() ?: return@judge null
                // Bounce must land between the line and the batter (x < line).
                val margin = first.pos.x - line
                Decision(CallType.NO_BALL_UNDERARM_LINE, margin > 0, confidence.score(margin, confidence.lineSigmaM, q), margin,
                    listOf("first bounce %.2f m from the stumps, line at %.2f m".format(first.pos.x, line)))
            }
            UnderarmLine.MUST_REACH -> judge(CallType.NO_BALL_UNDERARM_LINE) {
                val minX = record.track.filter { path.arrivalT == null || it.tNanos <= path.arrivalT }.minOfOrNull { it.pos.x } ?: return@judge null
                val margin = minX - line
                Decision(CallType.NO_BALL_UNDERARM_LINE, margin > 0, confidence.score(margin, confidence.lineSigmaM, q), margin,
                    listOf("ball stopped %.2f m from the stumps, line at %.2f m".format(minX, line)))
            }
            UnderarmLine.NONE -> Unit
        }
        rules.noBall.maxBounces?.let { max ->
            judge(CallType.NO_BALL_BOUNCES) {
                val n = path.bouncesBefore.size
                Decision(CallType.NO_BALL_BOUNCES, n > max, 0.5 + 0.5 * q, (n - max).toDouble(), listOf("$n bounce(s) before the batter, $max allowed"))
            }
        }
        judge(CallType.NO_BALL_HEIGHT) {
            val batter = record.batter ?: return@judge null
            val crease = path.atCrease ?: return@judge null
            if (!path.fullToss) return@judge null
            val limit = when (rules.noBall.fullTossAbove) {
                HeightRef.WAIST -> batter.waistZ
                HeightRef.SHOULDER -> batter.shoulderZ
                HeightRef.HEAD -> batter.headZ
            }
            val margin = crease.z - limit
            Decision(CallType.NO_BALL_HEIGHT, margin > 0, confidence.score(margin, confidence.heightSigmaM, q) * batter.confidence, margin,
                listOf("full toss at %.2f m, %s at %.2f m".format(crease.z, rules.noBall.fullTossAbove.name.lowercase(), limit)))
        }
        val noBall = decisions.any { it.given && it.type.name.startsWith("NO_BALL") }

        // ---- Wide (only if the batter didn't play it and it wasn't a no-ball) ----
        judge(CallType.WIDE) {
            if (noBall || bat != null || record.first<DeliveryEvent.PadImpact>() != null) return@judge null
            val p = path.atStumps ?: return@judge null
            val half = if (rules.wide.lines == "distance") rules.wide.distanceM ?: box.wideHalfWidthM else box.wideHalfWidthM
            // The line moves with a batter who shuffles across towards the ball.
            val shift = record.batter?.centerY ?: 0.0
            val sideMargin = abs(p.y) - box.ballRadiusM - (half + if (p.y * shift > 0) abs(shift) else 0.0)
            val headMargin = record.batter?.takeIf { rules.wide.aboveHead }?.let { p.z - it.headZ } ?: Double.NEGATIVE_INFINITY
            val margin = maxOf(sideMargin, headMargin)
            val why = if (headMargin > sideMargin) "ball %.2f m above head height".format(headMargin) else "ball %.2f m outside the wide line".format(sideMargin)
            Decision(CallType.WIDE, margin > 0, confidence.score(margin, confidence.wideSigmaM, q), margin, listOf(why))
        }
        val wide = decisions.any { it.type == CallType.WIDE && it.given }

        // ---- Dismissals ----
        var wicket: Wicket? = null
        val canBeOutNormally = !noBall && !wide && !freeHit && !dead

        if (canBeOutNormally) judge(CallType.BOWLED) {
            val broken = record.all<DeliveryEvent.StumpsBroken>().firstOrNull { it.end == End.STRIKER && it.by == BrokenBy.BALL } ?: return@judge null
            val p = path.atStumps
            val inside = p?.let { minOf(box.stumpHalfWidthM + box.ballRadiusM - abs(it.y), box.stumpHeightM + box.ballRadiusM - it.z) }
            val conf = if (inside == null) 0.6 * (0.5 + 0.5 * q) else confidence.score(inside + 0.05, confidence.stumpsSigmaM, q)
            Decision(CallType.BOWLED, true, conf, inside, listOf("stumps broken by the delivery" + if (inside != null) " (ball path inside stumps by %.2f m)".format(inside) else ""))
        }?.also { if (it.given) wicket = Wicket(WicketKind.BOWLED) }

        val catch = record.first<DeliveryEvent.Catch>()
        if (canBeOutNormally && bat != null && catch != null && catch.tNanos > bat.tNanos) {
            val between = record.events.filter { it.tNanos > bat.tNanos && it.tNanos < catch.tNanos }
            val floor = between.count { it is DeliveryEvent.Bounce }
            val nets = between.filterIsInstance<DeliveryEvent.PanelHit>()
            val conf = catch.confidence * (0.5 + 0.5 * q)
            when {
                floor == 0 && nets.isEmpty() -> judge(CallType.CAUGHT) {
                    Decision(CallType.CAUGHT, true, conf, evidence = listOf("clean catch, no floor or net contact"))
                }
                floor == 0 && nets.all { it.panel == Panel.SIDE_NET } -> judge(CallType.CAUGHT) {
                    val out = rules.catches.offSideNet == NetCatch.OUT
                    Decision(CallType.CAUGHT, out, conf, evidence = listOf("ball touched the side net before the catch: " + if (out) "out by house rule" else "not out by house rule"))
                }
                floor == 1 && nets.isEmpty() && rules.catches.oneTipOneHand -> judge(CallType.ONE_TIP_ONE_HAND) {
                    val out = catch.hands == 1 && !catch.juggled
                    val why = when {
                        catch.hands != 1 -> "one tip but caught with ${catch.hands} hands"
                        catch.juggled -> "one tip but the catch was juggled"
                        else -> "one bounce, clean one-handed catch"
                    }
                    Decision(CallType.ONE_TIP_ONE_HAND, out, conf, evidence = listOf(why))
                }
                else -> judge(CallType.CAUGHT) {
                    val first = between.first { it is DeliveryEvent.Bounce || it is DeliveryEvent.PanelHit }
                    val what = if (first is DeliveryEvent.PanelHit) first.panel.name.lowercase().replace('_', ' ') else "floor"
                    Decision(CallType.CAUGHT, false, conf, evidence = listOf("not out: ball touched the $what before the catch"))
                }
            }
            decisions.lastOrNull()?.takeIf { it.given && (it.type == CallType.CAUGHT || it.type == CallType.ONE_TIP_ONE_HAND) }?.let {
                wicket = Wicket(if (it.type == CallType.CAUGHT) WicketKind.CAUGHT else WicketKind.ONE_TIP_ONE_HAND)
            }
        }

        if (wicket == null && canBeOutNormally && rules.lbw && rules.mode == Mode.OPEN) judge(CallType.LBW) {
            lbw(record, path, q)
        }?.also { if (it.given) wicket = Wicket(WicketKind.LBW) }

        // Run outs and stumpings: allowed off no-balls (run out) and wides (both).
        if (wicket == null && !dead) for (broken in record.all<DeliveryEvent.StumpsBroken>().filter { it.by != BrokenBy.BALL }) {
            val d = runOutOrStumped(record, broken, noBall, freeHit) ?: continue
            if (!coverage.supports(d.type)) continue
            decisions += d
            if (d.given) {
                wicket = Wicket(if (d.type == CallType.STUMPED) WicketKind.STUMPED else WicketKind.RUN_OUT, broken.end)
                break
            }
        }

        // ---- Runs ----
        var batRuns = 0
        var byes = 0
        if (!dead) {
            val zoneHit = bat?.let { b -> hits.firstOrNull { it.tNanos > b.tNanos } }
            val zone = zoneHit?.let { rules.zoneFor(it.panel) }
            val boundary = if (bat != null && rules.mode == Mode.OPEN) record.first<DeliveryEvent.BoundaryCrossed>() else null
            val zoneRuns: Int? = when {
                zone?.result == ZoneResult.OUT && wicket == null && canBeOutNormally -> { wicket = Wicket(WicketKind.ZONE_OUT); 0 }
                zone?.result == ZoneResult.DEAD_BALL -> { dead = true; 0 }
                zone?.runs != null -> zone.runs
                boundary != null -> {
                    val bounced = record.all<DeliveryEvent.Bounce>().any { it.tNanos > bat!!.tNanos && it.tNanos < boundary.tNanos }
                    rules.zoneFor(if (bounced) Panel.BOUNDARY_GROUND else Panel.BOUNDARY_FULL)?.runs
                }
                else -> null
            }
            if (wicket?.kind == WicketKind.CAUGHT || wicket?.kind == WicketKind.ONE_TIP_ONE_HAND) {
                batRuns = 0
            } else if (bat != null) {
                batRuns = zoneRuns ?: record.runsCompleted
            } else {
                byes = record.runsCompleted
            }
            judge(CallType.RUNS) {
                Decision(CallType.RUNS, batRuns + byes > 0, 0.5 + 0.5 * q, evidence = listOfNotNull(
                    zoneHit?.let { "first contact after the bat: ${it.panel.name.lowercase().replace('_', ' ')}" },
                    "runs completed: ${record.runsCompleted}",
                ))
            }
        }

        if (dead) {
            batRuns = 0
            byes = 0
            wicket = null
        }
        val extras = Extras(
            wides = if (wide && !dead) rules.wide.runs + byes else 0,
            noBalls = if (noBall && !dead && !wide) rules.noBall.runs else 0,
            byes = if (!wide) byes else 0,
        )
        val legal = !dead && !(wide && rules.wide.rebowl) && !(noBall && rules.noBall.rebowl)
        val needsReview = decisions.any { !it.manual && !confidence.accepts(it.confidence) && (it.given || it.confidence < 0.5) && it.type != CallType.RUNS }
        return Verdict(
            decisions = decisions,
            batRuns = if (wide) 0 else batRuns,
            extras = extras,
            wicket = wicket,
            legal = legal,
            deadBall = dead,
            needsReview = needsReview,
            manualCalls = manual,
            freeHitNext = noBall && rules.noBall.freeHit,
        )
    }

    private fun runOutOrStumped(record: DeliveryRecord, broken: DeliveryEvent.StumpsBroken, noBall: Boolean, freeHit: Boolean): Decision? {
        val atEnd = record.events.filter {
            it.tNanos <= broken.tNanos &&
                ((it is DeliveryEvent.BatterGrounded && it.end == broken.end) || (it is DeliveryEvent.BatterUngrounded && it.end == broken.end))
        }
        val last = atEnd.lastOrNull() ?: return null
        val attempt = record.first<DeliveryEvent.RunAttempt>()
        val stumping = broken.end == End.STRIKER && broken.by == BrokenBy.KEEPER && attempt == null
        val type = when {
            stumping -> CallType.STUMPED
            broken.end == End.STRIKER -> CallType.RUN_OUT_STRIKER_END
            else -> CallType.RUN_OUT_BOWLER_END
        }
        if (stumping && (noBall || freeHit)) return Decision(type, false, 1.0, evidence = listOf("cannot be stumped off a no-ball or free hit"))
        val out = last is DeliveryEvent.BatterUngrounded
        // Margin in ms: positive = batter safe by that long.
        val grounded = atEnd.lastOrNull { it is DeliveryEvent.BatterGrounded }
        val marginMs = if (out) -((broken.tNanos - last.tNanos) / 1e6) else (broken.tNanos - (grounded?.tNanos ?: broken.tNanos)) / 1e6
        val conf = confidence.score(marginMs, confidence.runOutSigmaMs, 1.0)
        val why = if (out) "batter out of the crease %.0f ms when the stumps were broken".format(-marginMs)
        else "batter grounded %.0f ms before the stumps were broken".format(marginMs)
        return Decision(type, out, conf, marginMs, listOf(why))
    }

    private fun lbw(record: DeliveryRecord, path: BallPath, q: Double): Decision? {
        val pad = record.first<DeliveryEvent.PadImpact>() ?: return null
        val bat = record.first<DeliveryEvent.BatContact>()
        if (bat != null && bat.tNanos < pad.tNanos) return Decision(CallType.LBW, false, 0.9, evidence = listOf("bat first"))
        val batter = record.batter ?: return null
        val legSign = if (batter.handedness == Handedness.RIGHT) 1.0 else -1.0
        val limit = box.stumpHalfWidthM + box.ballRadiusM
        path.bouncesBefore.lastOrNull()?.let {
            if (it.pos.y * legSign > limit) return Decision(CallType.LBW, false, 0.5 + 0.5 * q, evidence = listOf("pitched outside leg"))
        }
        val inLine = abs(pad.pos.y) <= limit
        val p = path.atStumps ?: return Decision(CallType.LBW, false, 0.3, evidence = listOf("not enough track to project"))
        val hitting = minOf(limit - abs(p.y), box.stumpHeightM + box.ballRadiusM - p.z)
        val out = inLine && hitting > 0
        return Decision(CallType.LBW, out, confidence.score(hitting, confidence.stumpsSigmaM, q), hitting,
            listOf(if (!inLine) "impact outside the line of the stumps" else if (hitting > 0) "projected to hit the stumps" else "projected to miss the stumps"))
    }
}
