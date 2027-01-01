package com.lifora.app.data

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.core.LiforaJson
import com.lifora.app.core.toJson
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.notify.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.LocalDate

/** Google Calendar with whole phones: turning it on, keeping in step, accidents, and taking everything back. */
@RunWith(RobolectricTestRunner::class)
class CalendarSyncTest {
    private val drive = FakeDrive()
    private val cal = FakeCalendar()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    @Volatile private var allowed = true
    private val google = object : GoogleAccess {
        override suspend fun begin(email: String?, calendar: Boolean) = GoogleAccess.Step.Token("t")
        override fun finish(answer: Intent?) = "t"
        override suspend fun token(email: String) = "t"
        override suspend fun calendarToken(email: String) = if (allowed) "t" else throw ApiError.signIn()
        override suspend fun forget(token: String) {}
    }

    init { Dates.clock = { LocalDate.of(2026, 12, 25) } }
    @After fun stop() { drive.server.shutdown(); cal.server.shutdown(); Dates.clock = { LocalDate.now() } }

    /** Another device: the same Google account, its own files. */
    private fun device(name: String): Session {
        val c = object : android.content.ContextWrapper(ctx) {
            private fun dir(n: String) = File(ctx.filesDir, "$name/$n").apply { mkdirs() }
            override fun getFilesDir() = dir("files")
            override fun getNoBackupFilesDir() = dir("own")
            override fun getSharedPreferences(n: String, mode: Int) = ctx.getSharedPreferences("$name.$n", mode)
            override fun getApplicationContext(): Context = this
        }
        return Session(c, google, OldAccount(c, "http://127.0.0.1:9/"), { t, e -> cal.api(t, e) }) { t, e -> drive.drive(t, e) }.also { s -> s.rings.clock = { ms("2026-12-25", "09:00") }; main { s.connect("t") } }
    }

    private val Session.store get() = (auth.value as Session.Auth.SignedIn).store
    private fun Session.edit(f: (State) -> State) { store.update(f); main { sync() } }
    private fun Session.add(vararg t: String) = edit { s -> s.copy(tasks = s.tasks + t.map(::task)) }
    private fun Session.now() = calendar!!.status.value
    private fun task(title: String) = Task(id = "id-$title", title = title, dueDate = "2026-12-28", dueTime = "10:00")
    private fun Session.on(days: Boolean = true, bills: Boolean = false) = main { calendar!!.turnOn(days, bills, "Asia/Kolkata") }

    private fun <T> main(f: suspend () -> T): T {
        var r: Result<T>? = null
        CoroutineScope(Dispatchers.Main).launch { r = runCatching { f() } }
        val end = System.currentTimeMillis() + 20_000
        while (r == null && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(); Thread.sleep(2) }
        return r!!.getOrThrow()
    }
    private fun fails(f: suspend () -> Unit): Int = try { main(f); -1 } catch (e: ApiError) { e.status }

    @Test fun `nothing goes to Google before it is turned on`() {
        val s = device("a"); s.add("One", "Two")
        assertTrue(cal.calls.isEmpty()); assertTrue(cal.calendars.isEmpty())
    }

    @Test fun `it follows Lifora, in a calendar of its own`() {
        val s = device("a"); s.add("One", "Two"); s.on()
        assertEquals("Lifora", cal.calendars.values.single().name); assertEquals(listOf("One", "Two"), cal.titles())
        assertEquals(2, s.now().events); assertEquals(CalendarSync.Step.IDLE, s.now().step)
        // only the Lifora calendar was ever named
        assertTrue(cal.calls.all { it == "POST calendars" || "@group.calendar.google.com" in it })
        s.add("Three"); assertEquals(listOf("One", "Three", "Two"), cal.titles())
        s.edit { st -> st.copy(tasks = st.tasks.map { if (it.title == "One") it.copy(title = "First") else it }.filter { it.title != "Two" }) }
        assertEquals(listOf("First", "Three"), cal.titles())
        val before = cal.writes(); main { s.sync() }; main { s.sync() }; assertEquals("nothing changed, nothing written", before, cal.writes())
        // done leaves, undone comes back under the same id
        s.edit { st -> st.copy(tasks = st.tasks.map { it.copy(status = "done") }) }; assertEquals(emptyList<String>(), cal.titles())
        s.edit { st -> st.copy(tasks = st.tasks.map { it.copy(status = "active") }) }; assertEquals(listOf("First", "Three"), cal.titles())
    }

    @Test fun `a hidden task leaves Google too`() {
        val s = device("a"); s.add("Gift", "Milk"); s.on()
        s.edit { st -> st.copy(tasks = st.tasks.map { if (it.title == "Gift") it.copy(hidden = true) else it }) }
        assertEquals(listOf("Milk"), cal.titles())
    }

    @Test fun `one button removes everything, on every device, and Lifora keeps its tasks`() {
        val a = device("a"); a.add(*Array(15) { "Task $it" }); a.on()
        val b = device("b"); main { b.sync() }; assertEquals(15, cal.titles().size)
        val r = main { a.calendar!!.remove() }
        assertEquals(CalendarSync.Removed(15, 0), r); assertTrue(cal.calendars.isEmpty())
        assertEquals(15, a.store.state.value.tasks.size); assertTrue(a.store.state.value.googleCalendars.isEmpty())
        // neither device puts anything back
        main { b.sync() }; b.add("Later"); main { a.sync() }; a.add("Even later")
        assertTrue(cal.calendars.isEmpty())
        // and it can be turned on again
        a.on(); assertEquals(17, cal.titles().size)
    }

    @Test fun `removing waits for the connection and then finishes by itself`() {
        val s = device("a"); s.add("One"); s.on()
        cal.offline = true
        assertEquals(0, fails { s.calendar!!.remove() }); assertEquals(1, cal.titles().size)
        assertEquals(true, s.store.state.value.googleCalendars.single().remove)
        s.add("Two"); cal.offline = false
        main { s.sync() }; assertTrue(cal.calendars.isEmpty()); assertTrue(s.store.state.value.googleCalendars.isEmpty())
    }

    @Test fun `what the person put into the calendar themselves is not deleted`() {
        val s = device("a"); s.add("One"); s.on()
        cal.calendars.values.single().events["own"] = LiforaJson.parseToJsonElement("""{"id":"own","summary":"Mine","status":"confirmed"}""").jsonObject
        s.add("Two"); assertEquals(listOf("Mine", "One", "Two"), cal.titles())
        assertEquals(CalendarSync.Removed(2, 1), main { s.calendar!!.remove() }); assertEquals(listOf("Mine"), cal.titles())
    }

    private fun foreign(id: String, title: String, more: String = "") { cal.calendars.values.single().events[id] = LiforaJson.parseToJsonElement(
        """{"id":"$id","summary":"$title","status":"confirmed","start":{"dateTime":"2026-12-28T11:30:00Z"},"end":{"dateTime":"2026-12-28T12:30:00Z"}$more}""").jsonObject }
    private fun Session.look() = main { calendar!!.retry() }
    private fun Session.open() = com.lifora.app.domain.CalendarIn.open(calendar!!.offers.value, store.state.value)

    @Test fun `an event somebody else added is only offered, and as a task Lifora's own takes its place`() {
        val s = device("a"); s.add("One"); s.on()
        foreign("duet1", "Call Ravi"); s.look()
        assertEquals(listOf("Call Ravi"), s.open().map { it.title }); assertEquals(1, s.store.state.value.tasks.size)
        assertEquals("nothing touched in Google", listOf("Call Ravi", "One"), cal.titles()); assertEquals(1, s.now().events)
        val o = s.open()
        s.edit { com.lifora.app.domain.CalendarIn.take(it, o) }
        assertEquals("once, not twice", listOf("Call Ravi", "One"), cal.titles()); assertFalse("duet1" in cal.calendars.values.single().events)
        s.store.state.value.tasks.last().let { assertEquals("2026-12-28", it.dueDate); assertEquals("17:00", it.dueTime); assertEquals(60, it.durationMin) }
        assertTrue(s.open().isEmpty())
        // another device that took the same one makes the same task
        assertEquals(s.store.state.value, com.lifora.app.domain.CalendarIn.take(s.store.state.value, o))
    }

    @Test fun `the other event stays until Lifora's own is there`() {
        val s = device("a"); s.on(); foreign("duet1", "Call Ravi"); s.look()
        cal.badTitle = "Call Ravi"
        val o = s.open(); s.edit { com.lifora.app.domain.CalendarIn.take(it, o) }
        assertEquals(setOf("duet1"), cal.calendars.values.single().events.keys.toSet())
    }

    @Test fun `a declined event stays in Google and is not offered again, on any device`() {
        val s = device("a"); s.on(); foreign("duet1", "Call Ravi"); s.look()
        s.calendar!!.leave("duet1"); main { s.sync() }
        assertTrue(s.open().isEmpty()); assertEquals(listOf("Call Ravi"), cal.titles())
        val b = device("b"); main { b.sync() }; b.look(); assertTrue(b.open().isEmpty())
        s.calendar!!.leave("duet1", false); assertEquals(1, s.open().size)
    }

    @Test fun `an event changed after it was taken stays, and is offered as it is now`() {
        val s = device("a"); s.on(); foreign("duet1", "Call Ravi"); s.look()
        val o = s.open(); foreign("duet1", "Call Ravi at the new number")
        s.edit { com.lifora.app.domain.CalendarIn.take(it, o) }
        assertEquals(listOf("Call Ravi", "Call Ravi at the new number"), cal.titles()); assertEquals(1, s.open().size)
    }

    @Test fun `a task that is not saved in Drive yet does not take the event's place`() {
        val s = device("a"); s.add("One"); s.on(); foreign("duet1", "Call Ravi"); s.look()
        // added while a run is busy
        val o = s.open(); var once = true
        cal.before = { if (once && it.startsWith("GET")) { once = false; s.store.update { st -> com.lifora.app.domain.CalendarIn.take(st, o) } } }
        s.look(); cal.before = null
        assertTrue("duet1" in cal.calendars.values.single().events)
        main { s.sync() }; assertEquals(listOf("Call Ravi", "One"), cal.titles()); assertFalse("duet1" in cal.calendars.values.single().events)
    }

    @Test fun `a repeat with a moved day can only stay in Google`() {
        val s = device("a"); s.on()
        foreign("duet1", "Yoga", ""","recurrence":["RRULE:FREQ=WEEKLY"]""")
        cal.calendars.values.single().events.let { it["duet1"] = LiforaJson.parseToJsonElement(it["duet1"].toString().replace("11:30:00Z\"", "11:30:00Z\",\"timeZone\":\"Asia/Kolkata\"")).jsonObject }
        s.look(); assertFalse(s.open().single().odd)
        cal.calendars.values.single().events["duet1_x"] = LiforaJson.parseToJsonElement("""{"id":"duet1_x","status":"cancelled","recurringEventId":"duet1"}""").jsonObject
        s.look(); assertTrue(s.open().single().odd)
    }

    @Test fun `two devices decline and take at the same time, and nothing is lost`() = bothTake(editedFirst = true)
    @Test fun `the same when the untouched copy is saved first`() = bothTake(editedFirst = false)
    private fun bothTake(editedFirst: Boolean) {
        val a = device("a"); a.on(); foreign("x", "X"); foreign("y", "Y"); foreign("z", "Z"); a.look()
        val b = device("b"); main { b.sync() }; b.look()
        val z = a.open().filter { it.title == "Z" }; assertEquals(z, b.open().filter { it.title == "Z" })
        a.calendar!!.leave("x"); a.store.update { st -> com.lifora.app.domain.CalendarIn.take(st, z).let { n -> n.copy(tasks = n.tasks.map { it.copy(title = "Z, done", status = "done") }) } }
        b.calendar!!.leave("y"); b.store.update { com.lifora.app.domain.CalendarIn.take(it, z) }
        for (d in if (editedFirst) listOf(a, b, a) else listOf(b, a, b)) main { d.sync() }
        for (d in listOf(a, b)) { assertEquals(setOf("x", "y"), d.store.state.value.googleCalendars.single().left!!.keys); assertEquals("Z, done" to "done", d.store.state.value.tasks.single().let { it.title to it.status }) }
    }

    @Test fun `an event changed while Lifora works is not deleted`() {
        val s = device("a"); s.on(); foreign("duet1", "Call Ravi", ""","etag":"1""""); s.look()
        val o = s.open()
        cal.before = { if (it.startsWith("POST")) foreign("duet1", "Call Ravi later", ""","etag":"2"""") }
        s.edit { com.lifora.app.domain.CalendarIn.take(it, o) }; cal.before = null
        assertEquals(listOf("Call Ravi", "Call Ravi later"), cal.titles()); s.look(); assertEquals("Call Ravi later", s.open().single().title)
    }

    @Test fun `many new events at once wait for a yes`() {
        val s = device("a"); s.add("One"); s.on()
        s.add(*Array(CalendarSync.BULK + 1) { "Import $it" })
        assertEquals(listOf("One"), cal.titles()); assertEquals(CalendarSync.BULK + 1, s.now().waiting)
        // changes and deletions go on meanwhile
        s.edit { st -> st.copy(tasks = st.tasks.map { if (it.title == "One") it.copy(title = "Uno") else it }) }; assertEquals(listOf("Uno"), cal.titles())
        main { s.calendar!!.retry() }; assertEquals("trying again is not a yes", 1, cal.titles().size)
        main { s.calendar!!.allow() }; assertEquals(CalendarSync.BULK + 2, cal.titles().size); assertEquals(0, s.now().waiting)
    }

    @Test fun `a broken connection neither doubles nor forgets, and does not ask again`() {
        val s = device("a"); s.add(*Array(40) { "T$it" })
        cal.breakAfter = 12
        assertEquals(0, fails { s.calendar!!.turnOn(true, false, "UTC") }); assertTrue(cal.titles().size in 1..39)
        cal.breakAfter = Int.MAX_VALUE; main { s.sync() }
        assertEquals(40, cal.titles().size); assertEquals(1, cal.calendars.size)
    }

    @Test fun `pausing leaves everything as it is`() {
        val s = device("a"); s.add("One"); s.on(); s.calendar!!.set { it.keep(false) }
        s.add("Two"); assertEquals(listOf("One"), cal.titles())
        s.calendar!!.set { it.keep(true) }; main { s.sync() }; assertEquals(listOf("One", "Two"), cal.titles())
    }

    @Test fun `removing stops a run that is busy`() {
        val s = device("a"); s.add(*Array(30) { "T$it" })
        var left: CalendarSync.Removed? = null; var posts = 0
        cal.before = { c -> if (c == "POST events" && ++posts == 5) CoroutineScope(Dispatchers.Main).launch { left = s.calendar!!.remove() } }
        s.on()
        val end = System.currentTimeMillis() + 10_000
        while (left == null && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(); Thread.sleep(2) }
        assertNotNull(left); assertTrue("stopped early: $posts", posts < 30); assertTrue(cal.calendars.isEmpty()); main { s.sync() }; assertTrue(cal.calendars.isEmpty())
    }

    @Test fun `a calendar deleted in Google is not made again`() {
        val s = device("a"); s.add("One"); s.on(); cal.calendars.clear()
        s.add("Two"); assertTrue(cal.calendars.isEmpty()); assertTrue(s.store.state.value.googleCalendars.isEmpty()); assertTrue(s.now().problem!!.contains("deleted in Google"))
    }

    @Test fun `two devices that both turned it on end with one calendar`() {
        val a = device("a"); val b = device("b"); a.add("One"); main { b.sync() }
        drive.offline = true; a.on(); b.on(); assertEquals(2, cal.calendars.size)
        drive.offline = false; repeat(2) { main { a.sync() }; main { b.sync() } }
        assertEquals(1, cal.calendars.size); assertEquals(listOf("One"), cal.titles())
        assertEquals(1, a.store.state.value.googleCalendars.size); assertEquals(a.store.state.value.googleCalendars, b.store.state.value.googleCalendars)
    }

    @Test fun `without the permission nothing starts, and it is asked for`() {
        allowed = false
        val s = device("a"); s.add("One")
        assertEquals(ApiError.SIGN_IN, fails { s.calendar!!.turnOn(true, false, "UTC") }); assertTrue(s.store.state.value.googleCalendars.isEmpty())
        allowed = true; s.on(); allowed = false
        s.add("Two"); assertEquals(CalendarSync.Step.SIGN_IN, s.now().step); assertEquals("Drive goes on", SyncStatus.SAVED, s.store.status.value)
    }

    @Test fun `erasing all data empties Google Calendar as well`() {
        val s = device("a"); s.add("One"); s.on(); s.erase()
        main { s.sync() }; assertTrue(cal.calendars.isEmpty()); assertTrue(s.store.state.value.tasks.isEmpty())
    }

    @Test fun `a restored backup cannot lose the calendar or bring an old one back`() {
        val s = device("a"); s.add("One"); s.on()
        val old = s.store.rawJson(); main { s.calendar!!.remove() }; s.on()
        val now = cal.calendars.keys.single()
        s.store.replaceRaw(JsonObject(old)); main { s.sync() }
        assertEquals(listOf(now), s.store.state.value.googleCalendars.map { it.id }); assertEquals(listOf("One"), cal.titles())
        s.store.replaceRaw(State(tasks = listOf(task("Other"))).toJson()); main { s.sync() }; assertEquals(listOf("Other"), cal.titles())
        main { s.calendar!!.remove() }; assertTrue(cal.calendars.isEmpty())
    }

    @Test fun `sample data stays out`() {
        val s = device("a"); s.edit { Sample.sampleState().copy(googleCalendars = it.googleCalendars) }
        s.on(bills = true); assertEquals(emptyList<String>(), cal.titles())
        s.add("Real"); assertEquals(listOf("Real"), cal.titles())
    }

    @Test fun `one event Google refuses does not hold up the rest`() {
        val s = device("a"); s.add("Bad", "Good"); cal.badTitle = "Bad"; s.on()
        assertEquals(listOf("Good"), cal.titles()); assertEquals(1, s.now().refused)
    }

    // ---- who reminds ----

    private val zone = java.time.ZoneId.of("Asia/Kolkata")
    private fun ms(day: String, time: String) = java.time.LocalDateTime.parse("${day}T$time").atZone(zone).toInstant().toEpochMilli()
    /** What Lifora itself reminds of shortly before it starts, looked at from [day]. */
    private fun Session.starts(day: String = "2026-12-28", in_: java.time.ZoneId = zone): List<String> {
        val st = store.seen.value
        return Reminders.compute(st, ms(day, "05:00"), emptySet(), in_, 1, rings.of(st, in_)).filter { it.kind == Reminders.Kind.START }.map { it.title }
    }
    private fun remindersInGoogle() = cal.calendars.values.single().events.values.count { "overrides" in it["reminders"]!!.jsonObject }

    @Test fun `what Google reminds of Lifora does not repeat`() {
        val s = device("a"); s.add("One", "Two"); s.rings.here = true
        assertEquals("not turned on yet", listOf("One", "Two"), s.starts())
        s.on(); assertEquals(2, remindersInGoogle()); assertEquals(emptyList<String>(), s.starts())
        // the person wants Lifora's as well on this device
        s.rings.here = false; assertEquals(listOf("One", "Two"), s.starts()); s.rings.here = true
        // or none from Google
        s.calendar!!.set { it.copy(remind = false) }; assertEquals("at once, before Google knows", listOf("One", "Two"), s.starts())
        main { s.sync() }; assertEquals(0, remindersInGoogle()); assertEquals(listOf("One", "Two"), s.starts())
        s.calendar!!.set { it.copy(remind = true) }; main { s.sync() }; assertEquals(emptyList<String>(), s.starts())
        main { s.calendar!!.remove() }; assertEquals(listOf("One", "Two"), s.starts())
    }

    @Test fun `Lifora reminds of everything Google does not have as it is now`() {
        val s = device("a"); s.add("One", "Two"); s.rings.here = true; s.on(); cal.offline = true
        s.edit { st -> st.copy(tasks = st.tasks.map { if (it.title == "Two") it.copy(dueTime = "11:00") else it } + task("New")) }
        assertEquals(listOf("New", "Two"), s.starts().sorted())
        cal.offline = false; cal.badTitle = "New"; main { s.sync() }; assertEquals("Google refused it", listOf("New"), s.starts())
        cal.badTitle = null; s.add(*Array(CalendarSync.BULK + 1) { "Import $it" }); assertEquals("waits for a yes", CalendarSync.BULK + 2, s.starts().size)
        main { s.calendar!!.allow() }; assertEquals(emptyList<String>(), s.starts())
        s.calendar!!.set { it.keep(false) }; s.add("While paused"); assertEquals(listOf("While paused"), s.starts())
        assertEquals("at another hour there, so all of them", 25, s.starts(in_ = java.time.ZoneId.of("Asia/Dubai")).size)
    }

    @Test fun `too late for Google to pass on, so Lifora reminds`() {
        val s = device("a"); s.add("One"); s.rings.here = true; s.on()
        val st = s.store.seen.value; val c = CalendarSync.active(st)!!; val v = com.lifora.app.domain.CalendarOut.events(st, c).associate { it.key to it.version }
        s.rings.holds("another", emptyMap()); s.rings.holds(c.id, v, ms("2026-12-28", "09:43")); assertEquals(listOf("One"), s.starts())
        s.rings.holds(c.id, v, ms("2026-12-28", "09:59")); assertEquals("known since before", listOf("One"), s.starts())
        s.rings.holds("another", emptyMap()); s.rings.holds(c.id, v, ms("2026-12-28", "09:30")); assertEquals(emptyList<String>(), s.starts())
    }

    @Test fun `every day of a repeating task is left to Google, a repeat it cannot know is not`() {
        val s = device("a"); s.rings.here = true
        s.edit { it.copy(tasks = listOf(task("Weekly").copy(recurrence = com.lifora.app.model.Recurrence(1, "week")), task("After").copy(recurrence = com.lifora.app.model.Recurrence(1, "week", anchor = "completion")))) }
        val before = listOf("2026-12-28", "2027-01-04").map { s.starts(it) }; s.on()
        assertTrue("Weekly" in before[1]); assertEquals(emptyList<String>(), s.starts()); assertEquals(before[1] - "Weekly", s.starts("2027-01-04"))
    }

    @Test fun `an older Lifora beside this one sees it paused and does not undo the reminders`() {
        val s = device("a"); s.add("One")
        // as a calendar from 3.10 is in the data
        s.on(); s.calendar!!.set { it.copy(on = true, live = null) }; main { s.sync() }
        s.store.state.value.googleCalendars.single().let { assertFalse(it.on); assertEquals(true, it.live); assertTrue(it.running) }
        // somebody turns it on there
        s.calendar!!.set { it.copy(on = true) }; main { s.sync() }; assertFalse(s.store.state.value.googleCalendars.single().on)
        assertEquals(1, remindersInGoogle())
        // one that was paused with 3.10 stays paused
        s.calendar!!.set { it.copy(on = false, live = null) }; s.add("Two"); assertEquals(listOf("One"), cal.titles())
    }

    @Test fun `a device that may not look into the calendar goes on reminding`() {
        val a = device("a"); a.add("One"); a.on(); val b = device("b"); b.rings.here = true; allowed = false; main { b.sync() }
        assertEquals(listOf("One"), b.starts()); allowed = true; main { b.sync() }; assertEquals(emptyList<String>(), b.starts())
    }

    @Test fun `it never asks for another calendar`() {
        for (id in listOf("primary", "asha@gmail.com", "")) { assertEquals(GoogleCalendarApi.GONE, fails { cal.api().list(id) }); main { cal.api().delete(id); cal.api().remove(id, "x") } }
        assertTrue(cal.calls.isEmpty())
    }

    @Test fun `Google's errors in plain words`() {
        assertEquals(ApiError.SIGN_IN, GoogleCalendarApi.error(403, """{"error":{"status":"PERMISSION_DENIED","details":[{"reason":"ACCESS_TOKEN_SCOPE_INSUFFICIENT"}]}}""").status)
        assertEquals(429, GoogleCalendarApi.error(403, """{"error":{"errors":[{"reason":"rateLimitExceeded"}]}}""").status)
        assertEquals(GoogleCalendarApi.GONE, GoogleCalendarApi.error(410, "").status)
        assertFalse(GoogleCalendarApi.error(500, "").message!!.contains("Drive")); assertNull(device("a").now().problem)
    }
}
