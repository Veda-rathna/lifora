package com.lifora.app.domain

import com.lifora.app.core.StateMerge
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.model.Goal
import com.lifora.app.model.GoalNumber
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoalNumbersTest {
    private val run = GoalNumber("r", "Longest run", "km", 0.0, 5.0)
    private val weight = GoalNumber("w", "Weight", "kg", 78.0, 73.0)
    private val st = State(goals = listOf(Goal("g", "Fit", "#000000", numbers = listOf(run, weight))))
    private fun State.n(id: String) = goals[0].numbers!!.first { it.id == id }

    @Test fun theNewestDayCounts() {
        val s = GoalNumbers.log(GoalNumbers.log(st, "g", "r", "2027-01-03", 3.0), "g", "r", "2027-01-01", 4.0)
        assertEquals("3 of 5 km", GoalNumbers.line(s.n("r"))); assertEquals(.6, GoalNumbers.part(s.n("r")), 1e-9)
        assertEquals("4 of 5 km", GoalNumbers.line(GoalNumbers.unlog(s, "g", "r", "2027-01-03").n("r")))
    }

    @Test fun aTargetCanBeLower() {
        fun at(v: Double) = weight.copy(log = mapOf("2027-01-01" to v))
        assertEquals(.5, GoalNumbers.part(at(75.5)), 1e-9); assertEquals(0.0, GoalNumbers.part(at(80.0)), 0.0); assertEquals(1.0, GoalNumbers.part(at(70.0)), 0.0)
        assertEquals("75.5 kg, to 73 kg", GoalNumbers.line(at(75.5)))
    }

    @Test fun theNumbersAreOnePartOfTheGoal() {
        val s = GoalNumbers.log(st, "g", "r", "2027-01-01", 5.0).copy(tasks = listOf(Task("t", "Buy shoes", status = TaskStatus.DONE, goalId = "g")))
        val p = Goals.goalProgress(s, s.goals[0], "2027-01-01")
        assertEquals(.5, p.numbers!!, 1e-9); assertEquals(.75, p.overall, 1e-9); assertNull(Goals.goalProgress(s, Goal("x", "x", "#000000")).numbers)
    }

    @Test fun whatIsTyped() {
        assertEquals(listOf(72.5, 72.5, 10000.0, 1234567.5, null, null), listOf("72.5", " 72,5", "10,000", "1,234,567.5", "", "much").map(GoalNumbers::parse))
    }

    @Test fun twoDevicesWriteDownDifferentDays() {
        val a = GoalNumbers.log(st, "g", "r", "2027-01-01", 2.0); val b = GoalNumbers.log(st, "g", "r", "2027-01-02", 3.0)
        assertEquals(mapOf("2027-01-01" to 2.0, "2027-01-02" to 3.0), StateMerge.merge(st.toJson(), a.toJson(), b.toJson()).toState().n("r").log)
    }
}
