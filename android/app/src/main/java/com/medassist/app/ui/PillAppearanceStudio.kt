package com.medassist.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import com.medassist.app.AppDisplayMode
import com.medassist.app.ui.theme.MedAssistTheme
import com.medassist.app.ui.theme.MedAssistThemeTokens
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class PillAppearance(
    val pillType: String = "Tablet",
    val pillShape: String = "Round",
    val pillColor: String = "White",
    val pillSecondaryColor: String = "",
    val pillSize: String = "Medium",
    val pillScored: Boolean = false,
) {
    fun summary(): String {
        val colorDesc = if (pillType.equals("Capsule", ignoreCase = true) && pillSecondaryColor.isNotBlank() &&
            !pillSecondaryColor.equals(pillColor, ignoreCase = true)
        ) {
            "$pillColor / $pillSecondaryColor"
        } else {
            pillColor.ifBlank { "White" }
        }
        val parts = mutableListOf(
            pillSize.ifBlank { "Medium" },
            colorDesc,
        )
        if (!pillType.equals("Capsule", ignoreCase = true) && pillShape.isNotBlank()) {
            parts.add(pillShape)
        }
        parts.add(pillType.ifBlank { "Tablet" })
        if (pillScored && !pillType.equals("Capsule", ignoreCase = true) && !pillType.equals("Softgel", ignoreCase = true)) {
            parts.add("Scored")
        }
        return parts.joinToString(" · ")
    }
}

private data class PillColorSwatch(
    val name: String,
    val baseColor: Color,
    val isDarkTextOnSwatch: Boolean,
)

private val PILL_SWATCHES = listOf(
    PillColorSwatch("White", Color(0xFFF3F2EC), true),
    PillColorSwatch("Cream", Color(0xFFEBE0C5), true),
    PillColorSwatch("Yellow", Color(0xFFF0CB58), true),
    PillColorSwatch("Orange", Color(0xFFE88642), true),
    PillColorSwatch("Pink", Color(0xFFE799B0), true),
    PillColorSwatch("Red", Color(0xFFC9444B), false),
    PillColorSwatch("Green", Color(0xFF63AD72), false),
    PillColorSwatch("Teal", Color(0xFF4B9FA0), false),
    PillColorSwatch("Blue", Color(0xFF5386D8), false),
    PillColorSwatch("Purple", Color(0xFF8C6CC7), false),
    PillColorSwatch("Brown", Color(0xFF8C5B3E), false),
    PillColorSwatch("Gray", Color(0xFF9EA5AE), true),
)

private val STUDIO_FORMS = listOf("Tablet", "Capsule", "Softgel", "Chewable")
private val STUDIO_SHAPES = listOf("Round", "Oval", "Oblong", "Diamond", "Triangle", "Hexagon")
private val STUDIO_SIZES = listOf(
    "Small" to "~7 mm",
    "Medium" to "~11 mm",
    "Large" to "~16 mm",
)

fun resolvePillSwatchColor(name: String): Color {
    val clean = name.trim().lowercase()
    return when {
        clean.contains("cream") || clean.contains("off-white") || clean.contains("beige") -> Color(0xFFEBE0C5)
        clean.contains("yellow") || clean.contains("gold") -> Color(0xFFF0CB58)
        clean.contains("orange") || clean.contains("peach") -> Color(0xFFE88642)
        clean.contains("pink") || clean.contains("rose") -> Color(0xFFE799B0)
        clean.contains("red") || clean.contains("maroon") -> Color(0xFFC9444B)
        clean.contains("teal") || clean.contains("turquoise") -> Color(0xFF4B9FA0)
        clean.contains("green") -> Color(0xFF63AD72)
        clean.contains("blue") -> Color(0xFF5386D8)
        clean.contains("purple") || clean.contains("violet") -> Color(0xFF8C6CC7)
        clean.contains("brown") || clean.contains("tan") -> Color(0xFF8C5B3E)
        clean.contains("gray") || clean.contains("grey") -> Color(0xFF9EA5AE)
        clean.contains("black") -> Color(0xFF3A3E44)
        else -> Color(0xFFF3F2EC)
    }
}

/**
 * Interactive 2.5D/3D-shaded pill preview with real-time finger drag tilt, specular lighting,
 * beveled thickness, capsule two-tone seam, softgel translucency, and optional embossed score line.
 */
@Composable
fun InteractivePillModel3D(
    appearance: PillAppearance,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    showScaleRing: Boolean = true,
) {
    val tokens = MedAssistThemeTokens.colors
    val scaleRingColor = if (tokens.isLight) tokens.hairlineStrong.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.09f)
    val density = LocalDensity.current.density
    var dragYaw by remember { mutableFloatStateOf(10f) }
    var dragPitch by remember { mutableFloatStateOf(-8f) }

    val animYaw by animateFloatAsState(
        targetValue = dragYaw,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "pill-yaw",
    )
    val animPitch by animateFloatAsState(
        targetValue = dragPitch,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "pill-pitch",
    )

    val targetScale = when (appearance.pillSize.lowercase()) {
        "small" -> 0.72f
        "large" -> 1.24f
        else -> 0.98f
    }
    val animScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.78f),
        label = "pill-size-scale",
    )

    val primaryColor by animateColorAsState(
        targetValue = resolvePillSwatchColor(appearance.pillColor),
        animationSpec = tween(240),
        label = "pill-primary-color",
    )
    val secondaryColor by animateColorAsState(
        targetValue = if (appearance.pillSecondaryColor.isNotBlank()) {
            resolvePillSwatchColor(appearance.pillSecondaryColor)
        } else {
            resolvePillSwatchColor(appearance.pillColor)
        },
        animationSpec = tween(240),
        label = "pill-secondary-color",
    )

    val dragMod = if (interactive) {
        Modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragEnd = {
                    dragYaw = 10f
                    dragPitch = -8f
                },
                onDragCancel = {
                    dragYaw = 10f
                    dragPitch = -8f
                },
            ) { change, dragAmount ->
                change.consume()
                dragYaw = (dragYaw + dragAmount.x * 0.28f).coerceIn(-34f, 34f)
                dragPitch = (dragPitch - dragAmount.y * 0.28f).coerceIn(-28f, 28f)
            }
        }
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.then(dragMod),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationY = animYaw
                    rotationX = animPitch
                    cameraDistance = 12f * density
                },
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val baseUnit = size.minDimension * 0.52f * animScale

            // Soft colored ambient spotlight halo behind the pill
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.22f),
                        primaryColor.copy(alpha = 0.06f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = size.minDimension * 0.50f,
                ),
            )

            // Subtle reference ring so Small / Medium / Large size changes are instantly readable
            if (showScaleRing) {
                drawCircle(
                    color = scaleRingColor,
                    radius = size.minDimension * 0.42f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }

            val lightDx = (-animYaw / 34f) * baseUnit * 0.22f
            val lightDy = (-animPitch / 28f) * baseUnit * 0.18f

            val isCapsule = appearance.pillType.equals("Capsule", ignoreCase = true)
            val isSoftgel = appearance.pillType.equals("Softgel", ignoreCase = true)
            val isChewable = appearance.pillType.equals("Chewable", ignoreCase = true)

            if (isCapsule) {
                draw3DCapsule(
                    cx = cx,
                    cy = cy,
                    length = baseUnit * 1.38f,
                    diameter = baseUnit * 0.56f,
                    leftColor = primaryColor,
                    rightColor = secondaryColor,
                    lightOffset = Offset(lightDx, lightDy),
                )
            } else {
                val shapeName = if (isSoftgel && appearance.pillShape.equals("Round", ignoreCase = true)) {
                    "Oval"
                } else {
                    appearance.pillShape.ifBlank { "Round" }
                }
                draw3DTablet(
                    cx = cx,
                    cy = cy,
                    unit = baseUnit,
                    shapeName = shapeName,
                    baseColor = primaryColor,
                    glossy = isSoftgel,
                    speckled = isChewable,
                    scored = appearance.pillScored && !isSoftgel,
                    lightOffset = Offset(lightDx, lightDy),
                )
            }
        }
    }
}

private fun DrawScope.draw3DCapsule(
    cx: Float,
    cy: Float,
    length: Float,
    diameter: Float,
    leftColor: Color,
    rightColor: Color,
    lightOffset: Offset,
) {
    val left = cx - length / 2f
    val top = cy - diameter / 2f
    val r = diameter / 2f
    val capsulePath = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                rect = Rect(left, top, left + length, top + diameter),
                cornerRadius = CornerRadius(r, r),
            ),
        )
    }

    // Soft cast shadow underneath
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = 0.60f), Color.Transparent),
            center = Offset(cx, cy + diameter * 0.68f),
            radius = length * 0.56f,
        ),
        topLeft = Offset(cx - length * 0.48f, cy + diameter * 0.42f),
        size = Size(length * 0.96f, diameter * 0.44f),
    )

    clipPath(capsulePath) {
        val midX = cx + length * 0.02f

        // Left cap (slightly wider outer gelatin sleeve)
        val leftHighlight = lerp(leftColor, Color.White, 0.42f)
        val leftShadow = lerp(leftColor, Color.Black, 0.42f)
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to leftHighlight,
                    0.28f to leftColor,
                    0.76f to lerp(leftColor, Color.Black, 0.18f),
                    1.0f to leftShadow,
                ),
                startY = top,
                endY = top + diameter,
            ),
            topLeft = Offset(left, top),
            size = Size(midX - left, diameter),
        )

        // Right body half
        val rightHighlight = lerp(rightColor, Color.White, 0.42f)
        val rightShadow = lerp(rightColor, Color.Black, 0.42f)
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to rightHighlight,
                    0.28f to rightColor,
                    0.76f to lerp(rightColor, Color.Black, 0.18f),
                    1.0f to rightShadow,
                ),
                startY = top,
                endY = top + diameter,
            ),
            topLeft = Offset(midX, top),
            size = Size(left + length - midX, diameter),
        )

        // Realistic overlapping capsule sleeve seam
        drawLine(
            color = Color.Black.copy(alpha = 0.28f),
            start = Offset(midX + 1.5f, top),
            end = Offset(midX + 1.5f, top + diameter),
            strokeWidth = 2.6f,
        )
        drawLine(
            color = Color.White.copy(alpha = 0.30f),
            start = Offset(midX - 1.2f, top + diameter * 0.08f),
            end = Offset(midX - 1.2f, top + diameter * 0.92f),
            strokeWidth = 1.6f,
        )

        // Curved top glossy gelatin reflection streak
        val glossY = top + diameter * 0.21f + lightOffset.y * 0.25f
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.52f),
                    Color.White.copy(alpha = 0.56f),
                    Color.White.copy(alpha = 0.08f),
                ),
                startX = left + r * 0.45f,
                endX = left + length - r * 0.45f,
            ),
            topLeft = Offset(left + r * 0.45f + lightOffset.x * 0.18f, glossY),
            size = Size(length - r * 0.9f, diameter * 0.14f),
            cornerRadius = CornerRadius(diameter * 0.08f, diameter * 0.08f),
        )
    }

    // Crisp glass rim outline
    drawPath(
        path = capsulePath,
        color = Color.White.copy(alpha = 0.26f),
        style = Stroke(width = 1.1.dp.toPx()),
    )
}

private fun DrawScope.draw3DTablet(
    cx: Float,
    cy: Float,
    unit: Float,
    shapeName: String,
    baseColor: Color,
    glossy: Boolean,
    speckled: Boolean,
    scored: Boolean,
    lightOffset: Offset,
) {
    val (w, h) = when (shapeName.lowercase()) {
        "oval" -> unit * 1.28f to unit * 0.80f
        "oblong", "caplet" -> unit * 1.42f to unit * 0.62f
        "diamond" -> unit * 1.16f to unit * 0.92f
        "triangle" -> unit * 1.06f to unit * 0.98f
        "hexagon" -> unit * 1.08f to unit * 0.98f
        else -> unit * 0.98f to unit * 0.98f
    }

    fun buildShapePath(centerX: Float, centerY: Float, width: Float, height: Float): Path {
        val left = centerX - width / 2f
        val top = centerY - height / 2f
        return Path().apply {
            when (shapeName.lowercase()) {
                "oval" -> addOval(Rect(left, top, left + width, top + height))
                "oblong", "caplet" -> {
                    val cr = height / 2f
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            Rect(left, top, left + width, top + height),
                            CornerRadius(cr, cr),
                        ),
                    )
                }
                "diamond" -> {
                    val rx = width / 2f
                    val ry = height / 2f
                    moveTo(centerX, centerY - ry)
                    quadraticTo(centerX + rx * 0.56f, centerY - ry * 0.56f, centerX + rx, centerY)
                    quadraticTo(centerX + rx * 0.56f, centerY + ry * 0.56f, centerX, centerY + ry)
                    quadraticTo(centerX - rx * 0.56f, centerY + ry * 0.56f, centerX - rx, centerY)
                    quadraticTo(centerX - rx * 0.56f, centerY - ry * 0.56f, centerX, centerY - ry)
                    close()
                }
                "triangle" -> {
                    val rx = width / 2f
                    val ry = height / 2f
                    val p0 = Offset(centerX, centerY - ry * 0.92f)
                    val p1 = Offset(centerX + rx * 0.96f, centerY + ry * 0.78f)
                    val p2 = Offset(centerX - rx * 0.96f, centerY + ry * 0.78f)
                    moveTo((p2.x + p0.x) / 2f, (p2.y + p0.y) / 2f)
                    quadraticTo(p0.x, p0.y, (p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f)
                    quadraticTo(p1.x, p1.y, (p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
                    quadraticTo(p2.x, p2.y, (p2.x + p0.x) / 2f, (p2.y + p0.y) / 2f)
                    close()
                }
                "hexagon" -> {
                    val rx = width / 2f
                    val ry = height / 2f
                    val pts = (0 until 6).map { i ->
                        val angle = (i * 60.0 - 30.0) * PI / 180.0
                        Offset(centerX + (rx * cos(angle)).toFloat(), centerY + (ry * sin(angle)).toFloat())
                    }
                    moveTo((pts[5].x + pts[0].x) / 2f, (pts[5].y + pts[0].y) / 2f)
                    for (i in 0 until 6) {
                        val next = pts[(i + 1) % 6]
                        quadraticTo(pts[i].x, pts[i].y, (pts[i].x + next.x) / 2f, (pts[i].y + next.y) / 2f)
                    }
                    close()
                }
                else -> addOval(Rect(left, top, left + width, top + height))
            }
        }
    }

    val depthOffset = unit * 0.10f

    // 1. Soft floor shadow
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent),
            center = Offset(cx, cy + h * 0.56f),
            radius = w * 0.60f,
        ),
        topLeft = Offset(cx - w * 0.52f, cy + h * 0.34f),
        size = Size(w * 1.04f, h * 0.42f),
    )

    // 2. 3D beveled thickness rim (extruded underside)
    val rimPath = buildShapePath(cx, cy + depthOffset, w, h)
    drawPath(
        path = rimPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                lerp(baseColor, Color.Black, 0.24f),
                lerp(baseColor, Color.Black, 0.48f),
            ),
            startY = cy - h / 2f,
            endY = cy + h / 2f + depthOffset,
        ),
    )

    // 3. Domed top face with dynamic 3D specular radial gradient
    val topPath = buildShapePath(cx, cy, w, h)
    val highlightCenter = Offset(cx - w * 0.18f + lightOffset.x, cy - h * 0.22f + lightOffset.y)
    val topHighlight = lerp(baseColor, Color.White, if (glossy) 0.68f else 0.36f)
    val midTone = baseColor
    val edgeShade = lerp(baseColor, Color.Black, if (glossy) 0.32f else 0.24f)

    clipPath(topPath) {
        drawRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to topHighlight,
                    0.46f to midTone,
                    0.85f to lerp(baseColor, Color.Black, 0.12f),
                    1.0f to edgeShade,
                ),
                center = highlightCenter,
                radius = maxOf(w, h) * 0.88f,
            ),
        )

        // Subtle inner bevel crown ring on coated tablets
        if (!glossy) {
            val innerCrown = buildShapePath(cx, cy, w * 0.88f, h * 0.88f)
            drawPath(
                path = innerCrown,
                color = Color.White.copy(alpha = 0.14f),
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }

        // Translucent liquid specular reflection for Softgel
        if (glossy) {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.72f), Color.Transparent),
                    center = Offset(cx - w * 0.20f + lightOffset.x * 0.3f, cy - h * 0.20f + lightOffset.y * 0.3f),
                    radius = minOf(w, h) * 0.34f,
                ),
                topLeft = Offset(cx - w * 0.38f + lightOffset.x * 0.3f, cy - h * 0.34f + lightOffset.y * 0.3f),
                size = Size(w * 0.44f, h * 0.26f),
            )
            // Subsurface lower bounce glow
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(lerp(baseColor, Color.White, 0.5f).copy(alpha = 0.35f), Color.Transparent),
                    center = Offset(cx + w * 0.12f, cy + h * 0.22f),
                    radius = minOf(w, h) * 0.38f,
                ),
            )
        }

        // Matte speckled texture for Chewable tablets
        if (speckled) {
            val dotColor = lerp(baseColor, Color.Black, 0.26f).copy(alpha = 0.32f)
            val offsets = listOf(
                -0.28f to -0.18f, 0.22f to -0.24f, -0.12f to 0.24f, 0.30f to 0.14f,
                0.04f to -0.08f, -0.32f to 0.06f, 0.14f to 0.28f, -0.05f to -0.30f,
                0.26f to -0.04f, -0.20f to 0.16f,
            )
            offsets.forEach { (ox, oy) ->
                drawCircle(
                    color = dotColor,
                    radius = unit * 0.022f,
                    center = Offset(cx + w * ox, cy + h * oy),
                )
            }
        }

        // Debossed score line (groove shadow + highlight bevel)
        if (scored) {
            val isWide = w > h * 1.15f
            val start = if (isWide) Offset(cx, cy - h * 0.38f) else Offset(cx - w * 0.36f, cy)
            val end = if (isWide) Offset(cx, cy + h * 0.38f) else Offset(cx + w * 0.36f, cy)
            val bevelShift = if (isWide) Offset(2.2f, 0f) else Offset(0f, 2.2f)
            drawLine(
                color = Color.Black.copy(alpha = 0.34f),
                start = start,
                end = end,
                strokeWidth = 2.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color.White.copy(alpha = 0.42f),
                start = start + bevelShift,
                end = end + bevelShift,
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }

    // Top specular rim highlight
    drawPath(
        path = topPath,
        color = Color.White.copy(alpha = if (glossy) 0.38f else 0.24f),
        style = Stroke(width = 1.dp.toPx()),
    )
}

/**
 * Compact 3D pill thumbnail used inside ReviewMedicineScreen and Pill Cabinet cards.
 */
@Composable
fun MiniPillModelBadge(
    appearance: PillAppearance,
    size: Dp = 58.dp,
    modifier: Modifier = Modifier,
) {
    val tokens = MedAssistThemeTokens.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(if (tokens.isLight) Color(0xFFE3E7E1) else Color.Black.copy(alpha = 0.55f))
            .border(1.dp, tokens.hairline, RoundedCornerShape(14.dp)),
    ) {
        InteractivePillModel3D(
            appearance = appearance,
            interactive = false,
            showScaleRing = false,
            modifier = Modifier.fillMaxSize().padding(4.dp),
        )
    }
}

/**
 * Dedicated Interactive Pill Style Studio screen:
 * Shows the live 3D-shaded pill model first at the top (draggable to tilt & inspect),
 * lets the user customize Form, Shape, Size, Color (plus two-tone Capsule color & Score line),
 * and confirms the appearance back to ReviewMedicineScreen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PillStyleStudioScreen(
    initialAppearance: PillAppearance,
    referencePillPhotoPath: String,
    medicineName: String,
    onConfirm: (PillAppearance) -> Unit,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    var draft by remember(initialAppearance) {
        mutableStateOf(
            initialAppearance.copy(
                pillType = initialAppearance.pillType.ifBlank { "Tablet" },
                pillShape = initialAppearance.pillShape.ifBlank { "Round" },
                pillColor = initialAppearance.pillColor.ifBlank { "White" },
                pillSize = initialAppearance.pillSize.ifBlank { "Medium" },
            ),
        )
    }

    if (!LocalInspectionMode.current) {
        BackHandler(onBack = onBack)
    }

    val isCapsule = draft.pillType.equals("Capsule", ignoreCase = true)
    val isSoftgel = draft.pillType.equals("Softgel", ignoreCase = true)
    val hasReferencePhoto = referencePillPhotoPath.isNotBlank() && File(referencePillPhotoPath).isFile

    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        AmbientAuraBackground(mood = AuraMood.PILLS)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                    AppIcon(AppIcons.Back, "Back", size = 20.dp, tint = tokens.textPrimary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Pill Appearance",
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Light,
                        ),
                        color = tokens.textPrimary,
                    )
                    if (medicineName.isNotBlank()) {
                        Text(
                            text = medicineName.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                        )
                    }
                }
                if (hasReferencePhoto) {
                    PillPhotoImage(
                        filePath = referencePillPhotoPath,
                        contentDescription = "Your captured pill photo",
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(1.dp, tokens.hairlineStrong, CircleShape),
                    )
                } else {
                    Spacer(Modifier.size(44.dp))
                }
            }

            // Hero 3D interactive pill stage — pinned at the top so user sees every change LIVE!
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = tokens.surfaceCard,
                border = BorderStroke(1.dp, tokens.hairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 16.dp),
                ) {
                    InteractivePillModel3D(
                        appearance = draft,
                        interactive = true,
                        showScaleRing = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp),
                    )
                    Text(
                        text = draft.summary(),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = tokens.textPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "DRAG MODEL TO TILT & INSPECT",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = tokens.textMuted,
                    )
                }
            }

            // Scrollable interactive controls below the pinned 3D preview
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 16.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // 1. Pill Form
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("FORM", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                    SingleSelectChipRow(
                        options = STUDIO_FORMS,
                        selected = draft.pillType,
                        onSelect = { chosen ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            draft = draft.copy(
                                pillType = chosen,
                                pillShape = if (chosen == "Capsule") "Oblong" else draft.pillShape.ifBlank { "Round" },
                            )
                        },
                    )
                }

                // 2. Pill Size (Small / Medium / Large with mm guidance)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("SIZE", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        STUDIO_SIZES.forEach { (label, mm) ->
                            val isSelected = draft.pillSize.equals(label, ignoreCase = true)
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    draft = draft.copy(pillSize = label)
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) tokens.chipSelectedBg else tokens.chipBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) tokens.chipSelectedBg else tokens.hairlineStrong,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 54.dp)
                                    .semantics {
                                        selected = isSelected
                                        contentDescription = "$label size, about $mm"
                                    },
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 14.sp,
                                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                        ),
                                        color = if (isSelected) tokens.chipSelectedFg else tokens.textPrimary,
                                    )
                                    Text(
                                        text = mm,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        color = if (isSelected) tokens.chipSelectedFg.copy(alpha = 0.72f) else tokens.textMuted,
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Pill Shape (shown for tablets, softgels, chewables)
                AnimatedVisibility(visible = !isCapsule) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("SHAPE", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            STUDIO_SHAPES.forEach { shape ->
                                val isSelected = draft.pillShape.equals(shape, ignoreCase = true)
                                Surface(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        draft = draft.copy(pillShape = shape)
                                    },
                                    shape = CircleShape,
                                    color = if (isSelected) tokens.chipSelectedBg else tokens.chipBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) tokens.chipSelectedBg else tokens.hairlineStrong,
                                    ),
                                    modifier = Modifier.heightIn(min = 44.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp),
                                    ) {
                                        MiniShapeGlyph(
                                            shapeName = shape,
                                            tint = if (isSelected) tokens.chipSelectedFg else tokens.textPrimary,
                                        )
                                        Text(
                                            text = shape,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 14.sp,
                                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                            ),
                                            color = if (isSelected) tokens.chipSelectedFg else tokens.textPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Primary Color Swatches (tactile glossy dots)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isCapsule) "PRIMARY HALF COLOR" else "COLOR",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                        )
                        Text(
                            text = draft.pillColor,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = tokens.textPrimary,
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        PILL_SWATCHES.forEach { swatch ->
                            val isSelected = draft.pillColor.equals(swatch.name, ignoreCase = true)
                            ColorSwatchCircle(
                                swatch = swatch,
                                selected = isSelected,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    draft = draft.copy(pillColor = swatch.name)
                                },
                            )
                        }
                    }
                }

                // 5. Optional Second Half Color for Two-Tone Capsules
                AnimatedVisibility(visible = isCapsule) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "SECOND HALF COLOR (TWO-TONE)",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted,
                            )
                            Text(
                                text = draft.pillSecondaryColor.ifBlank { "Same as primary" },
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = tokens.textPrimary,
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val isSolid = draft.pillSecondaryColor.isBlank()
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    draft = draft.copy(pillSecondaryColor = "")
                                },
                                shape = CircleShape,
                                color = if (isSolid) tokens.chipSelectedBg else tokens.chipBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSolid) tokens.chipSelectedBg else tokens.hairlineStrong,
                                ),
                                modifier = Modifier.heightIn(min = 42.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = "Solid",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 13.sp,
                                            fontWeight = if (isSolid) FontWeight.Medium else FontWeight.Normal,
                                        ),
                                        color = if (isSolid) tokens.chipSelectedFg else tokens.textPrimary,
                                    )
                                }
                            }
                            PILL_SWATCHES.forEach { swatch ->
                                val isSelected = draft.pillSecondaryColor.equals(swatch.name, ignoreCase = true)
                                ColorSwatchCircle(
                                    swatch = swatch,
                                    selected = isSelected,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        draft = draft.copy(pillSecondaryColor = swatch.name)
                                    },
                                )
                            }
                        }
                    }
                }

                // 6. Score line toggle for tablets/chewables
                AnimatedVisibility(visible = !isCapsule && !isSoftgel) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = tokens.surfaceCard,
                        border = BorderStroke(1.dp, tokens.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Center score line",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = tokens.textPrimary,
                                )
                                Text(
                                    text = "Show a splitting groove across the pill",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                    color = tokens.textMuted,
                                )
                            }
                            Switch(
                                checked = draft.pillScored,
                                onCheckedChange = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    draft = draft.copy(pillScored = it)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = tokens.chipSelectedFg,
                                    checkedTrackColor = tokens.chipSelectedBg,
                                    uncheckedThumbColor = tokens.textSecondary,
                                    uncheckedTrackColor = tokens.subtleFill,
                                ),
                            )
                        }
                    }
                }
            }

            // Confirm CTA
            PrimaryWhitePillButton(
                text = "Confirm pill appearance",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onConfirm(draft)
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ColorSwatchCircle(
    swatch: PillColorSwatch,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) tokens.pillWhiteBg else tokens.hairlineStrong,
                shape = CircleShape,
            )
            .padding(4.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        lerp(swatch.baseColor, Color.White, 0.28f),
                        swatch.baseColor,
                        lerp(swatch.baseColor, Color.Black, 0.22f),
                    ),
                ),
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = "${swatch.name} color"
            },
    ) {
        if (selected) {
            AppIcon(
                icon = AppIcons.Check,
                contentDescription = null,
                size = 16.dp,
                tint = if (swatch.isDarkTextOnSwatch) Color.Black else Color.White,
            )
        }
    }
}

@Composable
private fun MiniShapeGlyph(shapeName: String, tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val stroke = Stroke(width = 1.5.dp.toPx())
        when (shapeName.lowercase()) {
            "oval" -> drawOval(
                color = tint,
                topLeft = Offset(1f, size.height * 0.20f),
                size = Size(size.width - 2f, size.height * 0.60f),
                style = stroke,
            )
            "oblong" -> drawRoundRect(
                color = tint,
                topLeft = Offset(1f, size.height * 0.24f),
                size = Size(size.width - 2f, size.height * 0.52f),
                cornerRadius = CornerRadius(size.height * 0.26f, size.height * 0.26f),
                style = stroke,
            )
            "diamond" -> {
                val p = Path().apply {
                    moveTo(size.width / 2f, 1.5f)
                    lineTo(size.width - 1.5f, size.height / 2f)
                    lineTo(size.width / 2f, size.height - 1.5f)
                    lineTo(1.5f, size.height / 2f)
                    close()
                }
                drawPath(p, color = tint, style = stroke)
            }
            "triangle" -> {
                val p = Path().apply {
                    moveTo(size.width / 2f, 2f)
                    lineTo(size.width - 1.5f, size.height - 2f)
                    lineTo(1.5f, size.height - 2f)
                    close()
                }
                drawPath(p, color = tint, style = stroke)
            }
            "hexagon" -> {
                val r = size.minDimension * 0.44f
                val cx = size.width / 2f
                val cy = size.height / 2f
                val p = Path().apply {
                    for (i in 0 until 6) {
                        val a = (i * 60.0 - 30.0) * PI / 180.0
                        val x = cx + (r * cos(a)).toFloat()
                        val y = cy + (r * sin(a)).toFloat()
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                drawPath(p, color = tint, style = stroke)
            }
            else -> drawCircle(
                color = tint,
                radius = size.minDimension * 0.40f,
                style = stroke,
            )
        }
    }
}

@Preview(name = "Pill Studio — Capsule (Dark)", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun PillStyleStudioDarkPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.OBSIDIAN_DARK) {
        PillStyleStudioScreen(
            initialAppearance = PillAppearance(
                pillType = "Capsule",
                pillShape = "Capsule",
                pillColor = "Pink",
                pillSecondaryColor = "White",
                pillSize = "Medium",
                pillScored = false,
            ),
            referencePillPhotoPath = "",
            medicineName = "Omeprazole 20 mg",
            onConfirm = {},
            onBack = {},
        )
    }
}

@Preview(name = "Pill Studio — Tablet (Sage Botanical Light)", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun PillStyleStudioLightPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.DAYLIGHT_LIGHT) {
        PillStyleStudioScreen(
            initialAppearance = PillAppearance(
                pillType = "Tablet",
                pillShape = "Oval",
                pillColor = "White",
                pillSize = "Large",
                pillScored = true,
            ),
            referencePillPhotoPath = "",
            medicineName = "Metformin 500 mg",
            onConfirm = {},
            onBack = {},
        )
    }
}
