package com.lifora.app.ui.settings

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.lifora.app.domain.Dates
import com.lifora.app.domain.ExportData
import com.lifora.app.domain.InputsParse
import com.lifora.app.model.State
import com.lifora.app.ui.money.more.FULL_MONTHS
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.RoundingMode

/** "December 2026" (exportFiles.ts monthName) for "2026-12". */
internal fun monthTitle(m: String) = "${FULL_MONTHS[m.substring(5, 7).toInt() - 1]} ${m.substring(0, 4)}"

/** The web's PDF money format: two decimals, Indian grouping for INR. */
internal fun pdfMoney(n: Double, cur: String): String {
    val bd = BigDecimal(n.toString()).abs().setScale(2, RoundingMode.HALF_UP)
    val plain = bd.toPlainString()
    val whole = plain.substringBefore('.')
    val grouped = if (cur == "INR") {
        if (whole.length > 3) whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3) else whole
    } else whole.reversed().chunked(3).joinToString(",").reversed()
    val sym = InputsParse.currencySymbol(cur)
    return (if (n < 0 && bd.signum() != 0) "-" else "") + (if (sym == cur.uppercase() && sym.length > 1) "$sym " else sym) + grouped + "." + plain.substringAfter('.')
}

/** The "Month report" of exportFiles.ts (buildPdf kind 'month') as PDF bytes. [month] is "YYYY-MM". */
internal fun buildMonthReportPdf(st: State, month: String, ref: String = Dates.today()): ByteArray {
    val r = ExportData.monthReport(st, month, ref)
    val cur = st.settings.currency
    // two passes: the first counts the pages so every footer can say "Page n of N"
    var total = 0
    var bytes = ByteArray(0)
    for (pass in 0..1) {
        val doc = PdfDocument()
        val w = 595; val h = 842; val m = 40f; val right = w - m
        val ink = Paint().apply { color = 0xFF000000.toInt(); textSize = 9f; isAntiAlias = true }
        val bold = Paint(ink).apply { typeface = Typeface.DEFAULT_BOLD }
        val grey = Paint(ink).apply { color = 0xFF5A5A5A.toInt() }
        val rule = Paint().apply { color = 0xFFC8C8C8.toInt(); strokeWidth = 0.4f }
        val fill = Paint().apply { color = 0xFF000000.toInt() }
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
        var y = m
        fun footer() {
            grey.textSize = 8f
            page.canvas.drawText("Lifora \u00b7 ${Dates.nice(ref, true)}", m, 820f, grey)
            val t = "Page $pageNo of $total"
            page.canvas.drawText(t, right - grey.measureText(t), 820f, grey)
        }
        fun need(hh: Float) { if (y + hh > 790f) { footer(); doc.finishPage(page); pageNo++; page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create()); y = m } }
        fun fit(s: String, p: Paint, width: Float): String { var t = s; while (t.length > 1 && p.measureText(t) > width) t = t.dropLast(2); return if (t.length < s.length) t.trimEnd() + "\u2026" else t }
        fun rightText(s: String, x: Float, yy: Float, p: Paint) = page.canvas.drawText(s, x - p.measureText(s), yy, p)
        fun heading(t: String) { need(60f); y += 10; bold.textSize = 12f; page.canvas.drawText(t, m, y + 8, bold); y += 18; bold.textSize = 9f }
        /** columns: x of each column; the ones in [rightCols] are right aligned at the next column's start or the page edge */
        fun table(head: List<String>, rows: List<List<String>>, xs: List<Float>, rightCols: Set<Int>) {
            fun line(cells: List<String>, p: Paint, last: Boolean = false) {
                need(18f)
                cells.forEachIndexed { i, c ->
                    val nextX = if (i + 1 < xs.size) xs[i + 1] - 8f else right - 4f
                    if (i in rightCols) rightText(c, nextX, y + 11, p) else page.canvas.drawText(fit(c, p, nextX - xs[i] - 6f), xs[i], y + 11, p)
                }
                y += 17
                page.canvas.drawLine(m, y, right, y, if (last) rule else rule)
            }
            line(head, bold)
            for (row in rows) line(row, ink)
            y += 4
        }
        bold.textSize = 20f; page.canvas.drawText("Month report: ${monthTitle(month)}", m, y + 17, bold); y += 28
        grey.textSize = 10f; page.canvas.drawText("Made on ${Dates.nice(ref, true)}", m, y + 8, grey); y += 22
        bold.textSize = 9f
        table(listOf("Summary", "Amount"), buildList {
            add(listOf("Income", pdfMoney(r.income, cur))); add(listOf("Spent", pdfMoney(r.spent, cur))); add(listOf("Saved", pdfMoney(r.income - r.spent, cur)))
            if (r.netWorth != null) add(listOf("Net worth", pdfMoney(r.netWorth, cur)))
        }, listOf(m + 4, 340f), setOf(1))
        heading("Spending by category")
        if (r.byCategory.isEmpty()) { page.canvas.drawText("No spending this month.", m, y + 6, ink); y += 16 }
        val top = r.byCategory.firstOrNull()?.amount?.takeIf { it != 0.0 } ?: 1.0
        val barX = m + 140f; val barW = right - 150f - barX
        for (c in r.byCategory) {
            need(20f)
            page.canvas.drawText(fit(c.name, ink, 130f), m, y + 9, ink)
            page.canvas.drawRect(barX, y + 2f, barX + maxOf(1.5f, (c.amount / top * barW).toFloat()), y + 10f, fill)
            rightText("${pdfMoney(c.amount, cur)}  ${c.pct}%", right, y + 9, ink)
            y += 20
        }
        y += 4
        if (r.budgets.isNotEmpty()) { heading("Budgets"); table(listOf("Budget", "Limit", "Spent", "Left", "Used"), r.budgets.map { listOf(it.name, pdfMoney(it.limit, cur), pdfMoney(it.spent, cur), pdfMoney(it.left, cur), "${it.pct}%") }, listOf(m + 4, 230f, 310f, 395f, 480f), setOf(1, 2, 3, 4)) }
        if (r.billsPaid.isNotEmpty()) { heading("Bills paid"); table(listOf("Bill", "Date", "Amount"), r.billsPaid.map { listOf(it.name, Dates.nice(it.date, true), pdfMoney(it.amount, cur)) }, listOf(m + 4, 300f, 400f), setOf(2)) }
        if (r.billsDue.isNotEmpty()) { heading("Bills still due"); table(listOf("Bill", "Due", "Amount"), r.billsDue.map { listOf(it.name, Dates.nice(it.date, true), pdfMoney(it.amount, cur)) }, listOf(m + 4, 300f, 400f), setOf(2)) }
        if (r.topExpenses.isNotEmpty()) { heading("Biggest expenses"); table(listOf("What", "Date", "Amount"), r.topExpenses.map { listOf(it.label, Dates.nice(it.date, true), pdfMoney(it.amount, cur)) }, listOf(m + 4, 300f, 400f), setOf(2)) }
        footer(); doc.finishPage(page)
        total = pageNo
        if (pass == 1) { val out = ByteArrayOutputStream(); doc.writeTo(out); bytes = out.toByteArray() }
        doc.close()
    }
    return bytes
}
