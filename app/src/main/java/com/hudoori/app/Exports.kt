package com.hudoori.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Files the app produces (QR cards, reports, backups). Everything is written to cache/shared and shared via the system sheet. */
object Exports {
    private val INDIGO = Color.rgb(71, 122, 109)
    private val GREEN = Color.rgb(22, 163, 74)
    private val RED = Color.rgb(220, 38, 38)
    private val AMBER = Color.rgb(217, 119, 6)
    private val BLUE = Color.rgb(37, 99, 235)
    private val VIOLET = Color.rgb(124, 58, 237)

    fun safe(s: String) = s.replace(Regex("[\\\\/:*?\"<>|]"), "_").replace(' ', '_').trim().take(80)
    fun out(ctx: Context, name: String): File { val d = File(ctx.cacheDir, "shared"); d.mkdirs(); return File(d, name) }

    fun share(ctx: Context, f: File, mime: String) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".provider", f)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    const val PDF = "application/pdf"
    const val ZIP = "application/zip"
    const val PNG = "image/png"
    const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    const val JSON = "application/json"

    // ------------------------------------------------------------------ QR
    fun qrBitmap(text: String, size: Int): Bitmap {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size,
            mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
        val px = IntArray(size * size) { if (m.get(it % size, it / size)) Color.BLACK else Color.WHITE }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun fit(p: Paint, text: String, maxW: Float) { while (p.measureText(text) > maxW && p.textSize > 6f) p.textSize -= 0.5f }

    /** A QR card: code, name, section, number. */
    private fun drawCard(cv: Canvas, l: Float, t: Float, r: Float, b: Float, s: Student, header: String) {
        val w = r - l; val h = b - t
        cv.drawRoundRect(RectF(l, t, r, b), 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        cv.drawRoundRect(RectF(l, t, r, b), 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = INDIGO; strokeWidth = 1.6f })
        val band = h * 0.11f
        cv.drawRoundRect(RectF(l, t, r, t + band + 14f), 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INDIGO })
        cv.drawRect(l, t + band, r, t + band + 14f, Paint().apply { color = Color.WHITE })
        val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = band * 0.55f; typeface = Typeface.DEFAULT_BOLD }
        fit(hp, header, w - 16f)
        cv.drawText(header, l + w / 2, t + band * 0.7f, hp)
        val q = minOf(h * 0.56f, w - 30f)
        val bmp = qrBitmap(Store.qrContent(s), 480)
        val x = l + (w - q) / 2; val y0 = t + band + 6f
        cv.drawBitmap(bmp, null, RectF(x, y0, x + q, y0 + q), Paint(Paint.FILTER_BITMAP_FLAG))
        bmp.recycle()
        val name = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; textSize = h * 0.085f }
        fit(name, s.name, w - 18f)
        var y = y0 + q + h * 0.10f
        cv.drawText(s.name, l + w / 2, y, name)
        val sec = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.DKGRAY; textAlign = Paint.Align.CENTER; textSize = h * 0.058f }
        val secTxt = s.section().label(); fit(sec, secTxt, w - 18f)
        y += h * 0.085f; cv.drawText(secTxt, l + w / 2, y, sec)
        val idp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INDIGO; textAlign = Paint.Align.CENTER; textSize = h * 0.058f; typeface = Typeface.DEFAULT_BOLD }
        y += h * 0.08f; cv.drawText(if (s.no.isNotBlank() && s.no != s.id) "${s.no}  ·  ${s.id}" else s.id, l + w / 2, y, idp)
    }

    private fun header() = Store.settings.institution.ifBlank { "حضوري — بطاقة الطالب" }

    /** 8 cards per A4 page, ready to print and cut. */
    fun qrPdf(ctx: Context, title: String, students: List<Student>): File {
        val doc = PdfDocument()
        val cw = 262f; val ch = 192f
        students.chunked(8).forEachIndexed { pi, chunk ->
            val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pi + 1).create())
            chunk.forEachIndexed { i, s ->
                val l = 30f + (i % 2) * (cw + 11f)
                val t = 24f + (i / 2) * (ch + 10f)
                drawCard(page.canvas, l, t, l + cw, t + ch, s, header())
            }
            doc.finishPage(page)
        }
        val f = out(ctx, "QR_${safe(title)}.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    fun qrPng(ctx: Context, s: Student): File {
        val bmp = Bitmap.createBitmap(600, 760, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp); cv.drawColor(Color.WHITE)
        drawCard(cv, 12f, 12f, 588f, 748f, s, header())
        val f = out(ctx, "QR_${safe(s.name)}.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return f
    }

    /** One PNG per student (to send to the students), zipped. */
    fun qrZip(ctx: Context, title: String, students: List<Student>): File {
        val f = out(ctx, "QR_${safe(title)}.zip")
        ZipOutputStream(f.outputStream()).use { z ->
            students.forEachIndexed { i, s ->
                val bmp = Bitmap.createBitmap(600, 760, Bitmap.Config.ARGB_8888)
                val cv = Canvas(bmp); cv.drawColor(Color.WHITE)
                drawCard(cv, 12f, 12f, 588f, 748f, s, header())
                z.putNextEntry(ZipEntry("${i + 1}_${safe(s.name)}.png"))
                bmp.compress(Bitmap.CompressFormat.PNG, 100, z)
                z.closeEntry()
                bmp.recycle()
            }
        }
        return f
    }

    // ------------------------------------------------------------------ generic PDF table (right-to-left)
    class PCell(val text: String, val color: Int = Color.BLACK, val bold: Boolean = false, val alignStart: Boolean = false)

    /** [widths] are relative column widths, first column = right-most. */
    fun pdfTable(ctx: Context, fileName: String, title: String, lines: List<String>, heads: List<String>, widths: List<Float>, rows: List<List<PCell>>, landscape: Boolean = false): File {
        val pw = if (landscape) 842 else 595; val ph = if (landscape) 595 else 842
        val margin = 30f; val rowH = 22f
        val total = widths.sum(); val tw = pw - 2 * margin
        val colW = widths.map { it / total * tw }
        val doc = PdfDocument()
        var page: PdfDocument.Page? = null
        var cv: Canvas? = null
        var y = 0f; var pageNo = 0
        val line = Paint().apply { color = Color.rgb(203, 213, 225); strokeWidth = 0.7f }
        fun p(size: Float, color: Int = Color.BLACK, bold: Boolean = false, align: Paint.Align = Paint.Align.CENTER) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; textAlign = align; if (bold) typeface = Typeface.DEFAULT_BOLD }
        fun drawHead() {
            val c = cv!!
            c.drawRect(margin, y, pw - margin, y + rowH + 2, Paint().apply { color = INDIGO })
            var x = pw - margin
            heads.forEachIndexed { i, hd -> val tp = p(10.5f, Color.WHITE, true); fit(tp, hd, colW[i] - 4); c.drawText(hd, x - colW[i] / 2, y + 15f, tp); x -= colW[i] }
            y += rowH + 2
        }
        fun newPage() {
            page?.let { pg -> cv?.drawText("صفحة $pageNo", pw / 2f, ph - 14f, p(9f, Color.GRAY)); doc.finishPage(pg) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pageNo).create())
            cv = page!!.canvas
            y = margin + 10
            if (pageNo == 1) {
                Store.settings.institution.takeIf { it.isNotBlank() }?.let { cv!!.drawText(it, pw / 2f, y, p(11f, Color.DKGRAY)); y += 18 }
                cv!!.drawText(title, pw / 2f, y + 6, p(17f, INDIGO, true)); y += 26
                lines.filter { it.isNotBlank() }.forEach { cv!!.drawText(it, pw / 2f, y, p(11f, Color.DKGRAY)); y += 16 }
                y += 6
            }
            drawHead()
        }
        newPage()
        rows.forEachIndexed { ri, r ->
            if (y + rowH > ph - margin - 10) newPage()
            val c = cv!!
            if (ri % 2 == 0) c.drawRect(margin, y, pw - margin, y + rowH, Paint().apply { color = Color.rgb(241, 245, 249) })
            var x = pw - margin
            r.forEachIndexed { i, cell ->
                val w = colW.getOrElse(i) { 40f }
                val tp = p(10.5f, cell.color, cell.bold, if (cell.alignStart) Paint.Align.RIGHT else Paint.Align.CENTER)
                fit(tp, cell.text, w - 8)
                c.drawText(cell.text, if (cell.alignStart) x - 5 else x - w / 2, y + 15f, tp)
                x -= w
            }
            y += rowH
            c.drawLine(margin, y, pw - margin, y, line)
        }
        cv?.drawText("صفحة $pageNo", pw / 2f, ph - 14f, p(9f, Color.GRAY))
        page?.let { doc.finishPage(it) }
        val f = out(ctx, fileName)
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    // ------------------------------------------------------------------ generic XLSX (one sheet, right-to-left)
    /** Cell styles: 0 text, 1 header, 2 centred, 3 green, 4 red, 5 amber, 6 blue, 7 violet, 8 bold centred. */
    class XCell(val text: String, val style: Int = 2, val number: Boolean = false)

    private fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun colName(i: Int): String { var n = i; val sb = StringBuilder(); do { sb.insert(0, 'A' + n % 26); n = n / 26 - 1 } while (n >= 0); return sb.toString() }

    fun xlsx(ctx: Context, fileName: String, sheetName: String, title: String?, heads: List<String>, widths: List<Int>, rows: List<List<XCell>>): File {
        val sb = StringBuilder()
        var r = 1
        if (title != null) {
            sb.append("<row r=\"1\" ht=\"26\" customHeight=\"1\"><c r=\"A1\" s=\"9\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(title)}</t></is></c></row>")
            r = 2
        }
        val headRow = r
        sb.append("<row r=\"$r\" ht=\"34\" customHeight=\"1\">")
        heads.forEachIndexed { i, h -> sb.append("<c r=\"${colName(i)}$r\" s=\"1\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(h)}</t></is></c>") }
        sb.append("</row>")
        rows.forEach { row ->
            r++
            sb.append("<row r=\"$r\">")
            row.forEachIndexed { i, c ->
                val ref = "${colName(i)}$r"
                if (c.number && c.text.toDoubleOrNull() != null) sb.append("<c r=\"$ref\" s=\"${c.style}\"><v>${c.text}</v></c>")
                else sb.append("<c r=\"$ref\" s=\"${c.style}\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(c.text)}</t></is></c>")
            }
            sb.append("</row>")
        }
        val cols = widths.mapIndexed { i, w -> "<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>" }.joinToString("")
        val merge = if (title != null && heads.size > 1) "<mergeCells count=\"1\"><mergeCell ref=\"A1:${colName(heads.size - 1)}1\"/></mergeCells>" else ""
        val sheet = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
            "<sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\"><pane ySplit=\"$headRow\" topLeftCell=\"A${headRow + 1}\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>" +
            "<cols>$cols</cols><sheetData>$sb</sheetData>$merge</worksheet>"
        val border = "<border><left style=\"thin\"><color rgb=\"FFCBD5E1\"/></left><right style=\"thin\"><color rgb=\"FFCBD5E1\"/></right><top style=\"thin\"><color rgb=\"FFCBD5E1\"/></top><bottom style=\"thin\"><color rgb=\"FFCBD5E1\"/></bottom><diagonal/></border>"
        fun xf(font: Int, fill: Int, center: Boolean) =
            "<xf numFmtId=\"0\" fontId=\"$font\" fillId=\"$fill\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\">" +
                "<alignment ${if (center) "horizontal=\"center\" " else ""}vertical=\"center\" wrapText=\"1\"/></xf>"
        fun solid(rgb: String) = "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"$rgb\"/><bgColor indexed=\"64\"/></patternFill></fill>"
        val styles = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
            "<fonts count=\"8\"><font><sz val=\"11\"/><name val=\"Arial\"/></font>" +
            "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Arial\"/></font>" +
            "<font><b/><sz val=\"11\"/><color rgb=\"FF16A34A\"/><name val=\"Arial\"/></font>" +
            "<font><b/><sz val=\"11\"/><color rgb=\"FFDC2626\"/><name val=\"Arial\"/></font>" +
            "<font><b/><sz val=\"11\"/><color rgb=\"FFD97706\"/><name val=\"Arial\"/></font>" +
            "<font><b/><sz val=\"11\"/><color rgb=\"FF2563EB\"/><name val=\"Arial\"/></font>" +
            "<font><b/><sz val=\"11\"/><color rgb=\"FF7C3AED\"/><name val=\"Arial\"/></font>" +
            "<font><b/><sz val=\"14\"/><color rgb=\"FF312E81\"/><name val=\"Arial\"/></font></fonts>" +
            "<fills count=\"7\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill>" +
            solid("FF4338CA") + solid("FFDCFCE7") + solid("FFFEE2E2") + solid("FFFEF3C7") + solid("FFEEF2FF") + "</fills>" +
            "<borders count=\"2\"><border><left/><right/><top/><bottom/><diagonal/></border>$border</borders>" +
            "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
            "<cellXfs count=\"10\">" +
            xf(0, 0, false) + xf(1, 2, true) + xf(0, 0, true) + xf(2, 3, true) + xf(3, 4, true) + xf(4, 5, true) + xf(5, 6, true) + xf(6, 6, true) +
            "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\"/></xf>" +
            "<xf numFmtId=\"0\" fontId=\"7\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\"/></xf>" +
            "</cellXfs></styleSheet>"
        val types = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
            "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
            "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/></Types>"
        val rels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>"
        val wb = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
            "<bookViews><workbookView/></bookViews><sheets><sheet name=\"${esc(sheetName.take(30))}\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"
        val wbRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
            "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>"
        val f = out(ctx, fileName)
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, t: String) { z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            put("[Content_Types].xml", types); put("_rels/.rels", rels); put("xl/workbook.xml", wb)
            put("xl/_rels/workbook.xml.rels", wbRels); put("xl/styles.xml", styles); put("xl/worksheets/sheet1.xml", sheet)
        }
        return f
    }

    private fun statusStyle(s: String) = when (s) { "present" -> 3; "late" -> 5; "excused" -> 6; "leave" -> 7; else -> 4 }
    private fun statusColor(s: String) = when (s) { "present" -> GREEN; "late" -> AMBER; "excused" -> BLUE; "leave" -> VIOLET; else -> RED }
    private fun levelStyle(lv: Int) = when (lv) { 0 -> 2; 1 -> 5; else -> 4 }
    private fun levelColor(lv: Int) = when (lv) { 0 -> Color.DKGRAY; 1 -> AMBER; 2 -> Color.rgb(234, 88, 12); else -> RED }
    private fun subjectLine(s: Subject) = listOf(s.place(), s.teacher, s.semester, s.room).filter { it.isNotBlank() }.joinToString(" · ")

    // ------------------------------------------------------------------ reports
    /** Attendance register: a column per lecture + totals + warning level. */
    fun registerXlsx(ctx: Context, sub: Subject): File {
        val lecs = Store.lecturesOf(sub.id)
        val stats = Store.stats(sub.id)
        val list = stats.keys.mapNotNull { Store.student(it) }.sortedArabic()
        val heads = listOf("ت", "الاسم", "الرقم", "المجموعة") + lecs.map { "${it.title}\n${it.date}" } + listOf("حضور", "غياب", "بعذر/مجاز", "النسبة", "المستوى")
        val rows = list.mapIndexed { i, s ->
            val st = stats[s.id]!!
            val lv = Store.level(st.absent)
            listOf(XCell("${i + 1}", 8, true), XCell(s.name, 0), XCell(s.no.ifBlank { s.id }), XCell(s.grp.ifBlank { "—" })) +
                lecs.map { l -> if (s.id in l.members) Store.statusOf(l, s.id).let { XCell(STATUS_LABELS[it] ?: it, statusStyle(it)) } else XCell("—") } +
                listOf(XCell("${st.attended}", 8, true), XCell("${st.absent}", if (st.absent > 0) 4 else 8, true), XCell("${st.excused + st.leave}", 8, true),
                    XCell(st.pct?.let { "$it%" } ?: "—", 8), XCell(LEVEL_LABELS[lv], levelStyle(lv)))
        }
        return xlsx(ctx, "سجل_${safe(sub.name)}.xlsx", "سجل الحضور", "سجل حضور ${sub.name} — ${subjectLine(sub)}", heads,
            listOf(5, 30, 13, 10) + lecs.map { 15 } + listOf(8, 8, 11, 9, 13), rows)
    }

    /** Summary register (one row per student) as PDF. */
    fun registerPdf(ctx: Context, sub: Subject): File {
        val stats = Store.stats(sub.id)
        val list = stats.keys.mapNotNull { Store.student(it) }.sortedArabic()
        val n = Store.lecturesOf(sub.id).size
        val rows = list.mapIndexed { i, s ->
            val st = stats[s.id]!!; val lv = Store.level(st.absent)
            listOf(PCell("${i + 1}"), PCell(s.name, alignStart = true), PCell(s.grp.ifBlank { "—" }), PCell("${st.present}", GREEN), PCell("${st.late}", AMBER),
                PCell("${st.absent}", if (st.absent > 0) RED else Color.BLACK, true), PCell("${st.excused}", BLUE), PCell("${st.leave}", VIOLET),
                PCell(st.pct?.let { "$it%" } ?: "—", bold = true), PCell(LEVEL_LABELS[lv], levelColor(lv), lv > 0))
        }
        return pdfTable(ctx, "سجل_${safe(sub.name)}.pdf", "سجل حضور: ${sub.name}", listOf(subjectLine(sub), "عدد المحاضرات: $n · عدد الطلاب: ${list.size}"),
            listOf("ت", "الاسم", "المجموعة", "حاضر", "متأخر", "غائب", "بعذر", "مجاز", "النسبة", "المستوى"),
            listOf(0.6f, 4.2f, 1.1f, 0.9f, 0.9f, 0.9f, 0.9f, 0.9f, 1f, 1.5f), rows)
    }

    /** One lecture: every member with the status. */
    fun lecturePdf(ctx: Context, sub: Subject, l: Lecture): File {
        val list = Store.membersOf(l)
        val c = Store.counts(l)
        val rows = list.mapIndexed { i, s -> val st = Store.statusOf(l, s.id)
            listOf(PCell("${i + 1}"), PCell(s.name, alignStart = true), PCell(s.no.ifBlank { s.id }), PCell(s.grp.ifBlank { "—" }), PCell(STATUS_LABELS[st] ?: st, statusColor(st), true)) }
        return pdfTable(ctx, "${safe(sub.name)}_${safe(l.title)}.pdf", "${sub.name} — ${l.title}",
            listOf(subjectLine(sub), "${dayName(l.date)} ${l.date} · ${l.time}",
                "حاضر ${c["present"] ?: 0} · متأخر ${c["late"] ?: 0} · غائب ${c["absent"] ?: 0} · بعذر ${c["excused"] ?: 0} · مجاز ${c["leave"] ?: 0} · المجموع ${list.size}"),
            listOf("ت", "الاسم", "الرقم", "المجموعة", "الحالة"), listOf(0.6f, 4.5f, 1.6f, 1.1f, 1.4f), rows)
    }

    fun lectureXlsx(ctx: Context, sub: Subject, l: Lecture): File {
        val list = Store.membersOf(l)
        val rows = list.mapIndexed { i, s -> val st = Store.statusOf(l, s.id)
            listOf(XCell("${i + 1}", 8, true), XCell(s.name, 0), XCell(s.no.ifBlank { s.id }), XCell(s.grp.ifBlank { "—" }), XCell(STATUS_LABELS[st] ?: st, statusStyle(st)), XCell("", 0)) }
        return xlsx(ctx, "${safe(sub.name)}_${safe(l.title)}.xlsx", l.title, "${sub.name} — ${l.title} — ${l.date}",
            listOf("ت", "الاسم", "الرقم", "المجموعة", "الحالة", "ملاحظات"), listOf(5, 32, 14, 10, 13, 24), rows)
    }

    // ------------------------------------------------------------------ scanned (attending) students of one lecture
    private fun attendees(l: Lecture) = Store.membersOf(l).filter { Store.statusOf(l, it.id).let { s -> s == "present" || s == "late" } }

    /** PDF list of the students recorded present / late in a lecture. */
    fun attendeesPdf(ctx: Context, sub: Subject, l: Lecture): File {
        val list = attendees(l)
        val rows = list.mapIndexed { i, s -> val st = Store.statusOf(l, s.id)
            listOf(PCell("${i + 1}"), PCell(s.name, alignStart = true), PCell(s.no.ifBlank { s.id }), PCell(s.grp.ifBlank { "—" }), PCell(STATUS_LABELS[st] ?: st, statusColor(st), true), PCell("")) }
        return pdfTable(ctx, "الحاضرون_${safe(sub.name)}_${safe(l.title)}.pdf", "الطلبة الحاضرون — ${sub.name}",
            listOf(subjectLine(sub), "${l.title} · ${dayName(l.date)} ${l.date} · ${l.time}", "عدد الحاضرين ${list.size} من ${l.members.size}"),
            listOf("ت", "الاسم", "الرقم", "المجموعة", "الحالة", "التوقيع"), listOf(0.6f, 4.2f, 1.6f, 1.1f, 1.2f, 1.6f), rows)
    }

    /** Word (.docx) list of the students recorded present / late, right-to-left, ready to edit and print. */
    fun attendeesDocx(ctx: Context, sub: Subject, l: Lecture): File {
        val list = attendees(l)
        val inst = Store.settings.institution
        fun run(t: String, bold: Boolean = false, size: Int = 24, color: String? = null) =
            "<w:r><w:rPr><w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\" w:cs=\"Arial\"/>" + (if (bold) "<w:b/><w:bCs/>" else "") +
            (if (color != null) "<w:color w:val=\"$color\"/>" else "") + "<w:sz w:val=\"$size\"/><w:szCs w:val=\"$size\"/><w:rtl/></w:rPr><w:t xml:space=\"preserve\">${esc(t)}</w:t></w:r>"
        fun para(content: String, align: String = "right", after: Int = 80) =
            "<w:p><w:pPr><w:bidi/><w:spacing w:after=\"$after\"/><w:jc w:val=\"$align\"/></w:pPr>$content</w:p>"
        fun cell(t: String, w: Int, head: Boolean = false, color: String? = null, center: Boolean = true) =
            "<w:tc><w:tcPr><w:tcW w:w=\"$w\" w:type=\"dxa\"/>" + (if (head) "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"477A6D\"/>" else "") +
            "<w:vAlign w:val=\"center\"/></w:tcPr>" + para(run(t, head, 22, if (head) "FFFFFF" else color), if (center) "center" else "right", 0) + "</w:tc>"
        val widths = listOf(700, 4300, 1700, 1100, 1100, 1700)
        val heads = listOf("ت", "الاسم", "الرقم", "المجموعة", "الحالة", "التوقيع")
        val sb = StringBuilder()
        sb.append("<w:tbl><w:tblPr><w:bidiVisual/><w:tblW w:w=\"${widths.sum()}\" w:type=\"dxa\"/><w:jc w:val=\"center\"/><w:tblBorders>")
        listOf("top", "left", "bottom", "right", "insideH", "insideV").forEach { sb.append("<w:$it w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"BFC5CC\"/>") }
        sb.append("</w:tblBorders><w:tblCellMar><w:top w:w=\"60\" w:type=\"dxa\"/><w:bottom w:w=\"60\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr><w:tblGrid>")
        widths.forEach { sb.append("<w:gridCol w:w=\"$it\"/>") }
        sb.append("</w:tblGrid><w:tr><w:trPr><w:tblHeader/></w:trPr>")
        heads.forEachIndexed { i, h -> sb.append(cell(h, widths[i], head = true)) }
        sb.append("</w:tr>")
        list.forEachIndexed { i, s ->
            val st = Store.statusOf(l, s.id)
            sb.append("<w:tr>")
            sb.append(cell("${i + 1}", widths[0])); sb.append(cell(s.name, widths[1], center = false)); sb.append(cell(s.no.ifBlank { s.id }, widths[2]))
            sb.append(cell(s.grp.ifBlank { "—" }, widths[3])); sb.append(cell(STATUS_LABELS[st] ?: st, widths[4], color = if (st == "late") "D97706" else "2F9E6B")); sb.append(cell("", widths[5]))
            sb.append("</w:tr>")
        }
        sb.append("</w:tbl>")
        val body = (if (inst.isNotBlank()) para(run(inst, true, 26, "477A6D"), "center") else "") +
            para(run("الطلبة الحاضرون — ${sub.name}", true, 32), "center") +
            para(run(subjectLine(sub), size = 22, color = "555555"), "center") +
            para(run("${l.title} · ${dayName(l.date)} ${l.date} · ${l.time} · عدد الحاضرين ${list.size} من ${l.members.size}", size = 22, color = "555555"), "center", 200) +
            sb + para(run(""), after = 300) +
            para(run("توقيع التدريسي: " + Store.settings.teacher.ifBlank { "........................" }, size = 22))
        val doc = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" +
            body + "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1000\" w:right=\"900\" w:bottom=\"1000\" w:left=\"900\" w:header=\"500\" w:footer=\"500\" w:gutter=\"0\"/><w:bidi/></w:sectPr></w:body></w:document>"
        val f = out(ctx, "الحاضرون_${safe(sub.name)}_${safe(l.title)}.docx")
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, t: String) { z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            put("[Content_Types].xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>")
            put("_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>")
            put("word/document.xml", doc)
        }
        return f
    }

    /** Students who reached a warning level, across all subjects. */
    fun warningsPdf(ctx: Context, list: List<Store.Warning>): File {
        val rows = list.mapIndexed { i, w -> listOf(PCell("${i + 1}"), PCell(w.student.name, alignStart = true), PCell(w.student.section().label()), PCell(w.subject.name),
            PCell("${w.absent}", RED, true), PCell(LEVEL_LABELS[w.level], levelColor(w.level), true)) }
        val s = Store.settings
        return pdfTable(ctx, "الإنذارات_${today()}.pdf", "قائمة التنبيهات والإنذارات", listOf("تنبيه عند ${s.notice} غيابات · إنذار أولي عند ${s.warn} · إنذار نهائي عند ${s.critical}", "تاريخ التقرير: ${today()}"),
            listOf("ت", "الاسم", "القسم والمرحلة والمجموعة", "المادة", "الغيابات", "المستوى"), listOf(0.6f, 3.4f, 3.2f, 2.4f, 1f, 1.5f), rows, landscape = true)
    }

    fun warningsXlsx(ctx: Context, list: List<Store.Warning>): File {
        val rows = list.mapIndexed { i, w -> listOf(XCell("${i + 1}", 8, true), XCell(w.student.name, 0), XCell(w.student.dept), XCell(w.student.stage), XCell(w.student.grp.ifBlank { "—" }),
            XCell(w.subject.name, 0), XCell("${w.absent}", 4, true), XCell(LEVEL_LABELS[w.level], levelStyle(w.level))) }
        return xlsx(ctx, "الإنذارات_${today()}.xlsx", "الإنذارات", "قائمة التنبيهات والإنذارات — ${today()}",
            listOf("ت", "الاسم", "القسم", "المرحلة", "المجموعة", "المادة", "الغيابات", "المستوى"), listOf(5, 30, 16, 16, 10, 22, 9, 13), rows)
    }

    /** All students (or a template when the list is empty) — same columns as the import file, plus the QR id. */
    fun studentsXlsx(ctx: Context, list: List<Student>, template: Boolean = false): File {
        val rows = if (template) listOf(listOf(XCell("1", 8), XCell("مثال: علي حسين كاظم", 0), XCell("التمريض"), XCell("المرحلة الأولى"), XCell("A"), XCell(""), XCell("")))
        else list.mapIndexed { i, s -> listOf(XCell("${i + 1}", 8, true), XCell(s.name, 0), XCell(s.dept), XCell(s.stage), XCell(s.grp), XCell(s.no), XCell(s.phone), XCell(s.id)) }
        val heads = listOf("ت", "الاسم", "القسم", "المرحلة", "المجموعة", "الرقم الجامعي", "رقم الهاتف") + if (template) emptyList() else listOf("رمز QR")
        return xlsx(ctx, if (template) "قالب_ملف_الطلاب.xlsx" else "الطلاب_${today()}.xlsx", "الطلاب", null, heads, listOf(5, 32, 16, 16, 10, 16, 15, 12), rows)
    }
}
