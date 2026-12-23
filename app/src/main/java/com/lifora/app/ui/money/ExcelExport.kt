package com.lifora.app.ui.money

import com.lifora.app.domain.money
import com.lifora.app.domain.MoneyStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.domain.Dates
import com.lifora.app.domain.ExportData
import com.lifora.app.domain.Finance
import com.lifora.app.domain.InputsParse
import com.lifora.app.domain.Range
import com.lifora.app.domain.Sheet
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.shell.Ask
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A minimal SpreadsheetML (.xlsx) writer: one worksheet per [Sheet], bold sticky header row, dates and money formatted. java.util.zip only. */
internal object XlsxWriter {
    private const val DATE_FORMAT = "dd mmm yyyy"

    private fun esc(s: String): String {
        val b = StringBuilder(s.length)
        for (ch in s) when {
            ch == '&' -> b.append("&amp;"); ch == '<' -> b.append("&lt;"); ch == '>' -> b.append("&gt;"); ch == '"' -> b.append("&quot;")
            ch.code < 32 && ch != '\n' && ch != '\t' && ch != '\r' -> {} // not allowed in XML 1.0
            else -> b.append(ch)
        }
        return b.toString()
    }

    /** "A", "B" ... "AA" for a zero-based column. */
    internal fun colName(i: Int): String { var n = i; var s = ""; do { s = ('A' + n % 26) + s; n = n / 26 - 1 } while (n >= 0); return s }

    /** Excel day number (days since 1899-12-30) of a 'YYYY-MM-DD' date. */
    internal fun serial(date: String): Long = Dates.toLocal(date).toEpochDay() + 25569

    fun build(sheets: List<Sheet>, currency: MoneyStyle): ByteArray {
        val sym = currency.sign
        val moneyFormat = "#,##0" + currency.currency.digits.let { if (it > 0) "." + "0".repeat(it) else "" }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            fun put(name: String, text: String) { z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            val xml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
            put("[Content_Types].xml", xml + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
                sheets.indices.joinToString("") { "<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" } + "</Types>")
            put("_rels/.rels", xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            put("xl/workbook.xml", xml + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>" +
                sheets.mapIndexed { i, s -> "<sheet name=\"${esc(sheetName(s.name))}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>" }.joinToString("") + "</sheets></workbook>")
            put("xl/_rels/workbook.xml.rels", xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                sheets.indices.joinToString("") { "<Relationship Id=\"rId${it + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${it + 1}.xml\"/>" } +
                "<Relationship Id=\"rId${sheets.size + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>")
            // cellXfs: 0 normal, 1 bold header, 2 date, 3 money
            put("xl/styles.xml", xml + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
                "<numFmts count=\"2\"><numFmt numFmtId=\"164\" formatCode=\"$DATE_FORMAT\"/><numFmt numFmtId=\"165\" formatCode=\"${esc(moneyFormat)}\"/></numFmts>" +
                "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>" +
                "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills>" +
                "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
                "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
                "<cellXfs count=\"4\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
                "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>" +
                "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>" +
                "<xf numFmtId=\"165\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/></cellXfs>" +
                "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>")
            sheets.forEachIndexed { n, s ->
                val b = StringBuilder(xml)
                b.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
                b.append("<sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>")
                b.append("<cols>")
                s.columns.forEachIndexed { i, c -> b.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"${c.width}\" customWidth=\"1\"/>") }
                b.append("</cols><sheetData><row r=\"1\">")
                s.columns.forEachIndexed { i, c ->
                    val h = if (c.type == "money") "${c.header} ($sym)" else c.header
                    b.append("<c r=\"${colName(i)}1\" t=\"inlineStr\" s=\"1\"><is><t>${esc(h)}</t></is></c>")
                }
                b.append("</row>")
                s.rows.forEachIndexed { r, row ->
                    b.append("<row r=\"${r + 2}\">")
                    s.columns.forEachIndexed { i, c ->
                        val v = row[c.key]
                        val ref = "${colName(i)}${r + 2}"
                        when {
                            v == null || v == "" -> {}
                            c.type == "date" && v is String -> b.append("<c r=\"$ref\" s=\"2\"><v>${serial(v)}</v></c>")
                            c.type == "money" && v is Number -> b.append("<c r=\"$ref\" s=\"3\"><v>${num(v.toDouble())}</v></c>")
                            v is Number -> b.append("<c r=\"$ref\"><v>${num(v.toDouble())}</v></c>")
                            else -> b.append("<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(v.toString())}</t></is></c>")
                        }
                    }
                    b.append("</row>")
                }
                b.append("</sheetData></worksheet>")
                put("xl/worksheets/sheet${n + 1}.xml", b.toString())
            }
        }
        return out.toByteArray()
    }

    private fun num(d: Double): String = if (d == Math.floor(d) && Math.abs(d) < 1e15) d.toLong().toString() else d.toString()

    /** Sheet names: at most 31 characters, none of : \ / ? * [ ]. */
    private fun sheetName(n: String) = n.take(31).replace(Regex("[:\\\\/?*\\[\\]]"), " ")
}

private class PendingFile(val bytes: ByteArray, val done: (Boolean) -> Unit)

/**
 * Saves a made file where the person picks, then calls `done(true)` once it is written (false: cancelled or not written).
 * The caller must stay on screen until then: a dialog that closes right after asking drops the picker's answer and leaves an empty file.
 */
@Composable
internal fun rememberExportSaver(mime: String): (String, ByteArray, (Boolean) -> Unit) -> Unit {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val app = LocalApp.current
    val pending = remember { arrayOfNulls<PendingFile>(1) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument(mime)) { uri ->
        val p = pending[0]
        pending[0] = null
        if (p == null) return@rememberLauncherForActivityResult
        if (uri == null) { p.done(false); return@rememberLauncherForActivityResult }
        app.scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(p.bytes) } != null }.getOrDefault(false) }
            if (!ok) app.toast("Could not save the file")
            p.done(ok)
        }
    }
    return { name, bytes, done -> pending[0] = PendingFile(bytes, done); launcher.launch(name) }
}

private val RANGES = listOf("all" to "All time", "month" to "This month", "last3" to "Last 3 months", "year" to "This year", "custom" to "Custom")

private fun rangeFor(k: String, from: String?, to: String?): Range? {
    val t = Dates.today()
    return when (k) {
        "all" -> null
        "month" -> Finance.periodRange("month", t)
        "year" -> Finance.periodRange("year", t)
        "last3" -> Range(Finance.periodRange("month", Dates.addDays(Finance.periodRange("month", t).from, -62)).from, Finance.periodRange("month", t).to)
        else -> Range(from ?: "0000-01-01", to ?: "9999-12-31")
    }
}

/** "Download Excel": choose the dates, then save the .xlsx where the person picks (ExcelModal). [initial] is one of all, month, last3, year, custom. */
@Composable
internal fun ExcelDialog(initial: String = "all", onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var k by remember { mutableStateOf(initial) }
    var from by remember { mutableStateOf<String?>(Dates.addDays(Dates.today(), -30)) }
    var to by remember { mutableStateOf<String?>(Dates.today()) }
    var busy by remember { mutableStateOf(false) }
    val save = rememberExportSaver("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    val bad = k == "custom" && (from == null || to == null || from!! > to!!)
    AddSheet(
        title = "Download Excel", onClose = onClose, saveLabel = if (busy) "Making the file\u2026" else "Download", saveEnabled = !busy && !bad,
        onSave = {
            busy = true
            app.scope.launch {
                try {
                    val list = ExportData.sheets(state, rangeFor(k, from, to))
                    if (list.isEmpty()) throw IllegalStateException("There is nothing to export yet.")
                    val bytes = withContext(Dispatchers.Default) { XlsxWriter.build(list, state.settings.money) }
                    // close only once the file is written: closing now would drop the picker's answer
                    save("lifora-${Dates.today()}.xlsx", bytes) { ok ->
                        if (ok) {
                            app.update { it.copy(settings = it.settings.copy(lastExport = Dates.today())) }
                            app.toast("Excel file made")
                            onClose()
                        } else busy = false
                    }
                } catch (e: Exception) {
                    busy = false
                    app.ask(Ask("Could not make the Excel file", e.message?.ifEmpty { null } ?: "Please try again.", ok = "OK", cancel = null))
                }
            }
        },
    ) {
        Note("Other sheets always include everything.")
        SelectField(RANGES, k, { k = it }, label = "Dates")
        if (k == "custom") Grid2(
            { DateField(from, { from = it }, label = "From") },
            { DateField(to, { to = it }, label = "To") },
        )
    }
}
