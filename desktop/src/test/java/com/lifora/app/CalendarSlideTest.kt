package com.lifora.app

import com.lifora.app.domain.Dates
import com.lifora.app.platform.IS_MAC
import com.lifora.app.platform.SideGesture
import com.lifora.app.platform.SideGesture.Move
import com.lifora.app.ui.calendar.CalPrefs
import com.lifora.app.ui.shell.Tab
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The calendar moves to the side with Alt+wheel and with two fingers on a touchpad, and Today brings it back in one movement. */
class CalendarSlideTest {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 24) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private fun calendar(view: String, test: (Shot) -> Unit) = Shot(1240, 820).use { s ->
        s.onUi { CalPrefs(s.ctx).setView(view); s.app.go(Tab.CALENDAR) }; s.settle(); s.move(800, 500)
        test(s)
    }
    private fun Shot.shows(text: String) = "0 $text" in Look(this).words()
    private fun Shot.press(name: String) = Look(this).buttons().first { it.name == name }.box.center.let { click(it.x.toInt(), it.y.toInt(), frames = 0) }
    private fun Shot.day(d: String) = shows("Add an event on ${Dates.nice(d)}")

    /** Two fingers going [x] and [y] hundreds of points: a Mac says it in tens. */
    private fun Shot.fingers(x: Float, y: Float = 0f) = (if (IS_MAC) 10f else 1f).let { sideways(800, 500, x * it, y * it) }

    @Test fun altAndTheWheelGoAWeekOn() = calendar("week") { s ->
        assertTrue(s.day("2026-12-24")); assertFalse("no Today button on this week", s.shows("Today"))
        s.sideways(800, 500, 0f, 1f, alt = true, frames = 9); s.save("slide-1-week-on-its-way")
        assertTrue("both weeks can be seen on the way", s.day("2026-12-24") && s.day("2026-12-31"))
        s.settle(60); s.save("slide-2-next-week")
        assertTrue(s.day("2026-12-31")); assertFalse(s.day("2026-12-24")); assertTrue(s.shows("Today"))
        s.sideways(800, 500, 0f, -1f, alt = true, frames = 80)
        assertTrue("back again", s.day("2026-12-24")); assertFalse(s.shows("Today"))
    }

    @Test fun threeNotchesAreThreeWeeks() = calendar("week") { s ->
        repeat(3) { s.sideways(800, 500, 0f, 1f, alt = true, frames = 3) }; s.settle(90)
        assertTrue(s.day("2027-01-14"))
    }

    @Test fun twoFingersMoveThePageAndItSettles() = calendar("week") { s ->
        repeat(10) { s.fingers(.13f, .02f) }; s.save("slide-3-touchpad")
        s.settle(12); assertTrue("nothing snaps while the fingers rest a moment", s.day("2026-12-24") && s.day("2026-12-31"))
        Thread.sleep(200); s.settle(80)
        assertTrue(s.day("2026-12-31")); assertFalse(s.day("2026-12-24"))
        // a small push comes back
        repeat(3) { s.fingers(.11f) }; Thread.sleep(200); s.settle(80)
        assertTrue(s.day("2026-12-31")); assertFalse(s.day("2027-01-07"))
    }

    @Test fun todayTravelsFromFarAway() = calendar("day") { s ->
        repeat(12) { s.sideways(800, 500, 0f, 1f, alt = true, frames = 25) }; s.settle(60)
        assertTrue(s.day("2027-01-05")); s.save("slide-4-far")
        s.press("Today"); s.settle(8); s.save("slide-5-travels")
        assertTrue("today comes in beside the old day", s.day("2026-12-24") && s.day("2027-01-05"))
        s.settle(90); s.save("slide-6-today")
        assertTrue(s.day("2026-12-24")); assertFalse(s.day("2027-01-05")); assertFalse(s.shows("Today"))
    }

    @Test fun listScrolledDownOffersToday() = calendar("agenda") { s ->
        assertFalse(s.shows("Today"))
        // past all of today; one notch moves a page less on a Mac
        repeat(12) { s.wheel(800, 500, if (IS_MAC) 12f else 4.5f) }; s.settle(40); s.save("slide-7-list-down")
        assertTrue(s.shows("Today"))
        s.press("Today"); s.settle(10); s.save("slide-8-list-moving"); s.settle(90); s.save("slide-9-list-today")
        assertFalse(s.shows("Today"))
    }

    @Test fun everyViewMoves() { for (v in listOf("3day", "month", "year", "agenda")) calendar(v) { s ->
        s.sideways(800, 500, 0f, 1f, alt = true, frames = 9); s.save("slide-$v-moving"); s.settle(70); s.save("slide-$v")
        assertTrue(v, s.shows("Today")); s.press("Today"); s.settle(100); assertFalse(v, s.shows("Today"))
    } }

    @Test fun gesturesKeepToOneDirection() {
        val g = SideGesture()
        assertEquals("up and down is the page's", null, g.next(1000, 0f, 1f, false))
        assertEquals("Alt turns the wheel to the side", Move.Notch(1), g.next(2000, 0f, 1f, true))
        assertEquals("Shift does it by the system", Move.Notch(-1), g.next(3000, -1f, 0f, false))
        assertEquals(Move.Pan(.3f), g.next(4000, .3f, .1f, false))
        assertEquals("a slanted swipe stays sideways", Move.Hold, g.next(4016, 0f, .4f, false))
        assertEquals("a whole number in a swipe is no notch", Move.Pan(1f), g.next(4032, 1f, 0f, false))
        assertEquals(null, g.next(5000, .1f, .5f, false))
        assertEquals("nor does scrolling move the days", Move.Hold, g.next(5016, .4f, 0f, false))
    }
}
