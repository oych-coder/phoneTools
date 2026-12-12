package com.example.ui.tools.decibel

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.preferences.CalibrationPreferences
import com.example.ui.components.AdaptiveInstrumentContainer
import com.example.ui.components.FlatInstrumentCard
import com.example.ui.components.LandscapeTwoPane
import com.example.ui.components.MinimalTopBar
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryMeasurementAccent
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceSheet
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import androidx.compose.ui.graphics.Color
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DecibelScreen(
    viewModel: DecibelViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRequestedOnce by remember { mutableStateOf(false) }
    var showCalibrationSheet by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        hasRequestedOnce = true
        if (granted) {
            viewModel.startListening()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasAudioPermission && !hasRequestedOnce) {
            hasRequestedOnce = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Re-check permission when returning from system settings & strictly release AudioRecord on pause/exit
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    hasAudioPermission = granted
                    if (granted) {
                        viewModel.startListening()
                    }
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    viewModel.stopListening()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (hasAudioPermission && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.startListening()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopListening()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .precisionInstrumentBackdrop(glowColor = CategoryMeasurementAccent.copy(alpha = 0.14f))
    ) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            MinimalTopBar(
                title = stringResource(R.string.tool_decibel),
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        val openAppSettings = {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
            Unit
        }
        val requestAudioPerm = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }

        AdaptiveInstrumentContainer(
            modifier = Modifier.padding(innerPadding),
            portraitMaxWidth = 560.dp,
            portraitContent = { _, _ ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!hasAudioPermission) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            DecibelPermissionCard(
                                onOpenSettings = openAppSettings,
                                onRequestPermission = requestAudioPerm
                            )
                        }
                    } else {
                        DecibelHeroReadout(
                            uiState = uiState,
                            compact = false,
                            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                        )
                        DecibelStatsCard(uiState = uiState)
                        Spacer(modifier = Modifier.height(12.dp))
                        DecibelWaveformCard(
                            samples = uiState.waveformSamples,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("decibel_waveform_card")
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        DecibelActionBar(
                            calibrationOffsetDb = uiState.calibrationOffsetDb,
                            onResetStats = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.resetStats()
                            },
                            onOpenCalibration = { showCalibrationSheet = true },
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }
            },
            landscapeContent = { _, _ ->
                if (!hasAudioPermission) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(modifier = Modifier.widthIn(max = 520.dp)) {
                            DecibelPermissionCard(
                                onOpenSettings = openAppSettings,
                                onRequestPermission = requestAudioPerm
                            )
                        }
                    }
                } else {
                    LandscapeTwoPane(
                        leftWeight = 0.96f,
                        rightWeight = 1.04f,
                        spacing = 14.dp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        leftPane = {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                DecibelHeroReadout(
                                    uiState = uiState,
                                    compact = true,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                DecibelStatsCard(uiState = uiState)
                                DecibelActionBar(
                                    calibrationOffsetDb = uiState.calibrationOffsetDb,
                                    onResetStats = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.resetStats()
                                    },
                                    onOpenCalibration = { showCalibrationSheet = true }
                                )
                            }
                        },
                        rightPane = {
                            DecibelWaveformCard(
                                samples = uiState.waveformSamples,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("decibel_waveform_card")
                            )
                        }
                    )
                }
            }
        )
    }
    }

    // Decibel ±dB Calibration Offset ModalBottomSheet
    if (showCalibrationSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCalibrationSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceSheet,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.testTag("decibel_calibration_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "麦克风声压校准偏移",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPureWhite
                    )
                    val sign = if (uiState.calibrationOffsetDb >= 0f) "+" else ""
                    Text(
                        text = String.format(Locale.US, "%s%.1f dB", sign, uiState.calibrationOffsetDb),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                        ),
                        color = PrecisionBlue
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "对照标准声级计微调麦克风增益偏差（自动本地持久化保存）",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.stepCalibrationOffset(-0.5f)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("decibel_cal_minus_button"),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = SurfaceControl,
                            contentColor = TextPureWhite
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Remove,
                            contentDescription = "减小偏移"
                        )
                    }

                    Slider(
                        value = uiState.calibrationOffsetDb,
                        onValueChange = viewModel::updateCalibrationOffset,
                        valueRange = CalibrationPreferences.MIN_DECIBEL_OFFSET_DB..CalibrationPreferences.MAX_DECIBEL_OFFSET_DB,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp)
                            .testTag("decibel_cal_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = PrecisionBlue,
                            activeTrackColor = PrecisionBlue,
                            inactiveTrackColor = SurfaceDivider
                        )
                    )

                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.stepCalibrationOffset(0.5f)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("decibel_cal_plus_button"),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = SurfaceControl,
                            contentColor = TextPureWhite
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "增大偏移"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.resetCalibrationOffset()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("decibel_cal_reset_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SurfaceControl,
                            contentColor = TextPureWhite
                        )
                    ) {
                        Text(
                            text = "归零 0.0 dB",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Button(
                        onClick = { showCalibrationSheet = false },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("decibel_cal_done_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrecisionBlue,
                            contentColor = OnPrecisionBlue
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.action_done),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DecibelPermissionCard(
    onOpenSettings: () -> Unit,
    onRequestPermission: () -> Unit
) {
    FlatInstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("decibel_permission_card"),
        containerColor = SurfaceCard,
        contentPadding = 22.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(PrecisionBlueContainer)
                    .border(0.8.dp, PrecisionBlue.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.MicOff,
                    contentDescription = "需要麦克风权限",
                    tint = PrecisionBlue,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "需要麦克风权限",
                style = MaterialTheme.typography.titleLarge,
                color = TextPureWhite,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "分贝计仅在当前页面实时计算环境声压级（dB），不录制或上传任何音频文件，退出即刻释放麦克风。",
                style = MaterialTheme.typography.bodyMedium,
                color = TextNeutralGray,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("decibel_open_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.8.dp, SurfaceBorderHighlight),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SurfaceControl,
                        contentColor = TextPureWhite
                    )
                ) {
                    Text(text = "系统设置", style = MaterialTheme.typography.titleSmall)
                }
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("decibel_grant_permission_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrecisionBlue,
                        contentColor = OnPrecisionBlue
                    )
                ) {
                    Text(
                        text = "授予权限",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun DecibelHeroReadout(
    uiState: DecibelUiState,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("decibel_hero_readout"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = uiState.currentDb?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-",
                style = if (compact) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge,
                color = if (uiState.isOverThreshold) InternationalOrange else TextPureWhite
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "dB",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                ),
                color = TextNeutralGray,
                modifier = Modifier.padding(bottom = if (compact) 4.dp else 8.dp)
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = uiState.audioError ?: uiState.acousticHint,
            style = MaterialTheme.typography.bodySmall,
            color = if (uiState.isOverThreshold || uiState.audioError != null) {
                InternationalOrange
            } else {
                TextNeutralGray
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DecibelStatsCard(uiState: DecibelUiState) {
    FlatInstrumentCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = SurfaceCard,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            DecibelStatCell(
                label = "最小",
                value = uiState.minDb?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-",
                color = TextPureWhite,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(28.dp)
                    .background(SurfaceDivider)
            )
            DecibelStatCell(
                label = "平均",
                value = uiState.avgDb?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-",
                color = PrecisionBlue,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(28.dp)
                    .background(SurfaceDivider)
            )
            DecibelStatCell(
                label = "最大",
                value = uiState.maxDb?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-",
                color = if ((uiState.maxDb ?: 0f) >= 85f) InternationalOrange else TextPureWhite,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DecibelActionBar(
    calibrationOffsetDb: Float,
    onResetStats: () -> Unit,
    onOpenCalibration: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onResetStats,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("decibel_reset_stats_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(0.8.dp, SurfaceBorderHighlight),
            colors = ButtonDefaults.buttonColors(
                containerColor = SurfaceControl,
                contentColor = TextPureWhite
            )
        ) {
            Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "重置极值",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Button(
            onClick = onOpenCalibration,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("decibel_calibrate_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PrecisionBlue,
                contentColor = OnPrecisionBlue
            )
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            val offsetSign = if (calibrationOffsetDb >= 0f) "+" else ""
            Text(
                text = if (calibrationOffsetDb == 0f) {
                    "±dB 校准"
                } else {
                    String.format(Locale.US, "偏移 %s%.1f dB", offsetSign, calibrationOffsetDb)
                },
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DecibelStatCell(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextMutedGray
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = TABULAR_NUMBERS_FEATURE
            ),
            color = color
        )
    }
}
