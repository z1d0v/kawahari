package io.github.z1d0v.kawahari.dash.link

import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.core.model.RawKeyEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface DashLinkClient {
    val linkStatus: StateFlow<LinkStatus>
    val peerLabel: StateFlow<String?>
    val telemetry: Flow<BikeTelemetry>
    val keyEvents: Flow<RawKeyEvent>
    val frameRequests: Flow<Long>

    fun connectTcp(host: String, port: Int = 7195)
    fun disconnect()

    /**
     * Writes one JPEG FramebufferUpdate(26) packet.
     * Returns System.nanoTime() right after socket flush, or 0L if not connected.
     */
    fun sendFrame(jpegBytes: ByteArray, length: Int = jpegBytes.size): Long
}
