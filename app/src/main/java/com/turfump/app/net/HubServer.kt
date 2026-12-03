package com.turfump.app.net

import com.turfump.core.net.DeviceInfo
import com.turfump.core.net.Msg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap

/**
 * TCP server on the hub phone. Phones join with a [Msg.Hello] carrying the match code from the QR;
 * every later message is handed to [onMessage]. Nothing leaves the local network.
 */
class HubServer(
    private val scope: CoroutineScope,
    private val matchCode: String,
    private val onJoin: (DeviceInfo) -> Unit,
    private val onLeave: (String) -> Unit,
    private val onMessage: (deviceId: String, Msg) -> Unit,
) : AutoCloseable {
    private val server = ServerSocket(0)
    private val peers = ConcurrentHashMap<String, LineConnection>()
    private var acceptJob: Job? = null

    val port: Int get() = server.localPort

    fun start() {
        acceptJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                launch { serve(LineConnection(socket)) }
            }
        }
    }

    private suspend fun serve(conn: LineConnection) {
        val hello = conn.receive() as? Msg.Hello
        if (hello == null || hello.matchCode != matchCode) {
            conn.close()
            return
        }
        val id = hello.device.deviceId
        peers.put(id, conn)?.close()
        onJoin(hello.device)
        while (true) {
            val msg = conn.receive() ?: break
            if (msg is Msg.Bye) break
            onMessage(id, msg)
        }
        peers.remove(id, conn)
        conn.close()
        onLeave(id)
    }

    fun send(deviceId: String, msg: Msg) {
        peers[deviceId]?.let { c -> scope.launch(Dispatchers.IO) { runCatching { c.send(msg) } } }
    }

    fun broadcast(msg: Msg) {
        for (c in peers.values) scope.launch(Dispatchers.IO) { runCatching { c.send(msg) } }
    }

    val connected: Set<String> get() = peers.keys

    override fun close() {
        acceptJob?.cancel()
        peers.values.forEach { it.close() }
        runCatching { server.close() }
    }
}
