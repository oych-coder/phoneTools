package com.example.ui.tools.radix

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.preferences.BarcodeFavoriteRecord
import com.example.data.preferences.ConversionPreferences
import com.example.ui.components.AdaptiveInstrumentContainer
import com.example.ui.components.HardwareHaptics
import com.example.ui.components.LandscapeTwoPane
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryConversionAccent
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.SurfaceSheet
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadixConverterScreen(
    onNavigateBack: () -> Unit,
    viewModel: BarcodeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val clipboardManager = LocalClipboardManager.current

    var showEditDialog by remember { mutableStateOf(false) }
    var showFullscreenHighlight by remember { mutableStateOf(false) }
    var showFavoritesSheet by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.content, uiState.selectedFormat) {
        copiedFeedback = false
    }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(2000L)
            copiedFeedback = false
        }
    }

    val canFullscreen = uiState.renderResult is BarcodeRenderResult.Success

    Box(
        modifier = Modifier
            .fillMaxSize()
            .precisionInstrumentBackdrop(glowColor = CategoryConversionAccent.copy(alpha = 0.14f))
    ) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            BarcodeDualModeTopBar(
                activeMode = uiState.activeMode,
                onModeSelected = { mode ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.selectWorkspaceMode(mode)
                },
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentAlignment = Alignment.TopCenter
        ) {
            when (uiState.activeMode) {
                BarcodeWorkspaceMode.SCAN -> {
                    BarcodeScannerPane(
                        isPaused = uiState.isScanningPaused,
                        feedbackMessage = uiState.scanFeedbackMessage,
                        onBarcodeDetected = { rawValue, mlKitFormat ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            HardwareHaptics.triggerPrecisionTick(context)
                            viewModel.onBarcodeDetected(rawValue, mlKitFormat)
                        },
                        onFeedbackMessage = viewModel::showScanFeedback,
                        onClearFeedback = viewModel::clearScanFeedback,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                BarcodeWorkspaceMode.GENERATE -> {
                    val plaintextBar: @Composable (BarcodeRenderResult.Success) -> Unit = { result ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = PrecisionBlue.copy(alpha = 0.22f)),
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(result.encodedText))
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        HardwareHaptics.triggerPrecisionTick(context)
                                        copiedFeedback = true
                                    }
                                )
                                .testTag("barcode_plaintext_card"),
                            shape = RoundedCornerShape(16.dp),
                            color = SurfaceCard,
                            border = BorderStroke(0.8.dp, SurfaceBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = result.format.fullLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = PrecisionBlue
                                        )
                                        val note = result.infoNote
                                        if (note != null) {
                                            Text(
                                                text = "· $note",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TextNeutralGray,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = result.encodedText,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                        ),
                                        color = TextPureWhite,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("barcode_plaintext_value")
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = stringResource(R.string.barcode_copy_content),
                                        tint = if (copiedFeedback) PrecisionBlue else TextNeutralGray,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (copiedFeedback) {
                                            stringResource(R.string.barcode_scan_copied)
                                        } else {
                                            "复制"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (copiedFeedback) PrecisionBlue else TextNeutralGray
                                    )
                                }
                            }
                        }
                    }

                    val actionDock: @Composable () -> Unit = {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            BarcodeActionButton(
                                icon = Icons.Outlined.Edit,
                                label = stringResource(R.string.barcode_action_edit),
                                isPrimary = false,
                                enabled = true,
                                testTag = "barcode_action_edit",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showEditDialog = true
                                }
                            )
                            BarcodeActionButton(
                                icon = Icons.Outlined.BrightnessHigh,
                                label = stringResource(R.string.barcode_action_fullscreen),
                                isPrimary = true,
                                enabled = canFullscreen,
                                testTag = "barcode_action_fullscreen",
                                modifier = Modifier.weight(1.15f),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showFullscreenHighlight = true
                                }
                            )
                            BarcodeActionButton(
                                icon = if (uiState.isCurrentFavorited) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                label = "${stringResource(R.string.barcode_action_favorites)} ${uiState.favorites.size}/${ConversionPreferences.MAX_BARCODE_FAVORITES}",
                                isPrimary = false,
                                enabled = true,
                                testTag = "barcode_action_favorites",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.clearStatusNotice()
                                    showFavoritesSheet = true
                                }
                            )
                        }
                    }

                    AdaptiveInstrumentContainer(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                                )
                            ),
                        portraitContent = { _, _ ->
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                BarcodeFormatSegmentedBar(
                                    selectedFormat = uiState.selectedFormat,
                                    onFormatSelected = { format ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        copiedFeedback = false
                                        viewModel.selectFormat(format)
                                    }
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    when (val result = uiState.renderResult) {
                                        is BarcodeRenderResult.Success -> {
                                            QuietZoneBarcodeCard(
                                                result = result,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    showFullscreenHighlight = true
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(1f, fill = false)
                                            )
                                            Spacer(modifier = Modifier.height(16.dp))
                                            plaintextBar(result)
                                        }

                                        is BarcodeRenderResult.FormatHint -> {
                                            GentleFormatHintCard(
                                                hint = result,
                                                onApplySuggestion = { suggested ->
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    viewModel.updateContent(suggested)
                                                },
                                                onOpenEdit = { showEditDialog = true }
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))
                                actionDock()
                            }
                        },
                        landscapeContent = { _, _ ->
                            LandscapeTwoPane(
                                leftWeight = 1.0f,
                                rightWeight = 1.05f,
                                spacing = 16.dp,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                leftPane = {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        when (val result = uiState.renderResult) {
                                            is BarcodeRenderResult.Success -> {
                                                QuietZoneBarcodeCard(
                                                    result = result,
                                                    compact = true,
                                                    onClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        showFullscreenHighlight = true
                                                    },
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }

                                            is BarcodeRenderResult.FormatHint -> {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .verticalScroll(rememberScrollState()),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    GentleFormatHintCard(
                                                        hint = result,
                                                        onApplySuggestion = { suggested ->
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            viewModel.updateContent(suggested)
                                                        },
                                                        onOpenEdit = { showEditDialog = true }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                rightPane = {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        BarcodeFormatSegmentedBar(
                                            selectedFormat = uiState.selectedFormat,
                                            onFormatSelected = { format ->
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                copiedFeedback = false
                                                viewModel.selectFormat(format)
                                            }
                                        )

                                        Spacer(modifier = Modifier.height(10.dp))

                                        val result = uiState.renderResult
                                        if (result is BarcodeRenderResult.Success) {
                                            plaintextBar(result)
                                        }

                                        Spacer(modifier = Modifier.height(10.dp))

                                        actionDock()
                                    }
                                }
                            )
                        }
                    )
                }
            }
        }
    }
    }

    val activeScanResult = uiState.scannedResult
    if (activeScanResult != null && uiState.activeMode == BarcodeWorkspaceMode.SCAN) {
        val resultSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.resumeScanning() },
            sheetState = resultSheetState,
            containerColor = SurfaceSheet,
            contentColor = TextPureWhite,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            BarcodeScanResultSheetContent(
                result = activeScanResult,
                onConvertToGenerate = {
                    viewModel.transferScannedToGenerate(activeScanResult)
                },
                onContinueScan = {
                    viewModel.resumeScanning()
                }
            )
        }
    }

    if (showEditDialog) {
        BarcodeEditDialog(
            initialContent = uiState.content,
            selectedFormat = uiState.selectedFormat,
            onDismiss = { showEditDialog = false },
            onApply = { updated ->
                copiedFeedback = false
                viewModel.updateContent(updated)
                showEditDialog = false
            }
        )
    }

    if (showFullscreenHighlight) {
        val successResult = uiState.renderResult as? BarcodeRenderResult.Success
        if (successResult != null) {
            FullscreenBarcodeHighlightDialog(
                result = successResult,
                onDismiss = { showFullscreenHighlight = false }
            )
        } else {
            showFullscreenHighlight = false
        }
    }

    if (showFavoritesSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFavoritesSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceSheet,
            contentColor = TextPureWhite,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            BarcodeFavoritesSheetContent(
                favorites = uiState.favorites,
                isCurrentFavorited = uiState.isCurrentFavorited,
                statusNotice = uiState.statusNotice,
                onSaveCurrent = viewModel::saveCurrentToFavorites,
                onSelectFavorite = { record ->
                    copiedFeedback = false
                    viewModel.applyFavorite(record)
                    showFavoritesSheet = false
                },
                onDeleteFavorite = viewModel::deleteFavorite
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BarcodeDualModeTopBar(
    activeMode: BarcodeWorkspaceMode,
    onModeSelected: (BarcodeWorkspaceMode) -> Unit,
    onNavigateBack: () -> Unit
) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isCompactHeight = configuration.screenWidthDp > configuration.screenHeightDp && configuration.screenHeightDp < 520

    val modeSwitcher: @Composable (Modifier) -> Unit = { swMod ->
        Surface(
            modifier = swMod.testTag("barcode_workspace_mode_switcher"),
            shape = RoundedCornerShape(14.dp),
            color = SurfaceRecessed,
            border = BorderStroke(0.8.dp, SurfaceBorder),
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopModeSegmentButton(
                    label = stringResource(R.string.barcode_mode_scan),
                    selected = activeMode == BarcodeWorkspaceMode.SCAN,
                    testTag = "barcode_mode_scan_tab",
                    modifier = Modifier.weight(1f),
                    onClick = { onModeSelected(BarcodeWorkspaceMode.SCAN) }
                )
                TopModeSegmentButton(
                    label = stringResource(R.string.barcode_mode_generate),
                    selected = activeMode == BarcodeWorkspaceMode.GENERATE,
                    testTag = "barcode_mode_generate_tab",
                    modifier = Modifier.weight(1f),
                    onClick = { onModeSelected(BarcodeWorkspaceMode.GENERATE) }
                )
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (isCompactHeight) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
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
                modeSwitcher(
                    Modifier
                        .align(Alignment.Center)
                        .width(220.dp)
                        .height(40.dp)
                )
            }
        } else {
            CenterAlignedTopAppBar(
                title = {
                    modeSwitcher(
                        Modifier
                            .width(220.dp)
                            .height(48.dp)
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
                windowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                ),
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
        }
        HorizontalDivider(
            thickness = 0.6.dp,
            color = SurfaceBorder.copy(alpha = 0.65f)
        )
    }
}

@Composable
private fun TopModeSegmentButton(
    label: String,
    selected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(if (selected) PrecisionBlue else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = PrecisionBlue.copy(alpha = 0.25f)),
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) OnPrecisionBlue else TextNeutralGray,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}


@Composable
private fun BarcodeFormatSegmentedBar(
    selectedFormat: CodeFormatOption,
    onFormatSelected: (CodeFormatOption) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("barcode_format_switcher"),
        shape = RoundedCornerShape(14.dp),
        color = SurfaceRecessed,
        border = BorderStroke(0.8.dp, SurfaceBorder),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CodeFormatOption.entries.forEach { option ->
                val isSelected = option == selectedFormat
                val shape = RoundedCornerShape(12.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(shape)
                        .background(if (isSelected) PrecisionBlue else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = PrecisionBlue.copy(alpha = 0.25f)),
                            onClick = { onFormatSelected(option) }
                        )
                        .testTag("barcode_format_${option.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = option.shortLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) OnPrecisionBlue else TextNeutralGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun QuietZoneBarcodeCard(
    result: BarcodeRenderResult.Success,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val cardShape = RoundedCornerShape(if (compact) 20.dp else 24.dp)
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val maxSquareSize = minOf(maxWidth, maxHeight.coerceAtMost(320.dp)).coerceAtLeast(120.dp)
        val linearHeight = minOf(maxHeight, 220.dp).coerceAtLeast(120.dp)
        val quietPadding = if (compact) 16.dp else 24.dp
        Surface(
            modifier = Modifier
                .then(
                    if (result.format.isTwoDimensional) {
                        Modifier.size(maxSquareSize)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .height(linearHeight)
                    }
                )
                .clip(cardShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = PrecisionBlue.copy(alpha = 0.16f)),
                    onClick = onClick
                )
                .testTag("barcode_quiet_zone_card"),
            shape = cardShape,
            color = Color.White,
            tonalElevation = 0.dp
        ) {
            // Pure white high-contrast Quiet Zone padding around every edge
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .padding(quietPadding),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = result.bitmap,
                    contentDescription = "${result.format.fullLabel}: ${result.encodedText}",
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.None,
                    modifier = if (result.format.isTwoDimensional) {
                        Modifier
                            .fillMaxSize()
                            .aspectRatio(1f)
                    } else {
                        Modifier.fillMaxSize()
                    }
                )
            }
        }
    }
}

@Composable
private fun GentleFormatHintCard(
    hint: BarcodeRenderResult.FormatHint,
    onApplySuggestion: (String) -> Unit,
    onOpenEdit: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("barcode_format_hint_card"),
        shape = RoundedCornerShape(22.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, InternationalOrange.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(InternationalOrange.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = hint.title,
                    tint = InternationalOrange,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = hint.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextPureWhite,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = hint.message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextNeutralGray,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hint.suggestedFixContent != null && hint.suggestedFixLabel != null) {
                    Button(
                        onClick = { onApplySuggestion(hint.suggestedFixContent) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrecisionBlue,
                            contentColor = OnPrecisionBlue
                        ),
                        modifier = Modifier.testTag("barcode_apply_suggestion_button")
                    ) {
                        Text(
                            text = hint.suggestedFixLabel,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenEdit,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SurfaceDivider),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPureWhite)
                ) {
                    Text(
                        text = stringResource(R.string.barcode_action_edit),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun BarcodeActionButton(
    icon: ImageVector,
    label: String,
    isPrimary: Boolean,
    enabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val bgColor = when {
        !enabled -> SurfaceCard.copy(alpha = 0.5f)
        isPrimary -> PrecisionBlue
        else -> SurfaceControl
    }
    val fgColor = when {
        !enabled -> TextMutedGray
        isPrimary -> OnPrecisionBlue
        else -> TextPureWhite
    }
    val border = if (!isPrimary && enabled) BorderStroke(0.8.dp, SurfaceBorderHighlight) else null

    Surface(
        modifier = modifier
            .height(54.dp)
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = PrecisionBlue.copy(alpha = 0.25f)),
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
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fgColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BarcodeEditDialog(
    initialContent: String,
    selectedFormat: CodeFormatOption,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var draft by remember(initialContent) { mutableStateOf(initialContent) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSheet,
        titleContentColor = TextPureWhite,
        textContentColor = TextPureWhite,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "编辑码制内容",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "当前码制：${selectedFormat.fullLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("barcode_edit_input"),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = JetBrainsMonoFamily,
                        color = TextPureWhite
                    ),
                    placeholder = {
                        Text(
                            text = if (selectedFormat == CodeFormatOption.EAN_13) {
                                "输入 12 或 13 位纯数字商品码"
                            } else {
                                "输入文本、链接或序列号"
                            },
                            color = TextMutedGray
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrecisionBlue,
                        unfocusedBorderColor = SurfaceBorder,
                        cursorColor = PrecisionBlue,
                        focusedContainerColor = SurfaceRecessed,
                        unfocusedContainerColor = SurfaceRecessed
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val pasted = clipboardManager.getText()?.text
                            if (!pasted.isNullOrEmpty()) {
                                draft = pasted
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("barcode_edit_paste_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SurfaceDivider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPureWhite)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentPaste,
                            contentDescription = stringResource(R.string.barcode_paste),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.barcode_paste))
                    }
                    OutlinedButton(
                        onClick = { draft = "" },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("barcode_edit_clear_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SurfaceDivider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = InternationalOrange)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.barcode_clear),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.barcode_clear))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(draft) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrecisionBlue,
                    contentColor = OnPrecisionBlue
                ),
                modifier = Modifier.testTag("barcode_edit_apply_button")
            ) {
                Text(text = stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", color = TextNeutralGray)
            }
        }
    )
}

@Composable
private fun FullscreenBarcodeHighlightDialog(
    result: BarcodeRenderResult.Success,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    // Boost window brightness to maximum while fullscreen highlight is visible; restore automatically on exit
    DisposableEffect(context) {
        val activity = context.findActivity()
        val window = activity?.window
        val originalBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE

        if (window != null) {
            val params = window.attributes
            params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
            window.attributes = params
        }

        onDispose {
            if (window != null) {
                val params = window.attributes
                params.screenBrightness = originalBrightness
                window.attributes = params
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(onBack = onDismiss)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(PureBlack)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("barcode_fullscreen_overlay")
        ) {
            val isLandscapeFull = maxWidth > maxHeight
            val availableCodeHeight = (maxHeight - 130.dp).coerceAtLeast(140.dp)
            val squareSize = minOf(maxWidth, availableCodeHeight)

            // Top brightness badge & close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PrecisionBlueContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BrightnessHigh,
                            contentDescription = null,
                            tint = PrecisionBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "高亮扫码模式 · 退出恢复亮度",
                            style = MaterialTheme.typography.labelMedium,
                            color = PrecisionBlue
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("barcode_fullscreen_close")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "退出全屏高亮",
                        tint = TextPureWhite
                    )
                }
            }

            // Centered enlarged pure-white Quiet Zone card + plaintext
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 48.dp)
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier
                        .then(
                            if (result.format.isTwoDimensional) {
                                Modifier.size(squareSize)
                            } else {
                                Modifier
                                    .fillMaxWidth(if (isLandscapeFull) 0.78f else 1f)
                                    .height(minOf(260.dp, availableCodeHeight))
                            }
                        ),
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White)
                            .padding(if (isLandscapeFull) 18.dp else 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = result.bitmap,
                            contentDescription = result.encodedText,
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (isLandscapeFull) 10.dp else 20.dp))

                Text(
                    text = result.encodedText,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                    ),
                    color = TextPureWhite,
                    textAlign = TextAlign.Center,
                    maxLines = if (isLandscapeFull) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${result.format.fullLabel} · 轻触空白处返回",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray
                )
            }
        }
    }
}

@Composable
private fun BarcodeFavoritesSheetContent(
    favorites: List<BarcodeFavoriteRecord>,
    isCurrentFavorited: Boolean,
    statusNotice: String?,
    onSaveCurrent: () -> Unit,
    onSelectFavorite: (BarcodeFavoriteRecord) -> Unit,
    onDeleteFavorite: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp)
            .testTag("barcode_favorites_sheet")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "常用码快速收藏",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPureWhite
                )
                Text(
                    text = "本地离线保存最多 ${ConversionPreferences.MAX_BARCODE_FAVORITES} 条常用码（已存 ${favorites.size}/${ConversionPreferences.MAX_BARCODE_FAVORITES}）",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray
                )
            }
            Button(
                onClick = onSaveCurrent,
                enabled = !isCurrentFavorited && favorites.size < ConversionPreferences.MAX_BARCODE_FAVORITES,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrecisionBlue,
                    contentColor = OnPrecisionBlue,
                    disabledContainerColor = SurfaceControl,
                    disabledContentColor = TextMutedGray
                ),
                modifier = Modifier.testTag("barcode_save_favorite_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Star,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isCurrentFavorited) "已收藏" else "收藏当前",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        if (statusNotice != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = statusNotice,
                style = MaterialTheme.typography.bodySmall,
                color = PrecisionBlue
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(thickness = 0.5.dp, color = SurfaceDivider)
        Spacer(modifier = Modifier.height(12.dp))

        if (favorites.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 26.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "暂无收藏记录，点击右上角「收藏当前」快速保存常用码",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextNeutralGray,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                favorites.forEach { item ->
                    val formatOption = CodeFormatOption.fromNameOrDefault(item.formatName)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = PrecisionBlue.copy(alpha = 0.22f)),
                                onClick = { onSelectFavorite(item) }
                            )
                            .testTag("barcode_favorite_item_${item.id}"),
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceControl,
                        border = BorderStroke(0.7.dp, SurfaceBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = PrecisionBlueContainer
                            ) {
                                Text(
                                    text = formatOption.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PrecisionBlue,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = item.content,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = TextPureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onDeleteFavorite(item.id) },
                                modifier = Modifier.testTag("barcode_delete_favorite_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "删除收藏",
                                    tint = TextNeutralGray,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
