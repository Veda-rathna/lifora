package com.lifora.app.domain

import com.lifora.app.model.FocusSession
import com.lifora.app.model.HiddenCost
import com.lifora.app.model.State

/**
 * Tasks and habits the person hid. They are saved like all others, but every page, reminder, widget, search and export works on [without],
 * so nothing has to remember to leave them out. Only the pages behind the lock (ui/tasks/HiddenPage.kt) show them.
 */
object Hidden {
    /** What stands for a hidden task where its cost must stay in the money totals. */
    const val COST_NAME = "Hidden"

    fun any(st: State) = st.tasks.any { it.hidden == true } || st.habits.any { it.hidden == true }

    /** [st] as everyone may see it. The same object when nothing is hidden. For showing only: it must never be saved. */
    fun without(st: State): State {
        if (!any(st)) return st
        val (hidden, shown) = st.tasks.partition { it.hidden == true }
        val ids = hidden.mapTo(HashSet()) { it.id }
        return st.copy(
            tasks = shown,
            habits = st.habits.filter { it.hidden != true },
            notifications = st.notifications.filter { !(it.ref.kind == "task" && it.ref.id in ids) },
            // the time spent stays in the totals, the name does not
            focusSessions = st.focusSessions.map { f: FocusSession -> if (f.taskId in ids) f.copy(taskId = null, title = "Focus") else f },
            hiddenCosts = hidden.flatMap { t -> t.history.mapNotNull { c -> c.cost?.takeIf { it != 0.0 }?.let { HiddenCost(c.id, c.doneDate, it, t.categoryId, c.accountId, c.foreign) } } },
        )
    }
}
