package io.github.z1d0v.kawahari.dash.render

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

/**
 * Reusable JPEG encoder with zero per-frame byte-array allocations.
 * Must be called from a single dedicated encoder/render thread.
 */
class FrameEncoder(initialCapacityBytes: Int = 96 * 1024) {

    private class ExposedByteArrayOutputStream(size: Int) : ByteArrayOutputStream(size) {
        fun rawBuffer(): ByteArray = buf
        fun rawSize(): Int = count
    }

    data class EncodedFrame(
        val buffer: ByteArray,
        val length: Int,
        val encodeEndNs: Long,
    )

    private val stream = ExposedByteArrayOutputStream(initialCapacityBytes)

    fun encode(bitmap: Bitmap, quality: Int): EncodedFrame {
        stream.reset()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        return EncodedFrame(
            buffer = stream.rawBuffer(),
            length = stream.rawSize(),
            encodeEndNs = System.nanoTime(),
        )
    }
}
