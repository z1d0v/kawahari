package io.github.z1d0v.kawahari.dash.link

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID

data class WifiDirectHandshake(
    val peerName: String?,
    val peerMac: String?,
    val wpsPin: String?,
    val dashIpHint: String?,
)

/**
 * Layer 1 of the Kawasaki H2 SX mySPIN 2.0.9 direct stack:
 * Secure/bonded Bluetooth Classic RFCOMM server ("MySpinBluetooth").
 * The bike dash initiates the connection after ignition on.
 */
class BluetoothControlServer(
    private val context: Context,
) {
    @Volatile
    private var serverSocket: BluetoothServerSocket? = null

    @Volatile
    private var activeSocket: BluetoothSocket? = null

    @SuppressLint("MissingPermission")
    suspend fun awaitDashHandshake(
        onStatus: (String) -> Unit,
    ): WifiDirectHandshake = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter = manager.adapter ?: error("Bluetooth unavailable")
        check(adapter.isEnabled) { "Bluetooth is disabled" }

        close()
        val srv = adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
        serverSocket = srv
        onStatus("Listening on BT RFCOMM ($SERVICE_NAME)")

        val sock = srv.accept() // Blocks until H2 SX dash connects
        activeSocket = sock
        val peerName = runCatching { sock.remoteDevice?.name }.getOrNull()
        onStatus("BT connected: ${peerName ?: "H2 SX Dash"}")

        val reader = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
        val writer = OutputStreamWriter(sock.outputStream, Charsets.UTF_8)

        var wpsPin: String? = null
        var p2pMac: String? = null
        var ipHint: String? = null

        while (isActive) {
            val line = reader.readLine() ?: break
            if (line.isBlank()) continue
            val json = runCatching { JSONObject(line) }.getOrNull() ?: continue

            val msgType = json.optString("type", json.optString("command", ""))
            if (json.has("pin")) wpsPin = json.optString("pin").ifBlank { wpsPin }
            if (json.has("wpsPin")) wpsPin = json.optString("wpsPin").ifBlank { wpsPin }
            if (json.has("p2pMac")) p2pMac = json.optString("p2pMac").ifBlank { p2pMac }
            if (json.has("ip")) ipHint = json.optString("ip").ifBlank { ipHint }

            val reply = when {
                msgType.contains("iviDetect", ignoreCase = true) || json.has("iviDetect") -> {
                    JSONObject().apply {
                        put("type", "phoneInit")
                        put("version", 3)
                        put("customer", "Kawasaki")
                        put("platform", "Android")
                        put("wifiP2p", true)
                        put("wpsMethod", "pin")
                    }
                }
                msgType.contains("iviInit", ignoreCase = true) || json.has("iviInitResponse") -> {
                    JSONObject().apply {
                        put("type", "iviInitAck")
                        put("version", 3)
                        put("customer", "Kawasaki")
                        put("ready", true)
                    }
                }
                else -> null
            }

            if (reply != null) {
                writer.write(reply.toString())
                writer.write("\n")
                writer.flush()
            }

            if (wpsPin != null || p2pMac != null || msgType.contains("wifi", ignoreCase = true)) {
                break
            }
        }

        WifiDirectHandshake(
            peerName = peerName,
            peerMac = p2pMac,
            wpsPin = wpsPin,
            dashIpHint = ipHint,
        )
    }

    fun close() {
        runCatching { activeSocket?.close() }
        activeSocket = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    companion object {
        const val SERVICE_NAME = "MySpinBluetooth"
        val SERVICE_UUID: UUID = UUID.fromString("31FD954E-8138-4367-A201-0276B9716FB1")
    }
}
