package com.lifora.app.domain

import com.lifora.app.core.LiforaJson
import com.lifora.app.model.GoogleCalendar
import com.lifora.app.model.Recurrence
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Events of Google as offers: days, times, repeats, and what is left alone. */
class CalendarInTest {
    private val ref = "2026-12-25"
    private fun read(s: String) = CalendarIn.read(LiforaJson.parseToJsonElement("""{"id":"e1","summary":"X",$s}""").jsonObject, "Asia/Kolkata", ref)
    private fun timed(a: String, b: String, more: String = "") = read(""""start":{"dateTime":"$a"},"end":{"dateTime":"$b"}$more""")

    @Test fun `times are told in the calendar's zone`() {
        val o = timed("2026-12-27T20:00:00Z", "2026-12-27T20:45:00Z")!!
        assertEquals("2026-12-28", o.date); assertEquals("01:30", o.time); assertEquals(45, o.minutes)
        timed("2026-12-28T23:30:00+05:30", "2026-12-29T00:00:00+05:30")!!.let { assertEquals(30, it.minutes); assertTrue("until midnight is one day", !it.odd) }
        assertTrue("over midnight", timed("2026-12-28T23:30:00+05:30", "2026-12-29T02:00:00+05:30")!!.odd)
    }

    @Test fun `a whole day has no time and what is over is left out`() {
        val o = read(""""start":{"date":"2026-12-28"},"end":{"date":"2026-12-29"}""")!!
        assertEquals("2026-12-28", o.date); assertNull(o.time); assertNull(o.minutes)
        assertNull(read(""""start":{"date":"2026-12-20"},"end":{"date":"2026-12-21"}"""))
        assertEquals("still going on", true, read(""""start":{"date":"2026-12-24"},"end":{"date":"2026-12-28"}""")!!.odd)
        assertNull("no start", read(""""status":"confirmed""""))
    }

    @Test fun `a repeat is taken over only when Lifora means the same days`() {
        fun r(rule: String, start: String = "2026-12-28") = CalendarIn.repeat(listOf("RRULE:$rule"), start) // a Monday
        assertEquals(Recurrence(2, "day"), r("FREQ=DAILY;INTERVAL=2")); assertEquals(Recurrence(1, "week"), r("FREQ=WEEKLY;BYDAY=MO"))
        assertEquals(Recurrence(1, "day", weekdays = listOf(1, 3)), r("FREQ=WEEKLY;WKST=SU;BYDAY=MO,WE")); assertEquals(Recurrence(1, "month"), r("FREQ=MONTHLY;BYMONTHDAY=28"))
        for (x in listOf("FREQ=DAILY;COUNT=3", "FREQ=WEEKLY;UNTIL=20270201", "FREQ=WEEKLY;BYDAY=TU", "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE", "FREQ=MONTHLY;BYDAY=1MO", "FREQ=HOURLY")) assertNull(x, r(x))
        assertNull(r("FREQ=MONTHLY", "2026-12-31")); assertNull(CalendarIn.repeat(listOf("RRULE:FREQ=DAILY", "EXDATE:20261229"), "2026-12-28"))
        // what Lifora itself writes comes back as it was
        for (x in listOf(Recurrence(3, "day"), Recurrence(2, "week"), Recurrence(1, "day", weekdays = listOf(1, 5)), Recurrence(1, "month"), Recurrence(1, "year")))
            assertEquals(x, CalendarIn.repeat(listOf(CalendarOut.rule("2026-12-28", x)!!), "2026-12-28"))
    }

    @Test fun `a repeat that began long ago is offered for its next day`() {
        fun weekly(zone: String) = read(""""start":{"dateTime":"2026-11-02T10:00:00+05:30","timeZone":"$zone"},"end":{"dateTime":"2026-11-02T11:00:00+05:30"},"recurrence":["RRULE:FREQ=WEEKLY"]""")!!
        assertEquals("2026-12-28", weekly("Asia/Kolkata").date); assertTrue(!weekly("Asia/Calcutta").odd)
        assertTrue("other days or hours there", weekly("America/New_York").odd)
    }

    @Test fun `an event that was changed is another task and its place goes into the notes`() {
        val a = timed("2026-12-28T10:00:00Z", "2026-12-28T11:00:00Z")!!; val b = timed("2026-12-28T12:00:00Z", "2026-12-28T13:00:00Z")!!
        assertEquals(a.taskId, timed("2026-12-28T10:00:00Z", "2026-12-28T11:00:00Z")!!.taskId); assertTrue(a.taskId != b.taskId)
        assertEquals("Hall 2", timed("2026-12-28T10:00:00Z", "2026-12-28T11:00:00Z", ""","location":"Hall 2"""" + "")!!.notes)
    }

    @Test fun `guests and odd repeats can only stay in Google`() {
        val a = timed("2026-12-28T10:00:00Z", "2026-12-28T11:00:00Z", ""","attendees":[{"email":"a@example.com"}]""")!!
        assertTrue(a.odd); assertTrue(timed("2026-12-28T10:00:00Z", "2026-12-28T11:00:00Z", ""","recurrence":["RRULE:FREQ=DAILY;COUNT=2"]""")!!.odd)
        val st = com.lifora.app.model.State(); assertEquals(st, CalendarIn.take(st, listOf(a), ref))
    }

    @Test fun `notes lose Google's HTML`() =
        assertEquals("Bring <b & milk\nand bread", timed("2026-12-28T10:00:00Z", "2026-12-28T11:00:00Z", ""","description":"<p>Bring &lt;b &amp; milk<br>and <b>bread</b></p>"""" + "")!!.notes)

    @Test fun `nothing is offered while paused`() {
        val o = timed("2026-12-28T10:00:00Z", "2026-12-28T11:00:00Z")!!
        fun st(c: GoogleCalendar) = com.lifora.app.model.State(googleCalendars = listOf(c))
        val c = GoogleCalendar("c", zone = "Asia/Kolkata")
        assertEquals(1, CalendarIn.open(listOf(o), st(c)).size); assertTrue(CalendarIn.open(listOf(o), st(c.keep(false))).isEmpty()); assertTrue(CalendarIn.open(listOf(o), st(c.copy(remove = true))).isEmpty())
    }
}
