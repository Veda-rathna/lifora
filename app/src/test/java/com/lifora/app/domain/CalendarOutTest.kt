package com.lifora.app.domain

import com.lifora.app.model.*
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarOutTest {
    private val ref = "2026-12-25"
    private val all = GoogleCalendar("c", days = true, bills = true, zone = "Asia/Kolkata")
    private fun task(f: Task.() -> Task = { this }) = Task(id = "t", title = "Gym", dueDate = "2026-12-28", dueTime = "19:00", durationMin = 90).f()
    private fun one(t: Task) = CalendarOut.events(State(tasks = listOf(t)), all, ref).singleOrNull()
    private fun JsonObject.at(k: String) = this[k]!!.jsonObject.mapValues { (it.value as JsonPrimitive).content }

    @Test fun times() {
        val e = one(task())!!
        assertEquals(mapOf("dateTime" to "2026-12-28T19:00:00", "timeZone" to "Asia/Kolkata"), e.body.at("start"))
        assertEquals("2026-12-28T20:30:00", e.body.at("end")["dateTime"])
        assertEquals("ends with its day", "2026-12-29T00:00:00", one(task { copy(dueTime = "23:30") })!!.body.at("end")["dateTime"])
        val day = one(task { copy(dueTime = null, dueDate = "2026-12-31") })!!
        assertEquals("2026-12-31", day.body.at("start")["date"]); assertEquals("2027-01-01", day.body.at("end")["date"]); assertEquals("transparent", day.body["transparency"]!!.jsonPrimitive.content)
        assertEquals("false", e.body["reminders"]!!.jsonObject["useDefault"]!!.jsonPrimitive.content)
    }

    @Test fun googleRemindsOfWhatHasATime() {
        fun rings(t: Task, cal: GoogleCalendar = all, lead: Int? = null) = CalendarOut.events(State(tasks = listOf(t), settings = Settings(leadMin = lead)), cal, ref).single()
            .body["reminders"]!!.jsonObject["overrides"]?.jsonArray?.map { it.jsonObject["method"]!!.jsonPrimitive.content + " " + it.jsonObject["minutes"]!!.jsonPrimitive.content }
        assertEquals(listOf("popup 15"), rings(task())); assertEquals(listOf("popup 40"), rings(task(), lead = 40)); assertEquals(listOf("popup 0"), rings(task(), lead = 0))
        assertEquals("not the evening before", listOf("popup 5"), rings(task { copy(dueTime = "00:05") }))
        assertNull(rings(task { copy(dueTime = null) })); assertNull(rings(task(), all.copy(remind = false)))
        assertNotEquals("the change reaches Google", one(task())!!.version, CalendarOut.events(State(tasks = listOf(task())), all.copy(remind = false), ref).single().version)
    }

    @Test fun whatStaysOut() {
        for (t in listOf(task { copy(status = "done") }, task { copy(dueDate = null) }, task { copy(sample = true) }, task { copy(source = "google") }, task { copy(someday = true) },
            task { copy(dueDate = "2026-10-01") }, task { copy(dueDate = "soon") }, task { copy(planId = "p") })) assertNull(CalendarOut.events(State(tasks = listOf(t), plans = listOf(Plan(id = "p", name = "P", paused = true, startDate = "2026-01-01", createdAt = ""))), all, ref).singleOrNull())
        assertTrue(CalendarOut.events(State(tasks = listOf(task { copy(dueTime = null) })), all.copy(days = false), ref).isEmpty())
    }

    @Test fun sameThingSameIdAndChangesShow() {
        val a = one(task())!!; val b = one(task { copy(title = "Yoga") })!!
        assertEquals(a.id, b.id); assertNotEquals(a.version, b.version); assertEquals(a.version, one(task { copy(priority = "high", tags = listOf("x")) })!!.version)
        assertTrue(Regex("[a-v0-9]{5,1024}").matches(a.id))
    }

    /** Google repeats on the very days Lifora does: the rule, read as the standard says, against Lifora's own steps. */
    @Test fun repeats() {
        fun rule(start: String, r: Recurrence) = CalendarOut.rule(start, r)
        assertEquals("RRULE:FREQ=DAILY;INTERVAL=3", rule("2026-12-28", Recurrence(3, "day")))
        assertEquals("RRULE:FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", rule("2026-12-28", Recurrence(1, "day", weekdays = listOf(1, 2, 3, 4, 5))))
        assertEquals("RRULE:FREQ=WEEKLY;INTERVAL=2", rule("2026-12-28", Recurrence(2, "week")))
        assertEquals("RRULE:FREQ=MONTHLY", rule("2026-12-05", Recurrence(1, "month")))
        assertEquals("RRULE:FREQ=MONTHLY;BYMONTHDAY=28,29,30,31;BYSETPOS=-1", rule("2027-02-28", Recurrence(1, "month", anchorDay = 31)))
        assertEquals("RRULE:FREQ=MONTHLY;INTERVAL=3;BYMONTHDAY=5", rule("2026-12-07", Recurrence(3, "month", anchorDay = 5)))
        assertEquals("RRULE:FREQ=YEARLY", rule("2026-12-05", Recurrence(1, "year")))
        assertEquals("RRULE:FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=28,29;BYSETPOS=-1", rule("2028-02-29", Recurrence(1, "year")))
        assertEquals("RRULE:FREQ=MONTHLY;UNTIL=20270605", CalendarOut.rule("2026-12-05", Recurrence(1, "month"), "2027-06-05"))
        assertNull(rule("2026-12-05", Recurrence(0, "day")))
        // after it is done: the next one is only known once it is
        assertFalse("recurrence" in one(task { copy(recurrence = Recurrence(1, "week", anchor = "completion")) })!!.body)
        assertEquals("RRULE:FREQ=WEEKLY", one(task { copy(recurrence = Recurrence(1, "week")) })!!.body["recurrence"]!!.jsonArray.single().jsonPrimitive.content)
    }

    @Test fun billsOnlyWhenAsked() {
        val st = State(
            subscriptions = listOf(
                Subscription(id = "s", name = "Music", amount = 119.0, nextRenewal = "2027-01-05"), Subscription(id = "x", name = "Old", amount = 1.0, nextRenewal = "2027-01-05", status = "cancelled"),
                Subscription(id = "r", name = "Rent", amount = 9000.0, nextRenewal = "2027-01-01", kind = "expense", ends = "2027-06-01"), Subscription(id = "m", name = "Milk", amount = 30.0, cycleUnit = "day", nextRenewal = ref, kind = "expense")),
            renewals = listOf(Renewal(id = "p", title = "Passport", expires = "2027-04-25")),
            assets = listOf(Asset(id = "a", name = "Fridge", warrantyUntil = "2027-03-01")),
        )
        assertTrue(CalendarOut.events(st, all.copy(bills = false), ref).isEmpty())
        val e = CalendarOut.events(st, all, ref)
        assertEquals(listOf("Rent due", "Music renews", "Fridge warranty ends", "Passport expires"), e.map { it.title })
        assertFalse("no amounts", e.any { "9000" in it.body.toString() || "119" in it.body["summary"].toString() })
        assertTrue(CalendarOut.events(st.copy(tasks = listOf(task { copy(sample = true) })), all, ref).isEmpty())
    }
}
