package ua.zt.zturozklad.ui.theme

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ua.zt.zturozklad.domain.model.ColorPaletteId
import ua.zt.zturozklad.domain.model.ThemeMode

val UnslopEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Immutable
data class RozkladColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSubtle: Color,
    val lectureInk: Color,
    val practiceInk: Color,
    val labInk: Color,
    val positive: Color,
    val negative: Color,
    val warningBg: Color,
    val warningBorder: Color,
    val warningText: Color,
    val shelterBg: Color,
    val shelterText: Color
)

val LocalRozkladColors = staticCompositionLocalOf<RozkladColors> {
    error("RozkladColors not provided")
}

object RozkladTheme {
    val colors: RozkladColors
        @Composable get() = LocalRozkladColors.current
}

fun buildRozkladColors(
    palette: ColorPaletteId,
    isDark: Boolean,
    dynamicAccent: Color? = null,
    customAccentArgb: Long = 0xFF3B82F6L
): RozkladColors {
    val ramp = when (palette) {
        ColorPaletteId.WARM -> if (isDark) WarmDarkRamp else WarmLightRamp
        ColorPaletteId.INK -> if (isDark) InkDarkRamp else InkLightRamp
        else -> if (isDark) GraphiteDarkRamp else GraphiteLightRamp
    }

    val rawAccent = when (palette) {
        ColorPaletteId.DYNAMIC -> dynamicAccent ?: if (isDark) Color(0xFF4F8FF7) else Color(0xFF1D4ED8)
        ColorPaletteId.COBALT -> if (isDark) Color(0xFF4F8FF7) else Color(0xFF1D4ED8)
        ColorPaletteId.GRAPHITE -> if (isDark) Color(0xFFEDEDED) else Color(0xFF171717)
        ColorPaletteId.WARM -> if (isDark) Color(0xFFE09F3E) else Color(0xFFB45309)
        ColorPaletteId.SAGE -> if (isDark) Color(0xFF4CC38A) else Color(0xFF15803D)
        ColorPaletteId.INK -> if (isDark) Color(0xFF38BDF8) else Color(0xFF0369A1)
        ColorPaletteId.CUSTOM -> adaptCustomAccent(Color(customAccentArgb.toInt()), isDark)
    }

    val onAccent = if (rawAccent.luminance() > 0.42f) Color(0xFF121214) else Color(0xFFFAFAFA)

    return RozkladColors(
        isDark = isDark,
        background = ramp.background,
        surface = ramp.surface,
        surfaceRaised = ramp.surfaceRaised,
        hairline = ramp.textPrimary.copy(alpha = if (isDark) 0.08f else 0.09f),
        textPrimary = ramp.textPrimary,
        textSecondary = ramp.textSecondary,
        textMuted = ramp.textMuted,
        accent = rawAccent,
        onAccent = onAccent,
        accentSubtle = rawAccent.copy(alpha = if (isDark) 0.14f else 0.10f),
        lectureInk = if (isDark) Color(0xFF60A5FA) else Color(0xFF1D4ED8),
        practiceInk = if (isDark) Color(0xFF4CC38A) else Color(0xFF15803D),
        labInk = if (isDark) Color(0xFFE09F3E) else Color(0xFFB45309),
        positive = if (isDark) Color(0xFF4CC38A) else Color(0xFF16A34A),
        negative = if (isDark) Color(0xFFE5484D) else Color(0xFFDC2626),
        warningBg = if (isDark) Color(0xFF221E16) else Color(0xFFFAF5E8),
        warningBorder = if (isDark) Color(0x38E09F3E) else Color(0x33B45309),
        warningText = if (isDark) Color(0xFFE6D5B8) else Color(0xFF5C4418),
        shelterBg = if (isDark) Color(0xFF1E2228) else Color(0xFFEEF2F6),
        shelterText = if (isDark) Color(0xFFB8C4D4) else Color(0xFF334155)
    )
}

/**
 * Адаптує обраний користувачем колір, щоб він не губився на темному або світлому фоні.
 */
private fun adaptCustomAccent(color: Color, isDark: Boolean): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(
        (color.red * 255).toInt(),
        (color.green * 255).toInt(),
        (color.blue * 255).toInt(),
        hsv
    )
    if (isDark) {
        if (hsv[2] < 0.55f) hsv[2] = 0.68f
    } else {
        if (hsv[2] > 0.78f && hsv[1] > 0.15f) hsv[2] = 0.65f
    }
    return Color(android.graphics.Color.HSVToColor(hsv))
}

fun palettePreviewAccent(
    palette: ColorPaletteId,
    isDark: Boolean,
    customAccentArgb: Long = 0xFF3B82F6L
): Color = when (palette) {
    ColorPaletteId.DYNAMIC -> if (isDark) Color(0xFF7CA8F8) else Color(0xFF2563EB)
    ColorPaletteId.COBALT -> if (isDark) Color(0xFF4F8FF7) else Color(0xFF1D4ED8)
    ColorPaletteId.GRAPHITE -> if (isDark) Color(0xFFEDEDED) else Color(0xFF171717)
    ColorPaletteId.WARM -> if (isDark) Color(0xFFE09F3E) else Color(0xFFB45309)
    ColorPaletteId.SAGE -> if (isDark) Color(0xFF4CC38A) else Color(0xFF15803D)
    ColorPaletteId.INK -> if (isDark) Color(0xFF38BDF8) else Color(0xFF0369A1)
    ColorPaletteId.CUSTOM -> Color(customAccentArgb.toInt())
}

private data class NeutralRamp(
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

private val GraphiteDarkRamp = NeutralRamp(
    background = Color(0xFF141415),
    surface = Color(0xFF19191B),
    surfaceRaised = Color(0xFF232325),
    textPrimary = Color(0xFFEDEDED),
    textSecondary = Color(0xFFA1A1A6),
    textMuted = Color(0xFF85858B)
)

private val GraphiteLightRamp = NeutralRamp(
    background = Color(0xFFFAFAFA),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFF4F4F5),
    textPrimary = Color(0xFF171717),
    textSecondary = Color(0xFF525252),
    textMuted = Color(0xFF737373)
)

private val WarmDarkRamp = NeutralRamp(
    background = Color(0xFF161513),
    surface = Color(0xFF1C1A18),
    surfaceRaised = Color(0xFF262421),
    textPrimary = Color(0xFFEFE9DE),
    textSecondary = Color(0xFFAAA398),
    textMuted = Color(0xFF8A847A)
)

private val WarmLightRamp = NeutralRamp(
    background = Color(0xFFF7F4EE),
    surface = Color(0xFFFDFBF7),
    surfaceRaised = Color(0xFFEFE9DF),
    textPrimary = Color(0xFF1F1B16),
    textSecondary = Color(0xFF5E554A),
    textMuted = Color(0xFF7B7266)
)

private val InkDarkRamp = NeutralRamp(
    background = Color(0xFF0B0D14),
    surface = Color(0xFF11141C),
    surfaceRaised = Color(0xFF1A1E28),
    textPrimary = Color(0xFFEEF0F5),
    textSecondary = Color(0xFFA3A9B8),
    textMuted = Color(0xFF7A8296)
)

private val InkLightRamp = NeutralRamp(
    background = Color(0xFFF5F7FA),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFECEFF4),
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF4B5565),
    textMuted = Color(0xFF6B7487)
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    )
)

@Composable
fun ZtuRozkladTheme(
    themeMode: ThemeMode,
    colorPalette: ColorPaletteId,
    customAccentArgb: Long = 0xFF3B82F6L,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val dynamicAccent = if (colorPalette == ColorPaletteId.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isDark) dynamicDarkColorScheme(context).primary else dynamicLightColorScheme(context).primary
    } else {
        null
    }

    val rozkladColors = remember(colorPalette, isDark, dynamicAccent, customAccentArgb) {
        buildRozkladColors(
            palette = colorPalette,
            isDark = isDark,
            dynamicAccent = dynamicAccent,
            customAccentArgb = customAccentArgb
        )
    }

    val m3Scheme = remember(rozkladColors) {
        if (rozkladColors.isDark) {
            darkColorScheme(
                primary = rozkladColors.accent,
                onPrimary = rozkladColors.onAccent,
                background = rozkladColors.background,
                onBackground = rozkladColors.textPrimary,
                surface = rozkladColors.surface,
                onSurface = rozkladColors.textPrimary,
                surfaceVariant = rozkladColors.surfaceRaised,
                onSurfaceVariant = rozkladColors.textSecondary,
                outline = rozkladColors.hairline,
                error = rozkladColors.negative
            )
        } else {
            lightColorScheme(
                primary = rozkladColors.accent,
                onPrimary = rozkladColors.onAccent,
                background = rozkladColors.background,
                onBackground = rozkladColors.textPrimary,
                surface = rozkladColors.surface,
                onSurface = rozkladColors.textPrimary,
                surfaceVariant = rozkladColors.surfaceRaised,
                onSurfaceVariant = rozkladColors.textSecondary,
                outline = rozkladColors.hairline,
                error = rozkladColors.negative
            )
        }
    }

    CompositionLocalProvider(LocalRozkladColors provides rozkladColors) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = AppTypography,
            content = content
        )
    }
}
