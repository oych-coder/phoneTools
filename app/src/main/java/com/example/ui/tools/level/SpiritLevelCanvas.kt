package com.example.ui.tools.level

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionGreen
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 360° Dual-Axis Precision Circular Bullseye Vial (when phone is laid near flat).
 */
@Composable
fun BullseyeLevelCanvas(
    tiltXDeg: Float,
    tiltYDeg: Float,
    isLocked: Boolean,
    dialSize: Dp,
    lockColor: Color = PrecisionGreen,
    modifier: Modifier = Modifier
) {
    // Damped fluid spring physics for authentic spirit vial inertia
    val bubbleX by animateFloatAsState(
        targetValue = (tiltXDeg / 22f).coerceIn(-1f, 1f),
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 220f
        ),
        label = "bullseyeBubbleX"
    )
    val bubbleY by animateFloatAsState(
        targetValue = (-tiltYDeg / 22f).coerceIn(-1f, 1f),
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 220f
        ),
        label = "bullseyeBubbleY"
    )

    val accentColor by animateColorAsState(
        targetValue = if (isLocked) lockColor else PrecisionBlue,
        animationSpec = tween(durationMillis = 160),
        label = "bullseyeAccent"
    )

    Box(
        modifier = modifier.size(dialSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.minDimension / 2f - 8.dp.toPx()

            // Outer recessed machined housing ring
            drawCircle(
                color = SurfaceCard,
                radius = outerRadius,
                center = center
            )

            // Subtle dark vial fluid radial depth
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isLocked) 0.14f else 0.06f),
                        SurfaceRecessed
                    ),
                    center = center,
                    radius = outerRadius
                ),
                radius = outerRadius - 3.dp.toPx(),
                center = center
            )

            // Outer bezel stroke
            drawCircle(
                color = if (isLocked) lockColor.copy(alpha = 0.88f) else SurfaceBorderHighlight,
                radius = outerRadius,
                center = center,
                style = Stroke(width = if (isLocked) 2.2.dp.toPx() else 1.4.dp.toPx())
            )

            // 360° precision radial ticks around perimeter (every 15°, emphasized every 45°)
            for (deg in 0 until 360 step 15) {
                val rad = deg * (PI / 180.0)
                val isMajor = deg % 45 == 0
                val tickLen = if (isMajor) 10.dp.toPx() else 5.dp.toPx()
                val rOuter = outerRadius - 4.dp.toPx()
                val rInner = rOuter - tickLen
                val start = Offset(
                    x = center.x + (rInner * cos(rad)).toFloat(),
                    y = center.y + (rInner * sin(rad)).toFloat()
                )
                val end = Offset(
                    x = center.x + (rOuter * cos(rad)).toFloat(),
                    y = center.y + (rOuter * sin(rad)).toFloat()
                )
                drawLine(
                    color = if (isMajor) TextNeutralGray.copy(alpha = 0.7f) else SurfaceDivider.copy(alpha = 0.8f),
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Concentric graduated inclination rings (5°, 10°, 15°)
            val ringRadii = listOf(outerRadius * 0.24f, outerRadius * 0.50f, outerRadius * 0.74f)
            ringRadii.forEachIndexed { idx, r ->
                drawCircle(
                    color = if (idx == 0 && isLocked) lockColor.copy(alpha = 0.9f) else SurfaceDivider.copy(alpha = 0.75f),
                    radius = r,
                    center = center,
                    style = Stroke(width = if (idx == 0) 1.6.dp.toPx() else 1.dp.toPx())
                )
            }

            // Precision X / Y crosshair lines
            val crossLimit = outerRadius * 0.82f
            drawLine(
                color = SurfaceDivider.copy(alpha = 0.7f),
                start = Offset(center.x - crossLimit, center.y),
                end = Offset(center.x + crossLimit, center.y),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = SurfaceDivider.copy(alpha = 0.7f),
                start = Offset(center.x, center.y - crossLimit),
                end = Offset(center.x, center.y + crossLimit),
                strokeWidth = 1.dp.toPx()
            )

            // Clamp bubble vector smoothly inside outer circular track
            val maxTravel = outerRadius * 0.68f
            val vecLen = hypot(bubbleX, bubbleY)
            val normX = if (vecLen > 1f) bubbleX / vecLen else bubbleX
            val normY = if (vecLen > 1f) bubbleY / vecLen else bubbleY
            val bubbleCenter = Offset(
                x = center.x + normX * maxTravel,
                y = center.y + normY * maxTravel
            )
            val bubbleRadius = outerRadius * 0.19f

            // Soft ambient glow beneath bubble
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isLocked) 0.45f else 0.30f),
                        Color.Transparent
                    ),
                    center = bubbleCenter,
                    radius = bubbleRadius * 1.9f
                ),
                radius = bubbleRadius * 1.9f,
                center = bubbleCenter
            )

            // Main translucent glowing fluid bubble
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        TextPureWhite.copy(alpha = 0.92f),
                        accentColor.copy(alpha = 0.95f),
                        accentColor.copy(alpha = 0.55f)
                    ),
                    center = Offset(
                        bubbleCenter.x - bubbleRadius * 0.25f,
                        bubbleCenter.y - bubbleRadius * 0.25f
                    ),
                    radius = bubbleRadius * 1.15f
                ),
                radius = bubbleRadius,
                center = bubbleCenter
            )

            // Crisp bubble rim
            drawCircle(
                color = TextPureWhite.copy(alpha = 0.65f),
                radius = bubbleRadius,
                center = bubbleCenter,
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Top specular glass highlight on bubble
            drawCircle(
                color = TextPureWhite.copy(alpha = 0.7f),
                radius = bubbleRadius * 0.22f,
                center = Offset(
                    bubbleCenter.x - bubbleRadius * 0.30f,
                    bubbleCenter.y - bubbleRadius * 0.30f
                )
            )

            // Center precision target ring overlay on top so alignment is crystal clear
            drawCircle(
                color = if (isLocked) lockColor else TextPureWhite.copy(alpha = 0.75f),
                radius = bubbleRadius + 3.dp.toPx(),
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
    }
}

/**
 * Milwaukee REDSTICK-inspired Wide Digital Spirit Vial (when phone is upright or on side edge).
 * Features damped inertial bubble, machined twin reference hairlines, and dynamic directional
 * tilt chevrons (◄ / ►) showing exact leveling direction.
 */
@Composable
fun MilwaukeeWideVialStage(
    signedErrorDeg: Float,
    isLocked: Boolean,
    isNearVertical90: Boolean,
    lockColor: Color = PrecisionGreen,
    isRelativeZeroLock: Boolean = false,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    // Smooth inertial fluid spring for bubble travel along the tube
    val normalizedOffset by animateFloatAsState(
        targetValue = (signedErrorDeg / 20f).coerceIn(-1f, 1f),
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = 210f
        ),
        label = "vialBubbleOffset"
    )

    val accentColor by animateColorAsState(
        targetValue = if (isLocked) lockColor else PrecisionBlue,
        animationSpec = tween(durationMillis = 150),
        label = "vialAccentColor"
    )

    // Determine active directional chevron strength (1..3 chevrons based on tilt error)
    val absErr = abs(signedErrorDeg)
    val activeArrows = when {
        isLocked -> 0
        absErr < 1.5f -> 1
        absErr < 6.0f -> 2
        else -> 3
    }
    val tiltLeft = !isLocked && signedErrorDeg < 0f
    val tiltRight = !isLocked && signedErrorDeg > 0f

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Milwaukee REDSTICK Style Directional Leveling Guidance Row (◄◄◄  [TARGET]  ►►►)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DirectionalChevronCluster(
                pointingLeft = true,
                activeCount = if (tiltLeft) activeArrows else 0,
                isLocked = isLocked,
                activeColor = accentColor,
                lockColor = lockColor
            )

            Text(
                text = when {
                    isLocked && isRelativeZeroLock -> "● ZERO 自定义角已锁定 ●"
                    isLocked && isNearVertical90 -> "● 90.0° 垂直已锁定 ●"
                    isLocked -> "● 0.0° 水平已锁定 ●"
                    tiltLeft -> "◄ 左侧偏低 · 抬高左侧"
                    else -> "右侧偏低 · 抬高右侧 ►"
                },
                style = (if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge)
                    .copy(fontWeight = FontWeight.SemiBold),
                color = if (isLocked) lockColor else TextNeutralGray
            )

            DirectionalChevronCluster(
                pointingLeft = false,
                activeCount = if (tiltRight) activeArrows else 0,
                isLocked = isLocked,
                activeColor = accentColor,
                lockColor = lockColor
            )
        }

        Spacer(modifier = Modifier.height(if (compact) 8.dp else 22.dp))

        // Wide Precision Digital Spirit Tube Canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 62.dp else 92.dp)
        ) {
            val tubeHeight = (if (compact) 46.dp else 68.dp).toPx().coerceAtMost(size.height - 8.dp.toPx())
            val tubeTop = (size.height - tubeHeight) / 2f
            val corner = CornerRadius(tubeHeight / 2f, tubeHeight / 2f)

            // Outer recessed aluminum housing bezel
            drawRoundRect(
                color = SurfaceCard,
                topLeft = Offset(0f, tubeTop - 4.dp.toPx()),
                size = Size(size.width, tubeHeight + 8.dp.toPx()),
                cornerRadius = CornerRadius((tubeHeight + 8.dp.toPx()) / 2f, (tubeHeight + 8.dp.toPx()) / 2f)
            )

            // Inner spirit tube fluid body
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        SurfaceRecessed,
                        accentColor.copy(alpha = if (isLocked) 0.18f else 0.08f),
                        SurfaceRecessed
                    ),
                    startY = tubeTop,
                    endY = tubeTop + tubeHeight
                ),
                topLeft = Offset(4.dp.toPx(), tubeTop),
                size = Size(size.width - 8.dp.toPx(), tubeHeight),
                cornerRadius = corner
            )

            // Tube border highlights green (0°/90°) or blue (ZERO/PIN) when locked
            drawRoundRect(
                color = if (isLocked) lockColor.copy(alpha = 0.88f) else SurfaceBorderHighlight,
                topLeft = Offset(4.dp.toPx(), tubeTop),
                size = Size(size.width - 8.dp.toPx(), tubeHeight),
                cornerRadius = corner,
                style = Stroke(width = if (isLocked) 2.2.dp.toPx() else 1.4.dp.toPx())
            )

            // Fine graduated tick marks along top & bottom of tube
            val centerX = size.width / 2f
            val trackHalfSpan = (size.width - 8.dp.toPx()) / 2f - 42.dp.toPx()
            val tickSteps = listOf(-1f, -0.75f, -0.5f, -0.25f, 0.25f, 0.5f, 0.75f, 1f)
            tickSteps.forEach { frac ->
                val x = centerX + frac * trackHalfSpan
                val isMajor = abs(frac) == 0.5f || abs(frac) == 1f
                val tickH = if (isMajor) 10.dp.toPx() else 6.dp.toPx()
                drawLine(
                    color = SurfaceDivider.copy(alpha = if (isMajor) 0.9f else 0.55f),
                    start = Offset(x, tubeTop + 2.dp.toPx()),
                    end = Offset(x, tubeTop + 2.dp.toPx() + tickH),
                    strokeWidth = 1.2.dp.toPx()
                )
                drawLine(
                    color = SurfaceDivider.copy(alpha = if (isMajor) 0.9f else 0.55f),
                    start = Offset(x, tubeTop + tubeHeight - 2.dp.toPx() - tickH),
                    end = Offset(x, tubeTop + tubeHeight - 2.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx()
                )
            }

            // Elongated glowing spirit bubble (floats toward higher side like a physical vial)
            val bubbleWidth = 64.dp.toPx()
            val bubbleHeight = tubeHeight - 16.dp.toPx()
            val bubbleCenterX = centerX + normalizedOffset * trackHalfSpan
            val bubbleLeft = bubbleCenterX - bubbleWidth / 2f
            val bubbleTop = tubeTop + 8.dp.toPx()

            // Ambient fluid glow
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isLocked) 0.42f else 0.26f),
                        Color.Transparent
                    ),
                    center = Offset(bubbleCenterX, size.height / 2f),
                    radius = bubbleWidth * 0.95f
                ),
                topLeft = Offset(bubbleLeft - 14.dp.toPx(), tubeTop),
                size = Size(bubbleWidth + 28.dp.toPx(), tubeHeight),
                cornerRadius = corner
            )

            // Main bubble pill body
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        TextPureWhite.copy(alpha = 0.85f),
                        accentColor,
                        accentColor.copy(alpha = 0.65f)
                    ),
                    startY = bubbleTop,
                    endY = bubbleTop + bubbleHeight
                ),
                topLeft = Offset(bubbleLeft, bubbleTop),
                size = Size(bubbleWidth, bubbleHeight),
                cornerRadius = CornerRadius(bubbleHeight / 2f, bubbleHeight / 2f)
            )

            // Specular highlight strip on top half of bubble
            drawRoundRect(
                color = TextPureWhite.copy(alpha = 0.55f),
                topLeft = Offset(bubbleLeft + 10.dp.toPx(), bubbleTop + 6.dp.toPx()),
                size = Size(bubbleWidth - 20.dp.toPx(), 6.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )

            // Twin precision calibration reference hairlines framing the centered bubble
            val hairlineOffset = bubbleWidth / 2f + 4.dp.toPx()
            val hairlineColor = if (isLocked) lockColor else TextPureWhite.copy(alpha = 0.82f)
            val hairlineStroke = if (isLocked) 2.6.dp.toPx() else 2.dp.toPx()
            drawLine(
                color = hairlineColor,
                start = Offset(centerX - hairlineOffset, tubeTop - 2.dp.toPx()),
                end = Offset(centerX - hairlineOffset, tubeTop + tubeHeight + 2.dp.toPx()),
                strokeWidth = hairlineStroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = hairlineColor,
                start = Offset(centerX + hairlineOffset, tubeTop - 2.dp.toPx()),
                end = Offset(centerX + hairlineOffset, tubeTop + tubeHeight + 2.dp.toPx()),
                strokeWidth = hairlineStroke,
                cap = StrokeCap.Round
            )

            // Subtle glass tube upper reflection
            drawLine(
                color = TextPureWhite.copy(alpha = 0.14f),
                start = Offset(24.dp.toPx(), tubeTop + 5.dp.toPx()),
                end = Offset(size.width - 24.dp.toPx(), tubeTop + 5.dp.toPx()),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        Spacer(modifier = Modifier.height(if (compact) 6.dp else 14.dp))

        // Fine degree scale footer below vial
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("-20°", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
            Text("-10°", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
            Text(
                text = when {
                    isRelativeZeroLock -> "ZERO"
                    isNearVertical90 -> "90.0°"
                    else -> "0.0°"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (isLocked) lockColor else TextPureWhite
            )
            Text("+10°", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
            Text("+20°", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
        }
    }
}

@Composable
private fun DirectionalChevronCluster(
    pointingLeft: Boolean,
    activeCount: Int,
    isLocked: Boolean,
    activeColor: Color,
    lockColor: Color = PrecisionGreen
) {
    Canvas(
        modifier = Modifier.size(width = 48.dp, height = 22.dp)
    ) {
        val chevronCount = 3
        val spacing = size.width / chevronCount
        val midY = size.height / 2f
        val halfH = 7.dp.toPx()
        val arrowW = 6.dp.toPx()

        for (i in 0 until chevronCount) {
            // Order from center outward so 1st chevron lights nearest center
            val rank = if (pointingLeft) (chevronCount - 1 - i) else i
            val isLit = rank < activeCount
            val color = when {
                isLocked -> lockColor.copy(alpha = 0.35f)
                isLit -> activeColor
                else -> SurfaceControl
            }
            val cx = spacing * i + spacing / 2f
            val path = Path().apply {
                if (pointingLeft) {
                    moveTo(cx + arrowW / 2f, midY - halfH)
                    lineTo(cx - arrowW / 2f, midY)
                    lineTo(cx + arrowW / 2f, midY + halfH)
                } else {
                    moveTo(cx - arrowW / 2f, midY - halfH)
                    lineTo(cx + arrowW / 2f, midY)
                    lineTo(cx - arrowW / 2f, midY + halfH)
                }
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(
                    width = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

fun formatSignedAxisAngle(deg: Float): String {
    val clean = if (abs(deg) < 0.05f) 0f else deg
    return String.format(Locale.US, "%+.1f°", clean)
}
