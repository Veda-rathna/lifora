package com.lifora.app.ui.tasks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Templates
import com.lifora.app.model.Priority
import com.lifora.app.model.TaskStep
import com.lifora.app.model.TaskTemplate
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.add.CategoryField
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.add.MoreDetails
import com.lifora.app.ui.add.StepsField
import com.lifora.app.ui.add.TagField
import com.lifora.app.ui.add.allTagNames
import com.lifora.app.ui.add.formEdit
import com.lifora.app.ui.components.DurationField
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import kotlinx.coroutines.launch

/** "New template" ([template] is null) and "Edit template": everything a template holds. Tasks already made from it stay as they are. */
@Composable
fun TemplateForm(template: TaskTemplate?, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var t by remember { mutableStateOf(template ?: Templates.blank()) }
    // steps have ids only while the form is open, so a row keeps its cursor when it moves
    var steps by remember { mutableStateOf(t.steps.map { TaskStep(Ids.uid(), it, false) }) }
    var typed by remember { mutableStateOf("") }
    var more by remember {
        mutableStateOf(
            !t.notes.isNullOrEmpty() || (t.durationMin ?: 0) != 0 || !t.categoryId.isNullOrEmpty() || !t.areaId.isNullOrEmpty() || t.priority != Priority.MEDIUM || !t.tags.isNullOrEmpty(),
        )
    }
    val named = t.name.isNotBlank() || t.title.isNotBlank()

    fun save() {
        if (!named) return
        val out = Templates.tidy(t.copy(steps = steps.map { it.title } + typed))
        app.update { st -> Templates.save(st, formEdit(template, out, st.templates.find { it.id == out.id })) }
        app.toast(if (template != null) "Template saved" else "Template added")
        onClose()
    }

    AddSheet(
        if (template != null) "Edit template" else "New template", onClose, { save() }, named, missing = "Add a template name",
        deleteLabel = if (template != null) "Delete" else null,
        onDelete = if (template != null) ({ deleteTemplate(app, template, onClose) }) else null,
    ) {
        Grid2(
            { LTextField(t.name, { t = t.copy(name = it) }, label = "Template name", placeholder = "e.g. Monthly shopping") },
            { LTextField(t.title, { t = t.copy(title = it) }, label = "Task name (optional)", placeholder = t.name.trim().ifEmpty { "Same as the template name" }) },
        )
        StepsField(steps, null, { steps = it.orEmpty() }, null, { typed = it })
        MoreDetails(more, { more = it }) {
            LTextField(t.notes ?: "", { t = t.copy(notes = it.ifEmpty { null }) }, label = "Notes", singleLine = false, minLines = 3)
            DurationField(t.durationMin, { t = t.copy(durationMin = it) }, label = "Length")
            val hidden = Areas.areaById(state, t.areaId)?.takeIf { it.hidden == true }
            Grid2(
                {
                    SelectField(
                        listOf("" to "No area") + (listOfNotNull(hidden) + Areas.visibleAreas(state)).map { it.id to it.name },
                        t.areaId ?: "", { t = t.copy(areaId = it.ifEmpty { null }) }, label = "Area", placeholder = "No area",
                    )
                },
                { SelectField(listOf(Priority.LOW to "Low", Priority.MEDIUM to "Medium", Priority.HIGH to "High", Priority.URGENT to "Urgent"), t.priority, { t = t.copy(priority = it) }, label = "Priority") },
            )
            // a template has no amount: a category is only shown when it has one from before
            if (!template?.categoryId.isNullOrEmpty()) CategoryField(state, t.categoryId, { t = t.copy(categoryId = it) })
            TagField(t.tags.orEmpty(), { v -> t = t.copy(tags = v.ifEmpty { null }) }, allTagNames(state))
        }
    }
}

/** Asks, then deletes. */
internal fun deleteTemplate(app: AppController, tpl: TaskTemplate, onDeleted: () -> Unit = {}) {
    app.scope.launch {
        if (!app.ask("Delete \"${tpl.name}\"?", "Tasks already made from it are not changed.", ok = "Delete", danger = true)) return@launch
        app.delete("Template deleted") { Templates.remove(it, tpl.id) }
        onDeleted()
    }
}
