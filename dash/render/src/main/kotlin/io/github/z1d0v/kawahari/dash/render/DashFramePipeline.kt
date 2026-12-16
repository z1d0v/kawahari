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

/**
 * VSYNC-free, single-threaded offscreen 864x320 render + JPEG encode pipeline.
 *
 * Key design choices:
 * - Runs on a dedicated HandlerThread (never waits on Android Choreographer, so it keeps running locked).
 * - Reuses ONE 864x320 Bitmap + ONE JPEG buffer (zero per-frame heap churn).
 * - Implements the "parked request" rule: on menu screens, no periodic ticks steal the dash's pending
 *   FramebufferUpdateRequest, so handlebar presses answer immediately on the waiting request.
 */
class DashFramePipeline(
    private val renderer: DashCanvasRenderer = DashCanvasRenderer(),
    private val encoder: FrameEncoder = FrameEncoder(),
    private val onEncodedFrame: (jpeg: ByteArray, length: Int) -> Long = { _, _ -> 0L },
) {
    private val thread = HandlerThread("kawahari-dash-render").apply { start() }
    private val handler = Handler(thread.looper)

    private val workBitmap = Bitmap.createBitmap(DashSpec.WIDTH, DashSpec.HEIGHT, Bitmap.Config.ARGB_8888)
    private val workCanvas = Canvas(workBitmap)

    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap

    private val _metrics = MutableStateFlow(FrameMetrics())
    val metrics: StateFlow<FrameMetrics> = _metrics

    private var latestState: RideState = RideState()
    private var dirtyMask: Int = DirtyFlags.ALL
    private var pendingDashRequest: Boolean = false
    private var previewVisible: Boolean = false
    private var pendingKeyRxNs: Long = 0L
    private var frameCounter: Long = 0L
    private var lastFrameSentNs: Long = 0L
    private var fpsWindowStartNs: Long = System.nanoTime()
    private var fpsWindowFrames: Int = 0
    private var currentFps: Float = 0f

    fun setPreviewVisible(visible: Boolean) {
        handler.post {
            if (previewVisible == visible) return@post
            previewVisible = visible
            if (visible) {
                dirtyMask = dirtyMask or DirtyFlags.ALL
                maybeRender(forcePreview = true)
            }
        }
    }

    fun submitState(state: RideState, dirtyFlags: Int, keyRxNs: Long = 0L) {
        handler.post {
            latestState = state
            dirtyMask = dirtyMask or dirtyFlags
            if (keyRxNs > 0L) {
                pendingKeyRxNs = keyRxNs
            }
            if (pendingDashRequest || previewVisible) {
                maybeRender(forcePreview = previewVisible)
            }
        }
    }

    fun notifyMapFrameReady() {
        handler.post {
            dirtyMask = dirtyMask or DirtyFlags.MAP
            if (pendingDashRequest || previewVisible) {
                maybeRender(forcePreview = previewVisible)
            }
        }
    }

    fun onDashFrameRequest() {
        handler.post {
            pendingDashRequest = true
            // Answer immediately if dirty, or if 1 s keepalive elapsed while connected.
            val now = System.nanoTime()
            val keepaliveDue = lastFrameSentNs == 0L || (now - lastFrameSentNs) >= 1_000_000_000L
            if (dirtyMask != DirtyFlags.NONE || keepaliveDue) {
                maybeRender(forcePreview = false)
            }
        }
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        thread.quitSafely()
    }

    private fun maybeRender(forcePreview: Boolean) {
        val state = latestState
        val isMenu = state.menu.screen != DashScreen.GUIDANCE
        val shouldTransmit = pendingDashRequest
        val shouldPreview = previewVisible && forcePreview
        if (!shouldTransmit && !shouldPreview) return
        if (dirtyMask == DirtyFlags.NONE && !shouldTransmit) return

        val renderStartNs = System.nanoTime()
        renderer.render(workCanvas, state)
        val renderEndNs = System.nanoTime()

        // Publish immutable snapshot copy ONLY while the Cockpit preview is actually visible
        if (previewVisible) {
            _previewBitmap.value = workBitmap.copy(Bitmap.Config.ARGB_8888, false)
        }

        // Only run JPEG compression when the bike dash is actively requesting a frame
        var encodeEndNs = renderEndNs
        var encodedBytes = 0
        var tcpWriteEndNs = 0L
        if (shouldTransmit) {
            val quality = if (isMenu) DashSpec.JPEG_QUALITY_MENU else DashSpec.JPEG_QUALITY_MAP
            val encoded = encoder.encode(workBitmap, quality)
            encodeEndNs = encoded.encodeEndNs
            encodedBytes = encoded.length
            tcpWriteEndNs = onEncodedFrame(encoded.buffer, encoded.length)
            pendingDashRequest = false
            lastFrameSentNs = if (tcpWriteEndNs > 0L) tcpWriteEndNs else encoded.encodeEndNs
        }

        frameCounter++
        fpsWindowFrames++
        val elapsedNs = renderEndNs - fpsWindowStartNs
        if (elapsedNs >= 1_000_000_000L) {
            currentFps = fpsWindowFrames * 1_000_000_000f / elapsedNs
            fpsWindowFrames = 0
            fpsWindowStartNs = renderEndNs
        }

        _metrics.value = FrameMetrics(
            frameNumber = frameCounter,
            keyRxNs = pendingKeyRxNs,
            renderStartNs = renderStartNs,
            renderEndNs = renderEndNs,
            encodeEndNs = encodeEndNs,
            tcpWriteEndNs = tcpWriteEndNs,
            jpegBytes = encodedBytes,
            fps = currentFps,
        )

        dirtyMask = DirtyFlags.NONE
        pendingKeyRxNs = 0L
    }
}
