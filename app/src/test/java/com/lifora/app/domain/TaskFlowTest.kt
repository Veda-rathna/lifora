package com.lifora.app.domain

import com.lifora.app.model.Push
import com.lifora.app.model.Task
import com.lifora.app.model.Waiting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun task(
    id: String = "x", title: String = "Task", status: String = "active", dueDate: String? = null, inbox: Boolean? = null, someday: Boolean? = null,
    waiting: Waiting? = null, blockedBy: List<String>? = null,
) = Task(id = id, title = title, priority = "medium", status = status, reminders = emptyList(), history = emptyList(), createdAt = "2026-01-01",
    dueDate = dueDate, inbox = inbox, someday = someday, waiting = waiting, blockedBy = blockedBy)

/** groundwork2.test.ts (moveTask / snoozeTask / openBlockers / isParked) and the taskflow parts of pushes.test.ts. */
class TaskFlowTest {
    private val at = "2026-12-10T09:00:00.000Z"

    @Test fun recordsAPushOnlyWhenTheDateGetsLater() {
        val t = task(dueDate = "2026-12-10")
        val later = TaskFlow.moveTask(t, "2026-12-12", "drag", at)
        assertEquals(listOf(Push("2026-12-10", "2026-12-12", at, "drag")), later.pushes)
        assertEquals(1, TaskFlow.pushCount(later))

        val earlier = TaskFlow.moveTask(t, "2026-12-08", "drag", at)
        assertNull(earlier.pushes)
        assertEquals(0, TaskFlow.pushCount(earlier))

        val same = TaskFlow.moveTask(t, "2026-12-10", "drag", at)
        assertEquals(0, TaskFlow.pushCount(same))
        assertNull(t.pushes)
    }
    @Test fun snoozeTaskAlwaysRecordsAPushEvenWhenTheSnoozeDateIsEarlier() {
        val t = task(dueDate = "2026-12-20")
        val s = TaskFlow.snoozeTask(t, "2026-12-18", at)
        assertEquals("2026-12-18", s.snoozedUntil)
        assertEquals("2026-12-20", s.dueDate)
        assertEquals(listOf(Push("2026-12-20", "2026-12-18", at, "snooze")), s.pushes)
    }
    @Test fun pushCountCountsEveryRecordedPush() {
        var t = task(dueDate = "2026-12-01")
        t = TaskFlow.moveTask(t, "2026-12-02", "edit", at)
        t = TaskFlow.snoozeTask(t, "2026-12-05", at)
        t = TaskFlow.moveTask(t, "2026-12-09", "tomorrow", at)
        assertEquals(3, TaskFlow.pushCount(t))
        assertEquals(0, TaskFlow.pushCount(task()))
    }

    // pushes.test.ts (taskflow part)
    @Test fun moveTaskCountsOnlyLaterDates() {
        val t = task(dueDate = "2026-12-10")
        assertEquals(1, TaskFlow.pushCount(TaskFlow.moveTask(t, "2026-12-12", "review")))
        assertEquals(0, TaskFlow.pushCount(TaskFlow.moveTask(t, "2026-12-08", "review")))
        assertEquals(0, TaskFlow.pushCount(TaskFlow.moveTask(task(), "2026-12-08", "review")))
    }
    @Test fun snoozeTaskRecordsASnoozePush() {
        val o = TaskFlow.snoozeTask(task(dueDate = "2026-12-10"), "2026-12-12", "2026-12-10T08:00:00Z")
        assertEquals(listOf(Push("2026-12-10", "2026-12-12", "2026-12-10T08:00:00Z", "snooze")), o.pushes)
    }

    @Test fun puttingOffMovesATaskButNotTheDaysOfOneThatRepeats() {
        val moved = TaskFlow.putOff(task(dueDate = "2026-12-10").copy(snoozedUntil = "2026-12-30"), "2026-12-12", at)
        assertEquals("2026-12-12", moved.dueDate); assertNull(moved.snoozedUntil); assertEquals(1, TaskFlow.pushCount(moved))
        val daily = task(dueDate = "2026-12-10").copy(recurrence = com.lifora.app.model.Recurrence(every = 1, unit = "day"))
        TaskFlow.putOff(daily, "2026-12-12", at).let { assertEquals("2026-12-10", it.dueDate); assertEquals("2026-12-12", it.snoozedUntil) }
        val asked = task(dueDate = "2026-12-10", waiting = Waiting("Ravi", "2026-12-01", "2026-12-10"))
        TaskFlow.putOff(asked, "2026-12-12", at).let { assertEquals("2026-12-12", it.waiting!!.followUp); assertEquals("2026-12-10", it.dueDate); assertNull(it.pushes) }
        TaskFlow.putOff(task(inbox = true), "2026-12-12", at).let { assertNull(it.inbox); assertEquals("2026-12-12", it.dueDate) }
        assertNull(TaskFlow.putOff(task(someday = true), "2026-12-12", at).someday)
    }

    private val blocker = task(id = "a", title = "Blocker", status = "active")
    private val doneBlocker = task(id = "d", title = "Done", status = "done")

    @Test fun openBlockersIgnoresDoneTasksAndUnknownIds() {
        val t = task(id = "x", blockedBy = listOf("a", "d", "missing"))
        assertEquals(listOf(blocker), TaskFlow.openBlockers(t, listOf(blocker, doneBlocker)))
        assertEquals(emptyList<Task>(), TaskFlow.openBlockers(task(blockedBy = listOf("d", "missing")), listOf(blocker, doneBlocker)))
        assertEquals(emptyList<Task>(), TaskFlow.openBlockers(task(), listOf(blocker)))
    }
    @Test fun isParkedForInboxSomedayWaitingAndAnOpenBlocker() {
        val all = listOf(blocker, doneBlocker)
        assertTrue(TaskFlow.isParked(task(inbox = true), all))
        assertTrue(TaskFlow.isParked(task(someday = true), all))
        assertTrue(TaskFlow.isParked(task(waiting = Waiting("Plumber", "2026-12-01")), all))
        assertTrue(TaskFlow.isParked(task(blockedBy = listOf("a")), all))
    }
    @Test fun isNotParkedOtherwise() {
        val all = listOf(blocker, doneBlocker)
        assertFalse(TaskFlow.isParked(task(dueDate = "2026-12-16"), all))
        assertFalse(TaskFlow.isParked(task(blockedBy = listOf("d")), all))
        assertFalse(TaskFlow.isParked(task(blockedBy = listOf("missing")), all))
    }
}
