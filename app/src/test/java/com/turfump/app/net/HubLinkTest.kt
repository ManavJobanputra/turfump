package com.turfump.app.net

import com.turfump.core.net.DeviceInfo
import com.turfump.core.net.Msg
import com.turfump.core.track.BallObservation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HubLinkTest {
    @Test
    fun `phone joins with the match code and messages flow both ways`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val joined = CompletableDeferred<String>()
        val got = CompletableDeferred<Msg>()
        val back = CompletableDeferred<Msg>()
        val hub = HubServer(scope, "TURF42", { joined.complete(it.deviceId) }, {}, { _, m -> got.complete(m) })
        hub.start()
        val peer = PeerClient(scope, { back.complete(it) }, {})
        peer.connect("127.0.0.1", hub.port, "TURF42", DeviceInfo("cam1-phone", "test", 60.0, 60))
        withTimeout(5_000) { assertEquals("cam1-phone", joined.await()) }
        val balls = Msg.Balls(listOf(BallObservation("cam1", 1, 2.0, 3.0)))
        peer.send(balls)
        withTimeout(5_000) { assertEquals(balls, got.await()) }
        hub.broadcast(Msg.BallDeadSignal(9))
        withTimeout(5_000) { assertEquals(Msg.BallDeadSignal(9), back.await()) }
        peer.close(); hub.close()
    }

    @Test
    fun `wrong match code is turned away`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val left = CompletableDeferred<Unit>()
        var joined = false
        val hub = HubServer(scope, "TURF42", { joined = true }, {}, { _, _ -> })
        hub.start()
        val peer = PeerClient(scope, {}, { left.complete(Unit) })
        peer.connect("127.0.0.1", hub.port, "WRONG", DeviceInfo("x", "test", 60.0, 60))
        withTimeout(5_000) { left.await() }
        assertEquals(false, joined)
        hub.close()
    }
}
