package com.lifora.app

import com.lifora.app.platform.IS_MAC
import com.lifora.app.platform.IS_WINDOWS
import com.lifora.app.platform.Pin
import com.lifora.app.platform.TouchId
import com.lifora.app.platform.WindowsHello
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.UiPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The PIN of the computer app, its lock page, and that the system's own ways can be reached at all. */
class LockTest {
    private val prefs = UiPrefs(null)
    @After fun off() = AppLock.clear(prefs)

    @Test fun onlyTheRightPinOpens() {
        Pin.set(prefs, "4711")
        assertFalse("1174" in prefs.get("lock.pin")!! || "4711" == prefs.get("lock.pin"))
        assertFalse(Pin.check(prefs, "1174")); assertTrue(Pin.check(prefs, "4711"))
    }

    @Test fun wrongTriesHaveToWaitLongerAndLonger() {
        Pin.set(prefs, "4711")
        var now = 1_000_000_000L
        repeat(5) { assertEquals(0, Pin.wait(prefs, now)); Pin.check(prefs, "0000", now) }
        assertEquals(30, Pin.wait(prefs, now))
        assertFalse("not even the right one", Pin.check(prefs, "4711", now))
        now += 30_000
        assertEquals(0, Pin.wait(prefs, now)); Pin.check(prefs, "0000", now)
        assertEquals(60, Pin.wait(prefs, now))
        assertEquals("a clock set back does not make it longer", 60, Pin.wait(prefs, now - 999_999_999))
        assertTrue(Pin.check(prefs, "4711", now + 60_000)); assertEquals(0, Pin.wait(prefs, now + 60_001))
    }

    @Test fun theLockPageCoversTheAppAndThePinOpensIt() = Shot().use { s ->
        val p = UiPrefs(s.ctx); Pin.set(p, "4711")
        s.onUi { AppLock.set(p, true); AppLock.lock() }; s.settle()
        assertNotNull(Look(s).find("Lifora is locked"))
        assertNull("keys and menus do nothing", s.handle.open)
        s.save("lock")
        s.onUi { AppLock.open() }; s.settle()
        assertNull(Look(s).find("Lifora is locked")); assertNotNull(s.handle.open)
    }

    @Test fun aPinIsSetInSettingsAndThenAskedFor() = Shot().use { s ->
        val look = Look(s)
        fun press(text: String) { val r = look.find(text)!!; s.click(r.center.x.toInt(), r.center.y.toInt()) }
        fun type(pin: String) { assertTrue("a field has the keyboard", look.type(pin)); s.settle() }
        s.onUi { s.app.go(com.lifora.app.ui.shell.Tab.SETTINGS, "lock") }; s.settle()
        press("Set a PIN")
        s.save("lock-pin-new")
        type("4711")
        assertNotNull(look.find("Save PIN"))
        press("Cancel")
        Pin.set(UiPrefs(s.ctx), "4711")
        s.onUi { s.app.go(com.lifora.app.ui.shell.Tab.HOME) }; s.settle()
        s.onUi { s.app.go(com.lifora.app.ui.shell.Tab.SETTINGS, "lock") }; s.settle()
        press("Show them")
        s.save("lock-pin-ask")
        type("1111"); press("Continue"); s.settle(90); Thread.sleep(1500); s.settle()
        assertNotNull(look.find("That is not the PIN."))
        assertFalse(AppLock.hiddenOpen)
        type("4711"); press("Continue"); s.settle(90); Thread.sleep(1500); s.settle()
        assertTrue(AppLock.hiddenOpen)
    }

    /** The build machines have no camera and no finger, but the question whether there is one must get an answer. */
    @Test fun windowsAnswersWhetherHelloIsThere() { assumeTrue(IS_WINDOWS); assertTrue(WindowsHello.state() in 0..4) }
    @Test fun macAnswersWhetherTouchIdIsThere() { assumeTrue(IS_MAC); TouchId.name() }
}
