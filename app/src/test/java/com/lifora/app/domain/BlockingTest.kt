package com.lifora.app.domain

import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockingTest {
    private fun task(id: String, o: (Task) -> Task = { it }) = o(Task(id = id, title = id.uppercase(), dueDate = "2026-12-14", reminders = emptyList(), createdAt = "2026-12-01"))
    private fun done(t: Task) = t.copy(status = "done")

    @Test fun detectsSelfAndIndirectLoops() {
        val all = listOf(task("a") { it.copy(blockedBy = listOf("b")) }, task("b") { it.copy(blockedBy = listOf("c")) }, task("c"))
        assertTrue(Blocking.wouldCycle(all, "a", "a"))
        assertTrue(Blocking.wouldCycle(all, "c", "a"))
        assertFalse(Blocking.wouldCycle(all, "a", "c"))
    }

    @Test fun addsAndRemovesBlockers() {
        val a = Blocking.addBlocker(task("a"), "b")
        assertEquals(listOf("b"), a.blockedBy)
        assertSame(a, Blocking.addBlocker(a, "b"))
        assertNull(Blocking.addBlocker(task("a"), "a").blockedBy)
        assertNull(Blocking.removeBlocker(a, "b").blockedBy)
    }

    @Test fun findsUnlockedTasks() {
        val before = listOf(task("a") { it.copy(blockedBy = listOf("b", "c")) }, task("b"), task("c"))
        val one = before.map { if (it.id == "b") done(it) else it }
        assertEquals(emptyList<Task>(), Blocking.unlockedBy(before, one))
        val both = one.map { if (it.id == "c") done(it) else it }
        assertEquals(listOf("a"), Blocking.unlockedBy(before, both).map { it.id })
        assertEquals(emptyList<Task>(), Blocking.unlockedBy(both, both))
    }

    @Test fun listsDependentsAndDropsDeletedIds() {
        val all = listOf(task("a") { it.copy(blockedBy = listOf("b")) }, task("b"), task("c") { it.copy(blockedBy = listOf("b")) })
        assertEquals(listOf("a", "c"), Blocking.dependents(all, "b").map { it.id })
        val dropped = Blocking.dropBlocker(all, "b")
        assertNull(dropped[0].blockedBy)
        assertEquals(emptyList<Task>(), Blocking.dependents(dropped, "b"))
        assertEquals(listOf("b"), all[0].blockedBy) // input untouched
    }

    @Test fun toastsOnCompletionAndBuildsTheCardLine() {
        val before = listOf(task("a") { it.copy(blockedBy = listOf("b")) }, task("b"))
        assertEquals("Starts after: B", Blocking.blockerLine(before[0], before))
        val msgs = ArrayList<String>()
        assertTrue(Blocking.notifyDone(before, "b", { m, _ -> msgs.add(m) }))
        assertEquals(listOf("Now you can start: A"), msgs)
        assertFalse(Blocking.notifyDone(before, "a", { m, _ -> msgs.add(m) }))
    }

    @Test fun unlockMessageAndLineMentionExtras() {
        assertEquals("", Blocking.unlockMessage(emptyList()))
        assertEquals("Now you can start: A (+1 more)", Blocking.unlockMessage(listOf(task("a"), task("b"))))
        val t = task("a") { it.copy(blockedBy = listOf("b", "c")) }
        assertEquals("Starts after: B (+1 more)", Blocking.blockerLine(t, listOf(t, task("b"), task("c"))))
        assertEquals("", Blocking.blockerLine(t, listOf(t)))
    }
}
