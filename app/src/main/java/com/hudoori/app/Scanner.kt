@file:OptIn(ExperimentalGetImage::class)

package com.hudoori.app

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.clip
import java.util.concurrent.Executors

/**
 * Camera panel for a lecture. Only the lecture's students are recorded; a student of another section gets a red
 * message with his section. [late] = scans are recorded as «متأخر».
 */
@Composable
fun ScannerPanel(lectureId: String, late: Boolean, modifier: Modifier = Modifier) = ScannerPanel({ lectureId }, late, modifier)

/** [resolveLecture] is called on each scan; it may create the lecture on the first scan. */
@Composable
fun ScannerPanel(resolveLecture: () -> String, late: Boolean, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 290.dp) {
    val resolve by rememberUpdatedState(resolveLecture)
    val ctx = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    var msg by remember { mutableStateOf("") }
    var msgSeq by remember { mutableStateOf(0) }
    var msgShown by remember { mutableStateOf(false) }
    LaunchedEffect(msgSeq) { if (msgSeq > 0) { msgShown = true; kotlinx.coroutines.delay(2300); msgShown = false } }
    var msgColor by remember { mutableStateOf(Color(0xFF334155)) }
    var flash by remember { mutableStateOf(0) }
    var flashOn by remember { mutableStateOf(false) }
    LaunchedEffect(flash) { if (flash > 0) { flashOn = true; kotlinx.coroutines.delay(700); flashOn = false } }
    var lastRaw by remember { mutableStateOf("") }
    var lastTime by remember { mutableStateOf(0L) }
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 90) }.getOrNull() }
    DisposableEffect(Unit) { onDispose { tone?.release() } }
    fun beep(ok: Boolean) { if (Store.settings.beep) tone?.startTone(if (ok) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_NACK, 220) }

    val lateNow by rememberUpdatedState(late)
    val handler by rememberUpdatedState({ raw: String ->
        val now = SystemClock.elapsedRealtime()
        if (!(raw == lastRaw && now - lastTime < 2500)) {
            lastRaw = raw; lastTime = now; msgSeq++
            val r = Store.scan(resolve(), raw, lateNow)
            val name = r.student?.name ?: ""
            when (r.kind) {
                ScanKind.OK -> { msg = (if (lateNow) "⏱ متأخر: " else "✓ حاضر: ") + name; msgColor = if (lateNow) LateC else PresentC; flash++; beep(true) }
                ScanKind.DUPLICATE -> { msg = "سبق تسجيل: $name"; msgColor = LateC; beep(false) }
                ScanKind.OTHER_SECTION -> { msg = "ليس من هذه المادة: $name — ${r.student?.section()?.label() ?: ""}"; msgColor = AbsentC; beep(false) }
                ScanKind.UNKNOWN -> { msg = "الطالب غير موجود في التطبيق"; msgColor = AbsentC; beep(false) }
                ScanKind.LOCKED -> { msg = "المحاضرة مقفلة"; msgColor = AbsentC; beep(false) }
                ScanKind.INVALID -> { msg = "رمز غير صالح"; msgColor = AbsentC; beep(false) }
            }
        }
    })

    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(20.dp)).background(Color.Black)) {
        if (granted) {
            CameraPreview { handler(it) }
            ScanFrame(Modifier.fillMaxSize().padding(vertical = 14.dp), success = flashOn)
        } else {
            Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("نحتاج إذن الكاميرا لمسح الرموز", color = Color.White, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { Text("السماح بالكاميرا") }
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = msgShown && msg.isNotEmpty(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp, start = 16.dp, end = 16.dp),
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 2 },
            exit = androidx.compose.animation.fadeOut()
        ) {
            Text(
                msg, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(msgColor.copy(alpha = 0.94f)).padding(horizontal = 18.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
fun CameraPreview(onCode: (String) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { ProcessCameraProvider.getInstance(ctx).get().unbindAll() }
            scanner.close()
            executor.shutdown()
        }
    }
    AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
        val view = PreviewView(c).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
        val future = ProcessCameraProvider.getInstance(c)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(executor) { proxy ->
                val media = proxy.image
                if (media != null) {
                    val img = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                    scanner.process(img)
                        .addOnSuccessListener { codes -> codes.firstOrNull()?.rawValue?.let(onCode) }
                        .addOnCompleteListener { proxy.close() }
                } else proxy.close()
            }
            provider.unbindAll()
            provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
        }, ContextCompat.getMainExecutor(c))
        view
    })
}

/**
 * Scanner overlay: dimmed surroundings, a clear window with rounded corner brackets and a teal line that sweeps
 * up and down. The corners turn green for a moment after a successful scan.
 */
@Composable
fun ScanFrame(modifier: Modifier = Modifier, success: Boolean = false) {
    val sweep = rememberInfiniteTransition(label = "scan")
    val p by sweep.animateFloat(0f, 1f, infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "line")
    val cornerColor by animateColorAsState(if (success) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.95f), tween(250), label = "corner")
    val lineColor = Color(0xFFF5B82E)
    Canvas(modifier) {
        val fh = size.height * 0.86f
        val fw = minOf(size.width * 0.70f, fh * 1.30f)
        val left = (size.width - fw) / 2f
        val top = (size.height - fh) / 2f
        val r = 18.dp.toPx()
        // dim everything outside the window
        val dim = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(androidx.compose.ui.geometry.Rect(-1f, -200f, size.width + 1f, size.height + 200f))
            addRoundRect(RoundRect(left, top, left + fw, top + fh, CornerRadius(r, r)))
        }
        drawPath(dim, Color.Black.copy(alpha = 0.42f))
        // corner brackets
        val len = minOf(fw, fh) * 0.22f
        val sw = 5.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round)
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            val path = Path().apply {
                moveTo(x, y + dy * len)
                lineTo(x, y + dy * r)
                quadraticBezierTo(x, y, x + dx * r, y)
                lineTo(x + dx * len, y)
            }
            drawPath(path, cornerColor, style = stroke)
        }
        corner(left, top, 1f, 1f); corner(left + fw, top, -1f, 1f)
        corner(left, top + fh, 1f, -1f); corner(left + fw, top + fh, -1f, -1f)
        // sweeping line with a soft glow trailing behind it
        val inset = fw * 0.06f
        val y = top + r + (fh - 2 * r) * p
        val glow = 26.dp.toPx()
        val window = Path().apply { addRoundRect(RoundRect(left, top, left + fw, top + fh, CornerRadius(r, r))) }
        clipPath(window) {
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, lineColor.copy(alpha = 0.22f), Color.Transparent), startY = y - glow, endY = y + glow),
                topLeft = Offset(left + inset, y - glow), size = Size(fw - 2 * inset, glow * 2)
            )
        }
        drawLine(lineColor, Offset(left + inset, y), Offset(left + fw - inset, y), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    }
}
