package io.github.z1d0v.kawahari.dash.render

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader

/**
 * Cute, clean, zero-allocation "Chibi Ninja" top-down navigation pointer for the 864x320 H2 SX TFT.
 * Designed with only 5 crisp high-contrast shapes so it stays sharp and charming even at fast
 * motion JPEG compression on both bright Day and dark Night maps.
 * Drawn centered at (cx, cy), facing straight UP (heading-up navigation).
 */
internal class MiniH2SxIcon {
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x58000000
        style = Paint.Style.FILL
    }
    private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 6.2f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0E2408.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.0f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val visorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF101922.toInt()
        style = Paint.Style.FILL
    }
    private val visorGleamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCCFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.0f
        strokeCap = Paint.Cap.ROUND
    }
    private val headlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    private val tailLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF3D2E.toInt()
        style = Paint.Style.FILL
    }

    private val bodyPath = Path()
    private val visorPath = Path()
    private val gleamPath = Path()
    private val beamPath = Path()
    private val rect = RectF()
    private var shadersReady = false

    fun draw(canvas: Canvas, cx: Float, cy: Float, scale: Float = 1.0f) {
        if (!shadersReady) {
            bodyPaint.shader = LinearGradient(
                0f, -22f, 0f, 20f,
                0xFF93FF5C.toInt(),
                0xFF43B526.toInt(),
                Shader.TileMode.CLAMP,
            )
            beamPaint.shader = LinearGradient(
                0f, -19f, 0f, -40f,
                0x4CE8FFE0,
                0x00E8FFE0,
                Shader.TileMode.CLAMP,
            )
            shadersReady = true
        }

        canvas.save()
        canvas.translate(cx, cy)
        if (scale != 1.0f) canvas.scale(scale, scale)

        // 1. Subtle soft forward headlight glow cone
        beamPath.reset()
        beamPath.moveTo(-6f, -19f)
        beamPath.lineTo(-14.5f, -39f)
        beamPath.lineTo(14.5f, -39f)
        beamPath.lineTo(6f, -19f)
        beamPath.close()
        canvas.drawPath(beamPath, beamPaint)

        // 2. Soft floating drop shadow
        rect.set(-16f, -17f, 16f, 23f)
        canvas.drawOval(rect, shadowPaint)

        // 3. Cute plump rounded Chibi Ninja teardrop silhouette (smooth Beziers, zero jagged clutter)
        bodyPath.reset()
        bodyPath.moveTo(0f, -22f)
        bodyPath.cubicTo(8.5f, -21f, 15.5f, -11.5f, 14.5f, -1f)
        bodyPath.cubicTo(13.5f, 10.5f, 7.5f, 18.5f, 0f, 19.5f)
        bodyPath.cubicTo(-7.5f, 18.5f, -13.5f, 10.5f, -14.5f, -1f)
        bodyPath.cubicTo(-15.5f, -11.5f, -8.5f, -21f, 0f, -22f)
        bodyPath.close()

        // Bright white sticker halo -> vibrant glossy Kawasaki Lime fill -> crisp dark rim
        canvas.drawPath(bodyPath, haloPaint)
        canvas.drawPath(bodyPath, bodyPaint)
        canvas.drawPath(bodyPath, outlinePaint)

        // 4. Glossy curved dark Ninja windscreen / helmet visor with cute specular gleam
        visorPath.reset()
        visorPath.moveTo(-9.2f, -4.5f)
        visorPath.cubicTo(-6.5f, -12.5f, 6.5f, -12.5f, 9.2f, -4.5f)
        visorPath.cubicTo(6.0f, -0.5f, -6.0f, -0.5f, -9.2f, -4.5f)
        visorPath.close()
        canvas.drawPath(visorPath, visorPaint)

        gleamPath.reset()
        gleamPath.moveTo(-6.0f, -6.2f)
        gleamPath.quadTo(-2.5f, -9.5f, 1.5f, -9.0f)
        canvas.drawPath(gleamPath, visorGleamPaint)

        // 5. Twin cheerful white LED headlights at the nose & tiny bright red tail LED
        canvas.drawCircle(-4.6f, -14.2f, 2.3f, headlightPaint)
        canvas.drawCircle(4.6f, -14.2f, 2.3f, headlightPaint)

        rect.set(-3.4f, 13.8f, 3.4f, 16.4f)
        canvas.drawRoundRect(rect, 1.3f, 1.3f, tailLightPaint)

        canvas.restore()
    }
}
