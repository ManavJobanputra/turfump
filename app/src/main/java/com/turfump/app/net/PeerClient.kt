package com.turfump.app.net

import com.turfump.core.net.DeviceInfo
import com.turfump.core.net.Msg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.InetSocketAddress
import java.net.Socket

/** A camera or scoreboard phone's link to the hub. */
class PeerClient(
    private val scope: CoroutineScope,
    private val onMessage: (Msg) -> Unit,
    private val onDisconnected: () -> Unit,
) : AutoCloseable {
    private var conn: LineConnection? = null

    suspend fun connect(host: String, port: Int, code: String, device: DeviceInfo) {
        val c = kotlinx.coroutines.withContext(Dispatchers.IO) {
            val s = Socket()
            s.connect(InetSocketAddress(host, port), 5_000)
            LineConnection(s)
        }
        conn = c
        c.send(Msg.Hello(device, code))
        scope.launch {
            while (true) {
                val m = c.receive() ?: break
                onMessage(m)
            }
            onDisconnected()
        }
    }

    fun send(msg: Msg) {
        val c = conn ?: return
        scope.launch(Dispatchers.IO) { runCatching { c.send(msg) } }
    }

    override fun close() {
        conn?.let { c -> runCatching { c.send(Msg.Bye("")) }; c.close() }
        conn = null
    }
}
