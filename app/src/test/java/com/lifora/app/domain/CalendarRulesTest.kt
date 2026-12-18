package com.lifora.app.domain

import com.lifora.app.domain.CalendarRules.CalEvent
import com.lifora.app.model.Category
import com.lifora.app.model.Completion
import com.lifora.app.model.Habit
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State
import com.lifora.app.model.Subscription
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class CalendarRulesTest {
    private val REF = "2026-12-14" // a Monday
    private val cats = listOf(Category("health", "Health", "#e377c2"), Category("bills", "Bills", "#d62728"))
    private var seq = 0
    private val saved = Dates.clock
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 14) } }
    @After fun restore() { Dates.clock = saved }

    private fun task(o: (Task) -> Task = { it }) = o(Task(id = "t${seq++}", title = "x", reminders = emptyList(), createdAt = REF))
    private fun ev(start: Int, end: Int, title: String = "e") = CalEvent(key = title + start, kind = "task", refId = title, title = title, date = REF, start = start, end = end, color = "#fff", status = "ok", recurring = false)
    private fun empty(f: (State) -> State = { it }) = f(StateRules.emptyState())
    private fun habit(o: (Habit) -> Habit = { it }) = o(Habit(id = "h${seq++}", name = "Walk", color = "#8c9bff", target = 1, log = emptyMap(), createdAt = "2026-12-01"))
    private fun daily() = Recurrence(1, "day", "schedule")

    // ranges
    @Test fun weeksStartOnMonday() {
        assertEquals("2026-12-14", CalendarRules.weekStart("2026-12-17"))
        assertEquals("2026-12-14", CalendarRules.weekStart("2026-12-20"))
        assertEquals(7, CalendarRules.viewRange("week", "2026-12-17").days.size)
        assertEquals("2026-11-30", CalendarRules.viewRange("month", "2026-12-17").from)
    }

    @Test fun stepsMonthsAndIsoWeeks() {
        assertEquals("2026-02-01", CalendarRules.stepView("month", "2026-01-31", 1))
        assertEquals(51, CalendarRules.isoWeek("2026-12-14"))
        assertEquals(53, CalendarRules.isoWeek("2027-01-01"))
    }

    @Test fun viewRangesOfOtherViews() {
        assertEquals(CalendarRules.ViewRange("2026-12-17", "2026-12-17", listOf("2026-12-17")), CalendarRules.viewRange("day", "2026-12-17"))
        assertEquals("2026-12-19", CalendarRules.viewRange("3day", "2026-12-17").to)
        assertEquals(42, CalendarRules.viewRange("month", "2026-12-17").days.size)
        assertEquals(CalendarRules.ViewRange("2026-01-01", "2026-12-31", emptyList()), CalendarRules.viewRange("year", "2026-06-01"))
        assertEquals(30, CalendarRules.viewRange("agenda", "2026-12-17").days.size)
        assertEquals("2027-01-01", CalendarRules.stepView("year", "2026-06-01", 1))
        assertEquals("2026-11-01", CalendarRules.stepView("month", "2026-12-20", -1))
        assertEquals("2027-01-01", CalendarRules.stepView("month", "2026-12-20", 1))
        assertEquals("2026-12-31", CalendarRules.stepView("agenda", "2026-12-01", 1).let { Dates.addDays(it, 0) })
        assertEquals("2026-12-20", CalendarRules.stepView("3day", "2026-12-17", 1))
    }

    // events
    @Test fun leavesSomedayTasksOffTheCalendar() {
        val st = empty { it.copy(tasks = listOf(task { t -> t.copy(title = "Idea", dueDate = REF, someday = true) }, task { t -> t.copy(title = "Real", dueDate = REF) })) }
        assertEquals(listOf("Real"), CalendarRules.buildEvents(st, REF, REF, REF).map { it.title })
    }

    @Test fun expandsRecurringTimedTasksIntoBlocks() {
        val st = empty { it.copy(tasks = listOf(task { t -> t.copy(title = "Gym", dueDate = REF, dueTime = "07:00", durationMin = 90, recurrence = daily()) })) }
        val evs = CalendarRules.buildEvents(st, REF, "2026-12-20", REF)
        assertEquals(7, evs.size)
        assertEquals(420, evs[0].start); assertEquals(510, evs[0].end); assertEquals("Gym", evs[0].title)
    }

    @Test fun projectsSubscriptionsAndShowsCompletedTasksWhenAsked() {
        val st = empty { it.copy(
            subscriptions = listOf(Subscription(id = "s", name = "Phone", amount = 1.0, cycleEvery = 1, cycleUnit = "week", nextRenewal = REF, status = "active", reminders = emptyList(), payments = emptyList(), createdAt = REF)),
            tasks = listOf(task { t -> t.copy(title = "Old", status = "done", dueDate = "2026-12-10", history = listOf(Completion(id = "h", dueDate = "2026-12-10", doneDate = "2026-12-10"))) })) }
        assertEquals(3, CalendarRules.buildEvents(st, REF, "2026-12-28", REF).count { it.kind == "subscription" })
        assertEquals("Old", CalendarRules.buildEvents(st, "2026-12-01", REF, REF, showDone = true).find { it.done }?.title)
    }

    @Test fun putsTimedHabitsOnTheirPlannedDaysAndLeavesUntimedOnesOff() {
        val walk = habit { it.copy(id = "walk", time = "06:30", durationMin = 45, days = listOf(1, 3, 5), log = mapOf(REF to 1)) }
        val st = empty { it.copy(habits = listOf(walk, habit { h -> h.copy(name = "Water", target = 8) })) }
        val evs = CalendarRules.buildEvents(st, "2026-12-10", "2026-12-20", REF)
        // Wed 16 and Fri 18 ahead; Mon 14 is done (hidden unless completed are shown); past days stay off
        assertEquals(listOf("2026-12-16", "2026-12-18"), evs.map { it.date })
        assertEquals("habit", evs[0].kind); assertEquals("walk", evs[0].refId); assertEquals(390, evs[0].start); assertEquals(435, evs[0].end); assertEquals("ok", evs[0].status)
        val withDone = CalendarRules.buildEvents(st, "2026-12-10", "2026-12-20", REF, showDone = true)
        assertEquals(true, withDone.find { it.date == REF }?.done)
        assertEquals(0, CalendarRules.buildEvents(st, REF, "2026-12-20", REF, habits = false).size)
        val archived = st.copy(habits = listOf(walk.copy(archived = true)) + st.habits.drop(1))
        assertEquals(0, CalendarRules.buildEvents(archived, REF, "2026-12-20", REF).size)
    }

    @Test fun countsTimedHabitsAsBusyTimeForClashChecks() {
        val st = empty { it.copy(habits = listOf(Habit(id = "gym", name = "Gym", color = "#fff", target = 1, log = emptyMap(), createdAt = REF, time = "07:00"))) }
        assertEquals(listOf(Block("habit:gym", "Gym", REF, 420, 450)), ScheduleRules.stateBlocks(st, REF, REF))
        assertEquals(1, ScheduleRules.clashesForTask(st, task { it.copy(dueDate = REF, dueTime = "07:15", durationMin = 30) }, REF).size)
        assertEquals(0, ScheduleRules.clashesForTask(st, task { it.copy(dueDate = REF, dueTime = "07:30", durationMin = 30) }, REF).size)
    }

    @Test fun laysOutOverlappingBlocksSideBySide() {
        val p = CalendarRules.layoutDay(listOf(ev(60, 120, "a"), ev(90, 150, "b"), ev(200, 260, "c")))
        assertEquals(CalendarRules.Placed(ev(60, 120, "a"), 0, 2), p.find { it.ev.title == "a" })
        assertEquals(CalendarRules.Placed(ev(90, 150, "b"), 1, 2), p.find { it.ev.title == "b" })
        assertEquals(CalendarRules.Placed(ev(200, 260, "c"), 0, 1), p.find { it.ev.title == "c" })
    }

    @Test fun widensTheHourRangeToFitEarlyEvents() {
        assertEquals(5 to 23, CalendarRules.hourRange(listOf(ev(300, 360)), false))
        assertEquals(0 to 24, CalendarRules.hourRange(emptyList(), true))
    }

    @Test fun movesAWholeSeriesByTheDraggedAmount() {
        val t = task { it.copy(dueDate = REF, dueTime = "07:00", recurrence = Recurrence(1, "week", "schedule")) }
        val m = CalendarRules.moveTask(t, "2026-12-21", "2026-12-23", 600)
        assertEquals("2026-12-16", m.dueDate); assertEquals("10:00", m.dueTime)
    }

    // quick add
    @Test fun readsDateTimeLengthRepeatAndCategory() {
        val q = CalendarRules.parseQuickAdd("Gym tomorrow 7pm 1h every week #health", REF, cats)
        assertEquals("Gym", q.title); assertEquals("2026-12-15", q.date); assertEquals("19:00", q.time); assertEquals(60, q.durationMin); assertEquals("health", q.category)
        assertEquals(1, q.recurrence!!.every); assertEquals("week", q.recurrence!!.unit)
    }

    @Test fun readsTimeRangesAndWeekdays() {
        CalendarRules.parseQuickAdd("Team review fri 10-11:30am", REF).let {
            assertEquals("Team review", it.title); assertEquals("2026-12-18", it.date); assertEquals("10:00", it.time); assertEquals(90, it.durationMin)
        }
        CalendarRules.parseQuickAdd("Pay rent 5 jan !", REF).let { assertEquals("Pay rent", it.title); assertEquals("2027-01-05", it.date); assertEquals("high", it.priority) }
        CalendarRules.parseQuickAdd("call amma at 6", REF).let { assertEquals("Call amma", it.title); assertEquals(REF, it.date); assertEquals("18:00", it.time) }
        CalendarRules.parseQuickAdd("standup weekdays 9:30 15 min", REF).let {
            assertEquals("Standup", it.title); assertEquals("09:30", it.time); assertEquals(15, it.durationMin); assertEquals(listOf(1, 2, 3, 4, 5), it.recurrence!!.weekdays)
        }
    }

    @Test fun keepsPlainTextAsATitleWithNoDate() {
        assertEquals(CalendarRules.QuickAdd(title = "Buy milk"), CalendarRules.parseQuickAdd("buy milk", REF))
    }

    @Test fun quickAddExtras() {
        assertNull(CalendarRules.parseQuickAdd("my friend is here", REF).date)
        assertEquals("2026-12-21", CalendarRules.parseQuickAdd("Review next monday", REF).date)
        assertEquals("2026-12-14", CalendarRules.parseQuickAdd("Review monday", REF).date)
        assertEquals("2026-12-17", CalendarRules.parseQuickAdd("Class every thu", REF).date)
        assertEquals("2026-12-20", CalendarRules.parseQuickAdd("Trip in 6 days", REF).date)
        assertEquals("2026-12-14", CalendarRules.parseQuickAdd("Dinner tonight", REF).date)
        assertEquals("20:00", CalendarRules.parseQuickAdd("Dinner tonight", REF).time)
        assertEquals("2026-12-31", CalendarRules.parseQuickAdd("Party 31/12", REF).date)
        assertEquals("2027-01-03", CalendarRules.parseQuickAdd("Party 3.1", REF).date)
        assertEquals("2026-12-25", CalendarRules.parseQuickAdd("Cake dec 25th", REF).date)
        assertEquals("12:00", CalendarRules.parseQuickAdd("Lunch noon", REF).time)
        assertEquals(90, CalendarRules.parseQuickAdd("Study 1.5 hours", REF).durationMin)
        assertEquals("urgent", CalendarRules.parseQuickAdd("Fix !urgent", REF).priority)
        assertEquals(3, CalendarRules.parseQuickAdd("Water every 3 days", REF).recurrence!!.every)
        assertEquals("month", CalendarRules.parseQuickAdd("Rent monthly", REF).recurrence!!.unit)
        assertNotNull(CalendarRules.parseQuickAdd("Call 2026-12-30", REF).date)
        assertTrue(CalendarRules.parseQuickAdd("Rent monthly", REF).date == REF)
    }

    @Test fun labelsAndFormats() {
        assertEquals("07:05", CalendarRules.fmtMin(425))
        assertEquals("12 AM", CalendarRules.labelHour(0)); assertEquals("Noon", CalendarRules.labelHour(12)); assertEquals("3 PM", CalendarRules.labelHour(15)); assertEquals("7 AM", CalendarRules.labelHour(7))
        assertEquals("12:30 AM", CalendarRules.labelTime(30)); assertEquals("7 PM", CalendarRules.labelTime(19 * 60)); assertEquals("12:05 PM", CalendarRules.labelTime(12 * 60 + 5))
    }
}
