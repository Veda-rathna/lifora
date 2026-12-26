package com.lifora.app

import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.ui.shell.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The habit map goes to earlier years and to the next one. Pictures: build/shots/habit-year-*. */
class HabitYearTest {
    private val sample = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }

    private fun years(w: Int) = Shot(w, 1700, 1f, sample).use { s ->
        val look = Look(s)
        val year = Dates.parse(Dates.today()).first
        fun words() = look.words().map { it.substringAfter(' ') }
        fun press(name: String) { val b = look.buttons().first { it.name == name }; s.click(b.box.center.x.toInt(), b.box.center.y.toInt()) }
        s.onUi { s.app.go(Tab.TRACK, "habits") }; s.quick(16); s.save("habit-year-$w-now")
        assertTrue("${words()}", "$year" in words())
        assertTrue("${words()}", words().any { it.endsWith("done") && " of " in it })
        val at = look.buttons().first { it.name == "Next year" }.box
        press("Next year"); s.save("habit-year-$w-next")
        assertTrue("${words()}", "${year + 1}" in words())
        assertTrue("${words()}", words().any { it.endsWith("planned") })
        // the arrows stay under the finger, and there is no year after the next one
        assertEquals(at, look.buttons().first { it.name == "Next year" }.box)
        press("Next year")
        assertFalse("${words()}", "${year + 2}" in words())
        repeat(3) { press("Previous year") }; s.save("habit-year-$w-before")
        assertTrue("${words()}", "${year - 2}" in words())
        assertTrue("${words()}", "Nothing recorded in ${year - 2}" in words())
    }

    @Test fun wide() = years(1600)
    @Test fun small() = years(700)
}
