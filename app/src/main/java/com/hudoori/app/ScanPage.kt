package com.hudoori.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Remembers the subject last scanned for while the app is open. */
object ScanMemory { var subjectId by mutableStateOf<String?>(null) }

/**
 * «مسح» tab: no popup. Pick the subject from the chips and the camera is already live.
 * Today's open lecture of that subject is continued; otherwise a new lecture is created on the first valid scan.
 */
@Composable
fun ScanPage(onLecture: (String) -> Unit, goSubjects: () -> Unit) {
    val subs = Store.subjects.sortedWith { a, b -> arCompare(a.name, b.name) }
    fun openToday(sid: String) = Store.lecturesOf(sid).lastOrNull { it.date == today() && !it.locked }
    val initial = ScanMemory.subjectId?.takeIf { id -> subs.any { it.id == id } }
        ?: subs.firstOrNull { openToday(it.id) != null }?.id ?: subs.firstOrNull()?.id
    var subjectId by remember { mutableStateOf(initial) }
    var late by remember { mutableStateOf(false) }
    var forceNew by remember(subjectId) { mutableStateOf(false) }
    var created by remember(subjectId) { mutableStateOf<String?>(null) }
    LaunchedEffect(subjectId) { ScanMemory.subjectId = subjectId }
    val sub = subjectId?.let { Store.subject(it) }
    val current: Lecture? = created?.let { Store.lecture(it) } ?: if (sub != null && !forceNew) openToday(sub.id) else null

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = NAV_SPACE)) {
        GradientHeader("مسح الحضور", if (sub != null) sub.place() else "اختر المادة وابدأ المسح مباشرة")
        if (subs.isEmpty()) {
            EmptyState("📘", "لا توجد مواد بعد", "أضف مادة (القسم والمرحلة والمجموعة) ثم ارجع هنا للمسح.", "إضافة مادة", goSubjects)
            return@Column
        }
        Text("المادة", fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            subs.forEach { s ->
                val on = s.id == subjectId
                val open = openToday(s.id)
                Column(Modifier.widthIn(min = 120.dp, max = 190.dp).clip(RoundedCornerShape(14.dp)).background(if (on) Amber else Color.White)
                    .border(1.dp, if (on) Amber else Line, RoundedCornerShape(14.dp)).clickable { subjectId = s.id }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(s.name, fontWeight = FontWeight.Bold, color = if (on) Color.White else Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (open != null) "جارية: ${open.title}" else s.grp.ifBlank { s.stage }.let { if (s.grp.isNotBlank()) "مجموعة $it" else it },
                        fontSize = 11.sp, color = if (on) Color.White.copy(alpha = 0.9f) else Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (sub == null) return@Column
        Spacer(Modifier.height(14.dp))
        Column(Modifier.padding(horizontal = 16.dp)) {
            val resolve: () -> String = {
                current?.id ?: Store.newLecture(sub.id).also { created = it; forceNew = false }
            }
            key(sub.id) { ScannerPanel(resolve, late, height = 330.dp) }
            Spacer(Modifier.height(12.dp))
            SoftCard(pad = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (current != null) {
                            val n = Store.attendedOf(current)
                            Text("${current.title} · ${current.time}", fontWeight = FontWeight.Bold, color = Ink)
                            Text("حاضر $n من ${current.members.size}", fontSize = 12.sp, color = Muted)
                        } else {
                            val next = (Store.lecturesOf(sub.id).maxOfOrNull { it.number } ?: 0) + 1
                            Text("المحاضرة $next", fontWeight = FontWeight.Bold, color = Ink)
                            Text("تبدأ تلقائيًا عند أول مسح", fontSize = 12.sp, color = Muted)
                        }
                    }
                    if (current != null) Text("${Store.attendedOf(current)}", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Indigo)
                }
                if (current != null) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(progress = { if (current.members.isEmpty()) 0f else Store.attendedOf(current) / current.members.size.toFloat() },
                        Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)), color = Amber, trackColor = Line)
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(late, { late = it }, colors = SwitchDefaults.colors(checkedTrackColor = LateC))
                    Spacer(Modifier.width(8.dp))
                    Text(if (late) "المسح يسجّل «متأخر»" else "تسجيل المتأخرين", color = if (late) LateC else Ink, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (current != null) {
                        PrimaryButton("قائمة الطلاب والتصدير", Modifier.weight(1f), color = Indigo) { onLecture(current.id) }
                        SecondaryButton("محاضرة جديدة") { forceNew = true; created = null }
                    }
                }
            }
        }
    }
}
