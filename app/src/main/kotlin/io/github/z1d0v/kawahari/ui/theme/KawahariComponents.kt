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
import androidx.compose.ui.geometry.Offset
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
 * Machined dark surface with top-edge specular sheen and crisp hairline border.
 */
@Composable
fun MachinedCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val activeColors = KawahariPalette.current
    val borderBrush = if (highlighted) {
        Brush.verticalGradient(
            listOf(activeColors.kawasakiBright.copy(alpha = 0.85f), activeColors.kawasakiDeep.copy(alpha = 0.5f)),
        )
    } else {
        Brush.verticalGradient(
            listOf(activeColors.cardBorderTop, activeColors.hairlineBorder),
        )
    }
    val bgBrush = if (highlighted) {
        Brush.verticalGradient(listOf(activeColors.highlightTop, activeColors.highlightBottom))
    } else {
        Brush.verticalGradient(listOf(activeColors.cardTop, activeColors.carbonSurface))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bgBrush)
            .border(1.dp, borderBrush, RoundedCornerShape(18.dp))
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
            initialValue = 0.25f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "dot-alpha",
        )
        a
    } else 1f

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(KawahariPalette.ElevatedSlate)
            .border(1.dp, dotColor.copy(alpha = 0.45f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = pulseAlpha)),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontFamily = KawahariFonts.Display,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = KawahariPalette.TextPrimary,
        )
    }
}

@Composable
fun <T> SegmentedPillRow(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(KawahariPalette.VoidBlack)
            .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(12.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        items.forEach { item ->
            val active = item == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (active) Brush.verticalGradient(listOf(Color(0xFF138F46), KawahariPalette.KawasakiDeep))
                        else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)),
                    )
                    .border(
                        width = if (active) 1.dp else 0.dp,
                        color = if (active) KawahariPalette.KawasakiBright.copy(alpha = 0.75f) else Color.Transparent,
                        shape = RoundedCornerShape(9.dp),
                    )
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
                    color = if (active) Color.White else KawahariPalette.TextSecondary,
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
