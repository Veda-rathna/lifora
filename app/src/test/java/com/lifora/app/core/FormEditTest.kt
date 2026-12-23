package com.lifora.app.core

import com.lifora.app.model.Habit
import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Test

/** Saving a form over an item that changed while the form was open. */
class FormEditTest {
    private val opened = Habit(id = "h", name = "Water", color = "#fff", target = 8, log = mapOf("2026-12-21" to 8, "2026-12-22" to 2), createdAt = "2026-12-01")

    @Test fun `a check-in made meanwhile stays`() {
        val live = opened.copy(log = opened.log + ("2026-12-22" to 5))
        val out = StateMerge.edit(opened, opened.copy(name = "Drink water", days = listOf(1, 2)), live, Habit.serializer())
        assertEquals("Drink water", out.name); assertEquals(listOf(1, 2), out.days); assertEquals(5, out.log["2026-12-22"]); assertEquals(8, out.log["2026-12-21"])
    }

    @Test fun `what the form changed wins, and what it emptied stays empty`() {
        val task = Task(id = "t", title = "A", notes = "old", dueDate = "2026-12-22")
        val live = task.copy(notes = "other phone", dueDate = "2026-12-29")
        val out = StateMerge.edit(task, task.copy(title = "B", notes = null), live, Task.serializer())
        assertEquals("B", out.title); assertEquals(null, out.notes); assertEquals("2026-12-29", out.dueDate)
    }

    @Test fun `a new item is saved as typed`() = assertEquals(opened, StateMerge.edit(null, opened, null, Habit.serializer()))
}
