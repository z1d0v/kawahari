package io.github.z1d0v.kawahari.dash.link

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Layer 1 of the Kawasaki H2 SX mySPIN 2.0.9 direct stack:
 * Continuous secure/bonded Bluetooth Classic RFCOMM server ("MySpinBluetooth",
 * UUID 31FD954E-8138-4367-A201-0276B9716FB1).
 *
 * Unlike a one-shot handshake, this socket stays open while the phone joins Wi-Fi Direct
 * so [ControlProtocol] can send `phoneWlanStateNotification("CONNECTED")` and answer any
 * subsequent `iviWlanStateRequest` queries from the dash.
 */
class BluetoothControlServer(
    context: Context,
    private val listener: Listener,
) {
    interface Listener {
        fun onListening()
        fun onDashConnected(peerName: String?)
        fun onLine(line: String)
        fun onDashDisconnected()
        fun onUnavailable(reason: String)
    }

    private val appContext = context.applicationContext

    @Volatile
    private var running = false

    @Volatile
    private var serverSocket: BluetoothServerSocket? = null

    @Volatile
    private var activeSocket: BluetoothSocket? = null

    @Volatile
    private var writer: BufferedWriter? = null

    private var workerThread: Thread? = null

    @Synchronized
    fun start() {
        if (running) return
        running = true
        workerThread = Thread(::loop, "kawahari-dash-bt").apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun stop() {
        running = false
        closeActiveSocket()
        runCatching { serverSocket?.close() }
        serverSocket = null
        workerThread?.interrupt()
        workerThread = null
    }

    /** Sends one UTF-8 JSON line terminated by '\n' to the dash. Safe from any thread. */
    fun send(line: String) {
        val w = writer ?: return
        synchronized(this) {
            try {
                w.write(line)
                w.write('\n'.code)
                w.flush()
            } catch (_: IOException) {
                closeActiveSocket()
            }
        }
    }

    /** Drops the current RFCOMM client socket; the server loop automatically re-listens. */
    fun disconnectClient() {
        closeActiveSocket()
    }

    @SuppressLint("MissingPermission")
    private fun loop() {
        val bm = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter? = bm?.adapter
        if (adapter == null) {
            listener.onUnavailable("No Bluetooth adapter on this phone")
            return
        }

        while (running) {
            if (!adapter.isEnabled) {
                listener.onUnavailable("Bluetooth is OFF")
                if (!sleepInterruptibly(3_000L)) return
                continue
            }

            var accepted = false
            try {
                val srv = adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
                serverSocket = srv
                listener.onListening()

                val sock = srv.accept()
                runCatching { srv.close() }
                serverSocket = null
                activeSocket = sock
                accepted = true

                val peerName = runCatching { sock.remoteDevice?.name }.getOrNull()
                writer = BufferedWriter(OutputStreamWriter(sock.outputStream, StandardCharsets.UTF_8))
                listener.onDashConnected(peerName)

                val reader = BufferedReader(InputStreamReader(sock.inputStream, StandardCharsets.UTF_8))
                while (running) {
                    val line = reader.readLine() ?: break
                    listener.onLine(line)
                }
            } catch (e: SecurityException) {
                if (running) listener.onUnavailable("Missing Bluetooth permission (${e.message ?: "BLUETOOTH_CONNECT"})")
                if (!sleepInterruptibly(3_000L)) return
            } catch (e: IOException) {
                if (running && !accepted) {
                    listener.onUnavailable("BT RFCOMM listen failed: ${e.message ?: "IO error"}")
                }
            } finally {
                closeActiveSocket()
                runCatching { serverSocket?.close() }
                serverSocket = null
                if (accepted) listener.onDashDisconnected()
            }

            if (running && !sleepInterruptibly(1_000L)) return
        }
    }

    @Synchronized
    private fun closeActiveSocket() {
        writer = null
        val s = activeSocket
        activeSocket = null
        runCatching { s?.close() }
    }

    private fun sleepInterruptibly(ms: Long): Boolean {
        return try {
            Thread.sleep(ms)
            running
        } catch (_: InterruptedException) {
            false
        }
    }

    companion object {
        const val SERVICE_NAME = "MySpinBluetooth"
        val SERVICE_UUID: UUID = UUID.fromString("31FD954E-8138-4367-A201-0276B9716FB1")
    }
}
