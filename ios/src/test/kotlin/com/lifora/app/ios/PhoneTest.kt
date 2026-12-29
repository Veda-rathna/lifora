package com.lifora.app.ios

import com.lifora.app.data.PhoneGoogle
import com.lifora.app.data.Session
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.domain.Xlsx
import com.lifora.app.notify.Reminders
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.Prefs
import com.lifora.app.ui.settings.buildMonthReportPdf
import com.lifora.app.ui.tasks.buildTaskListPdf
import com.lifora.app.widget.PhoneWidgets
import com.lifora.app.widget.Snapshot
import kotlinx.serialization.json.Json
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import java.io.File
import java.text.Collator
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The parts only an iPhone has. */
class PhoneTest {
    private val dir = File(NSTemporaryDirectory(), NSUUID().UUIDString).apply { mkdirs() }
    private val st = Sample.sampleState()

    @Test fun reportsBecomePdf() {
        for (b in listOf(buildTaskListPdf(st), buildMonthReportPdf(st, Dates.today().take(7)))) { assertEquals("%PDF", b.decodeToString(0, 4)); assertTrue(b.size > 2000, "${b.size}") }
    }

    @Test fun settingsAreKept() {
        val f = File(dir, "a/b.json")
        Prefs(f).edit().putString("s", "1").putBoolean("b", true).putInt("i", 3).putLong("l", 5_000_000_000).putStringSet("set", setOf("x", "y")).commit()
        val p = Prefs(f)
        assertEquals("1", p.getString("s", null)); assertTrue(p.getBoolean("b", false)); assertEquals(3, p.getInt("i", 0)); assertEquals(5_000_000_000, p.all["l"]); assertEquals(setOf("x", "y"), p.getStringSet("set", null))
        p.edit().remove("s").apply()
        assertFalse(Prefs(f).contains("s"))
    }

    @Test fun files() {
        val a = File(dir, "one.txt"); val b = File(dir, "two.txt")
        a.writeText("héllo"); b.writeText("old")
        assertTrue(a.renameTo(b)); assertFalse(a.exists()); assertEquals("héllo", b.readText()); assertEquals(6, b.length())
        assertTrue(dir.listFiles()!!.any { it.name == "two.txt" }); assertTrue(b.delete()); assertFalse(b.delete())
        File(dir, "empty").writeBytes(ByteArray(0)); assertContentEquals(ByteArray(0), File(dir, "empty").readBytes())
    }

    /** Every pattern the pages write a time with. The always-on timer once ended Lifora here, because only the iPhone did not know "EEEE". */
    @Test fun timesByPattern() {
        val t = LocalDateTime.of(2026, 12, 5, 14, 7, 9)
        fun by(p: String) = java.time.format.DateTimeFormatter.ofPattern(p, Locale.getDefault()).format(t)
        assertEquals("Saturday, 5 December", by("EEEE, d MMMM")); assertEquals("Sat 5 Dec", by("EEE d MMM"))
        assertEquals("14:07", by("HH:mm")); assertEquals("2:07 PM", by("h:mm a")); assertEquals("2026-12-05T14:07:09.000Z", by("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"))
    }

    /** The example of RFC 7636. */
    @Test fun signInSecret() = assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", PhoneGoogle.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))

    @Test fun timeZones() {
        val z = ZoneId.of("Asia/Kolkata")
        assertEquals(LocalDateTime.of(2026, 12, 23, 5, 30), LocalDateTime.ofInstant(Instant.parse("2026-12-23T00:00:00Z"), z))
        assertEquals(LocalDate.of(2028, 2, 29), LocalDate.of(2028, 1, 31).plusMonths(1))
    }

    @Test fun order() = assertEquals(listOf("apple", "Banana", "cherry", "Éclair"), listOf("cherry", "Éclair", "Banana", "apple").sortedWith { a, b -> Collator.getInstance(Locale.ENGLISH).compare(a, b) })

    /** What Swift reads: seven days, each with its own words. */
    @Test fun widgetFile() {
        val s = Json.decodeFromString(Snapshot.serializer(), PhoneWidgets.text(st))
        assertEquals(List(7) { Dates.addDays(Dates.today(), it) }, s.days.map { it.date })
        assertTrue(s.days[0].habits.rows.all { it.kind == "habit" && it.week?.size == 7 }); assertTrue(s.days[0].month.weeks.size in 4..6)
        assertEquals(0, Json.decodeFromString(Snapshot.serializer(), PhoneWidgets.text(null)).days.size)
    }

    @Test fun remindersForTwoWeeks() {
        val now = System.currentTimeMillis()
        val l = Reminders.compute(st, now, emptySet(), days = 14)
        assertTrue(l.isNotEmpty()); assertTrue(l.all { it.atMs > now && it.atMs < now + 15 * 86_400_000L }); assertEquals(l.map { it.atMs }.sorted(), l.map { it.atMs })
        assertEquals(l.size, l.map { it.key }.toSet().size)
    }

    /** Data without Google is there again after a restart. */
    @Test fun startsAndKeepsData() {
        val s = Session(PlatformContext(dir))
        assertIs<Session.Auth.SignedOut>(s.auth.value)
        s.startOnPhone()
        assertIs<Session.Auth.SignedIn>(s.auth.value)
        assertIs<Session.Auth.SignedIn>(Session(PlatformContext(dir)).auth.value)
    }

    @Test fun damagedExcelFileIsRefused() { assertNull(runCatching { Xlsx.readSheet(ByteArray(100) { 7 }) }.getOrNull()) }
}
