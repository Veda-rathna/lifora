package com.lifora.app.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Templates
import com.lifora.app.model.Task
import com.lifora.app.model.TaskTemplate
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** "Task from template": a tap adds it to the Inbox as it is; the menu opens it in the task form first. */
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
        app.toast("Added to Inbox") { app.update { st -> st.copy(tasks = st.tasks.filter { it.id != t.id }) } }
        onClose()
    }
    TSheet("Task from template", onClose) {
        if (list.isEmpty()) EmptyState("No templates yet", "Open any task and choose Save as template.", icon = Icons.Outlined.ContentCopy)
        else Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            for (tpl in list) ListRow(
                tpl.name, onClick = { useAsIs(tpl) }, leading = { Icon(Icons.Outlined.Add, null, Modifier.size(20.dp), tint = Lc.muted) },
                // a template of one's own may share its name with a starter
                meta = listOfNotNull("Yours".takeIf { tpl.starter != true && list.any { it !== tpl && it.name == tpl.name } }, "${tpl.steps.size} ${if (tpl.steps.size == 1) "step" else "steps"}", state.lifeAreas.find { it.id == tpl.areaId }?.name).take(2).joinToString(" \u00b7 "),
                trailing = {
                    MoreMenu("More actions for ${tpl.name}", listOf(
                        MoreItem("Edit first", Icons.Outlined.Edit, { preset = make(tpl).let { it.copy(dueDate = it.dueDate ?: Dates.today()) } }),
                        MoreItem("Use as is", Icons.Outlined.Inbox, { useAsIs(tpl) }),
                    ))
                },
            )
        }
    }
}
