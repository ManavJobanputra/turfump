package com.turfump.app.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UdpClockSyncTest {
    @Test
    fun `recovers a 3 second offset over loopback to within a millisecond`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val offset = 3_000_000_000L
        val hub = SyncServer(scope, clock = { System.nanoTime() + offset }).also { it.start() }
        val phone = SyncClient(scope, "127.0.0.1", hub.port, clock = { System.nanoTime() })
        repeat(30) { phone.pingOnce()?.let { phone.estimate.add(it) } }
        val err = kotlin.math.abs(phone.estimate.offset()!! - offset)
        assertTrue(err < 1_000_000, "error ${err / 1000} µs")
        phone.close(); hub.close()
    }
}
