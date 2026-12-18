package com.lifora.app.domain

import com.lifora.app.model.Completion
import com.lifora.app.model.Habit
import com.lifora.app.model.LifeArea
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** balance.test.ts */
class BalanceTest {
    private val saved = Dates.clock
    private val REF = "2026-12-16"
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 16) } }
    @After fun restore() { Dates.clock = saved }

    private var n = 0
    private fun task(areaId: String? = null, status: String = "active", dueDate: String? = null, history: List<Completion> = emptyList()) =
        Task(id = "bl${n++}", title = "x", status = status, dueDate = dueDate, history = history, createdAt = "2026-11-01", areaId = areaId)
    private fun st0(): State = StateRules.emptyState().copy(lifeAreas = listOf(LifeArea("health", "Health", "#f00"), LifeArea("home", "Home", "#0f0")))
    private fun done(dueDate: String, doneDate: String) = Completion("c${n++}", dueDate, doneDate)
    private fun parts(td: Int, to: Int, hp: Int, hd: Int, ga: Double, gc: Int) =
        Balance.BalanceParts(Balance.TaskPart(td, to), Balance.HabitPart(hp, hd), Balance.GoalPart(ga, gc))

    @Test fun isNullWithNothingPlanned() {
        val b = Balance.areaBalance(st0(), REF)
        assertEquals(listOf(null, null), b.map { it.score })
        assertFalse(b[0].neglected)
    }

    @Test fun weightsTasksHabitsGoalsAndRenormalises() {
        assertEquals(67, Balance.scoreOf(parts(2, 2, 4, 0, 0.0, 0)))
        assertEquals(75, Balance.scoreOf(parts(1, 1, 1, 0, 1.0, 1)))
        assertEquals(40, Balance.scoreOf(parts(0, 0, 0, 0, 0.4, 1)))
    }

    @Test fun countsOnTimeCompletionsAndOverdueOpenTasks() {
        val st = st0().copy(tasks = listOf(
            task("health", "done", "2026-12-10", listOf(done("2026-12-10", "2026-12-10"))),
            task("health", "done", "2026-12-05", listOf(done("2026-12-05", "2026-12-08"))),
            task("health", dueDate = "2026-12-01"),
        ))
        val h = Balance.areaBalance(st, REF)[0]
        assertEquals(Balance.TaskPart(3, 1), h.parts.tasks)
        assertEquals(33, h.score)
        assertEquals("2026-12-10", h.lastActivity)
        assertEquals(6, h.daysSince)
        assertFalse(h.neglected)
    }

    @Test fun flagsNeglectAfter14DaysOrNoActivityWithOpenItems() {
        val st = st0().copy(tasks = listOf(task("health", "done", history = listOf(done("2026-11-30", "2026-11-30"))), task("home", dueDate = "2027-01-01")))
        val b = Balance.areaBalance(st, REF)
        assertEquals(16, b[0].daysSince)
        assertTrue(b[0].neglected)
        assertNull(b[1].daysSince)
        assertTrue(b[1].neglected)
    }

    @Test fun usesHabitCheckInsAsActivity() {
        val h = Habit("h1", "Run", "#fff", target = 1, log = mapOf("2026-12-15" to 1), createdAt = "2026-12-01", areaId = "health")
        val b = Balance.areaBalance(st0().copy(habits = listOf(h)), REF)[0]
        assertEquals(1, b.daysSince)
        assertEquals(1, b.parts.habits.done)
    }

    private fun stale(): State = st0().copy(tasks = listOf(
        task("health", "done", history = listOf(done("2026-11-30", "2026-11-30"))), task("health", dueDate = "2027-01-01"),
        task("home", "done", history = listOf(done("2026-12-01", "2026-12-01"))), task("home", dueDate = "2027-01-01"),
    ))

    @Test fun nudgePicksTheMostNeglectedAreaWithOpenItems() {
        assertEquals(Balance.NudgeArea("health", "Health", 16), Balance.nudgeArea(stale(), REF))
    }

    @Test fun nudgeSkipsAreasWithoutOpenItemsAndRespectsTheSetting() {
        val st = stale().let { s -> s.copy(tasks = s.tasks.filter { !(it.areaId == "health" && it.status == "active") }) }
        assertEquals("home", Balance.nudgeArea(st, REF)?.areaId)
        val st2 = stale().let { it.copy(settings = it.settings.copy(areaNudge = false)) }
        assertNull(Balance.nudgeArea(st2, REF))
    }

    @Test fun nudgeAddsALineToTheMorningSummary() {
        val b = Brief.dailyBrief(stale(), REF)
        assertEquals("health", b.nudge?.areaId)
        assertTrue(Brief.briefText(b, "morning")!!.body.contains("Health: nothing done in 16 days. Add one small step?"))
    }

    @Test fun balanceHistoryGivesOldestFirstMonthlyScores() {
        val st = st0().copy(tasks = listOf(task("health", "done", history = listOf(done("2026-12-10", "2026-12-10")))))
        val h = Balance.balanceHistory(st, REF, 3)
        assertEquals(listOf("2026-10", "2026-11", "2026-12"), h[0].points.map { it.month })
        assertEquals(listOf(null, null, 100), h[0].points.map { it.score })
    }
}
