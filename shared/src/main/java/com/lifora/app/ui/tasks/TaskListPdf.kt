package com.lifora.app.ui.tasks

import com.lifora.app.domain.APP
import com.lifora.app.platform.PaintStyle
import com.lifora.app.platform.page
import com.lifora.app.platform.Typeface
import com.lifora.app.platform.Paint
import com.lifora.app.platform.PdfDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.domain.Dates
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.model.State
import com.lifora.app.model.TaskStatus
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import java.io.ByteArrayOutputStream

/** The "Task list" report of exportFiles.ts as PDF bytes: active tasks grouped Overdue / Today / This week / Later / No date. */
internal fun buildTaskListPdf(st: State, ref: String = Dates.today()): ByteArray {
    val doc = PdfDocument()
    val w = 595; val h = 842; val m = 40f
    val cat = st.categories.associate { it.id to it.name }
    val end = Dates.addDays(ref, 7)
    val groups = listOf("Overdue", "Today", "This week", "Later", "No date").map { it to mutableListOf<com.lifora.app.model.Task>() }
    val active = st.tasks.filter { it.status == TaskStatus.ACTIVE }.sortedWith(compareBy({ it.dueDate ?: "9" }, { it.dueTime ?: "" }))
    for (t in active) groups[if (t.dueDate.isNullOrEmpty()) 4 else if (t.dueDate < ref) 0 else if (t.dueDate == ref) 1 else if (t.dueDate <= end) 2 else 3].second.add(t)
    val ink = Paint().apply { color = 0xFF000000.toInt(); textSize = 10f; isAntiAlias = true }
    val bold = Paint(ink).apply { typeface = Typeface.DEFAULT_BOLD }
    val grey = Paint(ink).apply { color = 0xFF6E6E6E.toInt(); textSize = 8f }
    val box = Paint().apply { color = 0xFF000000.toInt(); style = PaintStyle.STROKE; strokeWidth = 0.6f }
    var page = doc.page(w, h, 1)
    var pageNo = 1
    var y = m + 10
    val pages = mutableListOf<Int>()
    fun footer() { page.canvas.drawText("$APP \u00b7 ${Dates.nice(ref, true)}", m, 820f, grey); page.canvas.drawText("Page $pageNo", w - m - 36f, 820f, grey) }
    fun newPage() { footer(); doc.finishPage(page); pageNo++; page = doc.page(w, h, pageNo); y = m + 10 }
    fun fit(s: String, p: Paint, width: Float): String { var t = s; while (t.length > 1 && p.measureText(t) > width) t = t.dropLast(2); return if (t.length < s.length) t.trimEnd() + "\u2026" else t }
    bold.textSize = 20f; page.canvas.drawText("Task list", m, y + 10, bold); bold.textSize = 11f; y += 28
    page.canvas.drawText("Active tasks \u00b7 ${Dates.nice(ref, true)}", m, y, grey.apply { textSize = 10f }); y += 22
    grey.textSize = 8f
    if (active.isEmpty()) page.canvas.drawText("No active tasks.", m, y, ink)
    for ((name, list) in groups) {
        if (list.isEmpty()) continue
        if (y > 770) newPage()
        y += 6; page.canvas.drawText("$name (${list.size})", m, y, bold); y += 14
        for (t in list) {
            if (y > 790) newPage()
            page.canvas.drawRect(m, y - 8, m + 7, y - 1, box)
            page.canvas.drawText(fit(t.title, ink, 260f), m + 14, y, ink)
            val due = if (!t.dueDate.isNullOrEmpty()) Dates.nice(t.dueDate) + (if (!t.dueTime.isNullOrEmpty()) " " + ScheduleRules.niceTime(t.dueTime) else "") else ""
            page.canvas.drawText(fit(due, ink, 90f), 320f, y, ink)
            page.canvas.drawText(fit(t.categoryId?.let { cat[it] } ?: "", ink, 90f), 415f, y, ink)
            page.canvas.drawText(t.priority.replaceFirstChar { it.uppercase() }, 510f, y, ink)
            y += 14
        }
    }
    footer(); doc.finishPage(page)
    val out = ByteArrayOutputStream()
    doc.writeTo(out); doc.close()
    return out.toByteArray()
}

/** "Download PDF report" for the Tasks menu, preset to "Task list". */
@Composable
internal fun TaskListPdfDialog(onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var busy by remember { mutableStateOf(false) }
    // the dialog stays open until the file is written: closing it first would drop the save picker's answer
    val save = com.lifora.app.ui.money.rememberExportSaver("application/pdf")
    TSheet("Download PDF report", onClose, footer = {
        GhostButton("Cancel", onClose)
        PrimaryButton("Download", {
            busy = true
            try {
                save("lifora-tasks-${Dates.today()}.pdf", buildTaskListPdf(state)) { ok ->
                    busy = false
                    if (ok) {
                        app.update { it.copy(settings = it.settings.copy(lastExport = Dates.today())) }
                        app.toast("PDF made")
                        onClose()
                    }
                }
            } catch (e: Exception) { app.toast("Could not make the PDF"); busy = false }
        }, enabled = !busy)
    }) {
        SecondaryButton("Task list", {})
        Note("Your active tasks, grouped by when they are due.")
    }
}
