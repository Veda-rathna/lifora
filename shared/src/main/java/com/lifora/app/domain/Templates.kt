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

    /** User templates, then the starters the user has not deleted. */
    fun allTemplates(st: State): List<TaskTemplate> {
        val hidden = (st.settings.hiddenStarters ?: emptyList()).toSet()
        return st.templates + STARTER_TEMPLATES.filter { it.id !in hidden }
    }
}
