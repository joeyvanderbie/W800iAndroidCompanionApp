package io.github.w800companion.link

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import io.github.w800companion.LinkState
import io.github.w800companion.R
import io.github.w800companion.protocol.Wire
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.Closeable
import java.io.IOException
import java.io.InputStream

/**
 * RFCOMM server the W800i connects to. Accepts one handset at a time and
 * only from paired (bonded) devices. Lines are UTF-8, LF terminated.
 *
 * All blocking socket work runs on [Dispatchers.IO]; [stop] closes the
 * sockets to unblock `accept()` / `read()`.
 */
class BluetoothLink(
    private val context: Context,
    private val scope: CoroutineScope,
    private val secure: Boolean,
    private val onState: (LinkState) -> Unit,
    /** Called on an IO thread right after a handset connected. */
    private val onConnected: () -> Unit,
    /** Called on an IO thread for every received line. */
    private val onLine: (String) -> Unit,
) {
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter

    @Volatile private var serverSocket: BluetoothServerSocket? = null
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var outbox: Channel<String>? = null
    @Volatile private var job: Job? = null

    /** Time of the last received line (for the keep-alive watchdog). */
    @Volatile var lastReceived = 0L
        private set

    val isConnected: Boolean get() = outbox != null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.IO) { acceptLoop() }
    }

    fun stop() {
        job?.cancel()
        job = null
        closeQuietly(serverSocket)
        closeQuietly(socket)
    }

    /** Queues a line for the handset. Returns false when no handset is connected. */
    fun send(line: String): Boolean = outbox?.trySend(line)?.isSuccess == true

    /** Drops the current handset connection (the handset will reconnect). */
    fun disconnect() = closeQuietly(socket)

    @SuppressLint("MissingPermission") // checked in hasPermission()
    private suspend fun acceptLoop() {
        while (currentCoroutineContext().isActive) {
            val a = adapter
            if (a == null) {
                onState(LinkState.Error(context.getString(R.string.error_no_bluetooth)))
                return
            }
            if (!hasPermission()) {
                onState(LinkState.NoPermission)
                delay(5_000)
                continue
            }
            if (!a.isEnabled) {
                onState(LinkState.BluetoothOff)
                delay(3_000)
                continue
            }
            val server = try {
                if (secure) {
                    a.listenUsingRfcommWithServiceRecord(Wire.SERVICE_NAME, Wire.SERVICE_UUID)
                } else {
                    a.listenUsingInsecureRfcommWithServiceRecord(Wire.SERVICE_NAME, Wire.SERVICE_UUID)
                }
            } catch (e: IOException) {
                Log.w(TAG, "listen failed", e)
                onState(LinkState.Error(context.getString(R.string.error_bluetooth_service)))
                delay(5_000)
                continue
            }
            serverSocket = server
            onState(LinkState.Listening)
            val client = try {
                server.accept()
            } catch (e: IOException) {
                null // stopped, or Bluetooth switched off
            } finally {
                closeQuietly(server)
                serverSocket = null
            }
            if (client == null) {
                if (currentCoroutineContext().isActive) delay(1_000)
                continue
            }
            if (client.remoteDevice.bondState != BluetoothDevice.BOND_BONDED) {
                Log.w(TAG, "Rejected unpaired device ${client.remoteDevice.address}")
                closeQuietly(client)
                continue
            }
            runSession(client)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun runSession(client: BluetoothSocket) = coroutineScope {
        val queue = Channel<String>(capacity = 256, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        socket = client
        lastReceived = System.currentTimeMillis()
        val device = client.remoteDevice
        onState(LinkState.Connected(device.name ?: device.address, handset = null))

        val writer = launch(Dispatchers.IO) {
            try {
                val out = client.outputStream
                for (line in queue) {
                    out.write((line + "\n").toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            } catch (e: IOException) {
                closeQuietly(client) // also ends the read loop below
            }
        }
        outbox = queue
        try {
            onConnected()
            readLines(client.inputStream)
        } catch (e: IOException) {
            Log.i(TAG, "Handset disconnected: ${e.message}")
        } finally {
            outbox = null
            queue.close()
            writer.cancel()
            closeQuietly(client)
            socket = null
        }
    }

    private fun readLines(input: InputStream) {
        val reader = input.bufferedReader(Charsets.UTF_8)
        while (true) {
            val line = reader.readLine() ?: throw IOException("closed by handset")
            lastReceived = System.currentTimeMillis()
            if (line.isNotEmpty()) {
                try {
                    onLine(line)
                } catch (e: Exception) {
                    Log.e(TAG, "Error handling '$line'", e)
                }
            }
        }
    }

    private fun hasPermission() = context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

    private fun closeQuietly(c: Closeable?) {
        try {
            c?.close()
        } catch (_: IOException) {
        }
    }

    private companion object {
        const val TAG = "BluetoothLink"
    }
}
