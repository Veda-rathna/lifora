package com.lifora.app.domain

import com.lifora.app.model.Completion
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkloadTest {
    private val REF = "2026-12-14" // Monday
    private var seq = 0
    private fun task(o: (Task) -> Task = { it }) = o(Task(id = "t${seq++}", title = "x", createdAt = REF))
    private fun st(f: (State) -> State = { it }) = f(StateRules.emptyState())

    @Test fun countsFreeWorkingMinutesAndSkipsNonWorkingDays() {
        val s = st { it.copy(settings = it.settings.copy(workStart = "09:00", workEnd = "17:00", workDays = listOf(1, 2, 3, 4, 5))) }
        val w = Workload.workload(s, REF, 7)
        assertEquals(listOf(480, 480, 480, 480, 480, 0, 0), w.perDay.map { it.freeMin })
        assertEquals(0, w.plannedMin)
        assertEquals(0, w.overBy)
    }

    @Test fun startsTodayFromNowAndSubtractsTimedBlocks() {
        val s = st { it.copy(settings = it.settings.copy(workStart = "09:00", workEnd = "17:00"),
            tasks = listOf(task { t -> t.copy(dueDate = REF, dueTime = "10:00", durationMin = 60) }, task { t -> t.copy(dueDate = REF, dueTime = "15:00", durationMin = 120) })) }
        val w = Workload.workload(s, REF, 1, 14 * 60)
        assertEquals(60, w.freeMin)
        assertEquals(180, w.plannedMin)
        assertEquals(120, w.overBy)
    }

    @Test fun addsUntimedTasksOverdueOnesTodayDefaultDurationAndSkipsParked() {
        val s = st { it.copy(settings = it.settings.copy(defaultDurationMin = 45), tasks = listOf(
            task { t -> t.copy(dueDate = "2026-12-10", durationMin = 30) }, task { t -> t.copy(dueDate = "2026-12-16") }, task { t -> t.copy(dueDate = "2026-12-30") },
            task { t -> t.copy(dueDate = REF, someday = true) }, task { t -> t.copy(dueDate = REF, status = "done") })) }
        val w = Workload.workload(s, REF, 7)
        assertEquals(75, w.plannedMin)
        assertEquals(30, w.perDay[0].plannedMin)
        assertEquals(45, w.perDay[2].plannedMin)
    }

    @Test fun countsTimedHabitsAndRecurringBlocks() {
        val s = st { it.copy(tasks = listOf(task { t -> t.copy(dueDate = REF, dueTime = "07:00", durationMin = 30, recurrence = Recurrence(1, "day", "schedule")) })) }
        assertEquals(210, Workload.workload(s, REF, 7).plannedMin)
    }

    @Test fun scalesUntimedTasksByThePadFactor() {
        val done = (0 until 5).map { i -> task { t -> t.copy(status = "done", history = listOf(Completion(id = "h$i", dueDate = REF, doneDate = REF, estimateMin = 30, actualMin = 60))) } }
        val s = st { it.copy(settings = it.settings.copy(estimatePad = true), tasks = listOf(task { t -> t.copy(dueDate = REF, durationMin = 60) }) + done) }
        assertEquals(120, Workload.workload(s, REF, 1).plannedMin)
    }

    @Test fun hoursText() {
        assertEquals("1.5 h", Workload.hoursText(90))
        assertEquals("2 h", Workload.hoursText(120))
        assertEquals("18 h", Workload.hoursText(1080))
        assertEquals("0 h", Workload.hoursText(0))
    }
}
