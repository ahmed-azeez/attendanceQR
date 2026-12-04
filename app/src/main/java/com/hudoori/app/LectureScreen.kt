package com.hudoori.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun LectureScreen(id: String, startScan: Boolean, onBack: () -> Unit) {
    val l = Store.lecture(id) ?: run { LaunchedEffect(Unit) { onBack() }; return }
    val s = Store.subject(l.subjectId) ?: run { LaunchedEffect(Unit) { onBack() }; return }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(id) { Store.refreshMembers(id) }
    var scanning by remember { mutableStateOf(startScan && !l.locked) }
    var late by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val c = Store.counts(l)
    val total = l.members.size
    val att = (c["present"] ?: 0) + (c["late"] ?: 0)
    val all = Store.membersOf(l)
    val shown = all.filter { st ->
        val stt = Store.statusOf(l, st.id)
        (query.isBlank() || st.name.contains(query.trim()) || st.no.contains(query.trim()) || st.id.contains(query.trim())) &&
            when (filter) { "in" -> stt == "present" || stt == "late"; "out" -> stt == "absent"; "other" -> stt == "excused" || stt == "leave"; else -> true }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
            item {
                GradientHeader(l.title + if (l.locked) " 🔒" else "", "${s.name} · ${dayName(l.date)} ${l.date} · ${l.time}", top = s.place(), onBack = onBack,
                    ) {
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$att", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
                        Text(" / $total حاضر", color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp, modifier = Modifier.padding(bottom = 8.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { if (total == 0) 0f else att / total.toFloat() }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = Amber, trackColor = Color.White.copy(alpha = 0.22f))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("present", "late", "absent", "excused", "leave").forEach { k ->
                            val n = c[k] ?: 0
                            if (n > 0 || k == "absent" || k == "present") Text("${STATUS_LABELS[k]} $n", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(statusColor(k).copy(alpha = 0.55f)).padding(horizontal = 9.dp, vertical = 4.dp))
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp)) {
                    if (l.locked) Text("🔒 المحاضرة مقفلة — افتحها من «خيارات» لتعديل الحضور.", color = LateC, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    else if (scanning) {
                        ScannerPanel(id, late)
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (late) LateC.copy(alpha = 0.12f) else Color.White).clickable { late = !late }.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Switch(late, { late = it }, colors = SwitchDefaults.colors(checkedTrackColor = LateC))
                                Spacer(Modifier.width(8.dp))
                                Text(if (late) "المسح يسجّل «متأخر»" else "تسجيل المتأخرين", fontWeight = FontWeight.SemiBold, color = if (late) LateC else Ink, fontSize = 13.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            PrimaryButton("⏹ إنهاء المسح", color = AbsentC) { scanning = false }
                        }
                    } else PrimaryButton("⌖ فتح الكاميرا ومسح الحضور", Modifier.fillMaxWidth()) { scanning = true }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(query, { query = it }, placeholder = { Text("بحث بالاسم أو الرقم") }, singleLine = true, shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color.White, focusedContainerColor = Color.White))
                }
                Spacer(Modifier.height(10.dp))
                ChipRow(listOf("" to "الكل ($total)", "in" to "الحاضرون ($att)", "out" to "الغائبون (${c["absent"] ?: 0})", "other" to "بعذر/مجاز (${(c["excused"] ?: 0) + (c["leave"] ?: 0)})"), filter) { filter = it }
                Text("اضغط على الطالب للتبديل بين حاضر وغائب، أو اختر الحالة من القائمة ▾", fontSize = 11.sp, color = Muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            }
            if (all.isEmpty()) item { EmptyState("🎓", "لا يوجد طلاب في هذه المحاضرة", "طلاب المادة يأتون من شعبتها: ${s.place()}") }
            studentRows(shown, l)
        }
        // thumb bar: share the attendance list in one tap, options next to it
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .shadow(16.dp, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color.White)
            .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { exportOpen = true }, modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Color.White)) {
                Text("📤  مشاركة قائمة الحضور ($att)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            OutlinedButton(onClick = { menu = true }, modifier = Modifier.height(54.dp), shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Indigo)) {
                Text("⋯ خيارات", color = Indigo, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
        BusyOverlay(busy)
    }
    if (menu) ActionsDialog(l.title, listOf<Pair<String, () -> Unit>>(
        "✏️ تعديل العنوان والتاريخ" to { rename = true },
        (if (l.locked) "🔓 فتح المحاضرة للتعديل" else "🔒 قفل المحاضرة (منع التعديل)") to { Store.setLocked(id, !l.locked); if (!l.locked) scanning = false },
        "📄 الحاضرون فقط (PDF)" to { scope.exportFile(ctx, Exports.PDF, { busy = it }) { Exports.attendeesPdf(ctx, s, l) } },
        "📝 الحاضرون فقط (Word)" to { scope.exportFile(ctx, Exports.DOCX, { busy = it }) { Exports.attendeesDocx(ctx, s, l) } },
        "📄 تقرير المحاضرة كاملًا (PDF)" to { scope.exportFile(ctx, Exports.PDF, { busy = it }) { Exports.lecturePdf(ctx, s, l) } },
        "📊 كشف المحاضرة (Excel)" to { scope.exportFile(ctx, Exports.XLSX, { busy = it }) { Exports.lectureXlsx(ctx, s, l) } },
        "🗑 حذف المحاضرة" to { confirmDelete = true }
    )) { menu = false }
    if (exportOpen) ActionsDialog("مشاركة قائمة الحضور — $att طالب", listOf<Pair<String, () -> Unit>>(
        "📄 PDF — قائمة الحاضرين" to { scope.exportFile(ctx, Exports.PDF, { busy = it }) { Exports.attendeesPdf(ctx, s, l) } },
        "📝 Word — قائمة الحاضرين" to { scope.exportFile(ctx, Exports.DOCX, { busy = it }) { Exports.attendeesDocx(ctx, s, l) } },
        "📄 PDF — كل الطلاب مع حالاتهم" to { scope.exportFile(ctx, Exports.PDF, { busy = it }) { Exports.lecturePdf(ctx, s, l) } },
        "📊 Excel — كل الطلاب مع حالاتهم" to { scope.exportFile(ctx, Exports.XLSX, { busy = it }) { Exports.lectureXlsx(ctx, s, l) } }
    )) { exportOpen = false }
    if (rename) RenameLectureDialog(l, onDismiss = { rename = false })
    if (confirmDelete) ConfirmDialog("حذف المحاضرة؟", "سيُحذف حضور «${l.title}» نهائيًا.", "حذف", onDismiss = { confirmDelete = false }) { Store.deleteLecture(id); onBack() }
}

private fun androidx.compose.foundation.lazy.LazyListScope.studentRows(list: List<Student>, l: Lecture) {
    items(list, key = { it.id }) { st ->
        val stt = Store.statusOf(l, st.id)
        val col = statusColor(stt)
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)
                .clickable(enabled = !l.locked) { Store.toggle(l.id, st.id) }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(4.dp).height(34.dp).clip(RoundedCornerShape(50)).background(col))
            Spacer(Modifier.width(10.dp))
            Avatar(st.name, col, 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(st.name, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(st.no.ifBlank { st.id }, if (st.grp.isNotBlank()) "مجموعة ${st.grp}" else "").filter { it.isNotBlank() }.joinToString(" · "), fontSize = 11.sp, color = Muted)
            }
            StatusMenu(stt, !l.locked) { Store.setStatus(l.id, st.id, it) }
        }
    }
}

@Composable
private fun RenameLectureDialog(l: Lecture, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(l.title) }
    var date by remember { mutableStateOf(l.date) }
    val ok = Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("تعديل المحاضرة", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("العنوان") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(date, { date = it.take(10) }, label = { Text("التاريخ (yyyy-mm-dd)") }, singleLine = true, isError = !ok, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = ok && title.isNotBlank(), onClick = { Store.renameLecture(l.id, title.trim(), date); onDismiss() }) { Text("حفظ", fontWeight = FontWeight.Bold, color = Indigo) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } })
}
