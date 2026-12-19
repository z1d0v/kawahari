package io.github.z1d0v.kawahari.ui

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
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.AppThemeMode
import io.github.z1d0v.kawahari.R

/**
 * Bundled SIL-OFL motorsport font families:
 * - Chakra Petch: angular Japanese-industrial headers & labels
 * - Barlow Condensed: razor-sharp OEM cluster numerals (speed, gear, distance)
 * - JetBrains Mono: crisp tabular live telemetry & diagnostics
 */
object KawahariFonts {
    val Display = FontFamily(
        Font(R.font.chakra_petch_medium, FontWeight.Medium),
        Font(R.font.chakra_petch_semibold, FontWeight.SemiBold),
        Font(R.font.chakra_petch_bold, FontWeight.Bold),
    )

    val Numeric = FontFamily(
        Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
        Font(R.font.barlow_condensed_bold, FontWeight.Bold),
    )

    val Mono = FontFamily(
        Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
    )
}

data class KawahariColors(
    val isDark: Boolean,
    val voidBlack: Color,
    val carbonSurface: Color,
    val elevatedSlate: Color,
    val glassSurface: Color,
    val hairlineBorder: Color,
    val specularEdge: Color,
    val cardTop: Color,
    val cardBorderTop: Color,
    val highlightTop: Color,
    val highlightBottom: Color,
    val kawasakiGreen: Color,
    val kawasakiBright: Color,
    val kawasakiDeep: Color,
    val kawasakiTint: Color,
    val emeraldGlow: Color,
    val amberAlert: Color,
    val redline: Color,
    val routeCyan: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
)

private val DarkKawahariColors = KawahariColors(
    isDark = true,
    voidBlack = Color(0xFF05080B),
    carbonSurface = Color(0xFF0C1218),
    elevatedSlate = Color(0xFF131D27),
    glassSurface = Color(0xEB0B1117),
    hairlineBorder = Color(0xFF202D3A),
    specularEdge = Color(0x28FFFFFF),
    cardTop = Color(0xFF121A22),
    cardBorderTop = Color(0xFF2D3E4E),
    highlightTop = Color(0xFF142B1B),
    highlightBottom = Color(0xFF0A140D),
    kawasakiGreen = Color(0xFF52B030),
    kawasakiBright = Color(0xFF79F247),
    kawasakiDeep = Color(0xFF0C7A3C),
    kawasakiTint = Color(0xFF102416),
    emeraldGlow = Color(0xFF183A20),
    amberAlert = Color(0xFFE4902F),
    redline = Color(0xFFFF3B24),
    routeCyan = Color(0xFF39C5F4),
    textPrimary = Color(0xFFF5F8FA),
    textSecondary = Color(0xFF93A5B7),
    textMuted = Color(0xFF5D7082),
)

private val LightKawahariColors = KawahariColors(
    isDark = false,
    voidBlack = Color(0xFFF2F5F8),
    carbonSurface = Color(0xFFFFFFFF),
    elevatedSlate = Color(0xFFE6ECF2),
    glassSurface = Color(0xF2FFFFFF),
    hairlineBorder = Color(0xFFD0DAE4),
    specularEdge = Color(0x40FFFFFF),
    cardTop = Color(0xFFFFFFFF),
    cardBorderTop = Color(0xFFC2D0DD),
    highlightTop = Color(0xFFEAF7EE),
    highlightBottom = Color(0xFFDDF2E3),
    kawasakiGreen = Color(0xFF2E8B22),
    kawasakiBright = Color(0xFF1B8A2D),
    kawasakiDeep = Color(0xFF0A6832),
    kawasakiTint = Color(0xFFE2F5E6),
    emeraldGlow = Color(0xFFCDEED6),
    amberAlert = Color(0xFFD07512),
    redline = Color(0xFFD92B18),
    routeCyan = Color(0xFF0284C7),
    textPrimary = Color(0xFF0D151C),
    textSecondary = Color(0xFF425466),
    textMuted = Color(0xFF6B7E90),
)

/**
 * Reactive Kawahari (川針) flagship motorsport palette supporting Dark & Light modes seamlessly
 * across both Composable UI and DrawScope canvases.
 */
object KawahariPalette {
    internal var active: KawahariColors by mutableStateOf(DarkKawahariColors)

    val isDark: Boolean get() = active.isDark
    val VoidBlack: Color get() = active.voidBlack
    val CarbonSurface: Color get() = active.carbonSurface
    val ElevatedSlate: Color get() = active.elevatedSlate
    val GlassSurface: Color get() = active.glassSurface
    val HairlineBorder: Color get() = active.hairlineBorder
    val SpecularEdge: Color get() = active.specularEdge
    val KawasakiGreen: Color get() = active.kawasakiGreen
    val KawasakiBright: Color get() = active.kawasakiBright
    val KawasakiDeep: Color get() = active.kawasakiDeep
    val KawasakiTint: Color get() = active.kawasakiTint
    val EmeraldGlow: Color get() = active.emeraldGlow
    val AmberAlert: Color get() = active.amberAlert
    val Redline: Color get() = active.redline
    val RouteCyan: Color get() = active.routeCyan
    val TextPrimary: Color get() = active.textPrimary
    val TextSecondary: Color get() = active.textSecondary
    val TextMuted: Color get() = active.textMuted
}

private val KawahariDarkColorScheme = darkColorScheme(
    primary = DarkKawahariColors.kawasakiGreen,
    onPrimary = Color.Black,
    primaryContainer = DarkKawahariColors.kawasakiDeep,
    onPrimaryContainer = DarkKawahariColors.textPrimary,
    secondary = DarkKawahariColors.kawasakiBright,
    onSecondary = Color.Black,
    background = DarkKawahariColors.voidBlack,
    onBackground = DarkKawahariColors.textPrimary,
    surface = DarkKawahariColors.carbonSurface,
    onSurface = DarkKawahariColors.textPrimary,
    surfaceVariant = DarkKawahariColors.elevatedSlate,
    onSurfaceVariant = DarkKawahariColors.textSecondary,
    outline = DarkKawahariColors.hairlineBorder,
    error = DarkKawahariColors.redline,
)

private val KawahariLightColorScheme = lightColorScheme(
    primary = LightKawahariColors.kawasakiGreen,
    onPrimary = Color.White,
    primaryContainer = LightKawahariColors.kawasakiTint,
    onPrimaryContainer = LightKawahariColors.textPrimary,
    secondary = LightKawahariColors.kawasakiBright,
    onSecondary = Color.White,
    background = LightKawahariColors.voidBlack,
    onBackground = LightKawahariColors.textPrimary,
    surface = LightKawahariColors.carbonSurface,
    onSurface = LightKawahariColors.textPrimary,
    surfaceVariant = LightKawahariColors.elevatedSlate,
    onSurfaceVariant = LightKawahariColors.textSecondary,
    outline = LightKawahariColors.hairlineBorder,
    error = LightKawahariColors.redline,
)

val KawahariTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = KawahariFonts.Display,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        letterSpacing = 0.2.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = KawahariFonts.Display,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        letterSpacing = 0.3.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = KawahariFonts.Display,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 1.4.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
    ),
)

@Composable
fun KawahariTheme(
    appThemeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val useDark = when (appThemeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }
    KawahariPalette.active = if (useDark) DarkKawahariColors else LightKawahariColors
    MaterialTheme(
        colorScheme = if (useDark) KawahariDarkColorScheme else KawahariLightColorScheme,
        typography = KawahariTypography,
        content = content,
    )
}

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
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = w / 108f

        // Obsidian badge frame with subtle emerald core glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF122719), KawahariPalette.VoidBlack),
                center = Offset(w / 2f, h / 2f),
                radius = w * 0.55f,
            ),
            radius = w * 0.49f,
        )
        drawCircle(
            color = KawahariPalette.KawasakiGreen.copy(alpha = 0.45f),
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
            color = KawahariPalette.KawasakiGreen,
        )
        drawPath(
            poly(33.2f to 61.6f, 40.9f to 59.9f, 33.8f to 76.5f, 26.2f to 76.5f),
            color = KawahariPalette.KawasakiGreen,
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
            color = KawahariPalette.KawasakiBright,
        )
        drawPath(
            poly(61.6f to 55.2f, 69.0f to 53.5f, 79.0f to 76.5f, 71.2f to 76.5f),
            color = KawahariPalette.KawasakiBright,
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
    val activeColors = KawahariPalette.active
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
