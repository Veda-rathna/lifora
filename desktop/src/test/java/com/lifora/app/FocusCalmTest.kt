package com.lifora.app

import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.Shade
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The timer alone in the window of a computer: a real movement of the mouse or a key takes it away. When it comes by itself is tested on the phone (app/). */
class FocusCalmTest {
    private fun there(s: Shot) = Look(s).words().any { "The time is" in it }
    private fun open(s: Shot) { s.onUi { s.app.open(Place.FOCUS); s.app.focus.start(s.app.state.tasks.first { it.title.startsWith("Site visit") }.id) }; s.settle() }

    @Test fun mouseAndKeys() = Shot().use { s ->
        open(s)
        val b = Look(s).buttons().first { it.name == "Show only the timer" }.box.center
        s.click(b.x.toInt(), b.y.toInt()); assertTrue(there(s)); s.settle(90)
        assertFalse("what lies under it is not read", Look(s).buttons().any { it.name == "Pause" })
        s.save("focus-calm")
        s.move(b.x.toInt() + 2, b.y.toInt()); assertTrue("only a shake", s.onUi { s.app.calm.shown })
        s.move(b.x.toInt() + 60, b.y.toInt() + 30); s.settle(); assertFalse("moved", there(s))
        s.onUi { s.app.calm.show() }; s.settle(); assertTrue(there(s))
        s.key(java.awt.event.KeyEvent.VK_SPACE); s.settle()
        assertFalse("a key", there(s)); assertTrue("the key did nothing else", s.onUi { s.app.focus.timer.running })
        s.key(java.awt.event.KeyEvent.VK_SPACE); s.settle(); assertFalse("now it pauses", s.onUi { s.app.focus.timer.running })
        s.onUi { s.app.calm.show() }; s.settle(); assertFalse("paused", there(s))
    }

    @Test fun lightLookAndSmallWindow() = Shot(720, 520).use { s ->
        s.onUi { Appearance.set(s.app.prefs, Shade.LIGHT) }
        open(s); s.onUi { s.app.calm.show() }; s.settle(90); s.save("focus-calm-small"); assertTrue(there(s))
        s.onUi { Appearance.set(s.app.prefs, Shade.DARK) }
    }
}
