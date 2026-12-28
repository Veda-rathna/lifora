package com.lifora.app

import com.lifora.app.model.Attachment
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.deleteTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Nothing a person entered goes without a question or an Undo, and the menu of a task is the same on every page. */
class FormsKeepTest {
    private fun Shot.press(name: String) {
        val b = Look(this).buttons().last { it.name == name }.box.center
        click(b.x.toInt(), b.y.toInt())
    }
    private fun Shot.asks() = Look(this).find("Close without saving?") != null

    @Test fun aFormWithSomethingInItAsksBeforeItCloses() = Shot().use { s ->
        val n = s.app.state.tasks.size
        s.onUi { s.app.add = AddKind.TASK }; s.settle()
        assertNotNull("says what is missing", Look(s).find("Add what needs doing"))
        s.press("Cancel")
        assertNull("nothing was entered: closes at once", s.app.add)

        s.onUi { s.app.add = AddKind.TASK }; s.settle()
        assertTrue(Look(s).type("Call the bank")); s.settle()
        assertNull(Look(s).find("Add what needs doing"))
        s.press("Cancel")
        assertTrue(s.asks()); s.save("form-asks"); s.press("Keep writing")
        assertFalse(s.asks()); assertEquals(AddKind.TASK, s.app.add)
        assertNotNull("the words are still there", Look(s).words().find { "Call the bank" in it })
        s.press("Cancel"); s.press("Close")
        assertNull(s.app.add); assertEquals(n, s.app.state.tasks.size)
    }

    @Test fun undoPutsBackWhatWasDeletedAndKeepsWhatCameAfter() = Shot().use { s ->
        val before = s.app.state
        val t = before.tasks.first { x -> before.tasks.any { it.blockedBy?.contains(x.id) == true } }
        s.onUi { s.app.deleteTask(t.id) }; s.settle(10)
        assertTrue(s.app.state.tasks.none { it.id == t.id || it.blockedBy?.contains(t.id) == true })
        s.onUi { s.app.update { st -> st.copy(goals = st.goals.drop(1)) } }; s.settle(10)
        s.press("Undo")
        assertEquals(before.tasks.toSet(), s.app.state.tasks.toSet())
        assertEquals(before.goals.drop(1), s.app.state.goals)

        val now = s.app.state
        s.onUi { s.app.delete("Habit deleted", emptyList<Attachment>()) { st -> st.copy(habits = st.habits.drop(1)) } }; s.settle(10)
        s.press("Undo")
        assertEquals("the same order too", now, s.app.state)
    }

    @Test fun theMenuOfATaskIsTheSameOnHomeAndInTasks() = Shot(height = 1600).use { s ->
        val menus = listOf(Tab.HOME, Tab.TASKS).map { tab ->
            s.onUi { s.app.go(tab) }; s.settle()
            val was = Look(s).buttons().map { it.name }.toSet()
            val dots = Look(s).buttons().first { b -> b.name.startsWith("More actions for ") && s.app.state.tasks.any { b.name.endsWith(it.title) && it.inbox != true && it.recurrence == null && it.steps.isNullOrEmpty() && it.waiting == null && (it.amount ?: 0.0) == 0.0 } }
            s.click(dots.box.center.x.toInt(), dots.box.center.y.toInt()); s.save("task-menu-$tab")
            val first = Look(s).buttons().map { it.name }.filter { it !in was }.toSet()
            assertEquals(setOf("Tomorrow", "Pick date", "Edit", "Delete", "More actions"), first)
            s.press("More actions"); s.save("task-menu-all-$tab")
            val all = Look(s).buttons().map { it.name }.filter { it !in was }.toSet()
            s.click(5, 5)
            all
        }
        for (m in menus) assertTrue("$m", m.containsAll(listOf("Tomorrow", "Pick date", "Edit", "Done with details", "Waiting for\u2026", "Archive", "Hide", "Delete")))
        assertEquals(menus[0], menus[1])
    }
}
