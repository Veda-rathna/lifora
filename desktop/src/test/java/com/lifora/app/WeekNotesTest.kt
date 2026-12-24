package com.lifora.app

import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.ui.shell.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Notes of a week: written, saved, changed, cancelled and cleared on the Week review page. */
class WeekNotesTest {
    private val monday = CalendarRules.weekStart(Dates.today())

    @Test fun notesAreSavedOnlyWithSave() = Shot(1240, 2400, .5f).use { s ->
        val look = Look(s)
        fun saved(week: String = monday) = s.app.state.reviews.find { it.id == week }?.notes
        fun button(name: String) = look.buttons().last { it.name == name }
        fun press(name: String) { val c = button(name).box.center; s.click(c.x.toInt(), c.y.toInt(), frames = 20) }
        fun write(text: String) { s.onUi { s.app.noteDrafts[monday] = text }; s.quick(3) }

        s.onUi { s.app.go(Tab.TRACK, "review") }; s.quick()
        assertFalse(button("Save").enabled)
        write(" Slab done. ")
        s.save("notes-new")
        assertNull("not saved before Save", saved())

        press("Previous week")
        s.save("notes-saved")
        assertTrue(look.words().any { it.contains("Columns poured on time") })
        press("Next week")
        press("Save")
        assertEquals("Slab done.", saved())

        press("Edit")
        assertFalse(button("Save").enabled)
        write("Something else")
        s.save("notes-edit")
        press("Cancel")
        assertEquals("Slab done.", saved())
        assertTrue(look.words().any { it.endsWith("Slab done.") })

        press("Edit"); write(""); press("Save")
        assertNull(saved())
        press("Undo")
        assertEquals("Slab done.", saved())
    }
}
