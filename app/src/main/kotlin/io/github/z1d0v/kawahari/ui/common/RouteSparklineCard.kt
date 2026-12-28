package io.github.z1d0v.kawahari.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.nav.engine.CurveAnalyzer
import io.github.z1d0v.kawahari.service.RecordedRideSummary
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import java.util.Locale
import kotlin.math.abs

/**
 * Compact elevation & twistiness sparkline shown inside the PlanTab route sheet.
 * Highlights curvy sectors in luminous Kawasaki Lime Green and plots SRTM elevation climb.
 */
@Composable
fun RouteSparklineStrip(
    geometry: List<GeoPoint>,
    modifier: Modifier = Modifier,
) {
    val metrics = remember(geometry) { CurveAnalyzer.analyzeRoute(geometry, buckets = 40) }
    if (metrics.twistinessSamples.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(KawahariPalette.VoidBlack.copy(alpha = 0.85f))
            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "TWIST ${metrics.twistyScore}/100",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    color = KawahariPalette.KawasakiBright,
                )
                if (metrics.hairpinCount > 0 || metrics.sharpBendCount > 0) {
                    val bendText = if (metrics.hairpinCount > 0) {
                        "${metrics.hairpinCount} HAIRPIN${if (metrics.hairpinCount == 1) "" else "S"}"
                    } else {
                        "${metrics.sharpBendCount} SHARP BENDS"
                    }
                    Text(
                        text = bendText,
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        color = KawahariPalette.AmberAlert,
                    )
                }
            }
            if (metrics.hasElevationData) {
                Text(
                    text = "+${metrics.elevationGainM}m  •  MAX ${metrics.maxElevationM}m",
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 10.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
        }

        val colors = KawahariPalette.current
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
        ) {
            val w = size.width
            val h = size.height
            val n = metrics.twistinessSamples.size
            val barSlot = w / n.toFloat()
            val barW = (barSlot * 0.68f).coerceAtLeast(2f)

            // 1. Twistiness heat bars
            metrics.twistinessSamples.forEachIndexed { i, twist ->
                val barH = (h * 0.85f * twist).coerceAtLeast(3f)
                val x = i * barSlot + (barSlot - barW) / 2f
                val color = when {
                    twist >= 0.70f -> colors.kawasakiBright
                    twist >= 0.42f -> colors.kawasakiGreen
                    else -> Color(0xFF203242)
                }
                drawRoundRect(
                    color = color.copy(alpha = if (metrics.hasElevationData) 0.55f else 0.85f),
                    topLeft = Offset(x, h - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(2f, 2f),
                )
            }

            // 2. Smooth SRTM elevation line overlay (when elevation exists in .rd5)
            if (metrics.hasElevationData && metrics.elevationSamples.size == n) {
                val path = Path()
                metrics.elevationSamples.forEachIndexed { i, norm ->
                    val x = (i + 0.5f) * barSlot
                    val y = h - 4f - (h - 8f) * norm
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = Color.White.copy(alpha = 0.9f),
                    style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

/**
 * Post-Ride Telemetry Summary Card with dark mini-map trace colored by speed/lean,
 * max lean L/R angles, distance/climb stats, and 1-tap privacy-trimmed GPX share.
 */
@Composable
fun RideSummaryCard(
    summary: RecordedRideSummary,
    onShareGpx: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xFF131E27), KawahariPalette.VoidBlack)),
            )
            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.title,
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = KawahariPalette.TextPrimary,
                )
                val mins = (summary.durationSec / 60).coerceAtLeast(1)
                Text(
                    text = "${NavFormatters.formatPreciseDistanceMeters(summary.distanceMeters)}  •  $mins min  •  +${NavFormatters.formatDistanceMeters(summary.elevationGainM)}",
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 10.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
            Row {
                IconButton(onClick = onShareGpx, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share GPX", tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ride", tint = KawahariPalette.TextMuted, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Colored speed/lean GPS trace canvas
        if (summary.trace.size >= 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF060A0D))
                    .border(1.dp, Color(0xFF18242F), RoundedCornerShape(10.dp)),
            ) {
                val colors = KawahariPalette.current
                Canvas(modifier = Modifier.fillMaxWidth().height(66.dp).padding(10.dp)) {
                    var minLat = Double.POSITIVE_INFINITY
                    var maxLat = Double.NEGATIVE_INFINITY
                    var minLon = Double.POSITIVE_INFINITY
                    var maxLon = Double.NEGATIVE_INFINITY
                    for (s in summary.trace) {
                        if (s.point.lat < minLat) minLat = s.point.lat
                        if (s.point.lat > maxLat) maxLat = s.point.lat
                        if (s.point.lon < minLon) minLon = s.point.lon
                        if (s.point.lon > maxLon) maxLon = s.point.lon
                    }
                    val spanLon = (maxLon - minLon).coerceAtLeast(1e-4)
                    val spanLat = (maxLat - minLat).coerceAtLeast(1e-4)
                    val scale = minOf(size.width / spanLon.toFloat(), size.height / spanLat.toFloat())
                    val ox = (size.width - spanLon.toFloat() * scale) / 2f
                    val oy = (size.height - spanLat.toFloat() * scale) / 2f

                    fun toPx(lat: Double, lon: Double) = Offset(
                        x = ox + (lon - minLon).toFloat() * scale,
                        y = oy + (maxLat - lat).toFloat() * scale,
                    )

                    for (i in 1 until summary.trace.size) {
                        val a = summary.trace[i - 1]
                        val b = summary.trace[i]
                        val lean = abs(b.leanDeg)
                        val color = when {
                            lean >= 32f || b.speedKmh >= 130 -> colors.redline
                            lean >= 18f || b.speedKmh >= 95 -> colors.amberAlert
                            else -> colors.kawasakiBright
                        }
                        drawLine(
                            color = color,
                            start = toPx(a.point.lat, a.point.lon),
                            end = toPx(b.point.lat, b.point.lon),
                            strokeWidth = 4.5f,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "MAX LEAN  L ${summary.maxLeanLeftDeg}°  •  R ${summary.maxLeanRightDeg}°",
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 10.sp,
                    color = KawahariPalette.KawasakiBright,
                )
                Text(
                    text = "MAX ${NavFormatters.formatSpeedKmh(summary.maxSpeedKmh)}  •  AVG ${NavFormatters.formatSpeedKmh(summary.avgSpeedKmh)}",
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 10.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
        }
    }
}
