package com.lifora.app.notify

import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.domain.StateRules
import com.lifora.app.model.Habit
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ItemRef
import com.lifora.app.model.Recurrence
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.model.Subscription
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** What the first button of a reminder does, and when it does nothing. */
class ReminderActionsTest {
    private val saved = Dates.clock
    private val zone = ZoneId.of("Asia/Kolkata")
    private val day = "2026-12-18"
    @Before fun pin() { Dates.clock = { LocalDate.parse(day) } }
    @After fun restore() { Dates.clock = saved }

    private val base = StateRules.emptyState().copy(settings = Settings(timezone = "Asia/Kolkata", briefMorning = "", briefEvening = ""))
    private fun of(st: State) = Reminders.compute(st, LocalDate.parse(day).atStartOfDay(zone).toInstant().toEpochMilli(), emptySet(), zone, 1)
    private fun task(time: String? = null, due: String = day) = Task(id = "t", title = "Rent", dueDate = due, dueTime = time, reminders = if (time == null) listOf(0) else emptyList(), createdAt = "2026-12-01")

    @Test fun aTaskIsDoneOnceAndCanBeTakenBack() {
        val st = base.copy(tasks = listOf(task("10:00")))
        val r = of(st).single()
        assertEquals("Done", r.done)
        val (after, did) = ReminderActions.done(st, r)!!
        assertEquals("done", after.tasks.single().status)
        assertEquals("Rent done", did.text)
        assertEquals(st, did.undo(after))
        assertNull(ReminderActions.done(after, r))
        // moved to another hour of the same day: still the same task
        assertNotNull(ReminderActions.done(base.copy(tasks = listOf(task("11:00"))), r))
        assertNull(ReminderActions.done(base.copy(tasks = listOf(task("10:00", "2026-12-20"))), r))
    }

    @Test fun aSecondTapLeavesTheNextDateAlone() {
        val daily = Recurrence(every = 1, unit = "day")
        for (t in listOf(task("10:00").copy(recurrence = daily), task().copy(recurrence = daily))) {
            val st = base.copy(tasks = listOf(t))
            val r = of(st).single()
            val after = ReminderActions.done(st, r)!!.first
            assertEquals("2026-12-19", after.tasks.single().dueDate)
            assertNull(ReminderActions.done(after, r))
        }
    }

    @Test fun doneMeansTheDayOfTheReminderNotTheOneMissedBefore() {
        val st = base.copy(tasks = listOf(task("10:00", "2026-12-16").copy(recurrence = Recurrence(every = 1, unit = "day"))))
        val r = of(st).single { it.kind == Reminders.Kind.START }
        val t = ReminderActions.done(st, r)!!.first.tasks.single()
        assertEquals("2026-12-19", t.dueDate)
        assertEquals(day, t.history.single().dueDate)
    }

    @Test fun aHabitCountsOnItsDayAndIsNeverTakenBack() {
        val h = Habit(id = "h", name = "Water", color = "#fff", time = "09:00", target = 2)
        val st = base.copy(habits = listOf(h))
        val r = of(st).single()
        val (one, did) = ReminderActions.done(st, r, "2026-12-19")!!
        assertEquals(mapOf(day to 1), one.habits.single().log)
        assertEquals("Water: 1 of 2", did.text)
        val two = ReminderActions.done(one, r)!!.first
        assertNull(ReminderActions.done(two, r))
    }

    /** Every kind a reminder can be about: with the sample data there, without any data gone. */
    @Test fun goneMeansDeletedForEveryKind() {
        val st = Sample.sampleState()
        val items = listOf(ItemRef("task", st.tasks[0].id), ItemRef("habit", st.habits[0].id), ItemRef("subscription", st.subscriptions[0].id), ItemRef("income", st.incomes[0].id),
            ItemRef("maintenance", st.schedules[0].id), ItemRef("renewal", st.renewals[0].id), ItemRef("warranty", st.assets[0].id), ItemRef("budget", st.budgets[0].id))
        for (i in items) { assertFalse(i.kind, ReminderActions.gone(st, i)); assertTrue(i.kind, ReminderActions.gone(base, i)) }
        assertFalse("a backup is no item", ReminderActions.gone(base, ItemRef("backup", "settings")))
        val t = task("10:00")
        assertFalse("done is not gone", ReminderActions.gone(base.copy(tasks = listOf(t.copy(status = "done"))), ItemRef("task", "t")))
    }

    @Test fun billsArePaidAndIncomeIsReceived() {
        val sub = Subscription(id = "s", name = "Netflix", amount = 199.0, nextRenewal = day, reminders = listOf(0))
        val pay = IncomeSource(id = "i", name = "Salary", amount = 5000.0, nextDate = day, every = 1, unit = "month")
        val st = base.copy(subscriptions = listOf(sub), incomes = listOf(pay))
        val rs = of(st).associateBy { it.item?.kind }
        assertEquals("Paid", rs["subscription"]?.done)
        assertEquals("Received", rs["income"]?.done)
        for (r in rs.values) {
            val (after, did) = ReminderActions.done(st, r)!!
            assertNull(ReminderActions.done(after, r))
            assertEquals(st, did.undo(after))
        }
        assertNull("paid by itself", of(st.copy(subscriptions = listOf(sub.copy(autopay = true)))).first { it.item?.kind == "subscription" }.done)
    }
}
