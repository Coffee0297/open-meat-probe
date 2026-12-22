package io.github.coffee0297.openmeatprobe.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.coffee0297.openmeatprobe.core.Stage
import kotlin.math.pow

/** The raw palette. Every colour used on a screen comes from here through [MaterialTheme.colorScheme] or [OmpTheme]. */
object Palette {
    val Ink = Color(0xFF101B33)
    val Muted = Color(0xFF46557A)
    val Tint = Color(0xFFEEF2FB)
    val TintSelected = Color(0xFFE6EDFD)
    val OnTintSelected = Color(0xFF143A9E)
    val Blue = Color(0xFF1D4FD8)
    val Amber = Color(0xFFFFB62E)
    val OnAmber = Color(0xFF2B1C00)
    val Red = Color(0xFFCF2438)
    val Teal = Color(0xFF0B6B63)
    val NavyPage = Color(0xFF0D1526)
    val NavySurface = Color(0xFF17223B)
}

/** One hero colour with its text colours. [onMuted] is a solid colour (not a transparency) so its contrast can be computed. */
@Immutable
class HeroColors(val container: Color, val on: Color) {
    val onMuted: Color = lerp(container, on, 0.93f)
    /** The take-out and goal lines and the translucent fill under the curve. */
    val fill: Color = on.copy(alpha = 0.18f)
    val isDark: Boolean get() = Contrast.luminance(container) < 0.18
}

/** The hero colour of each [Stage]; light and dark themes share the live colours, only the quiet states change. */
@Immutable
class HeroPalette(private val dark: Boolean) {
    fun of(stage: Stage): HeroColors = when (stage) {
        Stage.COOKING -> HeroColors(Palette.Blue, Color.White)
        Stage.NEARLY -> HeroColors(Palette.Amber, Palette.OnAmber)
        Stage.TAKE_OUT -> HeroColors(Palette.Red, Color.White)
        Stage.RESTING -> HeroColors(Palette.Teal, Color.White)
        Stage.DONE -> HeroColors(if (dark) Color(0xFF1F3566) else Palette.Ink, Color.White)
        Stage.NO_LIVE -> HeroColors(if (dark) Color(0xFF3A4764) else Color(0xFF4A5A78), Color.White)
    }
}

/** The theme's extras that Material's colour roles do not have. */
@Immutable
class OmpExtras(val hero: HeroPalette, val dark: Boolean, val warnFill: Color, val onWarnFill: Color)

val LocalOmp = staticCompositionLocalOf { OmpExtras(HeroPalette(false), false, Palette.Amber, Palette.OnAmber) }

object OmpTheme {
    val extras: OmpExtras @Composable @ReadOnlyComposable get() = LocalOmp.current
}

object Contrast {
    private fun channel(v: Float): Double { val c = v.toDouble(); return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) }
    fun luminance(c: Color): Double = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    /** WCAG contrast ratio of two opaque colours. */
    fun ratio(a: Color, b: Color): Double {
        val la = luminance(a); val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }
}

val LightScheme: ColorScheme = lightColorScheme(
    primary = Palette.Ink, onPrimary = Color.White,
    primaryContainer = Palette.TintSelected, onPrimaryContainer = Palette.OnTintSelected,
    secondary = Palette.Blue, onSecondary = Color.White,
    secondaryContainer = Palette.TintSelected, onSecondaryContainer = Palette.OnTintSelected,
    tertiary = Color(0xFF8A5300), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFF0D2), onTertiaryContainer = Palette.OnAmber,
    background = Color.White, onBackground = Palette.Ink,
    surface = Color.White, onSurface = Palette.Ink,
    surfaceVariant = Palette.Tint, onSurfaceVariant = Palette.Muted,
    surfaceTint = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF6F8FD), surfaceContainer = Palette.Tint,
    surfaceContainerHigh = Color(0xFFF3F6FD), surfaceContainerHighest = Color(0xFFDDE5F8),
    surfaceBright = Color.White, surfaceDim = Color(0xFFE3E8F4),
    error = Palette.Red, onError = Color.White,
    errorContainer = Color(0xFFFDE7EA), onErrorContainer = Color(0xFF6B0F1B),
    outline = Color(0xFF6B7899), outlineVariant = Color(0xFFD5DCEE),
    inverseSurface = Palette.Ink, inverseOnSurface = Color.White, inversePrimary = Color(0xFF9DB8FF),
    scrim = Color(0xFF000000),
)

val DarkScheme: ColorScheme = darkColorScheme(
    primary = Palette.TintSelected, onPrimary = Palette.Ink,
    primaryContainer = Color(0xFF1F3566), onPrimaryContainer = Color(0xFFDBE6FF),
    secondary = Color(0xFF8FB0FF), onSecondary = Palette.NavyPage,
    secondaryContainer = Color(0xFF2B4A8F), onSecondaryContainer = Color(0xFFDBE6FF),
    tertiary = Palette.Amber, onTertiary = Palette.OnAmber,
    tertiaryContainer = Color(0xFF4A3300), onTertiaryContainer = Color(0xFFFFE2A8),
    background = Palette.NavyPage, onBackground = Color(0xFFE8EDFA),
    surface = Palette.NavyPage, onSurface = Color(0xFFE8EDFA),
    surfaceVariant = Palette.NavySurface, onSurfaceVariant = Color(0xFFA9B6D6),
    surfaceTint = Palette.NavyPage,
    surfaceContainerLowest = Color(0xFF0A1120), surfaceContainerLow = Color(0xFF121C32), surfaceContainer = Palette.NavySurface,
    surfaceContainerHigh = Color(0xFF1F2C4A), surfaceContainerHighest = Color(0xFF263558),
    surfaceBright = Color(0xFF263558), surfaceDim = Palette.NavyPage,
    error = Color(0xFFFF8A95), onError = Color(0xFF4A0A12),
    errorContainer = Color(0xFF5A1520), onErrorContainer = Color(0xFFFFD9DD),
    outline = Color(0xFF8795BB), outlineVariant = Color(0xFF2C3A5C),
    inverseSurface = Color(0xFFE8EDFA), inverseOnSurface = Palette.Ink, inversePrimary = Palette.Blue,
    scrim = Color(0xFF000000),
)

private val Tnum = "tnum"

/** One type scale: body 16 sp, the core temperature 104 sp in medium weight with tight spacing and tabular digits. */
val OmpTypography = Typography(
    displayLarge = TextStyle(fontSize = 104.sp, lineHeight = 104.sp, fontWeight = FontWeight.Medium, letterSpacing = (-4).sp, fontFeatureSettings = Tnum),
    displayMedium = TextStyle(fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.Medium, letterSpacing = (-2).sp, fontFeatureSettings = Tnum),
    displaySmall = TextStyle(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1).sp, fontFeatureSettings = Tnum),
    headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = Tnum),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = Tnum),
    headlineSmall = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = Tnum),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, hyphens = androidx.compose.ui.text.style.Hyphens.Auto),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, hyphens = androidx.compose.ui.text.style.Hyphens.Auto),
    titleSmall = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, hyphens = androidx.compose.ui.text.style.Hyphens.Auto),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, hyphens = androidx.compose.ui.text.style.Hyphens.Auto),
    bodyMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, hyphens = androidx.compose.ui.text.style.Hyphens.Auto),
    bodySmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, hyphens = androidx.compose.ui.text.style.Hyphens.Auto),
    labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, hyphens = androidx.compose.ui.text.style.Hyphens.Auto),
    labelMedium = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, hyphens = androidx.compose.ui.text.style.Hyphens.Auto),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
)

val OmpShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun OpenMeatProbeTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val extras = OmpExtras(HeroPalette(dark), dark, Palette.Amber, Palette.OnAmber)
    CompositionLocalProvider(LocalOmp provides extras) {
        val scheme = if (dark) DarkScheme else LightScheme
        MaterialTheme(colorScheme = scheme, typography = OmpTypography, shapes = OmpShapes) {
            // plain layouts outside a Surface or Scaffold must still get readable text
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides scheme.onBackground, content = content)
        }
    }
}
