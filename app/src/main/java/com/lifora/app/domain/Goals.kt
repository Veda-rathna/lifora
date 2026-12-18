package com.lifora.app.domain

import com.lifora.app.model.Goal
import com.lifora.app.model.Habit
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import kotlin.math.max

/** Goals: one place that brings together the money saved, the steps done and the habits kept. Ported from src/lib/goals.ts. */
object Goals {
    data class Money(val saved: Double, val target: Double, val pct: Double, val perMonth: Double? = null)
    data class Steps(val done: Int, val total: Int, val pct: Double, val next: List<Task>)
    data class HabitsPart(val done: Int, val planned: Int, val pct: Double)
    data class GoalProgress(
        val money: Money? = null,
        val steps: Steps? = null,
        val habits: HabitsPart? = null,
        val overall: Double = 0.0,
        val daysLeft: Int? = null,
    )

    /** Habit check-ins are measured over this many days, up to the reference day. */
    const val HABIT_WINDOW = 30

    /** A step counts as done: one-time when finished, repeating when it is not overdue after a real completion. */
    fun stepDone(t: Task, ref: String = Dates.today()): Boolean {
        if (t.recurrence == null) return t.status == TaskStatus.DONE
        return t.history.any { it.skipped != true } && Engine.taskStatus(t, ref) != "overdue"
    }

    fun goalProgress(st: State, goal: Goal, ref: String = Dates.today()): GoalProgress {
        val parts = mutableListOf<Double>()
        val target = goal.targetDate
        val daysLeft = if (!target.isNullOrEmpty()) Dates.diffDays(ref, target) else null

        var money: Money? = null
        val sg = if (!goal.savingsGoalId.isNullOrEmpty()) st.savingsGoals.find { it.id == goal.savingsGoalId } else null
        if (sg != null) {
            val end = if (target != null) target else sg.targetDate
            val i = Bills.goalInfo(sg.copy(targetDate = end), ref)
            money = Money(i.saved, sg.target, i.pct, i.perMonth?.takeIf { it != 0.0 })
            parts += i.pct
        }

        var steps: Steps? = null
        val tasks = st.tasks.filter { it.goalId == goal.id && it.status != TaskStatus.ARCHIVED }
        if (tasks.isNotEmpty()) {
            val open = tasks.filter { !stepDone(it, ref) }
            val next = open.sortedWith { a, b ->
                val c = JsCompat.localeCompare(a.dueDate ?: "9999", b.dueDate ?: "9999")
                if (c != 0) c else JsCompat.localeCompare(a.title, b.title)
            }.take(3)
            val done = tasks.size - open.size
            steps = Steps(done, tasks.size, done.toDouble() / tasks.size, next)
            parts += steps.pct
        }

        var habitsPart: HabitsPart? = null
        val habits = st.habits.filter { it.goalId == goal.id && it.archived != true }
        if (habits.isNotEmpty()) {
            var planned = 0
            var done = 0
            for (h in habits) {
                for (k in 0 until HABIT_WINDOW) {
                    val d = Dates.addDays(ref, -k)
                    if (d < h.createdAt || !plannedOn(h, d)) continue
                    planned++
                    if (doneOn(h, d)) done++
                }
            }
            habitsPart = HabitsPart(done, planned, if (planned != 0) done.toDouble() / planned else 0.0)
            if (planned != 0) parts += habitsPart.pct
        }

        val overall = if (parts.isNotEmpty()) parts.fold(0.0) { a, b -> a + b } / parts.size else 0.0
        return GoalProgress(money, steps, habitsPart, overall, daysLeft)
    }

    // TODO(merge): use Habits
    private fun plannedOn(h: Habit, d: String): Boolean = h.days.isNullOrEmpty() || h.days.contains(Dates.weekday(d))

    // TODO(merge): use Habits
    private fun doneOn(h: Habit, d: String): Boolean = countOn(h, d) >= max(1, h.target)

    // TODO(merge): use Habits
    private fun countOn(h: Habit, d: String): Int = h.log[d] ?: 0
}
