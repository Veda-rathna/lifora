package com.lifora.app.domain

import com.lifora.app.model.Recurrence
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class ScheduleRulesTest {
    private val saved = Dates.clock
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 16) } }
    @After fun restore() { Dates.clock = saved }

    private var seq = 0
    private fun task(id: String = "x${seq++}", title: String = "T", dueDate: String? = null, dueTime: String? = null, durationMin: Int? = null, recurrence: Recurrence? = null) =
        Task(id = id, title = title, priority = "medium", status = "active", reminders = listOf(0), history = emptyList(), createdAt = "2026-01-01",
            dueDate = dueDate, dueTime = dueTime, durationMin = durationMin, recurrence = recurrence)

    // describe('repeats and clashes')
    @Test fun weekdayOnlyRepeatsSkipTheWeekend() {
        val r = Recurrence(1, "day", "schedule", weekdays = listOf(1, 2, 3, 4, 5))
        assertEquals("2026-12-21", ScheduleRules.stepRecurrence("2026-12-18", r)) // Fri -> Mon
        assertEquals(
            listOf("2026-12-19", "2026-12-20", "2026-12-26", "2026-12-27"),
            ScheduleRules.occurrences("2026-12-19", r.copy(weekdays = listOf(0, 6)), "2026-12-19", "2026-12-27"),
        )
    }

    private fun gymState() = StateRules.emptyState().copy(tasks = listOf(
        task("gym", "Gym", "2026-12-14", "07:00", 60, Recurrence(1, "day", "schedule"))))

    @Test fun findsOverlapsIncludingWithRepeatingItems() {
        val st = gymState()
        val c = ScheduleRules.clashesForTask(st, task("x", "DP", "2026-12-18", "07:30", 30), "2026-12-14")
        assertEquals(1, c.size)
        assertEquals("Gym", c[0].b.title)
        assertEquals(0, ScheduleRules.clashesForTask(st, task("y", dueDate = "2026-12-18", dueTime = "08:00", durationMin = 30), "2026-12-14").size)
    }
    @Test fun suggestsTheNextFreeSlot() {
        assertEquals(Slot("2026-12-18", "08:00"), ScheduleRules.nextFreeSlot(gymState(), task("x", dueDate = "2026-12-18", dueTime = "07:30", durationMin = 30), "2026-12-14"))
    }
    @Test fun theHealthMeterRisesWithOverlapsAndPackedDays() {
        val st = gymState()
        val calm = ScheduleRules.scheduleHealth(st, "2026-12-14", "2026-12-14", "2026-12-14")
        assertEquals("good", calm.level)
        val busy = st.copy(tasks = st.tasks + listOf(
            task(title = "DSA", dueDate = "2026-12-14", dueTime = "07:30", durationMin = 60),
            task(title = "Mock", dueDate = "2026-12-14", dueTime = "07:45", durationMin = 60)))
        val h = ScheduleRules.scheduleHealth(busy, "2026-12-14", "2026-12-14", "2026-12-14")
        assertEquals(3, h.overlaps)
        assertEquals("bad", h.level)
        assertTrue(h.score > calm.score)
    }

    // helpers with no web test of their own
    @Test fun niceTimeAndStamp() {
        assertEquals("7 AM", ScheduleRules.niceTime("07:00"))
        assertEquals("7:30 PM", ScheduleRules.niceTime("19:30"))
        assertEquals("12 AM", ScheduleRules.niceTime("00:00"))
        assertEquals("14 Dec, 11 PM", ScheduleRules.niceStamp("2026-12-14T23:00"))
    }
    @Test fun repeatKindsRoundTrip() {
        for (k in listOf("daily", "weekly", "weekdays", "weekends")) assertEquals(k, ScheduleRules.recurrenceToRepeat(ScheduleRules.repeatToRecurrence(k)))
        assertEquals("none", ScheduleRules.recurrenceToRepeat(null))
    }
}
