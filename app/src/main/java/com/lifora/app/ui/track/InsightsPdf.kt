package com.lifora.app.ui.track

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.lifora.app.domain.Balance
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Insights
import com.lifora.app.domain.JsCompat
import com.lifora.app.model.State
import java.io.ByteArrayOutputStream

/** The "Insights" report of exportFiles.ts (buildPdf kind 'insights') as native PDF bytes. [kind] is "month" or "year", [key] "YYYY-MM" or "YYYY". */
internal object InsightsPdf {
    private fun hrs(min: Int) = "${numText(JsCompat.round(min / 6.0) / 10.0)} h"
    private fun numText(x: Double) = if (x == Math.floor(x)) x.toLong().toString() else x.toString()
    private fun sg(n: Number, u: String = ""): String {
        val v = n.toDouble()
        return if (v == 0.0) "Same as before" else "${if (v > 0) "+" else "-"}${numText(Math.abs(v))}$u vs before"
    }

    fun build(st: State, kind: String, key: String, ref: String = Dates.today()): ByteArray {
        val refDay = if (kind == "month") "$key-01" else "$key-01-01"
        val range = Insights.periodRange(kind, refDay)
        val cur = Insights.insights(st, range.from, range.to, ref)
        val pr = Insights.prevRange(kind, refDay)
        val before = Insights.insights(st, pr.from, pr.to, ref)
        val d = Insights.compare(cur, before)
        val cmp = before.tasks.done > 0 || before.focusMin > 0 || before.habits.planned > 0

        val doc = PdfDocument()
        val w = 595; val h = 842; val m = 40f
        val ink = Paint().apply { color = 0xFF000000.toInt(); textSize = 10f; isAntiAlias = true }
        val bold = Paint(ink).apply { typeface = Typeface.DEFAULT_BOLD }
        val grey = Paint(ink).apply { color = 0xFF5A5A5A.toInt(); textSize = 8f }
        val rule = Paint().apply { color = 0xFFCCCCCC.toInt(); strokeWidth = 0.5f }
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, 1).create())
        var y = m + 10
        fun footer() { page.canvas.drawText("Lifora \u00b7 ${Dates.nice(ref, true)}", m, 820f, grey); page.canvas.drawText("Page $pageNo", w - m - 36f, 820f, grey) }
        fun need(hh: Float) { if (y + hh > 790) { footer(); doc.finishPage(page); pageNo++; page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create()); y = m + 10 } }
        fun fit(s: String, p: Paint, width: Float): String { var t = s; while (t.length > 1 && p.measureText(t) > width) t = t.dropLast(2); return if (t.length < s.length) t.trimEnd() + "\u2026" else t }
        fun text(s: String, x: Float, p: Paint = ink) = page.canvas.drawText(s, x, y, p)
        fun heading(t: String) { need(70f); y += 12; bold.textSize = 12f; text(t, m, bold); y += 8 }
        fun line(t: String) { text(t, m); y += 16 }
        fun table(head: List<String>, rows: List<List<String>>, right: Set<Int> = emptySet()) {
            val cw = (w - 2 * m) / head.size
            fun row(cells: List<String>, p: Paint) {
                cells.forEachIndexed { i, c ->
                    val s = fit(c, p, cw - 8)
                    val x = if (i in right) m + cw * (i + 1) - 4 - p.measureText(s) else m + cw * i + 4
                    page.canvas.drawText(s, x, y, p)
                }
            }
            need(40f)
            bold.textSize = 9f; y += 10; row(head, bold); y += 4; page.canvas.drawLine(m, y, w - m, y, rule); y += 12
            for (r in rows) { need(20f); row(r, ink); y += 4; page.canvas.drawLine(m, y, w - m, y, rule); y += 12 }
        }

        bold.textSize = 20f; text("Your ${range.label} in review", m, bold); y += 18
        text("Made on ${Dates.nice(ref, true)}", m, grey.apply { textSize = 10f }); y += 24
        grey.textSize = 8f
        val t = cur.tasks
        val tiles = listOf(
            Triple("Tasks done", "${t.done}", if (cmp) sg(d.done) else ""),
            Triple("On time", if (t.done > 0) "${JsCompat.round(t.onTime.toDouble() / t.done * 100)}%" else "-", if (cmp && t.done > 0 && before.tasks.done > 0) sg(d.onTimePct, " pts") else ""),
            Triple("Postponed", "${t.postponed}", if (cmp) sg(d.postponed) else ""),
            Triple("Habits", if (cur.habits.planned > 0) "${JsCompat.round(cur.habits.rate * 100)}%" else "-", if (cmp && cur.habits.planned > 0 && before.habits.planned > 0) sg(d.habitPct, " pts") else ""),
            Triple("Goals reached", "${cur.goals.reached}", if (cmp) sg(d.goalsReached) else ""),
            Triple("Focus", hrs(cur.focusMin), if (cmp && (cur.focusMin > 0 || before.focusMin > 0)) sg(JsCompat.round(d.focusMin / 6.0) / 10.0, " h") else ""),
        )
        val tw = (w - 2 * m) / 6
        val savedY = y
        tiles.forEachIndexed { i, (label, value, delta) ->
            val x = m + i * tw
            y = savedY; grey.textSize = 8f; text(label, x, grey)
            y = savedY + 14; bold.textSize = 15f; text(value, x, bold)
            y = savedY + 26; grey.textSize = 7f; text(fit(delta, grey, tw - 4), x, grey)
        }
        y = savedY + 44; grey.textSize = 8f

        heading("Time by area")
        if (cur.timeByArea.isEmpty()) line("No focus time or timed tasks in this period.")
        else {
            val total = cur.timeByArea.sumOf { it.minutes }.coerceAtLeast(1)
            table(listOf("Area", "Hours", "Share"), cur.timeByArea.map { listOf(it.name, hrs(it.minutes), "${JsCompat.round(it.minutes.toDouble() / total * 100)}%") }, setOf(1, 2))
        }
        heading("Most postponed")
        if (cur.mostPostponed.isEmpty()) line("Nothing was postponed in this period.")
        else table(listOf("Task", "Times"), cur.mostPostponed.map { listOf(it.title, "${it.count}x") }, setOf(1))
        heading("Routines and estimates")
        line(
            if (cur.routines.planned > 0 || cur.habits.planned > 0) listOf(
                if (cur.routines.planned > 0) "Repeating tasks: ${JsCompat.round(cur.routines.rate * 100)}% (${cur.routines.done} of ${cur.routines.planned})" else "",
                if (cur.habits.planned > 0) "Habits: ${JsCompat.round(cur.habits.rate * 100)}% (${cur.habits.done} of ${cur.habits.planned})" else "",
            ).filter { it.isNotEmpty() }.joinToString("   ")
            else "No repeating tasks or habits in this period.",
        )
        line(
            if (cur.estimates.count >= 5) "You take about ${numText(cur.estimates.ratio)}x your estimate (from ${cur.estimates.count} tasks)."
            else "Not enough timed tasks to compare estimates (${cur.estimates.count} so far, 5 needed).",
        )
        heading("Life balance")
        val bal = Balance.areaBalance(st, ref)
        if (bal.isEmpty()) line("No life areas yet.")
        else table(listOf("Area", "Score", "Last activity"), bal.map { listOf(it.name, it.score?.toString() ?: "Nothing planned", it.lastActivity?.let { a -> Dates.nice(a, true) } ?: "-") }, setOf(1))

        footer(); doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out); doc.close()
        return out.toByteArray()
    }
}
