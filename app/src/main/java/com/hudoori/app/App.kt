package com.hudoori.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(applicationContext)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Indigo, secondary = Amber, background = Bg, surface = Color.White, onSurface = Ink,
                surfaceContainerHigh = Color.White, surfaceContainer = Color.White, surfaceContainerLow = Color.White, surfaceContainerHighest = Bg), typography = appTypography()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Root() }
            }
        }
    }
    override fun onPause() { super.onPause(); Store.flush() }
}

sealed interface Route
data class SubjectRoute(val id: String) : Route
data class LectureRoute(val id: String, val scan: Boolean) : Route
data class SectionRoute(val sec: Section) : Route

@Composable
fun Root() {
    var tab by rememberSaveable { mutableStateOf(TAB_HOME) }
    val stack = remember { mutableStateListOf<Route>() }
    val push: (Route) -> Unit = { stack.add(it) }
    val pop: () -> Unit = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    BackHandler(stack.isNotEmpty()) { pop() }
    BackHandler(stack.isEmpty() && tab != TAB_HOME) { tab = TAB_HOME }
    Box(Modifier.fillMaxSize().background(Bg)) {
        AnimatedContent(stack.lastOrNull() ?: tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "nav") { target ->
            when (target) {
                is SubjectRoute -> SubjectScreen(target.id, onBack = pop, onLecture = { id, scan -> push(LectureRoute(id, scan)) })
                is LectureRoute -> LectureScreen(target.id, target.scan, onBack = pop)
                is SectionRoute -> SectionScreen(target.sec, onBack = pop)
                else -> Box(Modifier.fillMaxSize()) {
                    when (target) {
                        TAB_SUBJECTS -> SubjectsPage(onOpen = { push(SubjectRoute(it)) })
                        TAB_STUDENTS -> StudentsPage(onSection = { push(SectionRoute(it)) })
                        TAB_MORE -> MorePage()
                        TAB_SCAN -> ScanPage(onLecture = { push(LectureRoute(it, false)) }, goSubjects = { tab = TAB_SUBJECTS })
                        else -> HomePage(
                            onSubject = { push(SubjectRoute(it)) }, onLecture = { push(LectureRoute(it, false)) },
                            onScan = { tab = TAB_SCAN }, goTab = { tab = it })
                    }
                }
            }
        }
        if (stack.isEmpty()) AppBottomBar(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
    }
}

// ------------------------------------------------------------------ home
@Composable
fun HomePage(onSubject: (String) -> Unit, onLecture: (String) -> Unit, onScan: () -> Unit, goTab: (Int) -> Unit) {
    val st = Store.settings
    val nStudents = Store.activeStudents.size
    val todays = Store.lectures.filter { it.date == today() }.sortedByDescending { it.time }
    var att = 0; var abs = 0
    Store.lectures.forEach { l -> l.members.forEach { sid -> when (Store.statusOf(l, sid)) { "present", "late" -> att++; "absent" -> abs++ } } }
    val pct = if (att + abs == 0) "—" else "${Math.round(att * 100f / (att + abs))}%"
    val warnings = remember(Store.lectures, Store.students, Store.settings) { Store.warnings() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = NAV_SPACE)) {
        GradientHeader(
            title = st.institution.ifBlank { "أهلًا بك 👋" },
            subtitle = "${dayName(today())} · ${today()}" + if (st.teacher.isNotBlank()) " · ${st.teacher}" else "",
            top = "حضوري — تسجيل الحضور بالرمز"
        ) {
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.14f)).clickable(onClick = onScan).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Amber, Color(0xFFF7C855)))), contentAlignment = Alignment.Center) {
                    Text("⌖", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("ابدأ مسح الحضور", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    Text("اختر المادة ووجّه الكاميرا مباشرة", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                }
                Text("‹", color = Color.White, fontSize = 26.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("$nStudents", "طالب", Indigo, "🎓", Modifier.weight(1f).clickable { goTab(TAB_STUDENTS) })
            StatTile("${Store.subjects.size}", "مادة", Amber, "📘", Modifier.weight(1f).clickable { goTab(TAB_SUBJECTS) })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("${todays.size}", "محاضرات اليوم", Amber, "🗓", Modifier.weight(1f))
            StatTile(pct, "نسبة الحضور العامة", Indigo, "✅", Modifier.weight(1f))
        }
        if (nStudents == 0 || Store.subjects.isEmpty()) {
            SectionTitle("ابدأ بثلاث خطوات")
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StepCard("1", "استورد ملف الطلاب", "ملف Excel واحد: ت، الاسم، القسم، المرحلة، المجموعة، الرقم الجامعي (اختياري). يقسّمهم التطبيق تلقائيًا.", nStudents > 0) { goTab(TAB_STUDENTS) }
                StepCard("2", "أضف المواد", "لكل مادة: القسم والمرحلة والمجموعة، فتظهر طلابها فقط.", Store.subjects.isNotEmpty()) { goTab(TAB_SUBJECTS) }
                StepCard("3", "اطبع بطاقات QR وابدأ المسح", "من «المزيد» أو صفحة الطلاب: PDF للطباعة أو صور للإرسال.", false) { goTab(TAB_MORE) }
            }
        }
        if (todays.isNotEmpty()) {
            SectionTitle("محاضرات اليوم")
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                todays.forEach { l ->
                    val sub = Store.subject(l.subjectId) ?: return@forEach
                    val n = Store.attendedOf(l)
                    SoftCard(onClick = { onLecture(l.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(sub.name, fontWeight = FontWeight.Bold, color = Ink)
                                Text("${l.title} · ${l.time} · ${sub.place()}", fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Pill("$n / ${l.members.size}", PresentC)
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(progress = { if (l.members.isEmpty()) 0f else n / l.members.size.toFloat() }, Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                            color = PresentC, trackColor = Line)
                    }
                }
            }
        }
        if (warnings.isNotEmpty()) {
            SectionTitle("تحتاج انتباهك", action = "كل الإنذارات") { goTab(TAB_MORE) }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                warnings.take(5).forEach { w ->
                    SoftCard(onClick = { onSubject(w.subject.id) }, pad = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(w.student.name, levelColor(w.level), 38.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(w.student.name, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${w.subject.name} · ${w.absent} غيابات", fontSize = 12.sp, color = Muted, maxLines = 1)
                            }
                            Pill(LEVEL_LABELS[w.level], levelColor(w.level))
                        }
                    }
                }
            }
        }
        if (Store.subjects.isNotEmpty()) {
            SectionTitle("موادي", action = "الكل") { goTab(TAB_SUBJECTS) }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Store.subjects.sortedByDescending { s -> Store.lecturesOf(s.id).lastOrNull()?.date ?: "" }.take(4).forEach { s -> SubjectCard(s) { onSubject(s.id) } }
            }
        }
    }
}

@Composable
private fun StepCard(n: String, title: String, text: String, done: Boolean, onClick: () -> Unit) {
    SoftCard(onClick = onClick, pad = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(if (done) PresentC else Indigo), contentAlignment = Alignment.Center) {
                Text(if (done) "✓" else n, color = Color.White, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = Ink)
                Text(text, fontSize = 12.sp, color = Muted)
            }
        }
    }
}
