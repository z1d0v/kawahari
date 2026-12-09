package io.github.z1d0v.kawahari.dash.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import io.github.z1d0v.kawahari.core.model.RideState

/**
 * Provides the background map layer for the 864x320 (or 864x280) dash viewport.
 * Phase 0.5 plugs in the offscreen MapLibre GL Native surface here without touching HUD or encoder code.
 */
interface MapLayerSource {
    fun drawMap(canvas: Canvas, width: Int, height: Int, state: RideState, palette: DashPalette)
}

/**
 * Zero-allocation vector placeholder map matching the handover mockups for Phase 0 development,
 * fake-dash latency testing, and golden-image UI work before offline PMTiles are loaded.
 */
class MockRoadMapLayer : MapLayerSource {
    private val bgPaint = Paint()
    private val roadMinorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 10f }
    private val roadMajorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 18f }
    private val routeCasingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = DashSpec.COLOR_ROUTE_CASING
        style = Paint.Style.STROKE
        strokeWidth = 22f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val routeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = DashSpec.COLOR_ROUTE_CYAN
        style = Paint.Style.STROKE
        strokeWidth = 14f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val arrowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = DashSpec.COLOR_ROUTE_CYAN
        style = Paint.Style.FILL
    }
    private val arrowStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = DashSpec.COLOR_ROUTE_CASING
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val routePath = Path()
    private val arrowPath = Path()

    override fun drawMap(canvas: Canvas, width: Int, height: Int, state: RideState, palette: DashPalette) {
        bgPaint.color = palette.mapBg
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        roadMinorPaint.color = palette.roadMinor
        roadMajorPaint.color = palette.roadMajor

        val cx = width * 0.50f
        val turnY = height * 0.34f
        val riderY = height * 0.80f

        // Background cross streets
        canvas.drawLine(0f, height * 0.72f, width.toFloat(), height * 0.72f, roadMinorPaint)
        canvas.drawLine(width * 0.84f, 0f, width * 0.84f, height.toFloat(), roadMinorPaint)
        canvas.drawLine(cx, 0f, cx, height.toFloat(), roadMajorPaint)
        canvas.drawLine(cx, turnY, width.toFloat(), turnY, roadMajorPaint)

        // Active route polyline (heading-up with right turn ahead)
        routePath.reset()
        routePath.moveTo(cx, height.toFloat())
        routePath.lineTo(cx, turnY + 18f)
        routePath.quadTo(cx, turnY, cx + 18f, turnY)
        routePath.lineTo(width.toFloat(), turnY)

        canvas.drawPath(routePath, routeCasingPaint)
        canvas.drawPath(routePath, routeFillPaint)

        // Rider position chevron low on screen so more road ahead is visible
        arrowPath.reset()
        arrowPath.moveTo(cx, riderY - 22f)
        arrowPath.lineTo(cx + 16f, riderY + 16f)
        arrowPath.lineTo(cx, riderY + 8f)
        arrowPath.lineTo(cx - 16f, riderY + 16f)
        arrowPath.close()

        canvas.drawPath(arrowPath, arrowFillPaint)
        canvas.drawPath(arrowPath, arrowStrokePaint)
    }
}
