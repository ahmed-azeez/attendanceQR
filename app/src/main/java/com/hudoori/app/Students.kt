package com.hudoori.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun StudentsPage(onSection: (Section) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<List<Importer.Row>?>(null) }
    var result by remember { mutableStateOf<ImportResult?>(null) }
    var openStudent by remember { mutableStateOf<Student?>(null) }
    var addNew by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val rows = withContext(Dispatchers.IO) { Importer.read(ctx, uri) }
                if (rows.isEmpty()) toast(ctx, "لم يُعثر على طلاب في الملف") else preview = rows
            } catch (e: Exception) { toast(ctx, e.message ?: "تعذّرت قراءة الملف") }
            busy = false
        }
    }
    val sections = Store.sections()
    val byDept = sections.groupBy { it.first.dept }
    val archived = Store.students.filter { !it.active }
    val found = if (query.isBlank()) emptyList() else Store.students.filter { it.name.contains(query.trim()) || it.no.contains(query.trim()) || it.id.contains(query.trim()) }.sortedArabic().take(40)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = NAV_SPACE + 10.dp)) {
            item {
                GradientHeader("الطلاب", "${Store.activeStudents.size} طالب في ${sections.size} شعبة · رمز QR ثابت لكل طالب طوال السنة",
                    trailing = { HeaderButton("＋ طالب") { addNew = true } }) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { picker.launch(arrayOf("*/*")) }, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Indigo)) { Text("📥 استيراد ملف Excel", fontWeight = FontWeight.ExtraBold) }
                        Button(onClick = { scope.exportFile(ctx, Exports.XLSX) { Exports.studentsXlsx(ctx, emptyList(), template = true) } }, shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.heightIn(min = 50.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.18f))) { Text("القالب", fontWeight = FontWeight.Bold) }
                    }
                }
                if (Store.students.isNotEmpty()) {
                    OutlinedTextField(query, { query = it }, placeholder = { Text("ابحث عن طالب بالاسم أو الرقم") }, singleLine = true, shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color.White, focusedContainerColor = Color.White))
                }
            }
            if (query.isNotBlank()) {
                if (found.isEmpty()) item { Text("لا توجد نتائج", color = Muted, modifier = Modifier.padding(20.dp)) }
                items(found, key = { "f" + it.id }) { st -> StudentRow(st) { openStudent = st } }
            } else {
                if (sections.isEmpty()) item {
                    EmptyState("🎓", "لم تُستورد قائمة الطلاب بعد",
                        "ملف Excel واحد يحتوي على:\nت • الاسم • القسم • المرحلة • المجموعة • الرقم الجامعي (اختياري)\nيقسّم التطبيق الطلاب تلقائيًا حسب القسم والمرحلة والمجموعة.",
                        "📥 استيراد ملف Excel") { picker.launch(arrayOf("*/*")) }
                }
                byDept.forEach { (dept, secs) ->
                    item(key = "d$dept") {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            SoftCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("🏛", fontSize = 20.sp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(dept, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Ink, modifier = Modifier.weight(1f))
                                    Pill("${secs.sumOf { it.second }} طالب", Indigo)
                                }
                                Spacer(Modifier.height(10.dp))
                                secs.forEach { (sec, n) ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(SoftIndigo).clickable { onSection(sec) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(sec.stage, fontWeight = FontWeight.Bold, color = Ink)
                                        Text(if (sec.grp.isNotBlank()) "  ·  مجموعة ${sec.grp}" else "  ·  بدون مجموعات", color = if (sec.grp.isNotBlank()) Violet else Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        Text("$n", fontWeight = FontWeight.ExtraBold, color = Indigo)
                                        Text("  ‹", color = Muted)
                                    }
                                }
                            }
                        }
                    }
                }
                if (archived.isNotEmpty()) item {
                    TextButton(onClick = { showArchived = !showArchived }, Modifier.padding(horizontal = 12.dp)) { Text((if (showArchived) "إخفاء" else "عرض") + " الطلاب المؤرشفين (${archived.size})", color = Muted) }
                }
                if (showArchived) items(archived.sortedArabic(), key = { "a" + it.id }) { st -> StudentRow(st) { openStudent = st } }
            }
        }
        BusyOverlay(busy)
    }
    preview?.let { rows -> ImportPreviewDialog(rows, onDismiss = { preview = null }) { preview = null; result = Store.importStudents(rows) } }
    result?.let { r -> ImportResultDialog(r) { result = null } }
    openStudent?.let { st -> StudentDialog(st) { openStudent = null } }
    if (addNew) StudentDialog(null) { addNew = false }
}

@Composable
fun StudentRow(st: Student, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Avatar(st.name, if (st.active) Indigo else Muted, 38.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(st.name, fontWeight = FontWeight.Bold, color = if (st.active) Ink else Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(st.section().label(), st.no).filter { it.isNotBlank() }.joinToString(" · ") + if (!st.active) " · مؤرشف" else "", fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) trailing()
    }
}

@Composable
private fun ImportPreviewDialog(rows: List<Importer.Row>, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val secs = rows.groupBy { Section(Canon.dept(it.dept), Canon.stage(it.stage), Canon.grp(it.grp)) }.toList()
        .sortedWith(compareBy({ it.first.dept }, { Canon.stageRank(it.first.stage) }, { it.first.grp }))
    val bad = rows.count { it.dept.isBlank() || it.stage.isBlank() }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("معاينة الملف", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${rows.size} طالب في ${secs.count { it.first.dept.isNotBlank() && it.first.stage.isNotBlank() }} شعبة:", fontWeight = FontWeight.Bold)
                secs.filter { it.first.dept.isNotBlank() && it.first.stage.isNotBlank() }.forEach { (sec, list) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SoftIndigo).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(sec.label(), fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text("${list.size}", fontWeight = FontWeight.ExtraBold, color = Indigo)
                    }
                }
                if (bad > 0) Text("⚠ $bad صف بلا قسم أو مرحلة سيُتخطّى.", color = AbsentC, fontSize = 13.sp)
                Text("الطالب الموجود مسبقًا (بنفس الرقم الجامعي أو الاسم والقسم والمرحلة) يُحدَّث فقط ويبقى رمز QR الخاص به كما هو.", fontSize = 12.sp, color = Muted)
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("استيراد", fontWeight = FontWeight.ExtraBold, color = Indigo) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } })
}

@Composable
private fun ImportResultDialog(r: ImportResult, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("تم الاستيراد ✓", fontWeight = FontWeight.ExtraBold, color = PresentC) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ResultLine("طلاب جدد", r.added, PresentC)
                ResultLine("نُقلوا إلى مجموعة/مرحلة أخرى", r.moved, Violet)
                ResultLine("تحديث بيانات", r.updated, ExcusedC)
                ResultLine("بدون تغيير", r.unchanged, Muted)
                ResultLine("صفوف متخطاة (ناقصة أو مكررة)", r.skipped, AbsentC)
                if (r.generated > 0) Text("أُعطي ${r.generated} طالبًا رقمًا تلقائيًا (لعدم وجود الرقم الجامعي). هذا الرقم هو رمز QR الثابت.", fontSize = 12.sp, color = Muted)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تم", fontWeight = FontWeight.ExtraBold, color = Indigo) } })
}

@Composable
private fun ResultLine(k: String, v: Int, c: Color) {
    Row(Modifier.fillMaxWidth()) { Text(k, modifier = Modifier.weight(1f)); Text("$v", fontWeight = FontWeight.ExtraBold, color = c) }
}

/** One section: its students, QR export, and moving students to another group (the QR stays the same). */
@Composable
fun SectionScreen(sec: Section, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = Store.studentsOf(sec)
    var selecting by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var moveOpen by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    var openStudent by remember { mutableStateOf<Student?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(list.size) { if (list.isEmpty()) onBack() }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 110.dp)) {
            item {
                GradientHeader(sec.short().ifBlank { sec.stage }, "${list.size} طالب · ${Store.subjects.count { it.dept == sec.dept && it.stage == sec.stage && (it.grp.isEmpty() || it.grp == sec.grp) }} مادة",
                    top = sec.dept, onBack = onBack, trailing = { HeaderButton(if (selecting) "إلغاء التحديد" else "تحديد ونقل") { selecting = !selecting; selected.clear() } }) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { exportOpen = true }, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Indigo)) { Text("🔳 تصدير QR والقائمة", fontWeight = FontWeight.ExtraBold) }
                    }
                }
                if (selecting) Text("اختر الطلاب ثم اضغط «نقل». رمز QR لكل طالب يبقى كما هو.", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                else Spacer(Modifier.height(8.dp))
            }
            items(list, key = { it.id }) { st ->
                val on = st.id in selected
                StudentRow(st, trailing = if (selecting) ({ Checkbox(on, { if (it) selected.add(st.id) else selected.remove(st.id) }) }) else null) {
                    if (selecting) { if (on) selected.remove(st.id) else selected.add(st.id) } else openStudent = st
                }
            }
        }
        if (selecting) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.White).navigationBarsPadding().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${selected.size} محدد", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            SecondaryButton("تحديد الكل") { selected.clear(); selected.addAll(list.map { it.id }) }
            PrimaryButton("نقل ←", enabled = selected.isNotEmpty()) { moveOpen = true }
        }
        BusyOverlay(busy)
    }
    if (moveOpen) MoveDialog(sec, selected.size, onDismiss = { moveOpen = false }) { target ->
        selected.forEach { Store.move(it, target) }
        toast(ctx, "نُقل ${selected.size} طالب إلى ${target.label()}")
        moveOpen = false; selecting = false; selected.clear()
    }
    if (exportOpen) ActionsDialog(sec.label(), listOf<Pair<String, () -> Unit>>(
        "🔳 بطاقات QR للطباعة (PDF)" to { scope.exportFile(ctx, Exports.PDF, { busy = it }) { Exports.qrPdf(ctx, sec.label(), list) } },
        "🖼 صور QR للطلاب (ZIP)" to { scope.exportFile(ctx, Exports.ZIP, { busy = it }) { Exports.qrZip(ctx, sec.label(), list) } },
        "📊 قائمة الطلاب (Excel)" to { scope.exportFile(ctx, Exports.XLSX, { busy = it }) { Exports.studentsXlsx(ctx, list) } }
    )) { exportOpen = false }
    openStudent?.let { st -> StudentDialog(st) { openStudent = null } }
}

/** Target section for moving students: same department and stage by default, any section allowed. */
@Composable
private fun MoveDialog(from: Section, count: Int, onDismiss: () -> Unit, onMove: (Section) -> Unit) {
    var dept by remember { mutableStateOf(from.dept) }
    var stage by remember { mutableStateOf(from.stage) }
    var grp by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("نقل $count طالب", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("من: ${from.label()}", color = Muted, fontSize = 13.sp)
                SuggestField("القسم", dept, Store.depts()) { dept = it }
                SuggestField("المرحلة", stage, Store.stages(dept)) { stage = it }
                SuggestField("المجموعة الجديدة (فارغة = بدون مجموعة)", grp, Store.groups(Canon.dept(dept), Canon.stage(stage)) + listOf("A", "B", "C", "D")) { grp = it }
                Text("رمز QR يبقى كما هو. المحاضرات السابقة تحتفظ بحضور الطالب في مجموعته القديمة.", fontSize = 12.sp, color = Muted)
            }
        },
        confirmButton = {
            val target = Section(Canon.dept(dept), Canon.stage(stage), Canon.grp(grp))
            TextButton(enabled = target.dept.isNotBlank() && target.stage.isNotBlank() && target != from, onClick = { onMove(target) }) { Text("نقل", fontWeight = FontWeight.ExtraBold, color = Indigo) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } })
}

/** Student card: QR, details (editing the group = moving, QR unchanged), attendance per subject, archive / delete. */
@Composable
fun StudentDialog(st: Student?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(st == null) }
    var name by remember { mutableStateOf(st?.name ?: "") }
    var no by remember { mutableStateOf(st?.no ?: "") }
    var phone by remember { mutableStateOf(st?.phone ?: "") }
    var dept by remember { mutableStateOf(st?.dept ?: "") }
    var stage by remember { mutableStateOf(st?.stage ?: "") }
    var grp by remember { mutableStateOf(st?.grp ?: "") }
    var err by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val qr = remember(st?.id) { st?.let { Exports.qrBitmap(Store.qrContent(it), 360).asImageBitmap() } }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (st == null) "طالب جديد" else if (editing) "تعديل بيانات الطالب" else st.name, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (st != null && !editing) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (qr != null) Image(qr, "QR", Modifier.size(190.dp).clip(RoundedCornerShape(16.dp)).background(Color.White))
                        Text("رمز ثابت: ${st.id}", color = Indigo, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(st.section().label(), color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                        if (st.no.isNotBlank()) Text("الرقم الجامعي: ${st.no}", fontSize = 13.sp)
                        if (st.phone.isNotBlank()) Text("الهاتف: ${st.phone}", fontSize = 13.sp)
                        if (!st.active) Pill("مؤرشف", Muted)
                    }
                    val per = Store.subjects.mapNotNull { sub -> Store.stats(sub.id)[st.id]?.let { sub to it } }.filter { it.second.lectures > 0 }
                    if (per.isNotEmpty()) {
                        Text("الحضور حسب المادة", fontWeight = FontWeight.Bold)
                        per.forEach { (sub, x) ->
                            val lv = Store.level(x.absent)
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SoftIndigo).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(sub.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text("حضور ${x.attended} · غياب ${x.absent} · بعذر/مجاز ${x.excused + x.leave}", fontSize = 11.sp, color = Muted)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(x.pct?.let { "$it%" } ?: "—", fontWeight = FontWeight.ExtraBold)
                                    if (lv > 0) Text(LEVEL_LABELS[lv], color = levelColor(lv), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("مشاركة QR", Modifier.weight(1f)) { scope.exportFile(ctx, Exports.PNG) { Exports.qrPng(ctx, st) } }
                        SecondaryButton("تعديل / نقل", Modifier.weight(1f)) { editing = true }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { Store.setActive(st.id, !st.active); onDismiss() }, Modifier.weight(1f)) { Text(if (st.active) "أرشفة" else "إعادة تفعيل", color = LateC) }
                        TextButton(onClick = { confirmDelete = true }, Modifier.weight(1f)) { Text("حذف", color = AbsentC) }
                    }
                } else {
                    OutlinedTextField(name, { name = it }, label = { Text("الاسم *") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    SuggestField("القسم *", dept, Store.depts()) { dept = it }
                    SuggestField("المرحلة *", stage, Store.stages(Canon.dept(dept)).ifEmpty { listOf("المرحلة الأولى", "المرحلة الثانية") }) { stage = it }
                    SuggestField("المجموعة (فارغة = بدون مجموعة)", grp, Store.groups(Canon.dept(dept), Canon.stage(stage))) { grp = it }
                    OutlinedTextField(no, { no = it }, label = { Text("الرقم الجامعي (اختياري)") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(phone, { phone = it }, label = { Text("رقم الهاتف (اختياري)") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    if (st != null) Text("تغيير المجموعة أو المرحلة ينقل الطالب، ويبقى رمز QR (${st.id}) كما هو.", fontSize = 12.sp, color = Muted)
                    err?.let { Text(it, color = AbsentC, fontSize = 13.sp) }
                }
            }
        },
        confirmButton = {
            if (editing) TextButton(onClick = {
                val e = Store.saveStudent(Student(st?.id ?: "", name, dept, stage, grp, no, phone, st?.active ?: true), st == null)
                if (e == null) onDismiss() else err = e
            }) { Text("حفظ", fontWeight = FontWeight.ExtraBold, color = Indigo) }
            else TextButton(onClick = onDismiss) { Text("إغلاق") }
        },
        dismissButton = { if (editing && st != null) TextButton(onClick = { editing = false }) { Text("رجوع") } else if (editing) TextButton(onClick = onDismiss) { Text("إلغاء") } })
    if (confirmDelete && st != null) ConfirmDialog("حذف الطالب؟",
        if (Store.hasRecords(st.id)) "للطالب سجلات حضور سابقة ستُحذف أيضًا. الأفضل «أرشفة» لإخفائه مع الاحتفاظ بالسجلات." else "سيُحذف «${st.name}» نهائيًا.",
        "حذف نهائي", onDismiss = { confirmDelete = false }) { Store.deleteStudent(st.id); onDismiss() }
}
