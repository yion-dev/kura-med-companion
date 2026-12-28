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
    canvas = Color(0xFF000000),
    surfaceGlass = Color(0x99121417),
    surfaceCard = Color(0xCC0D0E10),
    hairline = Color(0x2EFFFFFF),
    hairlineStrong = Color(0x88FFFFFF),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFC4C8D0),
    textMuted = Color(0xFF959BA6),
    pillWhiteBg = Color(0xFFFFFFFF),
    pillWhiteFg = Color(0xFF000000),
    auraTeal = Color(0xFF2D5566),
    auraWarm = Color(0xFF664430),
    auraMatchPrimary = Color(0xFF4F8228),
    auraMatchSecondary = Color(0xFF7C7327),
    auraUncertainPrimary = Color(0xFF9C4E2B),
    auraUncertainSecondary = Color(0xFF8C6E25),
    auraNoMatchPrimary = Color(0xFF8B2229),
    auraNoMatchSecondary = Color(0xFF4A1A1E),
    accentSage = Color(0xFF8ED05A),
    accentAmber = Color(0xFFF3B353),
    accentCrimson = Color(0xFFF87171),
    isLight = false,
    isHighContrast = false,
    subtleFill = Color(0x14FFFFFF),
    chipBg = Color(0x8C000000),
    chipSelectedBg = Color(0xFFF4F3EF),
    chipSelectedFg = Color(0xFF000000),
    dockBg = Color(0xFF060708),
    dockTint = Color(0xCC050607),
    dialogBg = Color(0xFF0E1013),
    dialogSurface = Color(0xFF171A1F),
    overdueBg = Color(0xDB2B1316),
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
    canvas = Color(0xFFF6F3EC),
    surfaceGlass = Color(0xD9FFFFFF),
    surfaceCard = Color(0xEBFFFFFF),
    hairline = Color(0x1F1A1713),
    hairlineStrong = Color(0x471A1713),
    textPrimary = Color(0xFF151412),
    textSecondary = Color(0xFF47433D),
    textMuted = Color(0xFF6B655D),
    pillWhiteBg = Color(0xFF161513),
    pillWhiteFg = Color(0xFFFAF8F4),
    auraTeal = Color(0xFF9AC8D6),
    auraWarm = Color(0xFFE6BC9F),
    auraMatchPrimary = Color(0xFF9ED997),
    auraMatchSecondary = Color(0xFFDAE29A),
    auraUncertainPrimary = Color(0xFFF0C68C),
    auraUncertainSecondary = Color(0xFFECC3A6),
    auraNoMatchPrimary = Color(0xFFEBA8AC),
    auraNoMatchSecondary = Color(0xFFE2B4C2),
    accentSage = Color(0xFF1E6E3B),
    accentAmber = Color(0xFFB45309),
    accentCrimson = Color(0xFFB91C1C),
    isLight = true,
    isHighContrast = false,
    subtleFill = Color(0x0D1A1713),
    chipBg = Color(0xCCFFFFFF),
    chipSelectedBg = Color(0xFF161513),
    chipSelectedFg = Color(0xFFFAF8F4),
    dockBg = Color(0xFFF6F3EC),
    dockTint = Color(0xD9F6F3EC),
    dialogBg = Color(0xFFFAF8F4),
    dialogSurface = Color(0xFFEDE8DF),
    overdueBg = Color(0xFFFDECEC),
)

val LocalObsidianTokens = staticCompositionLocalOf { OpenObsidianTokens }

private val ObsidianColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF1A1D21),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF8ED05A),
    onSecondary = Color(0xFF081404),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF0C0D0F),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF17191D),
    onSurfaceVariant = Color(0xFFB8BCC4),
    outline = Color(0x38FFFFFF),
    error = Color(0xFFF87171),
    onError = Color(0xFF2B0709),
)

private val DaylightColorScheme = lightColorScheme(
    primary = Color(0xFF161513),
    onPrimary = Color(0xFFFAF8F4),
    primaryContainer = Color(0xFFEDE8DF),
    onPrimaryContainer = Color(0xFF151412),
    secondary = Color(0xFF1E6E3B),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F3EC),
    onBackground = Color(0xFF151412),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF151412),
    surfaceVariant = Color(0xFFEDE8DF),
    onSurfaceVariant = Color(0xFF47433D),
    outline = Color(0x2E1A1713),
    error = Color(0xFFB91C1C),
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
    displayMode: AppDisplayMode = AppDisplayMode.OBSIDIAN_DARK,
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
