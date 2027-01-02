package com.lifora.app.domain

import com.lifora.app.model.Priority
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.TaskStep
import com.lifora.app.model.TaskTemplate

/** T6: task and checklist templates. Pure helpers. Ported from src/lib/templates.ts. */
object Templates {
    fun fromTask(t: Task, name: String): TaskTemplate = TaskTemplate(
        id = Ids.uid(),
        name = name.trim().ifEmpty { t.title.trim() },
        title = t.title.trim(),
        steps = (t.steps ?: emptyList()).map { it.title },
        priority = t.priority,
        createdAt = Dates.today(),
        notes = t.notes?.takeIf { it.isNotEmpty() },
        areaId = t.areaId?.takeIf { it.isNotEmpty() },
        categoryId = t.categoryId?.takeIf { it.isNotEmpty() },
        tags = t.tags?.takeIf { it.isNotEmpty() }?.toList(),
        durationMin = t.durationMin?.takeIf { it != 0 },
    )

    fun toTask(tpl: TaskTemplate, dueDate: String? = null, reminders: List<Int>? = null): Task = Task(
        id = Ids.uid(),
        title = tpl.title,
        priority = tpl.priority,
        status = TaskStatus.ACTIVE,
        reminders = reminders ?: listOf(0),
        history = emptyList(),
        createdAt = Dates.today(),
        steps = tpl.steps.map { TaskStep(id = Ids.uid(), title = it, done = false) },
        dueDate = dueDate?.takeIf { it.isNotEmpty() },
        notes = tpl.notes?.takeIf { it.isNotEmpty() },
        areaId = tpl.areaId?.takeIf { it.isNotEmpty() },
        categoryId = tpl.categoryId?.takeIf { it.isNotEmpty() },
        tags = tpl.tags?.takeIf { it.isNotEmpty() }?.toList(),
        durationMin = tpl.durationMin?.takeIf { it != 0 },
    )

    private fun starter(id: String, name: String, title: String, steps: List<String>) =
        TaskTemplate(id = "starter-$id", name = name, title = title, steps = steps, priority = Priority.MEDIUM, createdAt = "2026-01-01", starter = true)

    val STARTER_TEMPLATES: List<TaskTemplate> = listOf(
        starter("month-end-bills", "Month-end bills", "Pay month-end bills", listOf("Pay rent", "Pay electricity bill", "Pay phone bill", "Pay credit card bill", "Pay EMI")),
        starter("trip-packing", "Trip packing", "Pack for the trip", listOf("Clothes", "Phone charger", "ID cards", "Tickets", "Medicines", "Cash")),
        starter("car-service", "Car service", "Get the car serviced", listOf("Book a service slot", "Check insurance", "Note the odometer reading", "Collect the bill")),
        starter("site-visit", "Site visit", "Visit the site", listOf("Check the drawings", "Measure the site", "Take photos", "Note any issues", "Update the client")),
        starter("new-month-money", "New month money check", "Check money for the new month", listOf("Update account balances", "Check budgets", "Pay credit card", "Move savings")),
    )

    /** User templates, then the starters the user has not deleted. An edited starter is a user template with the starter's id. */
    fun allTemplates(st: State): List<TaskTemplate> {
        val gone = (st.settings.hiddenStarters ?: emptyList()).toSet() + st.templates.map { it.id }
        return st.templates + starters.filter { it.id !in gone }
    }

    fun blank(): TaskTemplate = TaskTemplate(id = Ids.uid(), name = "", title = "", createdAt = Dates.today())

    /** A template as it is kept: no blank steps, and the task is called like the template when it has no name of its own. */
    fun tidy(t: TaskTemplate): TaskTemplate {
        val name = t.name.trim().ifEmpty { t.title.trim() }
        return t.copy(
            name = name, title = t.title.trim().ifEmpty { name }, steps = t.steps.map { it.trim() }.filter { it.isNotEmpty() },
            notes = t.notes?.takeIf { it.isNotBlank() }, starter = null,
        )
    }

    /** Keeps a new or edited template. A starter becomes the person's own copy under the same id. */
    fun save(st: State, tpl: TaskTemplate): State {
        val i = st.templates.indexOfFirst { it.id == tpl.id }
        if (i >= 0) return st.copy(templates = st.templates.toMutableList().also { it[i] = tpl })
        return hide(st.copy(templates = st.templates + tpl), tpl.id)
    }

    fun remove(st: State, id: String): State = hide(st.copy(templates = st.templates.filter { it.id != id }), id)

    /** Starters the person deleted (an edited one is not missing). */
    /** The ready ones of this app: a new month of money is for Money. */
    private val starters get() = STARTER_TEMPLATES.filter { Edition.money || it.id != "starter-new-month-money" }

    fun missingStarters(st: State): List<TaskTemplate> = allTemplates(st).map { it.id }.toSet().let { shown -> starters.filter { it.id !in shown } }

    fun restoreStarters(st: State): State {
        val back = missingStarters(st).map { it.id }.toSet()
        return st.copy(settings = st.settings.copy(hiddenStarters = st.settings.hiddenStarters.orEmpty().filter { it !in back }))
    }

    private fun hide(st: State, id: String): State {
        val hidden = st.settings.hiddenStarters.orEmpty()
        return if (id in hidden || STARTER_TEMPLATES.none { it.id == id }) st else st.copy(settings = st.settings.copy(hiddenStarters = hidden + id))
    }

    /** What a template holds, on one line: "5 steps: Pay rent, Pay phone bill...". */
    fun summary(t: TaskTemplate): String =
        if (t.steps.isEmpty()) "No steps" else "${t.steps.size} ${if (t.steps.size == 1) "step" else "steps"}: ${t.steps.joinToString(", ")}"
}
