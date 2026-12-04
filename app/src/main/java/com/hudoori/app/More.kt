package com.hudoori.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val APP_VERSION = "1.2"

@Composable
fun MorePage() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var restoreText by remember { mutableStateOf<String?>(null) }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val t = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() }
            if (t.isNullOrBlank()) toast(ctx, "تعذّرت قراءة الملف") else restoreText = t
        }
    }
    val warnings = Store.warnings()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = NAV_SPACE + 10.dp)) {
            GradientHeader("المزيد", "التقارير · رموز QR · النسخ الاحتياطي · الإعدادات")
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                MoreGroup("📊 التقارير") {
                    MoreItem("⚠", "الإنذارات والغيابات", "${warnings.size} حالة · PDF أو Excel") { dialog = "warn" }
                    MoreItem("📘", "سجل الحضور لمادة", "سجل كامل لكل المحاضرات") { dialog = "register" }
                    MoreItem("🎓", "قائمة كل الطلاب (Excel)", "مع الرمز الثابت والشعبة") {
                        scope.exportFile(ctx, Exports.XLSX, { busy = it }) { Exports.studentsXlsx(ctx, Store.activeStudents.sortedWith(compareBy({ it.dept }, { Canon.stageRank(it.stage) }, { it.grp })).let { l -> l.groupBy { it.section() }.values.flatMap { it.sortedArabic() } }) }
                    }
                }
                MoreGroup("🔳 رموز QR") {
                    MoreItem("🖨", "بطاقات QR لشعبة (PDF)", "8 بطاقات في كل صفحة A4") { dialog = "qrpdf" }
                    MoreItem("🖼", "صور QR لشعبة (ZIP)", "صورة PNG لكل طالب") { dialog = "qrzip" }
                    MoreItem("📚", "بطاقات QR لكل الطلاب (PDF)", "${Store.activeStudents.size} بطاقة مرتبة حسب الشعبة") {
                        val all = Store.sections().flatMap { Store.studentsOf(it.first) }
                        if (all.isEmpty()) toast(ctx, "لا يوجد طلاب") else scope.exportFile(ctx, Exports.PDF, { busy = it }) { Exports.qrPdf(ctx, "كل الطلاب", all) }
                    }
                }
                MoreGroup("💾 النسخ الاحتياطي") {
                    MoreItem("⬆", "تصدير نسخة احتياطية", "ملف واحد فيه الطلاب والمواد والحضور") {
                        scope.exportFile(ctx, Exports.JSON, { busy = it }) {
                            Exports.out(ctx, "hudoori-backup-${today()}.json").apply { writeText(Store.toJson().toString()) }
                        }
                    }
                    MoreItem("⬇", "استعادة نسخة احتياطية", "تستبدل البيانات الحالية") { restorePicker.launch(arrayOf("*/*")) }
                }
                MoreGroup("⚙ الإعدادات") { SettingsBlock() }
                MoreGroup("ℹ حول التطبيق") {
                    Text("حضوري $APP_VERSION — تسجيل الحضور برمز QR يعمل دون إنترنت. كل البيانات محفوظة على هذا الهاتف فقط؛ صدّر نسخة احتياطية بانتظام.", fontSize = 13.sp, color = Muted)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { dialog = "wipe" }) { Text("🗑 مسح كل البيانات", color = AbsentC, fontWeight = FontWeight.Bold) }
                }
            }
        }
        BusyOverlay(busy)
    }
    when (dialog) {
        "warn" -> ActionsDialog("تقرير الإنذارات", listOf<Pair<String, () -> Unit>>(
            "📄 PDF" to { scope.exportFile(ctx, Exports.PDF, { busy = it }) { Exports.warningsPdf(ctx, warnings) } },
            "📊 Excel" to { scope.exportFile(ctx, Exports.XLSX, { busy = it }) { Exports.warningsXlsx(ctx, warnings) } }
        )) { dialog = null }
        "register" -> ActionsDialog("اختر المادة", Store.subjects.flatMap { sub ->
            listOf<Pair<String, () -> Unit>>(
                "📊 ${sub.name} — Excel" to { scope.exportFile(ctx, Exports.XLSX, { busy = it }) { Exports.registerXlsx(ctx, sub) } },
                "📄 ${sub.name} — PDF" to { scope.exportFile(ctx, Exports.PDF, { busy = it }) { Exports.registerPdf(ctx, sub) } })
        }.ifEmpty { listOf<Pair<String, () -> Unit>>("لا توجد مواد بعد" to {}) }) { dialog = null }
        "qrpdf", "qrzip" -> {
            val pdf = dialog == "qrpdf"
            ActionsDialog("اختر الشعبة", Store.sections().map { (sec, n) ->
                val f: () -> Unit = {
                    val list = Store.studentsOf(sec)
                    if (pdf) scope.exportFile(ctx, Exports.PDF, { busy = it }) { Exports.qrPdf(ctx, sec.label(), list) }
                    else scope.exportFile(ctx, Exports.ZIP, { busy = it }) { Exports.qrZip(ctx, sec.label(), list) }
                }
                "${sec.label()} ($n)" to f
            }.ifEmpty { listOf<Pair<String, () -> Unit>>("استورد الطلاب أولًا" to {}) }) { dialog = null }
        }
        "wipe" -> ConfirmDialog("مسح كل البيانات؟", "سيُحذف كل الطلاب والمواد وسجلات الحضور من هذا الهاتف. لا يمكن التراجع؛ صدّر نسخة احتياطية أولًا.", "مسح نهائي",
            onDismiss = { dialog = null }) { Store.wipe(); dialog = null; toast(ctx, "تم مسح البيانات") }
    }
    restoreText?.let { t ->
        ConfirmDialog("استعادة النسخة؟", "ستُستبدل كل البيانات الحالية بمحتوى الملف.", "استعادة", danger = false, onDismiss = { restoreText = null }) {
            val e = Store.restore(t)
            toast(ctx, e ?: "تمت الاستعادة ✓ — ${Store.students.size} طالب، ${Store.subjects.size} مادة")
            restoreText = null
        }
    }
}

@Composable
private fun MoreGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(title, fontWeight = FontWeight.ExtraBold, color = Ink, fontSize = 15.sp, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        SoftCard(pad = 8.dp) { content() }
    }
}

@Composable
private fun MoreItem(icon: String, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(SoftIndigo), contentAlignment = Alignment.Center) { Text(icon, fontSize = 18.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, color = Ink)
            Text(sub, fontSize = 12.sp, color = Muted)
        }
        Text("‹", color = Muted, fontSize = 18.sp)
    }
}

@Composable
private fun SettingsBlock() {
    val ctx = LocalContext.current
    val s = Store.settings
    var inst by remember { mutableStateOf(s.institution) }
    var teacher by remember { mutableStateOf(s.teacher) }
    var notice by remember { mutableStateOf(s.notice.toString()) }
    var warn by remember { mutableStateOf(s.warn.toString()) }
    var critical by remember { mutableStateOf(s.critical.toString()) }
    var beep by remember { mutableStateOf(s.beep) }
    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(inst, { inst = it }, label = { Text("اسم المؤسسة (يظهر على بطاقات QR والتقارير)") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(teacher, { teacher = it }, label = { Text("اسم التدريسي") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
        Text("حدود الإنذار (عدد الغيابات بلا عذر في المادة)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SuggestField("تنبيه", notice, emptyList(), Modifier.weight(1f), keyboard = KeyboardType.Number) { notice = it.filter(Char::isDigit) }
            SuggestField("إنذار أولي", warn, emptyList(), Modifier.weight(1f), keyboard = KeyboardType.Number) { warn = it.filter(Char::isDigit) }
            SuggestField("إنذار نهائي", critical, emptyList(), Modifier.weight(1f), keyboard = KeyboardType.Number) { critical = it.filter(Char::isDigit) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("صوت عند المسح", modifier = Modifier.weight(1f))
            Switch(beep, { beep = it })
        }
        PrimaryButton("حفظ الإعدادات", Modifier.fillMaxWidth()) {
            val n = notice.toIntOrNull() ?: 0; val w = warn.toIntOrNull() ?: 0; val c = critical.toIntOrNull() ?: 0
            if (n < 1 || w <= n || c <= w) toast(ctx, "يجب أن تكون الحدود تصاعدية: تنبيه < إنذار أولي < إنذار نهائي")
            else { Store.updateSettings(s.copy(institution = inst.trim(), teacher = teacher.trim(), notice = n, warn = w, critical = c, beep = beep)); toast(ctx, "تم الحفظ ✓") }
        }
    }
}
