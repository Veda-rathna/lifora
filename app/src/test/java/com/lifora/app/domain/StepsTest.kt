package com.lifora.app.domain

import com.lifora.app.model.Recurrence
import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

// The two "quick add steps" tests of steps.test.ts exercise quick.ts parseEntry and are ported with that file.
class StepsTest {
    private fun task(o: (Task) -> Task = { it }) = o(Task(id = "t", title = "T", dueDate = "2026-12-14", createdAt = "2026-12-01"))
    private fun three() = listOf("a", "b", "c").fold(task()) { t, n -> Steps.addStep(t, n) }

    @Test fun addsStepsAndIgnoresBlanks() {
        val t = three()
        assertEquals(listOf("a", "b", "c"), t.steps!!.map { it.title })
        assertSame(t, Steps.addStep(t, "  "))
    }

    @Test fun togglesAndCountsProgress() {
        val t = three()
        val n = Steps.toggleStep(t, t.steps!![1].id)
        assertEquals(Steps.Progress(1, 3), Steps.stepProgress(n))
        assertEquals(Steps.Progress(0, 3), Steps.stepProgress(Steps.toggleStep(n, t.steps!![1].id)))
        assertEquals(Steps.Progress(0, 0), Steps.stepProgress(task()))
    }

    @Test fun movesStepsAndStopsAtTheEnds() {
        val t = three()
        val (a, _, c) = t.steps!!
        assertEquals(listOf("b", "a", "c"), Steps.moveStep(t, a.id, 1).steps!!.map { it.title })
        assertEquals(listOf("a", "c", "b"), Steps.moveStep(t, c.id, -1).steps!!.map { it.title })
        assertSame(t, Steps.moveStep(t, a.id, -1))
        assertSame(t, Steps.moveStep(t, c.id, 1))
    }

    @Test fun completesTheTaskWhenAllStepsAreTickedAndDoneWithStepsIsOn() {
        var t = three().copy(doneWithSteps = true)
        for (s in t.steps!!) t = Steps.toggleStep(t, s.id, "2026-12-14")
        assertEquals("done", t.status)
        assertEquals(1, t.history.size)
    }

    @Test fun doesNotAutoCompleteWithoutTheFlag() {
        var t = three()
        for (s in t.steps!!) t = Steps.toggleStep(t, s.id)
        assertEquals("active", t.status)
    }

    @Test fun unticksStepsWhenARepeatingTaskIsCompleted() {
        var t = three().copy(doneWithSteps = true, recurrence = Recurrence(1, "week", "schedule"))
        for (s in t.steps!!) t = Steps.toggleStep(t, s.id, "2026-12-14")
        assertEquals("active", t.status)
        assertEquals("2026-12-21", t.dueDate)
        assertEquals(Steps.Progress(0, 3), Steps.stepProgress(t))
    }
}
