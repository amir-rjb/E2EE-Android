package com.amir.e2eeandroid

import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors

/**
 * TCP + newline-delimited JSON transport matching the Python E2EE relay.
 * All blocking socket work runs on a private worker thread.
 */
class RelayClient(
    private val onEvent: (JSONObject) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private val readerWorker = Executors.newSingleThreadExecutor()
    private val senderWorker = Executors.newSingleThreadExecutor()
    @Volatile private var socket: Socket? = null
    @Volatile private var writer: BufferedWriter? = null

    fun connect(host: String, port: Int, username: String, userId: String, publicKey: String) {
        readerWorker.execute {
            try {
                closeInternal()
                onStatus("Connecting to $host:$port ...")
                val s = Socket()
                s.connect(InetSocketAddress(host.trim(), port), 8000)
                s.soTimeout = 0
                socket = s
                writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
                send(JSONObject()
                    .put("type", "REGISTER")
                    .put("username", username.trim())
                    .put("user_id", userId)
                    .put("public_key", publicKey))
                onStatus("TCP connected; registering ...")
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                while (!s.isClosed) {
                    val line = reader.readLine() ?: break
                    if (line.length > 100_000) continue
                    try { onEvent(JSONObject(line)) } catch (_: Exception) { }
                }
                onStatus("Disconnected from relay")
            } catch (e: Exception) {
                onStatus("Connection error: ${e.message}")
            } finally {
                closeInternal()
            }
        }
    }

    @Synchronized fun send(json: JSONObject) {
        val current = writer ?: throw IllegalStateException("Not connected")
        current.write(json.toString())
        current.newLine()
        current.flush()
    }

    fun sendAsync(json: JSONObject) {
        senderWorker.execute { try { send(json) } catch (e: Exception) { onStatus(e.message ?: "Send failed") } }
    }

    fun close() {
        senderWorker.execute { closeInternal(); onStatus("Disconnected") }
    }

    private fun closeInternal() {
        try { socket?.close() } catch (_: Exception) { }
        socket = null
        writer = null
    }
}
