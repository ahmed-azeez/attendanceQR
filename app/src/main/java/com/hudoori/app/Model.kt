package com.hudoori.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Collator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * A student, stored once. [id] is fixed for the whole year: it is what the QR code holds ("STU:<id>"),
 * so moving the student to another group never changes the QR. [no] is the university number (optional).
 */
data class Student(
    val id: String,
    val name: String,
    val dept: String,
    val stage: String,
    val grp: String = "",
    val no: String = "",
    val phone: String = "",
    val active: Boolean = true
) {
    fun section() = Section(dept, stage, grp)
}

/** A section (شعبة) = department + stage + group ("" = the stage has no groups). */
data class Section(val dept: String, val stage: String, val grp: String) {
    fun label(): String = listOf(dept, stage, if (grp.isNotBlank()) "مجموعة $grp" else "").filter { it.isNotBlank() }.joinToString(" — ")
    fun short(): String = listOf(stage, if (grp.isNotBlank()) "مجموعة $grp" else "").filter { it.isNotBlank() }.joinToString(" · ")
}

/** A subject (مادة). [grp] = "" means every student of the department + stage (no groups / all groups). */
data class Subject(
    val id: String,
    val name: String,
    val dept: String,
    val stage: String,
    val grp: String = "",
    val teacher: String = "",
    val semester: String = "",
    val room: String = "",
    val planned: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun place(): String = listOf(dept, stage, if (grp.isNotBlank()) "مجموعة $grp" else "كل الطلاب").filter { it.isNotBlank() }.joinToString(" · ")
    fun matches(s: Student) = s.active && s.dept == dept && s.stage == stage && (grp.isEmpty() || s.grp == grp)
}

/**
 * A lecture. [members] = the subject's students when the lecture was created (a student moved later keeps the
 * history of the old group). [marks] = studentId → status; a member without a mark is absent.
 */
data class Lecture(
    val id: String,
    val subjectId: String,
    val number: Int,
    val title: String,
    val date: String,
    val time: String,
    val locked: Boolean = false,
    val members: List<String> = emptyList(),
    val marks: Map<String, String> = emptyMap()
)

data class Settings(
    val institution: String = "",
    val teacher: String = "",
    val notice: Int = 2,
    val warn: Int = 3,
    val critical: Int = 5,
    val beep: Boolean = true
)

val STATUS_LABELS = linkedMapOf("present" to "حاضر", "late" to "متأخر", "absent" to "غائب", "excused" to "غائب بعذر", "leave" to "مجاز")
val LEVEL_LABELS = listOf("طبيعي", "تنبيه", "إنذار أولي", "إنذار نهائي")

data class StudentStats(val present: Int, val late: Int, val absent: Int, val excused: Int, val leave: Int, val lectures: Int) {
    val attended get() = present + late
    /** Attendance % = (present + late) / (present + late + absent); excused / leave are not counted against the student. */
    val pct: Int? get() = if (attended + absent == 0) null else Math.round(attended * 100f / (attended + absent))
}

enum class ScanKind { OK, DUPLICATE, OTHER_SECTION, UNKNOWN, INVALID, LOCKED }
data class ScanOutcome(val kind: ScanKind, val student: Student? = null)

data class ImportResult(val added: Int, val updated: Int, val moved: Int, val unchanged: Int, val skipped: Int, val generated: Int, val sections: List<Pair<Section, Int>>)

/** Same normalisation everywhere, so «الاولى», «1» and «المرحلة الأولى» are one stage and «مجموعة a» is «A». */
object Canon {
    private val ORD = listOf("الأولى", "الثانية", "الثالثة", "الرابعة", "الخامسة", "السادسة", "السابعة", "الثامنة")
    private val EN = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth")
    fun norm(v: String): String {
        val ar = "٠١٢٣٤٥٦٧٨٩"; val fa = "۰۱۲۳۴۵۶۷۸۹"
        return v.replace(' ', ' ').map { ch ->
            val i = ar.indexOf(ch).takeIf { it >= 0 } ?: fa.indexOf(ch)
            if (i >= 0) '0' + i else ch
        }.joinToString("").replace(Regex("\\s+"), " ").trim()
    }
    fun key(v: String): String = norm(v).replace(Regex("[أإآ]"), "ا").replace('ة', 'ه').replace('ى', 'ي')
        .replace(Regex("[\\u064B-\\u0652\\u0640]"), "").lowercase()
    private val KEYS = ORD.map { key(it) }
    fun stage(v: String): String {
        val s = norm(v)
        if (s.isEmpty()) return ""
        val k = key(s).replace(Regex("^(المرحله|مرحله|stage|year|level|grade)\\s*"), "").replace(Regex("\\s*(year|stage)$"), "").trim()
        val num = Regex("^(\\d+)(st|nd|rd|th)?$").find(k)
        val i = if (num != null) (num.groupValues[1].toIntOrNull() ?: 0) - 1
        else KEYS.indexOf(if (k.startsWith("ال")) k else "ال$k").let { if (it < 0) EN.indexOf(k) else it }
        return if (i in ORD.indices) "المرحلة ${ORD[i]}" else s.take(60)
    }
    fun stageRank(v: String): Int = ORD.indexOfFirst { v.endsWith(it) }.let { if (it < 0) 99 else it }
    fun grp(v: String): String {
        val s = norm(v).replace(Regex("^(المجموعة|مجموعة|المجموعه|مجموعه|الشعبة|شعبة|الشعبه|شعبه|group|grp|section|كروب)\\s*", RegexOption.IGNORE_CASE), "").trim()
        if (s == "-" || s == "—" || key(s) in setOf("لا يوجد", "لا توجد", "بدون", "none", "no")) return ""
        return if (Regex("^[a-zA-Z]$").matches(s)) s.uppercase() else s.take(40)
    }
    fun dept(v: String): String = norm(v).replace(Regex("^قسم\\s+"), "").trim().take(120)
    fun name(v: String): String = norm(v).take(160)
}

private val collator: Collator = Collator.getInstance(Locale("ar"))
fun List<Student>.sortedArabic() = sortedWith { a, b -> collator.compare(a.name, b.name) }
fun arCompare(a: String, b: String) = collator.compare(a, b)
fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
fun nowTime(): String = SimpleDateFormat("HH:mm", Locale.US).format(Date())
private val AR_DAYS = listOf("الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
fun dayName(date: String): String = runCatching {
    val c = java.util.Calendar.getInstance(); c.time = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!
    AR_DAYS[c.get(java.util.Calendar.DAY_OF_WEEK) - 1]
}.getOrDefault("")

/** All app data: one JSON file in the app's private storage (saved a moment after every change). */
object Store {
    var students by mutableStateOf(listOf<Student>())
        private set
    var subjects by mutableStateOf(listOf<Subject>())
        private set
    var lectures by mutableStateOf(listOf<Lecture>())
        private set
    var settings by mutableStateOf(Settings())
        private set

    private lateinit var file: File
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pending: Job? = null
    private val lock = Any()

    fun init(ctx: Context) {
        file = File(ctx.filesDir, "hudoori.json")
        if (file.exists()) runCatching { fromJson(JSONObject(file.readText())) }
            .onFailure { File(ctx.filesDir, "hudoori.bad.json").let { b -> file.copyTo(b, overwrite = true) } }
    }

    private fun save() {
        pending?.cancel()
        pending = io.launch { delay(350); flush() }
    }

    fun flush() {
        if (!::file.isInitialized) return
        val text = toJson().toString()
        synchronized(lock) {
            val tmp = File(file.parentFile, "hudoori.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) { file.writeText(text); tmp.delete() }
        }
    }

    // ------------------------------------------------------------------ sections
    val activeStudents get() = students.filter { it.active }
    fun depts(): List<String> = activeStudents.map { it.dept }.plus(subjects.map { it.dept }).filter { it.isNotBlank() }.distinct().sortedWith { a, b -> arCompare(a, b) }
    fun stages(dept: String? = null): List<String> = activeStudents.filter { dept == null || it.dept == dept }.map { it.stage }
        .plus(subjects.filter { dept == null || it.dept == dept }.map { it.stage }).filter { it.isNotBlank() }.distinct()
        .sortedWith(compareBy<String> { Canon.stageRank(it) }.thenComparator { a, b -> arCompare(a, b) })
    fun groups(dept: String, stage: String): List<String> = activeStudents.filter { it.dept == dept && it.stage == stage && it.grp.isNotBlank() }
        .map { it.grp }.distinct().sortedWith { a, b -> arCompare(a, b) }
    fun sections(): List<Pair<Section, Int>> = activeStudents.groupBy { it.section() }.map { it.key to it.value.size }
        .sortedWith(compareBy<Pair<Section, Int>>({ it.first.dept }, { Canon.stageRank(it.first.stage) }, { it.first.stage }, { it.first.grp }))
    fun studentsOf(sec: Section) = activeStudents.filter { it.section() == sec }.sortedArabic()
    fun student(id: String) = students.find { it.id == id }

    // ------------------------------------------------------------------ students
    private fun newId(): String {
        val used = students.map { it.id }.toHashSet()
        while (true) { val id = "9" + (1000000..9999999).random(); if (id !in used) return id }
    }

    /**
     * Import (or re-import) the students file. A student is recognised by the university number, or by name +
     * department + stage: then only the group / data are updated and the QR stays the same.
     */
    fun importStudents(rows: List<Importer.Row>): ImportResult {
        val list = students.toMutableList()
        val byNo = list.withIndex().filter { it.value.no.isNotBlank() }.associate { it.value.no to it.index }.toMutableMap()
        val byId = list.withIndex().associate { it.value.id to it.index }.toMutableMap()
        val byKey = list.withIndex().associate { (Canon.key(it.value.name) + "|" + it.value.dept + "|" + it.value.stage) to it.index }.toMutableMap()
        val byName = list.withIndex().groupBy({ Canon.key(it.value.name) }, { it.index })
        var added = 0; var updated = 0; var moved = 0; var unchanged = 0; var skipped = 0; var generated = 0
        val seen = HashSet<Int>()
        for (r in rows) {
            val name = Canon.name(r.name); val dept = Canon.dept(r.dept); val stage = Canon.stage(r.stage); val grp = Canon.grp(r.grp)
            val no = Canon.norm(r.no).filter { !it.isWhitespace() }
            if (name.isEmpty() || dept.isEmpty() || stage.isEmpty()) { skipped++; continue }
            val direct: Int? = (if (no.isNotEmpty()) byNo[no] ?: byId[no]?.takeIf { it >= 0 } else null) ?: byKey[Canon.key(name) + "|" + dept + "|" + stage]
            val sameName = byName[Canon.key(name)]
            val idx: Int? = direct ?: if (no.isEmpty() && sameName != null && sameName.size == 1) sameName[0] else null
            if (idx != null && seen.contains(idx)) { skipped++; continue }
            if (idx == null) {
                val id = if (no.isNotEmpty() && no !in byId) no else { generated++; newId().also { byId[it] = -1 } }
                list.add(Student(id, name, dept, stage, grp, no, Canon.norm(r.phone)))
                val i = list.lastIndex
                byId[id] = i; if (no.isNotEmpty()) byNo[no] = i; byKey[Canon.key(name) + "|" + dept + "|" + stage] = i
                seen.add(i); added++
            } else {
                val old = list[idx]
                val upd = old.copy(name = name, dept = dept, stage = stage, grp = grp, no = no.ifEmpty { old.no }, phone = Canon.norm(r.phone).ifEmpty { old.phone }, active = true)
                if (upd != old) { if (old.section() != upd.section()) moved++ else updated++ } else unchanged++
                list[idx] = upd; seen.add(idx)
            }
        }
        students = list
        save()
        val secs = rows.asSequence().map { Section(Canon.dept(it.dept), Canon.stage(it.stage), Canon.grp(it.grp)) }
            .filter { it.dept.isNotEmpty() && it.stage.isNotEmpty() }.distinct().map { s -> s to studentsOf(s).size }.toList()
        return ImportResult(added, updated, moved, unchanged, skipped, generated, secs)
    }

    fun saveStudent(s: Student, isNew: Boolean): String? {
        val st = s.copy(name = Canon.name(s.name), dept = Canon.dept(s.dept), stage = Canon.stage(s.stage), grp = Canon.grp(s.grp), no = Canon.norm(s.no), phone = Canon.norm(s.phone))
        if (st.name.isEmpty() || st.dept.isEmpty() || st.stage.isEmpty()) return "الاسم والقسم والمرحلة مطلوبة"
        if (st.no.isNotEmpty() && students.any { it.id != st.id && (it.no == st.no || it.id == st.no) }) return "الرقم الجامعي مستخدم لطالب آخر"
        students = if (isNew) students + st.copy(id = if (st.no.isNotEmpty() && students.none { it.id == st.no }) st.no else newId())
        else students.map { if (it.id == st.id) st else it }
        save(); return null
    }
    /** Moves a student to another group (or department / stage); the student id — and so the QR — stays the same. */
    fun move(id: String, sec: Section) { students = students.map { if (it.id == id) it.copy(dept = sec.dept, stage = sec.stage, grp = sec.grp) else it }; save() }
    fun setActive(id: String, active: Boolean) { students = students.map { if (it.id == id) it.copy(active = active) else it }; save() }
    fun hasRecords(id: String) = lectures.any { id in it.members }
    fun deleteStudent(id: String) {
        students = students.filterNot { it.id == id }
        lectures = lectures.map { l -> if (id in l.members) l.copy(members = l.members - id, marks = l.marks - id) else l }
        save()
    }

    // ------------------------------------------------------------------ subjects
    fun subject(id: String) = subjects.find { it.id == id }
    fun studentsOf(sub: Subject) = activeStudents.filter { sub.matches(it) }.sortedArabic()
    fun saveSubject(s: Subject, isNew: Boolean): String {
        val sub = s.copy(name = Canon.norm(s.name), dept = Canon.dept(s.dept), stage = Canon.stage(s.stage), grp = Canon.grp(s.grp))
        val id = if (isNew) UUID.randomUUID().toString() else sub.id
        subjects = if (isNew) subjects + sub.copy(id = id) else subjects.map { if (it.id == id) sub else it }
        save(); return id
    }
    fun deleteSubject(id: String) { subjects = subjects.filterNot { it.id == id }; lectures = lectures.filterNot { it.subjectId == id }; save() }
    fun lecturesOf(subjectId: String) = lectures.filter { it.subjectId == subjectId }.sortedBy { it.number }

    // ------------------------------------------------------------------ lectures
    fun lecture(id: String) = lectures.find { it.id == id }
    fun newLecture(subjectId: String): String {
        val sub = subject(subjectId) ?: return ""
        val n = (lecturesOf(subjectId).maxOfOrNull { it.number } ?: 0) + 1
        val l = Lecture(UUID.randomUUID().toString(), subjectId, n, "المحاضرة $n", today(), nowTime(), members = studentsOf(sub).map { it.id })
        lectures = lectures + l
        save(); return l.id
    }
    private fun updateLecture(id: String, f: (Lecture) -> Lecture) { lectures = lectures.map { if (it.id == id) f(it) else it }; save() }
    fun renameLecture(id: String, title: String, date: String) = updateLecture(id) { it.copy(title = title.ifBlank { it.title }, date = date.ifBlank { it.date }) }
    fun setLocked(id: String, locked: Boolean) = updateLecture(id) { it.copy(locked = locked) }
    fun deleteLecture(id: String) { lectures = lectures.filterNot { it.id == id }; save() }
    fun statusOf(l: Lecture, sid: String) = l.marks[sid] ?: "absent"
    fun setStatus(lectureId: String, sid: String, status: String) = updateLecture(lectureId) { l ->
        if (l.locked) l else l.copy(members = if (sid in l.members) l.members else l.members + sid,
            marks = if (status == "absent") l.marks - sid else l.marks + (sid to status))
    }
    fun toggle(lectureId: String, sid: String) {
        val l = lecture(lectureId) ?: return
        setStatus(lectureId, sid, if (statusOf(l, sid) == "absent") "present" else "absent")
    }
    /** Adds students who joined the subject's section after the lecture was created. */
    fun refreshMembers(lectureId: String) {
        val l = lecture(lectureId) ?: return
        val sub = subject(l.subjectId) ?: return
        val extra = studentsOf(sub).map { it.id }.filter { it !in l.members }
        if (extra.isNotEmpty() && !l.locked) updateLecture(lectureId) { it.copy(members = it.members + extra) }
    }
    fun membersOf(l: Lecture): List<Student> = l.members.mapNotNull { student(it) }.sortedArabic()

    fun parseQr(raw: String): String? {
        val body = raw.trim().takeIf { it.startsWith("STU:") }?.removePrefix("STU:")?.trim() ?: return null
        return body.substringBefore(':').trim().ifEmpty { null }
    }
    fun qrContent(s: Student) = "STU:" + s.id

    fun scan(lectureId: String, raw: String, late: Boolean): ScanOutcome {
        val l = lecture(lectureId) ?: return ScanOutcome(ScanKind.INVALID)
        val id = parseQr(raw) ?: return ScanOutcome(ScanKind.INVALID)
        val st = student(id) ?: students.find { it.no == id } ?: return ScanOutcome(ScanKind.UNKNOWN)
        if (l.locked) return ScanOutcome(ScanKind.LOCKED, st)
        val sub = subject(l.subjectId)
        val member = st.id in l.members || (sub != null && sub.matches(st))
        if (!member) return ScanOutcome(ScanKind.OTHER_SECTION, st)
        val cur = statusOf(l, st.id)
        if (cur == "present" || cur == "late") return ScanOutcome(ScanKind.DUPLICATE, st)
        setStatus(lectureId, st.id, if (late) "late" else "present")
        return ScanOutcome(ScanKind.OK, st)
    }

    // ------------------------------------------------------------------ statistics
    fun counts(l: Lecture): Map<String, Int> {
        val m = HashMap<String, Int>()
        for (sid in l.members) { val s = statusOf(l, sid); m[s] = (m[s] ?: 0) + 1 }
        return m
    }
    fun attendedOf(l: Lecture) = l.members.count { statusOf(l, it).let { s -> s == "present" || s == "late" } }

    /** Per-student totals over the subject's lectures (students listed in at least one lecture or currently in the subject). */
    fun stats(subjectId: String): Map<String, StudentStats> {
        val lecs = lecturesOf(subjectId)
        val ids = LinkedHashSet<String>()
        subject(subjectId)?.let { s -> studentsOf(s).forEach { ids.add(it.id) } }
        lecs.forEach { ids.addAll(it.members) }
        return ids.associateWith { sid ->
            var p = 0; var la = 0; var a = 0; var e = 0; var lv = 0; var n = 0
            for (l in lecs) if (sid in l.members) {
                n++
                when (statusOf(l, sid)) { "present" -> p++; "late" -> la++; "excused" -> e++; "leave" -> lv++; else -> a++ }
            }
            StudentStats(p, la, a, e, lv, n)
        }
    }
    fun level(absent: Int): Int = with(settings) { when { absent >= critical -> 3; absent >= warn -> 2; absent >= notice -> 1; else -> 0 } }

    data class Warning(val student: Student, val subject: Subject, val absent: Int, val level: Int)
    fun warnings(): List<Warning> = subjects.flatMap { sub ->
        stats(sub.id).mapNotNull { (sid, st) -> val lv = level(st.absent); student(sid)?.let { if (lv > 0) Warning(it, sub, st.absent, lv) else null } }
    }.sortedWith(compareByDescending<Warning> { it.level }.thenByDescending { it.absent })

    fun subjectPct(subjectId: String): Int? {
        var att = 0; var abs = 0
        for (l in lecturesOf(subjectId)) for (sid in l.members) when (statusOf(l, sid)) { "present", "late" -> att++; "absent" -> abs++ }
        return if (att + abs == 0) null else Math.round(att * 100f / (att + abs))
    }

    fun updateSettings(s: Settings) { settings = s; save() }

    // ------------------------------------------------------------------ backup
    fun toJson(): JSONObject = JSONObject().apply {
        put("app", "hudoori"); put("version", 1); put("saved_at", System.currentTimeMillis())
        put("students", JSONArray().apply { students.forEach { s -> put(JSONObject().put("id", s.id).put("name", s.name).put("dept", s.dept).put("stage", s.stage).put("grp", s.grp).put("no", s.no).put("phone", s.phone).put("active", s.active)) } })
        put("subjects", JSONArray().apply { subjects.forEach { s -> put(JSONObject().put("id", s.id).put("name", s.name).put("dept", s.dept).put("stage", s.stage).put("grp", s.grp).put("teacher", s.teacher).put("semester", s.semester).put("room", s.room).put("planned", s.planned).put("created", s.createdAt)) } })
        put("lectures", JSONArray().apply { lectures.forEach { l ->
            put(JSONObject().put("id", l.id).put("subject", l.subjectId).put("n", l.number).put("title", l.title).put("date", l.date).put("time", l.time).put("locked", l.locked)
                .put("members", JSONArray(l.members)).put("marks", JSONObject(l.marks as Map<*, *>)))
        } })
        put("settings", JSONObject().put("institution", settings.institution).put("teacher", settings.teacher).put("notice", settings.notice).put("warn", settings.warn).put("critical", settings.critical).put("beep", settings.beep))
    }

    private fun JSONArray.objs(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.strs(): List<String> = (0 until length()).map { getString(it) }

    fun fromJson(o: JSONObject) {
        students = (o.optJSONArray("students") ?: JSONArray()).objs().map {
            Student(it.getString("id"), it.optString("name"), it.optString("dept"), it.optString("stage"), it.optString("grp"), it.optString("no"), it.optString("phone"), it.optBoolean("active", true))
        }
        subjects = (o.optJSONArray("subjects") ?: JSONArray()).objs().map {
            Subject(it.getString("id"), it.optString("name"), it.optString("dept"), it.optString("stage"), it.optString("grp"), it.optString("teacher"), it.optString("semester"), it.optString("room"), it.optInt("planned"), it.optLong("created"))
        }
        lectures = (o.optJSONArray("lectures") ?: JSONArray()).objs().map {
            val mk = it.optJSONObject("marks") ?: JSONObject()
            Lecture(it.getString("id"), it.getString("subject"), it.optInt("n"), it.optString("title"), it.optString("date"), it.optString("time"), it.optBoolean("locked"),
                (it.optJSONArray("members") ?: JSONArray()).strs(), mk.keys().asSequence().associateWith { k -> mk.getString(k) })
        }
        val s = o.optJSONObject("settings") ?: JSONObject()
        settings = Settings(s.optString("institution"), s.optString("teacher"), s.optInt("notice", 2), s.optInt("warn", 3), s.optInt("critical", 5), s.optBoolean("beep", true))
    }

    /** Restores a backup file; returns an error message or null. */
    fun restore(text: String): String? = runCatching {
        val o = JSONObject(text)
        if (o.optString("app") != "hudoori") return "هذا الملف ليس نسخة احتياطية من تطبيق حضوري"
        fromJson(o); save(); null
    }.getOrElse { "تعذّرت قراءة الملف: ${it.message}" }

    fun wipe() { students = emptyList(); subjects = emptyList(); lectures = emptyList(); save() }
}
