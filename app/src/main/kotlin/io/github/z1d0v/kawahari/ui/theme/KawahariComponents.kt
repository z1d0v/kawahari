package io.github.z1d0v.kawahari.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Vector Concept #3 "Katana River Monogram" (川針):
 * Three slanted Kawasaki Green strokes forming both 川 (River Mark) and K,
 * cleanly sliced by a tapering crisp white katana blade (針). Zero red, zero analog needle.
 */
@Composable
fun KawahariLogoMark(
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
) {
    val colors = KawahariPalette.current
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = w / 108f

        // Obsidian badge frame with subtle emerald core glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF122719), colors.voidBlack),
                center = Offset(w / 2f, h / 2f),
                radius = w * 0.55f,
            ),
            radius = w * 0.49f,
        )
        drawCircle(
            color = colors.kawasakiGreen.copy(alpha = 0.45f),
            radius = w * 0.485f,
            style = Stroke(width = w * 0.025f),
        )

        fun poly(vararg pts: Pair<Float, Float>): Path = Path().apply {
            moveTo(pts[0].first * s, pts[0].second * s)
            for (i in 1 until pts.size) lineTo(pts[i].first * s, pts[i].second * s)
            close()
        }

        // Stroke 1 (Left 川 bar)
        drawPath(
            poly(45.8f to 31f, 53.4f to 31f, 43.4f to 54.6f, 35.6f to 56.3f),
            color = colors.kawasakiGreen,
        )
        drawPath(
            poly(33.2f to 61.6f, 40.9f to 59.9f, 33.8f to 76.5f, 26.2f to 76.5f),
            color = colors.kawasakiGreen,
        )

        // Stroke 2 (Center 川 bar — deep Kawasaki racing green)
        drawPath(
            poly(59.2f to 31f, 66.8f to 31f, 57.7f to 51.5f, 50.1f to 53.2f),
            color = Color(0xFF115E30),
        )
        drawPath(
            poly(47.8f to 58.3f, 55.4f to 56.6f, 47.2f to 76.5f, 39.6f to 76.5f),
            color = Color(0xFF156D37),
        )

        // Stroke 3 (Right 川 bar splitting into K arms — luminous Kawasaki lime)
        drawPath(
            poly(72.6f to 31f, 80.2f to 31f, 71.2f to 48.6f, 63.5f to 50.3f),
            color = colors.kawasakiBright,
        )
        drawPath(
            poly(61.6f to 55.2f, 69.0f to 53.5f, 79.0f to 76.5f, 71.2f to 76.5f),
            color = colors.kawasakiBright,
        )

        // Razor-white tapering katana blade (針)
        drawPath(
            poly(17.5f to 60.4f, 89.5f to 44.8f, 89.5f to 46.6f, 24.8f to 63.6f),
            color = Color(0xFFF7FAFC),
        )
    }
}

/**
 * Machined H2 SX instrument card: tight 10dp alloy corners, 1px top-lit specular border,
 * and a razor-thin 2dp Kawasaki Green trellis bar along the top edge when highlighted.
 */
@Composable
fun MachinedCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val activeColors = KawahariPalette.current
    val shape = RoundedCornerShape(10.dp)
    val borderBrush = if (highlighted) {
        Brush.verticalGradient(
            listOf(activeColors.kawasakiGreen.copy(alpha = 0.7f), activeColors.hairlineBorder),
        )
    } else {
        Brush.verticalGradient(
            listOf(activeColors.cardBorderTop, activeColors.hairlineBorder),
        )
    }
    val bgBrush = if (highlighted) {
        Brush.verticalGradient(listOf(activeColors.highlightTop, activeColors.carbonSurface))
    } else {
        Brush.verticalGradient(listOf(activeColors.cardTop, activeColors.carbonSurface))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgBrush)
            .drawWithContent {
                drawContent()
                if (highlighted) {
                    drawRect(
                        color = activeColors.kawasakiBright,
                        topLeft = Offset.Zero,
                        size = Size(size.width, 2.dp.toPx()),
                    )
                }
            }
            .border(1.dp, borderBrush, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        fontFamily = KawahariFonts.Display,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        letterSpacing = 1.6.sp,
        color = KawahariPalette.TextMuted,
    )
}

/**
 * Quiet H2 SX glass-cockpit status readout: single 6dp semantic dot + crisp tracked label.
 * No capsule shell, no decorative border.
 */
@Composable
fun StatusPill(
    label: String,
    dotColor: Color,
    pulsing: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val pulseAlpha = if (pulsing) {
        val inf = rememberInfiniteTransition(label = "status-pulse")
        val a by inf.animateFloat(
            initialValue = 0.30f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "dot-alpha",
        )
        a
    } else 1f

    Row(
        modifier = modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = pulseAlpha)),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontFamily = KawahariFonts.Mono,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            color = if (dotColor == KawahariPalette.TextMuted) KawahariPalette.TextMuted else KawahariPalette.TextPrimary,
        )
    }
}

/**
 * Billet switchgear segmented selector: tight 8dp track, concentric 5dp active detent,
 * and a razor 2dp Kawasaki Green bottom indicator bar.
 */
@Composable
fun <T> SegmentedPillRow(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val activeColors = KawahariPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(KawahariPalette.VoidBlack)
            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEach { item ->
            val active = item == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (active) KawahariPalette.ElevatedSlate else Color.Transparent)
                    .drawWithContent {
                        drawContent()
                        if (active) {
                            val barH = 2.dp.toPx()
                            drawRect(
                                color = activeColors.kawasakiBright,
                                topLeft = Offset(0f, size.height - barH),
                                size = Size(size.width, barH),
                            )
                        }
                    }
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(item)
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = labelOf(item),
                    fontFamily = KawahariFonts.Display,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) KawahariPalette.TextPrimary else KawahariPalette.TextMuted,
                )
            }
        }
    }
}

data class TelemetryCheckItem(
    val label: String,
    val ok: Boolean,
    val warnWhenFalse: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

/**
 * Flush hairline-divided cockpit telemetry strip (replaces noisy boxed pre-flight/readiness pills).
 * Color appears only as a 6dp semantic dot — or a subtle amber wash when an item genuinely needs action.
 */
@Composable
fun TelemetryCheckStrip(
    items: List<TelemetryCheckItem>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(KawahariPalette.VoidBlack)
            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { idx, item ->
            if (idx > 0) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(KawahariPalette.HairlineBorder),
                )
            }
            val isWarn = !item.ok && item.warnWhenFalse
            val dotColor = when {
                item.ok -> KawahariPalette.KawasakiBright
                isWarn -> KawahariPalette.AmberAlert
                else -> KawahariPalette.TextMuted.copy(alpha = 0.5f)
            }
            val textColor = when {
                item.ok -> KawahariPalette.TextPrimary
                isWarn -> KawahariPalette.AmberAlert
                else -> KawahariPalette.TextMuted
            }
            val clickMod = if (item.onClick != null) Modifier.clickable(onClick = item.onClick) else Modifier
            Row(
                modifier = Modifier
                    .weight(1f)
                    .background(if (isWarn) KawahariPalette.AmberAlert.copy(alpha = 0.11f) else Color.Transparent)
                    .then(clickMod)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = item.label,
                    fontFamily = KawahariFonts.Display,
                    fontSize = 10.sp,
                    fontWeight = if (isWarn || item.ok) FontWeight.SemiBold else FontWeight.Medium,
                    letterSpacing = 0.4.sp,
                    color = textColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun KawahariToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                color = KawahariPalette.TextPrimary,
                fontSize = 14.sp,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = TextStyle(
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        lineBreak = LineBreak.Heading,
                        color = KawahariPalette.TextMuted,
                    ),
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(it)
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = if (KawahariPalette.isDark) Color.Black else Color.White,
                checkedTrackColor = KawahariPalette.KawasakiBright,
                uncheckedThumbColor = KawahariPalette.TextMuted,
                uncheckedTrackColor = KawahariPalette.VoidBlack,
                uncheckedBorderColor = KawahariPalette.HairlineBorder,
            ),
        )
    }
}

@Composable
fun TelemetryStat(
    value: String,
    unit: String,
    accent: Color = KawahariPalette.TextPrimary,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = TextStyle(
                fontFamily = KawahariFonts.Numeric,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                fontFeatureSettings = "tnum",
                color = accent,
            ),
        )
        Text(
            text = unit.uppercase(),
            fontFamily = KawahariFonts.Display,
            fontSize = 9.sp,
            letterSpacing = 1.0.sp,
            color = KawahariPalette.TextMuted,
        )
    }
}
