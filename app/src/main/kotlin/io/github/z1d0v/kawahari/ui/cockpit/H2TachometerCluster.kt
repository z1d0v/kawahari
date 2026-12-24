package io.github.z1d0v.kawahari.ui.cockpit

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.TelemetryStat
import java.util.Locale

@Composable
internal fun BloomingShiftLedStrip(rpm: Int) {
    val thresholds = listOf(8_000, 9_500, 10_500, 11_500, 12_200, 13_000)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        thresholds.forEachIndexed { idx, threshold ->
            val lit = rpm >= threshold
            val activeColor = when {
                idx >= 4 -> KawahariPalette.Redline
                idx >= 2 -> KawahariPalette.AmberAlert
                else -> KawahariPalette.KawasakiBright
            }
            Box(
                modifier = Modifier.weight(1f).height(9.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (lit) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(9.dp)
                            .clip(CircleShape)
                            .background(activeColor.copy(alpha = 0.35f)),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (lit) activeColor else Color(0xFF1D2730)),
                )
            }
        }
    }
}

@Composable
internal fun H2TachometerCluster(
    hasLiveBike: Boolean,
    rpm: Int,
    speedText: String,
    speedLabel: String,
    gearLabel: String,
    isShiftPoint: Boolean,
    frameMs: Float,
    jpegKb: Int,
    fps: Float,
) {
    val animRpm by animateFloatAsState(
        targetValue = rpm.coerceIn(0, 14_000).toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "rpm-arc",
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Dedicated upper semi-circular RPM arc with ONLY hero SPEED cleanly nested inside its open center (zero overlap!)
        Box(
            modifier = Modifier.fillMaxWidth().height(118.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val colors = KawahariPalette.current
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 10.dp.toPx()
                val diameter = minOf(size.width * 0.72f, (size.height - strokeW) * 1.92f)
                val arcSize = Size(diameter, diameter)
                val topLeft = Offset((size.width - diameter) / 2f, strokeW * 0.8f)
                val startAngle = 195f
                val totalSweep = 150f
                val redFraction = 12_000f / 14_000f

                drawArc(
                    color = if (colors.isDark) Color(0xFF1A242E) else Color(0xFFD6E0EA),
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
                drawArc(
                    color = colors.redline.copy(alpha = 0.25f),
                    startAngle = startAngle + totalSweep * redFraction,
                    sweepAngle = totalSweep * (1f - redFraction),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )

                val frac = (animRpm / 14_000f).coerceIn(0f, 1f)
                val greenSweep = totalSweep * frac.coerceAtMost(redFraction)
                if (greenSweep > 0.5f) {
                    drawArc(
                        brush = Brush.horizontalGradient(
                            listOf(colors.kawasakiDeep, colors.kawasakiGreen, colors.kawasakiBright),
                        ),
                        startAngle = startAngle,
                        sweepAngle = greenSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                }
                if (frac > redFraction) {
                    drawArc(
                        color = colors.redline,
                        startAngle = startAngle + totalSweep * redFraction,
                        sweepAngle = totalSweep * (frac - redFraction),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 2.dp),
            ) {
                Text(
                    text = speedText,
                    style = TextStyle(
                        fontFamily = KawahariFonts.Numeric,
                        fontWeight = FontWeight.Bold,
                        fontSize = 56.sp,
                        fontFeatureSettings = "tnum",
                        color = KawahariPalette.TextPrimary,
                    ),
                )
                Text(
                    text = speedLabel,
                    fontFamily = KawahariFonts.Display,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
        }

        // Clean separated Gear & RPM telemetry tray below the arc — impossible to overlap on any screen size!
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(KawahariPalette.VoidBlack)
                .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = gearLabel,
                    style = TextStyle(
                        fontFamily = KawahariFonts.Numeric,
                        fontWeight = FontWeight.Bold,
                        fontSize = 36.sp,
                        fontFeatureSettings = "tnum",
                        color = when {
                            !hasLiveBike -> KawahariPalette.TextMuted
                            isShiftPoint -> KawahariPalette.AmberAlert
                            else -> KawahariPalette.KawasakiBright
                        },
                    ),
                )
                Text("GEAR", fontFamily = KawahariFonts.Display, fontSize = 9.sp, letterSpacing = 1.2.sp, color = KawahariPalette.TextMuted)
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(34.dp)
                    .background(KawahariPalette.HairlineBorder),
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hasLiveBike) String.format(Locale.US, "%.1fk", rpm / 1000f) else "—",
                    style = TextStyle(
                        fontFamily = KawahariFonts.Numeric,
                        fontWeight = FontWeight.Bold,
                        fontSize = 34.sp,
                        fontFeatureSettings = "tnum",
                        color = when {
                            !hasLiveBike -> KawahariPalette.TextMuted
                            rpm >= 12_000 -> KawahariPalette.Redline
                            else -> KawahariPalette.TextPrimary
                        },
                    ),
                )
                Text("RPM", fontFamily = KawahariFonts.Display, fontSize = 9.sp, letterSpacing = 1.2.sp, color = KawahariPalette.TextMuted)
            }
        }

        if (hasLiveBike) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(KawahariPalette.VoidBlack)
                    .padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TelemetryStat(String.format(Locale.US, "%.1f", frameMs), "render+jpg ms", KawahariPalette.RouteCyan)
                TelemetryStat("${jpegKb} KB", "frame size", KawahariPalette.TextPrimary)
                TelemetryStat(String.format(Locale.US, "%.0f", fps), "dash fps", KawahariPalette.KawasakiBright)
            }
        } else {
            Text(
                text = "Live RPM, gear & fuel telemetry activate automatically once linked to the H2 SX.",
                fontSize = 11.sp,
                color = KawahariPalette.TextMuted,
            )
        }
    }
}
