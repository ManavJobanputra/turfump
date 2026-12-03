package com.turfump.app.sync

import android.os.SystemClock
import com.turfump.core.sync.ClockSync
import com.turfump.core.sync.SyncSample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer

/** Clock source; elapsedRealtimeNanos on device (the same base Camera2 sensor timestamps use). */
fun interface Clock {
    fun nanos(): Long

    companion object {
        val DEVICE = Clock { SystemClock.elapsedRealtimeNanos() }
    }
}

/**
 * Hub side: answers 16-byte pings with its receive and send times. Kept on UDP and tiny so
 * the replies queue as little as possible behind other traffic.
 */
class SyncServer(private val scope: CoroutineScope, private val clock: Clock = Clock.DEVICE) : AutoCloseable {
    private val socket = DatagramSocket(0)
    private var job: Job? = null
    val port: Int get() = socket.localPort

    fun start() {
        job = scope.launch(Dispatchers.IO) {
            val buf = ByteArray(8)
            while (isActive) {
                val p = DatagramPacket(buf, buf.size)
                runCatching { socket.receive(p) }.getOrNull() ?: break
                val t1 = clock.nanos()
                val t0 = ByteBuffer.wrap(buf).long
                val out = ByteBuffer.allocate(24).putLong(t0).putLong(t1).putLong(clock.nanos()).array()
                runCatching { socket.send(DatagramPacket(out, out.size, p.socketAddress)) }
            }
        }
    }

    override fun close() {
        job?.cancel()
        socket.close()
    }
}

/** Phone side: pings the hub a few times a second and keeps a [ClockSync] estimate. */
class SyncClient(
    private val scope: CoroutineScope,
    private val host: String,
    private val port: Int,
    private val clock: Clock = Clock.DEVICE,
    val estimate: ClockSync = ClockSync(),
) : AutoCloseable {
    private val socket = DatagramSocket().apply { soTimeout = 200 }
    private var job: Job? = null

    fun start(burst: Int = 40, intervalMs: Long = 250) {
        job = scope.launch(Dispatchers.IO) {
            var sent = 0
            while (isActive) {
                pingOnce()?.let { estimate.add(it) }
                sent++
                // Burst at start for a fast lock, then a gentle heartbeat to follow drift.
                delay(if (sent < burst) 20 else intervalMs)
            }
        }
    }

    fun pingOnce(): SyncSample? {
        val t0 = clock.nanos()
        val out = ByteBuffer.allocate(8).putLong(t0).array()
        return try {
            socket.send(DatagramPacket(out, out.size, InetSocketAddress(host, port)))
            val buf = ByteArray(24)
            val p = DatagramPacket(buf, buf.size)
            socket.receive(p)
            val t3 = clock.nanos()
            val bb = ByteBuffer.wrap(buf)
            val echo = bb.long
            if (echo != t0) null else SyncSample(t0, bb.long, bb.long, t3)
        } catch (_: SocketTimeoutException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /** Converts a local timestamp to the hub's clock. */
    fun toHub(localNanos: Long): Long = estimate.toHub(localNanos)

    override fun close() {
        job?.cancel()
        socket.close()
    }
}
