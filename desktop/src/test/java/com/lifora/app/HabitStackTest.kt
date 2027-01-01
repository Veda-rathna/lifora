package com.lifora.app

import com.lifora.app.domain.Dates
import com.lifora.app.domain.Habits
import com.lifora.app.domain.Sample
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.checkHabit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A habit is tied to a cue and to another habit in its form, stands behind it, and is named when the first one is ticked. Pictures: build/shots/habit-stack-*. */
class HabitStackTest {
    private val sample = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true), habits = it.habits.map { h -> h.copy(days = null, log = emptyMap()) }) }

    @Test fun tieItTickItAndUntieIt() = Shot(1200, 1100, 1f, sample).use { s ->
        val look = Look(s)
        fun press(start: String) {
            val b = look.buttons().lastOrNull { it.name.startsWith(start) } ?: throw AssertionError("no \"$start\" in ${look.buttons().map { it.name }}")
            s.click(b.box.center.x.toInt(), b.box.center.y.toInt())
        }
        val (first, last) = s.app.state.habits.let { l -> l.first { it.name == "Meditate" } to l.first { it.name == "No sugar" } }
        fun now() = s.app.state.habits.first { it.id == last.id }
        fun open() { press(last.name); s.settle() }
        s.onUi { s.app.go(Tab.TRACK, "habits") }; s.settle()

        open(); press("Comes after: Nothing"); s.save("habit-stack-choice"); press(first.name); s.save("habit-stack-form"); press("Save")
        assertEquals(first.id, now().after)
        assertTrue("${look.words()}", look.words().any { "After ${first.name}" in it }); s.save("habit-stack-list")
        assertEquals(listOf(first.name, last.name), Habits.stacked(s.app.seen.habits).map { it.name }.let { l -> l.subList(l.indexOf(first.name), l.indexOf(first.name) + 2) })

        s.onUi { s.app.checkHabit(first.id) }; s.settle()
        assertNotNull("${look.words()}", look.find("${first.name} done. Next: ${last.name}")); s.save("habit-stack-next")
        s.onUi { s.app.checkHabit(first.id); s.app.checkHabit(first.id, Dates.addDays(Dates.today(), -1)) }; s.settle()
        assertNull("another day has no next", look.find("Next: ${last.name}"))

        open(); press("Comes after: Meditate"); press("Something I already do"); s.settle(); s.save("habit-stack-cue")
        assertNotNull(look.find("Your cue"))
        press("Save")
        assertNull("nothing typed is no cue", now().cue); assertNull(now().after)
    }
}
