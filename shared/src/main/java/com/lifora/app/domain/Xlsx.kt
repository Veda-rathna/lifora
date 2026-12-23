package com.lifora.app.domain

import java.io.ByteArrayInputStream
import java.io.StringReader
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

/** The file is not a readable .xlsx (web: read-excel-file InvalidSpreadsheetError). */
class InvalidSpreadsheetError(message: String) : Exception(message)

/**
 * Reads the first sheet of an .xlsx file into rows of cells, the way the web app's `read-excel-file` (`readSheet`) does.
 * Uses only java.util.zip and javax.xml (SAX). A cell is `null` (empty), a `String` (trimmed), a `Double`, a `Boolean`,
 * or a `LocalDateTime` holding the UTC fields of a date cell (web: `Date`, read with getUTC*).
 * Excel date serials (cells with a date number format) become dates; the 1904 date system is honoured.
 */
object Xlsx {
    private const val MAX_ENTRY_BYTES = 128L * 1024 * 1024

    fun readSheet(bytes: ByteArray, sheet: Int = 1): List<List<Any?>> {
        val contents = unzip(bytes)
        fun need(path: String): ByteArray = contents[path] ?: throw InvalidSpreadsheetError("\"$path\" file not found inside the `.xlsx` file")
        val filePaths = parseFilePaths(need("xl/_rels/workbook.xml.rels"))
        val info = parseSpreadsheetInfo(need("xl/workbook.xml"))
        val sharedStrings = contents[filePaths.sharedStrings ?: "xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val styles = contents[filePaths.styles ?: "xl/styles.xml"]?.let { parseStyles(it) } ?: emptyList()
        if (sheet < 1 || sheet > info.sheets.size) throw InvalidSpreadsheetError("Sheet not found: $sheet. Available sheets: ${info.sheets.joinToString { it.name }}")
        val relationId = info.sheets[sheet - 1].relationId
        val path = filePaths.sheets[relationId] ?: return emptyList()
        return parseSheet(need(path), SheetEnv(sharedStrings, styles, info.epoch1904))
    }

    // ---------- zip ----------

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val out = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                val name = e.name
                if (e.isDirectory || !(name.startsWith("xl/") && (name.endsWith(".xml") || name.endsWith(".rels")))) continue
                val buf = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val n = zin.read(chunk)
                    if (n < 0) break
                    total += n
                    if (total > MAX_ENTRY_BYTES) throw InvalidSpreadsheetError("\"$name\" is too large")
                    buf.write(chunk, 0, n)
                }
                out[name] = buf.toByteArray()
            }
        }
        if (out.isEmpty()) throw InvalidSpreadsheetError("Not an .xlsx file")
        return out
    }

    // ---------- xml ----------

    /** Name without its namespace prefix ("x:c" -> "c", "r:id" -> "id"); xmlns declarations are dropped for attributes. */
    private fun local(name: String): String = name.substringAfter(':')

    private class Handlers(
        val onOpen: (String, Map<String, String>) -> Unit,
        val onClose: (String) -> Unit,
        val onText: (String) -> Unit,
    )

    private fun parseXml(bytes: ByteArray, h: Handlers) {
        val factory = SAXParserFactory.newInstance()
        factory.isNamespaceAware = false
        for ((feature, value) in listOf(
            "http://apache.org/xml/features/disallow-doctype-decl" to true,
            "http://xml.org/sax/features/external-general-entities" to false,
            "http://xml.org/sax/features/external-parameter-entities" to false,
        )) {
            try { factory.setFeature(feature, value) } catch (_: Exception) { /* not supported on this parser */ }
        }
        val text = StringBuilder()
        fun flush() { if (text.isNotEmpty()) { val t = text.toString(); text.setLength(0); h.onText(t) } }
        val handler = object : DefaultHandler() {
            override fun startElement(uri: String?, localName: String?, qName: String, a: Attributes) {
                flush()
                val attrs = LinkedHashMap<String, String>()
                for (i in 0 until a.length) {
                    val n = a.getQName(i)
                    if (n == "xmlns" || n.startsWith("xmlns:")) continue
                    attrs[local(n)] = a.getValue(i)
                }
                h.onOpen(local(qName), attrs)
            }
            override fun endElement(uri: String?, localName: String?, qName: String) { flush(); h.onClose(local(qName)) }
            override fun characters(ch: CharArray, start: Int, length: Int) { text.append(ch.concatToString(start, start + length)) }
            override fun resolveEntity(publicId: String?, systemId: String?): InputSource = InputSource(StringReader(""))
        }
        try {
            factory.newSAXParser().parse(ByteArrayInputStream(bytes), handler)
        } catch (e: InvalidSpreadsheetError) {
            throw e
        } catch (e: Exception) {
            throw InvalidSpreadsheetError(e.message ?: "Invalid XML")
        }
    }

    // ---------- small parsers ----------

    private val ESCAPED = JsRegex.re("""_x([0-9A-Fa-f]{4})_""")

    /** `_xHHHH_` escapes of ST_Xstring. */
    private fun unescapeXlsxString(s: String): String =
        if ('_' !in s || !s.contains("_x")) s else ESCAPED.replace(s) { m -> m.groupValues[1].toInt(16).toChar().toString() }

    private fun parseBoolean(s: String): Boolean = when (s) {
        "1", "true" -> true
        "0", "false" -> false
        else -> throw InvalidSpreadsheetError("Not a boolean: $s")
    }

    private const val REL_T = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/"
    private const val REL_S = "http://purl.oclc.org/ooxml/officeDocument/relationships/"

    private class FilePaths(val sheets: Map<String, String>, val sharedStrings: String?, val styles: String?)

    private fun parseFilePaths(bytes: ByteArray): FilePaths {
        val sheets = LinkedHashMap<String, String>()
        var shared: String? = null
        var styles: String? = null
        fun target(p: String) = if (p.startsWith("/")) p.substring(1) else "xl/$p"
        parseXml(bytes, Handlers({ tag, a ->
            if (tag == "Relationship") {
                val type = a["Type"] ?: ""
                val tg = a["Target"] ?: return@Handlers
                when (type) {
                    REL_T + "styles", REL_S + "styles" -> styles = target(tg)
                    REL_T + "sharedStrings", REL_S + "sharedStrings" -> shared = target(tg)
                    REL_T + "worksheet", REL_S + "worksheet" -> sheets[a["Id"] ?: ""] = target(tg)
                }
            }
        }, {}, {}))
        return FilePaths(sheets, shared, styles)
    }

    private class SheetRef(val name: String, val relationId: String)
    private class Info(val epoch1904: Boolean, val sheets: List<SheetRef>)

    private fun parseSpreadsheetInfo(bytes: ByteArray): Info {
        var epoch = false
        var seenPr = false
        val sheets = ArrayList<SheetRef>()
        parseXml(bytes, Handlers({ tag, a ->
            if (tag == "workbookPr") {
                if (!seenPr) { seenPr = true; val d = a["date1904"]; if (!d.isNullOrEmpty()) epoch = parseBoolean(d) }
            } else if (tag == "sheet") {
                val n = a["name"]
                if (!n.isNullOrEmpty()) sheets.add(SheetRef(unescapeXlsxString(n), a["id"] ?: ""))
            }
        }, {}, {}))
        return Info(epoch, sheets)
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val strings = ArrayList<String>()
        var inSi = false; var t = false; var r = false; var rPh = false
        var cur = ""
        parseXml(bytes, Handlers({ tag, _ ->
            if (tag == "si") { inSi = true; t = false; r = false; rPh = false; cur = "" }
            else if (inSi) when (tag) { "t" -> t = true; "r" -> r = true; "rPh" -> rPh = true }
        }, { tag ->
            if (tag == "si") { strings.add(unescapeXlsxString(cur)); inSi = false }
            else if (inSi) when (tag) { "t" -> t = false; "r" -> r = false; "rPh" -> rPh = false }
        }, { text ->
            if (inSi && !rPh && t) { if (r) cur += text else cur = text }
        }))
        return strings
    }

    private class NumFmt(val id: Int, val template: String?)
    private class Style(val numberFormat: NumFmt?, val xfId: Int = 0)

    /** One entry per `cellXfs/xf`, merged with its `cellStyleXfs` parent like the library does. */
    private fun parseStyles(bytes: ByteArray): List<Style?> {
        val numFmts = HashMap<Int, NumFmt>()
        val base = ArrayList<Style>()
        val styles = ArrayList<Style>()
        var inCellStyleXfs = false
        var inCellXfs = false
        fun cellStyle(a: Map<String, String>, withFormats: Boolean): NumFmt? {
            val s = a["numFmtId"]
            if (s.isNullOrEmpty()) return null
            val n = JsNumber.toNumber(s).let { if (it.isNaN()) -1 else it.toInt() }
            return (if (withFormats) numFmts[n] else null) ?: NumFmt(n, null)
        }
        parseXml(bytes, Handlers({ tag, a ->
            when (tag) {
                "numFmt" -> {
                    val id = JsNumber.toNumber(a["numFmtId"] ?: "").let { if (it.isNaN()) -1 else it.toInt() }
                    numFmts[id] = NumFmt(id, if (id >= 100) unescapeXlsxString(a["formatCode"] ?: "") else null)
                }
                "cellStyleXfs" -> inCellStyleXfs = true
                "cellXfs" -> inCellXfs = true
                "xf" -> if (inCellStyleXfs) base.add(Style(cellStyle(a, false)))
                else if (inCellXfs) {
                    val x = a["xfId"]?.takeIf { it.isNotEmpty() }?.let { JsNumber.toNumber(it).let { d -> if (d.isNaN()) 0 else d.toInt() } } ?: 0
                    styles.add(Style(cellStyle(a, true), x))
                }
            }
        }, { tag ->
            if (tag == "cellStyleXfs") inCellStyleXfs = false else if (tag == "cellXfs") inCellXfs = false
        }, {}))
        return styles.map { st ->
            if (st.xfId != 0) Style(st.numberFormat ?: base.getOrNull(st.xfId)?.numberFormat) else st
        }
    }

    // ---------- date formats ----------

    private val BUILT_IN_DATE_IDS: Set<Int> =
        (listOf(14, 15, 16, 17, 18, 19, 20, 21, 22, 45, 46, 47) + (27..36) + (50..58) + (71..81)).toSet()
    private val DATE_TOKENS = setOf(
        "s", "ss", "m", "mm", "h", "hh", "am", "pm", "a", "p", "d", "dd", "ddd", "dddd", "aaa", "aaaa", "aaaaa",
        "mmm", "mmmm", "mmmmm", "y", "yy", "yyyy", "e", "ee", "eeee", "g", "gg", "ggg", "b", "bb", "bbbb",
    )
    private val F_POSTFIX = JsRegex.re(""";@$""")
    private val F_ESCAPED = JsRegex.re("""\\.""")
    private val F_QUOTED = JsRegex.re(""""[^"]*"""")
    private val F_FRACTION = JsRegex.re("""(\[([smh])\2*\]|[smh]{1,2})[\.\,]00?0?""")
    private val F_BRACKET_SMH = JsRegex.re("""\[([smh])\1*\]""")
    private val F_BRACKET_ANY = JsRegex.re("""\[[^\]]*\]""")
    private val F_G_BEFORE_E = JsRegex.re("""g(?=e)""")
    private val F_SPLIT = JsRegex.re("""[^a-z0#\?%]+""")

    /** isDateFormatTemplate from read-excel-file: does a number format template format a date? */
    internal fun isDateFormatTemplate(template0: String): Boolean {
        var template = template0.lowercase()
        template = F_POSTFIX.replace(template, "")
        template = F_ESCAPED.replace(template, " ")
        return template.split(';').any { sub0 ->
            var sub = F_QUOTED.replace(sub0, " ")
            sub = F_FRACTION.replace(sub, "$1")
            sub = F_BRACKET_SMH.replace(sub, "$1")
            sub = F_BRACKET_ANY.replace(sub, "")
            sub = F_G_BEFORE_E.replace(sub, "g ")
            val tokens = F_SPLIT.split(sub).filter { it.isNotEmpty() }
            tokens.isNotEmpty() && tokens.all { it in DATE_TOKENS }
        }
    }

    private fun isDateFormatStyle(style: Style, cache: MutableMap<Int, Boolean>): Boolean {
        val nf = style.numberFormat ?: return false
        if (nf.id in BUILT_IN_DATE_IDS) return true
        val tpl = nf.template
        if (!tpl.isNullOrEmpty()) return cache.getOrPut(nf.id) { isDateFormatTemplate(tpl) }
        return false
    }

    /** Excel serial date -> epoch millis (parseExcelTimestamp). */
    internal fun parseExcelTimestamp(serial0: Double, epoch1904: Boolean): Long {
        var serial = serial0
        if (epoch1904) serial += 1 + 1 + (1904 - 1900) * 365
        val days = serial - 1 - (if (serial >= 60) 1 else 0) - ((1970 - 1900) * 365 + 17)
        return Math.floor(days * 86_400_000.0 + 0.5).toLong()
    }

    private fun utc(ms: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneOffset.UTC)

    private val ISO_TIME = JsRegex.re("""^(\d{2}):(\d{2})(?::(\d{2})(\.\d+)?)?$""")
    private val ISO_DATE_TIME_NO_ZONE = JsRegex.re("""^\d{4}-\d{2}-\d{2}T[\d:.]+$""")

    /** Cell type "d": an ISO date, date-time or time of day. Null when it cannot be read. */
    private fun parseDateString(s: String, epoch1904: Boolean): Long? {
        val tm = ISO_TIME.find(s)
        if (tm != null) {
            val h = tm.groupValues[1].toInt(); val mi = tm.groupValues[2].toInt()
            val sec = tm.groupValues[3].ifEmpty { "0" }.toInt()
            val frac = tm.groupValues[4].ifEmpty { "0" }.toDouble()
            if (h > 23 || mi > 59 || sec > 59) return null
            return parseExcelTimestamp((h * 3600 + mi * 60 + sec + frac) / 86_400.0, epoch1904)
        }
        val str = if (ISO_DATE_TIME_NO_ZONE.containsMatchIn(s)) s + "Z" else s
        return try { Instant.parse(str).toEpochMilli() } catch (_: Exception) {
            try { OffsetDateTime.parse(str).toInstant().toEpochMilli() } catch (_: Exception) {
                try { java.time.LocalDate.parse(str).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() } catch (_: Exception) { null }
            }
        }
    }

    // ---------- sheet ----------

    private class SheetEnv(val sharedStrings: List<String>, val styles: List<Style?>, val epoch1904: Boolean)

    private val EMPTY = Any()  // marker for "no value"

    /** `A1` -> (row 1, column 1). */
    private fun parseCellAddress(a: String): Pair<Int, Int> {
        var col = 0
        var i = 0
        while (i < a.length) {
            val c = a[i]
            if (c in '0'..'9') {
                val row = JsNumber.toNumber(a.substring(i))
                if (row.isNaN()) break
                return row.toInt() to col
            }
            col = col * 26 + (c.code - 64)
            i++
        }
        throw InvalidSpreadsheetError("Invalid cell address: \"$a\"")
    }

    private fun isNum(s: String?) = !s.isNullOrEmpty()

    /** parseCell + repair + trim, returning the cell value (null = empty) or throwing. */
    private fun cellValue(t: String?, s: String?, v: String?, inlineString: String?, env: SheetEnv, cache: MutableMap<Int, Boolean>): Any? {
        val type = if (t.isNullOrEmpty()) "n" else t
        fun trimmed(x: String): Any? { val y = JsRegex.trim(x); return if (y.isEmpty()) null else y }
        return when (type) {
            "str" -> if (v == null || v.isEmpty()) null else trimmed(v)
            "inlineStr" -> if (inlineString == null) null else trimmed(inlineString)
            "s" -> {
                if (v.isNullOrEmpty()) return null
                val idx = JsNumber.toNumber(v)
                val str = if (idx.isNaN() || idx < 0 || idx != Math.floor(idx) || idx >= env.sharedStrings.size) null else env.sharedStrings[idx.toInt()]
                if (str == null) throw InvalidSpreadsheetError("VALUE_INVALID")
                trimmed(str)
            }
            "b" -> if (v.isNullOrEmpty()) null else try { parseBoolean(v) } catch (_: InvalidSpreadsheetError) { throw InvalidSpreadsheetError("VALUE_INVALID") }
            "e" -> null
            "d" -> {
                if (v.isNullOrEmpty()) return null
                val ms = parseDateString(v, env.epoch1904) ?: throw InvalidSpreadsheetError("VALUE_INVALID")
                utc(ms)
            }
            "n" -> {
                if (v.isNullOrEmpty()) return null
                if (!s.isNullOrEmpty()) {
                    val sid = JsNumber.toNumber(s)
                    val style = if (sid.isNaN() || sid < 0 || sid != Math.floor(sid)) null else env.styles.getOrNull(sid.toInt())
                    if (style == null) throw InvalidSpreadsheetError("FORMAT_INVALID")
                    if (isDateFormatStyle(style, cache)) {
                        val ts = JsNumber.toNumber(v)
                        if (ts.isNaN()) throw InvalidSpreadsheetError("VALUE_INVALID")
                        return utc(parseExcelTimestamp(ts, env.epoch1904))
                    }
                }
                val n = JsNumber.toNumber(v)
                if (n.isNaN()) throw InvalidSpreadsheetError("VALUE_INVALID")
                n
            }
            else -> throw InvalidSpreadsheetError("TYPE_INVALID")
        }
    }

    private fun parseSheet(bytes: ByteArray, env: SheetEnv): List<List<Any?>> {
        val cache = HashMap<Int, Boolean>()
        val rows = ArrayList<MutableList<Any?>>()
        var inSheetData = false
        var rowNumber = 0
        var row: MutableList<Any?>? = null
        var prevRow = 0; var prevCol = 0
        var rowCount = 0; var columnCount = 0; var dataRowCount = 0; var dataColumnCount = 0
        // current cell
        var c = false; var cAttrs: Map<String, String> = emptyMap()
        var v = false; var isTag = false; var t = false; var r = false; var rPh = false
        var vText: String? = null; var inline: String? = null

        fun closeCell() {
            val a = cAttrs
            val addr: Pair<Int, Int> = a["r"]?.takeIf { it.isNotEmpty() }?.let { parseCellAddress(it) } ?: run {
                if (rowNumber == 0) rowNumber = rows.size + 1
                rowNumber to (if (prevRow == rowNumber) prevCol + 1 else 1)
            }
            val value = cellValue(a["t"], a["s"], vText, inline, env, cache)
            val (cr, cc) = addr
            if (cr < prevRow || (cr == prevRow && cc <= prevCol)) throw InvalidSpreadsheetError("Out-of-place <c/> at row $cr col $cc follows <c/> at row $prevRow col $prevCol")
            prevRow = cr; prevCol = cc
            if (rowNumber == 0) rowNumber = cr
            if (value != null) {
                val rw = row ?: ArrayList<Any?>().also { row = it }
                while (cc > rw.size + 1) rw.add(null)
                rw.add(value)
                if (cc > dataColumnCount) dataColumnCount = cc
            }
            if (cc > columnCount) columnCount = cc
            c = false
        }

        parseXml(bytes, Handlers({ tag, a ->
            if (tag == "sheetData") { inSheetData = true }
            else if (inSheetData) {
                if (tag == "row") {
                    val rn = a["r"]
                    if (!rn.isNullOrEmpty()) rowNumber = JsNumber.toNumber(rn).let { if (it.isNaN()) 0 else it.toInt() }
                    row = ArrayList()
                } else if (tag == "c") {
                    c = true; cAttrs = a
                    v = false; isTag = false; t = false; r = false; rPh = false; vText = null; inline = null
                } else if (c) when (tag) {
                    "v" -> v = true
                    "is" -> { isTag = true; inline = "" }
                    "t" -> t = true
                    "r" -> r = true
                    "rPh" -> rPh = true
                }
            }
        }, { tag ->
            if (inSheetData) {
                if (tag == "row") {
                    val rw = row ?: ArrayList()
                    if (rowNumber != 0) {
                        if (rowNumber <= rows.size) throw InvalidSpreadsheetError("Out-of-place <row/> number $rowNumber follows <row/> number ${rows.size}")
                        while (rowNumber > rows.size + 1) rows.add(ArrayList())
                    } else rowNumber = rows.size + 1
                    rows.add(rw)
                    if (rw.isNotEmpty()) dataRowCount = rowNumber
                    if (rowNumber > rowCount) rowCount = rowNumber
                    row = null; rowNumber = 0
                } else if (tag == "c") {
                    closeCell()
                } else if (c) when (tag) {
                    "v" -> { v = false; if (vText == null) vText = ""; if (cAttrs["t"] == "str") vText = unescapeXlsxString(vText!!) }
                    "is" -> { isTag = false; inline = unescapeXlsxString(inline ?: "") }
                    "t" -> t = false
                    "r" -> r = false
                    "rPh" -> rPh = false
                }
            }
        }, { text ->
            if (inSheetData && c) {
                if (v) vText = text
                else if (isTag) { if (rPh) { /* phonetic text is ignored */ } else if (t) { if (r) inline = (inline ?: "") + text else inline = text } }
            }
        }))
        var out: List<MutableList<Any?>> = rows
        if (dataRowCount < rowCount) out = out.subList(0, dataRowCount)
        if (dataColumnCount < columnCount) for (rw in out) while (rw.size > dataColumnCount) rw.removeAt(rw.size - 1)
        for (rw in out) while (rw.size < dataColumnCount) rw.add(null)
        return out
    }
}
