package com.attendance.qr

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
private val NavGreen = Color(0xFF7CB342)
private val NavGray = Color(0xFF9AA0A6)
private val NavInk = Color(0xFF111827)

// ---------------------------------------------------------------- thin outline icons (24×24 line art)
private fun lineIcon(name: String, vararg d: String, width: Float = 1.6f): ImageVector {
    val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    d.forEach { b.addPath(addPathNodes(it), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }
    return b.build()
}
private val BOOK = arrayOf("M4 19.5A2.5 2.5 0 0 1 6.5 17H20V3H6.5A2.5 2.5 0 0 0 4 5.5z", "M4 19.5A2.5 2.5 0 0 0 6.5 22H20v-5", "M8 7.5h8M8 11h5")
private val QR = arrayOf("M4 4h6v6H4z", "M14 4h6v6h-6z", "M4 14h6v6H4z", "M14 14h2.5v2.5H14z", "M18 18h2v2h-2z", "M14 20h2", "M20 14v2")
private val ADD = arrayOf("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M12 8v8M8 12h8")
private val SYNC = arrayOf("M20.5 12a8.5 8.5 0 0 1-14.6 5.9L3.5 15.5", "M3.5 12a8.5 8.5 0 0 1 14.6-5.9l2.4 2.4", "M20.5 3.5v5h-5", "M3.5 20.5v-5h5")
private val SETTINGS = arrayOf("M6 4v5M6 13v7M12 4v2M12 10v10M18 4v10M18 18v2",
    "M6 9a2 2 0 1 0 0 4a2 2 0 1 0 0-4z", "M12 6a2 2 0 1 0 0 4a2 2 0 1 0 0-4z", "M18 14a2 2 0 1 0 0 4a2 2 0 1 0 0-4z")

private data class NavTab(val label: String, val outline: ImageVector, val filled: ImageVector)
private val TABS = listOf(
    NavTab("المواد", lineIcon("book", *BOOK), lineIcon("bookA", *BOOK, width = 2f)),
    NavTab("تصدير QR", lineIcon("qr", *QR), lineIcon("qrA", *QR, width = 2f)),
    NavTab("إضافة مادة", lineIcon("add", *ADD), lineIcon("addA", *ADD, width = 2f)),
    NavTab("مزامنة", lineIcon("sync", *SYNC), lineIcon("syncA", *SYNC, width = 2f)),
    NavTab("إعدادات", lineIcon("set", *SETTINGS), lineIcon("setA", *SETTINGS, width = 2f))
)
const val TAB_SUBJECTS = 0
const val TAB_QR = 1
const val TAB_ADD = 2
const val TAB_SYNC = 3
const val TAB_SETTINGS = 4

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private val NAV_TOP = 24.dp          // space above the bar line for the part of the circle that sticks out
private val NAV_SIDE = 12.dp
private val CIRCLE_R = 25.dp         // selected round button
private val GAP = 6.dp               // ring of background between the button and the bar
private val SINK = 8.dp              // button centre sits this far below the bar line
private val SelectedRing = NavGreen

private fun tabCenter(w: Float, side: Float, p: Float, rtl: Boolean): Float {
    val tabW = (w - 2 * side) / 5f
    return if (rtl) w - side - (p + 0.5f) * tabW else side + (p + 0.5f) * tabW
}

/**
 * White bar with a round notch that wraps the selected round button (the button sinks into the bar, like the
 * reference). Switching tabs is one continuous spring on the position: the notch and the button glide together,
 * the button breathes slightly with speed and its icon cross-fades — no separate phases, so no pauses.
 */
@Composable
fun AppBottomBar(selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val pos = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) { pos.animateTo(selected.toFloat(), spring(dampingRatio = 0.78f, stiffness = 320f)) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val inset = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val barH = 64.dp
    BoxWithConstraints(modifier.fillMaxWidth().height(NAV_TOP + barH + inset)) {
        val wPx = with(density) { maxWidth.toPx() }
        // speed → the button shrinks a little while it travels (0 at rest)
        fun travel(): Float = (abs(pos.velocity) / 9f).coerceIn(0f, 1f)
        Canvas(Modifier.matchParentSize()) {
            val p = pos.value; val t = travel()
            val top = NAV_TOP.toPx(); val w = size.width; val corner = 22.dp.toPx()
            val cx = tabCenter(w, NAV_SIDE.toPx(), p, rtl)
            val cy = top + SINK.toPx() - t * 3.dp.toPx()
            val r = CIRCLE_R.toPx() * (1f - 0.1f * t)
            val rn = r + GAP.toPx()                          // notch radius (circle + gap)
            val dy = top - cy                                // negative: centre is below the line
            val dx = kotlin.math.sqrt((rn * rn - dy * dy).coerceAtLeast(1f))
            val sh = 12.dp.toPx()                            // shoulder that rounds the notch lip
            val lipDeg = Math.toDegrees(kotlin.math.asin((dy / rn).toDouble())).toFloat()   // angle of the lip point (≈ -18°)
            val inDeg = 24f                                  // how far down the arc the shoulder joins
            val aL = 180f - lipDeg - inDeg                   // left join (below the lip), measured clockwise from +x
            val aR = lipDeg + inDeg
            fun ptx(deg: Float) = cx + rn * kotlin.math.cos(Math.toRadians(deg.toDouble())).toFloat()
            fun pty(deg: Float) = cy + rn * kotlin.math.sin(Math.toRadians(deg.toDouble())).toFloat()
            val x0 = cx - dx - sh; val x1 = cx + dx + sh
            val cl = x0.coerceIn(0f, corner); val cr = (w - x1).coerceIn(0f, corner)
            val bar = Path().apply {
                moveTo(0f, top + cl)
                quadraticBezierTo(0f, top, cl, top)
                lineTo(maxOf(x0, cl), top)
                quadraticBezierTo(cx - dx, top, ptx(aL), pty(aL))
                arcTo(androidx.compose.ui.geometry.Rect(cx - rn, cy - rn, cx + rn, cy + rn), aL, -(aL - aR), false)
                quadraticBezierTo(cx + dx, top, minOf(x1, w - cr), top)
                lineTo(w - cr, top)
                quadraticBezierTo(w, top, w, top + cr)
                lineTo(w, size.height); lineTo(0f, size.height); close()
            }
            drawIntoCanvas { c ->
                val paint = Paint().apply { color = TealDark }
                paint.asFrameworkPaint().setShadowLayer(16.dp.toPx(), 0f, (-2).dp.toPx(), 0x33000000)
                c.drawPath(bar, paint)
                val fill = Paint().apply { color = Color.White }
                fill.asFrameworkPaint().setShadowLayer(10.dp.toPx(), 0f, 3.dp.toPx(), SelectedRing.copy(alpha = 0.45f).toArgb())
                c.drawCircle(Offset(cx, cy), r, fill)
            }
            drawPath(bar, Brush.verticalGradient(listOf(Teal, TealDark), startY = top, endY = size.height))   // same colours as the page header
            drawCircle(Color.White, r, Offset(cx, cy))
            drawCircle(SelectedRing, r - 1.6.dp.toPx(), Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(3.2.dp.toPx()))
        }
        // icon inside the round button: the nearest tab's icon, cross-faded halfway between tabs
        Box(Modifier.matchParentSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
            val near = pos.value.roundToInt().coerceIn(0, TABS.lastIndex)
            Icon(TABS[near].filled, null, tint = Teal, modifier = Modifier
                .absoluteOffset {
                    val half = 12.dp.toPx(); val t = travel()
                    val cx = tabCenter(wPx, NAV_SIDE.toPx(), pos.value, rtl)
                    IntOffset((cx - half).roundToInt(), (NAV_TOP.toPx() + SINK.toPx() - t * 3.dp.toPx() - half).roundToInt())
                }
                .size(24.dp)
                .graphicsLayer {
                    val f = (1f - abs(pos.value - near) * 2f).coerceIn(0f, 1f)
                    alpha = f; scaleX = 0.6f + 0.4f * f; scaleY = scaleX
                    rotationZ = (pos.value - near) * 60f
                })
        }
        // gray icons + labels; a tab's gray icon fades out as the button passes over it
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(barH + inset).padding(horizontal = NAV_SIDE).padding(bottom = inset)) {
            TABS.forEachIndexed { i, tab ->
                val sel = i == selected
                val labelColor by animateColorAsState(if (sel) Color.White else Color.White.copy(alpha = 0.7f), tween(220), label = "lbl")
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, indication = null) { if (!sel) onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom
                ) {
                    Icon(tab.outline, tab.label, tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(24.dp).graphicsLayer {
                        val d = abs(pos.value - i)
                        alpha = ((d - 0.15f) / 0.5f).coerceIn(0f, 1f)
                        translationY = (1f - alpha) * 10.dp.toPx()
                    })
                    Spacer(Modifier.height(5.dp))
                    Text(tab.label, color = labelColor, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                    Spacer(Modifier.height(9.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- shell: pages + bottom bar
/**
 * Main screen with the bottom bar. «المواد», «تصدير QR» and «إعدادات» are pages; «إضافة مادة» and «مزامنة» open
 * their dialog and the bubble goes back to the page the user came from when the dialog closes.
 */
@Composable
fun MainShell(onOpen: (String) -> Unit, onCodeScreen: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(TAB_SUBJECTS) }
    var formKey by remember { mutableStateOf(0) }
    BackHandler(page != TAB_SUBJECTS) { page = TAB_SUBJECTS }
    Box(Modifier.fillMaxSize().background(Bg)) {
        when (page) {
            TAB_QR -> QrExportPage()
            TAB_SETTINGS -> SettingsPage(onCodeScreen, onSync = { page = TAB_SYNC })
            TAB_ADD -> key(formKey) {
                SubjectDialog(
                    title = "مادة جديدة",
                    initial = SubjectInfo(),
                    copyChoices = Store.classes.filter { it.students.isNotEmpty() },
                    asPage = true,
                    onDismiss = { page = TAB_SUBJECTS; formKey++ }
                ) { info, copyFrom -> page = TAB_SUBJECTS; formKey++; onOpen(Store.addClass(info, copyFrom)) }
            }
            TAB_SYNC -> SyncDialog(asPage = true) { page = TAB_SUBJECTS }
            else -> HomeScreen(onOpen, onSync = { page = TAB_SYNC }, onAdd = { page = TAB_ADD })
        }
        AppBottomBar(page, Modifier.align(Alignment.BottomCenter)) { page = it }
    }
}

/** Gradient page title (same look as the home header). */
@Composable
fun PageHeader(title: String, subtitle: String) {
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Teal, TealDark)), RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp))
            .padding(horizontal = 22.dp, vertical = 24.dp)
    ) {
        Text("AttendanceQR", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp)
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TealDark)
            content()
        }
    }
}

@Composable
private fun InfoLine(k: String, v: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(k, color = MutedText, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(v, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** «إعدادات»: account (code / sign out), sync, stage file import, app info. */
@Composable
fun SettingsPage(onCodeScreen: () -> Unit, onSync: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val u = Sync.ui
    var showLogout by remember { mutableStateOf(false) }
    var rosterResult by remember { mutableStateOf<RosterResult?>(null) }
    // roster import: administrators (or the phone used without an account)
    val canEditRoster = !u.loggedIn || u.role in setOf("super_admin", "admin", "dept_admin")
    val rosterPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val list = withContext(Dispatchers.IO) { Importer.read(ctx, uri) }
                if (list.isEmpty()) Toast.makeText(ctx, "لم يتم العثور على طلاب في الملف", Toast.LENGTH_LONG).show()
                else rosterResult = Store.importRoster(list)
            } catch (e: Exception) { Toast.makeText(ctx, e.message ?: "تعذّر قراءة الملف", Toast.LENGTH_LONG).show() }
        }
    }
    val roleName = when (u.role) { "super_admin" -> "مسؤول رئيسي"; "admin" -> "مسؤول"; "dept_admin" -> "مسؤول قسم"; "lecturer" -> "أستاذ"; "viewer" -> "مشاهد"; else -> u.role }
    Column(Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState()).padding(bottom = NAV_SPACE)) {
        PageHeader("الإعدادات", "الحساب والمزامنة وملف الطلاب")
        SettingsCard("الحساب") {
            if (u.loggedIn) {
                InfoLine("المستخدم", u.user)
                InfoLine("الصلاحية", roleName)
                Button(onClick = { showLogout = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("تسجيل الخروج وإدخال رمز جديد") }
            } else {
                Text("التطبيق يعمل الآن على هذا الهاتف فقط (بدون مزامنة).", fontSize = 13.sp, color = MutedText)
                Button(onClick = onCodeScreen, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Teal)) { Text("🔑 الدخول برمز الأستاذ") }
                OutlinedButton(onClick = { onSync() }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("دخول المسؤول باسم المستخدم") }
            }
        }
        SettingsCard("المزامنة") {
            SyncBar(light = true) { onSync() }
            OutlinedButton(onClick = { onSync() }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("تفاصيل المزامنة") }
        }
        if (canEditRoster) SettingsCard("سجل الطلاب") {
            Text("ملف Excel واحد للمرحلة: ت • الاسم • القسم • المرحلة • المجموعة • رقم الهاتف. يوزّع التطبيق الطلاب على المواد تلقائيًا.", fontSize = 13.sp, color = MutedText)
            if (Store.roster.isNotEmpty()) InfoLine("الطلاب في السجل", Store.roster.size.toString())
            Button(onClick = { rosterPicker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Amber)) { Text("📚 استيراد ملف طلاب المرحلة") }
        }
        SettingsCard("حول التطبيق") {
            InfoLine("الإصدار", Sync.APP_VERSION)
            InfoLine("الخادم", u.server.removePrefix("https://"))
            InfoLine("هذا الجهاز", u.deviceId)
        }
    }
    if (showLogout) LogoutDialog(onDismiss = { showLogout = false }, onDone = { showLogout = false; onCodeScreen() })
    rosterResult?.let { r ->
        AlertDialog(
            onDismissRequest = { rosterResult = null },
            title = { Text("نتيجة استيراد ملف المرحلة", fontWeight = FontWeight.Bold) },
            text = {
                Text("طلاب جدد: ${r.added}\nتحديث بيانات: ${r.updated}\nأرقام مولّدة تلقائيًا: ${r.generated}\nأُضيفوا إلى قوائم المواد: ${r.distributed}" +
                    (if (r.skipped > 0) "\nصفوف متخطاة (بلا اسم أو مكررة): ${r.skipped}" else "") +
                    "\n\nكل مادة تأخذ طلاب قسمها ومرحلتها ومجموعتها تلقائيًا، والمادة بلا مجموعة تأخذ كل مجموعات المرحلة.", textAlign = TextAlign.Start)
            },
            confirmButton = { TextButton(onClick = { rosterResult = null }) { Text("تم", color = Teal, fontWeight = FontWeight.Bold) } }
        )
    }
}
