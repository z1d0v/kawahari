package io.github.z1d0v.kawahari.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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

val LocalKawahariColors = staticCompositionLocalOf { DarkKawahariColors }

/**
 * CompositionLocal-backed Kawahari (川針) flagship motorsport palette supporting Dark & Light modes
 * cleanly without mutating global singletons during composition.
 */
object KawahariPalette {
    val current: KawahariColors
        @Composable @ReadOnlyComposable get() = LocalKawahariColors.current

    val isDark: Boolean @Composable @ReadOnlyComposable get() = current.isDark
    val VoidBlack: Color @Composable @ReadOnlyComposable get() = current.voidBlack
    val CarbonSurface: Color @Composable @ReadOnlyComposable get() = current.carbonSurface
    val ElevatedSlate: Color @Composable @ReadOnlyComposable get() = current.elevatedSlate
    val GlassSurface: Color @Composable @ReadOnlyComposable get() = current.glassSurface
    val HairlineBorder: Color @Composable @ReadOnlyComposable get() = current.hairlineBorder
    val SpecularEdge: Color @Composable @ReadOnlyComposable get() = current.specularEdge
    val KawasakiGreen: Color @Composable @ReadOnlyComposable get() = current.kawasakiGreen
    val KawasakiBright: Color @Composable @ReadOnlyComposable get() = current.kawasakiBright
    val KawasakiDeep: Color @Composable @ReadOnlyComposable get() = current.kawasakiDeep
    val KawasakiTint: Color @Composable @ReadOnlyComposable get() = current.kawasakiTint
    val EmeraldGlow: Color @Composable @ReadOnlyComposable get() = current.emeraldGlow
    val AmberAlert: Color @Composable @ReadOnlyComposable get() = current.amberAlert
    val Redline: Color @Composable @ReadOnlyComposable get() = current.redline
    val RouteCyan: Color @Composable @ReadOnlyComposable get() = current.routeCyan
    val TextPrimary: Color @Composable @ReadOnlyComposable get() = current.textPrimary
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = current.textSecondary
    val TextMuted: Color @Composable @ReadOnlyComposable get() = current.textMuted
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
    val colors = if (useDark) DarkKawahariColors else LightKawahariColors
    CompositionLocalProvider(LocalKawahariColors provides colors) {
        MaterialTheme(
            colorScheme = if (useDark) KawahariDarkColorScheme else KawahariLightColorScheme,
            typography = KawahariTypography,
            content = content,
        )
    }
}
