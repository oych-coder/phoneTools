package com.example.ui.tools.radix

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal fun BarcodeScannerPane(
    isPaused: Boolean,
    feedbackMessage: String?,
    onBarcodeDetected: (rawValue: String, mlKitFormat: Int) -> Unit,
    onFeedbackMessage: (String) -> Unit,
    onClearFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentOnBarcodeDetected by rememberUpdatedState(onBarcodeDetected)
    val currentOnFeedbackMessage by rememberUpdatedState(onFeedbackMessage)
    val noCodeInImageMsg = stringResource(R.string.barcode_scan_no_code_in_image)

    var hasCameraPermission by remember {
        mutableStateOf(context.hasCameraPermission())
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }
    var isAppForeground by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    var isTorchEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    val scanPausedAtomic = remember { AtomicBoolean(isPaused) }
    LaunchedEffect(isPaused) {
        scanPausedAtomic.set(isPaused)
    }

    // Auto-clear transient scanner feedback toast pill
    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            delay(2600L)
            onClearFeedback()
        }
    }

    // Auto-hide tap-to-focus ring after brief display
    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(900L)
            focusTapOffset = null
        }
    }

    // Dedicated offline ML Kit scanner & single-thread image analysis executor
    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(options)
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            try {
                barcodeScanner.close()
            } catch (_: Exception) {
                // Ignore close failures during teardown
            }
            analysisExecutor.shutdownNow()
        }
    }

    // Observe Activity lifecycle to re-check permission after System Settings and unbind on background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    hasCameraPermission = context.hasCameraPermission()
                    isAppForeground = true
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    isAppForeground = false
                    boundCamera?.cameraControl?.enableTorch(false)
                    isTorchEnabled = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRequestedOnce = true
        hasCameraPermission = granted
    }

    // Request camera permission automatically on first entry if not yet granted
    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequestedOnce) {
            permissionRequestedOnce = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Zero-permission Android Photo Picker for offline album image barcode decoding
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            decodeBarcodeFromUri(
                context = context,
                uri = uri,
                scanner = barcodeScanner,
                onSuccess = { rawValue, format ->
                    currentOnBarcodeDetected(rawValue, format)
                },
                onNotFound = {
                    currentOnFeedbackMessage(noCodeInImageMsg)
                }
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(OledBlack)
            .testTag("barcode_scanner_pane")
    ) {
        val isLandscapeScanner = maxWidth > maxHeight && maxWidth >= 560.dp
        if (!hasCameraPermission) {
            CameraPermissionDeniedView(
                onRequestPermission = {
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                },
                onOpenSettings = {
                    context.openAppSettings()
                },
                onPickFromAlbum = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            )
        } else {
            val previewView = remember(context) {
                PreviewView(context).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
            }

            // Strictly bind/unbind CameraX based on foreground state and composable lifetime
            val shouldBindCamera = hasCameraPermission && isAppForeground
            DisposableEffect(shouldBindCamera, previewView, lifecycleOwner) {
                if (!shouldBindCamera) {
                    boundCamera?.cameraControl?.enableTorch(false)
                    isTorchEnabled = false
                    boundCamera = null
                    return@DisposableEffect onDispose {}
                }

                var disposed = false
                var cameraProviderRef: ProcessCameraProvider? = null
                val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                val mainExecutor = ContextCompat.getMainExecutor(context)

                cameraProviderFuture.addListener(
                    {
                        if (disposed) return@addListener
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            cameraProviderRef = cameraProvider
                            cameraProvider.unbindAll()

                            val selector = when {
                                cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                                    CameraSelector.DEFAULT_BACK_CAMERA
                                cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                                    CameraSelector.DEFAULT_FRONT_CAMERA
                                else -> null
                            }

                            if (selector == null) {
                                cameraError = "当前设备未检测到可用摄像头，仍可使用相册识图"
                                return@addListener
                            }

                            val preview = Preview.Builder()
                                .build()
                                .also { it.surfaceProvider = previewView.surfaceProvider }

                            val imageAnalysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                                .also { analysis ->
                                    analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                        processCameraFrame(
                                            imageProxy = imageProxy,
                                            scanner = barcodeScanner,
                                            isPausedAtomic = scanPausedAtomic,
                                            onDetected = { rawValue, format ->
                                                mainExecutor.execute {
                                                    if (!disposed) {
                                                        currentOnBarcodeDetected(rawValue, format)
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }

                            val camera = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                selector,
                                preview,
                                imageAnalysis
                            )
                            boundCamera = camera
                            hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                            zoomRatio = camera.cameraInfo.zoomState.value?.zoomRatio ?: 1f
                            cameraError = null
                        } catch (_: Exception) {
                            cameraError = "无法启动摄像头预览，请稍后重试或使用相册识图"
                        }
                    },
                    mainExecutor
                )

                onDispose {
                    disposed = true
                    try {
                        boundCamera?.cameraControl?.enableTorch(false)
                    } catch (_: Exception) {
                        // Ignore torch errors on teardown
                    }
                    isTorchEnabled = false
                    boundCamera = null
                    try {
                        cameraProviderRef?.unbindAll()
                    } catch (_: Exception) {
                        // Ignore unbind errors on teardown
                    }
                }
            }

            // Full-bleed CameraX preview with tap-to-focus & pinch-to-zoom
            AndroidView(
                factory = {
                    attachCameraTouchGestures(
                        previewView = previewView,
                        cameraProvider = { boundCamera },
                        onTapFocus = { offset -> focusTapOffset = offset },
                        onZoomChanged = { ratio -> zoomRatio = ratio }
                    )
                    previewView
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("barcode_camera_preview")
            )

            // Subtle vignette + restrained 4-corner Precision Blue reticle + transient tap focus ring
            ScannerViewfinderOverlay(
                focusTapOffset = focusTapOffset,
                modifier = Modifier.fillMaxSize()
            )

            // Top subtle hint & live zoom pill
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 14.dp, start = 20.dp, end = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = OledBlack.copy(alpha = 0.56f),
                    border = BorderStroke(0.5.dp, TextPureWhite.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = cameraError ?: stringResource(R.string.barcode_scan_hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (cameraError != null) TextPureWhite else TextPureWhite.copy(alpha = 0.88f),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        textAlign = TextAlign.Center
                    )
                }

                AnimatedVisibility(
                    visible = zoomRatio > 1.05f,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PrecisionBlueContainer.copy(alpha = 0.88f),
                        border = BorderStroke(0.5.dp, PrecisionBlue.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f×", zoomRatio),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                            ),
                            color = PrecisionBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Floating translucent action bar (Bottom in Portrait, Right side rail in Landscape)
            if (isLandscapeScanner) {
                if (feedbackMessage != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 12.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceCard.copy(alpha = 0.94f),
                        border = BorderStroke(0.5.dp, SurfaceDivider)
                    ) {
                        Text(
                            text = feedbackMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPureWhite,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                        .padding(end = 14.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = OledBlack.copy(alpha = 0.72f),
                    border = BorderStroke(0.5.dp, TextPureWhite.copy(alpha = 0.16f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ScannerFloatingActionButton(
                            icon = Icons.Outlined.PhotoLibrary,
                            label = stringResource(R.string.barcode_scan_album),
                            isActive = false,
                            enabled = true,
                            testTag = "barcode_scan_album_button",
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(0.5.dp)
                                .background(TextPureWhite.copy(alpha = 0.16f))
                        )
                        ScannerFloatingActionButton(
                            icon = if (isTorchEnabled) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                            label = stringResource(R.string.barcode_scan_torch),
                            isActive = isTorchEnabled,
                            enabled = hasFlashUnit && boundCamera != null,
                            testTag = "barcode_scan_torch_button",
                            onClick = {
                                val camera = boundCamera ?: return@ScannerFloatingActionButton
                                if (camera.cameraInfo.hasFlashUnit()) {
                                    val next = !isTorchEnabled
                                    camera.cameraControl.enableTorch(next)
                                    isTorchEnabled = next
                                }
                            }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AnimatedVisibility(
                        visible = feedbackMessage != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        if (feedbackMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SurfaceCard.copy(alpha = 0.94f),
                                border = BorderStroke(0.5.dp, SurfaceDivider)
                            ) {
                                Text(
                                    text = feedbackMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPureWhite,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = OledBlack.copy(alpha = 0.68f),
                        border = BorderStroke(0.5.dp, TextPureWhite.copy(alpha = 0.16f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ScannerFloatingActionButton(
                                icon = Icons.Outlined.PhotoLibrary,
                                label = stringResource(R.string.barcode_scan_album),
                                isActive = false,
                                enabled = true,
                                testTag = "barcode_scan_album_button",
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )

                            Box(
                                modifier = Modifier
                                    .width(0.5.dp)
                                    .height(26.dp)
                                    .background(TextPureWhite.copy(alpha = 0.16f))
                            )

                            ScannerFloatingActionButton(
                                icon = if (isTorchEnabled) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                                label = stringResource(R.string.barcode_scan_torch),
                                isActive = isTorchEnabled,
                                enabled = hasFlashUnit && boundCamera != null,
                                testTag = "barcode_scan_torch_button",
                                onClick = {
                                    val camera = boundCamera ?: return@ScannerFloatingActionButton
                                    if (camera.cameraInfo.hasFlashUnit()) {
                                        val next = !isTorchEnabled
                                        camera.cameraControl.enableTorch(next)
                                        isTorchEnabled = next
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerFloatingActionButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val contentColor = when {
        !enabled -> TextMutedGray
        isActive -> PrecisionBlue
        else -> TextPureWhite
    }
    Row(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (isActive) PrecisionBlueContainer.copy(alpha = 0.72f) else Color.Transparent)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = PrecisionBlue.copy(alpha = 0.28f)),
                onClick = onClick
            )
            .padding(horizontal = 18.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = contentColor
        )
    }
}

@Composable
private fun ScannerViewfinderOverlay(
    focusTapOffset: Offset?,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
        val isLandscape = size.width > size.height
        val reticleSize = (minOf(size.width, size.height) * if (isLandscape) 0.60f else 0.66f)
            .coerceIn(if (isLandscape) 140.dp.toPx() else 210.dp.toPx(), 280.dp.toPx())
        val left = (size.width - reticleSize) / 2f
        val top = (size.height - reticleSize) / 2f - if (isLandscape) 0f else 20.dp.toPx()
        val rect = Rect(left, top, left + reticleSize, top + reticleSize)
        val cornerRadius = 18.dp.toPx()

        // Subtle low-distraction vignette with clean punched-out reticle window
        drawRect(color = OledBlack.copy(alpha = 0.42f))
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(rect.left, rect.top),
            size = Size(rect.width, rect.height),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            blendMode = BlendMode.Clear
        )

        // Subtle hairline perimeter inside the window
        drawRoundRect(
            color = TextPureWhite.copy(alpha = 0.14f),
            topLeft = Offset(rect.left, rect.top),
            size = Size(rect.width, rect.height),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            style = Stroke(width = 0.75.dp.toPx())
        )

        // Restrained 4-corner Precision Blue L-brackets
        val bracketLength = 26.dp.toPx()
        val strokeWidth = 3.dp.toPx()
        val strokeStyle = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        // Top-Left corner
        val tl = Path().apply {
            moveTo(rect.left, rect.top + bracketLength)
            lineTo(rect.left, rect.top + cornerRadius)
            quadraticTo(rect.left, rect.top, rect.left + cornerRadius, rect.top)
            lineTo(rect.left + bracketLength, rect.top)
        }
        drawPath(tl, color = PrecisionBlue, style = strokeStyle)

        // Top-Right corner
        val tr = Path().apply {
            moveTo(rect.right - bracketLength, rect.top)
            lineTo(rect.right - cornerRadius, rect.top)
            quadraticTo(rect.right, rect.top, rect.right, rect.top + cornerRadius)
            lineTo(rect.right, rect.top + bracketLength)
        }
        drawPath(tr, color = PrecisionBlue, style = strokeStyle)

        // Bottom-Left corner
        val bl = Path().apply {
            moveTo(rect.left, rect.bottom - bracketLength)
            lineTo(rect.left, rect.bottom - cornerRadius)
            quadraticTo(rect.left, rect.bottom, rect.left + cornerRadius, rect.bottom)
            lineTo(rect.left + bracketLength, rect.bottom)
        }
        drawPath(bl, color = PrecisionBlue, style = strokeStyle)

        // Bottom-Right corner
        val br = Path().apply {
            moveTo(rect.right - bracketLength, rect.bottom)
            lineTo(rect.right - cornerRadius, rect.bottom)
            quadraticTo(rect.right, rect.bottom, rect.right, rect.bottom - cornerRadius)
            lineTo(rect.right, rect.bottom - bracketLength)
        }
        drawPath(br, color = PrecisionBlue, style = strokeStyle)

        // Minimalist center cross-dot
        val center = Offset(rect.center.x, rect.center.y)
        drawCircle(
            color = PrecisionBlue.copy(alpha = 0.45f),
            radius = 2.5.dp.toPx(),
            center = center
        )

        // Transient tap-to-focus Precision Blue ring
        if (focusTapOffset != null) {
            drawCircle(
                color = PrecisionBlue,
                radius = 26.dp.toPx(),
                center = focusTapOffset,
                style = Stroke(width = 1.75.dp.toPx())
            )
            drawCircle(
                color = PrecisionBlue.copy(alpha = 0.18f),
                radius = 26.dp.toPx(),
                center = focusTapOffset
            )
        }
    }
}

@Composable
private fun CameraPermissionDeniedView(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickFromAlbum: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .testTag("barcode_camera_permission_card"),
            shape = RoundedCornerShape(24.dp),
            color = SurfaceCard,
            border = BorderStroke(0.5.dp, SurfaceDivider.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(PrecisionBlueContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = stringResource(R.string.barcode_camera_permission_title),
                        tint = PrecisionBlue,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.barcode_camera_permission_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPureWhite,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.barcode_camera_permission_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextNeutralGray,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp
                )

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("barcode_camera_grant_button"),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrecisionBlue,
                        contentColor = OnPrecisionBlue
                    )
                ) {
                    Text(
                        text = stringResource(R.string.barcode_camera_grant),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("barcode_camera_settings_button"),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, SurfaceDivider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPureWhite)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.barcode_camera_open_settings),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = onPickFromAlbum,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("barcode_permission_album_button"),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, SurfaceDivider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPureWhite)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.barcode_scan_album),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalGetImage::class)
private fun processCameraFrame(
    imageProxy: ImageProxy,
    scanner: BarcodeScanner,
    isPausedAtomic: AtomicBoolean,
    onDetected: (rawValue: String, mlKitFormat: Int) -> Unit
) {
    if (isPausedAtomic.get()) {
        imageProxy.close()
        return
    }
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }
    val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
    scanner.process(inputImage)
        .addOnSuccessListener { barcodes ->
            val firstValid = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
            if (firstValid != null && isPausedAtomic.compareAndSet(false, true)) {
                val raw = firstValid.rawValue.orEmpty()
                if (raw.isNotBlank()) {
                    onDetected(raw, firstValid.format)
                } else {
                    isPausedAtomic.set(false)
                }
            }
        }
        .addOnCompleteListener {
            imageProxy.close()
        }
}

private fun decodeBarcodeFromUri(
    context: Context,
    uri: Uri,
    scanner: BarcodeScanner,
    onSuccess: (rawValue: String, mlKitFormat: Int) -> Unit,
    onNotFound: () -> Unit
) {
    try {
        val inputImage = InputImage.fromFilePath(context, uri)
        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                val firstValid = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                if (firstValid != null) {
                    onSuccess(firstValid.rawValue.orEmpty(), firstValid.format)
                } else {
                    onNotFound()
                }
            }
            .addOnFailureListener {
                onNotFound()
            }
    } catch (_: Exception) {
        onNotFound()
    }
}

@SuppressLint("ClickableViewAccessibility")
private fun attachCameraTouchGestures(
    previewView: PreviewView,
    cameraProvider: () -> Camera?,
    onTapFocus: (Offset) -> Unit,
    onZoomChanged: (Float) -> Unit
) {
    val scaleGestureDetector = ScaleGestureDetector(
        previewView.context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val camera = cameraProvider() ?: return false
                val zoomState = camera.cameraInfo.zoomState.value ?: return false
                val nextZoom = (zoomState.zoomRatio * detector.scaleFactor)
                    .coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
                camera.cameraControl.setZoomRatio(nextZoom)
                onZoomChanged(nextZoom)
                return true
            }
        }
    )

    val tapGestureDetector = GestureDetector(
        previewView.context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                val camera = cameraProvider() ?: return false
                val point = previewView.meteringPointFactory.createPoint(e.x, e.y)
                val action = FocusMeteringAction.Builder(
                    point,
                    FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                )
                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                    .build()
                camera.cameraControl.startFocusAndMetering(action)
                onTapFocus(Offset(e.x, e.y))
                return true
            }
        }
    )

    previewView.setOnTouchListener { _, event ->
        scaleGestureDetector.onTouchEvent(event)
        if (!scaleGestureDetector.isInProgress) {
            tapGestureDetector.onTouchEvent(event)
        }
        true
    }
}

private fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null)
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    startActivity(intent)
}
