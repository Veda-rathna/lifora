package com.lifora.app.ui.settings

import com.lifora.app.ui.add.Note
import com.lifora.app.domain.Edition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.domain.Dates
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.money.ExcelDialog
import com.lifora.app.ui.money.more.FULL_MONTHS
import com.lifora.app.ui.money.more.buildNetWorthPdf
import com.lifora.app.ui.shell.Ask
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.buildTaskListPdf
import com.lifora.app.ui.money.rememberExportSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "Download Excel" (ExportModals.tsx ExcelModal). [initial] is one of all, month, last3, year, custom. Built in ui/money/ExcelExport.kt. */
@Composable
fun ExcelModal(onClose: () -> Unit, initial: String = "all") = ExcelDialog(initial, onClose)

/** The kinds of PdfModal: month report, task list, net worth; in Lifora only the task list. */
private val KINDS get() = if (Edition.money) listOf("month" to "Month report", "tasks" to "Task list", "networth" to "Net worth") else listOf("tasks" to "Task list")

/**
 * "Download PDF report" (ExportModals.tsx PdfModal; Settings, Tasks menu with "tasks", Net worth with "networth").
 * Each report is made by its own builder: [buildMonthReportPdf], [buildTaskListPdf], [buildNetWorthPdf].
 */
@Composable
fun PdfModal(onClose: () -> Unit, initial: String = if (Edition.money) "month" else "tasks") {
    val app = LocalApp.current
    val state = appState()
    val now = Dates.today()
    val thisYear = now.take(4).toInt()
    var kind by remember { mutableStateOf(initial) }
    var year by remember { mutableStateOf(thisYear) }
    var mon by remember { mutableStateOf(now.substring(5, 7).toInt()) }
    var busy by remember { mutableStateOf(false) }
    val save = rememberExportSaver("application/pdf")
    val month = "$year-${mon.toString().padStart(2, '0')}"
    AddSheet(
        title = "Download PDF report", onClose = onClose, saveLabel = if (busy) "Making the file\u2026" else "Download", saveEnabled = !busy,
        onSave = {
            busy = true
            app.scope.launch {
                try {
                    val ref = Dates.today()
                    val (file, bytes) = withContext(Dispatchers.Default) {
                        when (kind) {
                            "tasks" -> "lifora-tasks-$ref.pdf" to buildTaskListPdf(state, ref)
                            "networth" -> "lifora-networth-$ref.pdf" to buildNetWorthPdf(state, ref)
                            else -> "lifora-month-$month.pdf" to buildMonthReportPdf(state, month, ref)
                        }
                    }
                    // close only once the file is written: closing now would drop the picker's answer
                    save(file, bytes) { ok ->
                        if (ok) {
                            app.update { it.copy(settings = it.settings.copy(lastExport = Dates.today())) }
                            app.toast("PDF made")
                            onClose()
                        } else busy = false
                    }
                } catch (e: Exception) {
                    busy = false
                    app.ask(Ask("Could not make the PDF", e.message?.ifEmpty { null } ?: "Please try again.", ok = "OK", cancel = null))
                }
            }
        },
    ) {
        if (KINDS.size == 1) Note("All your open tasks, with their dates.") else SelectField(KINDS, kind, { kind = it }, label = "Report")
        if (kind == "month") Grid2(
            { SelectField(FULL_MONTHS.mapIndexed { i, n -> (i + 1).toString() to n }, mon.toString(), { mon = it.toInt() }, label = "Month") },
            { SelectField((0 until 8).map { (thisYear - it).toString() }.map { it to it }, year.toString(), { year = it.toInt() }, label = "Year") },
        )
    }
}
