package com.lifora.app

import com.lifora.app.ui.shell.Tab
import java.awt.event.KeyEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dragging over the empty hours with the mouse: pictures of each step. */
class CalendarDragTest {
    /** The hours of last week are empty on every day; those of this week are not, and what is where depends on the day the test runs. */
    private fun Shot.lastWeek() { onUi { app.go(Tab.CALENDAR) }; settle(); click(282, 100); settle() }
    @Test fun week() = Shot(1240, 820).use { s ->
        s.lastWeek(); s.save("drag-0-before")
        s.drag(1100, 420, 560, hold = true); s.save("drag-1-dragging")
    }
    @Test fun pickedAndLonger() = Shot(1240, 820).use { s ->
        s.lastWeek()
        s.drag(1100, 420, 560); s.save("drag-2-picked")
        s.drag(1100, 560, 640); s.save("drag-3-longer")
        s.key(KeyEvent.VK_ENTER); s.settle(); s.save("drag-4-form")
    }
    @Test fun escapeLeaves() = Shot(1240, 820).use { s ->
        s.lastWeek()
        s.drag(1100, 420, 560); assertTrue("Esc has something to leave", s.onUi { s.back.back() }); s.settle(); s.save("drag-5-escaped")
        assertFalse("and leaves it once", s.onUi { s.back.back() })
    }
    @Test fun allDayOpensInPlace() = Shot(1240, 820).use { s ->
        s.onUi { s.app.go(Tab.CALENDAR) }; s.settle()
        s.click(890, 221); s.save("drag-6-all-day")
    }
}
