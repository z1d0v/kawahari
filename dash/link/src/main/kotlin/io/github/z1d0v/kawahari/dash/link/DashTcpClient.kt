package io.github.z1d0v.kawahari.dash.link

import io.github.z1d0v.kawahari.core.model.BikeProfileInfo
import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import io.github.z1d0v.kawahari.core.model.KeyAction
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.core.model.RawKeyEvent
import kotlinx.coroutines.CancellationException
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
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Direct TCP session client for mySPIN screen protocol 2.0.9.
 * Works immediately with tools/fake-dash/fake_dash.py over Wi-Fi/adb, and sits directly
 * behind the Bluetooth RFCOMM + Wi-Fi Direct joiner in Phase 4.
 *
 * Enforces TCP_NODELAY to avoid Nagle/delayed-ACK stalls on pull-based frames and handlebar keys.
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

    private var sessionJob: Job? = null
    private var pingJob: Job? = null
    private var oemSequence: Int = 1
    private var lastTelemetry = BikeTelemetry()

    override fun connectTcp(host: String, port: Int) = connectTcp(host, port, enableReadOnlyOem = false)

    fun connectTcp(host: String, port: Int, enableReadOnlyOem: Boolean) {
        disconnect()
        _linkStatus.value = LinkStatus.CONNECTING_TCP
        _peerLabel.value = "$host:$port"

        sessionJob = scope.launch {
            try {
                val sock = Socket().apply {
                    tcpNoDelay = true
                    soTimeout = 15_000
                    connect(InetSocketAddress(host, port), 5_000)
                }
                socket = sock
                val out = sock.getOutputStream()
                outputStream = out
                val input = DataInputStream(BufferedInputStream(sock.getInputStream()))

                // Kick off handshake with Ping(128)
                synchronized(writeLock) {
                    DashProtocol.writePacket(out, DashProtocol.MSG_PING, ByteArray(0))
                }

                pingJob = launch {
                    while (isActive) {
                        delay(500L)
                        synchronized(writeLock) {
                            outputStream?.let { DashProtocol.writePacket(it, DashProtocol.MSG_PING, ByteArray(0)) }
                        }
                    }
                }

                while (isActive) {
                    val packet = DashProtocol.readPacket(input)
                    handlePacket(packet, out, enableReadOnlyOem)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Connection closed or failed; status cleaned up in finally
            } finally {
                closeSocket()
                _linkStatus.value = LinkStatus.DISCONNECTED
            }
        }
    }

    override fun disconnect() {
        pingJob?.cancel()
        pingJob = null
        sessionJob?.cancel()
        sessionJob = null
        closeSocket()
        _linkStatus.value = LinkStatus.DISCONNECTED
    }

    override fun sendFrame(jpegBytes: ByteArray, length: Int): Long {
        val out = outputStream ?: return 0L
        return try {
            synchronized(writeLock) {
                DashProtocol.writePacket(out, DashProtocol.MSG_FRAMEBUFFER_UPDATE, jpegBytes, 0, length)
            }
            System.nanoTime()
        } catch (_: Exception) {
            0L
        }
    }

    private fun handlePacket(packet: DashProtocol.Packet, out: OutputStream, enableReadOnlyOem: Boolean) {
        when (packet.type) {
            DashProtocol.MSG_CLIENT_PROTOCOL_VERSION -> {
                val ver = parseProtocolVersionString(packet.payload) ?: "2.0.9"
                _bikeInfo.value = _bikeInfo.value.copy(
                    mySpinProtocolVersion = ver,
                    lastSyncedAtMs = System.currentTimeMillis(),
                )
                synchronized(writeLock) {
                    DashProtocol.writePacket(out, DashProtocol.MSG_SERVER_PROTOCOL_ACK, ByteArray(0))
                }
            }
            DashProtocol.MSG_CLIENT_INIT -> {
                parseDashModelSafe(packet.payload)?.let { model ->
                    _bikeInfo.value = _bikeInfo.value.copy(
                        dashModel = model,
                        lastSyncedAtMs = System.currentTimeMillis(),
                    )
                }
                synchronized(writeLock) {
                    DashProtocol.writePacket(out, DashProtocol.MSG_SERVER_INIT_ACK, ByteArray(0))
                    DashProtocol.writePacket(out, DashProtocol.MSG_SERVER_INIT, ByteArray(0))
                    DashProtocol.writePacket(out, DashProtocol.MSG_SERVER_INIT_DONE, ByteArray(0))
                }
            }
            DashProtocol.MSG_CLIENT_INIT_DONE -> {
                _linkStatus.value = LinkStatus.CONNECTED
                if (enableReadOnlyOem) {
                    // Paced >= 100 ms apart per mySPIN protocol rules; STRICTLY READ-ONLY opcodes!
                    scope.launch {
                        sendReadOnlyOemBootstrap(out)
                    }
                }
            }
            DashProtocol.MSG_FRAMEBUFFER_UPDATE_REQUEST -> {
                _frameRequests.tryEmit(System.nanoTime())
            }
            DashProtocol.MSG_CLIENT_CUSTOM_DATA -> {
                parseKeyEvent(packet.payload)?.let { _keyEvents.tryEmit(it) }
            }
            DashProtocol.MSG_OEM_DATA -> {
                parseOemData(packet.payload)
            }
        }
    }

    private suspend fun sendReadOnlyOemBootstrap(out: OutputStream) {
        try {
            // Request(162, type 6) opens OEM data sub-channel
            synchronized(writeLock) {
                DashProtocol.writePacket(out, DashProtocol.MSG_REQUEST, byteArrayOf(6))
            }
            delay(150L)
            for (cmd in listOf(
                ReadOnlyOemCommand.START_LIVE_DATA,
                ReadOnlyOemCommand.READ_INFO,
                ReadOnlyOemCommand.READ_SERVICE,
                ReadOnlyOemCommand.READ_STATUS,
                ReadOnlyOemCommand.READ_GENERAL_SETTINGS,
                ReadOnlyOemCommand.READ_IDENTITY,
            )) {
                val payload = DashProtocol.encodeReadOnlyOemCommand(cmd, oemSequence++)
                synchronized(writeLock) {
                    DashProtocol.writePacket(out, DashProtocol.MSG_OEM_DATA, payload)
                }
                delay(150L)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
        }
    }

    private fun parseKeyEvent(payload: ByteArray): RawKeyEvent? {
        if (payload.size < 9) return null
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val kind = buf.get().toInt() and 0xFF
        if (kind != 5) return null
        val keyCode = buf.int
        val actionRaw = buf.int
        val action = when (actionRaw) {
            0 -> KeyAction.PRESS
            1 -> KeyAction.RELEASE
            2 -> KeyAction.CLICK
            else -> KeyAction.LONG_PRESS
        }
        return RawKeyEvent(keyCode = keyCode, action = action, receivedAtNs = System.nanoTime())
    }

    private fun parseOemData(payload: ByteArray) {
        if (payload.size < 12) return
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = buf.int
        buf.int // sequence
        val len = buf.int
        if (len < 0 || payload.size < 12 + len) return
        val slice = payload.copyOfRange(12, 12 + len)
        val now = System.currentTimeMillis()

        when (cmd) {
            IncomingOemReply.LIVE_DATA -> {
                if (len >= 33 * 4) {
                    DashProtocol.parseLiveData(slice, lastTelemetry, now)?.let { live ->
                        lastTelemetry = live
                        _telemetry.tryEmit(live)
                        _bikeInfo.value = _bikeInfo.value.copy(
                            odometerKm = live.odometerKm ?: _bikeInfo.value.odometerKm,
                            coolantTempC = live.coolantTempC ?: _bikeInfo.value.coolantTempC,
                            fuelBars = live.fuelBars,
                            estimatedRangeKm = live.estimatedRangeKm,
                            lastSyncedAtMs = now,
                        )
                    }
                }
            }
            IncomingOemReply.INFO -> {
                if (len >= 8) {
                    val ib = ByteBuffer.wrap(slice).order(ByteOrder.LITTLE_ENDIAN)
                    val odo = ib.int.takeIf { it in 1..999_999 }
                    _bikeInfo.value = _bikeInfo.value.copy(
                        odometerKm = odo ?: _bikeInfo.value.odometerKm,
                        lastSyncedAtMs = now,
                    )
                }
            }
            IncomingOemReply.SERVICE -> {
                val statusText = if (slice.all { it == 0.toByte() }) {
                    "No maintenance due"
                } else if (len >= 4) {
                    val sb = ByteBuffer.wrap(slice).order(ByteOrder.LITTLE_ENDIAN)
                    val kmVal = sb.int
                    if (kmVal in 1..100_000) "Service interval: $kmVal km" else "Maintenance data synced"
                } else {
                    "Maintenance data synced"
                }
                _bikeInfo.value = _bikeInfo.value.copy(
                    serviceReminderText = statusText,
                    lastSyncedAtMs = now,
                )
            }
            IncomingOemReply.STATUS -> {
                // Status includes battery voltage in tenths of a volt in Kawasaki OEM frames
                if (len >= 16) {
                    val sb = ByteBuffer.wrap(slice).order(ByteOrder.LITTLE_ENDIAN)
                    val vals = IntArray(len / 4) { sb.int }
                    val battRaw = vals.firstOrNull { it in 90..165 }
                    val battV = battRaw?.let { it / 10f }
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
    }

    private fun parseProtocolVersionString(payload: ByteArray): String? {
        if (payload.size < 4) return null
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val major = buf.short.toInt() and 0xFFFF
        val minor = buf.short.toInt() and 0xFFFF
        return if (major in 1..9) "$major.$minor" else null
    }

    private fun parseDashModelSafe(payload: ByteArray): String? {
        val ascii = payload.map { b ->
            val c = b.toInt() and 0xFF
            if (c in 32..126) c.toChar() else ' '
        }.joinToString("")
        return Regex("""ICC_[A-Za-z0-9_]+|KAWASAKI[A-Za-z0-9_\- ]*""").find(ascii)?.value?.trim()
    }

    private fun closeSocket() {
        outputStream = null
        try {
            socket?.close()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
        }
        socket = null
    }
}
