package com.hudoori.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val SEMESTERS = listOf("" to "—", "الفصل الأول" to "الفصل الأول", "الفصل الثاني" to "الفصل الثاني", "سنوي" to "سنوي (فصلان)")

@Composable
fun SubjectsPage(onOpen: (String) -> Unit) {
    var dept by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    val depts = Store.subjects.map { it.dept }.distinct().sortedWith { a, b -> arCompare(a, b) }
    val list = Store.subjects.filter { dept.isEmpty() || it.dept == dept }
        .sortedWith(compareBy<Subject>({ it.dept }, { Canon.stageRank(it.stage) }, { it.grp }).thenComparator { a, b -> arCompare(a.name, b.name) })
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = NAV_SPACE + 60.dp)) {
            item {
                GradientHeader("المواد", "${Store.subjects.size} مادة — كل مادة تعرض طلاب شعبتها فقط")
                if (depts.size > 1) { Spacer(Modifier.height(14.dp)); ChipRow(listOf("" to "كل الأقسام") + depts.map { it to it }, dept) { dept = it } }
                Spacer(Modifier.height(8.dp))
            }
            if (list.isEmpty()) item {
                EmptyState("📘", "لا توجد مواد بعد", if (Store.activeStudents.isEmpty()) "استورد ملف الطلاب أولًا من صفحة «الطلاب»، ثم أضف المواد." else "أضف مادة واختر قسمها ومرحلتها ومجموعتها.",
                    "＋ مادة جديدة") { showAdd = true }
            }
            items(list, key = { it.id }) { s -> Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { SubjectCard(s) { onOpen(s.id) } } }
        }
        if (Store.subjects.isNotEmpty()) ExtendedFloatingActionButton(
            onClick = { showAdd = true }, containerColor = Indigo, contentColor = Color.White, shape = RoundedCornerShape(18.dp),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = NAV_SPACE + 6.dp)
        ) { Text("＋ مادة جديدة", fontWeight = FontWeight.Bold) }
    }
    if (showAdd) SubjectDialog(null, onDismiss = { showAdd = false }) { id -> showAdd = false; onOpen(id) }
}

@Composable
fun SubjectCard(s: Subject, onClick: () -> Unit) {
    val n = Store.studentsOf(s).size
    val lecs = Store.lecturesOf(s.id).size
    val pct = Store.subjectPct(s.id)
    SoftCard(onClick = onClick, pad = 0.dp) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Indigo, Violet))))
            Column(Modifier.weight(1f).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.name, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (pct != null) Pill("$pct%", if (pct >= 75) PresentC else if (pct >= 50) LateC else AbsentC)
                }
                Spacer(Modifier.height(4.dp))
                Text(s.place(), fontSize = 13.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (s.teacher.isNotBlank() || s.semester.isNotBlank()) Text(listOf(s.teacher, s.semester).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 12.sp, color = Muted, maxLines = 1)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("👥 $n طالب", Indigo, bold = false)
                    Pill("🗓 $lecs محاضرة" + if (s.planned > 0) " من ${s.planned}" else "", Violet, bold = false)
                }
            }
        }
    }
}

/** Add / edit a subject. Department, stage and group (or «لا توجد مجموعة») are required. */
@Composable
fun SubjectDialog(edit: Subject?, onDismiss: () -> Unit, onSaved: (String) -> Unit) {
    var name by remember { mutableStateOf(edit?.name ?: "") }
    var dept by remember { mutableStateOf(edit?.dept ?: "") }
    var stage by remember { mutableStateOf(edit?.stage ?: "") }
    var grp by remember { mutableStateOf(edit?.grp ?: "") }
    var grpChosen by remember { mutableStateOf(edit != null) }
    var teacher by remember { mutableStateOf(edit?.teacher ?: Store.settings.teacher) }
    var semester by remember { mutableStateOf(edit?.semester ?: "") }
    var room by remember { mutableStateOf(edit?.room ?: "") }
    var planned by remember { mutableStateOf(edit?.planned?.takeIf { it > 0 }?.toString() ?: "") }
    var tried by remember { mutableStateOf(false) }
    val depts = Store.depts()
    val stages = if (dept.isBlank()) emptyList() else Store.stages(dept)
    val groups = if (dept.isBlank() || stage.isBlank()) emptyList() else Store.groups(dept, stage)
    // a stage with one section only: «لا توجد مجموعة» is chosen automatically
    LaunchedEffect(dept, stage, groups.size) { if (dept.isNotBlank() && stage.isNotBlank() && groups.isEmpty()) { grp = ""; grpChosen = true } }
    val preview = if (dept.isNotBlank() && stage.isNotBlank() && grpChosen) Store.activeStudents.count { it.dept == dept && it.stage == stage && (grp.isEmpty() || it.grp == grp) } else null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (edit == null) "مادة جديدة" else "تعديل المادة", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("اسم المادة *") }, singleLine = true, isError = tried && name.isBlank(), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                if (depts.isEmpty()) {
                    Text("لا يوجد طلاب بعد — استورد ملف الطلاب أولًا ليظهر القسم والمرحلة والمجموعة.", color = AbsentC, fontSize = 12.sp)
                    SuggestField("القسم *", dept, emptyList(), isError = tried && dept.isBlank()) { dept = it; stage = ""; grpChosen = false }
                    SuggestField("المرحلة *", stage, listOf("المرحلة الأولى", "المرحلة الثانية", "المرحلة الثالثة", "المرحلة الرابعة"), isError = tried && stage.isBlank()) { stage = it; grpChosen = false }
                    SuggestField("المجموعة (فارغة = لا توجد مجموعة)", grp, listOf("A", "B", "C", "D")) { grp = it; grpChosen = true }
                } else {
                    DropdownField("القسم *", dept, depts.map { it to it }, isError = tried && dept.isBlank()) { if (it != dept) { dept = it; stage = ""; grp = ""; grpChosen = false } }
                    DropdownField("المرحلة *", stage, stages.map { it to it }, isError = tried && stage.isBlank(), enabled = dept.isNotBlank()) { if (it != stage) { stage = it; grp = ""; grpChosen = false } }
                    val gOpts = if (groups.isEmpty()) listOf("" to "لا توجد مجموعة") else groups.map { it to "مجموعة $it" } + ("" to "كل المجموعات (المرحلة كاملة)")
                    DropdownField("المجموعة *", if (grpChosen) grp else "__none__", gOpts, isError = tried && !grpChosen, enabled = stage.isNotBlank()) { grp = it; grpChosen = true }
                }
                if (preview != null) Text("👥 ستظهر $preview طالب في هذه المادة", color = Indigo, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                OutlinedTextField(teacher, { teacher = it }, label = { Text("اسم الأستاذ") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                DropdownField("الفصل الدراسي", semester, SEMESTERS) { semester = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(room, { room = it }, label = { Text("القاعة") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
                    OutlinedTextField(planned, { v -> planned = v.filter { it.isDigit() }.take(3) }, label = { Text("المحاضرات المخطّطة") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                tried = true
                if (name.isNotBlank() && dept.isNotBlank() && stage.isNotBlank() && grpChosen) {
                    val sub = Subject(edit?.id ?: "", name, dept, stage, grp, teacher.trim(), semester, room.trim(), planned.toIntOrNull() ?: 0, edit?.createdAt ?: System.currentTimeMillis())
                    onSaved(Store.saveSubject(sub, edit == null))
                }
            }) { Text("حفظ", fontWeight = FontWeight.ExtraBold, color = Indigo) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun SubjectScreen(id: String, onBack: () -> Unit, onLecture: (String, Boolean) -> Unit) {
    val s = Store.subject(id) ?: run { LaunchedEffect(Unit) { onBack() }; return }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("lectures") }
    var showEdit by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val lecs = Store.lecturesOf(id).reversed()
    val stats = remember(Store.lectures, Store.students, id) { Store.stats(id) }
    val members = stats.keys.mapNotNull { Store.student(it) }.sortedArabic()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                GradientHeader(s.name, s.place(), top = listOf(s.teacher, s.semester, s.room).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "مادة" }, onBack = onBack,
                    trailing = { HeaderButton("تعديل") { showEdit = true } }) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { onLecture(Store.newLecture(id), true) }, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Indigo)) { Text("⌖ محاضرة جديدة ومسح", fontWeight = FontWeight.ExtraBold) }
                        Button(onClick = { showExport = true }, shape = RoundedCornerShape(16.dp), modifier = Modifier.heightIn(min = 50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.18f))) { Text("تصدير", fontWeight = FontWeight.Bold) }
                    }
                }
                Spacer(Modifier.height(14.dp))
                ChipRow(listOf("lectures" to "المحاضرات (${lecs.size})", "students" to "الطلاب (${members.size})"), tab) { tab = it }
                Spacer(Modifier.height(6.dp))
            }
            if (tab == "lectures") {
                if (lecs.isEmpty()) item { EmptyState("🗓", "لا توجد محاضرات بعد", "اضغط «محاضرة جديدة ومسح» لبدء تسجيل الحضور.") }
                items(lecs, key = { it.id }) { l ->
                    val c = Store.counts(l)
                    val att = (c["present"] ?: 0) + (c["late"] ?: 0)
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        SoftCard(onClick = { onLecture(l.id, false) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(SoftIndigo), contentAlignment = Alignment.Center) {
                                    Text("${l.number}", color = Indigo, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(l.title + if (l.locked) "  🔒" else "", fontWeight = FontWeight.Bold, color = Ink)
                                    Text("${dayName(l.date)} ${l.date} · ${l.time}", fontSize = 12.sp, color = Muted)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("$att / ${l.members.size}", fontWeight = FontWeight.ExtraBold, color = PresentC)
                                    if ((c["absent"] ?: 0) > 0) Text("غائب ${c["absent"]}", fontSize = 11.sp, color = AbsentC)
                                }
                            }
                        }
                    }
                }
            } else {
                if (members.isEmpty()) item { EmptyState("🎓", "لا يوجد طلاب في هذه الشعبة", "تحقق من القسم والمرحلة والمجموعة، أو استورد ملف الطلاب.") }
                items(members, key = { it.id }) { st ->
                    val x = stats[st.id]!!
                    val lv = Store.level(x.absent)
                    val left = !s.matches(st)
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Avatar(st.name, levelColor(lv), 38.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(st.name, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((if (left) "منقول: ${st.section().short()} · " else "") + "حضور ${x.attended} · غياب ${x.absent}" + (if (x.excused + x.leave > 0) " · بعذر/مجاز ${x.excused + x.leave}" else ""),
                                fontSize = 12.sp, color = if (left) LateC else Muted, maxLines = 1)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(x.pct?.let { "$it%" } ?: "—", fontWeight = FontWeight.ExtraBold, color = Ink)
                            if (lv > 0) Pill(LEVEL_LABELS[lv], levelColor(lv))
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(18.dp))
                TextButton(onClick = { confirmDelete = true }, Modifier.fillMaxWidth()) { Text("حذف المادة", color = AbsentC) }
            }
        }
        BusyOverlay(busy)
    }
    if (showEdit) SubjectDialog(s, onDismiss = { showEdit = false }) { showEdit = false }
    if (showExport) ActionsDialog("تصدير — ${s.name}", listOf<Pair<String, () -> Unit>>(
        "📊 سجل الحضور الكامل (Excel)" to { scope.exportFile(ctx, Exports.XLSX, { busy = it }) { Exports.registerXlsx(ctx, s) } },
        "📄 ملخص الحضور والإنذارات (PDF)" to { scope.exportFile(ctx, Exports.PDF, { busy = it }) { Exports.registerPdf(ctx, s) } },
        "🔳 بطاقات QR للطباعة (PDF)" to { scope.exportFile(ctx, Exports.PDF, { busy = it }) { Exports.qrPdf(ctx, s.name, Store.studentsOf(s)) } },
        "🖼 صور QR للطلاب (ZIP)" to { scope.exportFile(ctx, Exports.ZIP, { busy = it }) { Exports.qrZip(ctx, s.name, Store.studentsOf(s)) } }
    )) { showExport = false }
    if (confirmDelete) ConfirmDialog("حذف المادة؟", "ستُحذف «${s.name}» وكل محاضراتها وسجلات حضورها. الطلاب لا يُحذفون.", "حذف", onDismiss = { confirmDelete = false }) {
        Store.deleteSubject(id); onBack()
    }
}
