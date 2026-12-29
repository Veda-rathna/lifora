package com.lifora.app.domain

import com.lifora.app.model.Completion
import com.lifora.app.model.Goal
import com.lifora.app.model.Habit
import com.lifora.app.model.Payment
import com.lifora.app.model.Recurrence
import com.lifora.app.model.SavingsGoal
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** goals.test.ts */
class GoalsTest {
    private val saved = Dates.clock
    private val REF = "2026-12-14"
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 14) } }
    @After fun restore() { Dates.clock = saved }

    private var n = 0
    private fun task(title: String = "x", status: String = "active", dueDate: String? = null, recurrence: Recurrence? = null, history: List<Completion> = emptyList()) =
        Task(id = "t${n++}", title = title, status = status, dueDate = dueDate, recurrence = recurrence, history = history, createdAt = "2026-12-01", goalId = "g")
    private fun habit(days: List<Int>? = null, log: Map<String, Int> = emptyMap()) =
        Habit(id = "h${n++}", name = "Run", color = "#0ff", days = days, target = 1, log = log, goalId = "g", createdAt = "2026-01-01")
    private val goal = Goal("g", "Japan 2027", "#8c9bff", createdAt = "2026-01-01")
    private val sav = SavingsGoal("s", "Japan", 100000.0, null, "#fff", listOf(Payment("a", "2026-10-01", 30000.0), Payment("b", "2026-11-01", 10000.0)), createdAt = "2026-01-01")
    private fun base(): State = StateRules.emptyState().copy(goals = listOf(goal))

    @Test fun moneyOnly() {
        val st = base().copy(savingsGoals = listOf(sav))
        val p = Goals.goalProgress(st, goal.copy(savingsGoalId = "s", targetDate = "2027-06-14"), REF)
        assertEquals(40000.0, p.money!!.saved, 0.0); assertEquals(100000.0, p.money!!.target, 0.0); assertEquals(0.4, p.money!!.pct, 1e-12)
        assertEquals(60000.0 / 6, p.money!!.perMonth!!, 0.5)
        assertNull(p.steps)
        assertEquals(0.4, p.overall, 1e-5)
        assertEquals(182, p.daysLeft)
    }

    @Test fun stepsOnly() {
        val st = base().copy(tasks = listOf(task(status = "done"), task(), task(status = "archived")))
        val p = Goals.goalProgress(st, goal, REF)
        assertEquals(1, p.steps!!.done); assertEquals(2, p.steps!!.total); assertEquals(0.5, p.steps!!.pct, 0.0)
        assertNull(p.money)
        assertEquals(0.5, p.overall, 0.0)
    }

    @Test fun averagesAllThreeParts() {
        val log = (1..15).associate { "2026-12-${it.toString().padStart(2, '0')}" to 1 }
        val st = base().copy(savingsGoals = listOf(sav), tasks = listOf(task(status = "done"), task()), habits = listOf(habit(log = log)))
        val p = Goals.goalProgress(st, goal.copy(savingsGoalId = "s"), REF)
        assertEquals(30, p.habits!!.planned)
        assertEquals(14, p.habits!!.done)
        assertEquals((0.4 + 0.5 + 14.0 / 30) / 3, p.overall, 1e-5)
    }

    @Test fun countsARepeatingTaskDoneOnlyWhileItIsNotOverdue() {
        val rec = Recurrence(1, "month", "schedule")
        val hist = listOf(Completion("c", "2026-11-20", "2026-11-20"))
        val st = base().copy(tasks = listOf(
            task(recurrence = rec, dueDate = "2026-12-20", history = hist), // done, next one in the future
            task(recurrence = rec, dueDate = "2026-12-01", history = hist), // overdue
            task(recurrence = rec, dueDate = "2026-12-20"), // never completed
        ))
        val s = Goals.goalProgress(st, goal, REF).steps!!
        assertEquals(1, s.done); assertEquals(3, s.total)
    }

    @Test fun ordersNextStepsByDueDateThreeAtMost() {
        val st = base().copy(tasks = listOf(
            task("d", dueDate = "2026-12-30"), task("a", dueDate = "2026-12-16"), task("none"), task("b", dueDate = "2026-12-20"), task("done", status = "done"),
        ))
        assertEquals(listOf("a", "b", "d"), Goals.goalProgress(st, goal, REF).steps!!.next.map { it.title })
    }

    @Test fun measuresHabitsOverTheLast30DaysOnlyOnPlannedDays() {
        val st = base().copy(habits = listOf(habit(days = listOf(1), log = mapOf("2026-12-14" to 1, "2026-12-07" to 1, "2026-10-01" to 1))))
        val p = Goals.goalProgress(st, goal, REF).habits!!
        assertEquals(5, p.planned) // Mondays: Nov 16, 23, 30, Dec 7, 14
        assertEquals(2, p.done)
        assertEquals(0.4, p.pct, 1e-12)
    }

    @Test fun `a ticked step opens again as it was`() {
        for (was in listOf(task("plain"), task("dated", dueDate = "2026-12-10"), task("weekly", dueDate = "2026-12-12", recurrence = Recurrence(1, "week")))) {
            val done = Engine.completeTask(was, REF)
            val steps = Goals.goalProgress(base().copy(tasks = listOf(done)), goal, REF).steps!!
            assertEquals(was.title, listOf(done), steps.ticked)
            assertEquals(was, Engine.untick(done))
        }
        // finished long ago, without a note of when
        assertEquals("active", Engine.untick(task(status = "done")).status)
    }

    @Test fun `unticking goes back past the skipped dates, and the last tick comes first`() {
        val was = task("weekly", dueDate = "2026-12-12", recurrence = Recurrence(1, "week"))
        val skipped = Engine.completeTask(Engine.completeTask(was, REF), REF) { it.copy(skipped = true) }
        assertEquals(REF, Goals.doneOn(skipped))
        assertEquals(was, Engine.untick(skipped))
        val old = Engine.completeTask(task("old"), "2026-12-01"); val new = Engine.completeTask(task("new"), "2026-12-09")
        assertEquals(listOf("new", "old"), Goals.goalProgress(base().copy(tasks = listOf(old, new)), goal, REF).steps!!.ticked.map { it.title })
    }
}
