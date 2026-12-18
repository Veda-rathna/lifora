package com.lifora.app.domain

import com.lifora.app.model.Completion
import com.lifora.app.model.FocusSession
import com.lifora.app.model.Goal
import com.lifora.app.model.Habit
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AreaViewTest {
    private var seq = 0
    private fun task(o: (Task) -> Task) = o(Task(id = "t${seq++}", title = "T", reminders = listOf(0), createdAt = "2026-01-01"))
    private val ref = "2026-12-16"
    private fun comp(id: String, done: String, skipped: Boolean? = null) = Completion(id = id, dueDate = "", doneDate = done, skipped = skipped)

    @Test fun filtersByAreaAndSortsOpenTasksByDueDate() {
        val st = State(
            tasks = listOf(task { it.copy(title = "b", areaId = "home", dueDate = "2026-12-20") }, task { it.copy(title = "a", areaId = "home", dueDate = "2026-12-18") },
                task { it.copy(title = "x", areaId = "career") }, task { it.copy(title = "d", areaId = "home", status = "done") }, task { it.copy(title = "n", areaId = "home") }),
            habits = listOf(Habit(id = "h", name = "Run", color = "#000", areaId = "home"), Habit(id = "h2", name = "Old", color = "#000", areaId = "home", archived = true)),
            goals = listOf(Goal(id = "g", name = "G", color = "#000", areaId = "home"), Goal(id = "g2", name = "Done", color = "#000", areaId = "home", done = true)),
        )
        val s = AreaView.areaSummary(st, "home", ref)
        assertEquals(listOf("a", "b", "n"), s.openTasks.map { it.title })
        assertEquals(listOf("Run"), s.habits.map { it.name })
        assertEquals(listOf("G"), s.goals.map { it.name })
    }

    @Test fun findsLastDoneIgnoresSkippedCounts30DaysAndFocus() {
        val st = State(
            tasks = listOf(task { it.copy(title = "Fix tap", areaId = "home", history = listOf(comp("1", "2026-12-10"), comp("2", "2026-12-15", skipped = true), comp("3", "2026-10-01"))) }),
            habits = listOf(Habit(id = "h", name = "Run", color = "#000", areaId = "home", log = mapOf("2026-12-12" to 1, "2026-12-13" to 0))),
            focusSessions = listOf(
                FocusSession(id = "f", title = "x", areaId = "home", start = "2026-12-14T09:00:00", minutes = 90, completed = true),
                FocusSession(id = "g", title = "y", areaId = "home", start = "2026-09-14T09:00:00", minutes = 50, completed = true),
                FocusSession(id = "o", title = "z", areaId = "career", start = "2026-12-14T09:00:00", minutes = 20, completed = true)),
        )
        val s = AreaView.areaSummary(st, "home", ref)
        assertEquals(AreaView.LastDone("Run", "2026-12-12"), s.lastDone)
        assertEquals(2, s.doneLast30)
        assertEquals(90, s.focusMinLast30)
    }

    @Test fun isEmptyForAnUnusedArea() {
        val s = AreaView.areaSummary(State(), "x", ref)
        assertNull(s.lastDone); assertEquals(0, s.doneLast30); assertEquals(emptyList<Task>(), s.openTasks)
    }
}
