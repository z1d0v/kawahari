package io.github.z1d0v.kawahari.dash.link

import android.content.Context
import io.github.z1d0v.kawahari.core.model.BikeProfileInfo
import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.core.model.RawKeyEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Unified H2 SX dash link client supporting both:
 *  - Direct Bike Mode: BT Classic RFCOMM -> Wi-Fi Direct (GO intent 0) -> UDP 8158 -> TCP 2.0.9 (read-only OEM)
 *  - Dev Fake-Dash Mode: direct TCP to host:7195 over USB/Wi-Fi
 */
class DirectBikeLinkClient(
    context: Context,
) : DashLinkClient {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val btServer = BluetoothControlServer(context)
    private val p2pJoiner = WifiDirectJoiner(context)
    private val tcpClient = DashTcpClient()

    private val _linkStatus = MutableStateFlow(LinkStatus.DISCONNECTED)
    override val linkStatus: StateFlow<LinkStatus> = _linkStatus

    private val _peerLabel = MutableStateFlow<String?>(null)
    override val peerLabel: StateFlow<String?> = _peerLabel

    private val _statusDetail = MutableStateFlow("Idle — ready for H2 SX or fake-dash")
    val statusDetail: StateFlow<String> = _statusDetail

    private val _diagnosticLog = MutableStateFlow<List<String>>(emptyList())
    val diagnosticLog: StateFlow<List<String>> = _diagnosticLog

    override val telemetry: Flow<BikeTelemetry> = tcpClient.telemetry
    override val keyEvents: Flow<RawKeyEvent> = tcpClient.keyEvents
    override val frameRequests: Flow<Long> = tcpClient.frameRequests
    val bikeInfo: StateFlow<BikeProfileInfo> = tcpClient.bikeInfo

    private var directJob: Job? = null

    init {
        scope.launch {
            tcpClient.linkStatus.collect { st ->
                if (directJob == null || st == LinkStatus.CONNECTED) {
                    _linkStatus.value = st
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
     * Starts the automatic H2 SX direct-mode reconnect loop (BT RFCOMM -> Wi-Fi Direct -> TCP).
     */
    fun startDirectBikeListener() {
        disconnect()
        directJob = scope.launch {
            while (isActive) {
                try {
                    _linkStatus.value = LinkStatus.LISTENING_BT
                    _peerLabel.value = "Waiting for H2 SX"
                    appendDiag("Starting BT RFCOMM listener (${BluetoothControlServer.SERVICE_NAME})")

                    val hs = btServer.awaitDashHandshake { msg ->
                        _statusDetail.value = msg
                        appendDiag(msg)
                    }
                    val tHandshakeStart = System.currentTimeMillis()

                    _linkStatus.value = LinkStatus.JOINING_WIFI_DIRECT
                    val endpoint = p2pJoiner.joinAndDiscoverDash(hs) { msg ->
                        _statusDetail.value = msg
                        appendDiag(msg)
                    }
                    val p2pMs = System.currentTimeMillis() - tHandshakeStart
                    appendDiag("Wi-Fi Direct + UDP ready in ${p2pMs} ms")

                    _linkStatus.value = LinkStatus.CONNECTING_TCP
                    _peerLabel.value = "${endpoint.manufacturer} (${endpoint.host}:${endpoint.port})"
                    tcpClient.connectTcp(endpoint.host, endpoint.port, enableReadOnlyOem = true)
                    val totalMs = System.currentTimeMillis() - tHandshakeStart
                    _statusDetail.value = "Connected in ${String.format(java.util.Locale.US, "%.1f", totalMs / 1000.0)}s (${endpoint.host})"
                    appendDiag("Total ignition-to-dash link time: ${totalMs} ms")

                    // Wait until TCP disconnects, then loop back to BT listen for next ignition cycle
                    while (isActive && tcpClient.linkStatus.value != LinkStatus.DISCONNECTED) {
                        delay(500L)
                    }
                    appendDiag("TCP session ended — re-arming BT listener")
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    val msg = t.message ?: t.javaClass.simpleName
                    _statusDetail.value = msg
                    appendDiag("Direct link retry: $msg")
                    delay(2_500L)
                }
            }
        }
    }

    override fun connectTcp(host: String, port: Int) {
        stopDirectLoop()
        _statusDetail.value = "TCP $host:$port"
        appendDiag("Connecting fake-dash TCP $host:$port")
        tcpClient.connectTcp(host, port, enableReadOnlyOem = false)
    }

    override fun disconnect() {
        stopDirectLoop()
        tcpClient.disconnect()
        _linkStatus.value = LinkStatus.DISCONNECTED
        _peerLabel.value = null
        _statusDetail.value = "Disconnected"
    }

    override fun sendFrame(jpegBytes: ByteArray, length: Int): Long = tcpClient.sendFrame(jpegBytes, length)

    private fun stopDirectLoop() {
        directJob?.cancel()
        directJob = null
        btServer.close()
    }

    private fun appendDiag(line: String) {
        val next = (_diagnosticLog.value + line).takeLast(40)
        _diagnosticLog.value = next
    }
}
