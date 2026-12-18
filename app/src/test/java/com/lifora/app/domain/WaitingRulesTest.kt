package com.lifora.app.domain

import com.lifora.app.model.ItemRef
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.Waiting
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class WaitingRulesTest {
    private val saved = Dates.clock
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 16) } }
    @After fun restore() { Dates.clock = saved }

    private val REF = "2026-12-16"
    private fun task(id: String, status: String = "active", dueDate: String? = null, waiting: Waiting? = null) =
        Task(id = id, title = "Quote", priority = "medium", status = status, reminders = listOf(0), history = emptyList(), createdAt = "2026-01-01", dueDate = dueDate, waiting = waiting)
    private fun stWith(vararg tasks: Task): State = StateRules.emptyState().copy(tasks = tasks.toList())

    @Test fun defaultsFollowUpTo3DaysAndStartsToday() {
        assertEquals("2026-12-19", WaitingRules.defaultFollowUp(REF))
        assertEquals(Waiting("Sam", REF, "2026-12-19"), WaitingRules.startWaiting(" Sam ", "2026-12-19", REF))
    }
    @Test fun listsFollowUpsWithin7DaysWithTheRightStatus() {
        val st = stWith(
            task("a", waiting = Waiting("Sam", "2026-12-10", "2026-12-14")),
            task("b", waiting = Waiting("Ann", "2026-12-10", REF)),
            task("c", waiting = Waiting("Bo", "2026-12-10", "2026-12-20")),
            task("d", waiting = Waiting("Cy", "2026-12-10", "2026-12-30")),
            task("e", waiting = Waiting("Di", "2026-12-10")),
            task("f", status = "done", waiting = Waiting("Ed", "2026-12-10", REF)),
        )
        val items = WaitingRules.waitingItems(st, REF)
        assertEquals(listOf("a" to "overdue", "b" to "due", "c" to "soon"), items.map { it.id to it.status })
        assertEquals("waiting:a", items[0].key)
        assertEquals("task", items[0].kind)
        assertEquals("Follow up: Quote", items[0].title)
        assertEquals("2026-12-14", items[0].date)
        assertTrue(Regex("^Waiting for Sam since ").containsMatchIn(items[0].detail))
    }
    @Test fun showsInAllItemsAndNotifiesOnceWithoutNormalTaskAlerts() {
        val st = stWith(task("a", dueDate = "2026-12-01", waiting = Waiting("Sam", "2026-12-10", REF)))
        assertEquals(1, Engine.allItems(st, REF).count { it.key == "waiting:a" })
        assertFalse(Engine.allItems(st, REF).any { it.key == "task:a" })
        val n = Engine.generateNotifications(st, REF)
        assertEquals(1, n.size)
        assertEquals("Follow up: Quote", n[0].title)
        assertEquals(ItemRef("task", "a"), n[0].ref)
        assertEquals(0, Engine.generateNotifications(st.copy(notifications = n), REF).size)
    }
}
