package com.medassist.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medassist.app.AppDisplayMode
import com.medassist.app.AppLanguage
import com.medassist.app.TextSizeScale
import com.medassist.app.ui.LocalUiStrings
import com.medassist.app.ui.uiStringsFor

@Immutable
data class ObsidianTokens(
    val canvas: Color,
    val surfaceGlass: Color,
    val surfaceCard: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val pillWhiteBg: Color,
    val pillWhiteFg: Color,
    val auraTeal: Color,
    val auraWarm: Color,
    val auraMatchPrimary: Color,
    val auraMatchSecondary: Color,
    val auraUncertainPrimary: Color,
    val auraUncertainSecondary: Color,
    val auraNoMatchPrimary: Color,
    val auraNoMatchSecondary: Color,
    val accentSage: Color,
    val accentAmber: Color,
    val accentCrimson: Color,
    val isLight: Boolean = false,
    val isHighContrast: Boolean = false,
    val subtleFill: Color = Color(0x14FFFFFF),
    val chipBg: Color = Color(0x8C000000),
    val chipSelectedBg: Color = Color(0xFFF4F3EF),
    val chipSelectedFg: Color = Color(0xFF000000),
    val dockBg: Color = Color(0xFF060708),
    val dockTint: Color = Color(0xCC050607),
    val dialogBg: Color = Color(0xFF0E1013),
    val dialogSurface: Color = Color(0xFF171A1F),
    val overdueBg: Color = Color(0xDB2B1316),
)

private val OpenObsidianTokens = ObsidianTokens(
    canvas = Color(0xFF0C1210),
    surfaceGlass = Color(0xB3151E1B),
    surfaceCard = Color(0xE0141C19),
    hairline = Color(0x29DCECE4),
    hairlineStrong = Color(0x70DCECE4),
    textPrimary = Color(0xFFF3F7F4),
    textSecondary = Color(0xFFB8C7BF),
    textMuted = Color(0xFF8AA096),
    pillWhiteBg = Color(0xFF7CC89E),
    pillWhiteFg = Color(0xFF0A1913),
    auraTeal = Color(0xFF1F5246),
    auraWarm = Color(0xFF56432C),
    auraMatchPrimary = Color(0xFF3E7D4A),
    auraMatchSecondary = Color(0xFF5D7A39),
    auraUncertainPrimary = Color(0xFF98562C),
    auraUncertainSecondary = Color(0xFF856B27),
    auraNoMatchPrimary = Color(0xFF8C2A32),
    auraNoMatchSecondary = Color(0xFF4F1D22),
    accentSage = Color(0xFF7ED4A0),
    accentAmber = Color(0xFFF2B95E),
    accentCrimson = Color(0xFFF87C7C),
    isLight = false,
    isHighContrast = false,
    subtleFill = Color(0x17DCECE4),
    chipBg = Color(0xA6141D1A),
    chipSelectedBg = Color(0xFF7CC89E),
    chipSelectedFg = Color(0xFF0A1913),
    dockBg = Color(0xFF101714),
    dockTint = Color(0xD90E1512),
    dialogBg = Color(0xFF121A17),
    dialogSurface = Color(0xFF1B2622),
    overdueBg = Color(0xDB2E1619),
)

private val HighContrastDarkTokens = ObsidianTokens(
    canvas = Color(0xFF000000),
    surfaceGlass = Color(0xFF0E1014),
    surfaceCard = Color(0xFF111318),
    hairline = Color(0x99FFFFFF),
    hairlineStrong = Color(0xFFFFFFFF),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFF1F5F9),
    textMuted = Color(0xFFD1D5DB),
    pillWhiteBg = Color(0xFFFFFFFF),
    pillWhiteFg = Color(0xFF000000),
    auraTeal = Color(0xFF000000),
    auraWarm = Color(0xFF000000),
    auraMatchPrimary = Color(0xFF000000),
    auraMatchSecondary = Color(0xFF000000),
    auraUncertainPrimary = Color(0xFF000000),
    auraUncertainSecondary = Color(0xFF000000),
    auraNoMatchPrimary = Color(0xFF000000),
    auraNoMatchSecondary = Color(0xFF000000),
    accentSage = Color(0xFF4ADE80),
    accentAmber = Color(0xFFFACC15),
    accentCrimson = Color(0xFFFF6B6B),
    isLight = false,
    isHighContrast = true,
    subtleFill = Color(0x28FFFFFF),
    chipBg = Color(0xFF12141A),
    chipSelectedBg = Color(0xFFFFFFFF),
    chipSelectedFg = Color(0xFF000000),
    dockBg = Color(0xFF000000),
    dockTint = Color(0xF5000000),
    dialogBg = Color(0xFF0A0B0E),
    dialogSurface = Color(0xFF1A1D24),
    overdueBg = Color(0xFF3A0D12),
)

private val DaylightEditorialTokens = ObsidianTokens(
    canvas = Color(0xFFF7F5F0),
    surfaceGlass = Color(0xEBFFFFFF),
    surfaceCard = Color(0xF7FFFFFF),
    hairline = Color(0x1F16241E),
    hairlineStrong = Color(0x4216241E),
    textPrimary = Color(0xFF16241E),
    textSecondary = Color(0xFF42544B),
    textMuted = Color(0xFF64766D),
    pillWhiteBg = Color(0xFF1F5E4B),
    pillWhiteFg = Color(0xFFFAFBF9),
    auraTeal = Color(0xFFCBE3D5),
    auraWarm = Color(0xFFF1DFC7),
    auraMatchPrimary = Color(0xFF9ED997),
    auraMatchSecondary = Color(0xFFD4E7C5),
    auraUncertainPrimary = Color(0xFFF0C68C),
    auraUncertainSecondary = Color(0xFFECC3A6),
    auraNoMatchPrimary = Color(0xFFEBA8AC),
    auraNoMatchSecondary = Color(0xFFE2B4C2),
    accentSage = Color(0xFF1F6E4A),
    accentAmber = Color(0xFFB9640E),
    accentCrimson = Color(0xFFC23030),
    isLight = true,
    isHighContrast = false,
    subtleFill = Color(0x0D16241E),
    chipBg = Color(0xE0FFFFFF),
    chipSelectedBg = Color(0xFF1F5E4B),
    chipSelectedFg = Color(0xFFFAFBF9),
    dockBg = Color(0xFFF7F5F0),
    dockTint = Color(0xEBF7F5F0),
    dialogBg = Color(0xFFFAF9F5),
    dialogSurface = Color(0xFFEBE8E0),
    overdueBg = Color(0xFFFDF0EE),
)

val LocalObsidianTokens = staticCompositionLocalOf { DaylightEditorialTokens }

private val ObsidianColorScheme = darkColorScheme(
    primary = Color(0xFF7CC89E),
    onPrimary = Color(0xFF0A1913),
    primaryContainer = Color(0xFF1B2622),
    onPrimaryContainer = Color(0xFFF3F7F4),
    secondary = Color(0xFF7ED4A0),
    onSecondary = Color(0xFF0A1913),
    background = Color(0xFF0C1210),
    onBackground = Color(0xFFF3F7F4),
    surface = Color(0xFF141C19),
    onSurface = Color(0xFFF3F7F4),
    surfaceVariant = Color(0xFF1B2622),
    onSurfaceVariant = Color(0xFFB8C7BF),
    outline = Color(0x70DCECE4),
    error = Color(0xFFF87C7C),
    onError = Color(0xFF2B0709),
)

private val DaylightColorScheme = lightColorScheme(
    primary = Color(0xFF1F5E4B),
    onPrimary = Color(0xFFFAFBF9),
    primaryContainer = Color(0xFFEBE8E0),
    onPrimaryContainer = Color(0xFF16241E),
    secondary = Color(0xFF1F6E4A),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F5F0),
    onBackground = Color(0xFF16241E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16241E),
    surfaceVariant = Color(0xFFEBE8E0),
    onSurfaceVariant = Color(0xFF42544B),
    outline = Color(0x4216241E),
    error = Color(0xFFC23030),
    onError = Color(0xFFFFFFFF),
)

private val EditorialTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = 0.4.sp,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 26.sp,
        lineHeight = 33.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 20.sp,
        lineHeight = 27.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum",
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.15.sp,
        fontFeatureSettings = "tnum",
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.15.sp,
        fontFeatureSettings = "tnum",
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.15.sp,
        fontFeatureSettings = "tnum",
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.3.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.1.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.0.sp,
    ),
)

private val HighContrastTypography = Typography(
    displaySmall = EditorialTypography.displaySmall.copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = EditorialTypography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = EditorialTypography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = EditorialTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = EditorialTypography.bodyLarge.copy(fontWeight = FontWeight.Medium),
    bodyMedium = EditorialTypography.bodyMedium.copy(fontWeight = FontWeight.Medium),
    labelLarge = EditorialTypography.labelLarge.copy(fontWeight = FontWeight.Bold),
    labelMedium = EditorialTypography.labelMedium.copy(fontWeight = FontWeight.Bold),
    labelSmall = EditorialTypography.labelSmall.copy(fontWeight = FontWeight.Bold),
)

private val EditorialShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp),
)

object MedAssistThemeTokens {
    val colors: ObsidianTokens
        @Composable get() = LocalObsidianTokens.current
}

@Composable
fun MedAssistTheme(
    displayMode: AppDisplayMode = AppDisplayMode.DAYLIGHT_LIGHT,
    textSize: TextSizeScale = TextSizeScale.STANDARD,
    uiLanguage: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit,
) {
    val tokens = when (displayMode) {
        AppDisplayMode.OBSIDIAN_DARK -> OpenObsidianTokens
        AppDisplayMode.HIGH_CONTRAST_DARK -> HighContrastDarkTokens
        AppDisplayMode.DAYLIGHT_LIGHT -> DaylightEditorialTokens
    }
    val colorScheme = if (tokens.isLight) DaylightColorScheme else ObsidianColorScheme
    val typography = if (tokens.isHighContrast) HighContrastTypography else EditorialTypography
    val strings = remember(uiLanguage) { uiStringsFor(uiLanguage) }
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, textSize) {
        Density(
            density = baseDensity.density,
            fontScale = (baseDensity.fontScale * textSize.scale).coerceAtMost(1.65f),
        )
    }

    CompositionLocalProvider(
        LocalObsidianTokens provides tokens,
        LocalUiStrings provides strings,
        LocalDensity provides scaledDensity,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = EditorialShapes,
            content = content,
        )
    }
}
