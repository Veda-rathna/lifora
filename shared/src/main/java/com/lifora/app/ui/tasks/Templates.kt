package com.lifora.app.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** "Task from template": a tap adds it under To sort as it is, the pencil changes the template, the button at the end makes a new one. */
@Composable
fun TemplatePicker(onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var preset by remember { mutableStateOf<Task?>(null) }
    var editing by remember { mutableStateOf<TaskTemplate?>(null) }
    var adding by remember { mutableStateOf(false) }
    val list = Templates.allTemplates(state)
    preset?.let { TaskForm(null, onClose, prefill = it); return }
    // back to the list afterwards, where the template can be used
    if (adding) { TemplateForm(null) { adding = false }; return }
    editing?.let { TemplateForm(it) { editing = null }; return }
    fun make(tpl: TaskTemplate) = Templates.toTask(tpl, reminders = state.settings.taskReminders)
    fun use(tpl: TaskTemplate) {
        val t = make(tpl).copy(inbox = true)
        app.update { it.copy(tasks = listOf(t) + it.tasks) }
        app.toast("Added under To sort") { app.update { st -> st.copy(tasks = st.tasks.filter { it.id != t.id }) } }
        onClose()
    }
    TSheet("Task from template", onClose, footer = { SecondaryButton("New template", { adding = true }, icon = Icons.Outlined.Add) }) {
        if (list.isEmpty()) EmptyState("No templates yet", "Make one for anything you do again and again.", icon = Icons.Outlined.ContentCopy)
        else Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Note("Tap one to add it to your tasks. The pencil changes the template.")
            for (tpl in list) ListRow(
                tpl.name, onClick = { use(tpl) }, leading = { Icon(Icons.Outlined.Add, null, Modifier.size(20.dp), tint = Lc.muted) },
                // a template of one's own may share its name with a starter
                meta = listOfNotNull("Yours".takeIf { tpl.starter != true && list.any { it !== tpl && it.name == tpl.name } }, Templates.summary(tpl)).joinToString(" \u00b7 "),
                trailing = {
                    IconButton({ editing = tpl }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Edit, "Edit ${tpl.name}", Modifier.size(20.dp), tint = Lc.muted) }
                    MoreMenu("More actions for ${tpl.name}", listOf(
                        MoreItem("Choose a date first", Icons.Outlined.CalendarToday, { preset = make(tpl).let { it.copy(dueDate = it.dueDate ?: Dates.today()) } }),
                        MoreItem("Edit template", Icons.Outlined.Edit, { editing = tpl }),
                        MoreItem("Delete", Icons.Outlined.Delete, { deleteTemplate(app, tpl) }, danger = true),
                    ))
                },
            )
        }
    }
}
