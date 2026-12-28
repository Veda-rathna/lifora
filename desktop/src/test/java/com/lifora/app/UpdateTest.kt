package com.lifora.app

import com.lifora.app.data.NewVersion
import com.lifora.app.data.ReleaseFile
import com.lifora.app.platform.Updater
import com.lifora.app.platform.WindowFrame
import com.lifora.app.ui.settings.SPage
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.Updates
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** A newer Lifora is there, without asking GitHub. */
internal fun waitingUpdate(file: Boolean = true) {
    Updater.shown = true; Updates.asks = false; Updates.step = Updates.Step.READY; Updates.asking = false; Updates.forms = 0
    Updates.found = NewVersion("9.9.9", "https://example.com", if (file) ReleaseFile("Lifora-9.9.9-Windows.exe", "https://example.com/x", 107_251_306, "0".repeat(64)) else null)
}
internal fun noUpdate() { Updater.shown = null; Updates.asks = true; Updates.found = null; Updates.step = Updates.Step.READY; Updates.asking = false }

/** The "Update" button beside the window's own buttons. What it does with a real installer is tried by .github/desktop/update-*. */
class UpdateTest {
    @Before fun there() = waitingUpdate()
    @After fun gone() = noUpdate()
    private fun Shot.button() = Look(this).buttons().first { "9.9.9" in it.name }

    @Test fun standsBesideMinimise() {
        for (kind in listOf(WindowFrame.Kind.WINDOWS, WindowFrame.Kind.LINUX, WindowFrame.Kind.MAC)) Shot(frame = WindowFrame(kind), scale = 2f).use { s ->
            s.onUi { s.app.go(Tab.MONEY) }; s.settle(); s.save("update-${kind.name.lowercase()}")
            val b = s.button().box
            assertTrue("$kind in the strip of the window: $b", b.top >= 0 && b.bottom <= s.frame.height.value)
            when (kind) {
                WindowFrame.Kind.WINDOWS -> { assertTrue("$b", b.right in 1240f - 3 * 46 - 12..1240f - 3 * 46); assertEquals("Windows gives it the mouse", 1240 - 3 * 46 - b.left, s.frame.extra / 2f, 1f) }
                WindowFrame.Kind.LINUX -> assertTrue("$b", b.right in 1240f - 120..1240f - 95)
                else -> assertTrue("after the three round buttons: $b", b.left in 72f..90f)
            }
        }
    }

    @Test fun nothingWithoutOne() = Shot().use { s ->
        s.onUi { Updates.found = null }; s.settle()
        assertFalse(Look(s).buttons().any { "9.9.9" in it.name }); assertEquals(0, s.frame.extra)
    }

    @Test fun saysHowFarItIs() = Shot(scale = 2f).use { s ->
        s.onUi { Updates.step = Updates.Step.LOADING; Updates.percent = 42 }; s.settle(); s.save("update-loading")
        assertEquals("Downloading Lifora 9.9.9, 42 %", s.button().name)
        s.onUi { Updates.step = Updates.Step.WAITING }; s.settle()
        val b = s.button().box.center; s.click(b.x.toInt(), b.y.toInt(), frames = 12); s.save("update-waiting")
        assertTrue("says what it waits for", Look(s).words().any { "as soon as you save" in it })
    }

    @Test fun explainsWhenItCannot() {
        waitingUpdate(file = false)
        Shot().use { s ->
            val b = s.button().box.center; s.click(b.x.toInt(), b.y.toInt()); s.save("update-by-hand")
            assertTrue(Look(s).buttons().any { it.name == "Open the page" })
            s.click(Look(s).buttons().first { it.name == "Not now" }.box.center.let { it.x.toInt() }, Look(s).buttons().first { it.name == "Not now" }.box.center.y.toInt())
            assertFalse(Updates.asking)
        }
    }

    @Test fun aTestVersionSaysSoFirst() {
        Updates.found = Updates.found!!.let { NewVersion(it.version, it.page, it.file, test = true) }
        Shot(scale = 2f).use { s ->
            assertTrue("a test version" in s.button().name)
            val b = s.button().box.center; s.click(b.x.toInt(), b.y.toInt()); s.settle(); s.save("update-test-version")
            assertTrue(Look(s).words().any { "Make a backup first" in it })
            Look(s).buttons().first { it.name == "Not now" }.box.center.let { s.click(it.x.toInt(), it.y.toInt()) }
            assertFalse(Updates.asking); assertEquals("nothing was started", Updates.Step.READY, Updates.step)
        }
    }

    @Test fun aFormHoldsItBack() = Shot().use { s ->
        assertEquals(0, Updates.forms)
        s.onUi { s.app.add = AddKind.TASK }; s.settle(); assertTrue(Updates.forms > 0)
        s.onUi { s.app.add = null }; s.settle(); assertEquals(0, Updates.forms)
    }

    @Test fun settings() = Shot(scale = 2f).use { s ->
        s.onUi { s.app.go(Tab.SETTINGS, SPage.ABOUT.key) }; s.settle(); s.save("update-settings")
        assertTrue(Look(s).words().any { "Version 9.9.9 is ready" in it })
        assertTrue(Look(s).words().any { "Look for updates by itself" in it })
        assertFalse(Updates.tests(s.app.prefs))
        Look(s).buttons().first { it.name.startsWith("Test versions") }.box.center.let { s.click(it.x.toInt(), it.y.toInt()) }; s.settle(); s.save("update-settings-test")
        assertTrue(Updates.tests(s.app.prefs)); s.onUi { Updates.setTests(s.app.prefs, false) }
    }
}
