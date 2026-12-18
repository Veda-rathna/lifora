package com.lifora.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Expected values for plan.xlsx were produced by the web app's own reader (read-excel-file 9.3.27, readSheet) on the same file. */
class XlsxTest {
    private fun fixture(): ByteArray = javaClass.getResourceAsStream("/plan.xlsx")!!.use { it.readBytes() }

    private fun zip(vararg files: Pair<String, String>): ByteArray {
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z -> for ((n, c) in files) { z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray()); z.closeEntry() } }
        return bo.toByteArray()
    }

    @Test fun readsTheFirstSheetLikeReadExcelFile() {
        val rows = Xlsx.readSheet(fixture())
        val expected: List<List<Any?>> = listOf(
            listOf("title", "date", "time", "duration_min", "deadline", "Difficulty"),
            listOf("Arrays", LocalDateTime.of(2026, 12, 20, 0, 0), LocalDateTime.of(1899, 12, 31, 7, 30), 90.0, "23:00", 1.5),
            listOf("Revise", LocalDateTime.of(2026, 12, 20, 18, 0), null, true, "aAb & c", null),
            listOf(null, null, null, null, null, null),
            listOf("Strings", null, LocalDateTime.of(1899, 12, 31, 12, 0), 1000.0, "Inline", null),
        )
        assertEquals(expected, rows)
    }

    @Test fun readsTheSecondSheetByNumber() {
        assertEquals(listOf(listOf<Any?>("second sheet")), Xlsx.readSheet(fixture(), 2))
    }

    @Test fun fixtureBecomesPlanRows() {
        val t = PlanImport.sheetToTable(Xlsx.readSheet(fixture()))
        assertEquals(listOf("Arrays", "2026-12-20", "07:30", "90", "23:00", "1.5"), t[1])
        // a date-time in a "date" column keeps its time; a time-only cell in a "time" column is HH:mm
        assertEquals(listOf("Revise", "2026-12-20 18:00", "", "true", "aAb & c", ""), t[2])
        val r = PlanImport.readFileToRows("Plan.XLSX", fixture())
        assertEquals(listOf(Col.TITLE, Col.DATE, Col.TIME, Col.DURATION, Col.DEADLINE, null), r.mapped)
        assertEquals(listOf("Arrays", "Revise", "Strings"), r.rows.map { it.title })
        assertEquals("Difficulty: 1.5", r.rows[0].notes)
    }

    @Test fun excelDateSerialsAndTheNineteenFourEpoch() {
        // 46376 = 2026-12-20 in the 1900 system; the 1904 system counts 1462 days less
        assertEquals(1_797_724_800_000L, Xlsx.parseExcelTimestamp(46376.0, false))
        assertEquals(1_797_724_800_000L, Xlsx.parseExcelTimestamp(46376.0 - 1462, true))
        assertEquals(0L, Xlsx.parseExcelTimestamp(25569.0, false)) // 1970-01-01
        // serial 1 is 1900-01-01 (Excel counts a 29 Feb 1900 that never existed, so serials from 60 are shifted by one day)
        assertEquals(-2_208_988_800_000L, Xlsx.parseExcelTimestamp(1.0, false))
    }

    @Test fun dateFormatTemplatesAreRecognised() {
        for (t in listOf("yyyy-mm-dd", "dd/mm/yyyy", "d-mmm-yy", "hh:mm", "h:mm AM/PM", "[h]:mm:ss", "yyyy\\-mm\\-dd", "mm:ss.0", "dd\"th\" mmm", "[\$-409]m/d/yy;@")) assertTrue(t, Xlsx.isDateFormatTemplate(t))
        for (t in listOf("0.00", "#,##0", "0%", "General", "\"Rs\" #,##0.00", "0.00E+00")) assertTrue(t, !Xlsx.isDateFormatTemplate(t))
    }

    @Test fun refusesFilesThatAreNotSpreadsheets() {
        try { Xlsx.readSheet("title,day\n".toByteArray()); fail("expected an error") } catch (e: InvalidSpreadsheetError) { /* ok */ }
        try { Xlsx.readSheet(zip("xl/workbook.xml" to "<workbook/>")); fail("expected an error") } catch (e: InvalidSpreadsheetError) { assertTrue(e.message!!.contains("workbook.xml.rels")) }
        try { Xlsx.readSheet(fixture(), 3); fail("expected an error") } catch (e: InvalidSpreadsheetError) { assertTrue(e.message!!.contains("Sheet not found")) }
    }

    @Test fun anXmlDoctypeIsNotFollowed() {
        val rels = """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>"""
        val wb = """<!DOCTYPE workbook [<!ENTITY x SYSTEM "file:///etc/passwd">]><workbook xmlns:r="x"><sheets><sheet name="A" sheetId="1" r:id="rId1"/></sheets></workbook>"""
        val sheet = """<worksheet><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>ok</t></is></c></row></sheetData></worksheet>"""
        try {
            val rows = Xlsx.readSheet(zip("xl/_rels/workbook.xml.rels" to rels, "xl/workbook.xml" to wb, "xl/worksheets/sheet1.xml" to sheet))
            assertEquals(listOf(listOf<Any?>("ok")), rows) // parser variants that ignore DOCTYPE still never read the file
        } catch (e: InvalidSpreadsheetError) { /* refusing the DOCTYPE is fine too */ }
    }
}
