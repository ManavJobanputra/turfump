package com.turfump.app.net

import com.turfump.core.net.Msg
import com.turfump.core.net.Wire
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket

/** One TCP link carrying JSON-line [Msg]s. Writes are serialised; reads run on the caller's loop. */
class LineConnection(private val socket: Socket) : AutoCloseable {
    private val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
    private val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
    private val lock = Any()

    val remoteAddress: String get() = socket.inetAddress.hostAddress ?: "?"

    init {
        socket.tcpNoDelay = true
    }

    fun send(msg: Msg) {
        val line = Wire.encode(msg)
        synchronized(lock) {
            writer.write(line)
            writer.write("\n")
            writer.flush()
        }
    }

    /** Blocks for the next message; null when the peer has gone. */
    suspend fun receive(): Msg? = withContext(Dispatchers.IO) { readNext() }

    /** Skips blank or unreadable lines (e.g. from a newer app version). */
    private tailrec fun readNext(): Msg? {
        val line = runCatching { reader.readLine() }.getOrNull() ?: return null
        val msg = if (line.isBlank()) null else runCatching { Wire.decode(line) }.getOrNull()
        return msg ?: readNext()
    }

    override fun close() {
        runCatching { socket.close() }
    }
}
