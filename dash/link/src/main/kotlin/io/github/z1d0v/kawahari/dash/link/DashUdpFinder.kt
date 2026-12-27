package io.github.z1d0v.kawahari.dash.link

import android.content.Context
import android.net.wifi.WifiManager
import org.json.JSONObject
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets

data class DashAnnouncement(
    val host: String,
    val port: Int,
    val version: Int,
    val manufacturer: String,
    val model: String,
    val vendor: String,
    val dashVersion: String,
) {
    override fun toString(): String = "$manufacturer $model ($vendor $dashVersion) at $host:$port"

    companion object {
        /**
         * Parses a mySPIN UDP 8158 broadcast packet:
         * {"hostname":"192.168.49.1","port":7195,"version":2,
         *  "identification":{"manufacturer":"Kawasaki","model":"ICC_6_5","vendor":"...","version":"..."}}
         */
        fun parse(jsonText: String): DashAnnouncement? = runCatching {
            val obj = JSONObject(jsonText.trim())
            val host = obj.optString("hostname", "").ifBlank { obj.optString("hostname_v6", "") }
            if (host.isBlank()) return null

            val ident = obj.optJSONObject("identification") ?: return null
            val manufacturer = ident.optString("manufacturer", "")
            if (!manufacturer.equals("Kawasaki", ignoreCase = true) &&
                !manufacturer.equals("BSOT", ignoreCase = true)
            ) {
                return null
            }

            val rawPort = obj.opt("port") as? Number ?: return null
            val portDouble = rawPort.toDouble()
            if (portDouble < 1.0 || portDouble > 65535.0 || portDouble != Math.rint(portDouble)) {
                return null
            }

            DashAnnouncement(
                host = host,
                port = portDouble.toInt(),
                version = obj.optInt("version", 0),
                manufacturer = manufacturer,
                model = ident.optString("model", ""),
                vendor = ident.optString("vendor", ""),
                dashVersion = ident.optString("version", ""),
            )
        }.getOrNull()

        /**
         * Strict peer validation: accepts only numeric IPv4/IPv6 addresses matching BOTH
         * the UDP packet sender AND the Bluetooth-negotiated Wi-Fi Direct group owner.
         * Never resolves hostnames via DNS.
         */
        fun accepts(announcement: DashAnnouncement?, sender: InetAddress?, expectedOwner: InetAddress?): Boolean {
            if (announcement == null || sender == null || expectedOwner == null) return false
            if (announcement.port !in 1..65535) return false
            if (expectedOwner != sender) return false

            val host = announcement.host
            return runCatching {
                if (host.contains(":") && host.matches(Regex("[0-9a-fA-F:%.]+"))) {
                    sender == InetAddress.getByName(host)
                } else {
                    val parts = host.split('.')
                    if (parts.size != 4) return false
                    val addr = ByteArray(4) { i ->
                        val p = parts[i]
                        if (!p.matches(Regex("[0-9]{1,3}"))) return false
                        val octet = p.toInt()
                        if (octet > 255) return false
                        octet.toByte()
                    }
                    sender == InetAddress.getByAddress(addr)
                }
            }.getOrDefault(false)
        }
    }
}

/**
 * Listens for the Kawasaki H2 SX dash's UDP port 8158 broadcasts while holding a
 * Wi-Fi MulticastLock (required on Pixel / modern Android so broadcasts aren't dropped),
 * validates the sender against the negotiated Wi-Fi Direct group owner, and opens a TCP
 * socket bound directly to the local P2P network interface.
 */
class DashUdpFinder(
    context: Context,
    private val listener: Listener,
    private val listenPort: Int = DISCOVERY_UDP_PORT,
) {
    interface Listener {
        fun onDashSocket(socket: Socket, announcement: DashAnnouncement)
        fun onLog(msg: String)
    }

    private data class PeerIdentity(
        val owner: InetAddress,
        val iface: String,
    ) {
        fun localAddress(): InetAddress? {
            val network = NetworkInterface.getByName(iface) ?: return null
            if (!network.isUp) return null
            val addrs = network.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (!addr.isLoopbackAddress && !addr.isAnyLocalAddress &&
                    addr.address.size == owner.address.size
                ) {
                    return addr
                }
            }
            return null
        }
    }

    private val appContext = context.applicationContext

    @Volatile
    private var expectedPeer: PeerIdentity? = null
    private var confirmedPeer: PeerIdentity? = null
    private var activeSocket: Socket? = null

    @Volatile
    private var running = false

    @Volatile
    private var paused = false

    @Volatile
    private var udpSocket: DatagramSocket? = null
    private var workerThread: Thread? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    @Synchronized
    fun beginRejoin() {
        expectedPeer = null
    }

    @Synchronized
    fun setPeer(owner: InetAddress?, iface: String?) {
        val next = if (owner != null && !iface.isNullOrBlank()) PeerIdentity(owner, iface) else null
        if (confirmedPeer != next) {
            confirmedPeer = next
            runCatching { activeSocket?.close() }
            activeSocket = null
        }
        expectedPeer = confirmedPeer
    }

    fun setPaused(paused: Boolean) {
        this.paused = paused
    }

    @Synchronized
    fun start() {
        if (running) return
        running = true
        val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wm != null) {
            runCatching {
                multicastLock = wm.createMulticastLock("kawahari-dash-udp").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
        workerThread = Thread(::loop, "kawahari-dash-udp").apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun stop() {
        running = false
        expectedPeer = null
        confirmedPeer = null
        runCatching { activeSocket?.close() }
        activeSocket = null
        runCatching { udpSocket?.close() }
        udpSocket = null
        workerThread?.interrupt()
        workerThread = null
        runCatching {
            multicastLock?.takeIf { it.isHeld }?.release()
        }
        multicastLock = null
    }

    private fun loop() {
        val buf = ByteArray(2048)
        while (running) {
            try {
                DatagramSocket(null).use { sock ->
                    udpSocket = sock
                    sock.reuseAddress = true
                    sock.broadcast = true
                    sock.bind(InetSocketAddress(listenPort))
                    listener.onLog("UDP listening on :${sock.localPort}")

                    while (running) {
                        val pkt = DatagramPacket(buf, buf.size)
                        sock.receive(pkt)
                        if (paused) continue

                        val text = String(pkt.data, 0, pkt.length, StandardCharsets.UTF_8)
                        val ann = DashAnnouncement.parse(text)
                        val peer = expectedPeer
                        if (!DashAnnouncement.accepts(ann, pkt.address, peer?.owner)) {
                            continue
                        }
                        ann ?: continue
                        peer ?: continue

                        listener.onLog("UDP dash announced: $ann")
                        val tcp = connectOverP2p(ann, pkt.address, peer)
                        if (tcp != null) {
                            val accepted = synchronized(this) {
                                if (!running || expectedPeer != peer) {
                                    runCatching { tcp.close() }
                                    false
                                } else {
                                    activeSocket = tcp
                                    paused = true
                                    true
                                }
                            }
                            if (accepted) {
                                listener.onDashSocket(tcp, ann)
                            }
                        }
                    }
                }
            } catch (e: SocketException) {
                if (running) listener.onLog("UDP socket reset: ${e.message}")
            } catch (e: IOException) {
                if (running) listener.onLog("UDP error: ${e.message}")
            } finally {
                udpSocket = null
            }

            if (running) {
                try {
                    Thread.sleep(2_000L)
                } catch (_: InterruptedException) {
                    return
                }
            }
        }
    }

    private fun connectOverP2p(ann: DashAnnouncement, sender: InetAddress, peer: PeerIdentity): Socket? {
        // Retry once after 350 ms if the first TCP handshake hits ECONNABORTED while p2p-wlan0-0 finishes settling
        repeat(2) { attempt ->
            val sock = Socket()
            try {
                val local = peer.localAddress()
                    ?: throw IOException("Wi-Fi Direct interface '${peer.iface}' has no local address")
                sock.bind(InetSocketAddress(local, 0))
                sock.tcpNoDelay = true
                sock.connect(InetSocketAddress(sender, ann.port), CONNECT_TIMEOUT_MS)
                listener.onLog("TCP connected to ${ann.host}:${ann.port} via ${peer.iface}")
                return sock
            } catch (e: Exception) {
                runCatching { sock.close() }
                if (attempt == 0 && running) {
                    listener.onLog("TCP settling retry (${ann.host}:${ann.port}): ${e.message}")
                    try {
                        Thread.sleep(350L)
                    } catch (_: InterruptedException) {
                        return null
                    }
                } else {
                    listener.onLog("TCP connect failed (${ann.host}:${ann.port}): ${e.message}")
                }
            }
        }
        return null
    }

    companion object {
        const val DISCOVERY_UDP_PORT = 8158
        const val CONNECT_TIMEOUT_MS = 5_000
    }
}
