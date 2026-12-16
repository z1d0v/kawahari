package io.github.z1d0v.kawahari.dash.link

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DashTcpEndpoint(
    val host: String,
    val port: Int,
    val manufacturer: String,
    val groupOwnerAddress: String?,
)

/**
 * Layer 2 of the Kawasaki H2 SX mySPIN direct stack:
 * - Joins the bike dash's Wi-Fi Direct group (dash is ALWAYS Group Owner; phone GO intent = 0).
 * - Listens for the dash's UDP port 8158 broadcast {hostname, port, manufacturer: "Kawasaki"}.
 * - Validates peer IP against the negotiated Wi-Fi Direct group owner address.
 */
class WifiDirectJoiner(
    private val context: Context,
) {
    /**
     * Checks whether the phone's Wi-Fi hotspot is likely enabled (causes Wi-Fi Direct group formation to fail).
     */
    fun isHotspotLikelyEnabled(): Boolean {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val method = wm.javaClass.getDeclaredMethod("isWifiApEnabled")
            method.isAccessible = true
            (method.invoke(wm) as? Boolean) == true
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun joinAndDiscoverDash(
        handshake: WifiDirectHandshake,
        timeoutMs: Long = 20_000L,
        onStatus: (String) -> Unit,
    ): DashTcpEndpoint = withTimeout(timeoutMs) {
        check(!isHotspotLikelyEnabled()) {
            "Phone Wi-Fi Hotspot is ON — turn Hotspot OFF so Wi-Fi Direct can connect to the H2 SX dash."
        }

        val p2p = context.getSystemService(Context.WIFI_P2P_SERVICE) as WifiP2pManager
        val channel = p2p.initialize(context, context.mainLooper, null)
            ?: error("Wi-Fi Direct unavailable on this device")

        onStatus("Joining H2 SX Wi-Fi Direct group…")
        val goIp = joinGroup(p2p, channel, handshake)
        onStatus("Wi-Fi Direct joined (GO=${goIp ?: "pending"}); awaiting UDP :$DISCOVERY_UDP_PORT…")

        val endpoint = listenUdpDiscovery(expectedGoIp = goIp, fallbackIp = handshake.dashIpHint ?: goIp)
        onStatus("Discovered ${endpoint.manufacturer} dash at ${endpoint.host}:${endpoint.port}")
        endpoint
    }

    @SuppressLint("MissingPermission")
    private suspend fun joinGroup(
        p2p: WifiP2pManager,
        channel: WifiP2pManager.Channel,
        handshake: WifiDirectHandshake,
    ): String? = suspendCancellableCoroutine { cont ->
        var connected = false

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                        if (connected) return
                        p2p.requestPeers(channel) { peers ->
                            val target = findDashPeer(peers.deviceList, handshake) ?: return@requestPeers
                            val cfg = WifiP2pConfig().apply {
                                deviceAddress = target.deviceAddress
                                groupOwnerIntent = 0 // Dash is ALWAYS Group Owner
                                wps = WpsInfo().apply {
                                    if (!handshake.wpsPin.isNullOrBlank()) {
                                        setup = WpsInfo.KEYPAD
                                        pin = handshake.wpsPin
                                    } else {
                                        setup = WpsInfo.PBC
                                    }
                                }
                            }
                            p2p.connect(channel, cfg, object : WifiP2pManager.ActionListener {
                                override fun onSuccess() = Unit
                                override fun onFailure(reason: Int) {
                                    if (cont.isActive) {
                                        cont.resumeWithException(IllegalStateException("Wi-Fi P2P connect failed (code $reason)"))
                                    }
                                }
                            })
                        }
                    }

                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                        p2p.requestConnectionInfo(channel) { info ->
                            if (info != null && info.groupFormed && !connected) {
                                connected = true
                                runCatching { context.unregisterReceiver(this) }
                                if (cont.isActive) {
                                    cont.resume(info.groupOwnerAddress?.hostAddress)
                                }
                            }
                        }
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }

        cont.invokeOnCancellation {
            runCatching { context.unregisterReceiver(receiver) }
            runCatching { p2p.stopPeerDiscovery(channel, null) }
        }

        p2p.discoverPeers(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() = Unit
            override fun onFailure(reason: Int) {
                runCatching { context.unregisterReceiver(receiver) }
                if (cont.isActive) {
                    cont.resumeWithException(IllegalStateException("Wi-Fi P2P discovery failed (code $reason)"))
                }
            }
        })
    }

    private fun findDashPeer(
        devices: Collection<WifiP2pDevice>,
        handshake: WifiDirectHandshake,
    ): WifiP2pDevice? {
        handshake.peerMac?.let { mac ->
            devices.firstOrNull { it.deviceAddress.equals(mac, ignoreCase = true) }?.let { return it }
        }
        handshake.peerName?.let { name ->
            devices.firstOrNull { it.deviceName.contains(name, ignoreCase = true) }?.let { return it }
        }
        return devices.firstOrNull {
            it.deviceName.contains("Kawasaki", ignoreCase = true) ||
                it.deviceName.contains("ICC", ignoreCase = true) ||
                it.deviceName.contains("mySPIN", ignoreCase = true) ||
                it.deviceName.contains("H2", ignoreCase = true)
        }
    }

    private suspend fun listenUdpDiscovery(
        expectedGoIp: String?,
        fallbackIp: String?,
    ): DashTcpEndpoint = withContext(Dispatchers.IO) {
        DatagramSocket(null).use { sock ->
            sock.reuseAddress = true
            sock.soTimeout = 10_000
            sock.bind(InetSocketAddress(DISCOVERY_UDP_PORT))
            val buf = ByteArray(2048)
            val pkt = DatagramPacket(buf, buf.size)
            while (true) {
                sock.receive(pkt)
                val senderIp = pkt.address?.hostAddress
                val text = String(pkt.data, pkt.offset, pkt.length, Charsets.UTF_8).trim()
                val json = runCatching { JSONObject(text) }.getOrNull() ?: continue
                val manufacturer = json.optString("manufacturer", "")
                val host = json.optString("hostname", senderIp ?: fallbackIp ?: "")
                val port = json.optInt("port", DEFAULT_TCP_PORT)

                if (host.isBlank()) continue
                // Validate TCP peer matches the Wi-Fi Direct group owner when known
                if (expectedGoIp != null && host != expectedGoIp && senderIp != expectedGoIp) {
                    continue
                }
                return@withContext DashTcpEndpoint(
                    host = host,
                    port = port,
                    manufacturer = manufacturer.ifBlank { "Kawasaki" },
                    groupOwnerAddress = expectedGoIp,
                )
            }
        }
        error("UDP discovery ended unexpectedly")
    }

    companion object {
        const val DISCOVERY_UDP_PORT = 8158
        const val DEFAULT_TCP_PORT = 7195
    }
}
