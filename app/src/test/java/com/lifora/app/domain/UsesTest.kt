package com.lifora.app.domain

import com.lifora.app.model.Habit
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.ui.money.MONEY_VIEWS
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class UsesTest {
    @Test fun whoWasNeverAskedSeesEverything() {
        assertTrue(Use.offered.all { Uses.used(Settings(), it) })
        assertEquals(Place.TILES, Place.used(Settings())); assertEquals(emptyList<Place>(), Place.unused(Settings()))
    }

    @Test fun onlyWhatWasPickedIsUsed() {
        val s = Uses.pick(Settings(), setOf(Use.HABITS, Use.GOALS))
        assertEquals(setOf(Use.HABITS, Use.GOALS), Use.entries.filter { Uses.used(s, it) }.toSet())
        assertEquals(listOf(Place.HABITS, Place.GOALS, Place.PROGRESS), Place.used(s))
        assertEquals(emptyList<String>(), Uses.pick(Settings(), Use.offered.toSet()).unused)
        val on = Uses.set(s, Use.FOCUS, true)
        assertTrue(Uses.used(on, Use.FOCUS)); assertEquals(s.unused!!.size, Uses.set(on, Use.FOCUS, false).unused!!.size)
    }

    @Test fun addingToAPageBringsItBack() {
        val was = State(settings = Uses.pick(Settings(), emptySet()))
        val now = was.copy(habits = listOf(Habit(id = "h", name = "Walk", color = "")))
        assertEquals(listOf(Use.HABITS), Use.entries.filter { Uses.used(Uses.woken(was, now).settings, it) })
        // something else changed, or the person just put the page away
        assertSame(was, Uses.woken(was, was))
        val put = now.copy(settings = Uses.pick(Settings(), emptySet()))
        assertFalse(Uses.used(Uses.woken(now, put).settings, Use.HABITS))
    }

    @Test fun theNamesAreThoseOfThePages() {
        for (p in Place.TILES) p.use?.let { assertEquals(p.label, it.label) }
        for (u in Use.entries.filter { it.inMoney }) assertEquals(u.label, MONEY_VIEWS.toMap()[u.id])
        assertEquals(Use.entries.filter { !it.inMoney && it != Use.MONEY }.toSet(), Place.entries.mapNotNull { it.use }.toSet())
    }

    @Test fun remindersAreAskedForWhenThereIsADate() {
        assertFalse(Uses.dated(State())); assertFalse("the sample does not count", Uses.dated(Sample.sampleState()))
        assertFalse("nor at the second start, when the data was read back", Uses.dated(StateRules.normalize(Sample.sampleState())))
        val t = Task(id = "a", title = "Call", createdAt = "2026-01-01")
        assertFalse(Uses.dated(State(tasks = listOf(t)))); assertTrue(Uses.dated(State(tasks = listOf(t.copy(dueDate = "2026-12-20")))))
    }

    @Test fun `each app offers only its own pages`() {
        assertTrue(Use.offered.none { it.inMoney || it == Use.MONEY }); assertFalse(Uses.used(Settings(), Use.MONEY))
        assertEquals(listOf(Tab.HOME, Tab.CALENDAR, Tab.TASKS), Tab.MAIN)
        // somebody who had put pages of Money away while they were in Lifora
        val s = Settings(unused = listOf(Use.MONEY.id, Use.TRADING.id, Use.HABITS.id))
        assertEquals(listOf(Use.HABITS), Uses.unused(s, inMoney = false)); assertEquals(emptyList<Use>(), Uses.unused(s, inMoney = true))
        inMoney {
            assertEquals(Use.entries.filter { it.inMoney }, Use.offered); assertEquals(listOf(Tab.MONEY), Tab.MAIN)
            val m = Uses.pick(Settings(), setOf(Use.ACCOUNTS))
            assertEquals(listOf(Use.ACCOUNTS), Use.offered.filter { Uses.used(m, it) }); assertTrue(Uses.used(m, Use.MONEY))
            assertEquals(listOf(Use.TRADING, Use.ACCOUNTS).sorted(), Use.offered.filter { Uses.used(Uses.set(m, Use.TRADING, true), it) })
        }
    }

    private fun inMoney(f: () -> Unit) { Edition.money = true; try { f() } finally { Edition.money = false } }
}
