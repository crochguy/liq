package com.liq.camera

import android.content.ContentValues
import android.provider.MediaStore
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs

val LiqYellow = Color(0xFFE8FF1A)
val LiqInk = Color(0xFF0A0A0A)
val LiqPanel = Color(0xFF1C1C1C)
val LiqOrange = Color(0xFFFF5A36)
val LiqAmber = Color(0xFFFFC21A)
val LiqMono = FontFamily.Monospace

@Composable
fun LiqScreen() {
    val context = LocalContext.current
    val owner = context as LifecycleOwner
    val view = LocalView.current
    val haptics = remember { Haptics(context, view) }
    val scope = rememberCoroutineScope()

    var scanOn by remember { mutableStateOf(true) }
    var labels by remember { mutableStateOf<List<String>>(emptyList()) }
    var luma by remember { mutableFloatStateOf(0.5f) }
    var toast by remember { mutableStateOf<String?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var front by remember { mutableStateOf(false) }
    val scanning by rememberUpdatedState(scanOn)

    val flash = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    val focusX = remember { Animatable(0.5f) }
    val focusY = remember { Animatable(0.5f) }
    val focusScale = remember { Animatable(1f) }

    val previewView = remember {
        PreviewView(context).apply {
            // COMPATIBLE (TextureView) so the rounded-corner clip actually clips the preview
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
            isTapToFocusEnabled = false
            isPinchToZoomEnabled = false
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(owner) {
        val analyzer = SceneAnalyzer(
            onLuma = { luma = it },
            onLabels = { labels = it },
            isScanning = { scanning },
        )
        previewView.controller = controller
        controller.setImageAnalysisAnalyzer(analysisExecutor, analyzer)
        controller.bindToLifecycle(owner)
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            analyzer.close()
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(front) {
        controller.cameraSelector =
            if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        zoom = 1f
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(1400)
            toast = null
        }
    }

    fun capture() {
        val name = "LIQ_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/LIQ")
        }
        val options = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values,
        ).build()
        controller.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    haptics.confirm()
                    toast = "SAVED TO PICTURES/LIQ"
                }

                override fun onError(exception: ImageCaptureException) {
                    haptics.double()
                    toast = "CAPTURE FAILED"
                }
            },
        )
    }

    fun shutter() {
        haptics.heavy()
        scope.launch {
            flash.snapTo(0.8f)
            flash.animateTo(0f, tween(240))
        }
        scope.launch {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(220))
            burst.animateTo(0f, tween(380))
        }
        capture()
    }

    fun focusAt(off: Offset, size: IntSize) {
        haptics.tick()
        if (size.width == 0 || size.height == 0) return
        val fx = (off.x / size.width).coerceIn(0f, 1f)
        val fy = (off.y / size.height).coerceIn(0f, 1f)
        scope.launch {
            launch { focusX.animateTo(fx, spring(stiffness = Spring.StiffnessMedium)) }
            launch { focusY.animateTo(fy, spring(stiffness = Spring.StiffnessMedium)) }
            launch {
                focusScale.snapTo(1.3f)
                focusScale.animateTo(1f, spring(dampingRatio = 0.45f))
            }
        }
        try {
            val point = previewView.meteringPointFactory.createPoint(off.x, off.y)
            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
            ).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
            controller.cameraControl?.startFocusAndMetering(action)
        } catch (_: Exception) {
        }
    }

    fun flip() {
        haptics.double()
        front = !front
    }

    fun applyZoom(factor: Float) {
        val state = controller.zoomState.value ?: return
        val next = (state.zoomRatio * factor).coerceIn(state.minZoomRatio, state.maxZoomRatio)
        if ((next * 2).toInt() != (zoom * 2).toInt()) haptics.tick()
        controller.setZoomRatio(next)
        zoom = next
    }

    DisposableEffect(Unit) {
        MainActivity.onShutter = { shutter() }
        onDispose { MainActivity.onShutter = null }
    }

    val caption = when {
        !scanOn -> "SCANNER OFF. TAP ON TO READ THE WORLD"
        labels.isEmpty() -> "LOOKING AROUND ..."
        labels.size == 1 -> "THIS IS ${labels[0].uppercase()} ..."
        else -> "THESE ARE ${labels.dropLast(1).joinToString(", ") { it.uppercase() }} " +
            "AND ${labels.last().uppercase()} ..."
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 14.dp),
        ) {
            // ---------- Viewfinder ----------
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(40.dp)),
            ) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

                // Focus bracket
                Canvas(Modifier.fillMaxSize()) {
                    val side = 112.dp.toPx() * focusScale.value
                    val cx = focusX.value * size.width
                    val cy = focusY.value * size.height
                    val l = cx - side / 2
                    val t = cy - side / 2
                    val r = cx + side / 2
                    val b = cy + side / 2
                    val rad = side * 0.22f
                    val arm = side * 0.46f
                    val path = Path().apply {
                        moveTo(l, t + arm); lineTo(l, t + rad)
                        arcTo(Rect(l, t, l + 2 * rad, t + 2 * rad), 180f, 90f, false)
                        lineTo(l + arm, t)

                        moveTo(r - arm, t); lineTo(r - rad, t)
                        arcTo(Rect(r - 2 * rad, t, r, t + 2 * rad), 270f, 90f, false)
                        lineTo(r, t + arm)

                        moveTo(r, b - arm); lineTo(r, b - rad)
                        arcTo(Rect(r - 2 * rad, b - 2 * rad, r, b), 0f, 90f, false)
                        lineTo(r - arm, b)

                        moveTo(l + arm, b); lineTo(l + rad, b)
                        arcTo(Rect(l, b - 2 * rad, l + 2 * rad, b), 90f, 90f, false)
                        lineTo(l, b - arm)
                    }
                    drawPath(
                        path,
                        LiqYellow,
                        style = Stroke(
                            width = 4.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                // Gesture layer: tap = focus, double tap = flip camera, pinch = zoom
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { off -> focusAt(off, size) },
                                onDoubleTap = { flip() },
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, z, _ -> applyZoom(z) }
                        },
                )

                // Shutter flash
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = flash.value)),
                )

                if (abs(zoom - 1f) > 0.05f) {
                    Pill(
                        text = String.format(Locale.US, "%.1fX", zoom),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                    )
                }
                toast?.let {
                    Pill(
                        text = it,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp),
                    )
                }
            }

            // ---------- Tiles ----------
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CaptionTile(
                    text = caption,
                    on = scanOn,
                    onToggle = {
                        haptics.click()
                        scanOn = !scanOn
                        if (!scanOn) labels = emptyList()
                    },
                    modifier = Modifier.weight(1f).aspectRatio(1f),
                )
                DotTile(
                    luma = luma,
                    burst = burst.value,
                    onPress = { shutter() },
                    modifier = Modifier.weight(1f).aspectRatio(1f),
                )
            }
        }
    }
}

@Composable
private fun Pill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(LiqYellow)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        BasicText(
            text,
            style = TextStyle(
                color = LiqInk,
                fontFamily = LiqMono,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 0.8.sp,
            ),
        )
    }
}

@Composable
private fun CaptionTile(
    text: String,
    on: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var shown by remember { mutableStateOf("") }
    LaunchedEffect(text) {
        shown = ""
        for (i in 1..text.length) {
            shown = text.take(i)
            delay(26)
        }
    }

    Box(modifier.clip(RoundedCornerShape(34.dp)).background(LiqYellow)) {
        // grab handle
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .width(22.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(LiqInk.copy(alpha = 0.35f)),
        )
        BasicText(
            shown,
            modifier = Modifier.padding(start = 16.dp, top = 20.dp, end = 12.dp),
            style = TextStyle(
                color = LiqInk,
                fontFamily = LiqMono,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 21.sp,
                letterSpacing = 0.4.sp,
            ),
        )
        // fade-out toward the bottom, like the reference
        Box(
            Modifier.matchParentSizeCompat().background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.42f to Color.Transparent,
                    0.8f to LiqYellow,
                ),
            ),
        )
        // ON / OFF bar
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(6.dp)
                .height(52.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(LiqInk)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggle,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(22.dp)) {
                    drawCircle(Color(0xFF4A4A4A))
                    drawCircle(
                        if (on) LiqYellow else Color(0xFF8A8A8A),
                        radius = size.minDimension * 0.28f,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    drawCircle(
                        if (on) LiqYellow else Color(0xFF8A8A8A),
                        radius = size.minDimension * 0.09f,
                    )
                }
                Spacer(Modifier.width(10.dp))
                BasicText(
                    if (on) "ON" else "OFF",
                    style = TextStyle(
                        color = if (on) Color.White else Color(0xFF8A8A8A),
                        fontFamily = LiqMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        letterSpacing = 0.5.sp,
                    ),
                )
            }
        }
    }
}

// Box.matchParentSize is only available inside BoxScope; this keeps the call site readable.
private fun Modifier.matchParentSizeCompat(): Modifier = this.fillMaxSize()

@Composable
private fun DotTile(
    luma: Float,
    burst: Float,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val breathe by rememberInfiniteTransition(label = "breathe").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse),
        label = "breathe",
    )
    val level by animateFloatAsState(luma, spring(stiffness = Spring.StiffnessLow), label = "level")

    Box(
        modifier
            .clip(RoundedCornerShape(34.dp))
            .background(LiqPanel)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onPress,
            ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cols = 11
            val rows = 11
            val pad = size.width * 0.13f
            val stepX = (size.width - 2 * pad) / (cols - 1)
            val stepY = (size.height - 2 * pad) / (rows - 1)
            val cx = 4
            val cy = 6
            val reach = 1.6f + level * 3.2f + breathe * 0.7f + burst * 7f
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val d = abs(c - cx) + abs(r - cy)
                    val center = Offset(pad + c * stepX, pad + r * stepY)
                    when {
                        d == 0 -> drawCircle(LiqOrange, radius = stepX * 0.34f, center = center)
                        d <= reach -> {
                            val a = (reach - d + 0.4f).coerceIn(0.35f, 1f)
                            val color = if (d <= 2) LiqOrange else LiqAmber
                            drawCircle(color.copy(alpha = a), radius = stepX * 0.2f, center = center)
                        }
                        else -> drawCircle(
                            Color(0xFF454545),
                            radius = 1.4.dp.toPx(),
                            center = center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionScreen(onRequest: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                "LIQ NEEDS\nYOUR CAMERA",
                style = TextStyle(
                    color = LiqYellow,
                    fontFamily = LiqMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp,
                    lineHeight = 30.sp,
                ),
            )
            Spacer(Modifier.height(28.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(LiqYellow)
                    .clickable(onClick = onRequest)
                    .padding(horizontal = 32.dp, vertical = 14.dp),
            ) {
                BasicText(
                    "ALLOW",
                    style = TextStyle(
                        color = LiqInk,
                        fontFamily = LiqMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        letterSpacing = 1.sp,
                    ),
                )
            }
        }
    }
}
