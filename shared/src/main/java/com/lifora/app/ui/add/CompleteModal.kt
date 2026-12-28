package com.lifora.app.ui.add

import com.lifora.app.domain.money
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.model.Task
import com.lifora.app.domain.code
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Estimates
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.DurationField
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.shell.finishTask

/** "Complete: <title>": date done, cost, notes and (when the task has a length) how long it took. */
@Composable
fun CompleteModal(task: Task, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var date by remember { mutableStateOf(today()) }
    // the money of the account it is paid from, or of the bill itself
    val main = state.settings.currency
    val code = (state.accounts.find { it.id == task.accountId }?.code(state) ?: main).takeIf { it != main } ?: task.foreign?.takeIf { it.holds(task.amount) }?.code
    var cost by remember { mutableStateOf(priced(app.session.rates, main, code, 0.0, today())) }
    var notes by remember { mutableStateOf("") }
    var actual by remember { mutableStateOf(Estimates.focusMinutesFor(state, task.id).takeIf { it != 0 }) }
    AddSheet(title = "Complete: ${task.title}", onClose = onClose, saveLabel = "Mark done", onSave = {
        // the sheet closes first, so the row behind it is seen being ticked off
        onClose()
        app.finishTask(task.id, date) { c ->
            c.copy(cost = cost.amount.takeIf { it != 0.0 }, foreign = cost.foreign?.takeIf { cost.amount != 0.0 }, notes = notes.ifEmpty { null }).let { if (task.durationMin != null && task.durationMin != 0) it.copy(estimateMin = task.durationMin, actualMin = actual) else it }
        }
    }) {
        Grid2(
            { DateField(date, { v -> if (v != null) date = v }, label = "Done on", max = today()) },
            { MoneyField(cost, { cost = it }, date, label = "Cost (optional)") },
        )
        LTextField(notes, { notes = it }, label = "Notes")
        if (task.durationMin != null && task.durationMin != 0) DurationField(actual, { actual = it }, label = "How long did it take? (optional)")
    }
}
