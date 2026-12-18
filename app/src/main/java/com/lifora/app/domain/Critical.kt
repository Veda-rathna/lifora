package com.lifora.app.domain

import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus

/** Rule-based "critical" score for active tasks, ported from src/lib/critical.ts. */
object Critical {
    data class Scored(val score: Int, val reasons: List<String>)
    data class CriticalTask(val task: Task, val score: Int, val reasons: List<String>)

    private val PRIO = mapOf("urgent" to 40, "high" to 25, "medium" to 10, "low" to 0)
    const val CRITICAL_MIN = 30

    // TODO(merge): use TaskFlow
    private fun pushCount(t: Task): Int = t.pushes?.size ?: 0
    // TODO(merge): use TaskFlow
    private fun openBlockers(t: Task, all: List<Task>): List<Task> {
        val ids = t.blockedBy
        if (ids.isNullOrEmpty()) return emptyList()
        val byId = LinkedHashMap<String, Task>().also { m -> all.forEach { m[it.id] = it } }
        return ids.mapNotNull { byId[it] }.filter { it.status == TaskStatus.ACTIVE && it.recurrence == null }
    }
    // TODO(merge): use TaskFlow
    private fun isParked(t: Task, all: List<Task>): Boolean = t.inbox == true || t.someday == true || t.waiting != null || openBlockers(t, all).isNotEmpty()

    private fun plural(n: Int, w: String) = "$n $w${if (n == 1) "" else "s"}"

    private class Band(val pts: Int, val why: String)

    /** Points and a phrase for how close a date is. `weight` scales the points (deadline weighs more). */
    private fun dateBand(date: String?, ref: String, label: String, weight: Double): Band? {
        if (date.isNullOrEmpty()) return null
        val d = Dates.diffDays(ref, date.take(10))
        fun pts(base: Int) = JsCompat.round(base * weight).toInt()
        return when {
            d < 0 -> Band(pts(30), "$label passed ${plural(-d, "day")} ago")
            d == 0 -> Band(pts(25), "$label today")
            d <= 2 -> Band(pts(18), "$label in ${plural(d, "day")}")
            d <= 7 -> Band(pts(8), "$label in ${plural(d, "day")}")
            else -> null
        }
    }

    fun scoreTask(t: Task, st: State, ref: String): Scored {
        if (t.status != TaskStatus.ACTIVE || isParked(t, st.tasks)) return Scored(0, emptyList())
        val parts = ArrayList<Band>()
        val prio = PRIO[t.priority] ?: 0
        if (prio > 0) parts.add(Band(prio, t.priority.replaceFirstChar { it.uppercase() }))
        dateBand(t.deadline, ref, "Deadline", 1.0)?.let { parts.add(it) }
        dateBand(t.dueDate, ref, "Due", 0.7)?.let { parts.add(it) }
        val pushes = pushCount(t)
        if (pushes > 0) parts.add(Band(minOf(24, pushes * 6), "Pushed ${plural(pushes, "time")}"))
        val waiting = st.tasks.count { it.status == TaskStatus.ACTIVE && it.id != t.id && it.blockedBy?.contains(t.id) == true }
        if (waiting > 0) parts.add(Band(minOf(30, waiting * 10), "${plural(waiting, "task")} wait${if (waiting == 1) "s" else ""} on this"))
        val goal = if (!t.goalId.isNullOrEmpty()) st.goals.find { it.id == t.goalId } else null
        if (goal != null && !goal.targetDate.isNullOrEmpty() && goal.done != true) {
            val d = Dates.diffDays(ref, goal.targetDate.take(10))
            if (d <= 30) parts.add(Band(10, "Goal date is near"))
        }
        val sorted = parts.sortedByDescending { it.pts }
        return Scored(sorted.sumOf { it.pts }, sorted.map { it.why })
    }

    /** The top n active tasks worth a second look (score 30 or more), highest first. */
    fun criticalTasks(st: State, ref: String, n: Int = 3): List<CriticalTask> =
        st.tasks.map { task -> scoreTask(task, st, ref).let { CriticalTask(task, it.score, it.reasons) } }
            .filter { it.score >= CRITICAL_MIN }
            .sortedWith { a, b -> if (a.score != b.score) b.score - a.score else JsCompat.localeCompare(a.task.title, b.task.title) }
            .take(n)
}
