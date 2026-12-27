package io.github.z1d0v.kawahari.dash.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/**
 * Slim, razor-sharp two-facet directional chevron (針 katana needle) for the 864x320 H2 SX TFT.
 * Narrow 19x26 px profile with dark + white double keyline so it never looks bulky or fat,
 * stays crisp after fast JPEG encoding, and contrasts cleanly against Day, Night, Sun,
 * and both Blue and Kawasaki Green route lines.
 * Drawn centered at (cx, cy), facing straight UP (heading-up navigation).
 */
internal class MiniH2SxIcon {
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x4A000000
        style = Paint.Style.FILL
    }
    private val darkRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF071018.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 4.6f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val whiteRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val leftFacetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF8FFF54.toInt()
        style = Paint.Style.FILL
    }
    private val rightFacetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF3FB822.toInt()
        style = Paint.Style.FILL
    }
    private val spinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCCFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.1f
        strokeCap = Paint.Cap.ROUND
    }

    private val fullPath = Path()
    private val shadowPath = Path()
    private val leftFacetPath = Path()
    private val rightFacetPath = Path()

    init {
        // Slim swept aero chevron: nose at (0, -14.5), wingtips at (±9.2, 11.5), tail notch at (0, 6.2)
        fullPath.moveTo(0f, -14.5f)
        fullPath.lineTo(9.2f, 11.5f)
        fullPath.lineTo(0f, 6.2f)
        fullPath.lineTo(-9.2f, 11.5f)
        fullPath.close()

        shadowPath.moveTo(0f, -12.0f)
        shadowPath.lineTo(9.8f, 14.0f)
        shadowPath.lineTo(0f, 8.7f)
        shadowPath.lineTo(-9.8f, 14.0f)
        shadowPath.close()

        leftFacetPath.moveTo(0f, -14.5f)
        leftFacetPath.lineTo(0f, 6.2f)
        leftFacetPath.lineTo(-9.2f, 11.5f)
        leftFacetPath.close()

        rightFacetPath.moveTo(0f, -14.5f)
        rightFacetPath.lineTo(9.2f, 11.5f)
        rightFacetPath.lineTo(0f, 6.2f)
        rightFacetPath.close()
    }

    fun draw(canvas: Canvas, cx: Float, cy: Float, scale: Float = 1.0f) {
        canvas.save()
        canvas.translate(cx, cy)
        if (scale != 1.0f) canvas.scale(scale, scale)

        canvas.drawPath(shadowPath, shadowPaint)
        canvas.drawPath(fullPath, darkRimPaint)
        canvas.drawPath(fullPath, whiteRimPaint)
        canvas.drawPath(leftFacetPath, leftFacetPaint)
        canvas.drawPath(rightFacetPath, rightFacetPaint)
        canvas.drawLine(0f, -13.2f, 0f, 5.8f, spinePaint)

        canvas.restore()
    }
}
