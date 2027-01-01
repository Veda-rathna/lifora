package com.lifora.app.domain

import com.lifora.app.model.Goal
import com.lifora.app.model.Habit
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 2027-01-04 and 2027-01-11 are Mondays; today is Wednesday the 13th. */
class GoalWeeksTest {
    private val ref = "2027-01-13"
    private val goal = Goal("g", "Fit", "#000000")
    private fun weeks(vararg t: Task, n: Int = 2, habits: List<Habit> = emptyList()) = GoalWeeks.weeks(State(tasks = t.toList(), habits = habits, goals = listOf(goal)), goal, ref, n).map { it.done to it.planned }
    private fun once(due: String, done: String? = null) = Task("t$due", "Once", dueDate = due, goalId = "g").let { if (done == null) it else Engine.completeTask(it, done) }

    @Test fun aHabitCountsOnItsDays() {
        val h = Habit("h", "Run", "#000000", days = listOf(1, 3, 5), goalId = "g", createdAt = "2027-01-01", log = mapOf("2027-01-04" to 1, "2027-01-08" to 1, "2027-01-11" to 1))
        assertEquals("today is not missed yet", listOf(2 to 3, 1 to 1), weeks(habits = listOf(h)))
        assertEquals(listOf(2 to 3, 2 to 2), weeks(habits = listOf(h.copy(log = h.log + (ref to 1)))))
        assertEquals("another goal's", listOf(0 to 0, 0 to 0), weeks(habits = listOf(h.copy(goalId = "x"))))
    }

    @Test fun aTaskCountsInTheWeekItWasFor() {
        assertEquals(listOf(1 to 1, 0 to 0), weeks(once("2027-01-06", "2027-01-08")))
        assertEquals("done a week late", listOf(0 to 1, 0 to 0), weeks(once("2027-01-06", "2027-01-11")))
        assertEquals("open and late", listOf(0 to 1, 0 to 0), weeks(once("2027-01-06")))
        assertEquals("still to come", listOf(0 to 0, 0 to 0), weeks(once(ref), once("2027-01-15")))
        assertEquals("done before its day", listOf(0 to 0, 1 to 1), weeks(once("2027-01-15", "2027-01-12")))
    }

    @Test fun aRepeatingTaskCountsEachDate() {
        val daily = Task("d", "Stretch", dueDate = "2027-01-04", goalId = "g", recurrence = Recurrence(1, "day"))
        assertEquals("never ticked", listOf(0 to 7, 0 to 2), weeks(daily))
        assertEquals("ticked late, what was between is missed", listOf(1 to 4, 0 to 0), weeks(Engine.completeTask(daily, "2027-01-08").copy(dueDate = ref)))
        assertEquals("skipped on purpose", listOf(0 to 0, 0 to 0), weeks(Engine.completeTask(daily, "2027-01-04") { it.copy(skipped = true) }.copy(dueDate = ref)))
        assertEquals("a date left out", listOf(0 to 6, 0 to 2), weeks(OneDate.skip(daily, "2027-01-06", ref)))
    }

    @Test fun eachWeekCountsTheSame() {
        val w = listOf(GoalWeeks.Week("a", 1, 1), GoalWeeks.Week("b", 0, 0), GoalWeeks.Week("c", 10, 0))
        assertEquals(.5, GoalWeeks.score(w)!!, 1e-9); assertNull(GoalWeeks.score(w.subList(1, 2)))
        assertEquals(4, GoalWeeks.length(goal)); assertEquals(12, GoalWeeks.weeks(State(), goal.copy(scoreWeeks = 12), ref).size); assertEquals("2027-01-11", GoalWeeks.weeks(State(), goal, ref).last().from)
    }
}
