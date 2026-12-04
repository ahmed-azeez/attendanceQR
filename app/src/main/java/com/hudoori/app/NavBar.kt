package com.hudoori.app

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import androidx.compose.animation.core.FastOutLinearInEasing
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/** Space every page leaves at the bottom so its last item is not hidden by the bar. */
val NAV_SPACE = 118.dp
private val NavGreen = Color(0xFFF5B82E)
private val NavGray = Color(0xFF9AA0A6)
private val NavInk = Color(0xFF477A6D)

// ---------------------------------------------------------------- thin outline icons (24×24 line art)
private fun lineIcon(name: String, vararg d: String, width: Float = 1.6f): ImageVector {
    val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    d.forEach { b.addPath(addPathNodes(it), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }
    return b.build()
}
private val HOME = arrayOf("M3.5 10.5 12 3.5l8.5 7", "M5.5 9v11h13V9", "M10 20v-5.5h4V20")
private val BOOK = arrayOf("M4 19.5A2.5 2.5 0 0 1 6.5 17H20V3H6.5A2.5 2.5 0 0 0 4 5.5z", "M4 19.5A2.5 2.5 0 0 0 6.5 22H20v-5", "M8 7.5h8M8 11h5")
private val SCAN = arrayOf("M4 8V5.5A1.5 1.5 0 0 1 5.5 4H8", "M16 4h2.5A1.5 1.5 0 0 1 20 5.5V8", "M20 16v2.5a1.5 1.5 0 0 1-1.5 1.5H16", "M8 20H5.5A1.5 1.5 0 0 1 4 18.5V16", "M4 12h16")
private val CAP = arrayOf("M2 9.5 12 5l10 4.5-10 4.5z", "M6 11.4V16c0 1.5 2.7 3 6 3s6-1.5 6-3v-4.6", "M22 9.5v5.5")
private val MORE = arrayOf("M4 4h6.5v6.5H4z", "M13.5 4H20v6.5h-6.5z", "M4 13.5h6.5V20H4z", "M13.5 13.5H20V20h-6.5z")

private data class NavTab(val label: String, val outline: ImageVector, val filled: ImageVector)
private val TABS = listOf(
    NavTab("الرئيسية", lineIcon("home", *HOME), lineIcon("homeA", *HOME, width = 2f)),
    NavTab("المواد", lineIcon("book", *BOOK), lineIcon("bookA", *BOOK, width = 2f)),
    NavTab("مسح", lineIcon("scan", *SCAN), lineIcon("scanA", *SCAN, width = 2f)),
    NavTab("الطلاب", lineIcon("cap", *CAP), lineIcon("capA", *CAP, width = 2f)),
    NavTab("المزيد", lineIcon("more", *MORE), lineIcon("moreA", *MORE, width = 2f))
)
const val TAB_HOME = 0
const val TAB_SUBJECTS = 1
const val TAB_SCAN = 2
const val TAB_STUDENTS = 3
const val TAB_MORE = 4

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private val NAV_TOP = 30.dp
private val NAV_SIDE = 14.dp

private class NavGeo(val cx: Float, val cy: Float, val radius: Float, val depth: Float, val nw: Float)
/** Notch centre / depth and bubble position for tab position [p] and rise [rise] (0 = sunk, 1 = floating). */
private fun navGeometry(w: Float, d: androidx.compose.ui.unit.Density, p: Float, rise: Float, rtl: Boolean): NavGeo = with(d) {
    val r = rise.coerceIn(0f, 1.2f); val rc = r.coerceAtMost(1f)
    val side = NAV_SIDE.toPx(); val tabW = (w - 2 * side) / 5f
    val cx = if (rtl) w - side - (p + 0.5f) * tabW else side + (p + 0.5f) * tabW
    val top = NAV_TOP.toPx()
    val depth = lerp(12.dp.toPx(), 36.dp.toPx(), rc)
    val nw = lerp(30.dp.toPx(), 34.dp.toPx(), rc)
    val radius = 26.dp.toPx() * lerp(0.42f, 1f, r)
    // sunk: centre on the notch floor (the bar hides the lower half → half-dome); floating: resting 7 dp above the floor
    val cy = lerp(top + depth, top + depth - 7.dp.toPx() - 26.dp.toPx(), r)
    NavGeo(cx, cy, radius, depth, nw)
}
private val EaseInOut = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

/**
 * White bottom bar with a floating green bubble sitting in a curved notch.
 * Switching tabs: the bubble sinks into a shallow notch, the notch + half-dome slide to the new tab, then the bubble rises.
 * The bar is one Canvas path; [pos] (tab position, fractional while sliding) and [rise] (0 = sunk, 1 = floating)
 * drive the notch x / depth and the circle together.
 */
@Composable
fun AppBottomBar(selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val pos = remember { Animatable(selected.toFloat()) }
    val rise = remember { Animatable(1f) }
    // Liquid switch (≈ 0.45 s): the bubble drops into the bar while the notch starts travelling as a wave,
    // then pops out of the notch at the new tab with a short spring. Re-taps mid-flight continue from where it is.
    LaunchedEffect(selected) {
        val target = selected.toFloat()
        if (pos.value != target) {
            val dist = abs(target - pos.value)
            coroutineScope {
                launch { rise.animateTo(0f, tween(110, easing = FastOutLinearInEasing)) }
                launch { delay(50); pos.animateTo(target, tween((170 + 35 * dist).roundToInt().coerceAtMost(300), easing = EaseInOut)) }
            }
        }
        rise.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 900f))
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val inset = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val barH = 66.dp
    BoxWithConstraints(modifier.fillMaxWidth().height(NAV_TOP + barH + inset)) {
        val wPx = with(density) { maxWidth.toPx() }
        // ---- shape: circle first, the bar is drawn over it (so a sunk circle shows only a half-dome in the notch)
        Canvas(Modifier.matchParentSize()) {
            val g = navGeometry(wPx, this, pos.value, rise.value, rtl)
            val top = NAV_TOP.toPx(); val w = size.width; val corner = 22.dp.toPx()
            drawIntoCanvas { c ->
                val paint = Paint().apply { color = NavGreen }
                paint.asFrameworkPaint().setShadowLayer(10.dp.toPx(), 0f, 3.dp.toPx(), NavGreen.copy(alpha = 0.45f).toArgb())
                c.drawCircle(Offset(g.cx, g.cy), g.radius, paint)
            }
            val cx = g.cx; val nw = g.nw; val depth = g.depth; val shoulder = 12.dp.toPx()
            // near the edges the rounded corner gives way to the notch shoulder (no clash between the two curves)
            val x0 = cx - nw - shoulder; val x1 = cx + nw + shoulder
            val cl = x0.coerceIn(0f, corner); val cr = (w - x1).coerceIn(0f, corner)
            val bar = Path().apply {
                moveTo(0f, top + cl)
                quadraticBezierTo(0f, top, cl, top)
                lineTo(maxOf(x0, cl), top)
                cubicTo(cx - nw + shoulder * 0.15f, top, cx - nw * 0.62f, top + depth, cx, top + depth)
                cubicTo(cx + nw * 0.62f, top + depth, cx + nw - shoulder * 0.15f, top, x1, top)
                lineTo(w - cr, top)
                quadraticBezierTo(w, top, w, top + cr)
                lineTo(w, size.height); lineTo(0f, size.height); close()
            }
            drawIntoCanvas { c ->
                val paint = Paint().apply { color = Color.White }
                paint.asFrameworkPaint().setShadowLayer(14.dp.toPx(), 0f, (-2).dp.toPx(), 0x1F000000)
                c.drawPath(bar, paint)
            }
        }
        // ---- white icon inside the bubble (physical coordinates, like the canvas)
        val active = TABS[pos.value.roundToInt().coerceIn(0, TABS.lastIndex)]
        Box(Modifier.matchParentSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
            Icon(active.filled, null, tint = Color.White, modifier = Modifier
                .absoluteOffset {
                    val g = navGeometry(wPx, this, pos.value, rise.value, rtl)
                    val half = 13.dp.toPx()
                    IntOffset((g.cx - half).roundToInt(), (g.cy - half).roundToInt())
                }
                .size(26.dp)
                .graphicsLayer {
                    val r = rise.value.coerceIn(0f, 1.2f)
                    alpha = ((r - 0.35f) / 0.65f).coerceIn(0f, 1f)
                    scaleX = lerp(0.4f, 1f, r); scaleY = scaleX
                })
        }
        // ---- tabs (icon + label); the tab under the risen bubble hides its gray icon
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(barH + inset).padding(horizontal = NAV_SIDE).padding(bottom = inset)) {
            TABS.forEachIndexed { i, tab ->
                val sel = i == selected
                val labelColor by animateColorAsState(if (sel) NavInk else NavGray, tween(160), label = "lbl")
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, indication = null) { if (!sel) onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Icon(tab.outline, tab.label, tint = NavGray, modifier = Modifier.size(24.dp).graphicsLayer {
                        val near = (1f - abs(pos.value - i) * 2f).coerceIn(0f, 1f)
                        alpha = 1f - rise.value.coerceIn(0f, 1f) * near
                    })
                    Spacer(Modifier.height(5.dp))
                    Text(tab.label, color = labelColor, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                }
            }
        }
    }
}

