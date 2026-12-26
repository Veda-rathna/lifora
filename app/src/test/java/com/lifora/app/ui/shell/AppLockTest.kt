package com.lifora.app.ui.shell

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** When the lock closes. */
class AppLockTest {
    private val prefs = UiPrefs(null)
    private val min = 60_000L
    private val t = 1_000_000_000L
    @Before fun fresh() { AppLock.clear(prefs) }
    @After fun off() { AppLock.clear(prefs) }
    private fun on(after: Int) { AppLock.set(prefs, true); AppLock.setAfter(prefs, after) }

    @Test fun `without the lock nothing ever closes`() { AppLock.left(t); AppLock.back(t + 999 * min); assertFalse(AppLock.locked) }

    @Test fun `it is locked at every start`() { on(15); AppLock.load(prefs); assertTrue(AppLock.locked); assertEquals(15, AppLock.after) }

    @Test fun `at once means before the app is out of sight`() { on(0); AppLock.left(t); assertTrue(AppLock.locked) }

    @Test fun `it waits as long as was chosen`() {
        on(5)
        AppLock.left(t); AppLock.back(t + 5 * min - 1); assertFalse(AppLock.locked)
        AppLock.left(t); AppLock.back(t + 5 * min); assertTrue(AppLock.locked)
    }

    @Test fun `a clock that was set back does not keep it open`() { on(5); AppLock.left(t); AppLock.back(t - min); assertTrue(AppLock.locked) }

    @Test fun `picking a file does not lock but a long trip does`() {
        on(0)
        AppLock.errand(); AppLock.left(t); AppLock.back(t + min); assertFalse(AppLock.locked)
        // only that one time
        AppLock.left(t); assertTrue(AppLock.locked)
        AppLock.open(); AppLock.errand(); AppLock.left(t); AppLock.back(t + 6 * min); assertTrue(AppLock.locked)
    }

    @Test fun `the hidden things close when the app is left`() { AppLock.hiddenAt = HiddenAt.TASKS; AppLock.left(t); assertFalse(AppLock.hiddenOpen); assertFalse(AppLock.locked) }

    @Test fun `a computer locks when nobody uses it and not while somebody does`() {
        on(5)
        AppLock.used(t); AppLock.look(t + 4 * min); assertFalse(AppLock.locked)
        AppLock.used(t + 4 * min); AppLock.look(t + 8 * min); assertFalse(AppLock.locked)
        AppLock.look(t + 9 * min); assertTrue(AppLock.locked)
        // the mouse does not open it
        AppLock.used(t + 9 * min); assertTrue(AppLock.locked)
    }

    @Test fun `it asks by itself once for each time it closes`() {
        on(0); val n = AppLock.asks
        AppLock.left(t); assertEquals(n + 1, AppLock.asks); AppLock.back(t); assertEquals(n + 1, AppLock.asks)
    }
}
