package io.github.z1d0v.kawahari.dash.link

import io.github.z1d0v.kawahari.core.model.BikeProfileInfo
import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import io.github.z1d0v.kawahari.core.model.KeyAction
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.core.model.RawKeyEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Direct TCP session client for Bosch mySPIN screen protocol 2.0.9.
 * Works both with a physical Kawasaki H2 SX SE dash (via pre-bound P2P Socket from [DashUdpFinder])
 * and with `tools/fake-dash/fake_dash.py` over USB/Wi-Fi.
 *
 * Enforces TCP_NODELAY, 500 ms Ping keepalives, PingAck replies, 25-byte FramebufferUpdate
 * headers, and strictly read-only OEM telemetry queries.
 */
class DashTcpClient : DashLinkClient {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Any()

    private val _linkStatus = MutableStateFlow(LinkStatus.DISCONNECTED)
    override val linkStatus: StateFlow<LinkStatus> = _linkStatus

    private val _peerLabel = MutableStateFlow<String?>(null)
    override val peerLabel: StateFlow<String?> = _peerLabel

    private val _telemetry = MutableSharedFlow<BikeTelemetry>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val telemetry: Flow<BikeTelemetry> = _telemetry

    private val _bikeInfo = MutableStateFlow(BikeProfileInfo())
    val bikeInfo: StateFlow<BikeProfileInfo> = _bikeInfo

    private val _keyEvents = MutableSharedFlow<RawKeyEvent>(extraBufferCapacity = 32, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val keyEvents: Flow<RawKeyEvent> = _keyEvents

    private val _frameRequests = MutableSharedFlow<Long>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val frameRequests: Flow<Long> = _frameRequests

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var outputStream: OutputStream? = null

    @Volatile
    private var dashInit: DashProtocol.DashClientInit? = null

    @Volatile
    private var compression: Int = DashProtocol.COMPRESSION_JPEG

    @Volatile
    private var lastScreenId: Int = 0

    @Volatile
    private var lastSentLauncherState: Int = -1

    @Volatile
    private var autoSyncBikeClock: Boolean = true

    @Volatile
    private var lastGeneralSettingsFields: IntArray? = null

    @Volatile
    private var lastGeneralSettingsResult: Int? = null

    private var sessionJob: Job? = null
    private var pingJob: Job? = null
    private var oemBootstrapJob: Job? = null
    private val oemStarted = AtomicBoolean(false)
    private val clockSyncDoneThisSession = AtomicBoolean(false)
    private val clockSyncInProgress = AtomicBoolean(false)
    @Volatile
    private var clockSyncAttemptsThisSession: Int = 0
    private val oemRequestMutex = kotlinx.coroutines.sync.Mutex()
    private val oemReplyLock = Any()
    private var oemExpectedReplies: IntArray = IntArray(0)
    private var oemPendingReply: CompletableDeferred<Int>? = null
    private val pingCounter = AtomicLong(1L)
    private var lastTelemetry = BikeTelemetry()

    override fun connectTcp(host: String, port: Int) = connectTcp(host, port, enableReadOnlyOem = false)

    fun connectTcp(
        host: String,
        port: Int,
        enableReadOnlyOem: Boolean,
        onLog: (String) -> Unit = {},
        onDisconnected: (String) -> Unit = {},
    ) {
        disconnect()
        _linkStatus.value = LinkStatus.CONNECTING_TCP
        _peerLabel.value = "$host:$port"

        sessionJob = scope.launch {
            var disconnectReason = "Disconnected"
            try {
                val sock = Socket().apply {
                    tcpNoDelay = true
                    soTimeout = READ_TIMEOUT_MS
                    connect(InetSocketAddress(host, port), 5_000)
                }
                runSessionLoop(sock, enableReadOnlyOem, onLog)
                disconnectReason = "TCP session closed"
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                disconnectReason = e.message ?: e.javaClass.simpleName
                onLog("TCP error: $disconnectReason")
            } finally {
                cleanupSession()
                onDisconnected(disconnectReason)
            }
        }
    }

    /**
     * Attaches an already-connected Socket (e.g., bound to the Wi-Fi Direct interface by [DashUdpFinder]).
     */
    fun attachSocket(
        connectedSocket: Socket,
        peerLabel: String,
        enableReadOnlyOem: Boolean = true,
        onLog: (String) -> Unit = {},
        onDisconnected: (String) -> Unit = {},
    ) {
        disconnect()
        _linkStatus.value = LinkStatus.CONNECTING_TCP
        _peerLabel.value = peerLabel

        sessionJob = scope.launch {
            var disconnectReason = "Disconnected"
            try {
                connectedSocket.tcpNoDelay = true
                connectedSocket.soTimeout = READ_TIMEOUT_MS
                runSessionLoop(connectedSocket, enableReadOnlyOem, onLog)
                disconnectReason = "Dash closed TCP session"
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                disconnectReason = e.message ?: e.javaClass.simpleName
                onLog("TCP ended: $disconnectReason")
            } finally {
                cleanupSession()
                onDisconnected(disconnectReason)
            }
        }
    }

    private suspend fun runSessionLoop(
        sock: Socket,
        enableReadOnlyOem: Boolean,
        onLog: (String) -> Unit,
    ) {
        socket = sock
        dashInit = null
        compression = DashProtocol.COMPRESSION_JPEG
        lastScreenId = 0
        lastSentLauncherState = -1
        oemStarted.set(false)
        clockSyncDoneThisSession.set(false)
        clockSyncInProgress.set(false)
        clockSyncAttemptsThisSession = 0
        lastGeneralSettingsFields = null
        lastGeneralSettingsResult = null
        pingCounter.set(1L)

        val out = sock.getOutputStream()
        outputStream = out
        val input = DataInputStream(BufferedInputStream(sock.getInputStream()))

        // Kick off mySPIN 2.0.9 handshake with Ping(0)
        sendPacketLocked(out, DashProtocol.MSG_PING, DashProtocol.encodePing(0L))
        onLog("TCP -> Ping(0)")

        while (scope.isActive) {
            val packet = DashProtocol.readPacket(input)
            handlePacket(packet, out, enableReadOnlyOem, onLog)
        }
    }

    override fun disconnect() {
        oemBootstrapJob?.cancel()
        oemBootstrapJob = null
        pingJob?.cancel()
        pingJob = null
        sessionJob?.cancel()
        sessionJob = null
        cleanupSession()
    }

    private fun cleanupSession() {
        oemBootstrapJob?.cancel()
        oemBootstrapJob = null
        synchronized(oemReplyLock) {
            oemPendingReply?.cancel()
            oemPendingReply = null
            oemExpectedReplies = IntArray(0)
        }
        pingJob?.cancel()
        pingJob = null
        outputStream = null
        runCatching { socket?.close() }
        socket = null
        _linkStatus.value = LinkStatus.DISCONNECTED
    }

    override fun sendFrame(jpegBytes: ByteArray, length: Int): Long {
        val out = outputStream ?: return 0L
        return try {
            val payload = DashProtocol.encodeFramebufferUpdate(
                screenId = lastScreenId,
                width = 864,
                height = 320,
                dashInit = dashInit,
                compression = compression,
                jpegBytes = jpegBytes,
                length = length,
            )
            sendPacketLocked(out, DashProtocol.MSG_FRAMEBUFFER_UPDATE, payload)
            System.nanoTime()
        } catch (_: Exception) {
            0L
        }
    }

    private fun sendPacketLocked(out: OutputStream, type: Int, payload: ByteArray) {
        synchronized(writeLock) {
            DashProtocol.writePacket(out, type, payload)
        }
    }

    private fun handlePacket(
        packet: DashProtocol.Packet,
        out: OutputStream,
        enableReadOnlyOem: Boolean,
        onLog: (String) -> Unit,
    ) {
        when (packet.type) {
            DashProtocol.MSG_CLIENT_PROTOCOL_VERSION -> {
                val ver = parseProtocolVersionString(packet.payload) ?: "2.0.9"
                onLog("TCP <- ClientProtocolVersion $ver")
                _bikeInfo.value = _bikeInfo.value.copy(
                    mySpinProtocolVersion = ver,
                    lastSyncedAtMs = System.currentTimeMillis(),
                )
                sendPacketLocked(out, DashProtocol.MSG_SERVER_PROTOCOL_ACK, DashProtocol.encodeServerProtocolAck())
                startPingLoop()
            }

            DashProtocol.MSG_CLIENT_INIT -> {
                val parsed = DashProtocol.parseClientInit(packet.payload)
                dashInit = parsed
                if (parsed != null) {
                    compression = when {
                        parsed.compressionOverride != 0L -> parsed.compressionOverride.toInt()
                        (parsed.compressionSupported and DashProtocol.COMPRESSION_JPEG.toLong()) != 0L ->
                            DashProtocol.COMPRESSION_JPEG
                        else -> DashProtocol.COMPRESSION_JPEG
                    }
                    val compLabels = buildList {
                        if ((parsed.compressionSupported and 1L) != 0L) add("JPEG")
                        if ((parsed.compressionSupported and 2L) != 0L) add("ZLIB")
                        if ((parsed.compressionSupported and 4L) != 0L) add("RAW")
                        if ((parsed.compressionSupported and 8L) != 0L) add("H264")
                    }.ifEmpty { listOf("0x${parsed.compressionSupported.toString(16)}") }
                    val partialSupport = (parsed.capabilities and 64L) != 0L
                    onLog(
                        "TCP <- ClientInit ${parsed.name} ${parsed.width}x${parsed.height} " +
                            "comp=$compLabels partial=$partialSupport caps=0x${parsed.capabilities.toString(16)} " +
                            "keys=${parsed.keyCodes.contentToString()}",
                    )
                    if (parsed.name.isNotBlank()) {
                        _bikeInfo.value = _bikeInfo.value.copy(
                            dashModel = parsed.name,
                            lastSyncedAtMs = System.currentTimeMillis(),
                        )
                    }
                } else {
                    onLog("TCP <- ClientInit (${packet.payload.size} B)")
                }
                sendPacketLocked(out, DashProtocol.MSG_SERVER_INIT_ACK, DashProtocol.encodeServerInitAck())
                sendPacketLocked(out, DashProtocol.MSG_SERVER_INIT, DashProtocol.encodeServerInit())
                sendPacketLocked(out, DashProtocol.MSG_SERVER_INIT_DONE, DashProtocol.encodeServerInitDone())
            }

            DashProtocol.MSG_CLIENT_INIT_DONE -> {
                onLog("TCP <- ClientInitDone (TFT LIVE!)")
                _linkStatus.value = LinkStatus.CONNECTED
                sendClockAndLauncherState(out)
                if (enableReadOnlyOem) {
                    // Request(162, type 6) opens OEM data sub-channel; dash replies with Request(162, type 6)
                    sendPacketLocked(out, DashProtocol.MSG_REQUEST, DashProtocol.encodeRequest(DashProtocol.REQUEST_START_OEM_DATA))
                    // Fallback: if dash streams without echoing Request(6), start read-only bootstrap after 1.5 s
                    oemBootstrapJob?.cancel()
                    oemBootstrapJob = scope.launch {
                        delay(1_500L)
                        triggerReadOnlyOemBootstrapOnce(out, onLog)
                    }
                }
            }

            DashProtocol.MSG_PING -> {
                if (packet.payload.size >= 4) {
                    val v = ByteBuffer.wrap(packet.payload).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                    sendPacketLocked(out, DashProtocol.MSG_PING_ACK, DashProtocol.encodePing(v))
                }
            }

            DashProtocol.MSG_PING_ACK -> Unit

            DashProtocol.MSG_OVERRIDE_COMPRESSION -> {
                if (packet.payload.size >= 4) {
                    val c = ByteBuffer.wrap(packet.payload).order(ByteOrder.LITTLE_ENDIAN).int
                    if (c != 0) compression = c
                    onLog("TCP <- OverrideCompression($c)")
                }
                sendPacketLocked(out, DashProtocol.MSG_OVERRIDE_COMPRESSION_ACK, DashProtocol.encodeOverrideCompressionAck())
            }

            DashProtocol.MSG_FRAMEBUFFER_UPDATE_REQUEST -> {
                if (packet.payload.size >= 4) {
                    lastScreenId = ByteBuffer.wrap(packet.payload).order(ByteOrder.LITTLE_ENDIAN).int
                }
                _frameRequests.tryEmit(System.nanoTime())
            }

            DashProtocol.MSG_REQUEST -> {
                if (packet.payload.isNotEmpty() && (packet.payload[0].toInt() and 0xFF) == DashProtocol.REQUEST_START_OEM_DATA) {
                    onLog("TCP <- OEM data channel ready")
                    if (enableReadOnlyOem) {
                        scope.launch { triggerReadOnlyOemBootstrapOnce(out, onLog) }
                    }
                }
            }

            DashProtocol.MSG_CLIENT_CUSTOM_DATA -> {
                parseKeyEvent(packet.payload, onLog)?.let { _keyEvents.tryEmit(it) }
            }

            DashProtocol.MSG_CLIENT_STATE -> {
                if (packet.payload.size >= 2) {
                    val stateType = packet.payload[0].toInt() and 0xFF
                    val stateVal = packet.payload[1].toInt() and 0xFF
                    if (stateType == 4) {
                        val visible = stateVal > 0
                        onLog("TFT screen visible=$visible")
                        if (visible && enableReadOnlyOem && autoSyncBikeClock && !clockSyncDoneThisSession.get()) {
                            scope.launch {
                                delay(400L)
                                if (outputStream === out) {
                                    maybeSyncBikeClock(out, onLog, refreshFirst = true)
                                }
                            }
                        }
                    }
                }
            }

            DashProtocol.MSG_OEM_DATA -> {
                parseOemDataEnvelope(packet.payload, onLog)
            }
        }
    }

    private fun startPingLoop() {
        pingJob?.cancel()
        pingJob = scope.launch {
            while (isActive) {
                delay(500L)
                val out = outputStream ?: break
                try {
                    sendPacketLocked(out, DashProtocol.MSG_PING, DashProtocol.encodePing(pingCounter.getAndIncrement()))
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    break
                }
            }
        }
    }

    private fun sendClockAndLauncherState(out: OutputStream) {
        val nowMs = System.currentTimeMillis()
        val utcSec = nowMs / 1000L
        val localSec = (nowMs + TimeZone.getDefault().getOffset(nowMs)) / 1000L
        sendPacketLocked(out, DashProtocol.MSG_SERVER_CUSTOM_DATA, DashProtocol.encodeTimeCustomData(DashProtocol.TIME_UTC, utcSec))
        sendPacketLocked(out, DashProtocol.MSG_SERVER_CUSTOM_DATA, DashProtocol.encodeTimeCustomData(DashProtocol.TIME_LOCAL, localSec))
        lastSentLauncherState = DashProtocol.LAUNCHER_VISIBLE_FIRST
        sendPacketLocked(
            out,
            DashProtocol.MSG_SERVER_STATE,
            DashProtocol.encodeServerState(DashProtocol.SERVER_STATE_LAUNCHER_APP, DashProtocol.LAUNCHER_VISIBLE_FIRST, 0),
        )
    }

    /**
     * Tells the H2 SX dash whether Kawahari is currently showing its top-level map ("home") or a
     * submenu / temporary overlay. On the home screen (`LAUNCHER_VISIBLE_FIRST = 1`), the bike's
     * firmware intercepts the physical Back (`↩`) switch to exit SPIN back to the Kawasaki gauges;
     * on sub-pages (`LAUNCHER_VISIBLE_OTHER = 2`), the bike forwards Back (`keyCode = 14`) to us.
     */
    fun setLauncherHomeShowing(isHome: Boolean) {
        val target = if (isHome) DashProtocol.LAUNCHER_VISIBLE_FIRST else DashProtocol.LAUNCHER_VISIBLE_OTHER
        if (target == lastSentLauncherState) return
        val out = outputStream ?: return
        lastSentLauncherState = target
        scope.launch {
            runCatching {
                sendPacketLocked(
                    out,
                    DashProtocol.MSG_SERVER_STATE,
                    DashProtocol.encodeServerState(DashProtocol.SERVER_STATE_LAUNCHER_APP, target, lastScreenId),
                )
            }
        }
    }

    fun updateAutoSyncBikeClock(enabled: Boolean, onLog: (String) -> Unit = {}) {
        val wasEnabled = autoSyncBikeClock
        autoSyncBikeClock = enabled
        if (enabled && !wasEnabled && _linkStatus.value == LinkStatus.CONNECTED) {
            val out = outputStream ?: return
            scope.launch {
                maybeSyncBikeClock(out, onLog, refreshFirst = lastGeneralSettingsFields == null)
            }
        }
    }

    /**
     * Strict 1-in-flight OEM request-reply scheduler matching Bosch mySPIN timing:
     * waits for each command's reply (or 2.5 s timeout) before sending the next command,
     * reads riding mode/powertrain/KECS & general settings, optionally performs guarded
     * clock-only sync when stationary, and periodically refreshes INFO, STATUS & RIDING_SETTINGS.
     */
    private suspend fun triggerReadOnlyOemBootstrapOnce(out: OutputStream, onLog: (String) -> Unit) {
        if (!oemStarted.compareAndSet(false, true)) return
        try {
            val initialSequence = listOf(
                ReadOnlyOemCommand.START_LIVE_DATA,
                ReadOnlyOemCommand.READ_INFO,
                ReadOnlyOemCommand.READ_STATUS,
                ReadOnlyOemCommand.READ_IDENTITY,
                ReadOnlyOemCommand.READ_SERVICE,
                ReadOnlyOemCommand.READ_RIDING_SETTINGS,
                ReadOnlyOemCommand.READ_GENERAL_SETTINGS,
            )
            for (cmd in initialSequence) {
                sendOemAndAwaitReply(out, cmd)
                delay(150L)
            }
            maybeSyncBikeClock(out, onLog)
            onLog("OEM bootstrap complete")

            // Keep fuel bars, range, battery voltage & riding/KECS setup fresh every 30 s
            while (scope.isActive && outputStream === out) {
                delay(INFO_POLL_INTERVAL_MS)
                if (outputStream !== out) break
                sendOemAndAwaitReply(out, ReadOnlyOemCommand.READ_INFO)
                delay(150L)
                if (outputStream !== out) break
                sendOemAndAwaitReply(out, ReadOnlyOemCommand.READ_STATUS)
                delay(150L)
                if (outputStream !== out) break
                sendOemAndAwaitReply(out, ReadOnlyOemCommand.READ_RIDING_SETTINGS)
                if (autoSyncBikeClock &&
                    !clockSyncDoneThisSession.get() &&
                    clockSyncAttemptsThisSession < MAX_CLOCK_SYNC_ATTEMPTS &&
                    lastTelemetry.wheelSpeedKmh < 3
                ) {
                    delay(150L)
                    if (outputStream !== out) break
                    maybeSyncBikeClock(out, onLog, refreshFirst = true)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
        }
    }

    /**
     * Stationary-only, clock-only sync via SET_GENERAL_SETTINGS (0x000D0000).
     * Never modifies riding settings, units, formats, or shift-lamp RPM.
     */
    private suspend fun maybeSyncBikeClock(
        out: OutputStream,
        onLog: (String) -> Unit,
        refreshFirst: Boolean = false,
    ) {
        if (clockSyncDoneThisSession.get() || clockSyncAttemptsThisSession >= MAX_CLOCK_SYNC_ATTEMPTS) return
        if (!clockSyncInProgress.compareAndSet(false, true)) return
        try {
            if (refreshFirst || lastGeneralSettingsFields == null) {
                sendOemAndAwaitReply(out, ReadOnlyOemCommand.READ_GENERAL_SETTINGS)
                delay(120L)
            }
            val fields = lastGeneralSettingsFields ?: return
            val now = Calendar.getInstance()
            if (!DashProtocol.isValidGeneralSettings(fields)) {
                onLog("Clock sync skipped: GENERAL_SETTINGS fields outside expected bounds ${fields.contentToString()}")
                _bikeInfo.value = _bikeInfo.value.copy(clockSyncStatus = "Skipped (unexpected format)")
                clockSyncDoneThisSession.set(true)
                return
            }
            val differs = DashProtocol.clockDiffersFromPhone(fields, now)
            if (!differs) {
                _bikeInfo.value = _bikeInfo.value.copy(clockSyncStatus = "In sync")
                clockSyncDoneThisSession.set(true)
                return
            }
            if (!autoSyncBikeClock) {
                _bikeInfo.value = _bikeInfo.value.copy(clockSyncStatus = "Differs from phone (auto-sync off)")
                return
            }
            if (lastTelemetry.wheelSpeedKmh >= 3) {
                onLog("Clock sync deferred: bike moving (${lastTelemetry.wheelSpeedKmh} km/h)")
                _bikeInfo.value = _bikeInfo.value.copy(clockSyncStatus = "Waiting for 0 km/h")
                return
            }

            clockSyncAttemptsThisSession++
            val writeEnvelope = DashProtocol.encodeClockOnlyGeneralSettings(fields, Calendar.getInstance()) ?: return
            val ackCmd = oemRequestMutex.lockWithReply(
                expected = intArrayOf(IncomingOemReply.GENERAL_SETTINGS_RESULT),
                send = {
                    lastGeneralSettingsResult = null
                    onLog("Clock sync -> updating H2 SX clock & date to phone time (attempt $clockSyncAttemptsThisSession)")
                    sendPacketLocked(out, DashProtocol.MSG_OEM_DATA, writeEnvelope)
                },
            )

            val resultCode = lastGeneralSettingsResult
            when {
                ackCmd == null -> {
                    onLog("Clock sync: dash did not reply")
                    _bikeInfo.value = _bikeInfo.value.copy(clockSyncStatus = "No reply from dash")
                }
                resultCode == 0 -> {
                    clockSyncDoneThisSession.set(true)
                    delay(350L)
                    sendOemAndAwaitReply(out, ReadOnlyOemCommand.READ_GENERAL_SETTINGS)
                    val verified = lastGeneralSettingsFields?.let { !DashProtocol.clockDiffersFromPhone(it, Calendar.getInstance()) } == true
                    val label = if (verified) "Synced to phone" else "Applied"
                    onLog("Clock sync OK: $label")
                    _bikeInfo.value = _bikeInfo.value.copy(clockSyncStatus = label, lastSyncedAtMs = System.currentTimeMillis())
                }
                resultCode == 1 -> {
                    onLog("Clock sync deferred: dash reported wrong state (code 1), will retry when ready")
                    _bikeInfo.value = _bikeInfo.value.copy(clockSyncStatus = "Waiting for dash ready")
                }
                resultCode == 2 -> {
                    clockSyncDoneThisSession.set(true)
                    onLog("Clock sync rejected: dash reported bad data (code 2)")
                    _bikeInfo.value = _bikeInfo.value.copy(clockSyncStatus = "Rejected (bad data)")
                }
                else -> {
                    onLog("Clock sync finished (code=${resultCode ?: "?"})")
                    _bikeInfo.value = _bikeInfo.value.copy(clockSyncStatus = "Result code ${resultCode ?: "?"}")
                }
            }
        } finally {
            clockSyncInProgress.set(false)
        }
    }

    private suspend fun sendOemAndAwaitReply(out: OutputStream, cmd: ReadOnlyOemCommand): Boolean {
        val expected = expectedRepliesFor(cmd)
        val payload = DashProtocol.encodeOemDataEnvelope(cmd, sequence = 0)
        val replyCmd = oemRequestMutex.lockWithReply(
            expected = expected,
            send = { sendPacketLocked(out, DashProtocol.MSG_OEM_DATA, payload) },
        )
        return replyCmd != null
    }

    private suspend fun kotlinx.coroutines.sync.Mutex.lockWithReply(
        expected: IntArray,
        send: () -> Unit,
    ): Int? {
        lock()
        try {
            val deferred = CompletableDeferred<Int>()
            synchronized(oemReplyLock) {
                oemExpectedReplies = expected
                oemPendingReply = deferred
            }
            send()
            val reply = withTimeoutOrNull(OEM_REPLY_TIMEOUT_MS) { deferred.await() }
            synchronized(oemReplyLock) {
                if (oemPendingReply === deferred) {
                    oemPendingReply = null
                    oemExpectedReplies = IntArray(0)
                }
            }
            return reply
        } finally {
            unlock()
        }
    }

    private fun expectedRepliesFor(cmd: ReadOnlyOemCommand): IntArray = when (cmd) {
        ReadOnlyOemCommand.START_LIVE_DATA -> intArrayOf(cmd.code, IncomingOemReply.LIVE_DATA)
        ReadOnlyOemCommand.STOP_LIVE_DATA -> intArrayOf(cmd.code)
        ReadOnlyOemCommand.START_FAULT_CODES, ReadOnlyOemCommand.STOP_FAULT_CODES -> intArrayOf(cmd.code)
        ReadOnlyOemCommand.READ_INFO -> intArrayOf(IncomingOemReply.INFO)
        ReadOnlyOemCommand.READ_SERVICE -> intArrayOf(IncomingOemReply.SERVICE)
        ReadOnlyOemCommand.READ_STATUS -> intArrayOf(IncomingOemReply.STATUS)
        ReadOnlyOemCommand.READ_GENERAL_SETTINGS -> intArrayOf(IncomingOemReply.GENERAL_SETTINGS, IncomingOemReply.GENERAL_SETTINGS_RESULT)
        ReadOnlyOemCommand.READ_RIDING_SETTINGS -> intArrayOf(IncomingOemReply.RIDING_SETTINGS, IncomingOemReply.RIDING_SETTINGS_ERROR)
        ReadOnlyOemCommand.READ_IDENTITY -> intArrayOf(IncomingOemReply.IDENTITY)
    }

    /**
     * Parses mySPIN 2.0.9 ClientCustomData (67):
     *   u8 kind, u16 action, u16 len, data[len]
     *   kind == 5 -> data[0] = u8 keyCode (12=OK, 14=Back, 30=Up, 31=Down),
     *                action: 1=PRESS, 2=RELEASE, 3=LONG_PRESS, 4=CLICK.
     */
    private fun parseKeyEvent(payload: ByteArray, onLog: (String) -> Unit): RawKeyEvent? {
        if (payload.size < 6) return null
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val kind = buf.get().toInt() and 0xFF
        val actionRaw = buf.short.toInt() and 0xFFFF
        val len = buf.short.toInt() and 0xFFFF
        val avail = buf.remaining().coerceAtMost(len)
        if (avail <= 0) return null

        if (kind == DashProtocol.CUSTOM_STRING) {
            val bytes = ByteArray(avail)
            buf.get(bytes)
            val info = String(bytes, Charsets.UTF_8).trim()
            if (info.isNotBlank()) onLog("Dash info[$actionRaw]: $info")
            return null
        }
        if (kind != DashProtocol.CUSTOM_KEY) return null

        val keyCode = buf.get().toInt() and 0xFF
        val action = when (actionRaw) {
            1 -> KeyAction.PRESS
            2 -> KeyAction.RELEASE
            3 -> KeyAction.LONG_PRESS
            4 -> KeyAction.CLICK
            else -> return null
        }
        return RawKeyEvent(keyCode = keyCode, action = action, receivedAtNs = System.nanoTime())
    }

    /**
     * Unwraps mySPIN OEMData (161) envelope [u32 key][u16 len][inner OEM message],
     * falling back gracefully to raw inner OEM bytes if unwrapped.
     */
    private fun parseOemDataEnvelope(payload: ByteArray, onLog: (String) -> Unit) {
        if (payload.size < 12) return
        val inner = if (payload.size >= 18) {
            val env = ByteBuffer.wrap(payload, 0, 6).order(ByteOrder.LITTLE_ENDIAN)
            env.int // key
            val envLen = env.short.toInt() and 0xFFFF
            if (envLen in 12..(payload.size - 6)) {
                payload.copyOfRange(6, 6 + envLen)
            } else {
                payload
            }
        } else {
            payload
        }
        parseInnerOemMessage(inner, onLog)
    }

    private fun parseInnerOemMessage(data: ByteArray, onLog: (String) -> Unit) {
        if (data.size < 12) return
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = buf.int
        buf.int // sequence
        val declared = buf.int
        val avail = data.size - 12
        val len = if (declared in 0..avail) declared else avail
        val slice = data.copyOfRange(12, 12 + len)
        val now = System.currentTimeMillis()

        when (cmd) {
            IncomingOemReply.LIVE_DATA -> {
                if (len >= 33 * 4) {
                    val lb = ByteBuffer.wrap(slice).order(ByteOrder.LITTLE_ENDIAN)
                    val fields = IntArray(33) { lb.int }
                    val boostTemp = fields[3].takeIf { it in -30..180 }
                    // Reject missing-sensor / sentinel codes (0, 255, 510, >500) on Base H2 SX models without TPMS
                    val tyreFront = fields[4].takeIf { it in 10..500 && it != 255 }
                    val tyreRear = fields[5].takeIf { it in 10..500 && it != 255 }
                    val tyreUnit = fields[32].takeIf { it in 0..2 }
                    DashProtocol.parseLiveData(slice, lastTelemetry, now)?.let { live ->
                        lastTelemetry = live
                        _telemetry.tryEmit(live)
                        val prevProfile = _bikeInfo.value.modelProfile
                        val hasTpmsNow = (tyreFront != null || tyreRear != null)
                        val updatedProfile = if (hasTpmsNow && prevProfile.hasTpms != true) {
                            prevProfile.copy(hasTpms = true)
                        } else {
                            prevProfile
                        }
                        _bikeInfo.value = _bikeInfo.value.copy(
                            odometerKm = live.odometerKm ?: _bikeInfo.value.odometerKm,
                            coolantTempC = live.coolantTempC ?: _bikeInfo.value.coolantTempC,
                            boostTempC = boostTemp ?: _bikeInfo.value.boostTempC,
                            tyreFrontRaw = tyreFront ?: _bikeInfo.value.tyreFrontRaw,
                            tyreRearRaw = tyreRear ?: _bikeInfo.value.tyreRearRaw,
                            tyreUnitCode = tyreUnit ?: _bikeInfo.value.tyreUnitCode,
                            fuelBars = if (live.hasFuelReading) live.fuelBars else _bikeInfo.value.fuelBars,
                            estimatedRangeKm = if (live.hasFuelReading) live.estimatedRangeKm else _bikeInfo.value.estimatedRangeKm,
                            modelProfile = updatedProfile,
                            lastSyncedAtMs = now,
                        )
                    }
                }
            }

            IncomingOemReply.INFO -> {
                // 12 x int32: i0=odometer, i3=avgMileage*0.1, i4/i5=maxLean L/R, i7=range (1023=unknown), i9=fuelBars (0..6)
                if (len >= 40) {
                    val ib = ByteBuffer.wrap(slice).order(ByteOrder.LITTLE_ENDIAN)
                    val ints = IntArray(len / 4) { ib.int }
                    val odo = ints[0].takeIf { it in 1..999_999 }
                    val avgCons = ints[3].takeIf { it in 1..400 }?.let { it * 0.1f }
                    val leanL = ints[4].takeIf { it in 1..75 }
                    val leanR = ints[5].takeIf { it in 1..75 }
                    val range = ints[7].takeIf { it in 1..999 } // 1023 = unknown right after ignition
                    val bars = ints[9].takeIf { it in 0..6 }
                    onLog("OEM INFO: fuel=${bars ?: "?"}/6, range=${range ?: "?"}km, odo=${odo ?: "?"}km")
                    _bikeInfo.value = _bikeInfo.value.copy(
                        odometerKm = odo ?: _bikeInfo.value.odometerKm,
                        maxLeanLeftDeg = leanL ?: _bikeInfo.value.maxLeanLeftDeg,
                        maxLeanRightDeg = leanR ?: _bikeInfo.value.maxLeanRightDeg,
                        fuelBars = bars ?: _bikeInfo.value.fuelBars,
                        estimatedRangeKm = range ?: _bikeInfo.value.estimatedRangeKm,
                        lastSyncedAtMs = now,
                    )
                    if (bars != null || avgCons != null || odo != null || range != null) {
                        lastTelemetry = lastTelemetry.copy(
                            odometerKm = odo ?: lastTelemetry.odometerKm,
                            fuelBars = bars ?: lastTelemetry.fuelBars,
                            hasFuelReading = bars != null || lastTelemetry.hasFuelReading,
                            dashRangeKm = range ?: lastTelemetry.dashRangeKm,
                            avgConsumptionLPer100Km = avgCons ?: lastTelemetry.avgConsumptionLPer100Km,
                            timestampMs = now,
                        )
                        _telemetry.tryEmit(lastTelemetry)
                    }
                }
            }

            IncomingOemReply.RIDING_SETTINGS -> {
                DashProtocol.parseRidingSetup(slice)?.let { setup ->
                    val prevProfile = _bikeInfo.value.modelProfile
                    val trim = DashProtocol.inferTrim(setup, prevProfile.trim)
                    onLog(
                        "OEM RIDING (${trim.name}): mode=${setup.ridingMode ?: "?"}, pwr=${setup.powerMode ?: "?"}, " +
                            "ktrc=${setup.ktrcLevel ?: "?"}, kqs=${setup.kqsEnabled ?: "?"}, " +
                            "kecs=${setup.kecsMode ?: "none"}, preload=${setup.kecsPreload ?: "none"}",
                    )
                    _bikeInfo.value = _bikeInfo.value.copy(
                        ridingSetup = setup,
                        modelProfile = prevProfile.copy(
                            trim = trim,
                            hasKecs = setup.hasKecsData,
                        ),
                        lastSyncedAtMs = now,
                    )
                }
            }

            IncomingOemReply.RIDING_SETTINGS_ERROR -> {
                onLog("OEM RIDING_SETTINGS unavailable on this dash/firmware (len=$len)")
            }

            IncomingOemReply.GENERAL_SETTINGS -> {
                DashProtocol.parseGeneralSettings(slice)?.let { fields ->
                    lastGeneralSettingsFields = fields
                    val clockText = DashProtocol.formatDashClock(fields)
                    val shiftText = DashProtocol.formatShiftLampRpm(fields[DashProtocol.GS_SHIFT_LAMP])
                    val decodedUnits = DashProtocol.parseGeneralSettingsUnits(fields)
                    val inferredMarket = DashProtocol.inferMarketRegion(fields)
                    val clock24h = fields[DashProtocol.GS_CLOCK_FORMAT] != 0
                    onLog(
                        "OEM GENERAL: clock=${clockText ?: "?"}, shift=${shiftText ?: "?"}, " +
                            "units=${decodedUnits?.distance ?: "?"}/${decodedUnits?.fuelEconomy ?: "?"}/${decodedUnits?.temperature ?: "?"}, " +
                            "market=$inferredMarket",
                    )
                    if (decodedUnits != null) {
                        lastTelemetry = lastTelemetry.copy(
                            units = decodedUnits,
                            hasUnitsFromBike = true,
                            timestampMs = now,
                        )
                        _telemetry.tryEmit(lastTelemetry)
                    }
                    val prevProfile = _bikeInfo.value.modelProfile
                    _bikeInfo.value = _bikeInfo.value.copy(
                        dashClockText = clockText ?: _bikeInfo.value.dashClockText,
                        shiftLampRpmText = shiftText ?: _bikeInfo.value.shiftLampRpmText,
                        units = decodedUnits ?: _bikeInfo.value.units,
                        modelProfile = prevProfile.copy(
                            marketRegion = inferredMarket.takeIf { it != io.github.z1d0v.kawahari.core.model.BikeMarketRegion.UNKNOWN }
                                ?: prevProfile.marketRegion,
                            dateFormatCode = fields[DashProtocol.GS_DATE_FORMAT],
                            clock24h = clock24h,
                        ),
                        lastSyncedAtMs = now,
                    )
                }
            }

            IncomingOemReply.GENERAL_SETTINGS_RESULT -> {
                if (len >= 1) {
                    lastGeneralSettingsResult = slice[0].toInt() and 0xFF
                }
            }

            IncomingOemReply.SERVICE -> {
                val statusText = if (slice.all { it == 0.toByte() }) {
                    "No maintenance due"
                } else if (len >= 20) {
                    val sb = ByteBuffer.wrap(slice).order(ByteOrder.LITTLE_ENDIAN)
                    val ints = IntArray(len / 4) { sb.int }
                    val svcDist = ints[4].takeIf { it in 1..100_000 }
                    val oilDist = if (ints.size >= 10) ints[9].takeIf { it in 1..100_000 } else null
                    when {
                        svcDist != null -> "Service due in $svcDist km"
                        oilDist != null -> "Oil change in $oilDist km"
                        else -> "Maintenance data synced"
                    }
                } else {
                    "Maintenance data synced"
                }
                _bikeInfo.value = _bikeInfo.value.copy(
                    serviceReminderText = statusText,
                    lastSyncedAtMs = now,
                )
            }

            IncomingOemReply.STATUS -> {
                // 4 x int32: i0=wheelSpeed, i1=gear, i2=throttle, i3=battery * 0.1 V
                if (len >= 16) {
                    val sb = ByteBuffer.wrap(slice).order(ByteOrder.LITTLE_ENDIAN)
                    val ints = IntArray(4) { sb.int }
                    val battV = ints[3].takeIf { it in 80..170 }?.let { it / 10f }
                    if (battV != null) {
                        lastTelemetry = lastTelemetry.copy(batteryVoltage = battV)
                        _bikeInfo.value = _bikeInfo.value.copy(batteryVoltage = battV, lastSyncedAtMs = now)
                    }
                }
            }

            IncomingOemReply.IDENTITY -> {
                val partNo = DashProtocol.extractPartNumberSafe(slice)
                if (partNo != null) {
                    _bikeInfo.value = _bikeInfo.value.copy(partNumber = partNo, lastSyncedAtMs = now)
                }
            }

            IncomingOemReply.FAULT_CODE -> {
                if (len >= 2) {
                    val code = ByteBuffer.wrap(slice).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
                    if (code > 0) {
                        val updated = (_bikeInfo.value.faultCodes + code).distinct()
                        _bikeInfo.value = _bikeInfo.value.copy(faultCodes = updated, lastSyncedAtMs = now)
                    }
                }
            }
        }

        // Complete pending sequential OEM request AFTER state fields above have been updated
        synchronized(oemReplyLock) {
            if (oemPendingReply != null && cmd in oemExpectedReplies) {
                oemPendingReply?.complete(cmd)
            }
        }
    }

    private fun parseProtocolVersionString(payload: ByteArray): String? {
        if (payload.size < 6) {
            if (payload.size < 4) return null
            val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
            val major = buf.short.toInt() and 0xFFFF
            val minor = buf.short.toInt() and 0xFFFF
            return if (major in 1..9) "$major.$minor" else null
        }
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val major = buf.short.toInt() and 0xFFFF
        val minor = buf.short.toInt() and 0xFFFF
        val rev = buf.short.toInt() and 0xFFFF
        return if (major in 1..9) "$major.$minor.$rev" else null
    }

    companion object {
        private const val READ_TIMEOUT_MS = 15_000
        private const val OEM_REPLY_TIMEOUT_MS = 2_500L
        private const val INFO_POLL_INTERVAL_MS = 30_000L
        private const val MAX_CLOCK_SYNC_ATTEMPTS = 3
    }
}
