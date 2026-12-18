package com.lifora.app.domain

import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus

/** Tasks that keep getting pushed, are long overdue, or have been forgotten. Ported from src/lib/stuck.ts. */
object Stuck {
    /** why: 'pushed' | 'overdue' | 'untouched' */
    data class StuckItem(val task: Task, val why: String, val label: String)

    // TODO(merge): use TaskFlow
    private fun pushCount(t: Task): Int = t.pushes?.size ?: 0

    private fun plural(n: Int, w: String) = "$n $w${if (n == 1) "" else "s"}"

    private class Ranked(val item: StuckItem, val rank: Int)

    fun stuckTasks(st: State, ref: String = Dates.today()): List<StuckItem> {
        val out = ArrayList<Ranked>()
        val cutoff = Dates.addDays(ref, -30)
        for (t in st.tasks) {
            if (t.status != TaskStatus.ACTIVE || t.someday == true || t.inbox == true || t.recurrence != null) continue
            if (!t.stuckOkUntil.isNullOrEmpty() && t.stuckOkUntil > ref) continue
            val w = t.waiting
            if (w != null) {
                val f = w.followUp
                val late = if (!f.isNullOrEmpty()) Dates.diffDays(f, ref) else 0
                if (!f.isNullOrEmpty() && late > 14) out.add(Ranked(StuckItem(t, "overdue", "Waiting ${plural(Math.floorDiv(late, 7), "week")}"), 5000 + late))
                continue
            }
            val pc = pushCount(t)
            val late = if (!t.dueDate.isNullOrEmpty()) Dates.diffDays(t.dueDate, ref) else 0
            if (pc >= 3) out.add(Ranked(StuckItem(t, "pushed", "Pushed $pc times"), 10000 + pc))
            else if (late > 14) out.add(Ranked(StuckItem(t, "overdue", "Overdue $late days"), 5000 + late))
            else {
                val age = Dates.diffDays(t.createdAt.take(10), ref)
                val recentPush = (t.pushes ?: emptyList()).any { it.at.take(10) > cutoff }
                if (age >= 30 && !recentPush && t.history.isEmpty() && (t.dueDate.isNullOrEmpty() || t.dueDate < cutoff)) {
                    out.add(Ranked(StuckItem(t, "untouched", "Not touched in $age days"), age))
                }
            }
        }
        return out.sortedByDescending { it.rank }.take(10).map { it.item }
    }
}
