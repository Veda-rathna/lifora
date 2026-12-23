package com.lifora.app.domain

import com.lifora.app.model.Goal
import com.lifora.app.model.Habit
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus

/** Everything one life area holds, for the area page. Ported from src/lib/areaView.ts. */
object AreaView {
    data class LastDone(val title: String, val date: String)
    data class AreaSummary(
        val openTasks: List<Task>,
        val habits: List<Habit>,
        val goals: List<Goal>,
        val lastDone: LastDone?,
        val doneLast30: Int,
        val focusMinLast30: Int,
    )

    fun areaSummary(st: State, areaId: String, ref: String): AreaSummary {
        val from = Dates.addDays(ref, -30)
        val tasks = st.tasks.filter { it.areaId == areaId }
        val habits = st.habits.filter { it.areaId == areaId && it.archived != true }
        val goals = st.goals.filter { it.areaId == areaId && it.done != true }
        val openTasks = tasks.filter { it.status == TaskStatus.ACTIVE }.sortedWith { a, b -> JsCompat.localeCompare(a.dueDate ?: "9999", b.dueDate ?: "9999") }

        var lastDone: LastDone? = null
        var doneLast30 = 0
        fun see(title: String, date: String) {
            if (date > ref) return
            val ld = lastDone
            if (ld == null || date > ld.date) lastDone = LastDone(title, date)
            if (date > from) doneLast30++
        }
        for (t in tasks) for (c in t.history) if (c.skipped != true) see(t.title, c.doneDate)
        for (h in st.habits.filter { it.areaId == areaId }) for ((d, n) in h.log) if (n > 0) see(h.name, d)

        val focusMinLast30 = st.focusSessions
            .filter { it.areaId == areaId && it.start.take(10) > from && it.start.take(10) <= ref }
            .sumOf { it.minutes }
        return AreaSummary(openTasks, habits, goals, lastDone, doneLast30, focusMinLast30)
    }
}
