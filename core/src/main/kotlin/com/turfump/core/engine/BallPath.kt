package com.turfump.core.engine

import com.turfump.core.delivery.DeliveryEvent
import com.turfump.core.geom.Vec3
import com.turfump.core.scene.BoxGeometry
import com.turfump.core.track.FlightSegment
import com.turfump.core.track.TrackQuality

/**
 * The delivery's path from release until it reaches the batter: bounces on the way,
 * and where the last flight segment crosses the popping crease and the stumps plane.
 */
class BallPath(record: DeliveryRecord, private val box: BoxGeometry) {
    val release = record.first<DeliveryEvent.Release>()

    /** First thing that ends the approach: bat, pad, reaching the striker, or a net. */
    val arrivalT: Long? = record.events.firstOrNull {
        it is DeliveryEvent.BatContact || it is DeliveryEvent.PadImpact ||
            it is DeliveryEvent.ReachedStriker || it is DeliveryEvent.PanelHit
    }?.tNanos

    val bouncesBefore: List<DeliveryEvent.Bounce> =
        record.all<DeliveryEvent.Bounce>().filter { arrivalT == null || it.tNanos < arrivalT }

    private val lastSegment: FlightSegment? = run {
        val start = bouncesBefore.lastOrNull()?.tNanos ?: release?.tNanos ?: return@run null
        val end = arrivalT ?: Long.MAX_VALUE
        FlightSegment.fit(record.track.filter { it.tNanos > start && it.tNanos <= end })
    }

    private val extend = 400_000_000L

    /** Ball position as it crossed (or would have crossed) the striker's popping crease. */
    val atCrease: Vec3? = lastSegment?.timeAtX(box.strikerCreaseX, extend)?.let { lastSegment.positionAt(it) }

    /** Ball position at the stumps plane, projected through the batter if needed. */
    val atStumps: Vec3? = lastSegment?.timeAtX(0.0, extend)?.let { lastSegment.positionAt(it) }
    val atStumpsT: Long? = lastSegment?.timeAtX(0.0, extend)

    /** True if the first floor contact came after the ball passed the popping crease (a full toss). */
    val fullToss: Boolean
        get() {
            val crossT = lastSegment?.timeAtX(box.strikerCreaseX, extend) ?: return false
            return bouncesBefore.none { it.tNanos < crossT }
        }

    /** Track quality over the last 100 ms of the approach (the batter often hides the ball after). */
    val quality: TrackQuality = arrivalT?.let { TrackQuality.around(record.track, it - 50_000_000) }
        ?: TrackQuality.around(record.track, record.track.lastOrNull()?.tNanos ?: 0)
}
