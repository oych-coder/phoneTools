package com.example.ui.tools.level

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExposureZero
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.SensorsOff
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.AdaptiveInstrumentContainer
import com.example.ui.components.FlatInstrumentCard
import com.example.ui.components.HardwareHaptics
import com.example.ui.components.LandscapeTwoPane
import com.example.ui.components.MinimalTopBar
import com.example.ui.components.MinimalUnavailableView
import com.example.ui.components.currentDisplayRotation
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryMechanicsAccent
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.PrecisionGreen
import com.example.ui.theme.PrecisionGreenContainer
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun SpiritLevelScreen(
    viewModel: SpiritLevelViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val haptic = LocalHapticFeedback.current

    // Sync active Display.rotation on orientation changes AND direct 180° flips (ROTATION_90 <-> ROTATION_270)
    LaunchedEffect(configuration.orientation, configuration.screenWidthDp, configuration.screenHeightDp) {
        viewModel.updateDisplayRotation(context.currentDisplayRotation())
    }

    DisposableEffect(context) {
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                viewModel.updateDisplayRotation(context.currentDisplayRotation())
            }
        }
        displayManager?.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose {
            displayManager?.unregisterDisplayListener(listener)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val activity = context.findHostActivity()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.updateDisplayRotation(context.currentDisplayRotation())
                    viewModel.startListening()
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    // Do not kill AudioTrack or sensor stream during portrait <-> landscape rotation
                    if (activity?.isChangingConfigurations != true) {
                        viewModel.stopListening()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.updateDisplayRotation(context.currentDisplayRotation())
            viewModel.startListening()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (activity?.isChangingConfigurations != true) {
                viewModel.stopListening()
            }
        }
    }

    // Single debounced haptic pulse on entering 0.0° / 90.0° ±0.2° lock
    var lockFeedbackArmed by remember { mutableStateOf(true) }
    LaunchedEffect(
        uiState.isPrecisionLocked,
        uiState.linearSignedErrorDeg,
        uiState.primaryAngleDeg,
        uiState.displayMode,
        uiState.isHeld,
        uiState.isListening
    ) {
        if (!uiState.isListening || uiState.isHeld || uiState.sensorSource == LevelSensorSource.UNAVAILABLE) {
            return@LaunchedEffect
        }
        val distFromTarget = if (uiState.displayMode == LevelDisplayMode.FLAT_BULLSEYE) {
            uiState.primaryAngleDeg
        } else {
            abs(uiState.linearSignedErrorDeg)
        }
        if (lockFeedbackArmed && uiState.isPrecisionLocked) {
            HardwareHaptics.triggerPrecisionTick(context)
            lockFeedbackArmed = false
        } else if (!lockFeedbackArmed && distFromTarget >= 0.65f) {
            lockFeedbackArmed = true
        }
    }

    val isRelativeZeroLock = uiState.isPrecisionLocked && uiState.lockTarget == LevelLockTarget.RELATIVE_ZERO
    val activeLockColor = if (isRelativeZeroLock) PrecisionBlue else PrecisionGreen
    val activeLockContainer = if (isRelativeZeroLock) PrecisionBlueContainer else PrecisionGreenContainer

    val heroReadoutColor by animateColorAsState(
        targetValue = when {
            uiState.isPrecisionLocked -> activeLockColor
            uiState.isHeld -> PrecisionBlue
            else -> TextPureWhite
        },
        animationSpec = tween(durationMillis = 150),
        label = "levelHeroColor"
    )

    val backdropGlowColor by animateColorAsState(
        targetValue = when {
            uiState.isPrecisionLocked && isRelativeZeroLock -> PrecisionBlue.copy(alpha = 0.34f)
            uiState.isPrecisionLocked -> PrecisionGreen.copy(alpha = 0.34f)
            else -> CategoryMechanicsAccent.copy(alpha = 0.14f)
        },
        animationSpec = tween(durationMillis = 200),
        label = "levelBackdropGlow"
    )

    val lockScreenWashColor by animateColorAsState(
        targetValue = if (uiState.isPrecisionLocked) {
            activeLockColor.copy(alpha = 0.08f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 200),
        label = "levelLockScreenWash"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .precisionInstrumentBackdrop(glowColor = backdropGlowColor)
            .background(lockScreenWashColor)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                MinimalTopBar(
                    title = stringResource(R.string.tool_spirit_level),
                    onNavigateBack = onNavigateBack,
                    actions = {
                        if (uiState.sensorSource != LevelSensorSource.UNAVAILABLE) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.toggleSound()
                                },
                                modifier = Modifier.testTag("level_sound_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (uiState.isSoundEnabled) {
                                        Icons.Outlined.VolumeUp
                                    } else {
                                        Icons.Outlined.VolumeOff
                                    },
                                    contentDescription = stringResource(
                                        if (uiState.isSoundEnabled) R.string.level_sound_on else R.string.level_sound_off
                                    ),
                                    tint = if (uiState.isSoundEnabled) PrecisionBlue else TextNeutralGray
                                )
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (uiState.sensorSource == LevelSensorSource.UNAVAILABLE) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MinimalUnavailableView(
                            icon = Icons.Outlined.SensorsOff,
                            title = stringResource(R.string.level_unavailable_title),
                            description = stringResource(R.string.level_unavailable_desc),
                            modifier = Modifier.testTag("level_unavailable_panel")
                        )
                    }
                } else {
                    val (formattedValue, unitSymbol) = formatSlopeValue(uiState)

                    AdaptiveInstrumentContainer(
                        portraitMaxWidth = 560.dp,
                        portraitContent = { _, _ ->
                            SpiritLevelPortraitContent(
                                uiState = uiState,
                                formattedValue = formattedValue,
                                unitSymbol = unitSymbol,
                                isRelativeZeroLock = isRelativeZeroLock,
                                activeLockColor = activeLockColor,
                                activeLockContainer = activeLockContainer,
                                heroReadoutColor = heroReadoutColor,
                                onToggleHold = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleHold()
                                },
                                onToggleZero = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleZeroCalibration()
                                },
                                onCycleUnit = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.cycleUnit()
                                }
                            )
                        },
                        landscapeContent = { _, _ ->
                            SpiritLevelLandscapeContent(
                                uiState = uiState,
                                formattedValue = formattedValue,
                                unitSymbol = unitSymbol,
                                isRelativeZeroLock = isRelativeZeroLock,
                                activeLockColor = activeLockColor,
                                activeLockContainer = activeLockContainer,
                                heroReadoutColor = heroReadoutColor,
                                onToggleHold = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleHold()
                                },
                                onToggleZero = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleZeroCalibration()
                                },
                                onCycleUnit = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.cycleUnit()
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SpiritLevelPortraitContent(
    uiState: SpiritLevelUiState,
    formattedValue: String,
    unitSymbol: String,
    isRelativeZeroLock: Boolean,
    activeLockColor: Color,
    activeLockContainer: Color,
    heroReadoutColor: Color,
    onToggleHold: () -> Unit,
    onToggleZero: () -> Unit,
    onCycleUnit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LevelStatusBadge(
            uiState = uiState,
            activeLockColor = activeLockColor,
            activeLockContainer = activeLockContainer
        )

        AnimatedVisibility(
            visible = uiState.isSoundEnabled,
            enter = fadeIn(tween(180)) + expandVertically(tween(180)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(140))
        ) {
            MilwaukeeAudioStatusPill(
                audioCue = uiState.audioCue,
                isHeld = uiState.isHeld,
                lockColor = activeLockColor,
                lockContainerColor = activeLockContainer,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .testTag("level_audio_status_pill")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.testTag("level_hero_readout")
        ) {
            Text(
                text = formattedValue,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 58.sp,
                    lineHeight = 64.sp
                ),
                color = heroReadoutColor
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = unitSymbol,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                ),
                color = if (uiState.isPrecisionLocked) activeLockColor else TextNeutralGray,
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }

        Crossfade(
            targetState = uiState.displayMode,
            animationSpec = tween(durationMillis = 220),
            label = "levelModeCrossfadePortrait",
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { mode ->
            when (mode) {
                LevelDisplayMode.FLAT_BULLSEYE -> {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        val dialDiameter = minOf(maxWidth, maxHeight) * 0.88f
                        BullseyeLevelCanvas(
                            tiltXDeg = uiState.flatTiltXDeg,
                            tiltYDeg = uiState.flatTiltYDeg,
                            isLocked = uiState.isPrecisionLocked,
                            dialSize = dialDiameter,
                            lockColor = activeLockColor,
                            modifier = Modifier.testTag("level_bullseye_canvas")
                        )
                    }
                }
                LevelDisplayMode.LINEAR_VIAL -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        MilwaukeeWideVialStage(
                            signedErrorDeg = uiState.linearSignedErrorDeg,
                            isLocked = uiState.isPrecisionLocked,
                            isNearVertical90 = uiState.isNearVertical90,
                            lockColor = activeLockColor,
                            isRelativeZeroLock = isRelativeZeroLock,
                            compact = false,
                            modifier = Modifier.testTag("level_linear_vial_canvas")
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LevelTelemetryCard(uiState = uiState, compact = false)

        Spacer(modifier = Modifier.height(12.dp))

        LevelActionRow(
            uiState = uiState,
            compact = false,
            onToggleHold = onToggleHold,
            onToggleZero = onToggleZero,
            onCycleUnit = onCycleUnit
        )

        Spacer(modifier = Modifier.height(2.dp))

        LevelFooterCaption(uiState = uiState)
    }
}

/**
 * Dedicated Zero-Clipping Landscape Layout for horizontal phone placement:
 * - LINEAR_VIAL mode: Top compact readout + status bar, center full-width unclipped vial tube,
 *   bottom unified telemetry & HOLD/ZERO/UNIT strip.
 * - FLAT_BULLSEYE mode: Left maximized circular bullseye dial + Right readout, X/Y metrics & controls.
 */
@Composable
private fun SpiritLevelLandscapeContent(
    uiState: SpiritLevelUiState,
    formattedValue: String,
    unitSymbol: String,
    isRelativeZeroLock: Boolean,
    activeLockColor: Color,
    activeLockContainer: Color,
    heroReadoutColor: Color,
    onToggleHold: () -> Unit,
    onToggleZero: () -> Unit,
    onCycleUnit: () -> Unit
) {
    Crossfade(
        targetState = uiState.displayMode,
        animationSpec = tween(durationMillis = 220),
        label = "levelModeCrossfadeLandscape",
        modifier = Modifier.fillMaxSize()
    ) { mode ->
        when (mode) {
            LevelDisplayMode.LINEAR_VIAL -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Row 1: Left status + audio cue | Center big tabular angle | Right compact X/Y readout
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            LevelStatusBadge(
                                uiState = uiState,
                                activeLockColor = activeLockColor,
                                activeLockContainer = activeLockContainer,
                                compact = true
                            )
                            if (uiState.isSoundEnabled) {
                                MilwaukeeAudioStatusPill(
                                    audioCue = uiState.audioCue,
                                    isHeld = uiState.isHeld,
                                    lockColor = activeLockColor,
                                    lockContainerColor = activeLockContainer,
                                    modifier = Modifier.testTag("level_audio_status_pill")
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .testTag("level_hero_readout")
                        ) {
                            Text(
                                text = formattedValue,
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontSize = 40.sp,
                                    lineHeight = 44.sp
                                ),
                                color = heroReadoutColor
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = unitSymbol,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                ),
                                color = if (uiState.isPrecisionLocked) activeLockColor else TextNeutralGray,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val axisLockAccent = if (uiState.isZeroCalibrated) PrecisionBlue else PrecisionGreen
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "X ${formatSignedAxisAngle(uiState.flatTiltXDeg)}  ·  Y ${formatSignedAxisAngle(uiState.flatTiltYDeg)}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (abs(uiState.flatTiltXDeg) <= 0.2f) axisLockAccent else TextPureWhite,
                                    maxLines = 1
                                )
                                Text(
                                    text = if (uiState.isZeroCalibrated) "相对零点基准" else "绝对重力基准",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.isZeroCalibrated) PrecisionBlue else TextMutedGray,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Row 2: Unclipped Wide Digital Spirit Tube centered in available height
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        MilwaukeeWideVialStage(
                            signedErrorDeg = uiState.linearSignedErrorDeg,
                            isLocked = uiState.isPrecisionLocked,
                            isNearVertical90 = uiState.isNearVertical90,
                            lockColor = activeLockColor,
                            isRelativeZeroLock = isRelativeZeroLock,
                            compact = true,
                            modifier = Modifier.testTag("level_linear_vial_canvas")
                        )
                    }

                    // Row 3: Compact Bottom Action Strip (HOLD / ZERO / UNIT)
                    LevelActionRow(
                        uiState = uiState,
                        compact = true,
                        onToggleHold = onToggleHold,
                        onToggleZero = onToggleZero,
                        onCycleUnit = onCycleUnit
                    )
                }
            }

            LevelDisplayMode.FLAT_BULLSEYE -> {
                LandscapeTwoPane(
                    leftWeight = 0.92f,
                    rightWeight = 1.08f,
                    spacing = 14.dp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    leftPane = {
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            val dialDiameter = minOf(maxWidth, maxHeight) * 0.94f
                            BullseyeLevelCanvas(
                                tiltXDeg = uiState.flatTiltXDeg,
                                tiltYDeg = uiState.flatTiltYDeg,
                                isLocked = uiState.isPrecisionLocked,
                                dialSize = dialDiameter,
                                lockColor = activeLockColor,
                                modifier = Modifier.testTag("level_bullseye_canvas")
                            )
                        }
                    },
                    rightPane = {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceEvenly,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LevelStatusBadge(
                                    uiState = uiState,
                                    activeLockColor = activeLockColor,
                                    activeLockContainer = activeLockContainer,
                                    compact = true
                                )
                                if (uiState.isSoundEnabled) {
                                    MilwaukeeAudioStatusPill(
                                        audioCue = uiState.audioCue,
                                        isHeld = uiState.isHeld,
                                        lockColor = activeLockColor,
                                        lockContainerColor = activeLockContainer,
                                        modifier = Modifier.testTag("level_audio_status_pill")
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.testTag("level_hero_readout")
                            ) {
                                Text(
                                    text = formattedValue,
                                    style = MaterialTheme.typography.displayMedium.copy(
                                        fontSize = 46.sp,
                                        lineHeight = 50.sp
                                    ),
                                    color = heroReadoutColor
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = unitSymbol,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                    ),
                                    color = if (uiState.isPrecisionLocked) activeLockColor else TextNeutralGray,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                            }

                            LevelTelemetryCard(uiState = uiState, compact = true)

                            LevelActionRow(
                                uiState = uiState,
                                compact = true,
                                onToggleHold = onToggleHold,
                                onToggleZero = onToggleZero,
                                onCycleUnit = onCycleUnit
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun LevelStatusBadge(
    uiState: SpiritLevelUiState,
    activeLockColor: Color,
    activeLockContainer: Color,
    compact: Boolean = false
) {
    val badgeText = when {
        uiState.isHeld -> "HOLD 已锁定"
        uiState.isPrecisionLocked -> when (uiState.lockTarget) {
            LevelLockTarget.VERTICAL_90 -> stringResource(R.string.level_locked_vertical)
            LevelLockTarget.RELATIVE_ZERO -> stringResource(R.string.level_locked_relative)
            else -> stringResource(R.string.level_locked_horizontal)
        }
        uiState.displayMode == LevelDisplayMode.FLAT_BULLSEYE ->
            stringResource(R.string.level_mode_bullseye)
        else -> stringResource(R.string.level_mode_vial)
    }
    val badgeBg = when {
        uiState.isPrecisionLocked -> activeLockContainer
        uiState.isHeld -> PrecisionBlue.copy(alpha = 0.16f)
        else -> SurfaceCard
    }
    val badgeFg = when {
        uiState.isPrecisionLocked -> activeLockColor
        uiState.isHeld -> PrecisionBlue
        else -> TextNeutralGray
    }
    val badgeBorder = when {
        uiState.isPrecisionLocked -> activeLockColor.copy(alpha = 0.50f)
        uiState.isHeld -> PrecisionBlue.copy(alpha = 0.45f)
        else -> SurfaceBorder
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(badgeBg)
            .border(0.8.dp, badgeBorder, RoundedCornerShape(50))
            .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 4.dp else 6.dp)
            .testTag("level_status_badge")
    ) {
        Text(
            text = if (uiState.isZeroCalibrated && !uiState.isHeld) {
                "$badgeText · ZERO"
            } else {
                badgeText
            },
            style = (if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge)
                .copy(fontWeight = FontWeight.Medium),
            color = badgeFg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LevelTelemetryCard(
    uiState: SpiritLevelUiState,
    compact: Boolean
) {
    FlatInstrumentCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = SurfaceCard,
        contentPadding = if (compact) 10.dp else 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            val axisLockAccent = if (uiState.isZeroCalibrated) PrecisionBlue else PrecisionGreen
            LevelAxisMetricCell(
                label = "X 轴倾角",
                value = formatSignedAxisAngle(uiState.flatTiltXDeg),
                valueColor = if (abs(uiState.flatTiltXDeg) <= 0.2f) axisLockAccent else TextPureWhite,
                modifier = Modifier.weight(1f)
            )
            Box(modifier = Modifier.width(1.dp).height(24.dp).background(SurfaceDivider))
            LevelAxisMetricCell(
                label = "Y 轴倾角",
                value = formatSignedAxisAngle(uiState.flatTiltYDeg),
                valueColor = if (abs(uiState.flatTiltYDeg) <= 0.2f) axisLockAccent else TextPureWhite,
                modifier = Modifier.weight(1f)
            )
            Box(modifier = Modifier.width(1.dp).height(24.dp).background(SurfaceDivider))
            LevelAxisMetricCell(
                label = "基准模式",
                value = if (uiState.isZeroCalibrated) "相对零点" else "绝对重力",
                valueColor = if (uiState.isZeroCalibrated) PrecisionBlue else TextNeutralGray,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun LevelActionRow(
    uiState: SpiritLevelUiState,
    compact: Boolean,
    onToggleHold: () -> Unit,
    onToggleZero: () -> Unit,
    onCycleUnit: () -> Unit
) {
    val btnHeight = if (compact) 48.dp else 50.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (compact) 2.dp else 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onToggleHold,
            modifier = Modifier
                .weight(1f)
                .height(btnHeight)
                .testTag("level_hold_button"),
            shape = RoundedCornerShape(14.dp),
            border = if (uiState.isHeld) null else BorderStroke(0.8.dp, SurfaceBorderHighlight),
            contentPadding = PaddingValues(horizontal = 8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (uiState.isHeld) PrecisionBlue else SurfaceControl,
                contentColor = if (uiState.isHeld) OnPrecisionBlue else TextPureWhite
            )
        ) {
            Icon(
                imageVector = if (uiState.isHeld) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = stringResource(R.string.level_action_hold),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }

        Button(
            onClick = onToggleZero,
            modifier = Modifier
                .weight(1f)
                .height(btnHeight)
                .testTag("level_zero_button"),
            shape = RoundedCornerShape(14.dp),
            border = if (uiState.isZeroCalibrated) null else BorderStroke(0.8.dp, SurfaceBorderHighlight),
            contentPadding = PaddingValues(horizontal = 8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (uiState.isZeroCalibrated) PrecisionBlue else SurfaceControl,
                contentColor = if (uiState.isZeroCalibrated) OnPrecisionBlue else TextPureWhite
            )
        ) {
            Icon(
                imageVector = Icons.Outlined.ExposureZero,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (uiState.isZeroCalibrated) "清除 ZERO" else stringResource(R.string.level_action_zero),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }

        Button(
            onClick = onCycleUnit,
            modifier = Modifier
                .weight(1f)
                .height(btnHeight)
                .testTag("level_unit_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(0.8.dp, SurfaceBorderHighlight),
            contentPadding = PaddingValues(horizontal = 8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = SurfaceControl,
                contentColor = TextPureWhite
            )
        ) {
            Icon(
                imageVector = Icons.Outlined.Straighten,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = uiState.slopeUnit.shortLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LevelFooterCaption(uiState: SpiritLevelUiState) {
    val sensorCaption = when (uiState.sensorSource) {
        LevelSensorSource.ROTATION_VECTOR -> "旋转矢量融合 · ±0.2° 精密锁定"
        LevelSensorSource.GRAVITY -> "重力传感器滤波 · ±0.2° 精密锁定"
        LevelSensorSource.ACCELEROMETER_FALLBACK -> "加速度计低通滤波 · ±0.2° 精密锁定"
        LevelSensorSource.UNAVAILABLE -> ""
    }
    Text(
        text = if (uiState.isSoundEnabled && sensorCaption.isNotEmpty()) {
            "$sensorCaption · 米沃奇双音引导"
        } else {
            sensorCaption
        },
        style = MaterialTheme.typography.bodySmall,
        color = TextMutedGray,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun LevelAxisMetricCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextNeutralGray,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MilwaukeeAudioStatusPill(
    audioCue: LevelAudioCue,
    isHeld: Boolean,
    lockColor: Color,
    lockContainerColor: Color,
    modifier: Modifier = Modifier
) {
    val latestCadenceMs by rememberUpdatedState(audioCue.cadenceMs)
    var pulseLit by remember { mutableStateOf(false) }

    val isApproaching = !isHeld && (
        audioCue.zone == LevelAudioZone.APPROACH_LOW_PITCH ||
            audioCue.zone == LevelAudioZone.APPROACH_HIGH_PITCH ||
            audioCue.zone == LevelAudioZone.APPROACH_RADIAL
        )

    LaunchedEffect(audioCue.zone, isHeld) {
        if (isHeld) {
            pulseLit = false
            return@LaunchedEffect
        }
        if (audioCue.zone == LevelAudioZone.ON_TARGET_DOUBLE_BEEP) {
            val chimeActiveMs = (
                MilwaukeeLevelAudioEngine.CHIME_NOTE1_MS +
                    MilwaukeeLevelAudioEngine.CHIME_GAP_MS +
                    MilwaukeeLevelAudioEngine.CHIME_NOTE2_MS
                ).toLong()
            val quietHoldMs = (MilwaukeeLevelAudioEngine.LOCK_REPEAT_INTERVAL_MS.toLong() - chimeActiveMs)
                .coerceAtLeast(200L)
            while (true) {
                pulseLit = true
                delay(MilwaukeeLevelAudioEngine.CHIME_NOTE1_MS.toLong())
                pulseLit = false
                delay(MilwaukeeLevelAudioEngine.CHIME_GAP_MS.toLong())
                pulseLit = true
                delay(MilwaukeeLevelAudioEngine.CHIME_NOTE2_MS.toLong())
                pulseLit = false
                delay(quietHoldMs)
            }
        }
        if (!isApproaching) {
            pulseLit = false
            return@LaunchedEffect
        }
        while (true) {
            pulseLit = true
            delay(50L)
            pulseLit = false
            val restMs = (latestCadenceMs.toLong() - 50L).coerceIn(25L, 580L)
            delay(restMs)
        }
    }

    val accentColor by animateColorAsState(
        targetValue = when {
            isHeld -> TextNeutralGray
            audioCue.zone == LevelAudioZone.ON_TARGET_DOUBLE_BEEP -> lockColor
            audioCue.zone == LevelAudioZone.APPROACH_HIGH_PITCH -> CategoryMechanicsAccent
            audioCue.zone == LevelAudioZone.APPROACH_LOW_PITCH ||
                audioCue.zone == LevelAudioZone.APPROACH_RADIAL -> PrecisionBlue
            else -> TextNeutralGray
        },
        animationSpec = tween(durationMillis = 140),
        label = "audioPillAccent"
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            isHeld -> SurfaceCard
            audioCue.zone == LevelAudioZone.ON_TARGET_DOUBLE_BEEP -> lockContainerColor
            audioCue.zone == LevelAudioZone.APPROACH_HIGH_PITCH -> CategoryMechanicsAccent.copy(alpha = 0.14f)
            audioCue.zone == LevelAudioZone.APPROACH_LOW_PITCH ||
                audioCue.zone == LevelAudioZone.APPROACH_RADIAL -> PrecisionBlueContainer
            else -> SurfaceCard
        },
        animationSpec = tween(durationMillis = 140),
        label = "audioPillContainer"
    )

    val borderColor = when {
        isHeld || audioCue.zone == LevelAudioZone.SILENT -> SurfaceBorder
        else -> accentColor.copy(alpha = 0.45f)
    }

    val zoneLabel = when {
        isHeld -> stringResource(R.string.level_audio_held)
        audioCue.zone == LevelAudioZone.ON_TARGET_DOUBLE_BEEP -> stringResource(R.string.level_audio_double_beep_lock)
        audioCue.zone == LevelAudioZone.APPROACH_LOW_PITCH -> stringResource(R.string.level_audio_low_pitch)
        audioCue.zone == LevelAudioZone.APPROACH_HIGH_PITCH -> stringResource(R.string.level_audio_high_pitch)
        audioCue.zone == LevelAudioZone.APPROACH_RADIAL -> stringResource(R.string.level_audio_radial)
        else -> stringResource(R.string.level_audio_standby)
    }

    val telemetrySuffix = when {
        isHeld || audioCue.zone == LevelAudioZone.SILENT -> null
        audioCue.zone == LevelAudioZone.ON_TARGET_DOUBLE_BEEP -> "${audioCue.frequencyHz} Hz"
        else -> "${audioCue.frequencyHz} Hz · ${audioCue.cadenceMs} ms"
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .border(0.8.dp, borderColor, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isHeld || audioCue.zone == LevelAudioZone.SILENT -> TextMutedGray.copy(alpha = 0.55f)
                        pulseLit -> accentColor
                        else -> accentColor.copy(alpha = 0.28f)
                    }
                )
        )
        Text(
            text = zoneLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (telemetrySuffix != null) {
            Text(
                text = "· $telemetrySuffix",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                ),
                color = accentColor.copy(alpha = 0.88f),
                maxLines = 1
            )
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
