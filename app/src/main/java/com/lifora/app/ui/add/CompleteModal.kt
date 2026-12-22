package com.lifora.app.ui.add

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.model.Task
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Estimates
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.DurationField
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState

/** "Complete: <title>": date done, cost, notes and (when the task has a length) how long it took. */
@Composable
fun CompleteModal(task: Task, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var date by remember { mutableStateOf(today()) }
    var cost by remember { mutableStateOf<Double?>(null) }
    var notes by remember { mutableStateOf("") }
    var actual by remember { mutableStateOf(Estimates.focusMinutesFor(state, task.id).takeIf { it != 0 }) }
    AddSheet(title = "Complete: ${task.title}", onClose = onClose, saveLabel = "Mark done", onSave = {
        // the sheet closes first, so the row behind it is seen being ticked off
        onClose()
        app.finish(task.id) {
        val before = app.state.tasks
        app.update { st ->
            st.copy(tasks = st.tasks.map { x ->
                if (x.id != task.id) x else Engine.completeTask(x, date) { c ->
                    c.copy(cost = cost, notes = notes.ifEmpty { null }).let { if (task.durationMin != null && task.durationMin != 0) it.copy(estimateMin = task.durationMin, actualMin = actual) else it }
                }
            })
        }
        val undo = { app.update { st -> st.copy(tasks = st.tasks.map { x -> if (x.id == task.id) Engine.undoComplete(x) else x }) } }
        app.toast("Marked done", undo)
        Blocking.notifyDone(before, task.id, { m, u -> app.toast(m, u) }, undo)
        }
    }) {
        Grid2(
            { DateField(date, { v -> if (v != null) date = v }, label = "Done on", max = today()) },
            { AmountField(cost, { cost = it }, label = "Cost (optional)", currency = state.settings.currency) },
        )
        LTextField(notes, { notes = it }, label = "Notes")
        if (task.durationMin != null && task.durationMin != 0) DurationField(actual, { actual = it }, label = "How long did it take? (optional)")
    }
}
