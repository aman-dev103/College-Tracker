package com.collegemanager.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.collegemanager.app.ui.components.rememberSystemAnimationsEnabled
import com.collegemanager.app.ui.theme.CyberBorderBrush
import com.collegemanager.app.ui.theme.LocalCyber
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * Full-screen portrait QR scanner: CameraX preview + ML Kit barcode analysis,
 * theme-matched glowing viewfinder, torch / zoom / gallery controls.
 *
 * [onQrDetected] is invoked on the main thread with each decoded QR payload;
 * return true to lock the scanner (valid code found — caller takes over),
 * false to keep scanning (caller shows its own invalid feedback is handled
 * internally via the "not valid" pill + cooldown).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun QrScannerScreen(
    onQrDetected: (String) -> Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val cyber = LocalCyber.current
    val animationsOn = rememberSystemAnimationsEnabled()

    // ---- Runtime camera permission ----
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> permissionGranted = granted }
    LaunchedEffect(Unit) {
        if (!permissionGranted) permLauncher.launch(Manifest.permission.CAMERA)
    }

    // ---- Scanner state ----
    var locked by remember { mutableStateOf(false) }        // valid QR → pause analysis
    var scanSuccess by remember { mutableStateOf(false) }   // green bracket flash
    var invalidVisible by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var maxZoomRatio by remember { mutableFloatStateOf(1f) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    val cooldownUntil = remember { longArrayOf(0L) }
    val analyzing = remember { AtomicBoolean(false) }

    val barcodeScanner = remember {
        BarcodeScanning.getClient(
            com.google.mlkit.vision.barcode.BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build()
        )
    }

    val currentOnQr by androidx.compose.runtime.rememberUpdatedState(onQrDetected)
    fun handleDecoded(text: String?) {
        if (text.isNullOrBlank() || locked) return
        val accepted = currentOnQr(text)
        if (accepted) {
            locked = true
            scanSuccess = true
            haptics.performHapticFeedback(
                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
            )
        } else {
            invalidVisible = true
            cooldownUntil[0] = System.currentTimeMillis() + 1500L
        }
    }

    // Hide the invalid pill after its cooldown window.
    LaunchedEffect(invalidVisible) {
        if (invalidVisible) {
            kotlinx.coroutines.delay(1500)
            invalidVisible = false
        }
    }

    // ---- CameraX bind (re-runs when the preview view or permission arrives) ----
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var boundProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    LaunchedEffect(previewView, permissionGranted, lifecycleOwner) {
        val view = previewView
        if (!permissionGranted || view == null) return@LaunchedEffect
        val provider = kotlinx.coroutines.suspendCancellableCoroutine<ProcessCameraProvider> { cont ->
            val f = ProcessCameraProvider.getInstance(context)
            f.addListener(
                { cont.resumeWith(runCatching { f.get() }) },
                ContextCompat.getMainExecutor(context)
            )
        }
        boundProvider = provider

        val preview = Preview.Builder().build()
        preview.setSurfaceProvider(view.surfaceProvider)

        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(ContextCompat.getMainExecutor(context)) { proxy ->
            val now = System.currentTimeMillis()
            val mediaImage = proxy.image
            if (locked || now < cooldownUntil[0] || analyzing.get() || mediaImage == null) {
                proxy.close()
                return@setAnalyzer
            }
            analyzing.set(true)
            val input = InputImage.fromMediaImage(
                mediaImage, proxy.imageInfo.rotationDegrees
            )
            barcodeScanner.process(input)
                .addOnSuccessListener { codes ->
                    codes.firstOrNull()?.rawValue?.let { handleDecoded(it) }
                }
                .addOnFailureListener { }
                .addOnCompleteListener {
                    analyzing.set(false)
                    proxy.close()
                }
        }

        runCatching {
            provider.unbindAll()
            camera = provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis
            )
            hasFlash = camera?.cameraInfo?.hasFlashUnit() == true
            maxZoomRatio = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { boundProvider?.unbindAll() }
            runCatching { barcodeScanner.close() }
        }
    }

    // ---- Gallery import through the same ML Kit decoder ----
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val input = InputImage.fromFilePath(context, uri)
                barcodeScanner.process(input)
                    .addOnSuccessListener { codes ->
                        codes.firstOrNull()?.rawValue?.let { handleDecoded(it) }
                    }
            }
        }
    }

    // ---- Scan beam animation (static when system animations are off) ----
    val beamFraction by if (animationsOn) {
        rememberInfiniteTransition(label = "scanBeam").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1800),
                repeatMode = RepeatMode.Reverse
            ),
            label = "beamFrac"
        )
    } else {
        remember { mutableFloatStateOf(0.5f) }
    }

    val accent = when {
        scanSuccess -> Color(0xFF4ADE80)
        cyber -> Color(0xFF00E5FF)
        else -> MaterialTheme.colorScheme.primary
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val cutSize = minOf(maxWidth * 0.78f, 300.dp)
        val cutTop = maxHeight * 0.30f

        if (permissionGranted) {
            // Live camera preview.
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).also { pv ->
                        pv.scaleType = PreviewView.ScaleType.FILL_CENTER
                        previewView = pv
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(camera) {
                        detectTransformGestures { _, _, zoom, _ ->
                            val cam = camera ?: return@detectTransformGestures
                            val max = cam.cameraInfo.zoomState.value?.maxZoomRatio
                                ?: maxZoomRatio
                            val newZoom = (zoomRatio * zoom).coerceIn(1f, max)
                            zoomRatio = newZoom
                            cam.cameraControl.setZoomRatio(newZoom)
                        }
                    }
            )

            // Scrim + rounded cutout + brackets + scan beam (single GPU canvas).
            Canvas(Modifier.fillMaxSize()) {
                val cutPx = cutSize.toPx()
                val topPx = cutTop.toPx()
                val left = (size.width - cutPx) / 2f
                val frame = Rect(left, topPx, left + cutPx, topPx + cutPx)

                // Semi-transparent scrim around the cutout.
                val scrim = Color.Black.copy(alpha = 0.62f)
                drawRect(scrim, topLeft = Offset.Zero, size = Size(size.width, frame.top))
                drawRect(
                    scrim,
                    topLeft = Offset(0f, frame.bottom),
                    size = Size(size.width, size.height - frame.bottom)
                )
                drawRect(
                    scrim,
                    topLeft = Offset(0f, frame.top),
                    size = Size(frame.left, cutPx)
                )
                drawRect(
                    scrim,
                    topLeft = Offset(frame.right, frame.top),
                    size = Size(size.width - frame.right, cutPx)
                )

                // Faint rounded-square frame hint inside the cutout.
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    topLeft = Offset(frame.left, frame.top),
                    size = Size(cutPx, cutPx),
                    cornerRadius = CornerRadius(24.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx())
                )

                // Corner brackets.
                val corner = 30.dp.toPx()
                val arm = 5.dp.toPx()
                val bracketColor: Color? = if (cyber && !scanSuccess) null else accent
                fun bracketPath(x: Float, y: Float, dx: Float, dy: Float): Path {
                    // dx/dy = direction the arms extend from the corner.
                    return Path().apply {
                        moveTo(x + dx * corner, y)
                        lineTo(x, y)
                        lineTo(x, y + dy * corner)
                    }
                }
                val paths = listOf(
                    bracketPath(frame.left, frame.top, 1f, 1f),
                    bracketPath(frame.right, frame.top, -1f, 1f),
                    bracketPath(frame.left, frame.bottom, 1f, -1f),
                    bracketPath(frame.right, frame.bottom, -1f, -1f)
                )
                val stroke = Stroke(width = arm, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                if (cyber && !scanSuccess) {
                    paths.forEach { drawPath(it, brush = CyberBorderBrush, style = stroke) }
                } else {
                    paths.forEach { drawPath(it, color = accent, style = stroke) }
                }

                // Gliding neon scan beam inside the frame.
                if (!locked) {
                    val beamY = frame.top + 12.dp.toPx() +
                        beamFraction * (cutPx - 24.dp.toPx())
                    val beamH = 3.dp.toPx()
                    val beamW = cutPx - 20.dp.toPx()
                    val beamLeft = frame.left + 10.dp.toPx()
                    drawRoundRect(
                        color = accent.copy(alpha = 0.22f),
                        topLeft = Offset(beamLeft, beamY - beamH * 2),
                        size = Size(beamW, beamH * 4),
                        cornerRadius = CornerRadius(beamH * 2),
                        alpha = 1f
                    )
                    drawRoundRect(
                        color = accent.copy(alpha = 0.9f),
                        topLeft = Offset(beamLeft, beamY),
                        size = Size(beamW, beamH),
                        cornerRadius = CornerRadius(beamH / 2)
                    )
                }
            }
        } else {
            // Permission-denied fallback.
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Rounded.QrCodeScanner,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "Camera access needed",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "College Tracker needs the camera to scan timetable QR codes. You can also import a QR from your gallery once permission is granted.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Grant Camera Permission", fontWeight = FontWeight.Bold) }
            }
        }

        // ---- Floating top bar ----
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.45f),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, Color.White.copy(alpha = 0.18f)
                )
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Close scanner",
                        tint = Color.White
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.45f),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, Color.White.copy(alpha = 0.18f)
                )
            ) {
                Text(
                    "Scan QR",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            if (cyber) {
                Spacer(Modifier.weight(1f))
                Text(
                    "> QR_LOCK",
                    color = Color(0xFF80F5FF),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
        }

        // ---- Invalid-QR pill ----
        AnimatedVisibility(
            visible = invalidVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 72.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.9f)
            ) {
                Text(
                    "Not a valid College Tracker QR code",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }
        }

        // ---- Bottom control pills ----
        if (permissionGranted) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp, vertical = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScannerPill(
                    icon = Icons.Rounded.PhotoLibrary,
                    label = "Gallery",
                    onClick = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    }
                )
                if (hasFlash) {
                    ScannerPill(
                        icon = if (torchOn) Icons.Rounded.FlashlightOn
                        else Icons.Rounded.FlashlightOff,
                        label = if (torchOn) "Torch On" else "Torch",
                        active = torchOn,
                        onClick = {
                            torchOn = !torchOn
                            camera?.cameraControl?.enableTorch(torchOn)
                        }
                    )
                }
                ScannerPill(
                    icon = Icons.Rounded.ZoomIn,
                    label = if (zoomRatio > 1.5f) "2x" else "1x",
                    active = zoomRatio > 1.5f,
                    onClick = {
                        val cam = camera ?: return@ScannerPill
                        val max = cam.cameraInfo.zoomState.value?.maxZoomRatio
                            ?: maxZoomRatio
                        val target = if (zoomRatio > 1.5f) 1f else min(2f, max)
                        zoomRatio = target
                        cam.cameraControl.setZoomRatio(target)
                    }
                )
            }
        }
    }
}

/** Translucent glass pill button used by the scanner controls. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ScannerPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    active: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptics.performHapticFeedback(
                androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
            )
            onClick()
        },
        shape = RoundedCornerShape(50),
        color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
        else Color.Black.copy(alpha = 0.5f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (active) Color.Transparent else Color.White.copy(alpha = 0.2f)
        )
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (active) MaterialTheme.colorScheme.onPrimary else Color.White,
                modifier = Modifier.size(18.dp)
            )
            Text(
                label,
                color = if (active) MaterialTheme.colorScheme.onPrimary else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
