package com.medassist.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.medassist.app.ui.theme.MedAssistThemeTokens
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import java.io.File
import java.util.Calendar

enum class AuraMood {
    MORNING,
    AFTERNOON,
    EVENING,
    PILLS,
    ROUTINE,
    PROFILE,
    MATCH,
    UNCERTAIN,
    NO_MATCH,
    PURE_BLACK,
}

enum class MainTab(val label: String, val icon: ImageVector) {
    TODAY("TODAY", AppIcons.Home),
    PILLS("PILLS", AppIcons.Pill),
    ROUTINE("ROUTINE", AppIcons.Clock),
    PROFILE("PROFILE", AppIcons.User),
}

private data class BlobSpec(
    val color1: Color,
    val x1: Float,
    val y1: Float,
    val r1: Float,
    val color2: Color,
    val x2: Float,
    val y2: Float,
    val r2: Float,
    val color3: Color,
    val x3: Float,
    val y3: Float,
    val r3: Float,
)

private fun blobSpecFor(mood: AuraMood): BlobSpec = when (mood) {
    // Warm golden-olive + chestnut aura (like Open morning reference)
    AuraMood.MORNING -> BlobSpec(
        color1 = Color(0xFF7A7E29), x1 = 0.24f, y1 = 0.14f, r1 = 1.05f,
        color2 = Color(0xFF72442D), x2 = 0.72f, y2 = 0.34f, r2 = 0.88f,
        color3 = Color(0xFF3E5B2A), x3 = 0.16f, y3 = 0.44f, r3 = 0.62f,
    )
    // Cool slate-teal + warm bronze aura (like Open afternoon reference)
    AuraMood.AFTERNOON -> BlobSpec(
        color1 = Color(0xFF2B5B6E), x1 = 0.36f, y1 = 0.12f, r1 = 1.12f,
        color2 = Color(0xFF7D4A31), x2 = 0.80f, y2 = 0.36f, r2 = 0.78f,
        color3 = Color(0xFF1F3D52), x3 = 0.15f, y3 = 0.38f, r3 = 0.68f,
    )
    // Twilight deep indigo + muted plum-amber aura
    AuraMood.EVENING -> BlobSpec(
        color1 = Color(0xFF2D3C6B), x1 = 0.76f, y1 = 0.14f, r1 = 1.08f,
        color2 = Color(0xFF63324D), x2 = 0.24f, y2 = 0.34f, r2 = 0.82f,
        color3 = Color(0xFF4F3E28), x3 = 0.68f, y3 = 0.46f, r3 = 0.56f,
    )
    // Pill cabinet: soft jade-teal upper-right + warm sand-gold lower-left
    AuraMood.PILLS -> BlobSpec(
        color1 = Color(0xFF215D56), x1 = 0.78f, y1 = 0.16f, r1 = 0.96f,
        color2 = Color(0xFF6B5932), x2 = 0.18f, y2 = 0.30f, r2 = 0.72f,
        color3 = Color(0xFF183C47), x3 = 0.52f, y3 = 0.44f, r3 = 0.60f,
    )
    // Routine: luminous lime-sage center-top + warm amber offset (like reference screen 3)
    AuraMood.ROUTINE -> BlobSpec(
        color1 = Color(0xFF5D8F2A), x1 = 0.50f, y1 = 0.22f, r1 = 0.94f,
        color2 = Color(0xFF8A542B), x2 = 0.20f, y2 = 0.14f, r2 = 0.64f,
        color3 = Color(0xFF355E22), x3 = 0.82f, y3 = 0.36f, r3 = 0.58f,
    )
    // Profile: restrained charcoal-slate + subtle terracotta top-left wash
    AuraMood.PROFILE -> BlobSpec(
        color1 = Color(0xFF354B5C), x1 = 0.20f, y1 = 0.10f, r1 = 0.85f,
        color2 = Color(0xFF593B2C), x2 = 0.82f, y2 = 0.20f, r2 = 0.62f,
        color3 = Color(0xFF1E293B), x3 = 0.50f, y3 = 0.30f, r3 = 0.52f,
    )
    // Pill Check verdicts: vivid semantic organic blobs
    AuraMood.MATCH -> BlobSpec(
        color1 = Color(0xFF528E28), x1 = 0.48f, y1 = 0.26f, r1 = 1.05f,
        color2 = Color(0xFF8C7E26), x2 = 0.22f, y2 = 0.14f, r2 = 0.74f,
        color3 = Color(0xFF2D6622), x3 = 0.80f, y3 = 0.42f, r3 = 0.66f,
    )
    AuraMood.UNCERTAIN -> BlobSpec(
        color1 = Color(0xFFA6522C), x1 = 0.32f, y1 = 0.22f, r1 = 0.98f,
        color2 = Color(0xFF947425), x2 = 0.72f, y2 = 0.38f, r2 = 0.82f,
        color3 = Color(0xFF6B351E), x3 = 0.20f, y3 = 0.46f, r3 = 0.58f,
    )
    AuraMood.NO_MATCH -> BlobSpec(
        color1 = Color(0xFF91242B), x1 = 0.55f, y1 = 0.20f, r1 = 1.00f,
        color2 = Color(0xFF571E2E), x2 = 0.22f, y2 = 0.36f, r2 = 0.76f,
        color3 = Color(0xFF3D1318), x3 = 0.80f, y3 = 0.44f, r3 = 0.55f,
    )
    AuraMood.PURE_BLACK -> BlobSpec(
        color1 = Color.Transparent, x1 = 0.5f, y1 = 0.2f, r1 = 0.5f,
        color2 = Color.Transparent, x2 = 0.5f, y2 = 0.3f, r2 = 0.5f,
        color3 = Color.Transparent, x3 = 0.5f, y3 = 0.4f, r3 = 0.5f,
    )
}

/**
 * Sun-washed Warm Paper editorial gradient blobs mirroring dark mode's organic aura
 * placement and animation, tuned for WCAG AAA ink readability on warm alabaster (#F6F3EC).
 */
private fun lightBlobSpecFor(mood: AuraMood): BlobSpec = when (mood) {
    AuraMood.MORNING -> BlobSpec(
        color1 = Color(0xFFD9DA84), x1 = 0.24f, y1 = 0.14f, r1 = 1.05f,
        color2 = Color(0xFFE8B799), x2 = 0.72f, y2 = 0.34f, r2 = 0.88f,
        color3 = Color(0xFFB9D4A3), x3 = 0.16f, y3 = 0.44f, r3 = 0.62f,
    )
    AuraMood.AFTERNOON -> BlobSpec(
        color1 = Color(0xFF9AC8D6), x1 = 0.36f, y1 = 0.12f, r1 = 1.12f,
        color2 = Color(0xFFE8BC9D), x2 = 0.80f, y2 = 0.36f, r2 = 0.78f,
        color3 = Color(0xFFB3CDE2), x3 = 0.15f, y3 = 0.38f, r3 = 0.68f,
    )
    AuraMood.EVENING -> BlobSpec(
        color1 = Color(0xFFB5BFE6), x1 = 0.76f, y1 = 0.14f, r1 = 1.08f,
        color2 = Color(0xFFE0B4CA), x2 = 0.24f, y2 = 0.34f, r2 = 0.82f,
        color3 = Color(0xFFE7CEAA), x3 = 0.68f, y3 = 0.46f, r3 = 0.56f,
    )
    AuraMood.PILLS -> BlobSpec(
        color1 = Color(0xFF99D4C8), x1 = 0.78f, y1 = 0.16f, r1 = 0.96f,
        color2 = Color(0xFFE7D4A6), x2 = 0.18f, y2 = 0.30f, r2 = 0.72f,
        color3 = Color(0xFFB3D5DF), x3 = 0.52f, y3 = 0.44f, r3 = 0.60f,
    )
    AuraMood.ROUTINE -> BlobSpec(
        color1 = Color(0xFFB6DE88), x1 = 0.50f, y1 = 0.22f, r1 = 0.94f,
        color2 = Color(0xFFEAC19A), x2 = 0.20f, y2 = 0.14f, r2 = 0.64f,
        color3 = Color(0xFFC1E0AA), x3 = 0.82f, y3 = 0.36f, r3 = 0.58f,
    )
    AuraMood.PROFILE -> BlobSpec(
        color1 = Color(0xFFB7CBD9), x1 = 0.20f, y1 = 0.10f, r1 = 0.85f,
        color2 = Color(0xFFE1C0B0), x2 = 0.82f, y2 = 0.20f, r2 = 0.62f,
        color3 = Color(0xFFCAD5E1), x3 = 0.50f, y3 = 0.30f, r3 = 0.52f,
    )
    AuraMood.MATCH -> BlobSpec(
        color1 = Color(0xFF9EDB96), x1 = 0.48f, y1 = 0.26f, r1 = 1.05f,
        color2 = Color(0xFFDCE396), x2 = 0.22f, y2 = 0.14f, r2 = 0.74f,
        color3 = Color(0xFFB0DFAC), x3 = 0.80f, y3 = 0.42f, r3 = 0.66f,
    )
    AuraMood.UNCERTAIN -> BlobSpec(
        color1 = Color(0xFFF2C68A), x1 = 0.32f, y1 = 0.22f, r1 = 0.98f,
        color2 = Color(0xFFEDC2A2), x2 = 0.72f, y2 = 0.38f, r2 = 0.82f,
        color3 = Color(0xFFF4E09F), x3 = 0.20f, y3 = 0.46f, r3 = 0.58f,
    )
    AuraMood.NO_MATCH -> BlobSpec(
        color1 = Color(0xFFEDA6AA), x1 = 0.55f, y1 = 0.20f, r1 = 1.00f,
        color2 = Color(0xFFE4B2C2), x2 = 0.22f, y2 = 0.36f, r2 = 0.76f,
        color3 = Color(0xFFF2C1C4), x3 = 0.80f, y3 = 0.44f, r3 = 0.55f,
    )
    AuraMood.PURE_BLACK -> BlobSpec(
        color1 = Color.Transparent, x1 = 0.5f, y1 = 0.2f, r1 = 0.5f,
        color2 = Color.Transparent, x2 = 0.5f, y2 = 0.3f, r2 = 0.5f,
        color3 = Color.Transparent, x3 = 0.5f, y3 = 0.4f, r3 = 0.5f,
    )
}

@Composable
fun AppIcon(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = Color.White,
) {
    Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
}

/**
 * Multi-variant animated organic gradient blob background with distinct color, size,
 * and placement per screen/time-of-day, smoothly fading into pure obsidian black.
 */
@Composable
fun AmbientAuraBackground(
    mood: AuraMood,
    modifier: Modifier = Modifier,
) {
    val tokens = MedAssistThemeTokens.colors
    val target = remember(mood, tokens.isLight) {
        if (tokens.isLight) lightBlobSpecFor(mood) else blobSpecFor(mood)
    }
    val anim = tween<Float>(durationMillis = 650)
    val cAnim = tween<Color>(durationMillis = 650)

    val c1 by animateColorAsState(target.color1, cAnim, label = "blob-c1")
    val c2 by animateColorAsState(target.color2, cAnim, label = "blob-c2")
    val c3 by animateColorAsState(target.color3, cAnim, label = "blob-c3")

    val x1 by animateFloatAsState(target.x1, anim, label = "blob-x1")
    val y1 by animateFloatAsState(target.y1, anim, label = "blob-y1")
    val r1 by animateFloatAsState(target.r1, anim, label = "blob-r1")

    val x2 by animateFloatAsState(target.x2, anim, label = "blob-x2")
    val y2 by animateFloatAsState(target.y2, anim, label = "blob-y2")
    val r2 by animateFloatAsState(target.r2, anim, label = "blob-r2")

    val x3 by animateFloatAsState(target.x3, anim, label = "blob-x3")
    val y3 by animateFloatAsState(target.y3, anim, label = "blob-y3")
    val r3 by animateFloatAsState(target.r3, anim, label = "blob-r3")

    val fadeTarget = tokens.canvas
    val isLight = tokens.isLight
    Canvas(modifier = modifier.fillMaxSize().background(tokens.canvas)) {
        // High-contrast dark mode intentionally suppresses decorative ambient gradients for maximum readability.
        if (mood == AuraMood.PURE_BLACK || tokens.isHighContrast) return@Canvas

        val a1 = if (isLight) 0.78f else 0.88f
        val a2 = if (isLight) 0.66f else 0.74f
        val a3 = if (isLight) 0.52f else 0.56f

        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(c1.copy(alpha = a1), c1.copy(alpha = a1 * 0.34f), Color.Transparent),
                center = Offset(size.width * x1, size.height * y1),
                radius = size.width * r1,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(c2.copy(alpha = a2), c2.copy(alpha = a2 * 0.30f), Color.Transparent),
                center = Offset(size.width * x2, size.height * y2),
                radius = size.width * r2,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(c3.copy(alpha = a3), c3.copy(alpha = a3 * 0.26f), Color.Transparent),
                center = Offset(size.width * x3, size.height * y3),
                radius = size.width * r3,
            ),
        )
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.46f to fadeTarget.copy(alpha = if (isLight) 0.24f else 0.30f),
                    0.74f to fadeTarget.copy(alpha = 0.88f),
                    1.0f to fadeTarget,
                ),
            ),
        )
    }
}

@Composable
fun PrimaryWhitePillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showArrow: Boolean = true,
) {
    val tokens = MedAssistThemeTokens.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "primary-btn-scale",
    )
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(26.dp),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = tokens.pillWhiteBg,
            contentColor = tokens.pillWhiteFg,
            disabledContainerColor = tokens.pillWhiteBg.copy(alpha = 0.22f),
            disabledContentColor = tokens.textMuted,
        ),
        modifier = modifier
            .heightIn(min = 54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Text(
            text = if (showArrow) "$text  →" else text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun HairlinePillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val tokens = MedAssistThemeTokens.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "hairline-btn-scale",
    )
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(26.dp),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
        border = BorderStroke(if (tokens.isHighContrast) 1.5.dp else 1.dp, if (enabled) tokens.hairlineStrong else tokens.hairline),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = tokens.subtleFill,
            contentColor = tokens.textPrimary,
        ),
        modifier = modifier
            .heightIn(min = 52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        if (icon != null) {
            AppIcon(icon = icon, contentDescription = null, size = 18.dp, tint = tokens.textPrimary)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun WeekdayStripBar(
    hasPendingReminders: Boolean,
    loggedWeekdays: Set<Int> = emptySet(),
    onSelectWeekday: ((Int) -> Unit)? = null,
    onNotificationsClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val todayIndex = remember {
        (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
    }
    val days = listOf("S", "M", "T", "W", "T", "F", "S")
    val dayNames = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            days.forEachIndexed { idx, letter ->
                val isToday = idx == todayIndex
                val isPastOrToday = idx <= todayIndex
                val hasLog = idx in loggedWeekdays
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            if (onSelectWeekday != null && isPastOrToday) {
                                Modifier
                                    .clickable(
                                        role = Role.Button,
                                        onClick = { onSelectWeekday(idx) },
                                    )
                                    .semantics {
                                        contentDescription = "${dayNames[idx]} intake history"
                                    }
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 3.dp, vertical = 2.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (isToday) tokens.textPrimary.copy(alpha = 0.20f) else Color.Transparent),
                    ) {
                        Text(
                            text = letter,
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isToday -> tokens.textPrimary
                                hasLog -> tokens.textPrimary.copy(alpha = 0.88f)
                                else -> tokens.textSecondary.copy(alpha = 0.55f)
                            },
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(if (hasLog) tokens.accentSage else Color.Transparent),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            IconButton(onClick = onNotificationsClick, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    AppIcon(
                        icon = AppIcons.Bell,
                        contentDescription = "Notifications and reminders",
                        size = 22.dp,
                        tint = tokens.textPrimary,
                    )
                    if (hasPendingReminders) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 2.dp, y = (-2).dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(tokens.accentCrimson),
                        )
                    }
                }
            }
            IconButton(onClick = onSettingsClick, modifier = Modifier.size(44.dp)) {
                AppIcon(
                    icon = AppIcons.Settings,
                    contentDescription = "Open settings",
                    size = 22.dp,
                    tint = tokens.textPrimary,
                )
            }
        }
    }
}

@Composable
fun SpotlightTabRow(
    tabs: List<String>,
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier,
    dotTabs: Set<String> = emptySet(),
) {
    val tokens = MedAssistThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val isSelected = tab == selectedTab
            val showDot = tab in dotTabs
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) tokens.chipSelectedBg else tokens.chipBg,
                animationSpec = tween(180),
                label = "tab-bg",
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .heightIn(min = 46.dp)
                    .clip(CircleShape)
                    .background(bgColor)
                    .border(
                        width = if (tokens.isHighContrast) 1.5.dp else 1.dp,
                        color = if (isSelected) tokens.chipSelectedBg else tokens.hairlineStrong.copy(alpha = if (tokens.isHighContrast) 1f else 0.45f),
                        shape = CircleShape,
                    )
                    .clickable(
                        role = Role.Tab,
                        onClick = { onSelectTab(tab) },
                    )
                    .semantics {
                        selected = isSelected
                        contentDescription = if (showDot) "$tab, has scheduled pills" else tab
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(
                    text = tab,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = if (isSelected) tokens.chipSelectedFg else tokens.textPrimary,
                )
                if (showDot) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isSelected && tokens.isLight -> Color(0xFF7AD968)
                                    isSelected -> Color(0xFF2B6E3A)
                                    else -> tokens.accentSage
                                },
                            ),
                    )
                }
            }
        }
    }
}

/**
 * 5-slot frosted Obsidian Bottom Dock with an oversized, glowing CENTER Camera button
 * that pops cleanly above the navigation bar for instant pill checking from any screen.
 */
@Composable
fun ObsidianCenterCameraDock(
    hazeState: HazeState,
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    onCheckPillCamera: () -> Unit,
    cameraEnabled: Boolean = true,
) {
    val tokens = MedAssistThemeTokens.colors
    val strings = MedAssistStrings.current
    val blurStyle = remember(tokens.dockBg, tokens.dockTint) {
        HazeBlurStyle {
            backgroundColor(tokens.dockBg)
            blurRadius(24.dp)
            colorEffects(listOf(HazeColorEffect.tint(tokens.dockTint)))
        }
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Frosted dock bar.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (tokens.isHighContrast) {
                        Modifier.background(tokens.dockBg, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                    } else {
                        Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = blurStyle)
                    },
                )
                .border(
                    width = if (tokens.isHighContrast) 1.5.dp else 0.75.dp,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            if (tokens.isHighContrast) tokens.hairline else Color.Transparent,
                            tokens.hairlineStrong.copy(alpha = if (tokens.isHighContrast) 1f else 0.35f),
                            if (tokens.isHighContrast) tokens.hairline else Color.Transparent,
                        ),
                    ),
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                )
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                DockTabItem(
                    tab = MainTab.TODAY,
                    label = strings.tabToday,
                    active = selectedTab == MainTab.TODAY,
                    onClick = { onSelectTab(MainTab.TODAY) },
                    modifier = Modifier.weight(1f),
                )
                DockTabItem(
                    tab = MainTab.PILLS,
                    label = strings.tabPills,
                    active = selectedTab == MainTab.PILLS,
                    onClick = { onSelectTab(MainTab.PILLS) },
                    modifier = Modifier.weight(1f),
                )
                // Reserve center slot space for the popped-out Camera button.
                Spacer(Modifier.width(78.dp))
                DockTabItem(
                    tab = MainTab.ROUTINE,
                    label = strings.tabRoutine,
                    active = selectedTab == MainTab.ROUTINE,
                    onClick = { onSelectTab(MainTab.ROUTINE) },
                    modifier = Modifier.weight(1f),
                )
                DockTabItem(
                    tab = MainTab.PROFILE,
                    label = strings.tabProfile,
                    active = selectedTab == MainTab.PROFILE,
                    onClick = { onSelectTab(MainTab.PROFILE) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Oversized, gently breathing center Scan button popping above the dock with tactile press spring.
        val scanInteraction = remember { MutableInteractionSource() }
        val scanPressed by scanInteraction.collectIsPressedAsState()
        val scanScale by animateFloatAsState(
            targetValue = if (scanPressed && cameraEnabled) 0.92f else 1f,
            animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
            label = "scan-dock-scale",
        )
        val pulseTransition = rememberInfiniteTransition(label = "scan-glow-pulse")
        val glowPulse by pulseTransition.animateFloat(
            initialValue = 0.86f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "scan-glow-alpha",
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
                .graphicsLayer {
                    scaleX = scanScale
                    scaleY = scanScale
                }
                .clickable(
                    interactionSource = scanInteraction,
                    indication = null,
                    enabled = cameraEnabled,
                    role = Role.Button,
                    onClick = onCheckPillCamera,
                )
                .semantics { contentDescription = strings.checkPillDesc },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset(y = (-6).dp)
                    .size(72.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val glowColor = tokens.pillWhiteBg
                    val pulseFactor = if (cameraEnabled && !tokens.isHighContrast) glowPulse else 1f
                    val outerAlpha = (if (tokens.isLight) 0.18f else 0.36f) * pulseFactor
                    val midAlpha = (if (tokens.isLight) 0.06f else 0.12f) * pulseFactor
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glowColor.copy(alpha = if (cameraEnabled) outerAlpha.coerceIn(0f, 0.55f) else 0.06f),
                                glowColor.copy(alpha = if (cameraEnabled) midAlpha.coerceIn(0f, 0.25f) else 0.02f),
                                Color.Transparent,
                            ),
                        ),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(if (cameraEnabled) tokens.pillWhiteBg else tokens.pillWhiteBg.copy(alpha = 0.35f))
                        .border(2.dp, tokens.canvas.copy(alpha = 0.85f), CircleShape),
                ) {
                    AppIcon(
                        icon = AppIcons.Camera,
                        contentDescription = null,
                        size = 26.dp,
                        tint = tokens.pillWhiteFg,
                    )
                }
            }
            Text(
                text = strings.scanShort,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.8.sp,
                ),
                color = if (cameraEnabled) tokens.textPrimary else tokens.textMuted,
                maxLines = 1,
                modifier = Modifier.offset(y = (-2).dp),
            )
        }
    }
}

@Composable
private fun DockTabItem(
    tab: MainTab,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MedAssistThemeTokens.colors
    val tintColor by animateColorAsState(
        targetValue = if (active) tokens.textPrimary else tokens.textMuted,
        animationSpec = tween(200),
        label = "dock-tab-tint",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (active) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "dock-tab-scale",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics(mergeDescendants = true) {
                selected = active
                contentDescription = label
            }
            .padding(horizontal = 2.dp, vertical = 6.dp),
    ) {
        AppIcon(
            icon = tab.icon,
            contentDescription = null,
            size = 22.dp,
            tint = tintColor,
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            },
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = tintColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MinimalUnderlineField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    helper: String? = null,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier,
) {
    val tokens = MedAssistThemeTokens.colors
    var focused by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.2.sp,
                ),
                color = tokens.textSecondary,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = tokens.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Light,
            ),
            cursorBrush = SolidColor(tokens.textPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .padding(vertical = 6.dp),
            decorationBox = { inner ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 18.sp,
                                fontWeight = if (tokens.isHighContrast) FontWeight.Normal else FontWeight.Light,
                            ),
                            color = tokens.textMuted,
                        )
                    }
                    inner()
                }
            },
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (focused) 1.5.dp else 1.dp)
                .background(if (focused) tokens.textPrimary else tokens.hairline),
        )
        if (!helper.isNullOrBlank()) {
            Text(
                text = helper.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textMuted,
            )
        }
    }
}

/**
 * Open-style Settings / Account Info full-width hairline row ("Name    Sam Lee >").
 */
@Composable
fun OpenSettingRow(
    label: String,
    value: String = "",
    onClick: () -> Unit,
    showChevron: Boolean = true,
) {
    val tokens = MedAssistThemeTokens.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                color = tokens.textPrimary,
                modifier = Modifier.padding(end = 16.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.weight(1f),
            ) {
                if (value.isNotBlank()) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                    )
                }
                if (showChevron) {
                    AppIcon(
                        icon = AppIcons.ChevronRight,
                        contentDescription = null,
                        size = 16.dp,
                        tint = tokens.textMuted,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (tokens.isHighContrast) 1.dp else 0.5.dp)
                .background(tokens.hairline),
        )
    }
}

/**
 * Open-style single-field focused full-screen editor (top-left Back, top-right compact white Save pill,
 * clean underlined input with uppercase field label directly below).
 */
@Composable
fun OpenSingleFieldEditor(
    fieldCaption: String,
    initialValue: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    onCancel: () -> Unit,
    onSave: (String) -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    var draft by remember(fieldCaption, initialValue) { mutableStateOf(initialValue) }
    val changed = draft.trim() != initialValue.trim()

    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onCancel, modifier = Modifier.size(44.dp)) {
                    AppIcon(
                        icon = AppIcons.Back,
                        contentDescription = "Back",
                        size = 20.dp,
                        tint = tokens.textPrimary,
                    )
                }
                Surface(
                    onClick = { onSave(draft.trim()) },
                    shape = RoundedCornerShape(50),
                    color = if (changed) tokens.pillWhiteBg else tokens.subtleFill,
                    modifier = Modifier.heightIn(min = 34.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = MedAssistStrings.current.save,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = if (changed) tokens.pillWhiteFg else tokens.textMuted,
                        )
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            MinimalUnderlineField(
                label = "",
                value = draft,
                onValueChange = { raw ->
                    draft = when (keyboardType) {
                        KeyboardType.Number -> raw.filter { it.isDigit() }.take(3)
                        KeyboardType.Phone -> raw.filter { it.isDigit() || it in "+- ()" }.take(20)
                        else -> raw
                    }
                },
                placeholder = placeholder,
                helper = fieldCaption,
                singleLine = singleLine,
                keyboardType = keyboardType,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SingleSelectChipRow(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        options.forEach { option ->
            val isSelected = option.equals(selected, ignoreCase = true)
            Surface(
                onClick = { onSelect(option) },
                shape = RoundedCornerShape(22.dp),
                color = if (isSelected) tokens.chipSelectedBg else tokens.chipBg,
                border = BorderStroke(if (tokens.isHighContrast) 1.5.dp else 1.dp, if (isSelected) tokens.chipSelectedBg else tokens.hairlineStrong.copy(alpha = if (tokens.isHighContrast) 1f else 0.5f)),
                modifier = Modifier.heightIn(min = 44.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                        color = if (isSelected) tokens.chipSelectedFg else tokens.textPrimary,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiSelectChipRow(
    options: List<String>,
    selected: List<String>,
    onToggle: (String) -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        options.forEach { option ->
            val isSelected = selected.any { it.equals(option, ignoreCase = true) }
            Surface(
                onClick = { onToggle(option) },
                shape = RoundedCornerShape(22.dp),
                color = if (isSelected) tokens.chipSelectedBg else tokens.chipBg,
                border = BorderStroke(if (tokens.isHighContrast) 1.5.dp else 1.dp, if (isSelected) tokens.chipSelectedBg else tokens.hairlineStrong.copy(alpha = if (tokens.isHighContrast) 1f else 0.5f)),
                modifier = Modifier.heightIn(min = 44.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                        color = if (isSelected) tokens.chipSelectedFg else tokens.textPrimary,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
fun EnrollmentSegmentBar(
    count: Int,
    maxPhotos: Int,
    modifier: Modifier = Modifier,
) {
    val tokens = MedAssistThemeTokens.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 1..maxPhotos) {
            val filled = i <= count
            val segColor by animateColorAsState(
                targetValue = if (filled) tokens.accentSage else tokens.hairline,
                animationSpec = tween(260),
                label = "enroll-seg-color-$i",
            )
            val segHeight by animateDpAsState(
                targetValue = if (filled) 4.dp else 3.dp,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
                label = "enroll-seg-height-$i",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(segHeight)
                    .clip(RoundedCornerShape(999.dp))
                    .background(segColor),
            )
        }
    }
}

@Composable
fun SlimConfidenceBar(
    fraction: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val tokens = MedAssistThemeTokens.colors
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 220f),
        label = "confidence-bar-fill",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(tokens.hairline),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedFraction)
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(accentColor),
        )
    }
}

@Composable
fun MinimalBusyStrip(message: String, modifier: Modifier = Modifier) {
    val tokens = MedAssistThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = tokens.subtleFill,
        border = BorderStroke(1.dp, tokens.hairline),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = tokens.textPrimary,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textPrimary,
            )
        }
    }
}

@Composable
fun MinimalNoticeLine(
    message: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val tokens = MedAssistThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textPrimary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

@Composable
fun PillPhotoImage(
    filePath: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(File(filePath))
            .crossfade(true)
            .build(),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier.background(Color(0xFF14161A)),
    )
}

/**
 * Luxury dark obsidian clock-time picker dialog so users can pick any exact hour & minute
 * for each medicine's reminder(s).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObsidianTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    title: String = "Select reminder time",
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val state = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = false,
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = tokens.dialogBg,
            border = BorderStroke(1.dp, tokens.hairline),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (tokens.isHighContrast) FontWeight.SemiBold else FontWeight.Light,
                        fontSize = 18.sp,
                    ),
                    color = tokens.textPrimary,
                )
                TimePicker(
                    state = state,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = tokens.dialogSurface,
                        clockDialSelectedContentColor = tokens.chipSelectedFg,
                        clockDialContentColor = tokens.textPrimary,
                        selectorColor = tokens.chipSelectedBg,
                        containerColor = tokens.dialogBg,
                        periodSelectorBorderColor = tokens.hairlineStrong,
                        periodSelectorSelectedContainerColor = tokens.chipSelectedBg,
                        periodSelectorSelectedContentColor = tokens.chipSelectedFg,
                        periodSelectorContainerColor = Color.Transparent,
                        periodSelectorContentColor = tokens.textSecondary,
                        timeSelectorSelectedContainerColor = tokens.chipSelectedBg,
                        timeSelectorSelectedContentColor = tokens.chipSelectedFg,
                        timeSelectorContainerColor = tokens.dialogSurface,
                        timeSelectorContentColor = tokens.textPrimary,
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text("Cancel", color = tokens.textSecondary)
                    }
                    PrimaryWhitePillButton(
                        text = "Set time",
                        showArrow = false,
                        onClick = { onConfirm(state.hour, state.minute) },
                        modifier = Modifier.weight(1.3f),
                    )
                }
            }
        }
    }
}
