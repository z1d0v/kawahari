package io.github.z1d0v.kawahari.dash.link

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.z1d0v.kawahari.core.model.BikeProfileInfo
import java.io.File
import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.core.model.RawKeyEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.net.InetAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Unified H2 SX dash link client implementing the real 3-layer mySPIN 2.0.9 direct stack:
 *  - Layer 1 (Bluetooth RFCOMM + [ControlProtocol]): phone speaks first (`phoneDetectRequest` v3),
 *    negotiates Wi-Fi Direct PBC/PIN, and stays open to report `phoneWlanStateNotification("CONNECTED")`.
 *  - Layer 2 ([WifiDirectJoiner] + [DashUdpFinder]): joins the dash's P2P group as client (GO intent 0),
 *    holds MulticastLock for UDP 8158 announcements, verifies peer == GO, binds TCP to the P2P interface.
 *  - Layer 3 ([DashTcpClient]): binary mySPIN 2.0.9 handshake, pull-based JPEG frames, handlebar keys,
 *    and strictly read-only OEM telemetry.
 */
class DirectBikeLinkClient(
    context: Context,
) : DashLinkClient {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val tcpClient = DashTcpClient()

    private val _linkStatus = MutableStateFlow(LinkStatus.DISCONNECTED)
    override val linkStatus: StateFlow<LinkStatus> = _linkStatus

    private val _peerLabel = MutableStateFlow<String?>(null)
    override val peerLabel: StateFlow<String?> = _peerLabel

    private val _statusDetail = MutableStateFlow("Idle — ready for H2 SX or fake-dash")
    val statusDetail: StateFlow<String> = _statusDetail

    private val _diagnosticLog = MutableStateFlow<List<String>>(emptyList())
    val diagnosticLog: StateFlow<List<String>> = _diagnosticLog

    private val _userDisconnectedManually = MutableStateFlow(false)
    val userDisconnectedManually: StateFlow<Boolean> = _userDisconnectedManually

    override val telemetry: Flow<BikeTelemetry> = tcpClient.telemetry
    override val keyEvents: Flow<RawKeyEvent> = tcpClient.keyEvents
    override val frameRequests: Flow<Long> = tcpClient.frameRequests
    val bikeInfo: StateFlow<BikeProfileInfo> = tcpClient.bikeInfo

    @Volatile
    private var directStarted = false
    private var control: ControlProtocol? = null
    private var handshakeStartMs = 0L
    private var wifiLock: WifiManager.WifiLock? = null

    private val btServer: BluetoothControlServer = BluetoothControlServer(appContext, object : BluetoothControlServer.Listener {
        override fun onListening() {
            mainHandler.post {
                if (!directStarted) return@post
                if (_linkStatus.value != LinkStatus.CONNECTED) {
                    _linkStatus.value = LinkStatus.LISTENING_BT
                    _peerLabel.value = "Waiting for H2 SX"
                }
                setDetail("Listening on BT RFCOMM (${BluetoothControlServer.SERVICE_NAME}) — turn ignition ON")
            }
        }

        override fun onDashConnected(peerName: String?) {
            mainHandler.post {
                if (!directStarted) return@post
                handshakeStartMs = System.currentTimeMillis()
                val label = peerName ?: "H2 SX Dash"
                _peerLabel.value = label
                if (_linkStatus.value != LinkStatus.CONNECTED) {
                    _linkStatus.value = LinkStatus.NEGOTIATING_BT
                }
                setDetail("BT connected ($label) — negotiating mySPIN v3…")

                val proto = ControlProtocol(
                    sendLine = { line -> btServer.send(line) },
                    host = controlHost,
                    regionCode = Locale.getDefault().country,
                )
                control = proto
                proto.start()
                mainHandler.removeCallbacks(initTimeoutRunnable)
                mainHandler.postDelayed(initTimeoutRunnable, INIT_TIMEOUT_MS)
            }
        }

        override fun onLine(line: String) {
            mainHandler.post {
                control?.onLine(line)
            }
        }

        override fun onDashDisconnected() {
            mainHandler.post {
                mainHandler.removeCallbacks(initTimeoutRunnable)
                mainHandler.removeCallbacks(wlanTimeoutRunnable)
                control = null
                if (!directStarted) return@post
                if (tcpClient.linkStatus.value != LinkStatus.CONNECTED) {
                    p2pJoiner.leave()
                    _linkStatus.value = LinkStatus.LISTENING_BT
                    setDetail("BT link closed — re-listening for H2 SX")
                } else {
                    appendDiag("BT control closed while TCP screen remains live")
                }
            }
        }

        override fun onUnavailable(reason: String) {
            mainHandler.post {
                if (!directStarted) return@post
                setDetail(reason)
            }
        }
    })

    private val p2pJoiner: WifiDirectJoiner = WifiDirectJoiner(appContext, object : WifiDirectJoiner.Listener {
        override fun onJoined(owner: InetAddress, iface: String) {
            udpFinder.setPeer(owner, iface)
            if (_linkStatus.value != LinkStatus.CONNECTED) {
                _linkStatus.value = LinkStatus.CONNECTING_TCP
            }
            setDetail("Wi-Fi Direct joined ($iface) — awaiting UDP :${DashUdpFinder.DISCOVERY_UDP_PORT}…")
            control?.onWifiJoined()
        }

        override fun onJoinFailed(error: String, why: String) {
            setDetail("Wi-Fi Direct retry: $why")
            control?.onWifiFailed(error)
        }

        override fun onLost() {
            udpFinder.setPeer(null, null)
            control?.onWifiLost()
        }

        override fun onLog(msg: String) {
            appendDiag(msg)
        }
    })

    private val udpFinder: DashUdpFinder = DashUdpFinder(appContext, object : DashUdpFinder.Listener {
        override fun onDashSocket(socket: Socket, announcement: DashAnnouncement) {
            mainHandler.post {
                if (!directStarted) {
                    runCatching { socket.close() }
                    return@post
                }
                _linkStatus.value = LinkStatus.CONNECTING_TCP
                val peer = "${announcement.manufacturer} ${announcement.model}".trim()
                _peerLabel.value = "$peer (${announcement.host}:${announcement.port})"
                setDetail("Dash found ($peer) — opening mySPIN 2.0.9 screen…")

                tcpClient.attachSocket(
                    connectedSocket = socket,
                    peerLabel = "$peer (${announcement.host}:${announcement.port})",
                    enableReadOnlyOem = true,
                    onLog = { msg -> appendDiag(msg) },
                    onDisconnected = { reason ->
                        mainHandler.post {
                            releaseWifiLock()
                            if (!directStarted) return@post
                            udpFinder.setPaused(false)
                            _linkStatus.value = LinkStatus.LISTENING_BT
                            setDetail("Dash disconnected ($reason) — waiting for bike")
                        }
                    },
                )
            }
        }

        override fun onLog(msg: String) {
            appendDiag(msg)
        }
    })

    private val controlHost: ControlProtocol.Host = object : ControlProtocol.Host {
        override fun p2pDeviceName(): String = p2pJoiner.myName()
        override fun wifiEnabled(): Boolean = p2pJoiner.wifiEnabled()

        override fun joinWifi(peerName: String, pin: String?) {
            udpFinder.beginRejoin()
            mainHandler.removeCallbacks(initTimeoutRunnable)
            mainHandler.removeCallbacks(wlanTimeoutRunnable)
            _linkStatus.value = LinkStatus.JOINING_WIFI_DIRECT
            setDetail("Joining H2 SX Wi-Fi Direct ($peerName)…")
            p2pJoiner.join(peerName, pin)
        }

        override fun onControlEnded(reason: String) {
            setDetail("BT setup ended: $reason")
            btServer.disconnectClient()
        }

        override fun onWlanAsked(phoneWifiOn: Boolean) {
            mainHandler.removeCallbacks(wlanTimeoutRunnable)
            mainHandler.postDelayed(wlanTimeoutRunnable, WLAN_TIMEOUT_MS)
            if (!phoneWifiOn) {
                setDetail("Turn Wi-Fi ON — the H2 SX TFT mirrors over Wi-Fi Direct")
            }
        }

        override fun log(msg: String) {
            appendDiag(msg)
        }
    }

    private val initTimeoutRunnable: Runnable = Runnable {
        control?.onInitTimeout()
    }

    private val wlanTimeoutRunnable: Runnable = object : Runnable {
        override fun run() {
            if (control != null && tcpClient.linkStatus.value != LinkStatus.CONNECTED) {
                control?.onWlanTimeout()
                mainHandler.postDelayed(this, WLAN_TIMEOUT_MS)
            }
        }
    }

    init {
        scope.launch {
            tcpClient.linkStatus.collect { st ->
                if (!directStarted) {
                    _linkStatus.value = st
                } else if (st == LinkStatus.CONNECTED) {
                    acquireWifiLock()
                    _linkStatus.value = LinkStatus.CONNECTED
                    val elapsed = if (handshakeStartMs > 0L) {
                        val s = (System.currentTimeMillis() - handshakeStartMs) / 1000.0
                        String.format(Locale.US, " in %.1fs", s)
                    } else ""
                    setDetail("Connected$elapsed — select SPIN on TFT if not already open")
                }
            }
        }
        scope.launch {
            tcpClient.peerLabel.collect { lbl ->
                if (lbl != null) _peerLabel.value = lbl
            }
        }
        scope.launch {
            tcpClient.keyEvents.collect { ev ->
                appendDiag("KEY code=${ev.keyCode} action=${ev.action}")
            }
        }
    }

    fun isHotspotWarningActive(): Boolean = p2pJoiner.isHotspotLikelyEnabled()

    /**
     * Starts the full 3-layer H2 SX direct-mode listener (BT RFCOMM v3 -> Wi-Fi Direct -> UDP 8158 -> TCP 2.0.9).
     * Idempotent by default (`forceRestart = false`) so background Bluetooth ACL_CONNECTED / CDM wake
     * events NEVER tear down an active RFCOMM/P2P handshake or live TFT session.
     */
    fun startDirectBikeListener(forceRestart: Boolean = false) {
        _userDisconnectedManually.value = false
        mainHandler.post {
            if (directStarted && !forceRestart) {
                appendDiag("Direct link already armed (${_linkStatus.value}) — keeping active session")
                // Ensure subsystems stay alive without resetting an in-progress handshake
                p2pJoiner.start()
                udpFinder.start()
                btServer.start()
                return@post
            }
            stopAllLocked()
            directStarted = true
            _linkStatus.value = LinkStatus.LISTENING_BT
            _peerLabel.value = "Waiting for H2 SX"
            appendDiag("Starting H2 SX direct link (BT RFCOMM + P2P + UDP 8158)")
            p2pJoiner.start()
            udpFinder.setPaused(false)
            udpFinder.start()
            btServer.start()
        }
    }

    override fun connectTcp(host: String, port: Int) {
        mainHandler.post {
            stopAllLocked()
            setDetail("Connecting fake-dash TCP $host:$port")
            tcpClient.connectTcp(
                host = host,
                port = port,
                enableReadOnlyOem = false,
                onLog = { msg -> appendDiag(msg) },
            )
        }
    }

    override fun disconnect() {
        _userDisconnectedManually.value = true
        mainHandler.post {
            stopAllLocked()
            _linkStatus.value = LinkStatus.DISCONNECTED
            _peerLabel.value = null
            setDetail("Disconnected")
        }
    }

    override fun sendFrame(jpegBytes: ByteArray, length: Int): Long = tcpClient.sendFrame(jpegBytes, length)

    fun setAutoSyncBikeClock(enabled: Boolean) {
        tcpClient.updateAutoSyncBikeClock(enabled) { msg -> appendDiag(msg) }
    }

    fun setLauncherHomeShowing(isHome: Boolean) {
        tcpClient.setLauncherHomeShowing(isHome)
    }

    fun logDiagnostic(line: String) = appendDiag(line)

    private fun stopAllLocked() {
        directStarted = false
        mainHandler.removeCallbacks(initTimeoutRunnable)
        mainHandler.removeCallbacks(wlanTimeoutRunnable)
        control?.close()
        control = null
        tcpClient.disconnect()
        udpFinder.stop()
        btServer.stop()
        p2pJoiner.stop()
        releaseWifiLock()
    }

    @Suppress("DEPRECATION")
    private fun acquireWifiLock() {
        runCatching {
            if (wifiLock == null) {
                val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "kawahari:dash-wifi").apply {
                    setReferenceCounted(false)
                }
            }
            wifiLock?.takeIf { !it.isHeld }?.acquire()
        }
    }

    private fun releaseWifiLock() {
        runCatching {
            wifiLock?.takeIf { it.isHeld }?.release()
        }
    }

    private fun setDetail(msg: String) {
        _statusDetail.value = msg
        appendDiag(msg)
    }

    private fun appendDiag(line: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val entry = "$ts  $line"
        Log.i(LOG_TAG, line)
        val snapshot = synchronized(this) {
            val next = (_diagnosticLog.value + entry).takeLast(120)
            _diagnosticLog.value = next
            next
        }
        scope.launch {
            runCatching {
                File(appContext.filesDir, "dash-connection.log")
                    .writeText(snapshot.joinToString("\n"))
            }
        }
    }

    companion object {
        private const val LOG_TAG = "Kawahari/Dash"
        private const val INIT_TIMEOUT_MS = 20_000L
        private const val WLAN_TIMEOUT_MS = 20_000L
    }
}
