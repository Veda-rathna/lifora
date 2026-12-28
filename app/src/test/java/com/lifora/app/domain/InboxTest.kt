package com.lifora.app.domain

import com.lifora.app.model.Recurrence
import com.lifora.app.model.Task
import com.lifora.app.model.Waiting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxTest {
    private var seq = 0
    private fun task(o: (Task) -> Task = { it }) = o(Task(id = "i${seq++}", title = "T", reminders = listOf(0), createdAt = "2026-01-01"))

    @Test fun splitsTasksIntoTabs() {
        val a = task { it.copy(inbox = true) }; val b = task { it.copy(dueDate = "2026-12-20") }
        val c = task { it.copy(waiting = Waiting("Ravi", "2026-12-01")) }; val d = task { it.copy(someday = true) }
        val e = task { it.copy(status = "done") }; val f = task { it.copy(status = "archived", inbox = true) }
        val all = listOf(a, b, c, d, e, f)
        assertEquals(listOf(a), Inbox.listFor("inbox", all))
        assertEquals(listOf(b), Inbox.listFor("active", all))
        assertEquals(listOf(c), Inbox.listFor("waiting", all))
        assertEquals(listOf(d), Inbox.listFor("someday", all))
        assertEquals(listOf(e), Inbox.listFor("done", all))
        assertEquals(listOf(f), Inbox.listFor("archived", all))
        assertEquals(emptyList<Task>(), Inbox.listFor("plans", all))
        assertEquals(1, Inbox.inboxCount(all))
        assertEquals(1, Inbox.waitingCount(all))
    }

    @Test fun toDoShowsEveryTaskOnceUnderItsHeading() {
        val ref = "2026-12-18"
        fun on(date: String) = task { it.copy(dueDate = date) }
        val late = on("2026-12-10"); val now = on(ref); val last = on("2026-12-25"); val after = on("2026-12-26"); val none = task()
        val sort = task { it.copy(inbox = true) }; val waiting = task { it.copy(waiting = Waiting("Ravi", "2026-12-01"), dueDate = "2026-12-10") }; val someday = task { it.copy(someday = true) }
        // put off: it stands on the day it was put off to
        val off = task { it.copy(dueDate = "2026-12-10", snoozedUntil = "2026-12-20") }
        val gone = listOf(task { it.copy(status = "done") }, task { it.copy(status = "archived") })
        val shown = Inbox.todo(listOf(someday, waiting, none, after, last, now, late, sort, off) + gone, ref)
        assertEquals(
            listOf(Todo.SORT to listOf(sort), Todo.OVERDUE to listOf(late), Todo.TODAY to listOf(now), Todo.WEEK to listOf(last, off), Todo.LATER to listOf(after),
                Todo.NO_DATE to listOf(none), Todo.WAITING to listOf(waiting), Todo.SOMEDAY to listOf(someday)), shown,
        )
        assertEquals(emptyList<Any>(), Inbox.todo(gone, ref))
    }

    @Test fun aDateClearsInbox() {
        val t = Inbox.sortToDate(task { it.copy(inbox = true) }, "2026-12-20")
        assertNull(t.inbox); assertEquals("2026-12-20", t.dueDate)
    }

    @Test fun anAreaKeepsItInTheInbox() {
        val t = Inbox.setArea(task { it.copy(inbox = true) }, "home")
        assertEquals(true, t.inbox); assertEquals("home", t.areaId)
    }

    @Test fun somedayDoneSortingAndBringBack() {
        val s = Inbox.sortToSomeday(task { it.copy(inbox = true) })
        assertNull(s.inbox); assertEquals(true, s.someday)
        assertNull(Inbox.bringBack(s).someday)
        assertNull(Inbox.doneSorting(task { it.copy(inbox = true) }).inbox)
        // undated goes back to the inbox, dated to Active
        assertEquals(true, Inbox.bringBack(s).inbox)
        assertNull(Inbox.bringBack(s.copy(dueDate = "2026-12-20")).inbox)
    }

    @Test fun captureRule() {
        assertTrue(Inbox.isUndatedCapture())
        assertFalse(Inbox.isUndatedCapture(dueDate = "2026-12-20"))
        assertFalse(Inbox.isUndatedCapture(recurrence = Recurrence(every = 1, unit = "day")))
    }

    @Test fun waitingLine() {
        val f = { d: String -> d.substring(5) }
        assertEquals("Waiting for Ravi since 12-01, follow up 12-10", Inbox.waitingLine(Waiting("Ravi", "2026-12-01", "2026-12-10"), f))
        assertEquals("Waiting for Ravi since 12-01", Inbox.waitingLine(Waiting("Ravi", "2026-12-01"), f))
        assertEquals("Waiting for someone since 12-01", Inbox.waitingLine(Waiting("", "2026-12-01"), f))
    }
}
