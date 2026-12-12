package com.example.ui.tools.currency

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Color
import com.example.ui.components.AdaptiveInstrumentContainer
import com.example.ui.components.AppleMinimalKeypad
import com.example.ui.components.ConversionUnitRowCard
import com.example.ui.components.LandscapeTwoPane
import com.example.ui.components.MinimalTopBar
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryConversionAccent
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceSheet
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyConverterScreen(
    onNavigateBack: () -> Unit,
    viewModel: CurrencyConverterViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current

    var pickerTargetSlotIndex by remember { mutableStateOf<Int?>(null) }

    val refreshTransition = rememberInfiniteTransition(label = "currency_refresh_spin")
    val refreshRotation by refreshTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "refresh_rotation"
    )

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
                title = stringResource(R.string.tool_currency_converter),
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.refreshRates(isManual = true)
                        },
                        enabled = !uiState.isRefreshing,
                        modifier = Modifier.testTag("currency_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.currency_refresh_rates),
                            tint = if (uiState.isRefreshing) PrecisionBlue else TextPureWhite,
                            modifier = Modifier.rotate(if (uiState.isRefreshing) refreshRotation else 0f)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        val rateStatusBar: @Composable () -> Unit = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isLive = uiState.rateSource == RateSourceState.LIVE_SYNCED && uiState.errorHint == null
                    Icon(
                        imageVector = if (isLive) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = if (isLive) PrecisionBlue else TextNeutralGray,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = uiState.rateStatusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextNeutralGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("currency_rate_status")
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = uiState.activePairRateSummary,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                    ),
                    color = PrecisionBlue,
                    maxLines = 1
                )
            }
        }

        AdaptiveInstrumentContainer(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            portraitContent = { _, _ ->
                // Strict single-screen zero-scroll split: Upper 4 currency cards + Lower Apple-style keypad
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    rateStatusBar()

                    Spacer(modifier = Modifier.height(6.dp))

                    // Upper Zone: 1 Active Primary Currency (Precision Blue) + 3 Synchronized Target Currencies
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1.06f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.rows.forEachIndexed { index, rowState ->
                            ConversionUnitRowCard(
                                code = rowState.info.code,
                                label = rowState.info.zhName,
                                prefixSymbol = rowState.info.symbol,
                                displayValue = rowState.formattedValue,
                                isActive = rowState.isActive,
                                testTagPrefix = "currency",
                                onSelectRow = { viewModel.selectActiveRow(index) },
                                onChangeUnit = { pickerTargetSlotIndex = index },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Lower Zone: Built-in Apple-style minimalist keypad (never invokes system IME)
                    AppleMinimalKeypad(
                        onDigit = viewModel::onDigit,
                        onDecimal = viewModel::onDecimalPoint,
                        onBackspace = viewModel::onBackspace,
                        onClear = viewModel::onClear,
                        onSwap = viewModel::onQuickSwap,
                        swapContentDescription = stringResource(R.string.currency_swap_action),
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
                            rateStatusBar()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                uiState.rows.forEachIndexed { index, rowState ->
                                    ConversionUnitRowCard(
                                        code = rowState.info.code,
                                        label = rowState.info.zhName,
                                        prefixSymbol = rowState.info.symbol,
                                        displayValue = rowState.formattedValue,
                                        isActive = rowState.isActive,
                                        testTagPrefix = "currency",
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
                            swapContentDescription = stringResource(R.string.currency_swap_action),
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
        val currentSelectedCode = uiState.slotCodes.getOrNull(targetSlot).orEmpty()
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { pickerTargetSlotIndex = null },
            sheetState = sheetState,
            containerColor = SurfaceSheet,
            contentColor = TextPureWhite,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            CurrencyPickerSheetContent(
                currentSlotCode = currentSelectedCode,
                activeSlotCodes = uiState.slotCodes,
                onSelectCurrency = { chosenCode ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.replaceSlotCurrency(targetSlot, chosenCode)
                    pickerTargetSlotIndex = null
                }
            )
        }
    }
}

@Composable
private fun CurrencyPickerSheetContent(
    currentSlotCode: String,
    activeSlotCodes: List<String>,
    onSelectCurrency: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp)
            .testTag("currency_picker_sheet")
    ) {
        Text(
            text = "选择替换币种",
            style = MaterialTheme.typography.titleLarge,
            color = TextPureWhite
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "点击任意主流货币即可替换当前行（已显示币种将自动互换位置）",
            style = MaterialTheme.typography.bodySmall,
            color = TextNeutralGray
        )
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(thickness = 0.5.dp, color = SurfaceDivider)
        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(
                items = CurrencyCatalog.supportedCurrencies,
                key = { it.code }
            ) { currency ->
                val isCurrent = currency.code == currentSlotCode
                val isAlreadyDisplayed = currency.code in activeSlotCodes && !isCurrent
                val shape = RoundedCornerShape(14.dp)

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = PrecisionBlue.copy(alpha = 0.22f)),
                            onClick = { onSelectCurrency(currency.code) }
                        )
                        .testTag("currency_option_${currency.code}"),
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
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = currency.code,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isCurrent) PrecisionBlue else TextPureWhite,
                            modifier = Modifier.width(56.dp)
                        )
                        Text(
                            text = currency.zhName,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPureWhite,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = currency.symbol,
                            style = MaterialTheme.typography.labelLarge,
                            color = TextMutedGray,
                            modifier = Modifier.padding(end = 10.dp)
                        )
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
