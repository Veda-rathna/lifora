package com.lifora.app.domain

import com.lifora.app.core.StateMerge
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.model.GoogleCalendar
import com.lifora.app.model.Plan
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStep
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One date of a repeating task, skipped or moved. 2027-01-04 is a Monday. */
class OneDateTest {
    private val ref = "2027-01-04"
    private val weekly = Task("t", "Class", dueDate = "2027-01-04", dueTime = "09:00", recurrence = Recurrence(1, "week"), createdAt = "2026-12-01")
    private fun dates(t: Task) = ScheduleRules.occurrences(t, "2027-01-01", "2027-02-01")

    @Test fun aLaterDateIsLeftOut() {
        val t = OneDate.skip(weekly, "2027-01-11", ref)
        assertEquals(listOf("2027-01-04", "2027-01-18", "2027-01-25", "2027-02-01"), dates(t))
        assertEquals("the tick goes past it", "2027-01-18", Engine.completeTask(t, ref).dueDate)
        assertNull("it was no miss", Engine.completeTask(t, "2027-01-14").history[0].missed)
        assertEquals(listOf("2027-01-11"), OneDate.left(t)); assertEquals(dates(weekly), dates(OneDate.back(t, "2027-01-11"))); assertNull(OneDate.back(t, "2027-01-11").skips)
    }

    @Test fun theNextDateIsSkippedAsFromTheMenu() {
        val t = OneDate.skip(weekly, "2027-01-04", ref)
        assertEquals("2027-01-11", t.dueDate); assertEquals(true, t.history[0].skipped)
    }

    @Test fun movingTheNextDateKeepsTheWeekday() {
        val (series, single) = OneDate.move(weekly, "2027-01-04", "2027-01-06", "15:00", ref)
        assertEquals(listOf("2027-01-11", "2027-01-18", "2027-01-25", "2027-02-01"), dates(series)); assertTrue("moved is not done", series.history.isEmpty())
        assertEquals("2027-01-06" to "15:00", single!!.dueDate to single.dueTime); assertNull(single.recurrence); assertFalse(single.id == weekly.id)
    }

    @Test fun takingBackTheTickBeforeDoesNotBringTheMovedDateAgain() {
        val ticked = Engine.completeTask(weekly.copy(dueDate = "2026-12-28"), "2026-12-28")
        val back = Engine.undoComplete(OneDate.move(ticked, "2027-01-04", "2027-01-06", ref = ref).series)
        assertEquals("2026-12-28", back.dueDate); assertEquals("2027-01-11", Engine.completeTask(back, "2026-12-28").dueDate)
    }

    @Test fun movingALaterDate() {
        val t = weekly.copy(steps = listOf(TaskStep("s", "Books", true)), deadline = "2027-01-05T23:59")
        val (series, single) = OneDate.move(t, "2027-01-18", "2027-01-19", ref = ref)
        assertEquals("2027-01-04", series.dueDate); assertFalse("2027-01-18" in dates(series)); assertTrue("today's step stays ticked", series.steps!![0].done)
        assertFalse(single!!.steps!![0].done); assertEquals("its own deadline", "2027-01-19T23:59", single.deadline)
        assertEquals("no later than the day itself", "2027-01-23T23:59", OneDate.move(t, "2027-01-18", "2027-01-22", ref = ref).single!!.deadline)
    }

    @Test fun anOverdueDailyTaskComesBackToday() {
        val t = weekly.copy(recurrence = Recurrence(1, "day"), dueDate = "2027-01-01")
        assertEquals(ref, OneDate.move(t, "2027-01-01", "2027-01-05", ref = ref).series.dueDate)
    }

    @Test fun whatCanBeChanged() {
        assertTrue(OneDate.can(weekly, "2027-01-18")); assertTrue(OneDate.can(weekly, "2027-01-04"))
        for (d in listOf("2027-01-12", "2026-12-28", "")) assertFalse(d, OneDate.can(weekly, d))
        assertFalse("already left out", OneDate.can(OneDate.skip(weekly, "2027-01-18", ref), "2027-01-18")); assertFalse(OneDate.can(weekly.copy(recurrence = null), ref))
        val after = weekly.copy(recurrence = Recurrence(1, "week", anchor = "completion"))
        assertTrue(OneDate.can(after, ref)); assertFalse("only a guess", OneDate.can(after, "2027-01-11"))
        val m = OneDate.move(after, ref, "2027-01-06", ref = ref); assertNull(m.single); assertEquals("2027-01-06", m.series.dueDate)
    }

    @Test fun aPlanDoesNotMakeTheMovedOneRepeat() {
        val plan = Plan("p", "Plan", "2027-01-04", loop = true, cycleDays = 7)
        val (_, single) = OneDate.move(weekly.copy(planId = "p", planRepeat = "weekly"), ref, "2027-01-06", ref = ref)
        assertNull(PlanImport.applyPlanSwitches(plan, listOf(single!!), ref)[0].recurrence)
        assertEquals("the plan moves, and so does what it leaves out", setOf("2027-01-13"), PlanImport.shiftPlan("p", listOf(weekly.copy(planId = "p", skips = mapOf("2027-01-11" to 1))), 2)[0].skips!!.keys)
    }

    @Test fun twoDevicesEachLeaveOutADate() {
        val base = State(tasks = listOf(weekly.copy(skips = mapOf("2027-01-11" to 1))))
        fun with(vararg d: String) = State(tasks = listOf(weekly.copy(skips = d.associateWith { 1 }))).toJson()
        assertEquals(setOf("2027-01-11", "2027-01-18", "2027-01-25"), StateMerge.merge(base.toJson(), with("2027-01-11", "2027-01-18"), with("2027-01-11", "2027-01-25")).toState().tasks[0].skips!!.keys)
    }

    @Test fun googleLeavesTheSameDatesOut() {
        fun said(t: Task) = CalendarOut.events(State(tasks = listOf(t)), GoogleCalendar("c", zone = "Asia/Kolkata"), ref).single().body["recurrence"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("RRULE:FREQ=WEEKLY"), said(weekly))
        val t = weekly.copy(skips = mapOf("2027-01-25" to 1, "2027-01-11" to 1, "2026-12-28" to 1))
        assertEquals(listOf("RRULE:FREQ=WEEKLY", "EXDATE;TZID=Asia/Kolkata:20270111T090000,20270125T090000"), said(t))
        assertEquals("EXDATE;VALUE=DATE:20270111,20270125", said(t.copy(dueTime = null))[1])
    }
}
