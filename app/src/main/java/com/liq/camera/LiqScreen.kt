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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

val LiqYellow = Color(0xFFE8FF1A)
val LiqInk = Color(0xFF0A0A0A)
val LiqPanel = Color(0xFF1C1C1C)
val LiqOrange = Color(0xFFFF5A36)
val LiqAmber = Color(0xFFFFC21A)
val LiqMono = FontFamily.Monospace

private val FLASH_MODES = listOf(
    ImageCapture.FLASH_MODE_OFF,
    ImageCapture.FLASH_MODE_AUTO,
    ImageCapture.FLASH_MODE_ON,
)
private val FLASH_LABELS = listOf("OFF", "AUTO", "ON")
private val EV_STEPS = listOf(-2f, -1f, 0f, 1f, 2f)

/** Springy press-down feedback + tap / long-press for any element. */
fun Modifier.liqPress(onLongPress: (() -> Unit)? = null, onTap: () -> Unit): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val tap by rememberUpdatedState(onTap)
    val long by rememberUpdatedState(onLongPress)
    val s by animateFloatAsState(
        if (pressed) 0.93f else 1f,
        spring(dampingRatio = 0.45f, stiffness = 600f),
        label = "press",
    )
    this
        .graphicsLayer { scaleX = s; scaleY = s }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                },
                onLongPress = { long?.invoke() },
                onTap = { tap() },
            )
        }
}

@Composable
fun LiqScreen() {
    val context = LocalContext.current
    val owner = context as LifecycleOwner
    val view = LocalView.current
    val haptics = remember { Haptics(context, view) }
    val scope = rememberCoroutineScope()

    // ---- state ----
    var scanOn by remember { mutableStateOf(true) }
    var labels by remember { mutableStateOf<List<String>>(emptyList()) }
    var luma by remember { mutableFloatStateOf(0.5f) }
    var toast by remember { mutableStateOf<String?>(null) }
    var lastToast by remember { mutableStateOf("") }
    var zoom by remember { mutableFloatStateOf(1f) }
    var front by remember { mutableStateOf(false) }
    val scanning by rememberUpdatedState(scanOn)

    var menuOpen by remember { mutableStateOf(true) }
    var flashIdx by remember { mutableIntStateOf(0) }
    var timerSec by remember { mutableIntStateOf(0) }
    var gridOn by remember { mutableStateOf(true) }
    var torchOn by remember { mutableStateOf(false) }
    var evIdx by remember { mutableIntStateOf(2) }
    var countdown by remember { mutableIntStateOf(0) }
    var timerJob by remember { mutableStateOf<Job?>(null) }

    var snapshot by remember { mutableStateOf<ImageBitmap?>(null) }
    var vfRect by remember { mutableStateOf(Rect.Zero) }
    var dotRect by remember { mutableStateOf(Rect.Zero) }
    var rippleAt by remember { mutableStateOf(Offset.Zero) }

    // ---- animation drivers ----
    val flash = remember { Animatable(0f) }
    val iris = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    val flipRot = remember { Animatable(0f) }
    val ripple = remember { Animatable(1f) }
    val focusX = remember { Animatable(0.5f) }
    val focusY = remember { Animatable(0.5f) }
    val focusScale = remember { Animatable(1f) }
    val gridAlpha by animateFloatAsState(if (gridOn) 0.32f else 0f, tween(300), label = "grid")

    // ---- camera ----
    val previewView = remember {
        PreviewView(context).apply {
            // COMPATIBLE (TextureView): rounded clip works and bitmap snapshots are possible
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
        val t = toast ?: return@LaunchedEffect
        lastToast = t
        delay(1500)
        toast = null
    }
    LaunchedEffect(Unit) {
        delay(4500)
        menuOpen = false
    }

    // ---- actions (declaration order matters: later ones call earlier ones) ----
    fun capture(showToast: Boolean) {
        val name = "LIQ_" + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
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
                    if (showToast) {
                        haptics.confirm()
                        toast = "SAVED TO PICTURES/LIQ"
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    haptics.double()
                    toast = "CAPTURE FAILED"
                }
            },
        )
    }

    fun shutterFx(strong: Boolean) {
        if (strong) haptics.heavy() else haptics.click()
        scope.launch {
            flash.snapTo(0.8f)
            flash.animateTo(0f, tween(240))
        }
        scope.launch {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(220))
            burst.animateTo(0f, tween(380))
        }
        scope.launch {
            // shutter blades close, then open
            iris.snapTo(0f)
            iris.animateTo(1f, tween(70, easing = FastOutLinearInEasing))
            iris.animateTo(0f, tween(190, easing = LinearOutSlowInEasing))
        }
    }

    fun flyThumbnail() {
        val bmp = previewView.bitmap ?: return
        scope.launch {
            delay(110)
            snapshot = bmp.asImageBitmap()
            fly.snapTo(0f)
            fly.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
            snapshot = null
        }
    }

    fun shutter() {
        shutterFx(true)
        flyThumbnail()
        capture(true)
    }

    fun requestShutter() {
        if (timerJob?.isActive == true) {
            timerJob?.cancel()
            countdown = 0
            haptics.double()
            toast = "TIMER CANCELLED"
            return
        }
        if (timerSec == 0) {
            shutter()
            return
        }
        timerJob = scope.launch {
            for (n in timerSec downTo 1) {
                countdown = n
                if (n <= 3) haptics.click() else haptics.tick()
                delay(1000)
            }
            countdown = 0
            haptics.ramp()
            shutter()
        }
    }

    fun burstShot() {
        scope.launch {
            for (i in 1..5) {
                shutterFx(i == 1 || i == 5)
                capture(false)
                if (i == 5) flyThumbnail()
                delay(240)
            }
            haptics.confirm()
            toast = "BURST x5 SAVED"
        }
    }

    fun focusAt(off: Offset, size: IntSize) {
        haptics.tick()
        if (size.width == 0 || size.height == 0) return
        val fx = (off.x / size.width).coerceIn(0f, 1f)
        val fy = (off.y / size.height).coerceIn(0f, 1f)
        rippleAt = off
        scope.launch {
            launch { focusX.animateTo(fx, spring(stiffness = Spring.StiffnessMedium)) }
            launch { focusY.animateTo(fy, spring(stiffness = Spring.StiffnessMedium)) }
            launch {
                focusScale.snapTo(1.3f)
                focusScale.animateTo(1f, spring(dampingRatio = 0.45f))
            }
            launch {
                ripple.snapTo(0f)
                ripple.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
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
        scope.launch {
            flipRot.animateTo(90f, tween(170, easing = FastOutLinearInEasing))
            front = !front
            torchOn = false
            evIdx = 2
            delay(140)
            flipRot.snapTo(-90f)
            flipRot.animateTo(0f, tween(300, easing = LinearOutSlowInEasing))
        }
    }

    fun applyZoom(factor: Float) {
        val state = controller.zoomState.value ?: return
        val next = (state.zoomRatio * factor).coerceIn(state.minZoomRatio, state.maxZoomRatio)
        if ((next * 2).toInt() != (zoom * 2).toInt()) haptics.tick()
        controller.setZoomRatio(next)
        zoom = next
    }

    fun applyEv(idx: Int) {
        val st = controller.cameraInfo?.exposureState ?: return
        if (!st.isExposureCompensationSupported) return
        val step = st.exposureCompensationStep.toFloat()
        if (step <= 0f) return
        val range = st.exposureCompensationRange
        val i = (EV_STEPS[idx] / step).roundToInt().coerceIn(range.lower, range.upper)
        controller.cameraControl?.setExposureCompensationIndex(i)
    }

    DisposableEffect(Unit) {
        MainActivity.onShutter = { requestShutter() }
        onDispose { MainActivity.onShutter = null }
    }

    val caption = when {
        !scanOn -> "SCANNER OFF. TAP ON TO READ THE WORLD"
        labels.isEmpty() -> "LOOKING AROUND ..."
        labels.size == 1 -> "THIS IS ${labels[0].uppercase()} ..."
        else -> "THESE ARE ${labels.dropLast(1).joinToString(", ") { it.uppercase() }} " +
            "AND ${labels.last().uppercase()} ..."
    }

    // ================= UI =================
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
                    .onGloballyPositioned { vfRect = it.boundsInRoot() }
                    .graphicsLayer {
                        rotationY = flipRot.value
                        cameraDistance = 16f * density
                        val s = 1f - 0.025f * iris.value
                        scaleX = s
                        scaleY = s
                    }
                    .clip(RoundedCornerShape(40.dp)),
            ) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

                // Rule-of-thirds grid
                Canvas(Modifier.fillMaxSize()) {
                    if (gridAlpha > 0.01f) {
                        val c = Color.White.copy(alpha = gridAlpha)
                        val w = 1.dp.toPx()
                        drawLine(c, Offset(size.width / 3, 0f), Offset(size.width / 3, size.height), w)
                        drawLine(c, Offset(size.width * 2 / 3, 0f), Offset(size.width * 2 / 3, size.height), w)
                        drawLine(c, Offset(0f, size.height / 3), Offset(size.width, size.height / 3), w)
                        drawLine(c, Offset(0f, size.height * 2 / 3), Offset(size.width, size.height * 2 / 3), w)
                    }
                }

                // Focus bracket + tap ripple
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
                    val e = ripple.value
                    if (e < 1f) {
                        drawCircle(
                            LiqYellow.copy(alpha = (1f - e) * 0.9f),
                            radius = lerp(24.dp.toPx(), 130.dp.toPx(), e),
                            center = rippleAt,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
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

                if (countdown > 0) {
                    CountdownDigit(countdown, Modifier.align(Alignment.Center))
                }

                AnimatedVisibility(
                    visible = abs(zoom - 1f) > 0.05f,
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 18.dp),
                    enter = scaleIn(spring(dampingRatio = 0.55f)) + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                ) {
                    Pill(String.format(Locale.US, "%.1fX", zoom))
                }

                AnimatedVisibility(
                    visible = toast != null,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp),
                    enter = slideInVertically(spring(dampingRatio = 0.6f)) { -it * 2 } + fadeIn(),
                    exit = slideOutVertically { -it * 2 } + fadeOut(),
                ) {
                    Pill(lastToast)
                }

                // Control chips (tap the handle on the yellow tile to show / hide)
                AnimatedVisibility(
                    visible = menuOpen,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    enter = slideInVertically(
                        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
                    ) { it * 2 } + fadeIn(),
                    exit = slideOutVertically { it * 2 } + fadeOut(),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("FLASH", FLASH_LABELS[flashIdx], flashIdx != 0, Modifier.weight(1f)) {
                            haptics.click()
                            flashIdx = (flashIdx + 1) % 3
                            controller.imageCaptureFlashMode = FLASH_MODES[flashIdx]
                        }
                        Chip("TIMER", if (timerSec == 0) "OFF" else "${timerSec}S", timerSec != 0, Modifier.weight(1f)) {
                            haptics.click()
                            timerSec = when (timerSec) {
                                0 -> 3
                                3 -> 10
                                else -> 0
                            }
                        }
                        Chip("GRID", if (gridOn) "ON" else "OFF", gridOn, Modifier.weight(1f)) {
                            haptics.tick()
                            gridOn = !gridOn
                        }
                        Chip("TORCH", if (torchOn) "ON" else "OFF", torchOn, Modifier.weight(1f)) {
                            if (controller.cameraInfo?.hasFlashUnit() == true) {
                                haptics.click()
                                torchOn = !torchOn
                                controller.enableTorch(torchOn)
                            } else {
                                haptics.double()
                                toast = "NO TORCH ON THIS CAMERA"
                            }
                        }
                        Chip(
                            "EV",
                            EV_STEPS[evIdx].let { if (it == 0f) "0" else String.format(Locale.US, "%+.0f", it) },
                            evIdx != 2,
                            Modifier.weight(1f),
                        ) {
                            haptics.tick()
                            evIdx = (evIdx + 1) % EV_STEPS.size
                            applyEv(evIdx)
                        }
                    }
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
                    menuOpen = menuOpen,
                    onHandle = {
                        haptics.tick()
                        menuOpen = !menuOpen
                    },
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
                    countdown = countdown,
                    onTap = { requestShutter() },
                    onHold = { burstShot() },
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .onGloballyPositioned { dotRect = it.boundsInRoot() },
                )
            }
        }

        // ---------- Photo flies into the dot tile ----------
        val snap = snapshot
        if (snap != null && vfRect != Rect.Zero && dotRect != Rect.Zero) {
            Canvas(Modifier.fillMaxSize()) {
                val e = fly.value
                val scale = 1f - 0.88f * e
                val w = vfRect.width * scale
                val h = vfRect.height * scale
                val cx = lerp(vfRect.center.x, dotRect.center.x, e)
                val cy = lerp(vfRect.center.y, dotRect.center.y, e)
                val left = cx - w / 2
                val top = cy - h / 2
                val alpha = 1f - ((e - 0.82f) / 0.18f).coerceIn(0f, 1f)
                val radius = lerp(40.dp.toPx(), 14.dp.toPx(), e)
                val path = Path().apply {
                    addRoundRect(RoundRect(left, top, left + w, top + h, radius, radius))
                }
                clipPath(path) {
                    drawImage(
                        snap,
                        srcSize = IntSize(snap.width, snap.height),
                        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                        dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                        alpha = alpha,
                    )
                }
                drawPath(path, LiqYellow.copy(alpha = alpha * e), style = Stroke(2.dp.toPx()))
            }
        }

        // ---------- Shutter flash + blades (drawn above everything, clipped to viewfinder) ----------
        Canvas(Modifier.fillMaxSize()) {
            if (vfRect == Rect.Zero) return@Canvas
            if (flash.value <= 0f && iris.value <= 0f) return@Canvas
            val clip = Path().apply {
                addRoundRect(RoundRect(vfRect, CornerRadius(40.dp.toPx())))
            }
            clipPath(clip) {
                if (flash.value > 0f) {
                    drawRect(Color.White.copy(alpha = flash.value), vfRect.topLeft, vfRect.size)
                }
                if (iris.value > 0f) {
                    val hh = vfRect.height / 2 * iris.value
                    drawRect(Color.Black, vfRect.topLeft, Size(vfRect.width, hh))
                    drawRect(Color.Black, Offset(vfRect.left, vfRect.bottom - hh), Size(vfRect.width, hh))
                }
            }
        }
    }
}

@Composable
private fun CountdownDigit(n: Int, modifier: Modifier = Modifier) {
    val p = remember(n) { Animatable(0f) }
    LaunchedEffect(n) { p.animateTo(1f, tween(950, easing = LinearEasing)) }
    BasicText(
        n.toString(),
        modifier = modifier.graphicsLayer {
            val s = 1.5f - 0.5f * FastOutSlowInEasing.transform(p.value)
            scaleX = s
            scaleY = s
            alpha = 1f - p.value * p.value
        },
        style = TextStyle(
            color = LiqYellow,
            fontFamily = LiqMono,
            fontWeight = FontWeight.Bold,
            fontSize = 140.sp,
        ),
    )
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
private fun Chip(
    label: String,
    value: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
) {
    val bg by animateColorAsState(
        if (active) LiqYellow else Color(0xB3000000),
        tween(220),
        label = "chipBg",
    )
    Column(
        modifier
            .liqPress(onTap = onTap)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            label,
            style = TextStyle(
                color = if (active) LiqInk.copy(alpha = 0.6f) else LiqYellow.copy(alpha = 0.7f),
                fontFamily = LiqMono,
                fontSize = 9.sp,
                letterSpacing = 0.8.sp,
            ),
        )
        BasicText(
            value,
            style = TextStyle(
                color = if (active) LiqInk else LiqYellow,
                fontFamily = LiqMono,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
            ),
        )
    }
}

@Composable
private fun CaptionTile(
    text: String,
    on: Boolean,
    menuOpen: Boolean,
    onHandle: () -> Unit,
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
    val handleWidth by animateDpAsState(if (menuOpen) 38.dp else 22.dp, spring(dampingRatio = 0.5f), label = "handle")
    val barColor by animateColorAsState(if (on) LiqInk else Color(0xFF2A2A2A), tween(250), label = "bar")
    val iconRot by animateFloatAsState(if (on) 0f else -180f, spring(dampingRatio = 0.55f), label = "iconRot")

    Box(modifier.clip(RoundedCornerShape(34.dp)).background(LiqYellow)) {
        BasicText(
            shown,
            modifier = Modifier.padding(start = 16.dp, top = 22.dp, end = 12.dp),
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
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.42f to Color.Transparent,
                    0.8f to LiqYellow,
                ),
            ),
        )
        // grab handle: tap to show / hide the control chips
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(width = 72.dp, height = 28.dp)
                .liqPress(onTap = onHandle),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .width(handleWidth)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(LiqInk.copy(alpha = 0.4f)),
            )
        }
        // ON / OFF bar
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(6.dp)
                .height(52.dp)
                .liqPress(onTap = onToggle)
                .clip(RoundedCornerShape(28.dp))
                .background(barColor),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(22.dp).graphicsLayer { rotationZ = iconRot }) {
                    val c = if (on) LiqYellow else Color(0xFF8A8A8A)
                    drawCircle(Color(0xFF4A4A4A))
                    drawCircle(c, radius = size.minDimension * 0.28f, style = Stroke(width = 2.dp.toPx()))
                    drawLine(
                        c,
                        Offset(size.width / 2, size.height * 0.12f),
                        Offset(size.width / 2, size.height * 0.42f),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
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

@Composable
private fun DotTile(
    luma: Float,
    burst: Float,
    countdown: Int,
    onTap: () -> Unit,
    onHold: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val breathe by rememberInfiniteTransition(label = "breathe").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse),
        label = "breathe",
    )
    val level by animateFloatAsState(luma, spring(stiffness = Spring.StiffnessLow), label = "level")
    // each countdown second kicks the dots outward
    val kick by animateFloatAsState(
        if (countdown > 0) 1.5f else 0f,
        spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium),
        label = "kick",
    )

    Box(
        modifier
            .liqPress(onLongPress = onHold, onTap = onTap)
            .clip(RoundedCornerShape(34.dp))
            .background(LiqPanel),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cols = 11
            val rows = 11
            val pad = size.width * 0.13f
            val stepX = (size.width - 2 * pad) / (cols - 1)
            val stepY = (size.height - 2 * pad) / (rows - 1)
            val cx = 4
            val cy = 6
            val reach = 1.6f + level * 3.2f + breathe * 0.7f + burst * 7f + kick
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
                        else -> drawCircle(Color(0xFF454545), radius = 1.4.dp.toPx(), center = center)
                    }
                }
            }
        }
        if (countdown > 0) {
            BasicText(
                countdown.toString(),
                style = TextStyle(
                    color = Color.White,
                    fontFamily = LiqMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 44.sp,
                ),
            )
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
                    .liqPress(onTap = onRequest)
                    .clip(RoundedCornerShape(50))
                    .background(LiqYellow)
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
