package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite

/**
 * Minimalist 4-bar RSSI signal indicator matching the Precision Dark Instrument palette.
 */
@Composable
fun RssiSignalBars(
    rssiDbm: Int,
    modifier: Modifier = Modifier,
    barWidth: Dp = 3.dp,
    barSpacing: Dp = 2.dp,
    maxHeight: Dp = 14.dp
) {
    val activeBars = when {
        rssiDbm >= -55 -> 4
        rssiDbm >= -68 -> 3
        rssiDbm >= -80 -> 2
        rssiDbm >= -92 -> 1
        else -> 0
    }
    val activeColor = when {
        activeBars >= 3 -> PrecisionBlue
        activeBars == 2 -> TextPureWhite
        activeBars == 1 -> InternationalOrange
        else -> SurfaceDivider
    }
    val totalWidth = barWidth * 4 + barSpacing * 3

    Canvas(
        modifier = modifier.size(width = totalWidth, height = maxHeight)
    ) {
        val bw = barWidth.toPx()
        val gap = barSpacing.toPx()
        val h = size.height
        val radius = CornerRadius(bw * 0.5f, bw * 0.5f)
        for (i in 0 until 4) {
            val fraction = (i + 1) * 0.25f
            val barH = h * (0.28f + 0.72f * fraction)
            val x = i * (bw + gap)
            val y = h - barH
            drawRoundRect(
                color = if (i < activeBars) activeColor else SurfaceDivider,
                topLeft = Offset(x, y),
                size = Size(bw, barH),
                cornerRadius = radius
            )
        }
    }
}

/**
 * Precision pill segmented switcher with 48dp accessible row height, recessed track, and crisp hairline framing.
 */
@Composable
fun MinimalSegmentRow(
    items: List<Pair<String, String>>, // (label, testTag)
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackShape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(SurfaceRecessed)
            .border(0.8.dp, SurfaceBorder, trackShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEachIndexed { idx, (label, tag) ->
            val selected = idx == selectedIndex
            val itemShape = RoundedCornerShape(11.dp)
            val bgColor by animateColorAsState(
                targetValue = if (selected) PrecisionBlue else Color.Transparent,
                animationSpec = tween(durationMillis = 160),
                label = "segmentBg_$idx"
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) OnPrecisionBlue else TextNeutralGray,
                animationSpec = tween(durationMillis = 160),
                label = "segmentFg_$idx"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(itemShape)
                    .background(bgColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = PrecisionBlue.copy(alpha = 0.24f)),
                        onClick = { onSelect(idx) }
                    )
                    .testTag(tag),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

/**
 * Unified permission or hardware-enable gate card matching the Precision Dark Instrument design language.
 */
@Composable
fun WirelessActionGateCard(
    icon: ImageVector,
    title: String,
    description: String,
    primaryButtonText: String,
    onPrimaryClick: () -> Unit,
    secondaryButtonText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    FlatInstrumentCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_gate_card"),
        containerColor = SurfaceCard,
        contentPadding = 26.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(PrecisionBlueContainer)
                    .border(0.8.dp, PrecisionBlue.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = PrecisionBlue,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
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
            Spacer(modifier = Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (secondaryButtonText != null && onSecondaryClick != null) {
                    Button(
                        onClick = onSecondaryClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("${testTagPrefix}_secondary_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(0.8.dp, SurfaceBorderHighlight),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SurfaceControl,
                            contentColor = TextPureWhite
                        )
                    ) {
                        Text(
                            text = secondaryButtonText,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
                Button(
                    onClick = onPrimaryClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("${testTagPrefix}_primary_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrecisionBlue,
                        contentColor = OnPrecisionBlue
                    )
                ) {
                    Text(
                        text = primaryButtonText,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}
