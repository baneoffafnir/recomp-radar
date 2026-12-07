package app.radar.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.radar.R
import app.radar.data.Prefs
import app.radar.data.ThemeMode

val Brand = Color(0xFF2EE6A6)
val BrandDeep = Color(0xFF0E9F72)
val Blip = Color(0xFFFF5C8A)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun grotesk(weight: Int) = Font(
    R.font.space_grotesk,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Grotesk = FontFamily(grotesk(400), grotesk(500), grotesk(600), grotesk(700))

private val base = Typography()
private val AppTypography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold),
    displayMedium = base.displayMedium.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold),
    displaySmall = base.displaySmall.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold),
    headlineLarge = base.headlineLarge.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    headlineSmall = base.headlineSmall.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = base.titleLarge.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, lineHeight = 21.sp),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
    labelSmall = base.labelSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private fun darkScheme(amoled: Boolean) = darkColorScheme(
    primary = Brand,
    onPrimary = Color(0xFF00281B),
    primaryContainer = Color(0xFF0C3B2C),
    onPrimaryContainer = Color(0xFFA6F5D6),
    secondary = Blip,
    onSecondary = Color(0xFF3A0013),
    secondaryContainer = Color(0xFF26303A),
    onSecondaryContainer = Color(0xFFE3E8EE),
    tertiary = Color(0xFF8AB4FF),
    background = if (amoled) Color.Black else Color(0xFF0B0D10),
    onBackground = Color(0xFFE8ECF1),
    surface = if (amoled) Color.Black else Color(0xFF0B0D10),
    onSurface = Color(0xFFE8ECF1),
    surfaceVariant = if (amoled) Color(0xFF111418) else Color(0xFF1A1F26),
    onSurfaceVariant = Color(0xFF98A2B0),
    surfaceContainerLowest = if (amoled) Color.Black else Color(0xFF08090B),
    surfaceContainerLow = if (amoled) Color(0xFF07080A) else Color(0xFF101318),
    surfaceContainer = if (amoled) Color(0xFF0C0E11) else Color(0xFF14181D),
    surfaceContainerHigh = if (amoled) Color(0xFF121519) else Color(0xFF1A1F25),
    surfaceContainerHighest = if (amoled) Color(0xFF181C21) else Color(0xFF21272E),
    outline = Color(0xFF39414C),
    outlineVariant = if (amoled) Color(0xFF1A1E23) else Color(0xFF222830),
    error = Color(0xFFFF6B6B),
)

private val lightScheme = lightColorScheme(
    primary = BrandDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC9F7E4),
    onPrimaryContainer = Color(0xFF00382A),
    secondary = Color(0xFFE0306A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E8EE),
    onSecondaryContainer = Color(0xFF1A1F26),
    tertiary = Color(0xFF2F6FE0),
    background = Color(0xFFF5F7F9),
    onBackground = Color(0xFF0E1116),
    surface = Color(0xFFF5F7F9),
    onSurface = Color(0xFF0E1116),
    surfaceVariant = Color(0xFFE6EAEF),
    onSurfaceVariant = Color(0xFF586271),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFCFD),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEEF1F4),
    surfaceContainerHighest = Color(0xFFE6EAEF),
    outline = Color(0xFFBAC2CC),
    outlineVariant = Color(0xFFDDE2E8),
)

@Immutable
data class RadarColors(val isDark: Boolean)

val LocalRadarColors = staticCompositionLocalOf { RadarColors(true) }

@Composable
fun isDarkTheme(prefs: Prefs): Boolean = when (prefs.theme) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Dark -> true
    ThemeMode.Light -> false
}

@Composable
fun RadarTheme(prefs: Prefs, content: @Composable () -> Unit) {
    val dark = isDarkTheme(prefs)
    val ctx = LocalContext.current
    val scheme: ColorScheme = when {
        prefs.dynamicColor && dark -> dynamicDarkColorScheme(ctx).let {
            if (prefs.amoled) it.copy(background = Color.Black, surface = Color.Black) else it
        }
        prefs.dynamicColor -> dynamicLightColorScheme(ctx)
        dark -> darkScheme(prefs.amoled)
        else -> lightScheme
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalRadarColors provides RadarColors(dark)) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}

/** Parses "#RRGGBB" from the catalog; falls back to the brand color. */
fun parseColor(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(Brand)

/** Category colors are tuned for dark backgrounds; darken them a bit for light mode. */
@Composable
fun categoryColor(hex: String): Color {
    val c = parseColor(hex)
    return if (LocalRadarColors.current.isDark) c else Color(
        red = c.red * 0.72f, green = c.green * 0.72f, blue = c.blue * 0.72f, alpha = 1f,
    )
}

val Mono = TextStyle(fontFamily = FontFamily.Monospace)
