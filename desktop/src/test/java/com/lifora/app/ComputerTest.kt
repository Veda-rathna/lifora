package com.lifora.app

import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.notify.DesktopReminders
import com.lifora.app.notify.ReminderLog
import com.lifora.app.platform.OneCopy
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.Prefs
import com.lifora.app.ui.money.more.buildNetWorthPdf
import com.lifora.app.ui.settings.buildMonthReportPdf
import com.lifora.app.ui.shell.KeyGroup
import com.lifora.app.ui.shell.SHORTCUTS
import com.lifora.app.ui.shell.keysOf
import com.lifora.app.ui.shell.singleKeys
import com.lifora.app.ui.tasks.buildTaskListPdf
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The parts only the computer has: settings file, one running copy, reminders, PDFs, shortcuts. */
class ComputerTest {
    private val dir: File = Files.createTempDirectory("lifora").toFile()

    @Test fun settingsAreKept() {
        val f = File(dir, "a/b.json")
        Prefs(f).edit().putString("s", "₹ \"x\"").putBoolean("b", true).putInt("i", 3).putLong("l", 9_999_999_999).putStringSet("set", setOf("1", "2")).commit()
        val p = Prefs(f)
        assertEquals("₹ \"x\"", p.getString("s", null)); assertTrue(p.getBoolean("b", false)); assertEquals(3, p.getInt("i", 0)); assertEquals(9_999_999_999, p.all["l"]); assertEquals(setOf("1", "2"), p.getStringSet("set", null))
        p.edit().remove("s").apply(); assertNull(Prefs(f).getString("s", null)); assertTrue("b" in Prefs(f).all)
        f.writeText("{ broken"); assertEquals(emptyMap<String, Any?>(), Prefs(f).all)
    }

    @Test fun aSecondStartOnlyShowsTheFirst() {
        val shown = CountDownLatch(1)
        val a = OneCopy.claim(dir) { shown.countDown() }
        assertNotNull(a)
        // in another process, as a second start is
        val java = File(System.getProperty("java.home"), "bin/java").path
        val p = ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), "com.lifora.app.SecondStart", dir.path).redirectErrorStream(true).start()
        val said = p.inputStream.bufferedReader().readText()
        assertTrue(said, said.contains("second: null")); assertTrue(shown.await(5, TimeUnit.SECONDS))
        a!!.close(); OneCopy.claim(dir) {}!!.close()
    }

    @Test fun theSetupCanAskItToEnd() {
        val asked = CountDownLatch(1); var a: OneCopy? = null
        a = OneCopy.claim(dir, onQuit = { a!!.close(); asked.countDown() }) {}
        val p = ProcessBuilder(File(System.getProperty("java.home"), "bin/java").path, "-cp", System.getProperty("java.class.path"), "com.lifora.app.QuitStart", dir.path).start()
        assertTrue(asked.await(10, TimeUnit.SECONDS)); assertTrue(p.waitFor(10, TimeUnit.SECONDS))
        // nothing runs any more: it ends at once
        val t = System.currentTimeMillis(); OneCopy.quit(dir); assertTrue(System.currentTimeMillis() - t < 1000)
    }

    @Test fun aReminderShowsOnce() {
        val ctx = PlatformContext(dir)
        // the running app looks for reminders too; it must not take the ones this test waits for
        ReminderLog(ctx).enabled = false
        Shot(ctx = ctx).use { s ->
            val seen = mutableListOf<String>()
            // the whole of today has passed
            val now = System.currentTimeMillis().let { it - it % 60_000 }
            val t = java.time.LocalTime.now().minusMinutes(1).let { "%02d:%02d".format(it.hour, it.minute) }
            s.onUi { s.app.update { st -> st.copy(tasks = st.tasks.take(1).map { it.copy(id = "now", title = "Call the supplier", dueDate = Dates.today(), dueTime = t, recurrence = null, waiting = null) }, subscriptions = emptyList()) } }
            ReminderLog(ctx).let { l -> l.enabled = true }
            repeat(2) { DesktopReminders.showDue(ctx, s.app, now + 60_000) { seen += it.title + " " + it.body; true } }
            assertEquals(seen.toString(), seen.distinct().size, seen.size)
            assertTrue(seen.toString(), seen.count { it.startsWith("Call the supplier Start") } == 1)
            ReminderLog(ctx).enabled = false
            assertEquals(0, DesktopReminders.due(s.app.state, ReminderLog(ctx), now + 60_000).size)
        }
    }

    @Test fun reportsCanBeRead() {
        val st = Sample.sampleState()
        val out = File("build/shots").apply { mkdirs() }
        for ((name, pdf) in listOf("month" to buildMonthReportPdf(st, Dates.today().take(7)), "tasks" to buildTaskListPdf(st), "worth" to buildNetWorthPdf(st))) {
            File(out, "$name.pdf").writeBytes(pdf)
            val text = Loader.loadPDF(pdf).use { PDFTextStripper().getText(it) }
            assertTrue(name, text.length > 100); if (name != "tasks") assertTrue(name, "₹" in text)
        }
    }

    /** The money setting of a Linux desktop: "en_IN.UTF-8". */
    @Test fun readsTheCountryOfALocale() {
        for ((l, c) in listOf("en_IN.UTF-8" to "IN", "de_DE@euro" to "DE", "ta_IN" to "IN", "C.UTF-8" to null, "POSIX" to null, "en" to null)) assertEquals(l, c, com.lifora.app.platform.localeCountry(l))
    }

    @Test fun noTwoShortcutsShareKeys() {
        assertEquals(SHORTCUTS.size, SHORTCUTS.distinctBy { it.keys }.size)
        assertEquals(SHORTCUTS.size, SHORTCUTS.distinctBy { listOf(it.key, it.ctrl, it.alt, it.shift) }.size)
    }

    @Test fun theListOfShortcutsHasEveryKeyByItself() {
        val listed = KeyGroup.entries.flatMap { keysOf(it) }.map { it.first }
        for (k in SHORTCUTS) assertTrue(k.what, k.what in listed)
        assertEquals("nothing twice", listed.size, listed.distinct().size)
        for ((keys, single) in listOf("Ctrl+N" to listOf("Ctrl", "N"), "Ctrl++" to listOf("Ctrl", "+"), "Ctrl+-" to listOf("Ctrl", "-"), "F5" to listOf("F5"), "\u2318+" to listOf("\u2318", "+"), "\u2318[" to listOf("\u2318", "[")))
            assertEquals(keys, single, singleKeys(keys))
    }
}

object QuitStart { @JvmStatic fun main(a: Array<String>) = OneCopy.quit(File(a[0])) }
object SecondStart { @JvmStatic fun main(a: Array<String>) { println("second: " + OneCopy.claim(File(a[0])) {}) } }
