package com.example.ui.tools.length

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import androidx.compose.foundation.BorderStroke
import com.example.ui.components.AdaptiveInstrumentContainer
import com.example.ui.components.AppleMinimalKeypad
import com.example.ui.components.ConversionUnitRowCard
import com.example.ui.components.LandscapeTwoPane
import com.example.ui.components.MinimalTopBar
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryConversionAccent
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.SurfaceSheet
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LengthConverterScreen(
    onNavigateBack: () -> Unit,
    viewModel: LengthConverterViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current

    var pickerTargetSlotIndex by remember { mutableStateOf<Int?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .precisionInstrumentBackdrop(glowColor = CategoryConversionAccent.copy(alpha = 0.14f))
    ) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            MinimalTopBar(
                title = stringResource(R.string.tool_length_converter),
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        AdaptiveInstrumentContainer(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            portraitContent = { _, _ ->
                // Identical single-screen zero-scroll split as Currency Converter
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    // Quick unit group switcher for instant access to mm/cm/m/inch + km/ft/yd/mil
                    LengthPresetSwitcherBar(
                        activePreset = uiState.matchedPreset,
                        onSelectPreset = { preset ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.applyPreset(preset)
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Upper Zone: 1 Active Primary Unit (Precision Blue) + 3 Synchronized Length Unit Cards
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1.06f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.rows.forEachIndexed { index, rowState ->
                            ConversionUnitRowCard(
                                code = rowState.unit.code,
                                label = rowState.unit.zhName,
                                prefixSymbol = "",
                                displayValue = rowState.formattedValue,
                                isActive = rowState.isActive,
                                testTagPrefix = "length",
                                onSelectRow = { viewModel.selectActiveRow(index) },
                                onChangeUnit = { pickerTargetSlotIndex = index },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Lower Zone: Shared Apple-style minimalist keypad (zero system IME)
                    AppleMinimalKeypad(
                        onDigit = viewModel::onDigit,
                        onDecimal = viewModel::onDecimalPoint,
                        onBackspace = viewModel::onBackspace,
                        onClear = viewModel::onClear,
                        onSwap = viewModel::onQuickSwap,
                        swapContentDescription = stringResource(R.string.length_swap_action),
                        swapLabel = "互换",
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.94f)
                            .padding(bottom = 4.dp)
                    )
                }
            },
            landscapeContent = { _, _ ->
                LandscapeTwoPane(
                    leftWeight = 1.08f,
                    rightWeight = 0.92f,
                    spacing = 14.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    leftPane = {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LengthPresetSwitcherBar(
                                activePreset = uiState.matchedPreset,
                                onSelectPreset = { preset ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.applyPreset(preset)
                                },
                                compact = true
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                uiState.rows.forEachIndexed { index, rowState ->
                                    ConversionUnitRowCard(
                                        code = rowState.unit.code,
                                        label = rowState.unit.zhName,
                                        prefixSymbol = "",
                                        displayValue = rowState.formattedValue,
                                        isActive = rowState.isActive,
                                        testTagPrefix = "length",
                                        onSelectRow = { viewModel.selectActiveRow(index) },
                                        onChangeUnit = { pickerTargetSlotIndex = index },
                                        compact = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    },
                    rightPane = {
                        AppleMinimalKeypad(
                            onDigit = viewModel::onDigit,
                            onDecimal = viewModel::onDecimalPoint,
                            onBackspace = viewModel::onBackspace,
                            onClear = viewModel::onClear,
                            onSwap = viewModel::onQuickSwap,
                            swapContentDescription = stringResource(R.string.length_swap_action),
                            swapLabel = "互换",
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                        )
                    }
                )
            }
        )
    }
    }

    val targetSlot = pickerTargetSlotIndex
    if (targetSlot != null) {
        val currentCode = uiState.slotCodes.getOrNull(targetSlot).orEmpty()
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { pickerTargetSlotIndex = null },
            sheetState = sheetState,
            containerColor = SurfaceSheet,
            contentColor = TextPureWhite,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            LengthUnitPickerSheetContent(
                currentSlotCode = currentCode,
                activeSlotCodes = uiState.slotCodes,
                onSelectUnit = { unit ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.replaceSlotUnit(targetSlot, unit)
                    pickerTargetSlotIndex = null
                }
            )
        }
    }
}

@Composable
private fun LengthPresetSwitcherBar(
    activePreset: LengthPresetGroup?,
    onSelectPreset: (LengthPresetGroup) -> Unit,
    compact: Boolean = false
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("length_preset_switcher"),
        shape = RoundedCornerShape(14.dp),
        color = SurfaceRecessed,
        border = BorderStroke(0.8.dp, SurfaceBorder),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            LengthPresetGroup.entries.forEach { preset ->
                val isSelected = preset == activePreset
                val shape = RoundedCornerShape(11.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(if (compact) 36.dp else 42.dp)
                        .clip(shape)
                        .background(if (isSelected) PrecisionBlue else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = PrecisionBlue.copy(alpha = 0.25f)),
                            onClick = { onSelectPreset(preset) }
                        )
                        .testTag("length_preset_${preset.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) OnPrecisionBlue else TextNeutralGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LengthUnitPickerSheetContent(
    currentSlotCode: String,
    activeSlotCodes: List<String>,
    onSelectUnit: (LengthUnit) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 18.dp)
            .testTag("length_unit_picker_sheet")
    ) {
        Text(
            text = "选择长度单位",
            style = MaterialTheme.typography.titleLarge,
            color = TextPureWhite
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "支持公制、英制及 PCB 工程密耳（mil），点击替换当前行",
            style = MaterialTheme.typography.bodySmall,
            color = TextNeutralGray
        )
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(thickness = 0.5.dp, color = SurfaceDivider)
        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LengthUnit.entries.forEach { unit ->
                val isCurrent = unit.code.equals(currentSlotCode, ignoreCase = true)
                val isAlreadyDisplayed = activeSlotCodes.any { it.equals(unit.code, ignoreCase = true) } && !isCurrent
                val shape = RoundedCornerShape(14.dp)

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = PrecisionBlue.copy(alpha = 0.22f)),
                            onClick = { onSelectUnit(unit) }
                        )
                        .testTag("length_option_${unit.code}"),
                    shape = shape,
                    color = if (isCurrent) PrecisionBlueContainer else SurfaceControl.copy(alpha = 0.72f),
                    border = BorderStroke(
                        0.7.dp,
                        if (isCurrent) PrecisionBlue.copy(alpha = 0.45f) else SurfaceBorder
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = unit.code,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isCurrent) PrecisionBlue else TextPureWhite,
                            modifier = Modifier.width(62.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = unit.zhName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPureWhite
                            )
                            Text(
                                text = unit.categoryDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextNeutralGray
                            )
                        }
                        when {
                            isCurrent -> Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "当前选中",
                                tint = PrecisionBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            isAlreadyDisplayed -> Text(
                                text = "互换",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextNeutralGray
                            )
                        }
                    }
                }
            }
        }
    }
}
