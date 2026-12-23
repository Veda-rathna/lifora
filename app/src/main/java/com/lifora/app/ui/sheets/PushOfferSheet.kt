package com.lifora.app.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lifora.app.domain.Blocking
import com.lifora.app.model.Task
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/** "This keeps slipping" (PushOffer.tsx): a few ways out when a task has been pushed 3 or more times. */
@Composable
fun PushOfferSheet(task: Task, onClose: () -> Unit) {
    val app = LocalApp.current
    val open = { onClose(); app.go(Tab.TASKS, task.id) }
    fun delete() = app.scope.launch {
        if (app.ask("Delete this task?", "Its history is deleted too.", ok = "Delete", danger = true)) {
            app.update { st -> st.copy(tasks = Blocking.dropBlocker(st.tasks.filter { it.id != task.id }, task.id)) }
            app.dropFiles(task.attachments)
            app.toast("Task deleted"); onClose()
        }
    }
    SheetFrame("This keeps slipping", onClose, footer = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            GhostButton("Delete", { delete() }, danger = true)
            GhostButton("Keep it", onClose)
        }
    }) {
        Text("${task.title} has been pushed ${task.pushes?.size ?: 0} times. What would help?", style = MaterialTheme.typography.bodyLarge)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            PrimaryButton("Break into steps", { open() }, Modifier.fillMaxWidth())
            SecondaryButton("Mark waiting", { open() }, Modifier.fillMaxWidth())
            SecondaryButton("Move to Someday", {
                app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == task.id) it.copy(someday = true) else it }) }
                app.toast("Moved to Someday"); onClose()
            }, Modifier.fillMaxWidth())
        }
    }
}
