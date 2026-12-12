package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CanvasAmbientGlow
import com.example.ui.theme.OledBlack
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import java.util.Locale

/**
 * Precision Dark Instrument atmospheric backdrop: deep charcoal obsidian base
 * layered with an ultra-subtle cool radial top ambient sheen.
 */
fun Modifier.precisionInstrumentBackdrop(
    glowColor: Color = CanvasAmbientGlow.copy(alpha = 0.48f)
): Modifier = this.drawBehind {
    drawRect(color = OledBlack)
    val radius = (size.width * 0.95f).coerceAtLeast(1f)
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                glowColor,
                Color.Transparent
            ),
            center = Offset(size.width * 0.5f, -size.height * 0.06f),
            radius = radius
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MinimalTopBar(
    title: String,
    onNavigateBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    containerColor: Color = Color.Transparent,
    showBottomDivider: Boolean = true
) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isCompactHeight = configuration.screenWidthDp > configuration.screenHeightDp && configuration.screenHeightDp < 520

    Column(modifier = Modifier.fillMaxWidth()) {
        if (isCompactHeight) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(containerColor)
                    .windowInsetsPadding(
                        androidx.compose.foundation.layout.WindowInsets.safeDrawing.only(
                            androidx.compose.foundation.layout.WindowInsetsSides.Top +
                                androidx.compose.foundation.layout.WindowInsetsSides.Horizontal
                        )
                    )
                    .height(48.dp)
                    .padding(horizontal = 4.dp)
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .testTag("top_bar_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = TextPureWhite
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 56.dp)
                )
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions
                )
            }
        } else {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("top_bar_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = TextPureWhite
                        )
                    }
                },
                actions = actions,
                windowInsets = androidx.compose.foundation.layout.WindowInsets.safeDrawing.only(
                    androidx.compose.foundation.layout.WindowInsetsSides.Top +
                        androidx.compose.foundation.layout.WindowInsetsSides.Horizontal
                ),
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = containerColor,
                    scrolledContainerColor = OledBlack.copy(alpha = 0.94f)
                )
            )
        }
        if (showBottomDivider) {
            HorizontalDivider(
                thickness = 0.6.dp,
                color = SurfaceDivider.copy(alpha = 0.55f)
            )
        }
    }
}

/**
 * Standardized top-bar action pill with guaranteed 48dp accessible touch target.
 */
@Composable
fun PrecisionTopActionPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color = Color.Transparent,
    icon: ImageVector? = null,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .padding(end = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .defaultMinSize(minHeight = 36.dp)
                .clip(shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = contentColor.copy(alpha = 0.24f)),
                    onClick = onClick
                )
                .testTag(testTag),
            shape = shape,
            color = containerColor,
            border = if (borderColor != Color.Transparent) BorderStroke(0.8.dp, borderColor) else null,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun FlatInstrumentCard(
    modifier: Modifier = Modifier,
    containerColor: Color = SurfaceCard,
    borderColor: Color = SurfaceBorder,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(0.8.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun MinimalTrendChartCard(
    title: String,
    samples: List<Float>,
    unit: String,
    modifier: Modifier = Modifier,
    lineColor: Color = PrecisionBlue,
    fractionDigits: Int = 1,
    headerAction: (@Composable () -> Unit)? = null
) {
    val minVal = samples.minOrNull()
    val maxVal = samples.maxOrNull()

    FlatInstrumentCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = SurfaceCard,
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = TextNeutralGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (minVal != null && maxVal != null) {
                    val fmt = "%.${fractionDigits}f"
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "低 ${String.format(Locale.US, fmt, minVal)} · 高 ${String.format(Locale.US, fmt, maxVal)} $unit",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMutedGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (headerAction != null) {
                headerAction()
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceRecessed)
                .border(0.7.dp, SurfaceBorder.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            if (samples.size < 2) {
                Text(
                    text = "等待实时采样曲线...",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMutedGray,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    // Subtle instrument reference grid lines
                    for (i in 0..2) {
                        val y = h * (i / 2f)
                        drawLine(
                            color = SurfaceDivider.copy(alpha = 0.55f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f
                        )
                    }

                    val rawMin = samples.minOrNull() ?: 0f
                    val rawMax = samples.maxOrNull() ?: 1f
                    val span = (rawMax - rawMin).coerceAtLeast(0.4f)
                    val paddedMin = rawMin - span * 0.16f
                    val paddedSpan = span * 1.32f

                    val linePath = Path()
                    val fillPath = Path()
                    val stepX = w / (samples.size - 1).coerceAtLeast(1)

                    var lastX = 0f
                    var lastY = h / 2f

                    samples.forEachIndexed { index, value ->
                        val x = index * stepX
                        val normY = ((value - paddedMin) / paddedSpan).coerceIn(0f, 1f)
                        val y = h - normY * h
                        if (index == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                        lastX = x
                        lastY = y
                    }

                    fillPath.lineTo(lastX, h)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                lineColor.copy(alpha = 0.24f),
                                Color.Transparent
                            )
                        )
                    )

                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    drawCircle(
                        color = lineColor.copy(alpha = 0.28f),
                        radius = 7.dp.toPx(),
                        center = Offset(lastX, lastY)
                    )
                    drawCircle(
                        color = lineColor,
                        radius = 3.5.dp.toPx(),
                        center = Offset(lastX, lastY)
                    )
                }
            }
        }
    }
}

@Composable
fun MinimalUnavailableView(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    FlatInstrumentCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = SurfaceCard,
        contentPadding = 28.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(SurfaceControl)
                    .border(0.8.dp, SurfaceBorderHighlight, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = TextNeutralGray,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextPureWhite,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = TextNeutralGray,
                textAlign = TextAlign.Center
            )
        }
    }
}
