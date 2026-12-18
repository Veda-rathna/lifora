package com.lifora.app.ui.money.more

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.lifora.app.domain.Dates
import com.lifora.app.domain.InputsParse
import com.lifora.app.domain.NetWorth
import com.lifora.app.model.State
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.RoundingMode

/** The web's PDF money format: two decimals, Indian grouping for INR. */
private fun pdfMoney(n: Double, cur: String): String {
    val bd = BigDecimal(n.toString()).abs().setScale(2, RoundingMode.HALF_UP)
    val plain = bd.toPlainString()
    val whole = plain.substringBefore('.')
    val grouped = if (cur == "INR") {
        if (whole.length > 3) whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3) else whole
    } else whole.reversed().chunked(3).joinToString(",").reversed()
    val sym = InputsParse.currencySymbol(cur)
    return (if (n < 0 && bd.signum() != 0) "-" else "") + (if (sym == cur.uppercase() && sym.length > 1) "$sym " else sym) + grouped + "." + plain.substringAfter('.')
}

private fun monthName(m: String) = "${FULL_MONTHS[m.substring(5, 7).toInt() - 1]} ${m.substring(0, 4)}"

/** The "Net worth" report of exportFiles.ts as PDF bytes: the total, every part, and the month-by-month list. */
internal fun buildNetWorthPdf(st: State, ref: String = Dates.today()): ByteArray {
    val cur = st.settings.currency
    val nw = NetWorth.netWorth(st, ref)
    val series = NetWorth.monthlySeries(st, ref, 120).reversed()
    val doc = PdfDocument()
    val w = 595; val h = 842; val m = 40f; val right = w - m
    val ink = Paint().apply { color = 0xFF000000.toInt(); textSize = 9f; isAntiAlias = true }
    val bold = Paint(ink).apply { typeface = Typeface.DEFAULT_BOLD }
    val grey = Paint(ink).apply { color = 0xFF5A5A5A.toInt() }
    val rule = Paint().apply { color = 0xFFC8C8C8.toInt(); strokeWidth = 0.4f }
    var pageNo = 1
    var page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
    var y = m
    fun footer() {
        page.canvas.drawText("Lifora \u00b7 ${Dates.nice(ref, true)}", m, 820f, grey.apply { textSize = 8f })
        page.canvas.drawText("Page $pageNo", right - 36f, 820f, grey)
    }
    fun need(hh: Float) { if (y + hh > 790f) { footer(); doc.finishPage(page); pageNo++; page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create()); y = m } }
    fun fit(s: String, p: Paint, width: Float): String { var t = s; while (t.length > 1 && p.measureText(t) > width) t = t.dropLast(2); return if (t.length < s.length) t.trimEnd() + "\u2026" else t }
    fun right(s: String, x: Float, yy: Float, p: Paint) = page.canvas.drawText(s, x - p.measureText(s), yy, p)
    fun row(a: String, b: String, c: String, p: Paint, line: Boolean = true) {
        need(18f)
        page.canvas.drawText(fit(a, p, 280f), m + 4, y + 11, p)
        if (b.isNotEmpty()) page.canvas.drawText(b, 340f, y + 11, p)
        right(c, right - 4, y + 11, p)
        y += 17
        if (line) page.canvas.drawLine(m, y, right, y, rule)
    }
    bold.textSize = 20f; page.canvas.drawText("Net worth", m, y + 17, bold); y += 28
    grey.textSize = 10f; page.canvas.drawText("As of ${Dates.nice(ref, true)}", m, y + 8, grey); y += 26
    bold.textSize = 22f; page.canvas.drawText(pdfMoney(nw.total, cur), m, y + 18, bold); y += 36
    bold.textSize = 9f
    row("Part", "Kind", "Amount", bold)
    for (r in nw.rows) row(r.label, if (r.kind == "own") "You own" else "You owe", pdfMoney(r.amount, cur), ink)
    row("Total owned", "", pdfMoney(nw.assets, cur), bold)
    row("Total owed", "", pdfMoney(nw.liabilities, cur), bold, line = false)
    if (series.isNotEmpty()) {
        y += 14; need(60f)
        bold.textSize = 12f; page.canvas.drawText("Month by month", m, y + 8, bold); y += 18; bold.textSize = 9f
        row("Month", "", "Net worth", bold)
        for (p in series) row(monthName(p.month), "", pdfMoney(p.total, cur), ink)
    }
    footer(); doc.finishPage(page)
    val out = ByteArrayOutputStream()
    doc.writeTo(out); doc.close()
    return out.toByteArray()
}
