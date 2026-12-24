package com.lifora.app.domain

import com.lifora.app.model.Completion
import com.lifora.app.model.FocusSession
import com.lifora.app.model.Goal
import com.lifora.app.model.LifeArea
import com.lifora.app.model.Push
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** insights.test.ts */
class InsightsTest {
    private val saved = Dates.clock
    private val REF = "2026-12-16"
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 16) } }
    @After fun restore() { Dates.clock = saved }

    private var n = 0
    private fun task(id: String = "in${n++}", title: String = "x", dueDate: String? = null, dueTime: String? = null, durationMin: Int? = null,
                     areaId: String? = null, goalId: String? = null, recurrence: Recurrence? = null, pushes: List<Push>? = null,
                     history: List<Completion> = emptyList()) =
        Task(id = id, title = title, dueDate = dueDate, dueTime = dueTime, durationMin = durationMin, areaId = areaId, goalId = goalId, recurrence = recurrence,
            pushes = pushes, history = history, createdAt = "2026-11-01")
    private fun c(dueDate: String, doneDate: String, skipped: Boolean? = null) = Completion("c${n++}", dueDate, doneDate, skipped = skipped)
    private fun st0(): State = StateRules.emptyState().copy(lifeAreas = listOf(LifeArea("health", "Health", "#f00"), LifeArea("home", "Home", "#0f0")))

    @Test fun weekIsMondayToSunday() {
        assertEquals(Insights.Range("2026-12-14", "2026-12-20", "14\u201320 Dec"), Insights.periodRange("week", REF, 0))
        val p = Insights.periodRange("week", REF, -1)
        assertEquals(Triple("2026-12-07", "2026-12-13", "7\u201313 Dec"), Triple(p.from, p.to, p.label))
    }

    @Test fun weekAcrossAYearBoundary() {
        val p = Insights.periodRange("week", REF, 2)
        assertEquals(Triple("2026-12-28", "2027-01-03", "28 Dec 2026 \u2013 3 Jan 2027"), Triple(p.from, p.to, p.label))
    }

    @Test fun monthAndYearWithOffsetsOverTheYearBoundary() {
        assertEquals(Insights.Range("2026-12-01", "2026-12-31", "December 2026"), Insights.periodRange("month", REF, 0))
        assertEquals(Insights.Range("2027-01-01", "2027-01-31", "January 2027"), Insights.periodRange("month", REF, 1))
        val m = Insights.periodRange("month", "2026-01-10", -1)
        assertEquals("2025-12-01" to "2025-12-31", m.from to m.to)
        assertEquals(Insights.Range("2025-01-01", "2025-12-31", "2025"), Insights.periodRange("year", REF, -1))
        assertEquals("2025", Insights.prevRange("year", REF, 0).label)
        assertEquals("November 2026", Insights.prevRange("month", REF, 0).label)
    }

    @Test fun countsDoneOnTimeSkippedMissedAndPostponed() {
        val st = st0().copy(tasks = listOf(
            task(history = listOf(c("2026-12-14", "2026-12-14"), c("2026-12-14", "2026-12-15"), c("2026-12-15", "2026-12-15", true))),
            task(dueDate = "2026-12-15", pushes = listOf(Push(to = "2026-12-15", at = "2026-12-14T10:00:00Z"), Push(to = "2026-12-18", at = "2026-12-01T10:00:00Z"))),
        ))
        val r = Insights.insights(st, "2026-12-14", "2026-12-20", REF)
        assertEquals(Insights.TaskCounts(done = 2, onTime = 1, postponed = 1, missed = 1, skipped = 1), r.tasks)
        assertEquals(1, r.mostPostponed.size)
        assertEquals(1, r.mostPostponed[0].count)
    }

    @Test fun addsFocusMinutesAndTimedTasksPerAreaSorted() {
        val st = st0().copy(
            tasks = listOf(task(areaId = "home", dueTime = "09:00", durationMin = 30, history = listOf(c("2026-12-15", "2026-12-15"))), task(id = "tt", areaId = "health")),
            focusSessions = listOf(
                FocusSession("f1", "tt", "a", null, "2026-12-15T12:00:00", 50, true),
                FocusSession("f2", null, "b", null, "2026-12-15T12:00:00", 10, true, areaId = "home"),
                FocusSession("f3", null, "c", null, "2026-11-01T12:00:00", 99, true),
            ),
        )
        val r = Insights.insights(st, "2026-12-14", "2026-12-20", REF)
        assertEquals(listOf("Health" to 50, "Home" to 40), r.timeByArea.map { it.name to it.minutes })
        assertEquals(60, r.focusMin)
    }

    @Test fun measuresRoutinesAgainstOccurrences() {
        val st = st0().copy(tasks = listOf(task(dueDate = "2026-12-16", recurrence = Recurrence(1, "day", "schedule"),
            history = listOf(c("2026-12-14", "2026-12-14"), c("2026-12-15", "2026-12-15", true)))))
        val r = Insights.insights(st, "2026-12-14", "2026-12-20", REF)
        assertEquals(Insights.HabitStats(planned = 3, done = 1, rate = 1.0 / 3), r.routines)
    }

    @Test fun countsGoalsReachedStepsAndTheTrend() {
        val st = st0().copy(
            goals = listOf(Goal("g", "G", "#000", createdAt = "2026-01-01", done = true, doneAt = "2026-12-15"), Goal("h", "H", "#000", createdAt = "2026-01-01", done = true, doneAt = "2026-11-15")),
            tasks = listOf(task(goalId = "g", history = listOf(c("2026-12-15", "2026-12-15")))),
        )
        val r = Insights.insights(st, "2026-12-14", "2026-12-20", REF)
        assertEquals(Insights.GoalStats(1, 1), r.goals)
        assertEquals(7, r.trend.size)
        assertEquals(1, r.trend[1].done)
        assertEquals(emptyList<Insights.GoalTime>(), r.timeByGoal)
        assertEquals(12, Insights.insights(st, "2026-01-01", "2026-12-31", REF).trend.size)
        assertTrue(Insights.insights(st, "2026-12-01", "2026-12-31", REF).trend.size >= 5)
    }

    @Test fun listsTheMostPostponedWithCountsInRangeOnly() {
        fun p(d: String) = Push(to = d, at = d + "T08:00:00Z")
        val st = st0().copy(tasks = listOf(task(title = "A", pushes = listOf(p("2026-12-14"), p("2026-12-15"), p("2026-12-16"))), task(title = "B", pushes = listOf(p("2026-12-14"), p("2026-10-01")))))
        val r = Insights.insights(st, "2026-12-14", "2026-12-20", REF)
        assertEquals(listOf("A" to 3, "B" to 1), r.mostPostponed.map { it.title to it.count })
    }

    @Test fun changesArePercentagesOfTheNumberBefore() {
        val st = st0().copy(tasks = listOf(task(history = listOf(c("2026-12-14", "2026-12-14"), c("2026-12-07", "2026-12-07"), c("2026-12-08", "2026-12-10")))))
        val d = Insights.changes(Insights.insights(st, "2026-12-14", "2026-12-20", REF), Insights.insights(st, "2026-12-07", "2026-12-13", REF)) { "$it min" }
        assertEquals("\u221250%, was 2", d.done)
        assertEquals("+100%, was 50%", d.onTime)
        assertEquals("Same as before", d.postponed)
        assertEquals("", d.habits)
        assertEquals("", d.focus)
    }

    @Test fun aChangeSaysWhatTheNumberWas() {
        assertEquals("+33%, was 60%", Insights.change(80, 60, "60%"))
        assertEquals("\u221225%, was 1.3 h", Insights.change(60, 80, "1.3 h"))
        assertEquals("Was 0", Insights.change(3, 0, "0")) // no percentage of nothing
        assertEquals("\u2212100%, was 3", Insights.change(0, 3, "3"))
        assertEquals("Was 1000", Insights.change(1001, 1000, "1000")) // less than half a percent
        assertEquals("Same as before", Insights.change(0, 0, "0"))
    }
}
