package com.lifora.app.domain

import com.lifora.app.model.Push
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus

/** Shared task helpers, ported from src/lib/taskflow.ts. Pure functions, no UI. */
object TaskFlow {
    /** T4: move a task to a new date and remember the push when it goes later. Returns the changed copy. */
    fun moveTask(t: Task, to: String, how: String? = "edit", at: String = nowIsoString()): Task {
        val from = t.dueDate
        var out = t.copy(dueDate = to)
        if (!from.isNullOrEmpty() && to > from) out = out.copy(pushes = (t.pushes ?: emptyList()) + Push(from, to, at, how))
        return out
    }

    /** T4: remember a snooze as a push (snooze keeps dueDate, sets snoozedUntil). Returns the changed copy. */
    fun snoozeTask(t: Task, until: String, at: String = nowIsoString()): Task =
        t.copy(snoozedUntil = until, pushes = (t.pushes ?: emptyList()) + Push(t.dueDate ?: Dates.today(), until, at, "snooze"))

    /**
     * "Tomorrow" and "Pick date" in the menu of a task: a task that waits for someone gets a new follow-up day, one that repeats keeps its days and is left
     * alone until [to], any other one moves to [to] and off the unsorted ones.
     */
    fun putOff(t: Task, to: String, at: String = nowIsoString()): Task = when {
        t.waiting != null -> t.copy(waiting = t.waiting.copy(followUp = to))
        t.recurrence != null && !t.dueDate.isNullOrEmpty() && t.inbox != true -> snoozeTask(t, to, at)
        t.inbox == true -> Inbox.sortToDate(t, to)
        else -> moveTask(t, to, if (to == Dates.addDays(Dates.today(), 1)) "tomorrow" else "edit", at).copy(snoozedUntil = null, someday = null)
    }

    fun pushCount(t: Task): Int = t.pushes?.size ?: 0

    /** T7: open blockers (active, non-recurring tasks this one waits on). */
    fun openBlockers(t: Task, all: List<Task>): List<Task> {
        val ids = t.blockedBy
        if (ids.isNullOrEmpty()) return emptyList()
        val byId = all.associateBy { it.id }
        return ids.mapNotNull { byId[it] }.filter { it.status == TaskStatus.ACTIVE && it.recurrence == null }
    }

    /** True when a task should stay off Today / Overdue lists: inbox, someday, waiting or blocked. */
    fun isParked(t: Task, all: List<Task>): Boolean =
        t.inbox == true || t.someday == true || t.waiting != null || openBlockers(t, all).isNotEmpty()
}
