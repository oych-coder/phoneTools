package com.example.ui.tools.radix

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.HardwareHaptics
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite

@Composable
internal fun BarcodeScanResultSheetContent(
    result: ScannedBarcodeResult,
    onConvertToGenerate: () -> Unit,
    onContinueScan: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    var copied by remember(result.rawValue) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 22.dp)
            .testTag("barcode_scan_result_sheet")
    ) {
        // 1. Top format capsule + character count & copied indicator
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = PrecisionBlueContainer,
                    border = BorderStroke(0.5.dp, PrecisionBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("barcode_scan_result_format_pill")
                ) {
                    Text(
                        text = result.formatLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = PrecisionBlue,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Text(
                    text = "${result.rawValue.length} 字符 · 长按可选词",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextNeutralGray
                )
            }

            if (copied) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = PrecisionBlueContainer
                ) {
                    Text(
                        text = stringResource(R.string.barcode_scan_copied),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = PrecisionBlue,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 2. Fixed-height inset card with monospace SelectionContainer & internal scroll only
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 108.dp, max = 168.dp)
                .testTag("barcode_scan_result_text_card"),
            shape = RoundedCornerShape(16.dp),
            color = SurfaceRecessed,
            border = BorderStroke(0.8.dp, SurfaceBorder)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = result.rawValue,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontFeatureSettings = TABULAR_NUMBERS_FEATURE,
                            lineHeight = 22.sp
                        ),
                        color = TextPureWhite,
                        modifier = Modifier.testTag("barcode_scan_result_text")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 3. Bottom 3 capsule action buttons: One-Tap Copy (Primary), Convert & Display, Continue Scan
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ScanResultCapsuleButton(
                icon = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                label = if (copied) {
                    stringResource(R.string.barcode_scan_copied)
                } else {
                    stringResource(R.string.barcode_scan_copy)
                },
                isPrimary = true,
                testTag = "barcode_scan_copy_button",
                modifier = Modifier.weight(1.08f),
                onClick = {
                    clipboardManager.setText(AnnotatedString(result.rawValue))
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    HardwareHaptics.triggerPrecisionTick(context)
                    copied = true
                }
            )

            ScanResultCapsuleButton(
                icon = Icons.Outlined.QrCode2,
                label = stringResource(R.string.barcode_scan_convert),
                isPrimary = false,
                testTag = "barcode_scan_convert_button",
                modifier = Modifier.weight(1f),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onConvertToGenerate()
                }
            )

            ScanResultCapsuleButton(
                icon = Icons.Outlined.CenterFocusWeak,
                label = stringResource(R.string.barcode_scan_continue),
                isPrimary = false,
                testTag = "barcode_scan_continue_button",
                modifier = Modifier.weight(1f),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onContinueScan()
                }
            )
        }
    }
}

@Composable
private fun ScanResultCapsuleButton(
    icon: ImageVector,
    label: String,
    isPrimary: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val bgColor = if (isPrimary) PrecisionBlue else SurfaceControl
    val fgColor = if (isPrimary) OnPrecisionBlue else TextPureWhite
    val border = if (isPrimary) null else BorderStroke(0.8.dp, SurfaceBorderHighlight)

    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = if (isPrimary) Color.White.copy(alpha = 0.25f) else PrecisionBlue.copy(alpha = 0.25f)),
                onClick = onClick
            )
            .testTag(testTag),
        shape = shape,
        color = bgColor,
        border = border,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fgColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
