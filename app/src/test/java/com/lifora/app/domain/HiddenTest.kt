package com.lifora.app.domain

import com.lifora.app.core.toJson
import com.lifora.app.model.AppNotification
import com.lifora.app.model.Completion
import com.lifora.app.model.FocusSession
import com.lifora.app.model.ItemRef
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** What a person hides is nowhere to be found, and the totals do not change because of it. */
class HiddenTest {
    private val ref = "2026-12-22"
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 22) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private val secret = "Zebra appointment"
    /** The sample with one task, which cost something, and one habit under a name nothing else has. */
    private fun open(): State {
        val s = Sample.sampleState()
        val account = s.accounts.firstOrNull()?.id
        val t = s.tasks.first { it.status == "active" }.copy(id = "z", title = secret, dueDate = ref, reminders = listOf(0), notes = secret,
            history = listOf(Completion("zc", ref, "2026-12-22T10:00:00Z", cost = 640.0, accountId = account)))
        val h = s.habits.first().copy(id = "zh", name = secret)
        return s.copy(
            tasks = s.tasks + t, habits = s.habits + h,
            focusSessions = s.focusSessions + FocusSession("zf", "z", secret, start = "2026-12-22T08:00:00Z", minutes = 25),
            notifications = s.notifications + AppNotification("zn", "task:z:$ref:0", ItemRef("task", "z"), secret, "Due today", "2026-12-22T08:00:00Z", false),
        )
    }
    private fun hide(s: State) = s.copy(tasks = s.tasks.map { if (it.id == "z") it.copy(hidden = true) else it }, habits = s.habits.map { if (it.id == "zh") it.copy(hidden = true) else it })

    @Test fun `its name is nowhere in what pages and reminders and widgets work on`() {
        val seen = Hidden.without(hide(open()))
        assertFalse(secret in seen.toJson().toString())
        assertFalse(seen.toString().contains(secret))
        assertTrue(Engine.generateNotifications(seen, ref).none { secret in it.title })
        assertTrue(Engine.generateNotifications(open().copy(notifications = emptyList()), ref).any { secret in it.title })
    }

    @Test fun `money totals and focus time stay as they were`() {
        val was = open(); val seen = Hidden.without(hide(was))
        fun sums(s: State) = Engine.expenses(s).groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amount } }
        assertEquals(sums(was), sums(seen))
        assertEquals(Accounts.moved(was, ref), Accounts.moved(seen, ref))
        assertEquals(was.focusSessions.sumOf { it.minutes }, seen.focusSessions.sumOf { it.minutes })
    }

    @Test fun `nothing is copied when nothing is hidden and the marks are never saved`() {
        val s = open()
        assertSame(s, Hidden.without(s))
        assertFalse("hiddenCosts" in Hidden.without(hide(s)).toJson().toString())
    }

    @Test fun `a hidden bill that repeats is in no list of bills and its past costs stay in the report`() {
        val was = open().let { s -> s.copy(tasks = s.tasks.map { if (it.id == "z") it.copy(amount = 640.0, recurrence = Recurrence(1, "month")) else it }) }
        val seen = Hidden.without(hide(was))
        assertTrue(Bills.bills(was).any { it.name == secret && it.repeats })
        assertTrue(Bills.bills(seen).none { it.name == secret })
        val a = Bills.monthReport(was, "2026-12"); val b = Bills.monthReport(seen, "2026-12")
        assertEquals(a.bySource, b.bySource)
        assertEquals(a.byCat, b.byCat)
        assertTrue(b.top.none { it.label == secret })
    }
}
