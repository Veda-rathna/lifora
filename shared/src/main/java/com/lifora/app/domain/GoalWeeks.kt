package com.lifora.app.domain

import com.lifora.app.model.Anchor
import com.lifora.app.model.Goal
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus

/**
 * The weekly score of a goal: of all that was planned for it in a week, how much was done in that week. Planned are the days of its habits and the dates of its tasks; what was skipped on
 * purpose is not planned. It is worked out from what is already ticked, so it also knows the weeks before somebody first looks at it.
 */
object GoalWeeks {
    const val USUAL = 4
    /** How many weeks one can choose to look back. */
    val CHOICES = listOf(4, 8, 12)

    /** The week that starts on the Monday [from]. */
    data class Week(val from: String, val planned: Int, val done: Int) { val part: Double? get() = if (planned == 0) null else done.toDouble() / planned }

    fun length(goal: Goal): Int = (goal.scoreWeeks ?: USUAL).coerceIn(1, 52)

    /** The last [n] weeks, the oldest first. The last one is this week so far: what is still to come in it does not count yet, and today counts once it is done. */
    fun weeks(st: State, goal: Goal, ref: String = Dates.today(), n: Int = length(goal)): List<Week> {
        val first = Dates.addDays(CalendarRules.weekStart(ref), -7 * (n - 1))
        val planned = IntArray(n); val done = IntArray(n)
        fun count(due: String, doneDate: String?) {
            if (due < first) return
            val i = Dates.diffDays(first, due) / 7
            // ticked before its week has come
            if (i >= n) return
            planned[i]++
            if (doneDate != null && doneDate <= Dates.addDays(first, 7 * i + 6)) done[i]++
        }
        for (h in st.habits) {
            if (h.goalId != goal.id || h.archived == true) continue
            var d = maxOf(first, h.createdAt.take(10))
            while (d <= ref) {
                if (Habits.plannedOn(h, d)) { val ok = Habits.doneOn(h, d); if (ok || d < ref) count(d, if (ok) d else null) }
                d = Dates.addDays(d, 1)
            }
        }
        val paused = ScheduleRules.pausedPlanIds(st)
        for (t in st.tasks) if (t.goalId == goal.id && t.status != TaskStatus.ARCHIVED) {
            for (c in t.history) {
                if (c.skipped != true) count(c.dueDate.ifEmpty { c.doneDate }, c.doneDate)
                for (d in missed(t, c.dueDate, c.missed ?: 0)) count(d, null)
            }
            if (t.status != TaskStatus.ACTIVE || t.someday == true || t.dueDate.isNullOrEmpty() || t.dueDate >= ref || !t.planId.isNullOrEmpty() && t.planId in paused) continue
            // what repeats after it was done has only its next date
            if (t.recurrence?.anchor == Anchor.SCHEDULE) for (d in ScheduleRules.occurrences(t, first, Dates.addDays(ref, -1), MOST)) count(d, null) else count(t.dueDate, null)
        }
        return List(n) { Week(Dates.addDays(first, 7 * it), planned[it], done[it]) }
    }

    /** The dates a repeating task passed over after [due], because it was ticked late. */
    private fun missed(t: Task, due: String, n: Int): List<String> {
        val r = t.recurrence?.takeIf { n > 0 && due.isNotEmpty() } ?: return emptyList()
        var d = due
        return List(minOf(n, MOST)) { d = ScheduleRules.stepRecurrence(d, r, t.skips); d }
    }

    private const val MOST = 1200

    /** From 0 to 1: the weeks with something planned, each counting the same. Null when there was none. */
    fun score(weeks: List<Week>): Double? = weeks.mapNotNull { it.part }.takeIf { it.isNotEmpty() }?.average()
}
