package com.turfump.core.sync

/**
 * One request/response exchange with the hub, all in nanoseconds:
 * t0 client send, t1 hub receive, t2 hub send, t3 client receive.
 */
data class SyncSample(val t0: Long, val t1: Long, val t2: Long, val t3: Long) {
    /** Hub clock minus local clock, assuming symmetric network delay. */
    val offset: Long get() = ((t1 - t0) + (t2 - t3)) / 2
    val roundTrip: Long get() = (t3 - t0) - (t2 - t1)
}

/**
 * NTP-style offset estimator in the spirit of libsoftwaresync: keep the exchanges with the
 * smallest round trip (least queuing on the Wi-Fi), take their median offset, and track drift
 * with a least-squares line so the offset can be extrapolated between re-syncs.
 */
class ClockSync(private val keepBest: Int = 10, private val window: Int = 200) {
    private val samples = ArrayDeque<SyncSample>()

    fun add(s: SyncSample) {
        if (s.roundTrip < 0) return
        samples.addLast(s)
        while (samples.size > window) samples.removeFirst()
    }

    val sampleCount get() = samples.size

    private fun best(): List<SyncSample> = samples.sortedBy { it.roundTrip }.take(keepBest)

    /** Current offset (hub − local) in ns, or null before any sample. */
    fun offset(): Long? {
        val b = best().map { it.offset }.sorted()
        if (b.isEmpty()) return null
        return b[b.size / 2]
    }

    /** Half the best round trip: an upper bound on the sync error, in ns. */
    fun uncertainty(): Long? = best().firstOrNull()?.roundTrip?.div(2)

    /** Clock drift in parts per million, from a line fit of offset against local time. */
    fun driftPpm(): Double? {
        val b = best()
        if (b.size < 3) return null
        val xs = b.map { (it.t0 + it.t3) / 2.0 }
        val ys = b.map { it.offset.toDouble() }
        val mx = xs.average()
        val my = ys.average()
        val sxx = xs.sumOf { (it - mx) * (it - mx) }
        if (sxx == 0.0) return null
        val sxy = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) }
        return sxy / sxx * 1e6
    }

    /** Converts a local timestamp to hub time. */
    fun toHub(localNanos: Long): Long = localNanos + (offset() ?: 0)

    /** True once the estimate is good enough for 3D fusion (default under 1 ms). */
    fun isLocked(maxUncertaintyNanos: Long = 1_000_000): Boolean =
        samples.size >= keepBest && (uncertainty() ?: Long.MAX_VALUE) <= maxUncertaintyNanos
}
