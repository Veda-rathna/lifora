package com.lifora.app.domain

import com.lifora.app.model.Completion
import com.lifora.app.model.FocusSession
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EstimatesTest {
    private var seq = 0
    private fun comp(e: Int, a: Int, doneDate: String = "2026-12-10") = Completion(id = "c${seq++}", dueDate = doneDate, doneDate = doneDate, estimateMin = e, actualMin = a)
    private fun task(o: (Task) -> Task = { it }) = o(Task(id = "t", title = "T", dueDate = "2026-12-20", createdAt = "2026-12-01"))
    private fun st(vararg t: Task) = StateRules.emptyState().copy(tasks = t.toList())

    @Test fun sumsFocusSinceTheLastCompletion() {
        fun f(day: String, m: Int) = FocusSession(id = day, taskId = "t", title = "T", start = day + "T10:00:00.000Z", minutes = m, completed = true)
        val s = st(task { it.copy(history = listOf(comp(30, 30, "2026-12-05"))) }).copy(focusSessions = listOf(f("2026-12-04", 25), f("2026-12-06", 25), f("2026-12-07", 10)))
        assertEquals(35, Estimates.focusMinutesFor(s, "t"))
        assertEquals(60, Estimates.focusMinutesFor(s, "t", "2026-12-01"))
        assertEquals(0, Estimates.focusMinutesFor(s, "none"))
    }

    @Test fun computesRatioAndByAreaIgnoringIncompletePairsAndOutOfRange() {
        val s = st(task { it.copy(areaId = "home", history = listOf(comp(30, 45), comp(20, 30), comp(10, 0).copy(actualMin = null), comp(10, 99, "2026-11-01"))) })
        val r = Estimates.estimateStats(s, "2026-12-01", "2026-12-31")
        assertEquals(2, r.count); assertEquals(50, r.estimateMin); assertEquals(75, r.actualMin); assertEquals(1.5, r.ratio, 0.0)
        assertEquals(listOf(Estimates.AreaRatio("home", 1.5, 2)), r.byArea)
    }

    @Test fun padsOnlyWithEnoughSamplesTheSettingOnClamped() {
        fun withPad(s: State, on: Boolean) = s.copy(settings = s.settings.copy(estimatePad = on))
        var s = withPad(st(task { it.copy(history = (1..4).map { comp(10, 30) }) }), true)
        assertEquals(1.0, Estimates.padFactor(s), 0.0)
        s = s.copy(tasks = listOf(s.tasks[0].copy(history = s.tasks[0].history + comp(10, 30))))
        assertEquals(2.0, Estimates.padFactor(s), 0.0)
        assertEquals(1.0, Estimates.padFactor(withPad(s, false)), 0.0)
        s = withPad(st(task { it.copy(history = (1..5).map { comp(10, 5) }) }), true)
        assertEquals(1.0, Estimates.padFactor(s), 0.0)
    }

    @Test fun ratioLineNeedsFiveSamples() {
        assertNull(Estimates.ratioLine(st(task { it.copy(history = (1..4).map { comp(10, 20) }) })))
        assertEquals("You take about 2x your estimate, from 5 tasks", Estimates.ratioLine(st(task { it.copy(history = (1..5).map { comp(10, 20) }) })))
        assertEquals("You take about 1.5x your estimate, from 5 tasks", Estimates.ratioLine(st(task { it.copy(history = (1..5).map { comp(10, 15) }) })))
    }
    // The fourth web test (auto-plan stretches durations) belongs to autoschedule.ts and is ported with it.
}
