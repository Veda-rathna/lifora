package com.lifora.app.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Templates
import com.lifora.app.model.Task
import com.lifora.app.model.TaskTemplate
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** "Task from template": pick one to fill in the task form, or add it to the Inbox as it is. */
@Composable
fun TemplatePicker(onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var preset by remember { mutableStateOf<Task?>(null) }
    val list = Templates.allTemplates(state)
    preset?.let { TaskForm(null, onClose, prefill = it); return }
    fun make(tpl: TaskTemplate) = Templates.toTask(tpl, reminders = state.settings.taskReminders)
    fun useAsIs(tpl: TaskTemplate) {
        val t = make(tpl).copy(inbox = true)
        app.update { it.copy(tasks = listOf(t) + it.tasks) }
        app.toast("Added to Inbox")
        onClose()
    }
    TSheet("Task from template", onClose, footer = { GhostButton("Cancel", onClose) }) {
        if (list.isEmpty()) EmptyState("No templates yet", "Open any task and choose Save as template.")
        else Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            for (tpl in list) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Column(
                    Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(Lc.panel2).clickable(role = Role.Button) { preset = make(tpl).let { it.copy(dueDate = it.dueDate ?: com.lifora.app.domain.Dates.today()) } }.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(tpl.name, style = MaterialTheme.typography.labelLarge)
                    Text("${tpl.steps.size} ${if (tpl.steps.size == 1) "step" else "steps"}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
                GhostButton("Use as is", { useAsIs(tpl) })
            }
        }
    }
}
