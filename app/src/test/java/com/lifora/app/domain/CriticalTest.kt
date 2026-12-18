package com.lifora.app.domain

import com.lifora.app.model.Goal
import com.lifora.app.model.Push
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CriticalTest {
    private val REF = "2026-12-14"
    private var seq = 0
    private fun task(o: (Task) -> Task = { it }) = o(Task(id = "k${seq++}", title = "T", priority = "low", reminders = listOf(0), createdAt = "2026-01-01"))
    private fun push(n: Int) = List(n) { Push(from = "2026-12-10", to = "2026-12-12", at = "2026-12-10T00:00:00Z", how = "edit") }
    private fun empty() = StateRules.emptyState()

    @Test fun scoresPriority() {
        for ((p, n) in listOf("urgent" to 40, "high" to 25, "medium" to 10, "low" to 0)) assertEquals(n, Critical.scoreTask(task { it.copy(priority = p) }, empty(), REF).score)
    }

    @Test fun scoresDatesDeadlineAboveDueDate() {
        val st = empty()
        fun s(f: (Task) -> Task) = Critical.scoreTask(task(f), st, REF)
        assertTrue(s { it.copy(dueDate = "2026-12-10") }.score > s { it.copy(dueDate = REF) }.score)
        assertTrue(s { it.copy(deadline = REF) }.score > s { it.copy(dueDate = REF) }.score)
        assertEquals("Deadline in 2 days", s { it.copy(deadline = "2026-12-16") }.reasons[0])
        assertEquals(8, s { it.copy(deadline = "2026-12-20") }.score)
        assertEquals(0, s { it.copy(deadline = "2026-12-30") }.score)
        assertEquals(30, s { it.copy(deadline = "2026-12-10") }.score)
    }

    @Test fun dueDateWeighsLess() {
        val st = empty()
        // 30 * 0.7 = 21, 25 * 0.7 = 17.5 -> 18, 18 * 0.7 = 12.6 -> 13, 8 * 0.7 = 5.6 -> 6
        assertEquals(21, Critical.scoreTask(task { it.copy(dueDate = "2026-12-10") }, st, REF).score)
        assertEquals(18, Critical.scoreTask(task { it.copy(dueDate = REF) }, st, REF).score)
        assertEquals(13, Critical.scoreTask(task { it.copy(dueDate = "2026-12-15") }, st, REF).score)
        assertEquals(6, Critical.scoreTask(task { it.copy(dueDate = "2026-12-20") }, st, REF).score)
    }

    @Test fun countsPushesWithACap() {
        val st = empty()
        assertEquals(Critical.Scored(18, listOf("Pushed 3 times")), Critical.scoreTask(task { it.copy(pushes = push(3)) }, st, REF))
        assertEquals(24, Critical.scoreTask(task { it.copy(pushes = push(9)) }, st, REF).score)
    }

    @Test fun countsTasksWaitingOnItOnlyActiveOnes() {
        val a = task { it.copy(id = "a") }
        val st = empty().copy(tasks = listOf(a, task { it.copy(blockedBy = listOf("a")) }, task { it.copy(blockedBy = listOf("a")) }, task { it.copy(blockedBy = listOf("a"), status = "done") }))
        assertEquals(Critical.Scored(20, listOf("2 tasks wait on this")), Critical.scoreTask(a, st, REF))
    }

    @Test fun addsANearGoalDate() {
        fun st(date: String) = empty().copy(goals = listOf(Goal(id = "g", name = "G", color = "#000", targetDate = date, createdAt = REF)))
        assertEquals(10, Critical.scoreTask(task { it.copy(goalId = "g") }, st("2027-01-05"), REF).score)
        assertEquals(0, Critical.scoreTask(task { it.copy(goalId = "g") }, st("2027-03-01"), REF).score)
    }

    @Test fun scoresParkedAndInactiveTasksZero() {
        val st: State = empty()
        assertEquals(0, Critical.scoreTask(task { it.copy(priority = "urgent", someday = true) }, st, REF).score)
        assertEquals(0, Critical.scoreTask(task { it.copy(priority = "urgent", inbox = true) }, st, REF).score)
        assertEquals(0, Critical.scoreTask(task { it.copy(priority = "urgent", status = "done") }, st, REF).score)
    }

    @Test fun criticalTasksReturnsTheTopNWithScore30OrMoreSorted() {
        val st = empty().copy(tasks = listOf(
            task { it.copy(id = "a", priority = "urgent", dueDate = REF) }, task { it.copy(id = "b", priority = "urgent") }, task { it.copy(id = "c", priority = "high") },
            task { it.copy(id = "d", priority = "urgent", deadline = "2026-12-01") }, task { it.copy(id = "e", priority = "urgent", dueDate = "2026-12-15") }))
        assertEquals(listOf("d", "a", "e"), Critical.criticalTasks(st, REF).map { it.task.id })
        assertEquals(listOf("d", "a", "e", "b"), Critical.criticalTasks(st, REF, 10).map { it.task.id })
    }
    @Test fun autoPlanOrderUsesTheScoreBeforePriority() {
        val st = empty().copy(tasks = listOf(
            task { it.copy(id = "hi", title = "A", priority = "high") },
            task { it.copy(id = "ov", title = "B", priority = "medium", deadline = "2026-12-10", pushes = push(3)) },
        ))
        val r = AutoSchedule.autoSchedule(st, AutoSchedule.AutoOptions(from = REF, days = 1, workStart = "09:00", workEnd = "12:00", gapMin = 0, nowMin = 0))
        assertEquals(listOf("ov", "hi"), r.placed.map { it.taskId })
    }
}
