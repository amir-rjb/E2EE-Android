package com.amir.e2eeandroid

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.content.Context
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Direct Bluetooth Classic RFCOMM transport. Both peers run this app.
 * It carries the same sealed ciphertext format as the Wi-Fi relay transport.
 */
class BluetoothDirect(
    context: Context,
    private val hello: JSONObject,
    private val onEvent: (JSONObject) -> Unit,
    private val onStatus: (String) -> Unit
) {
    companion object {
        private val SERVICE_UUID: UUID = UUID.fromString("bb4f6c30-5b7a-4a1f-9f7d-2f4d2c10e2ee")
    }

    private val adapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private val io = Executors.newCachedThreadPool()
    private val sender = Executors.newSingleThreadExecutor()
    @Volatile private var serverSocket: BluetoothServerSocket? = null
    @Volatile private var socket: android.bluetooth.BluetoothSocket? = null
    @Volatile private var writer: BufferedWriter? = null

    fun startServer() {
        io.execute {
            try {
                val bt = adapter ?: throw IllegalStateException("This device has no Bluetooth adapter")
                onStatus("Waiting for a paired Bluetooth peer…")
                val server = bt.listenUsingRfcommWithServiceRecord("E2EE Messenger", SERVICE_UUID)
                serverSocket = server
                val accepted = server.accept()
                server.close()
                serverSocket = null
                attach(accepted)
            } catch (e: Exception) {
                onStatus("Bluetooth server error: ${e.message}")
            }
        }
    }

    fun connect(address: String) {
        io.execute {
            try {
                val bt = adapter ?: throw IllegalStateException("This device has no Bluetooth adapter")
                onStatus("Connecting over Bluetooth to $address…")
                bt.cancelDiscovery()
                val peer = bt.getRemoteDevice(address.trim())
                val connected = peer.createRfcommSocketToServiceRecord(SERVICE_UUID)
                connected.connect()
                attach(connected)
            } catch (e: Exception) {
                onStatus("Bluetooth connection error: ${e.message}")
            }
        }
    }

    private fun attach(connected: android.bluetooth.BluetoothSocket) {
        socket = connected
        writer = BufferedWriter(OutputStreamWriter(connected.outputStream, Charsets.UTF_8))
        send(hello)
        onStatus("Direct Bluetooth connection established")
        val reader = BufferedReader(InputStreamReader(connected.inputStream, Charsets.UTF_8))
        try {
            while (!connected.isClosed) {
                val line = reader.readLine() ?: break
                if (line.length <= 100_000) {
                    try { onEvent(JSONObject(line)) } catch (_: Exception) { }
                }
            }
        } catch (e: Exception) {
            onStatus("Bluetooth link ended: ${e.message}")
        } finally {
            closeInternal()
        }
    }

    @Synchronized private fun send(json: JSONObject) {
        val out = writer ?: throw IllegalStateException("Bluetooth peer is not connected")
        out.write(json.toString())
        out.newLine()
        out.flush()
    }

    fun sendAsync(json: JSONObject) {
        sender.execute {
            try { send(json) } catch (e: Exception) { onStatus(e.message ?: "Bluetooth send failed") }
        }
    }

    fun close() {
        sender.execute { closeInternal(); onStatus("Bluetooth disconnected") }
    }

    private fun closeInternal() {
        try { serverSocket?.close() } catch (_: Exception) { }
        serverSocket = null
        try { socket?.close() } catch (_: Exception) { }
        socket = null
        writer = null
    }
}
