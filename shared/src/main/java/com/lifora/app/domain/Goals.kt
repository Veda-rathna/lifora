package com.lifora.app.domain

import com.lifora.app.model.Goal
import com.lifora.app.model.Habit
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import kotlin.math.max

/** Goals: one place that brings together the money saved, the steps done, the habits kept and the numbers reached. Ported from src/lib/goals.ts. */
object Goals {
    data class Money(val saved: Double, val target: Double, val pct: Double, val perMonth: Double? = null)
    data class Steps(val done: Int, val total: Int, val pct: Double, val next: List<Task>, /** every step done, the last one first */ val ticked: List<Task> = emptyList())
    data class HabitsPart(val done: Int, val planned: Int, val pct: Double)
    data class GoalProgress(
        val money: Money? = null,
        val steps: Steps? = null,
        val habits: HabitsPart? = null,
        val overall: Double = 0.0,
        val daysLeft: Int? = null,
        /** the numbers of the goal together, from 0 to 1 */
        val numbers: Double? = null,
    )

    /** Habit check-ins are measured over this many days, up to the reference day. */
    const val HABIT_WINDOW = 30

    /** A step counts as done: one-time when finished, repeating when it is not overdue after a real completion. */
    fun stepDone(t: Task, ref: String = Dates.today()): Boolean {
        if (t.recurrence == null) return t.status == TaskStatus.DONE
        return t.history.any { it.skipped != true } && Engine.taskStatus(t, ref) != "overdue"
    }

    /** The day a step was last done; null when nobody wrote it down. */
    fun doneOn(t: Task): String? = t.history.find { it.skipped != true }?.doneDate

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
            val (ticked, open) = tasks.partition { stepDone(it, ref) }
            val next = open.sortedWith { a, b ->
                val c = JsCompat.localeCompare(a.dueDate ?: "9999", b.dueDate ?: "9999")
                if (c != 0) c else JsCompat.localeCompare(a.title, b.title)
            }.take(3)
            val done = ticked.size
            steps = Steps(done, tasks.size, done.toDouble() / tasks.size, next, ticked.sortedByDescending { doneOn(it) ?: "" })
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
                    if (d < h.createdAt || !Habits.plannedOn(h, d)) continue
                    planned++
                    if (Habits.doneOn(h, d)) done++
                }
            }
            habitsPart = HabitsPart(done, planned, if (planned != 0) done.toDouble() / planned else 0.0)
            if (planned != 0) parts += habitsPart.pct
        }

        // together one part, so a goal with many numbers does not forget its steps
        val numbers = goal.numbers?.takeIf { it.isNotEmpty() }?.map(GoalNumbers::part)?.average()?.also { parts += it }

        val overall = if (parts.isNotEmpty()) parts.fold(0.0) { a, b -> a + b } / parts.size else 0.0
        return GoalProgress(money, steps, habitsPart, overall, daysLeft, numbers)
    }
}
