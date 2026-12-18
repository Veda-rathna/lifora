package com.lifora.app.domain

import com.lifora.app.model.Push
import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PushesTest {
    private fun task(id: String = "t", title: String = "T", o: (Task) -> Task = { it }) = o(Task(id = id, title = title, createdAt = "2026-12-01"))
    private fun push(at: String) = Push(from = "2026-12-10", to = "2026-12-11", at = at, how = "edit")

    // The web's first two tests (moveTask / snoozeTask) exercise taskflow.ts and are ported with it.

    @Test fun pushesInCountsByDay() {
        val ts = listOf(task { it.copy(pushes = listOf(push("2026-12-01T10:00:00Z"), push("2026-12-05T10:00:00Z"))) }, task("b") { it.copy(pushes = listOf(push("2026-12-05T01:00:00Z"))) })
        assertEquals(2, Pushes.pushesIn(ts, "2026-12-05", "2026-12-05"))
        assertEquals(3, Pushes.pushesIn(ts, "2026-12-01", "2026-12-31"))
        assertEquals(0, Pushes.pushesIn(ts, "2027-01-01", "2027-01-31"))
    }

    @Test fun mostPushedRanksAndSkipsUnpushed() {
        val a = task("a", "A") { it.copy(pushes = listOf(push("2026-12-01"))) }
        val b = task("b", "B") { it.copy(pushes = listOf(push("2026-12-01"), push("2026-12-02"))) }
        val c = task("c", "C")
        assertEquals(listOf("b" to 2, "a" to 1), Pushes.mostPushed(listOf(a, b, c), 5).map { it.task.id to it.count })
        assertEquals(1, Pushes.mostPushed(listOf(a, b), 1).size)
    }

    @Test fun mostPushedBreaksTiesByTitle() {
        val x = task("x", "banana") { it.copy(pushes = listOf(push("2026-12-01"))) }
        val y = task("y", "Apple") { it.copy(pushes = listOf(push("2026-12-01"))) }
        assertEquals(listOf("y", "x"), Pushes.mostPushed(listOf(x, y), 5).map { it.task.id })
    }

    @Test fun shouldOfferNeeds3PushesNewestTodayOncePerDay() {
        val now = Instant.parse("2026-12-16T12:00:00Z")
        val two = task { it.copy(pushes = listOf(push("2026-12-14T10:00:00Z"), push("2026-12-16T10:00:00Z"))) }
        assertFalse(Pushes.shouldOffer(two, now))
        val three = task { it.copy(pushes = listOf(push("2026-12-12T10:00:00Z"), push("2026-12-14T10:00:00Z"), push("2026-12-16T10:00:00Z"))) }
        assertTrue(Pushes.shouldOffer(three, now))
        val four = three.copy(pushes = three.pushes!! + push("2026-12-16T11:00:00Z"))
        assertFalse(Pushes.shouldOffer(four, now))
        assertFalse(Pushes.shouldOffer(three, Instant.parse("2026-12-17T12:00:00Z")))
        assertFalse(Pushes.shouldOffer(three.copy(status = "done"), now))
        assertTrue(Pushes.shouldOffer(three, "2026-12-16"))
    }

    @Test fun describePushAndWithDragPush() {
        assertEquals("Moved from 2026-12-12 to 2026-12-15, snooze", Pushes.describePush(Push(from = "2026-12-12", to = "2026-12-15", at = "x", how = "snooze")) { it })
        assertEquals("Moved to 2026-12-15, moved to tomorrow", Pushes.describePush(Push(to = "2026-12-15", at = "x", how = "tomorrow")) { it })
        assertEquals("Moved to 2026-12-15, edit", Pushes.describePush(Push(to = "2026-12-15", at = "x")) { it })
        val before = task { it.copy(dueDate = "2026-12-10") }
        assertEquals(1, Pushes.withDragPush(before, before.copy(dueDate = "2026-12-12")).pushes!!.size)
        assertEquals("drag", Pushes.withDragPush(before, before.copy(dueDate = "2026-12-12"), "AT").pushes!![0].how)
        assertNull(Pushes.withDragPush(before, before.copy(dueDate = "2026-12-09")).pushes)
    }
}
