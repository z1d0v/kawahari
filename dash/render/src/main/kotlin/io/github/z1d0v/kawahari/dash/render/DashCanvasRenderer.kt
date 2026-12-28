package io.github.z1d0v.kawahari.dash.render

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import io.github.z1d0v.kawahari.core.model.ArrivalMenuItem
import io.github.z1d0v.kawahari.core.model.CurveDirection
import io.github.z1d0v.kawahari.core.model.CurveSeverity
import io.github.z1d0v.kawahari.core.model.CurveWarning
import io.github.z1d0v.kawahari.core.model.DashChromeMode
import io.github.z1d0v.kawahari.core.model.DashCopy
import io.github.z1d0v.kawahari.core.model.DashScreen
import io.github.z1d0v.kawahari.core.model.DashStrings
import io.github.z1d0v.kawahari.core.model.DashThemeMode
import io.github.z1d0v.kawahari.core.model.DisplayUnits
import io.github.z1d0v.kawahari.core.model.HazardType
import io.github.z1d0v.kawahari.core.model.Maneuver
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.QuickActionItem
import io.github.z1d0v.kawahari.core.model.QuickLoopRow
import io.github.z1d0v.kawahari.core.model.ReadyMenuItem
import io.github.z1d0v.kawahari.core.model.RideState
import io.github.z1d0v.kawahari.core.model.UnitFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Flagship, allocation-free Canvas renderer for the 864x320 H2 SX TFT frame.
 * Uses bundled Barlow Condensed motorsport typography + crisp thick vector icons designed
 * to survive JPEG compression at ~6.1 px/mm in direct sunlight.
 */
class DashCanvasRenderer(
    private val mapLayer: MapLayerSource = MockRoadMapLayer(),
    context: Context? = null,
) {
    private val rect = RectF()
    private val clipPath = Path()
    private val arrowPath = Path()
    private val clockFormat = SimpleDateFormat("HH:mm", Locale.US)
    private val clockDate = Date()

    private val boldTypeface: Typeface = context?.let {
        runCatching { Typeface.createFromAsset(it.assets, "fonts/barlow_condensed_bold.ttf") }.getOrNull()
    } ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

    private val semiBoldTypeface: Typeface = context?.let {
        runCatching { Typeface.createFromAsset(it.assets, "fonts/barlow_condensed_semibold.ttf") }.getOrNull()
    } ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

    private val regularTypeface: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    private val cjkBoldTypeface: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = boldTypeface }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = semiBoldTypeface }
    private val menuTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = regularTypeface }
    private val menuSubTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = regularTypeface }

    fun render(canvas: Canvas, state: RideState) {
        val palette = DashPalette.forTheme(state.resolvedTheme)
        val copy = DashStrings.forLanguage(state.language)
        val isCjk = state.language.resolve().isCjk
        // Barlow Condensed covers Latin cleanly; switch to system sans-serif for CJK labels so Japanese glyphs render crisply
        textPaint.typeface = if (isCjk) cjkBoldTypeface else boldTypeface
        subTextPaint.typeface = if (isCjk) regularTypeface else semiBoldTypeface
        when (state.menu.screen) {
            DashScreen.GUIDANCE -> renderGuidance(canvas, state, palette, copy)
            DashScreen.READY -> renderReadyMenu(canvas, state, palette, copy)
            DashScreen.QUICK_LOOP -> renderQuickLoopMenu(canvas, state, palette, copy)
            DashScreen.QUICK_ACTIONS -> renderQuickActionsMenu(canvas, state, palette, copy)
            DashScreen.FAVORITES -> renderFavoritesMenu(canvas, state, palette, copy)
            DashScreen.FUEL_STOPS -> renderFuelStopsMenu(canvas, state, palette, copy)
            DashScreen.ARRIVAL -> renderArrivalMenu(canvas, state, palette, copy)
        }
    }

    private fun renderGuidance(canvas: Canvas, state: RideState, palette: DashPalette, copy: DashCopy) {
        val showChrome = state.chromeMode == DashChromeMode.FULL_864x320
        val mapHeight = if (showChrome) DashSpec.MAP_HEIGHT_WITH_BAR else DashSpec.HEIGHT
        val units = state.displayUnits

        mapLayer.drawMap(canvas, DashSpec.WIDTH, mapHeight, state, palette)

        // 1. Maneuver card (top-left)
        state.nav.currentManeuver?.let { maneuver ->
            drawManeuverCard(canvas, maneuver, palette, copy, units)
        }

        // 2. Active alert chip or live Rerouting chip (top-center, never overlaps maneuver card)
        val activeAlert = state.nav.activeAlert?.takeIf { !it.dismissed }
        if (activeAlert != null) {
            drawAlertChip(canvas, activeAlert.type, activeAlert.distanceMeters, activeAlert.enforcedLimitKmh, units)
        } else if (state.nav.isRerouting) {
            drawReroutingChip(canvas, copy)
        }

        // 2b. Rally pace-note curve warning (top-right, dedicated clear zone)
        state.nav.upcomingCurve?.let { curve ->
            drawCurvePaceNote(canvas, curve, copy, units)
        }

        // 3. Speed-limit sign & ETA chip (bottom-right)
        val bottomAnchorY = mapHeight - 12f
        state.nav.speedLimitKmh?.let { limit ->
            drawSpeedLimitSign(canvas, DashSpec.WIDTH - 42f, bottomAnchorY - 29f, UnitFormatter.speedLimitDisplayValue(limit, units))
        }
        if (state.nav.remainingDistanceMeters > 0) {
            drawEtaChip(
                canvas = canvas,
                rightX = if (state.nav.speedLimitKmh != null) DashSpec.WIDTH - 82f else DashSpec.WIDTH - 14f,
                bottomY = bottomAnchorY,
                remainingMeters = state.nav.remainingDistanceMeters,
                etaEpochMs = state.nav.etaEpochMs,
                units = units,
            )
        }

        // 4. Bottom-left chrome
        if (showChrome) {
            if (state.showTelemetry) {
                drawGaugeCluster(canvas, state, bottomAnchorY, units)
            }
            drawStatusBar(canvas, state, copy, units)
        } else {
            val lowFuelVisible = state.showTelemetry &&
                state.bike.hasFuelReading &&
                (state.bike.isLowFuel || state.nav.lowFuelAlertKm != null)
            if (lowFuelVisible) {
                drawLowFuelViewportPill(canvas, state.nav.lowFuelAlertKm, bottomY = DashSpec.HEIGHT - 22f, copy = copy, units = units)
            }
            val nowMs = System.currentTimeMillis()
            if (state.mapZoomOffset != 0f && nowMs < state.mapZoomOverrideUntilMs) {
                val zoomBottomY = if (lowFuelVisible) DashSpec.HEIGHT - 66f else DashSpec.HEIGHT - 22f
                drawZoomOverrideChip(canvas, state.mapZoomOffset, bottomY = zoomBottomY, copy = copy)
            }
            if (state.showTelemetry && state.bike.timestampMs > 0L && state.bike.rpm > 0) {
                drawRevBar(canvas, x = 16f, y = DashSpec.HEIGHT - 12f, width = 264f, height = 6f, rpm = state.bike.rpm)
            }
        }
    }

    private fun drawManeuverCard(canvas: Canvas, maneuver: Maneuver, palette: DashPalette, copy: DashCopy, units: DisplayUnits) {
        rect.set(12f, 12f, 304f, 150f)
        fillPaint.color = if (maneuver.isImminent) palette.cardImminentBg else palette.cardBg
        canvas.drawRoundRect(rect, 14f, 14f, fillPaint)

        strokePaint.color = if (maneuver.isImminent) DashSpec.COLOR_LIME else 0x33FFFFFF
        strokePaint.strokeWidth = 1.5f
        canvas.drawRoundRect(rect, 14f, 14f, strokePaint)

        drawManeuverIcon(canvas, cx = 56f, cy = 72f, type = maneuver.type, roundaboutExit = maneuver.roundaboutExit)

        // Largest type: turn distance
        val distText = formatDistance(maneuver.distanceMeters, units)
        textPaint.color = palette.cardText
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = 54f
        canvas.drawText(distText, 112f, 66f, textPaint)

        // Street name
        subTextPaint.color = palette.cardText
        subTextPaint.textAlign = Paint.Align.LEFT
        subTextPaint.textSize = 26f
        canvas.drawText(maneuver.streetName.take(18), 112f, 102f, subTextPaint)

        // "then X m" chaining when <= 150 m
        val thenDist = maneuver.thenDistanceMeters
        if (thenDist != null && thenDist <= Maneuver.SHOW_THEN_THRESHOLD_M) {
            subTextPaint.color = palette.cardSubtext
            subTextPaint.textSize = 22f
            canvas.drawText("${copy.thenPrefix}${formatDistance(thenDist, units)}", 112f, 134f, subTextPaint)
        }
    }

    private fun drawManeuverIcon(canvas: Canvas, cx: Float, cy: Float, type: ManeuverType, roundaboutExit: Int?) {
        strokePaint.color = DashSpec.COLOR_WHITE
        strokePaint.strokeWidth = 10f
        strokePaint.strokeCap = Paint.Cap.ROUND
        strokePaint.strokeJoin = Paint.Join.ROUND

        arrowPath.reset()
        when (type) {
            ManeuverType.ROUNDABOUT -> {
                strokePaint.strokeWidth = 7f
                canvas.drawCircle(cx, cy, 24f, strokePaint)
                textPaint.color = DashSpec.COLOR_WHITE
                textPaint.textAlign = Paint.Align.CENTER
                textPaint.textSize = 30f
                canvas.drawText((roundaboutExit ?: 2).toString(), cx, cy + 10f, textPaint)
            }
            ManeuverType.LEFT -> {
                arrowPath.moveTo(cx + 12f, cy + 32f)
                arrowPath.lineTo(cx + 12f, cy - 6f)
                arrowPath.quadTo(cx + 12f, cy - 18f, cx, cy - 18f)
                arrowPath.lineTo(cx - 18f, cy - 18f)
                canvas.drawPath(arrowPath, strokePaint)
                drawArrowHead(canvas, cx - 26f, cy - 18f, -1f, 0f)
            }
            ManeuverType.SHARP_LEFT -> {
                arrowPath.moveTo(cx + 16f, cy + 30f)
                arrowPath.lineTo(cx + 16f, cy - 18f)
                arrowPath.lineTo(cx - 16f, cy + 10f)
                canvas.drawPath(arrowPath, strokePaint)
                drawArrowHead(canvas, cx - 22f, cy + 16f, -0.7f, 0.7f)
            }
            ManeuverType.SLIGHT_LEFT -> {
                arrowPath.moveTo(cx + 8f, cy + 32f)
                arrowPath.lineTo(cx + 8f, cy + 2f)
                arrowPath.lineTo(cx - 14f, cy - 22f)
                canvas.drawPath(arrowPath, strokePaint)
                drawArrowHead(canvas, cx - 20f, cy - 28f, -0.7f, -0.7f)
            }
            ManeuverType.SHARP_RIGHT -> {
                arrowPath.moveTo(cx - 16f, cy + 30f)
                arrowPath.lineTo(cx - 16f, cy - 18f)
                arrowPath.lineTo(cx + 16f, cy + 10f)
                canvas.drawPath(arrowPath, strokePaint)
                drawArrowHead(canvas, cx + 22f, cy + 16f, 0.7f, 0.7f)
            }
            ManeuverType.SLIGHT_RIGHT -> {
                arrowPath.moveTo(cx - 8f, cy + 32f)
                arrowPath.lineTo(cx - 8f, cy + 2f)
                arrowPath.lineTo(cx + 14f, cy - 22f)
                canvas.drawPath(arrowPath, strokePaint)
                drawArrowHead(canvas, cx + 20f, cy - 28f, 0.7f, -0.7f)
            }
            ManeuverType.UTURN -> {
                arrowPath.moveTo(cx + 14f, cy + 30f)
                arrowPath.lineTo(cx + 14f, cy - 10f)
                arrowPath.cubicTo(cx + 14f, cy - 30f, cx - 14f, cy - 30f, cx - 14f, cy - 10f)
                arrowPath.lineTo(cx - 14f, cy + 16f)
                canvas.drawPath(arrowPath, strokePaint)
                drawArrowHead(canvas, cx - 14f, cy + 24f, 0f, 1f)
            }
            ManeuverType.STRAIGHT, ManeuverType.ARRIVE -> {
                canvas.drawLine(cx, cy + 32f, cx, cy - 18f, strokePaint)
                drawArrowHead(canvas, cx, cy - 28f, 0f, -1f)
            }
            ManeuverType.RIGHT -> {
                arrowPath.moveTo(cx - 12f, cy + 32f)
                arrowPath.lineTo(cx - 12f, cy - 6f)
                arrowPath.quadTo(cx - 12f, cy - 18f, cx, cy - 18f)
                arrowPath.lineTo(cx + 18f, cy - 18f)
                canvas.drawPath(arrowPath, strokePaint)
                drawArrowHead(canvas, cx + 26f, cy - 18f, 1f, 0f)
            }
        }
    }

    private fun drawArrowHead(canvas: Canvas, tipX: Float, tipY: Float, dirX: Float, dirY: Float) {
        fillPaint.color = DashSpec.COLOR_WHITE
        val perpX = -dirY
        val perpY = dirX
        val baseLen = 18f
        val halfW = 14f
        arrowPath.reset()
        arrowPath.moveTo(tipX, tipY)
        arrowPath.lineTo(tipX - dirX * baseLen + perpX * halfW, tipY - dirY * baseLen + perpY * halfW)
        arrowPath.lineTo(tipX - dirX * baseLen - perpX * halfW, tipY - dirY * baseLen - perpY * halfW)
        arrowPath.close()
        canvas.drawPath(arrowPath, fillPaint)
    }

    private fun drawAlertChip(canvas: Canvas, type: HazardType, distanceMeters: Int, limitKmh: Int?, units: DisplayUnits) {
        rect.set(322f, 12f, 616f, 80f)
        fillPaint.color = DashSpec.COLOR_BLACK
        canvas.drawRoundRect(rect, 14f, 14f, fillPaint)
        strokePaint.color = DashSpec.COLOR_AMBER
        strokePaint.strokeWidth = 3.5f
        canvas.drawRoundRect(rect, 14f, 14f, strokePaint)

        // Vector speed camera / hazard icon
        drawCameraIcon(canvas, x = 342f, y = 32f, type = type)

        textPaint.color = DashSpec.COLOR_WHITE
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = 38f
        canvas.drawText(formatDistance(distanceMeters, units), 396f, 59f, textPaint)

        if (limitKmh != null) {
            drawSpeedLimitSign(
                canvas,
                cx = 578f,
                cy = 46f,
                limitDisplay = UnitFormatter.speedLimitDisplayValue(limitKmh, units),
                radius = 25f,
            )
        }
    }

    private fun drawReroutingChip(canvas: Canvas, copy: DashCopy) {
        rect.set(322f, 12f, 586f, 66f)
        fillPaint.color = 0xEE0B1015.toInt()
        canvas.drawRoundRect(rect, 14f, 14f, fillPaint)
        strokePaint.color = DashSpec.COLOR_AMBER
        strokePaint.strokeWidth = 3f
        canvas.drawRoundRect(rect, 14f, 14f, strokePaint)

        textPaint.color = DashSpec.COLOR_AMBER
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = 26f
        canvas.drawText(copy.recalculating, rect.centerX(), rect.centerY() + 9f, textPaint)
    }

    private fun drawLowFuelViewportPill(canvas: Canvas, rangeKm: Int?, bottomY: Float, copy: DashCopy, units: DisplayUnits) {
        rect.set(14f, bottomY - 36f, 224f, bottomY)
        fillPaint.color = 0xEE0B1015.toInt()
        canvas.drawRoundRect(rect, 10f, 10f, fillPaint)
        strokePaint.color = DashSpec.COLOR_AMBER
        strokePaint.strokeWidth = 2.5f
        canvas.drawRoundRect(rect, 10f, 10f, strokePaint)

        drawFuelPumpIcon(canvas, x = 24f, y = bottomY - 28f, color = DashSpec.COLOR_AMBER)
        textPaint.color = DashSpec.COLOR_AMBER
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = 22f
        val label = rangeKm?.let { copy.lowFuelRange(UnitFormatter.formatRangeKm(it, units)) } ?: copy.lowFuel
        canvas.drawText(label, 48f, bottomY - 10f, textPaint)
    }

    private fun drawZoomOverrideChip(canvas: Canvas, zoomOffset: Float, bottomY: Float, copy: DashCopy) {
        val steps = kotlin.math.round(zoomOffset / 0.75f).toInt()
        val label = when {
            steps > 0 -> "${copy.zoomLabel} +$steps"
            steps < 0 -> "${copy.zoomLabel} $steps"
            else -> copy.autoZoomLabel
        }
        rect.set(14f, bottomY - 34f, 148f, bottomY)
        fillPaint.color = 0xE8000000.toInt()
        canvas.drawRoundRect(rect, 9f, 9f, fillPaint)
        strokePaint.color = DashSpec.COLOR_LIME
        strokePaint.strokeWidth = 1.8f
        canvas.drawRoundRect(rect, 9f, 9f, strokePaint)

        textPaint.color = DashSpec.COLOR_WHITE
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = 22f
        canvas.drawText(label, rect.centerX(), bottomY - 9f, textPaint)
    }

    private fun drawCameraIcon(canvas: Canvas, x: Float, y: Float, type: HazardType) {
        fillPaint.color = DashSpec.COLOR_AMBER
        if (type == HazardType.LEVEL_CROSSING) {
            strokePaint.color = DashSpec.COLOR_AMBER
            strokePaint.strokeWidth = 5f
            canvas.drawLine(x, y, x + 28f, y + 26f, strokePaint)
            canvas.drawLine(x + 28f, y, x, y + 26f, strokePaint)
            return
        }
        // Speed camera body + lens cone
        rect.set(x, y + 3f, x + 26f, y + 24f)
        canvas.drawRoundRect(rect, 4f, 4f, fillPaint)
        arrowPath.reset()
        arrowPath.moveTo(x + 25f, y + 10f)
        arrowPath.lineTo(x + 36f, y + 4f)
        arrowPath.lineTo(x + 36f, y + 23f)
        arrowPath.lineTo(x + 25f, y + 17f)
        arrowPath.close()
        canvas.drawPath(arrowPath, fillPaint)
        // Lens cutout
        fillPaint.color = DashSpec.COLOR_BLACK
        canvas.drawCircle(x + 12f, y + 13.5f, 5f, fillPaint)
    }

    private fun drawSpeedLimitSign(canvas: Canvas, cx: Float, cy: Float, limitDisplay: Int, radius: Float = 28f) {
        fillPaint.color = DashSpec.COLOR_WHITE
        canvas.drawCircle(cx, cy, radius, fillPaint)
        strokePaint.color = DashSpec.COLOR_REDLINE
        strokePaint.strokeWidth = 6f
        canvas.drawCircle(cx, cy, radius - 3f, strokePaint)

        textPaint.color = DashSpec.COLOR_BLACK
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = if (radius >= 26f) 30f else 24f
        canvas.drawText(limitDisplay.toString(), cx, cy + (if (radius >= 26f) 10f else 8f), textPaint)
    }

    private fun drawEtaChip(canvas: Canvas, rightX: Float, bottomY: Float, remainingMeters: Int, etaEpochMs: Long?, units: DisplayUnits) {
        val distLabel = UnitFormatter.formatCompactRemainingDistance(remainingMeters, units)
        val etaStr = if (etaEpochMs != null) {
            clockDate.time = etaEpochMs
            "  |  ${clockFormat.format(clockDate)}"
        } else ""
        val label = "$distLabel$etaStr"
        rect.set(rightX - 196f, bottomY - 40f, rightX, bottomY - 2f)
        fillPaint.color = 0xE8000000.toInt()
        canvas.drawRoundRect(rect, 10f, 10f, fillPaint)
        strokePaint.color = 0x2AFFFFFF
        strokePaint.strokeWidth = 1.2f
        canvas.drawRoundRect(rect, 10f, 10f, strokePaint)

        textPaint.color = DashSpec.COLOR_WHITE
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = 26f
        canvas.drawText(label, rect.centerX(), rect.centerY() + 9f, textPaint)
    }

    private fun drawGaugeCluster(canvas: Canvas, state: RideState, bottomY: Float, units: DisplayUnits) {
        val left = 12f
        val top = bottomY - 94f
        rect.set(left, top, left + 260f, bottomY)
        fillPaint.color = DashSpec.COLOR_BLACK
        canvas.drawRoundRect(rect, 14f, 14f, fillPaint)
        strokePaint.color = 0x26FFFFFF
        strokePaint.strokeWidth = 1.2f
        canvas.drawRoundRect(rect, 14f, 14f, strokePaint)

        val hasBike = state.bike.timestampMs > 0L
        val displayGear = if (hasBike) state.bike.gearLabel else "—"
        val gpsSpeedKmh = state.nav.currentLocation?.speedMps?.let { (it * 3.6f).toInt() }
        val rawSpeedKmh = if (hasBike) state.bike.wheelSpeedKmh else gpsSpeedKmh
        val displaySpeed = rawSpeedKmh?.let { UnitFormatter.speedValue(it, units).toString() } ?: "—"

        // Gear (bold condensed lime, turns amber at shift point)
        textPaint.color = if (hasBike && state.bike.isShiftPoint) DashSpec.COLOR_AMBER else DashSpec.COLOR_LIME
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = 68f
        canvas.drawText(displayGear, left + 18f, top + 66f, textPaint)

        // Speed (right-aligned condensed white, amber over speed limit)
        val numericSpeedKmh = rawSpeedKmh ?: 0
        val overLimit = state.nav.speedLimitKmh != null && numericSpeedKmh > state.nav.speedLimitKmh!!
        textPaint.color = if (overLimit) DashSpec.COLOR_AMBER else DashSpec.COLOR_WHITE
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.textSize = 66f
        canvas.drawText(displaySpeed, left + 196f, top + 66f, textPaint)

        subTextPaint.color = 0xFF8FA1B3.toInt()
        subTextPaint.textAlign = Paint.Align.LEFT
        subTextPaint.textSize = 20f
        canvas.drawText(UnitFormatter.speedUnitLabel(units), left + 203f, top + 64f, subTextPaint)

        // 5 px continuous solid rev bar with rounded outer ends and hard straight lime->redline edge at 12k
        if (hasBike) {
            drawRevBar(canvas, x = left + 16f, y = bottomY - 14f, width = 228f, height = 5f, rpm = state.bike.rpm)
        }
    }

    private fun drawRevBar(canvas: Canvas, x: Float, y: Float, width: Float, height: Float, rpm: Int) {
        val clamped = rpm.coerceIn(0, 14_000)
        if (clamped <= 0) return

        val redStartPx = width * (12_000f / 14_000f)
        val litPx = width * (clamped / 14_000f)

        canvas.save()
        clipPath.reset()
        rect.set(x, y, x + litPx, y + height)
        clipPath.addRoundRect(rect, height / 2f, height / 2f, Path.Direction.CW)
        canvas.clipPath(clipPath)

        val limeEnd = litPx.coerceAtMost(redStartPx)
        fillPaint.color = DashSpec.COLOR_LIME
        canvas.drawRect(x, y, x + limeEnd, y + height, fillPaint)

        if (litPx > redStartPx) {
            fillPaint.color = DashSpec.COLOR_REDLINE
            canvas.drawRect(x + redStartPx, y, x + litPx, y + height, fillPaint)
        }
        canvas.restore()
    }

    private fun drawStatusBar(canvas: Canvas, state: RideState, copy: DashCopy, units: DisplayUnits) {
        val barTop = DashSpec.MAP_HEIGHT_WITH_BAR.toFloat()
        fillPaint.color = DashSpec.COLOR_BLACK
        canvas.drawRect(0f, barTop, DashSpec.WIDTH.toFloat(), DashSpec.HEIGHT.toFloat(), fillPaint)

        // Kawasaki Lime top rule
        fillPaint.color = DashSpec.COLOR_LIME
        canvas.drawRect(0f, barTop, DashSpec.WIDTH.toFloat(), barTop + 2f, fillPaint)

        val hasBike = state.showTelemetry && state.bike.timestampMs > 0L
        if (hasBike) {
            val hasFuel = state.bike.hasFuelReading
            val lowFuel = state.bike.isLowFuel
            drawFuelPumpIcon(
                canvas,
                x = 14f,
                y = barTop + 11f,
                color = when {
                    lowFuel -> DashSpec.COLOR_AMBER
                    hasFuel -> DashSpec.COLOR_WHITE
                    else -> 0xFF566370.toInt()
                },
            )

            val bars = state.bike.fuelMaxBars.coerceIn(1, 8)
            val filled = if (hasFuel) state.bike.fuelBars.coerceIn(0, bars) else 0

            textPaint.color = if (hasFuel) DashSpec.COLOR_WHITE else 0xFF566370.toInt()
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.textSize = 20f
            canvas.drawText("E", 38f, barTop + 29f, textPaint)

            var bx = 54f
            for (i in 0 until bars) {
                val h = 7f + i * 2.4f
                fillPaint.color = when {
                    hasFuel && i < filled && lowFuel -> DashSpec.COLOR_AMBER
                    hasFuel && i < filled -> DashSpec.COLOR_WHITE
                    else -> 0xFF28323B.toInt()
                }
                rect.set(bx, barTop + 29f - h, bx + 11f, barTop + 29f)
                canvas.drawRoundRect(rect, 2f, 2f, fillPaint)
                bx += 14f
            }
            canvas.drawText("F", bx + 4f, barTop + 29f, textPaint)
            if (hasFuel && (lowFuel || state.nav.lowFuelAlertKm != null)) {
                textPaint.color = DashSpec.COLOR_AMBER
                val rangeLabel = state.nav.lowFuelAlertKm?.let { copy.lowFuelRange(UnitFormatter.formatRangeKm(it, units)) } ?: copy.lowFuel
                canvas.drawText(rangeLabel, bx + 24f, barTop + 29f, textPaint)
            }

            // Fuel consumption
            val cons = state.bike.avgConsumptionLPer100Km ?: state.bike.instantConsumptionLPer100Km
            if (cons != null) {
                textPaint.color = DashSpec.COLOR_WHITE
                textPaint.textAlign = Paint.Align.CENTER
                textPaint.textSize = 28f
                canvas.drawText(UnitFormatter.formatFuelConsumption(cons, units), DashSpec.WIDTH * 0.48f, barTop + 30f, textPaint)
            }
        } else {
            textPaint.color = DashSpec.COLOR_LIME
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.textSize = 22f
            canvas.drawText("KAWAHARI 川針", 16f, barTop + 29f, textPaint)
        }

        // Clock (right)
        clockDate.time = if (state.clockEpochMs > 0L) state.clockEpochMs else System.currentTimeMillis()
        textPaint.color = DashSpec.COLOR_WHITE
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.textSize = 30f
        canvas.drawText(clockFormat.format(clockDate), DashSpec.WIDTH - 16f, barTop + 31f, textPaint)
    }

    private fun drawFuelPumpIcon(canvas: Canvas, x: Float, y: Float, color: Int) {
        fillPaint.color = color
        rect.set(x, y + 2f, x + 13f, y + 19f)
        canvas.drawRoundRect(rect, 2f, 2f, fillPaint)
        fillPaint.color = DashSpec.COLOR_BLACK
        canvas.drawRect(x + 2.5f, y + 4.5f, x + 10.5f, y + 10.5f, fillPaint)
        strokePaint.color = color
        strokePaint.strokeWidth = 2.2f
        canvas.drawLine(x + 13f, y + 7f, x + 17f, y + 10f, strokePaint)
        canvas.drawLine(x + 17f, y + 10f, x + 17f, y + 17f, strokePaint)
    }

    private fun renderReadyMenu(canvas: Canvas, state: RideState, palette: DashPalette, copy: DashCopy) {
        val units = state.displayUnits
        val subtitle = state.menu.autoResumeCountdownSec?.let(copy.plannedCountdown) ?: "KAWAHARI 川針"
        val routeTitle = state.nav.activeRoute?.let { "${copy.resumePrefix}${it.title}" } ?: copy.resumeLabel
        val routeMeta = state.nav.activeRoute?.let {
            "${copy.profileLabel(it.profile)} • ${UnitFormatter.formatCompactRemainingDistance(it.totalDistanceMeters, units)}"
        } ?: copy.noPlan
        val rows = listOf(
            routeTitle to routeMeta,
            copy.readyItemLabel(ReadyMenuItem.FAVORITES) to favoritesSummary(state, copy),
            copy.readyItemLabel(ReadyMenuItem.QUICK_LOOP) to copy.fromHere,
            copy.readyItemLabel(ReadyMenuItem.FREE_RIDE) to copy.noRoute,
        )
        renderMenuTemplate(canvas, copy.readyTitle, subtitle, rows, state.menu.focusedIndex, editing = false, palette = palette, copy = copy)
    }

    private fun renderQuickLoopMenu(canvas: Canvas, state: RideState, palette: DashPalette, copy: DashCopy) {
        val cfg = state.menu.quickLoop
        val units = state.displayUnits
        val rows = listOf(
            copy.quickLoopRowLabel(QuickLoopRow.LENGTH) to UnitFormatter.formatRangeKm(cfg.distanceKm, units),
            copy.quickLoopRowLabel(QuickLoopRow.CURVINESS) to copy.profileLabel(cfg.profile),
            copy.quickLoopRowLabel(QuickLoopRow.HEADING) to cfg.headingLabel,
            copy.quickLoopRowLabel(QuickLoopRow.AVOID) to if (cfg.avoidMotorways) copy.motorways else copy.none,
            copy.quickLoopRowLabel(QuickLoopRow.START) to copy.computeOffline,
            copy.quickLoopRowLabel(QuickLoopRow.BACK) to copy.returnLabel,
        )
        renderMenuTemplate(
            canvas,
            copy.quickLoopTitle,
            if (state.menu.editingRow) copy.adjustHint else copy.selectRow,
            rows,
            state.menu.focusedIndex,
            state.menu.editingRow,
            palette,
            copy,
        )
    }

    private fun drawCurvePaceNote(canvas: Canvas, curve: CurveWarning, copy: DashCopy, units: DisplayUnits) {
        val isHairpin = curve.severity == CurveSeverity.HAIRPIN
        val accent = if (isHairpin) DashSpec.COLOR_AMBER else DashSpec.COLOR_LIME
        rect.set(634f, 12f, 852f, 80f)
        fillPaint.color = 0xEE070B0F.toInt()
        canvas.drawRoundRect(rect, 14f, 14f, fillPaint)
        strokePaint.color = accent
        strokePaint.strokeWidth = 3f
        canvas.drawRoundRect(rect, 14f, 14f, strokePaint)

        val ix = 666f
        val iy = 48f
        val dirSign = if (curve.direction == CurveDirection.RIGHT) 1f else -1f
        strokePaint.color = accent
        strokePaint.strokeWidth = 6f
        strokePaint.strokeCap = Paint.Cap.ROUND
        strokePaint.strokeJoin = Paint.Join.ROUND
        arrowPath.reset()
        if (isHairpin) {
            arrowPath.moveTo(ix - dirSign * 10f, iy + 18f)
            arrowPath.lineTo(ix - dirSign * 10f, iy - 6f)
            arrowPath.cubicTo(
                ix - dirSign * 10f, iy - 22f,
                ix + dirSign * 12f, iy - 22f,
                ix + dirSign * 12f, iy - 4f,
            )
            arrowPath.lineTo(ix + dirSign * 12f, iy + 12f)
        } else {
            arrowPath.moveTo(ix - dirSign * 10f, iy + 18f)
            arrowPath.lineTo(ix - dirSign * 10f, iy - 4f)
            arrowPath.quadTo(ix - dirSign * 10f, iy - 16f, ix + dirSign * 14f, iy - 16f)
        }
        canvas.drawPath(arrowPath, strokePaint)

        textPaint.color = accent
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = 21f
        val dirWord = if (curve.direction == CurveDirection.RIGHT) copy.rightInitial else copy.leftInitial
        val label = if (isHairpin) "${copy.hairpinWord} $dirWord" else "${copy.sharpWord} $dirWord"
        canvas.drawText(label, 702f, 38f, textPaint)

        textPaint.color = DashSpec.COLOR_WHITE
        textPaint.textSize = 30f
        canvas.drawText(formatDistance(curve.distanceMeters, units), 702f, 69f, textPaint)
    }

    private fun favoritesSummary(state: RideState, copy: DashCopy): String {
        val favs = state.nav.favoriteDestinations
        if (favs.isEmpty()) return copy.noneSaved
        val hasHome = favs.any { it.id == "home" }
        return if (hasHome && favs.size > 1) copy.homeAndMore(favs.size - 1)
        else if (hasHome) copy.homeLabel
        else copy.countSaved(favs.size)
    }

    private fun renderQuickActionsMenu(canvas: Canvas, state: RideState, palette: DashPalette, copy: DashCopy) {
        val units = state.displayUnits
        val wpCount = state.nav.activeRoute?.waypoints?.size ?: 0
        val themeLabel = when (state.themeMode) {
            DashThemeMode.AUTO_SOLAR -> copy.themeSolar
            DashThemeMode.DAY -> copy.themeDay
            DashThemeMode.NIGHT -> copy.themeNight
            DashThemeMode.SUN_HIGH_CONTRAST -> copy.themeSun
        }
        val fuelMeta = if (state.bike.hasFuelReading) {
            copy.rangeApprox(UnitFormatter.formatRangeKm(state.bike.estimatedRangeKm, units))
        } else {
            copy.stationsAhead
        }
        val items = QuickActionItem.visibleFor(state)
        val rows = items.map { item ->
            val right = when (item) {
                QuickActionItem.FAVORITES -> favoritesSummary(state, copy)
                QuickActionItem.CYCLE_THEME -> themeLabel
                QuickActionItem.TOGGLE_VOICE -> if (state.voiceMuted) copy.voiceMuted else copy.voiceActive
                QuickActionItem.NEXT_FUEL -> fuelMeta
                QuickActionItem.DETOUR_2KM -> copy.avoidRoadAhead
                QuickActionItem.SKIP_WAYPOINT -> copy.viaLeft((wpCount - 1).coerceAtLeast(1))
                QuickActionItem.END_ROUTE -> copy.stopGuidance
                QuickActionItem.QUICK_LOOP -> copy.curvyFromHere
                QuickActionItem.BACK_TO_MAP -> copy.returnLabel
            }
            copy.quickActionLabel(item, units) to right
        }
        renderMenuTemplate(canvas, copy.quickMenuTitle, copy.handlebarSubtitle, rows, state.menu.focusedIndex, editing = false, palette = palette, copy = copy)
    }

    private fun renderFavoritesMenu(canvas: Canvas, state: RideState, palette: DashPalette, copy: DashCopy) {
        val units = state.displayUnits
        val favs = state.nav.favoriteDestinations
        val rider = state.nav.currentLocation
        val rows = if (favs.isEmpty()) {
            listOf(copy.noFavoritesOnPhone to copy.returnToMap)
        } else {
            favs.map { fav ->
                val distMeta = rider?.let {
                    formatDistance(it.distanceMetersTo(fav.location).toInt(), units)
                }
                val right = distMeta ?: fav.tag.take(20)
                fav.name.take(26) to right
            } + (copy.returnToMap to copy.returnLabel)
        }
        renderMenuTemplate(
            canvas,
            copy.favoritesTitle,
            if (favs.isEmpty()) copy.saveInPlanTab else copy.selectDestination,
            rows,
            state.menu.focusedIndex,
            editing = false,
            palette = palette,
            copy = copy,
        )
    }

    private fun renderFuelStopsMenu(canvas: Canvas, state: RideState, palette: DashPalette, copy: DashCopy) {
        val units = state.displayUnits
        val stops = state.nav.nearbyFuelStops
        val stopRows = if (stops.isEmpty()) {
            listOf(copy.noFuelIndexed to copy.returnToMap)
        } else {
            stops.map { st ->
                val distLabel = formatDistance(st.distanceAlongRouteMeters, units)
                val detour = if (st.detourMeters > 0) "+${formatDistance(st.detourMeters, units)}" else copy.onRoute
                st.name.take(24) to "$distLabel ($detour)"
            } + (copy.returnToMap to copy.returnLabel)
        }
        val subtitle = if (state.bike.hasFuelReading) {
            copy.rangePrefix(UnitFormatter.formatRangeKm(state.bike.estimatedRangeKm, units))
        } else {
            copy.alongRoute
        }
        renderMenuTemplate(
            canvas,
            copy.fuelStopsTitle,
            subtitle,
            stopRows,
            state.menu.focusedIndex,
            editing = false,
            palette = palette,
            copy = copy,
        )
    }

    private fun renderArrivalMenu(canvas: Canvas, state: RideState, palette: DashPalette, copy: DashCopy) {
        val rows = listOf(
            copy.arrivalItemLabel(ArrivalMenuItem.SAVE_RIDE) to copy.storeLog,
            copy.arrivalItemLabel(ArrivalMenuItem.PARK_HERE) to copy.dropPin,
            copy.arrivalItemLabel(ArrivalMenuItem.FAVORITES) to favoritesSummary(state, copy),
            copy.arrivalItemLabel(ArrivalMenuItem.BACK_TO_MAP) to copy.returnLabel,
        )
        renderMenuTemplate(canvas, copy.arrivedTitle, state.nav.activeRoute?.title ?: copy.rideComplete, rows, state.menu.focusedIndex, editing = false, palette = palette, copy = copy)
    }

    private fun renderMenuTemplate(
        canvas: Canvas,
        title: String,
        subtitle: String,
        rows: List<Pair<String, String>>,
        focusedIndex: Int,
        editing: Boolean,
        palette: DashPalette,
        copy: DashCopy,
    ) {
        fillPaint.color = palette.menuBg
        canvas.drawRect(0f, 0f, DashSpec.WIDTH.toFloat(), DashSpec.HEIGHT.toFloat(), fillPaint)

        val safeFocused = if (rows.isEmpty()) 0 else focusedIndex.coerceIn(0, rows.lastIndex)
        val maxVisible = 5
        val windowStart = if (rows.size <= maxVisible) {
            0
        } else {
            (safeFocused - maxVisible / 2).coerceIn(0, rows.size - maxVisible)
        }
        val visibleRows = rows.subList(windowStart, (windowStart + maxVisible).coerceAtMost(rows.size))

        // Clean regular-weight header (no heavy bold clutter on menus)
        menuTextPaint.color = DashSpec.COLOR_WHITE
        menuTextPaint.textAlign = Paint.Align.LEFT
        menuTextPaint.textSize = 28f
        canvas.drawText(title, 24f, 34f, menuTextPaint)

        val rightHeader = if (rows.size > maxVisible) {
            "$subtitle  ·  ${safeFocused + 1}/${rows.size}"
        } else {
            subtitle
        }
        menuSubTextPaint.color = DashSpec.COLOR_LIME
        menuSubTextPaint.textAlign = Paint.Align.RIGHT
        menuSubTextPaint.textSize = 19f
        canvas.drawText(rightHeader, DashSpec.WIDTH - 24f, 32f, menuSubTextPaint)

        val rowHeight = if (visibleRows.size <= 4) 50f else 42f
        val gap = if (visibleRows.size <= 4) 8f else 6f
        val leftSize = if (visibleRows.size <= 4) 24f else 22f
        val rightSize = if (visibleRows.size <= 4) 20f else 19f
        var y = 48f

        visibleRows.forEachIndexed { localIdx, (leftLabel, rightLabel) ->
            val absIdx = windowStart + localIdx
            val focused = absIdx == safeFocused
            rect.set(20f, y, DashSpec.WIDTH - 20f, y + rowHeight)
            fillPaint.color = when {
                focused && editing -> DashSpec.COLOR_AMBER
                focused -> DashSpec.COLOR_DEEP_GREEN
                else -> palette.menuRowBg
            }
            canvas.drawRoundRect(rect, 9f, 9f, fillPaint)
            if (focused && !editing) {
                strokePaint.color = DashSpec.COLOR_LIME
                strokePaint.strokeWidth = 2f
                canvas.drawRoundRect(rect, 9f, 9f, strokePaint)
            }

            menuTextPaint.color = if (focused && editing) DashSpec.COLOR_BLACK else DashSpec.COLOR_WHITE
            menuTextPaint.textAlign = Paint.Align.LEFT
            menuTextPaint.textSize = leftSize
            canvas.drawText(leftLabel, 38f, y + rowHeight * 0.67f, menuTextPaint)

            menuSubTextPaint.color = when {
                focused && editing -> DashSpec.COLOR_BLACK
                focused -> DashSpec.COLOR_WHITE
                else -> palette.cardSubtext
            }
            menuSubTextPaint.textAlign = Paint.Align.RIGHT
            menuSubTextPaint.textSize = rightSize
            canvas.drawText(rightLabel, DashSpec.WIDTH - 38f, y + rowHeight * 0.65f, menuSubTextPaint)

            y += rowHeight + gap
        }

        val footerHeight = 30f
        fillPaint.color = DashSpec.COLOR_BLACK
        canvas.drawRect(0f, DashSpec.HEIGHT - footerHeight, DashSpec.WIDTH.toFloat(), DashSpec.HEIGHT.toFloat(), fillPaint)
        menuSubTextPaint.color = palette.cardSubtext
        menuSubTextPaint.textAlign = Paint.Align.CENTER
        menuSubTextPaint.textSize = 18f
        canvas.drawText(
            copy.footerHint,
            DashSpec.WIDTH / 2f,
            DashSpec.HEIGHT - 9f,
            menuSubTextPaint,
        )
    }

    private fun formatDistance(meters: Int, units: DisplayUnits): String =
        UnitFormatter.formatDistanceMeters(meters, units, precise = true)
}
