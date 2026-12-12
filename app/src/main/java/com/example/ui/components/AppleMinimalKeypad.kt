package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite

object NumericInputEngine {
    private const val MAX_INPUT_LENGTH = 12

    fun appendDigit(current: String, digit: Char, isFreshFocus: Boolean): String {
        if (!digit.isDigit()) return current
        val base = if (isFreshFocus) "0" else current
        if (base == "0") {
            return digit.toString()
        }
        val digitCount = base.count { it.isDigit() }
        if (digitCount >= MAX_INPUT_LENGTH) return base
        return base + digit
    }

    fun appendDecimalPoint(current: String, isFreshFocus: Boolean): String {
        val base = if (isFreshFocus) "0" else current
        if (base.contains('.')) return base
        return "$base."
    }

    fun backspace(current: String): String {
        if (current.length <= 1) return "0"
        val next = current.dropLast(1)
        return if (next.isEmpty() || next == "-") "0" else next
    }

    fun clear(): String = "0"

    /**
     * Format raw keypad input string with thousand separators while preserving trailing decimal/zeros.
     */
    fun formatRawInputForDisplay(raw: String): String {
        if (raw.isEmpty()) return "0"
        val parts = raw.split('.')
        val intPart = parts[0]
        val formattedInt = addThousandsSeparators(intPart)
        return if (parts.size > 1) {
            "$formattedInt.${parts[1]}"
        } else {
            formattedInt
        }
    }

    fun addThousandsSeparators(integerDigits: String): String {
        if (integerDigits.length <= 3) return integerDigits
        val isNeg = integerDigits.startsWith("-")
        val digits = if (isNeg) integerDigits.substring(1) else integerDigits
        val sb = StringBuilder(digits.length + digits.length / 3 + 1)
        val remainder = digits.length % 3
        for (i in digits.indices) {
            if (i > 0 && (i - remainder) % 3 == 0) {
                sb.append(',')
            }
            sb.append(digits[i])
        }
        return if (isNeg) "-$sb" else sb.toString()
    }
}

@Composable
fun ConversionUnitRowCard(
    code: String,
    label: String,
    prefixSymbol: String,
    displayValue: String,
    isActive: Boolean,
    testTagPrefix: String,
    onSelectRow: () -> Unit,
    onChangeUnit: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(if (compact) 14.dp else 18.dp)

    val containerColor = if (isActive) {
        PrecisionBlueContainer.copy(alpha = 0.62f)
    } else {
        SurfaceCard
    }
    val borderStroke = if (isActive) {
        BorderStroke(1.2.dp, PrecisionBlue)
    } else {
        BorderStroke(0.8.dp, SurfaceBorder)
    }

    val valueFontSize = if (compact) {
        when {
            displayValue.length <= 10 -> 20.sp
            displayValue.length <= 13 -> 17.sp
            displayValue.length <= 16 -> 15.sp
            else -> 13.sp
        }
    } else {
        when {
            displayValue.length <= 10 -> 24.sp
            displayValue.length <= 13 -> 20.sp
            displayValue.length <= 16 -> 17.sp
            else -> 15.sp
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = PrecisionBlue.copy(alpha = 0.22f)),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectRow()
                }
            )
            .testTag("${testTagPrefix}_row_$code"),
        shape = shape,
        color = containerColor,
        border = borderStroke,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 4.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left tappable unit/currency selector pill
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(if (compact) 10.dp else 12.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = PrecisionBlue.copy(alpha = 0.25f)),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onChangeUnit()
                        }
                    )
                    .testTag("${testTagPrefix}_unit_selector_$code"),
                shape = RoundedCornerShape(if (compact) 10.dp else 12.dp),
                color = if (isActive) PrecisionBlue.copy(alpha = 0.20f) else SurfaceControl,
                border = BorderStroke(
                    width = 0.7.dp,
                    color = if (isActive) PrecisionBlue.copy(alpha = 0.45f) else SurfaceBorderHighlight.copy(alpha = 0.75f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .padding(
                            horizontal = if (compact) 8.dp else 10.dp,
                            vertical = if (compact) 4.dp else 8.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (compact) {
                        Text(
                            text = code,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                            ),
                            color = if (isActive) PrecisionBlue else TextPureWhite,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isActive) TextPureWhite.copy(alpha = 0.8f) else TextNeutralGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = "切换单位或币种",
                            tint = if (isActive) PrecisionBlue else TextNeutralGray,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = code,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                    ),
                                    color = if (isActive) PrecisionBlue else TextPureWhite,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Icon(
                                    imageVector = Icons.Outlined.KeyboardArrowDown,
                                    contentDescription = "切换单位或币种",
                                    tint = if (isActive) PrecisionBlue else TextNeutralGray,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isActive) TextPureWhite.copy(alpha = 0.8f) else TextNeutralGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(if (compact) 8.dp else 12.dp))

            // Right numeric readout
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (prefixSymbol.isNotEmpty()) {
                    Text(
                        text = prefixSymbol,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = if (compact) 14.sp else 16.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = if (isActive) PrecisionBlue.copy(alpha = 0.85f) else TextMutedGray,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = displayValue,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = valueFontSize,
                        lineHeight = (valueFontSize.value + 4f).sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                    ),
                    color = if (isActive) PrecisionBlue else TextPureWhite,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("${testTagPrefix}_value_$code")
                )
                if (isActive) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(if (compact) 18.dp else 22.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(PrecisionBlue)
                    )
                }
            }
        }
    }
}

@Composable
fun AppleMinimalKeypad(
    onDigit: (Char) -> Unit,
    onDecimal: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSwap: () -> Unit,
    swapContentDescription: String,
    swapLabel: String = "互换",
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    fun triggerClick(action: () -> Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        action()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("apple_minimal_keypad")
    ) {
        val gap = if (maxHeight < 250.dp) 6.dp else 8.dp
        val rowHeight = ((maxHeight - gap * 3) / 4f).coerceAtLeast(48.dp)
        val doubleRowHeight = rowHeight * 2 + gap

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            // Row 1: 7, 8, 9, C
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                DigitKeyButton("7", Modifier.weight(1f).fillMaxHeight()) { triggerClick { onDigit('7') } }
                DigitKeyButton("8", Modifier.weight(1f).fillMaxHeight()) { triggerClick { onDigit('8') } }
                DigitKeyButton("9", Modifier.weight(1f).fillMaxHeight()) { triggerClick { onDigit('9') } }
                ActionTextKeyButton(
                    label = "C",
                    contentColor = InternationalOrange,
                    containerColor = SurfaceControl,
                    tag = "keypad_key_clear",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { triggerClick(onClear) }
                )
            }

            // Row 2: 4, 5, 6, Backspace
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                DigitKeyButton("4", Modifier.weight(1f).fillMaxHeight()) { triggerClick { onDigit('4') } }
                DigitKeyButton("5", Modifier.weight(1f).fillMaxHeight()) { triggerClick { onDigit('5') } }
                DigitKeyButton("6", Modifier.weight(1f).fillMaxHeight()) { triggerClick { onDigit('6') } }
                ActionIconKeyButton(
                    icon = Icons.AutoMirrored.Outlined.Backspace,
                    contentDescription = "退格",
                    contentColor = TextPureWhite,
                    containerColor = SurfaceControl,
                    tag = "keypad_key_backspace",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { triggerClick(onBackspace) }
                )
            }

            // Row 3 & Row 4: Left (1,2,3 / wide 0, .) + Right tall PrecisionBlue Swap button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(doubleRowHeight),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                Column(
                    modifier = Modifier
                        .weight(3f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight),
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        DigitKeyButton("1", Modifier.weight(1f).fillMaxHeight()) { triggerClick { onDigit('1') } }
                        DigitKeyButton("2", Modifier.weight(1f).fillMaxHeight()) { triggerClick { onDigit('2') } }
                        DigitKeyButton("3", Modifier.weight(1f).fillMaxHeight()) { triggerClick { onDigit('3') } }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight),
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        DigitKeyButton("0", Modifier.weight(2f).fillMaxHeight()) { triggerClick { onDigit('0') } }
                        DigitKeyButton(".", Modifier.weight(1f).fillMaxHeight()) { triggerClick(onDecimal) }
                    }
                }

                // Right tall quick-swap key (PrecisionBlue)
                val swapShape = RoundedCornerShape(14.dp)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(swapShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = TextPureWhite.copy(alpha = 0.25f)),
                            onClick = { triggerClick(onSwap) }
                        )
                        .testTag("keypad_key_swap"),
                    shape = swapShape,
                    color = PrecisionBlue,
                    tonalElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapVert,
                            contentDescription = swapContentDescription,
                            tint = OnPrecisionBlue,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = swapLabel,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = OnPrecisionBlue,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DigitKeyButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val tag = if (label == ".") "keypad_key_dot" else "keypad_key_$label"
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = PrecisionBlue.copy(alpha = 0.28f)),
                onClick = onClick
            )
            .testTag(tag),
        shape = shape,
        color = SurfaceCard,
        border = BorderStroke(0.8.dp, SurfaceBorder),
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                ),
                color = TextPureWhite,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ActionTextKeyButton(
    label: String,
    contentColor: Color,
    containerColor: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = contentColor.copy(alpha = 0.28f)),
                onClick = onClick
            )
            .testTag(tag),
        shape = shape,
        color = containerColor,
        border = BorderStroke(0.8.dp, SurfaceBorderHighlight.copy(alpha = 0.65f)),
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ActionIconKeyButton(
    icon: ImageVector,
    contentDescription: String,
    contentColor: Color,
    containerColor: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = PrecisionBlue.copy(alpha = 0.28f)),
                onClick = onClick
            )
            .testTag(tag),
        shape = shape,
        color = containerColor,
        border = BorderStroke(0.8.dp, SurfaceBorderHighlight.copy(alpha = 0.65f)),
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
