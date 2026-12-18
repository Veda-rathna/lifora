package com.lifora.app.domain

import com.lifora.app.model.Push
import com.lifora.app.model.Recurrence
import com.lifora.app.model.Task
import com.lifora.app.model.Waiting
import org.junit.Assert.assertEquals
import org.junit.Test

class StuckTest {
    private val REF = "2026-12-16"
    private var n = 0
    private fun task(o: (Task) -> Task = { it }) = o(Task(id = "s${n++}", title = "x", reminders = emptyList(), createdAt = "2026-12-10"))
    private fun run(vararg t: Task) = Stuck.stuckTasks(StateRules.emptyState().copy(tasks = t.toList()), REF)
    private fun push(k: Int) = List(k) { Push(from = "2026-12-01", to = "2026-12-02", at = "2026-12-01T10:00:00Z") }

    @Test fun flagsPushed3Plus() {
        val r = run(task { it.copy(pushes = push(4), dueDate = "2026-12-20") }, task { it.copy(pushes = push(2)) })
        assertEquals(1, r.size)
        assertEquals("pushed", r[0].why); assertEquals("Pushed 4 times", r[0].label)
    }

    @Test fun flagsOverdueMoreThan14Days() {
        assertEquals("Overdue 20 days", run(task { it.copy(dueDate = "2026-11-26") })[0].label)
        assertEquals(0, run(task { it.copy(dueDate = "2026-12-02") }).size)
    }

    @Test fun flagsUntouchedTasks() {
        val r = run(task { it.copy(createdAt = "2026-11-01") })
        assertEquals("untouched", r[0].why); assertEquals("Not touched in 45 days", r[0].label)
        assertEquals(0, run(task { it.copy(createdAt = "2026-11-01", dueDate = "2026-12-30") }).size)
        assertEquals(0, run(task { it.copy(createdAt = "2026-11-01", pushes = listOf(Push(to = "a", at = "2026-12-10T00:00:00Z"))) }).size)
        assertEquals(0, run(task { it.copy(createdAt = "2026-12-01") }).size)
    }

    @Test fun priorityPushedOverOverdueOneEntryPerTask() {
        val r = run(task { it.copy(pushes = push(3), dueDate = "2026-11-01", createdAt = "2026-10-01") })
        assertEquals(1, r.size); assertEquals("pushed", r[0].why)
    }

    @Test fun skipsSomedayInboxRecurringDoneAndKeptTasks() {
        val due = "2026-11-01"
        assertEquals(0, run(
            task { it.copy(dueDate = due, someday = true) }, task { it.copy(dueDate = due, inbox = true) }, task { it.copy(dueDate = due, status = "done") },
            task { it.copy(dueDate = due, recurrence = Recurrence(every = 1, unit = "day")) }, task { it.copy(dueDate = due, stuckOkUntil = "2026-12-20") }).size)
        assertEquals(1, run(task { it.copy(dueDate = due, stuckOkUntil = "2026-12-10") }).size)
    }

    @Test fun waitingTasksOnlyAfterFollowUpIs14PlusDaysLate() {
        assertEquals("Waiting 3 weeks", run(task { it.copy(waiting = Waiting("a", "2026-10-01", "2026-11-25"), dueDate = "2026-10-01") })[0].label)
        assertEquals(0, run(task { it.copy(waiting = Waiting("a", "2026-10-01", "2026-12-10")) }).size)
        assertEquals(0, run(task { it.copy(waiting = Waiting("a", "2026-10-01"), dueDate = "2026-10-01") }).size)
    }

    @Test fun sortsWorstFirstAndCapsAt10() {
        val many = (0 until 12).map { i -> task { it.copy(dueDate = "2026-11-%02d".format(i + 1)) } }
        val r = run(*many.toTypedArray(), task { it.copy(pushes = push(3)) })
        assertEquals(10, r.size); assertEquals("pushed", r[0].why); assertEquals("Overdue 45 days", r[1].label)
    }
}
