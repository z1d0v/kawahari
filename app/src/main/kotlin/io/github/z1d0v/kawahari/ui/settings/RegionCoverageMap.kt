package io.github.z1d0v.kawahari.ui.settings

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.nav.data.RegionCatalog
import io.github.z1d0v.kawahari.nav.data.RegionCoverageStatus
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import kotlin.math.cos
import kotlin.math.hypot

// Geographic bounds covering Western & Central Europe riding regions cleanly
private const val MAP_MIN_LON = -11.4
private const val MAP_MAX_LON = 19.6
private const val MAP_MIN_LAT = 35.2
private const val MAP_MAX_LAT = 59.6
private val LON_SCALE = cos(Math.toRadians(47.0))

/**
 * Interactive dark-cockpit European offline coverage map:
 * - Installed countries glow in Kawasaki Lime Green.
 * - Live GPS position renders as a pulsing cyan-white radar beacon.
 * - Tapping any country selects it for 1-tap download or management.
 */
@Composable
fun RegionCoverageMap(
    statuses: List<RegionCoverageStatus>,
    selectedRegionId: String?,
    downloadingRegionId: String?,
    currentLocation: GeoPoint?,
    onSelectRegion: (RegionSpec) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val pulseTransition = rememberInfiniteTransition(label = "coverage-pulse")
    val gpsPulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "gps-ring",
    )
    val dlPulse by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dl-pulse",
    )

    fun project(lon: Double, lat: Double, width: Float, height: Float): Offset {
        val padX = width * 0.05f
        val padY = height * 0.08f
        val usableW = width - padX * 2f
        val usableH = height - padY * 2f

        val worldW = (MAP_MAX_LON - MAP_MIN_LON) * LON_SCALE
        val worldH = (MAP_MAX_LAT - MAP_MIN_LAT)
        val scale = minOf(usableW / worldW.toFloat(), usableH / worldH.toFloat())

        val drawW = worldW.toFloat() * scale
        val drawH = worldH.toFloat() * scale
        val originX = (width - drawW) / 2f
        val originY = (height - drawH) / 2f

        val x = originX + ((lon - MAP_MIN_LON) * LON_SCALE).toFloat() * scale
        val y = originY + (MAP_MAX_LAT - lat).toFloat() * scale
        return Offset(x, y)
    }

    fun unproject(offset: Offset, width: Float, height: Float): GeoPoint {
        val padX = width * 0.05f
        val padY = height * 0.08f
        val usableW = width - padX * 2f
        val usableH = height - padY * 2f

        val worldW = (MAP_MAX_LON - MAP_MIN_LON) * LON_SCALE
        val worldH = (MAP_MAX_LAT - MAP_MIN_LAT)
        val scale = minOf(usableW / worldW.toFloat(), usableH / worldH.toFloat())

        val drawW = worldW.toFloat() * scale
        val drawH = worldH.toFloat() * scale
        val originX = (width - drawW) / 2f
        val originY = (height - drawH) / 2f

        val lon = MAP_MIN_LON + ((offset.x - originX) / scale) / LON_SCALE
        val lat = MAP_MAX_LAT - ((offset.y - originY) / scale)
        return GeoPoint(lat = lat, lon = lon)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(228.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0E1A24), Color(0xFF060A0E)),
                ),
            )
            .border(
                1.dp,
                Brush.verticalGradient(listOf(Color(0xFF2D3F50), KawahariPalette.HairlineBorder)),
                RoundedCornerShape(20.dp),
            ),
    ) {
        val colors = KawahariPalette.current
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(statuses) {
                    detectTapGestures { tap ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val geo = unproject(tap, w, h)
                        val exact = RegionCatalog.detectRegion(geo)
                        val picked = exact ?: statuses
                            .map { it.region }
                            .minByOrNull { reg ->
                                val c = project(reg.centerLon, reg.centerLat, w, h)
                                hypot((c.x - tap.x).toDouble(), (c.y - tap.y).toDouble())
                            }
                            ?.takeIf { reg ->
                                val c = project(reg.centerLon, reg.centerLat, w, h)
                                hypot((c.x - tap.x).toDouble(), (c.y - tap.y).toDouble()) < 72.0
                            }
                        if (picked != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectRegion(picked)
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height

            // Subtle aerospace lat/lon telemetry grid
            val gridColor = Color(0xFF13202B)
            for (lon in -10..15 step 5) {
                val top = project(lon.toDouble(), MAP_MAX_LAT, w, h)
                val bot = project(lon.toDouble(), MAP_MIN_LAT, w, h)
                drawLine(gridColor, top, bot, strokeWidth = 1f)
            }
            for (lat in 35..55 step 5) {
                val left = project(MAP_MIN_LON, lat.toDouble(), w, h)
                val right = project(MAP_MAX_LON, lat.toDouble(), w, h)
                drawLine(gridColor, left, right, strokeWidth = 1f)
            }

            // Draw regions (unselected first, selected on top for clean crisp highlight)
            val ordered = statuses.sortedBy { if (it.region.id == selectedRegionId) 1 else 0 }
            val labelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = android.graphics.Paint.Align.CENTER
                isFakeBoldText = true
                textSize = 24f
            }

            for (status in ordered) {
                val region = status.region
                if (region.outline.size < 3) continue
                val isSelected = region.id == selectedRegionId
                val isDownloading = region.id == downloadingRegionId

                val path = Path().apply {
                    val p0 = project(region.outline[0].first, region.outline[0].second, w, h)
                    moveTo(p0.x, p0.y)
                    for (i in 1 until region.outline.size) {
                        val pt = project(region.outline[i].first, region.outline[i].second, w, h)
                        lineTo(pt.x, pt.y)
                    }
                    close()
                }

                val fillColor = when {
                    isDownloading -> colors.kawasakiGreen.copy(alpha = 0.25f + 0.25f * dlPulse)
                    status.isFullOffline -> Color(0xFF1A562C)
                    status.hasRouting -> Color(0xFF133A20)
                    isSelected -> Color(0xFF1A2835)
                    else -> Color(0xFF101922)
                }

                val strokeColor = when {
                    isDownloading -> colors.kawasakiBright.copy(alpha = dlPulse)
                    isSelected -> Color.White
                    status.isFullOffline -> colors.kawasakiBright
                    status.hasRouting -> colors.kawasakiGreen
                    else -> Color(0xFF293B4D)
                }

                val strokeWidth = when {
                    isSelected -> 3.2f
                    isDownloading -> 3.0f
                    status.isInstalled -> 2.1f
                    else -> 1.3f
                }

                drawPath(path = path, color = fillColor, style = Fill)
                drawPath(
                    path = path,
                    color = strokeColor,
                    style = Stroke(width = strokeWidth, join = StrokeJoin.Round),
                )

                // Country code label at centroid
                val center = project(region.centerLon, region.centerLat, w, h)
                labelPaint.color = when {
                    isSelected -> android.graphics.Color.WHITE
                    status.isInstalled -> android.graphics.Color.parseColor("#B6FF98")
                    else -> android.graphics.Color.parseColor("#6D8296")
                }
                labelPaint.textSize = if (region.id == "switzerland" || region.id == "portugal") 20f else 23f
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText(
                        region.countryCode,
                        center.x,
                        center.y + 7f,
                        labelPaint,
                    )
                }
            }

            // Live pulsing GPS beacon
            if (currentLocation != null &&
                currentLocation.lon in MAP_MIN_LON..MAP_MAX_LON &&
                currentLocation.lat in MAP_MIN_LAT..MAP_MAX_LAT
            ) {
                val gpsPt = project(currentLocation.lon, currentLocation.lat, w, h)
                val ringRadius = 6f + gpsPulse * 26f
                val ringAlpha = (1f - gpsPulse).coerceIn(0f, 1f) * 0.75f
                drawCircle(
                    color = colors.routeCyan.copy(alpha = ringAlpha),
                    radius = ringRadius,
                    center = gpsPt,
                    style = Stroke(width = 2.5f),
                )
                drawCircle(
                    color = colors.routeCyan.copy(alpha = 0.28f),
                    radius = 12f,
                    center = gpsPt,
                )
                drawCircle(
                    color = Color.White,
                    radius = 6f,
                    center = gpsPt,
                )
                drawCircle(
                    color = colors.routeCyan,
                    radius = 3.8f,
                    center = gpsPt,
                )
            }
        }

        // Top-right subtle interaction hint
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .clip(CircleShape)
                .background(KawahariPalette.GlassSurface)
                .border(1.dp, KawahariPalette.HairlineBorder, CircleShape)
                .padding(horizontal = 9.dp, vertical = 4.dp),
        ) {
            Text(
                text = "TAP COUNTRY",
                fontFamily = KawahariFonts.Display,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.0.sp,
                color = KawahariPalette.TextSecondary,
            )
        }

        // Bottom-left compact coverage legend
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
                .clip(CircleShape)
                .background(KawahariPalette.GlassSurface)
                .border(1.dp, KawahariPalette.HairlineBorder, CircleShape)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LegendItem(dotColor = KawahariPalette.KawasakiBright, label = "OFFLINE")
            LegendItem(dotColor = KawahariPalette.RouteCyan, label = "GPS")
        }
    }
}

@Composable
private fun LegendItem(dotColor: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            fontFamily = KawahariFonts.Display,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            color = KawahariPalette.TextSecondary,
        )
    }
}
