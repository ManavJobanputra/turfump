package com.turfump.core.sync

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class ClockSyncTest {
    /** Simulates exchanges with a hub whose clock is ahead by [trueOffset] and noisy one-way delays. */
    private fun exchange(local: Long, trueOffset: Long, up: Long, down: Long, hold: Long = 50_000): SyncSample {
        val t1 = local + up + trueOffset
        val t2 = t1 + hold
        val t3 = local + up + hold + down
        return SyncSample(local, t1, t2, t3)
    }

    @Test
    fun `symmetric exchange gives exact offset`() {
        val s = exchange(1_000_000, 123_456_789, 2_000_000, 2_000_000)
        assertEquals(123_456_789, s.offset)
        assertEquals(4_000_000, s.roundTrip)
    }

    @Test
    fun `min-RTT filtering beats Wi-Fi jitter to sub-millisecond`() {
        val sync = ClockSync()
        val rnd = Random(9)
        val trueOffset = 5_000_000_000L
        assertNull(sync.offset())
        assertFalse(sync.isLocked())
        repeat(200) { i ->
            // Base 1.5 ms each way plus heavy one-sided queuing spikes.
            val up = 1_500_000L + if (rnd.nextDouble() < 0.6) rnd.nextLong(0, 40_000_000) else rnd.nextLong(0, 200_000)
            val down = 1_500_000L + if (rnd.nextDouble() < 0.6) rnd.nextLong(0, 40_000_000) else rnd.nextLong(0, 200_000)
            sync.add(exchange(i * 50_000_000L, trueOffset, up, down))
        }
        val err = kotlin.math.abs(sync.offset()!! - trueOffset)
        assertTrue(err < 250_000, "error ${err / 1000} µs")
        assertTrue(sync.isLocked(maxUncertaintyNanos = 2_000_000))
        assertTrue(kotlin.math.abs(sync.toHub(1_000) - (1_000 + trueOffset)) < 250_000)
    }

    @Test
    fun `drift is measured in ppm`() {
        val sync = ClockSync(keepBest = 20)
        repeat(20) { i ->
            val local = i * 1_000_000_000L
            val offset = 1_000_000L + local / 1_000_000 * 50 // 50 ppm
            sync.add(exchange(local, offset, 1_000_000, 1_000_000))
        }
        assertEquals(50.0, sync.driftPpm()!!, 1.0)
    }
}
