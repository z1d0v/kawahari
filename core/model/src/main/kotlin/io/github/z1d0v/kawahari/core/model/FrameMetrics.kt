package io.github.z1d0v.kawahari.core.model

/**
 * Monotonic nanosecond timestamps for end-to-end latency profiling.
 */
data class FrameMetrics(
    val frameNumber: Long = 0L,
    val keyRxNs: Long = 0L,
    val renderStartNs: Long = 0L,
    val renderEndNs: Long = 0L,
    val encodeEndNs: Long = 0L,
    val tcpWriteEndNs: Long = 0L,
    val jpegBytes: Int = 0,
    val fps: Float = 0f,
) {
    val renderMs: Float
        get() = (renderEndNs - renderStartNs).coerceAtLeast(0L) / 1_000_000f

    val encodeMs: Float
        get() = (encodeEndNs - renderEndNs).coerceAtLeast(0L) / 1_000_000f

    val keyToWriteMs: Float?
        get() = if (keyRxNs > 0L && tcpWriteEndNs >= keyRxNs) {
            (tcpWriteEndNs - keyRxNs) / 1_000_000f
        } else {
            null
        }
}
