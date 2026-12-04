package com.hudoori.app

import android.content.Context
import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.util.zip.ZipInputStream

/**
 * Reads the students file (.xlsx or .csv): ت | الاسم | القسم | المرحلة | المجموعة | الرقم الجامعي (اختياري) | رقم الهاتف (اختياري).
 * Columns are found by their header (in any order; a title row above the header is allowed). «ت» is ignored.
 */
object Importer {
    data class Row(val name: String, val dept: String, val stage: String, val grp: String, val no: String, val phone: String)
    class Missing(msg: String) : Exception(msg)

    fun read(ctx: Context, uri: Uri): List<Row> {
        val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        if (bytes.size > 1 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte())
            throw Missing("صيغة xls القديمة غير مدعومة — احفظ الملف بصيغة xlsx من Excel")
        val isZip = bytes.size > 1 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        return toRows(if (isZip) xlsx(bytes) else csv(bytes))
    }

    private val seqRe = Regex("^(ت|ت\\.|تسلسل|التسلسل|م|#|seq|serial|s\\.?n\\.?|no\\.?)$", RegexOption.IGNORE_CASE)
    private val nameRe = Regex("^(الاسم|اسم الطالب|الاسم الثلاثي|الاسم الرباعي|اسم|name|student ?name|full ?name)", RegexOption.IGNORE_CASE)
    private val idRe = Regex("(الرقم الجامعي|رقم الطالب|الرقم|student ?id|student ?no|university ?id|\\bid\\b)", RegexOption.IGNORE_CASE)
    private val stageRe = Regex("^(المرحلة|مرحلة|المرحله|الصف|stage|level|year)", RegexOption.IGNORE_CASE)
    private val deptRe = Regex("^(القسم|قسم|الفرع|الاختصاص|department|dept)", RegexOption.IGNORE_CASE)
    private val grpRe = Regex("^(المجموعة|مجموعة|المجموعه|الشعبة|شعبة|group|grp|section|كروب)", RegexOption.IGNORE_CASE)
    private val phoneRe = Regex("(هاتف|موبايل|جوال|phone|mobile|tel)", RegexOption.IGNORE_CASE)

    private fun toRows(all: List<List<String>>): List<Row> {
        val h = all.take(8).indexOfFirst { r -> r.any { nameRe.containsMatchIn(it.trim()) } }
        if (h < 0) throw Missing("لم يُعثر على عمود «الاسم» — يجب أن يحتوي الصف الأول على: ت، الاسم، القسم، المرحلة، المجموعة، الرقم الجامعي")
        val head = all[h].map { it.trim() }
        val cName = head.indexOfFirst { nameRe.containsMatchIn(it) }
        val cDept = head.indexOfFirst { deptRe.containsMatchIn(it) }
        val cStage = head.indexOfFirst { stageRe.containsMatchIn(it) }
        val cGrp = head.indexOfFirst { grpRe.containsMatchIn(it) }
        val cPhone = head.indexOfFirst { phoneRe.containsMatchIn(it) }
        val cId = head.indexOfFirst { !seqRe.matches(it) && idRe.containsMatchIn(it) && !phoneRe.containsMatchIn(it) }
        if (cDept < 0 || cStage < 0) throw Missing("يجب أن يحتوي الملف على عمودي «القسم» و«المرحلة»")
        fun cell(r: List<String>, i: Int) = if (i < 0) "" else Canon.norm(r.getOrElse(i) { "" })
        return all.drop(h + 1).mapNotNull { r ->
            val name = cell(r, cName)
            if (name.isEmpty()) null else Row(name, cell(r, cDept), cell(r, cStage), cell(r, cGrp), cell(r, cId), cell(r, cPhone))
        }
    }

    private fun csv(bytes: ByteArray): List<List<String>> =
        String(bytes, Charsets.UTF_8).removePrefix("﻿").lines()
            .filter { it.isNotBlank() }
            .map { l -> l.split(',', ';', '\t').map { it.trim().trim('"') } }

    private fun xlsx(bytes: ByteArray): List<List<String>> {
        var shared: ByteArray? = null
        val sheets = sortedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            var e = z.nextEntry
            while (e != null) {
                val n = e.name
                if (n == "xl/sharedStrings.xml") shared = z.readBytes()
                else if (n.startsWith("xl/worksheets/sheet") && n.endsWith(".xml")) sheets[n] = z.readBytes()
                e = z.nextEntry
            }
        }
        val strings = shared?.let { parseShared(it) } ?: emptyList()
        val sheet = sheets["xl/worksheets/sheet1.xml"] ?: sheets.values.firstOrNull() ?: return emptyList()
        return parseSheet(sheet, strings)
    }

    private fun parser(b: ByteArray) = Xml.newPullParser().also { it.setInput(ByteArrayInputStream(b), null) }

    private fun parseShared(b: ByteArray): List<String> {
        val p = parser(b)
        val out = mutableListOf<String>()
        var sb: StringBuilder? = null
        var inT = false
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> if (p.name == "si") sb = StringBuilder() else if (p.name == "t") inT = true
                XmlPullParser.TEXT -> if (inT) sb?.append(p.text)
                XmlPullParser.END_TAG -> if (p.name == "t") inT = false
                else if (p.name == "si") { out.add(sb?.toString() ?: ""); sb = null }
            }
            ev = p.next()
        }
        return out
    }

    private fun colIndex(ref: String): Int {
        var n = 0
        for (ch in ref) { if (ch.isLetter()) n = n * 26 + (ch.uppercaseChar() - 'A' + 1) else break }
        return n - 1
    }

    private fun num(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        return runCatching { BigDecimal(t).stripTrailingZeros().toPlainString() }.getOrDefault(t)
    }

    private fun parseSheet(b: ByteArray, strings: List<String>): List<List<String>> {
        val p = parser(b)
        val rows = mutableListOf<List<String>>()
        var cur: MutableMap<Int, String>? = null
        var col = -1
        var type = ""
        var collect = false
        val buf = StringBuilder()
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "row" -> { cur = sortedMapOf(); col = -1 }
                    "c" -> {
                        val r = p.getAttributeValue(null, "r")
                        col = if (r != null) colIndex(r) else col + 1
                        type = p.getAttributeValue(null, "t") ?: ""
                        buf.setLength(0)
                    }
                    "v", "t" -> collect = true
                }
                XmlPullParser.TEXT -> if (collect) buf.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) {
                    "v", "t" -> collect = false
                    "c" -> {
                        val raw = buf.toString()
                        cur?.put(col, when (type) {
                            "s" -> strings.getOrElse(raw.trim().toIntOrNull() ?: -1) { "" }
                            "inlineStr", "str" -> raw
                            else -> num(raw)
                        })
                    }
                    "row" -> cur?.let { m ->
                        val max = m.keys.maxOrNull() ?: -1
                        rows.add((0..max).map { m[it] ?: "" })
                    }
                }
            }
            ev = p.next()
        }
        return rows
    }
}
