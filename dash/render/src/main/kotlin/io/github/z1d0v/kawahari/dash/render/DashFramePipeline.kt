package io.github.z1d0v.kawahari.dash.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.HandlerThread
import io.github.z1d0v.kawahari.core.model.DashScreen
import io.github.z1d0v.kawahari.core.model.DirtyFlags
import io.github.z1d0v.kawahari.core.model.FrameMetrics
import io.github.z1d0v.kawahari.core.model.RideState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * Uncapped 60 FPS, VSYNC-free, 2-stage pipelined offscreen 864x320 render + JPEG encode/TX engine.
 *
 * Architecture:
 * - Stage 1 (`kawahari-dash-render`): composites MapLibre + Canvas HUD into ping-pong double-buffered
 *   864x320 Bitmaps with zero per-frame heap allocation.
 * - Stage 2 (`kawahari-dash-tx`): runs JPEG compression (motion-adaptive quality: 62 while moving
 *   for minimal bike-side decode latency, 80 when stationary for razor-sharp labels) and TCP writes
 *   in parallel while Stage 1 pre-composites the next frame in the alternate buffer.
 * - Strict Bosch mySPIN pull discipline: answers every dash FramebufferUpdateRequest immediately
 *   (0 ms Canvas wait when pre-composited), holds idle requests up to 1 s keepalive, and kicks off
 *   once after 3 s if the dash waits silently on connect.
 */
class DashFramePipeline(
    private val renderer: DashCanvasRenderer = DashCanvasRenderer(),
    private val encoder: FrameEncoder = FrameEncoder(),
    private val onEncodedFrame: (jpeg: ByteArray, length: Int) -> Long = { _, _ -> 0L },
    private val onActiveChanged: (Boolean) -> Unit = {},
    private val onStreamTelemetry: (String) -> Unit = {},
) {
    private val renderThread = HandlerThread("kawahari-dash-render").apply { start() }
    private val renderHandler = Handler(renderThread.looper)

    private val txThread = HandlerThread("kawahari-dash-tx").apply { start() }
    private val txHandler = Handler(txThread.looper)

    // Ping-pong double-buffered 864x320 Bitmaps (zero per-frame GC allocation)
    private val buffers = arrayOf(
        Bitmap.createBitmap(DashSpec.WIDTH, DashSpec.HEIGHT, Bitmap.Config.ARGB_8888),
        Bitmap.createBitmap(DashSpec.WIDTH, DashSpec.HEIGHT, Bitmap.Config.ARGB_8888),
    )
    private val canvases = arrayOf(Canvas(buffers[0]), Canvas(buffers[1]))

    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap

    private val _metrics = MutableStateFlow(FrameMetrics())
    val metrics: StateFlow<FrameMetrics> = _metrics

    // All mutable state below is touched exclusively on renderThread
    private var latestState: RideState = RideState()
    private var dirtyMask: Int = DirtyFlags.ALL
    private var pendingDashRequest: Boolean = false
    private var dashConnected: Boolean = false
    private var previewVisible: Boolean = false
    private var wasActive: Boolean = false
    private var txBusy: Boolean = false
    private var renderBufferIdx: Int = 0
    private var preRenderedReady: Boolean = false
    private var preRenderedStartNs: Long = 0L
    private var preRenderedEndNs: Long = 0L
    private var preRenderedQuality: Int = DashSpec.JPEG_QUALITY_MAP_STATIC
    private var pendingKeyRxNs: Long = 0L
    private var frameCounter: Long = 0L
    private var lastFrameSentNs: Long = 0L
    private var lastPreviewPublishNs: Long = 0L
    private var fpsWindowStartNs: Long = System.nanoTime()
    private var fpsWindowFrames: Int = 0
    private var currentFps: Float = 0f

    // 5-second Connection Log stream telemetry accumulator (renderThread only)
    private var logWindowStartNs: Long = System.nanoTime()
    private var logWindowFrames: Int = 0
    private var logWindowBytes: Long = 0L
    private var logWindowEncodeNs: Long = 0L

    private val keepaliveRunnable = Runnable {
        if (dashConnected && pendingDashRequest && !txBusy) {
            dispatchDashFrame(forceKeepalive = true)
        }
    }

    private val kickoffRunnable = Runnable {
        if (dashConnected && !pendingDashRequest && !txBusy) {
            val now = System.nanoTime()
            if (lastFrameSentNs == 0L || (now - lastFrameSentNs) >= 3_000_000_000L) {
                pendingDashRequest = true
                dirtyMask = dirtyMask or DirtyFlags.ALL
                dispatchDashFrame(forceKeepalive = true)
            }
        }
    }

    private fun updateActiveState() {
        val nowActive = previewVisible || dashConnected
        if (nowActive != wasActive) {
            wasActive = nowActive
            onActiveChanged(nowActive)
        }
    }

    fun setDashConnected(connected: Boolean) {
        renderHandler.post {
            if (dashConnected == connected) return@post
            dashConnected = connected
            renderHandler.removeCallbacks(kickoffRunnable)
            renderHandler.removeCallbacks(keepaliveRunnable)
            if (connected) {
                dirtyMask = dirtyMask or DirtyFlags.ALL
                preRenderedReady = false
                logWindowStartNs = System.nanoTime()
                logWindowFrames = 0
                logWindowBytes = 0L
                logWindowEncodeNs = 0L
                if (pendingDashRequest && !txBusy) {
                    dispatchDashFrame(forceKeepalive = true)
                } else {
                    renderHandler.postDelayed(kickoffRunnable, 3_000L)
                }
            } else {
                pendingDashRequest = false
                preRenderedReady = false
            }
            updateActiveState()
        }
    }

    fun setPreviewVisible(visible: Boolean) {
        renderHandler.post {
            if (previewVisible == visible) return@post
            previewVisible = visible
            updateActiveState()
            if (visible) {
                dirtyMask = dirtyMask or DirtyFlags.ALL
                renderForPreviewIfNeeded(force = true)
            }
        }
    }

    fun submitState(state: RideState, dirtyFlags: Int, keyRxNs: Long = 0L) {
        renderHandler.post {
            latestState = state
            dirtyMask = dirtyMask or dirtyFlags
            if (keyRxNs > 0L) {
                pendingKeyRxNs = keyRxNs
            }
            onContentDirty()
        }
    }

    fun notifyMapFrameReady() {
        renderHandler.post {
            dirtyMask = dirtyMask or DirtyFlags.MAP
            onContentDirty()
        }
    }

    fun onDashFrameRequest() {
        renderHandler.post {
            pendingDashRequest = true
            renderHandler.removeCallbacks(keepaliveRunnable)
            if (txBusy) return@post
            val now = System.nanoTime()
            val elapsedNs = if (lastFrameSentNs == 0L) 1_000_000_000L else (now - lastFrameSentNs)
            if (preRenderedReady || dirtyMask != DirtyFlags.NONE || elapsedNs >= 1_000_000_000L) {
                dispatchDashFrame(forceKeepalive = elapsedNs >= 1_000_000_000L)
            } else {
                val remainMs = ((1_000_000_000L - elapsedNs) / 1_000_000L).coerceIn(16L, 1_000L)
                renderHandler.postDelayed(keepaliveRunnable, remainMs)
            }
        }
    }

    fun release() {
        renderHandler.removeCallbacksAndMessages(null)
        txHandler.removeCallbacksAndMessages(null)
        renderThread.quitSafely()
        txThread.quitSafely()
    }

    private fun onContentDirty() {
        if (pendingDashRequest && !txBusy) {
            dispatchDashFrame(forceKeepalive = false)
        } else if (txBusy && dashConnected) {
            // Stage 1 runs in parallel with Stage 2: pre-composite the next frame in the alternate buffer
            // so the very next FramebufferUpdateRequest is answered with 0 ms Canvas wait!
            renderIntoBackBuffer(publishPreview = previewVisible)
            preRenderedReady = true
            dirtyMask = DirtyFlags.NONE
        } else if (previewVisible) {
            renderForPreviewIfNeeded(force = false)
        }
    }

    private fun renderForPreviewIfNeeded(force: Boolean) {
        if (!previewVisible) return
        val now = System.nanoTime()
        if (!force && (now - lastPreviewPublishNs) < PREVIEW_MIN_INTERVAL_NS) return
        if (!force && dirtyMask == DirtyFlags.NONE) return
        renderIntoBackBuffer(publishPreview = true)
        dirtyMask = DirtyFlags.NONE
    }

    private fun renderIntoBackBuffer(publishPreview: Boolean) {
        val state = latestState
        val startNs = System.nanoTime()
        renderer.render(canvases[renderBufferIdx], state)
        val endNs = System.nanoTime()

        preRenderedStartNs = startNs
        preRenderedEndNs = endNs
        preRenderedQuality = selectJpegQuality(state)

        if (publishPreview && (endNs - lastPreviewPublishNs >= PREVIEW_MIN_INTERVAL_NS || _previewBitmap.value == null)) {
            lastPreviewPublishNs = endNs
            _previewBitmap.value = buffers[renderBufferIdx].copy(Bitmap.Config.ARGB_8888, false)
        }
    }

    private fun dispatchDashFrame(forceKeepalive: Boolean) {
        if (txBusy || !pendingDashRequest) return
        if (!preRenderedReady && dirtyMask == DirtyFlags.NONE && !forceKeepalive) return

        if (!preRenderedReady || dirtyMask != DirtyFlags.NONE) {
            renderIntoBackBuffer(publishPreview = previewVisible)
        }

        val sendIdx = renderBufferIdx
        val sendBitmap = buffers[sendIdx]
        val quality = preRenderedQuality
        val rStartNs = preRenderedStartNs
        val rEndNs = preRenderedEndNs
        val keyRx = pendingKeyRxNs

        // Flip ownership of sendIdx to Stage 2 (Encode/TX) and switch Stage 1 to alternate buffer
        txBusy = true
        pendingDashRequest = false
        preRenderedReady = false
        dirtyMask = DirtyFlags.NONE
        pendingKeyRxNs = 0L
        renderBufferIdx = 1 - sendIdx
        renderHandler.removeCallbacks(keepaliveRunnable)

        txHandler.post {
            val encodeStartNs = System.nanoTime()
            val encoded = encoder.encode(sendBitmap, quality)
            val encodeNs = encoded.encodeEndNs - encodeStartNs
            val tcpEndNs = onEncodedFrame(encoded.buffer, encoded.length)
            val sentNs = if (tcpEndNs > 0L) tcpEndNs else encoded.encodeEndNs

            renderHandler.post {
                onTxComplete(
                    renderStartNs = rStartNs,
                    renderEndNs = rEndNs,
                    encodeEndNs = encoded.encodeEndNs,
                    encodeNs = encodeNs,
                    tcpWriteEndNs = tcpEndNs,
                    sentNs = sentNs,
                    jpegBytes = encoded.length,
                    quality = quality,
                    keyRxNs = keyRx,
                )
            }
        }
    }

    private fun onTxComplete(
        renderStartNs: Long,
        renderEndNs: Long,
        encodeEndNs: Long,
        encodeNs: Long,
        tcpWriteEndNs: Long,
        sentNs: Long,
        jpegBytes: Int,
        quality: Int,
        keyRxNs: Long,
    ) {
        txBusy = false
        lastFrameSentNs = sentNs
        frameCounter++
        fpsWindowFrames++

        val now = System.nanoTime()
        val elapsedNs = now - fpsWindowStartNs
        if (elapsedNs >= 1_000_000_000L) {
            currentFps = fpsWindowFrames * 1_000_000_000f / elapsedNs
            fpsWindowFrames = 0
            fpsWindowStartNs = now
        }

        // Accumulate 5-second diagnostic stream metrics for Cockpit Connection Log
        if (dashConnected && jpegBytes > 0) {
            logWindowFrames++
            logWindowBytes += jpegBytes
            logWindowEncodeNs += encodeNs
            val logElapsedNs = now - logWindowStartNs
            if (logElapsedNs >= STREAM_LOG_INTERVAL_NS && logWindowFrames > 0) {
                val avgFps = logWindowFrames * 1_000_000_000f / logElapsedNs
                val avgKb = (logWindowBytes / logWindowFrames) / 1024L
                val avgEncMs = (logWindowEncodeNs / logWindowFrames) / 1_000_000f
                onStreamTelemetry(
                    String.format(
                        Locale.US,
                        "TFT stream: %.1f fps · %d KB avg JPEG (q=%d) · %.1f ms enc",
                        avgFps,
                        avgKb,
                        quality,
                        avgEncMs,
                    ),
                )
                logWindowStartNs = now
                logWindowFrames = 0
                logWindowBytes = 0L
                logWindowEncodeNs = 0L
            }
        }

        _metrics.value = FrameMetrics(
            frameNumber = frameCounter,
            keyRxNs = keyRxNs,
            renderStartNs = renderStartNs,
            renderEndNs = renderEndNs,
            encodeEndNs = encodeEndNs,
            tcpWriteEndNs = tcpWriteEndNs,
            jpegBytes = jpegBytes,
            fps = currentFps,
        )

        // If the bike already sent the next FramebufferUpdateRequest while TX was finishing, answer immediately!
        if (dashConnected && pendingDashRequest) {
            if (preRenderedReady || dirtyMask != DirtyFlags.NONE) {
                dispatchDashFrame(forceKeepalive = false)
            } else {
                renderHandler.removeCallbacks(keepaliveRunnable)
                renderHandler.postDelayed(keepaliveRunnable, 1_000L)
            }
        }
    }

    companion object {
        private const val PREVIEW_MIN_INTERVAL_NS = 33_000_000L // Cap Compose phone preview at 30 Hz
        private const val STREAM_LOG_INTERVAL_NS = 5_000_000_000L

        internal fun selectJpegQuality(state: RideState): Int {
            if (state.menu.screen != DashScreen.GUIDANCE) return DashSpec.JPEG_QUALITY_MENU
            val speedKmh = if (state.bike.timestampMs > 0L) {
                state.bike.wheelSpeedKmh.toFloat()
            } else {
                (state.nav.currentLocation?.speedMps ?: 0f) * 3.6f
            }
            return if (speedKmh >= 3.0f) {
                DashSpec.JPEG_QUALITY_MAP_MOTION
            } else {
                DashSpec.JPEG_QUALITY_MAP_STATIC
            }
        }
    }
}
