package com.lifora.app.domain

import com.lifora.app.core.LiforaJson
import com.lifora.app.core.StateMerge
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.model.Completion
import com.lifora.app.model.ExpenseGroup
import com.lifora.app.model.GroupMember
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.PersonEntry
import com.lifora.app.model.PersonRef
import com.lifora.app.model.Recurrence
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TogetherLink
import com.lifora.app.platform.LAB
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** The rules of the two files of Lifora and Social Link (docs/together/FORMAT.md in the repository of Social Link). */
class TogetherTest {
    @Before fun on() { Together.test = true }
    @After fun off() { Together.on = true; Together.test = LAB }

    private val utc = ZoneId.of("UTC")
    private val now = Instant.parse("2027-01-01T12:00:00Z")
    private val today = "2027-01-01"
    private val link = TogetherLink("p", "m", "t")
    private val arun = PersonRef("c_arun", "Arun Kumar")
    private val people = listOf(SocialLink.Person("c_arun", "Arun Kumar", birthday = "1991-02-10"), SocialLink.Person("c_meena", "Meena", birthday = "--01-02"))
    private fun file(vararg r: SocialLink.Request, p: List<SocialLink.Person>? = people, joined: Map<String, String> = emptyMap(), answers: List<SocialLink.Answer> = emptyList()) =
        SocialLink("p", "on", 1, "", people = p, known = p.orEmpty().map { it.id }.toSet(), joined = joined, requests = r.toList(), answers = answers)
    private fun state(vararg t: Task, f: (State) -> State = { it }) = f(State(tasks = t.toList(), together = listOf(link), settings = Settings(currency = "INR")))
    private fun tick(of: String, date: String = "", id: String = "r1", what: String = "tick", at: String = "2027-01-01T11:00:00Z") = SocialLink.Request(id, at, what, of, date)
    private fun build(s: State, r: List<SocialLink.Request> = emptyList(), l: TogetherLink = link) = Together.build(s, l, r, 7, now, today)
    private fun take(s: State, f: SocialLink) = Together.take(s, f, now, utc)
    private fun JsonObject.rows(k: String) = (this[k] as JsonArray).map { it as JsonObject }
    private fun JsonObject.say(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun why(s: State, r: SocialLink.Request, f: SocialLink = file(r)) = take(s, f).state.togetherDone.single { it.id == r.id }.let { if (it.ok) "ok" else it.why }

    // ---- hidden tasks ----

    @Test fun `a hidden task never reaches the file whatever else is true of it`() {
        val secret = Task("h", "Secret gift", notes = "x", dueDate = today, people = listOf(arun), hidden = true)
        val s = state(
            secret, secret.copy(id = "h2", title = "Secret done", status = "done", history = listOf(Completion("c", today, today))), secret.copy(id = "h3", title = "Secret weekly", recurrence = Recurrence()),
            Task("open", "Return the drill", people = listOf(arun), blockedBy = listOf("h")),
        )
        // also when something asks for it by its id, and after it was carried out
        val asked = listOf(tick("h"), tick("h2", id = "r2", what = "untick"), tick("h3", today, "r3"))
        val after = take(s, file(*asked.toTypedArray())).state
        for (x in listOf(s, after)) {
            val text = Together.bytes(build(x, asked)).decodeToString()
            assertFalse(text, "Secret" in text); assertFalse(text, "\"h" in text)
            assertEquals(listOf("open"), build(x, asked).rows("tasks").map { it.say("id") })
        }
        assertEquals("nothing says that a hidden task is there", listOf("gone", "gone", "gone"), after.togetherDone.map { it.why })
        assertEquals("and it is not changed", s.tasks, after.tasks)
        assertEquals("nor does the tick tell of a hidden blocker", "true", build(s).rows("tasks").single().say("tick"))
    }

    @Test fun `a task that is hidden later leaves the file`() {
        val t = Task("t", "Gift", people = listOf(arun))
        assertEquals(1, build(state(t)).rows("tasks").size); assertEquals(0, build(state(t.copy(hidden = true))).rows("tasks").size)
    }

    // ---- what is written ----

    @Test fun `only what was agreed is in the file`() {
        val s = state(
            Task("no", "Without anyone"), Task("t", "Bill", notes = "private note", people = listOf(arun), dueDate = "2027-01-02", dueTime = "18:30", amount = 50.0), Task("gone", "Old friend", people = listOf(arun.copy(gone = true))),
            Task("old", "Done long ago", people = listOf(arun), status = "done", history = listOf(Completion("c", "2026-11-01", "2026-11-01"))), Task("arch", "Archived", people = listOf(arun), status = "archived"),
            Task("new", "Done", people = listOf(arun), status = "done", history = listOf(Completion("c", today, today))),
        ) { it.copy(people = listOf(MoneyPerson("m1", "Arun Kumar", note = "phone 12345", dueDate = "2027-01-10", person = "c_arun", entries = List(7) { n -> PersonEntry("e$n", "2026-12-1$n", "lent", 10.5, "cab") }), MoneyPerson("m2", "Ravi"))) }
        // Lifora says nothing of money there, not even that it has some from before
        build(s).let { l -> assertTrue("owed" !in l && "names" !in l); assertFalse("Ravi" in l.toString() || "50.0" in l.toString()); assertEquals("true", l.rows("tasks")[0].say("tick")) }
        val f = com.lifora.app.inMoney { build(s) }
        assertEquals(listOf("t", "new"), f.rows("tasks").map { it.say("id") })
        assertEquals("""{"id":"t","title":"Bill","people":["c_arun"],"date":"2027-01-02","time":"18:30","done":false,"tick":false}""", f.rows("tasks")[0].toString())
        val o = f.rows("owed")[0]
        assertEquals("73.50", o.say("balance")); assertEquals("INR", o.say("currency")); assertEquals(5, (o["last"] as JsonArray).size); assertEquals("2026-12-16", o.rows("last")[0].say("date"))
        assertEquals("""[{"key":"m2","name":"Ravi","from":"owed"}]""", f["names"].toString())
        val text = f.toString(); assertFalse("private note" in text); assertFalse("12345" in text)
        assertEquals("true", f.say("test")); assertEquals("7", f.say("basis")); assertEquals("2027-01-01T12:00:00Z", f.say("written"))
    }

    @Test fun `a switch that is off leaves the whole list out an empty list stays`() {
        val none = build(state(), l = link.copy(tasks = false, money = false, people = false))
        assertTrue(listOf("tasks", "owed", "names").none { it in none }); assertEquals("[]", build(state())["tasks"].toString())
    }

    @Test fun `amounts are plain numbers`() {
        assertEquals(listOf("500", "-12.50", "0", "0.001", "1234567.89", "0"), listOf(500.0, -12.5, 0.0, 0.001, 1234567.89, -0.0001).map(Together::amount)); assertNull(Together.amount(Double.NaN))
    }

    @Test fun `long titles are cut between signs and years of data fit`() {
        val t = build(state(Task("t", "\uD83D\uDE00".repeat(300), people = listOf(arun)))).rows("tasks").single().say("title")!!
        assertEquals(400, t.length); assertEquals(t, t.encodeToByteArray().decodeToString())
        val s = state { it.copy(people = List(2000) { n -> MoneyPerson("m$n", "Name $n", entries = List(9) { e -> PersonEntry("$e", today, "lent", 1.0, "\u0B95".repeat(199)) }) }) }
        com.lifora.app.inMoney { assertTrue(Together.bytes(build(s)).size <= Together.MAX_BYTES); assertEquals(2000, build(s).rows("owed").size); assertFalse(Together.tooMuch(build(s))) }
    }

    @Test fun `who wrote it and when is no difference`() {
        val s = state(Task("t", "A", people = listOf(arun)))
        assertTrue(Together.same(build(s), Together.build(s, link, emptyList(), 99, now.plusSeconds(60), today)))
        assertFalse(Together.same(build(s), build(state())))
    }

    // ---- requests ----

    @Test fun `a tick is carried out once however often it is read`() {
        val t = Task("t", "Water", people = listOf(arun), dueDate = today, recurrence = Recurrence(every = 1, unit = "week"))
        val r = tick("t", today)
        val one = take(state(t), file(r)).state
        assertEquals("2027-01-08", one.tasks[0].dueDate); assertEquals(1, one.tasks[0].history.size)
        // an answer that got lost: the same request is still there, later also with the new date
        assertEquals(one, take(one, file(r)).state); assertEquals(one, take(one, file(r.copy(date = "2027-01-08"))).state)
        assertEquals("""[{"id":"r1","ok":true}]""", build(one, listOf(r))["answers"].toString())
        assertEquals("the answer goes when the request is gone", "[]", build(one)["answers"].toString())
        // unticked here by hand meanwhile: still not done again
        val undone = one.copy(tasks = one.tasks.map(Engine::untick)); assertEquals(undone, take(undone, file(r)).state)
    }

    @Test fun `two devices that carry out the same request at the same moment do it once`() {
        val t = Task("t", "Water", people = listOf(arun), dueDate = today, recurrence = Recurrence(every = 1, unit = "week"))
        val s = state(t); val f = file(tick("t", today))
        val a = take(s, f).state; val b = Together.take(s, f, now.plusSeconds(1), utc).state
        val both = StateMerge.copies(s.toJson(), a.toJson(), b.toJson()).toState()
        assertEquals(1, both.tasks[0].history.size); assertEquals("2027-01-08", both.tasks[0].dueDate); assertEquals(1, both.togetherDone.size)
        assertEquals(both, take(both, f).state)
    }

    @Test fun `a request is remembered for 90 days and as long as it is still asked`() {
        val done = take(state(Task("t", "A", people = listOf(arun))), file(tick("t"))).state
        fun later(days: Long, f: SocialLink) = Together.take(done, f, now.plusSeconds(days * 86_400), utc).state.togetherDone.size
        assertEquals(1, later(89, file())); assertEquals(0, later(91, file())); assertEquals(1, later(91, file(tick("t"))))
    }

    @Test fun `why something is not done`() {
        val weekly = Task("t", "Water", people = listOf(arun), dueDate = today, recurrence = Recurrence(every = 1, unit = "week"))
        assertEquals("moved", why(state(weekly), tick("t", "2026-12-25"))); assertEquals("moved", why(state(weekly), tick("t")))
        assertEquals("gone", why(state(), tick("t"))); assertEquals("gone", why(state(Task("t", "No one")), tick("t")))
        val bill = state(Task("t", "Bill", amount = 5.0, people = listOf(arun)))
        assertEquals("ask", com.lifora.app.inMoney { why(bill, tick("t")) })
        take(bill, file(tick("t"))).state.tasks[0].let { assertEquals("in Lifora a bill is a task, and keeps its amount", "done" to 5.0, it.status to it.amount) }
        assertEquals("ask", why(state(Task("t", "Paid", people = listOf(arun), status = "done", history = listOf(Completion("c", today, today, cost = 5.0)))), tick("t", what = "untick")))
        assertEquals("off", why(state(weekly) { it.copy(together = listOf(link.copy(tasks = false))) }, tick("t", today)))
        assertEquals("unknown", why(state(weekly), tick("t", today, what = "delete")))
        assertEquals("already done", "ok", why(state(Task("t", "Done", people = listOf(arun), status = "done", history = listOf(Completion("c", today, today)))), tick("t")))
        assertEquals("one that does not repeat may have another date", "ok", why(state(Task("t", "Once", people = listOf(arun), dueDate = today)), tick("t", "2026-12-25")))
    }

    @Test fun `taking back names the date that was ticked`() {
        val t = Task("t", "Water", people = listOf(arun), dueDate = today, recurrence = Recurrence(every = 1, unit = "week"))
        val done = take(state(t), file(tick("t", today))).state
        assertEquals(t, take(done, file(tick("t", today, "r2", "untick"))).state.tasks[0])
        val twice = take(done, file(tick("t", "2027-01-08", "r3"))).state
        assertEquals("moved", why(twice, tick("t", today, "r4", "untick"))); assertEquals("ok", why(twice, tick("t", "2027-01-08", "r5", "untick")))
        assertEquals("nothing was ticked", "ok" to listOf(t), take(state(t), file(tick("t", today, "r6", "untick"))).state.let { (if (it.togetherDone[0].ok) "ok" else "") to it.tasks })
    }

    @Test fun `requests in their order by time and then by id`() {
        val s = state(Task("t", "A", people = listOf(arun)))
        val r = take(s, file(tick("t", id = "b", what = "untick", at = "2027-01-01T11:00:01Z"), tick("t", id = "a"))).state
        assertEquals(listOf("a", "b"), r.togetherDone.map { it.id }); assertEquals("active", r.tasks[0].status)
    }

    @Test fun `the day of a tick is the day it was made never one to come`() {
        fun day(at: String) = take(state(Task("t", "A", people = listOf(arun))), file(tick("t", at = at))).state.tasks[0].history[0].let { it.doneDate to it.id }
        assertEquals("2026-12-30" to "sl-r1", day("2026-12-30T10:00:00Z")); assertEquals(today to "sl-r1", day("2030-01-01T10:00:00Z"))
    }

    // ---- people ----

    private fun match(of: String, person: String, id: String = "r1", what: String = "match") = SocialLink.Request(id, "2027-01-01T11:00:00Z", what, of, "", person)

    @Test fun `matching a name on every trip at once`() {
        val s = state { it.copy(people = listOf(MoneyPerson("m", "Ravi")), groups = listOf("g1", "g2").map { g -> ExpenseGroup(g, g, listOf(GroupMember("me", "Me"), GroupMember("x", "Meena"), GroupMember("y", "ravi "))) }) }
        assertEquals("the same name is one entry", listOf("m", "trip:g1:x"), Together.names(s).map { it.key })
        val a = take(s, file(match("m", "c_arun"), match("trip:g1:x", "c_meena", "r2"))).state
        assertEquals("c_arun", a.people[0].person); assertEquals(listOf("c_meena", "c_meena"), a.groups.map { it.members[1].person }); assertTrue(Together.names(a).isEmpty())
        assertEquals("the match of Money owed counts on trips too", listOf("c_arun", "c_arun"), a.groups.map { it.members[2].person })
        assertEquals("someone else meanwhile", "taken", why(a, match("m", "c_meena", "r3"))); assertEquals("gone", why(s, match("m", "nobody")))
        take(a, file(match("m", "c_arun", "r4", "unmatch"))).state.let { assertNull(it.people[0].person); assertEquals(listOf(null, null), it.groups.map { g -> g.members[2].person }) }
        val two = state { it.copy(people = listOf(MoneyPerson("m", "Ravi"), MoneyPerson("n", "Ravi"))) }; assertEquals("two entries in Money owed are two", listOf("m", "n"), Together.names(two).map { it.key })
        assertEquals("another match stays", "c_arun", take(a, file(match("m", "c_meena", "r5", "unmatch"))).state.people[0].person)
    }

    @Test fun `an exact match needs the same name once on both sides`() {
        fun exact(name: String, there: List<String>, here: List<String> = listOf(name)) = Together.exact(name, there.map { SocialLink.Person(it, it) }, here)?.id
        assertEquals("  ren\u00e9e  DUPONT", exact("Ren\u00e9e Dupont", listOf("  ren\u00e9e  DUPONT", "Ravi"))); assertEquals("Renee Dupont", exact("Ren\u00e9e Dupont", listOf("Renee Dupont")))
        assertNull(exact("Ravi", listOf("Ravi", "ravi"))); assertNull(exact("Ravi", listOf("Ravi"), listOf("Ravi", "RAVI"))); assertNull(exact("Ravi", listOf("Ravi K")))
        assertNull("signs of a script are not accents", exact("\u0B95\u0BBF", listOf("\u0B95\u0BC1")))
    }

    @Test fun `people who were joined renamed or are gone`() {
        val s = state(Task("t", "A", people = listOf(PersonRef("old", "A. Kumar"), PersonRef("x", "Xavier")))) { it.copy(people = listOf(MoneyPerson("m", "Arun", person = "old"), MoneyPerson("n", "Xavier", person = "x"))) }
        val r = take(s, file(joined = mapOf("old" to "mid", "mid" to "c_arun"))).state
        assertEquals(listOf(PersonRef("c_arun", "Arun Kumar"), PersonRef("x", "Xavier", gone = true)), r.tasks[0].people); assertEquals(listOf("c_arun", null), r.people.map { it.person })
        assertEquals("not shared is not gone", s, take(s, file(p = null)).state)
        assertEquals("a circle ends", true, take(s, file(joined = mapOf("old" to "mid", "mid" to "old"))).state.tasks[0].people!![0].gone)
    }

    @Test fun `what an assistant deleted stays out of the file and comes back with the people of now`() {
        val s = Bin.delete(state(Task("t", "A", people = listOf(PersonRef("old", "A. Kumar")))), setOf("t"), "b", "2027-01-01T12:00:00Z", "Claude")
        assertEquals("[]", build(s)["tasks"].toString())
        val r = take(s, file(joined = mapOf("old" to "c_arun"))).state
        assertTrue(r.tasks.isEmpty()); assertEquals(listOf(PersonRef("c_arun", "Arun Kumar")), Bin.restore(r, "b").tasks.single().people)
        assertNull(Bin.restore(Together.forget(r), "b").tasks.single().people)
    }

    @Test fun `a test and a real connection never mix`() {
        val trial = build(state()); assertTrue("test" in trial)
        Together.test = false
        val real = build(state()); assertFalse("test" in real)
        assertEquals(Together.Read.Bad("test"), Together.read(Together.bytes(trial), null)); assertTrue(Together.read(Together.bytes(real), null) is Together.Read.Own)
        assertFalse("test" in Together.FOLDER); assertFalse("test" in Together.SCHEME)
    }

    // ---- what Lifora asks ----

    @Test fun `a tick in Lifora waits for its answer and is taken back when it is refused`() {
        val r = SocialLink.Plan("e", "Call", listOf("c_arun"), today); val f = file().copy(reminders = listOf(r))
        val s = Together.ask(state(), r, true, now, "q")
        assertEquals(true, Together.shown(f, s).reminders!![0].done); assertEquals("""[{"id":"q","at":"2027-01-01T12:00:00Z","do":"tick","of":"e","date":"2027-01-01"}]""", build(s)["requests"].toString())
        assertTrue("undone before an answer", Together.ask(s, r, false).togetherAsks.isEmpty())
        val no = take(s, f.copy(answers = listOf(SocialLink.Answer("q", false, "moved"))))
        assertEquals(listOf("Social Link could not tick Call: it has another date now."), no.lines); assertTrue(no.state.togetherAsks.isEmpty()); assertEquals(false, Together.shown(f, no.state).reminders!![0].done)
        assertTrue(take(s, f.copy(answers = listOf(SocialLink.Answer("q", true)))).lines.isEmpty())
    }

    @Test fun birthdays() {
        val f = file(p = people + SocialLink.Person("l", "Leap", birthday = "2004-02-29"))
        assertEquals(listOf("2027-01-02" to null, "2027-02-10" to 36, "2027-03-01" to 23), Together.birthdays(f, today, "2027-03-01").map { it.date to it.age })
        assertEquals("over new year", listOf("2028-01-02"), Together.birthdays(f, "2027-12-20", "2028-01-20").map { it.date }); assertEquals("2028-02-29", Together.birthdays(f, "2028-02-01", "2028-03-01").last().date)
    }

    // ---- reading ----

    private val good = TogetherExamples.SOCIAL_LINK.replaceFirst("\"state\"", "\"test\": true, \"state\"")
    private fun read(s: String, pair: String? = "p-7f3a") = Together.read(s.encodeToByteArray(), pair)
    private fun ok(s: String) = (read(s) as Together.Read.Ok).file

    @Test fun `the example of the format is read whole`() {
        val f = ok(good)
        assertEquals(2, f.people!!.size); assertEquals("--01-02", f.people!![1].birthday); assertEquals(mapOf("c_arun_old" to "c_arun"), f.joined); assertEquals("18:30", f.reminders!![0].time)
        assertEquals("Besant Nagar", f.events!![0].place); assertEquals(listOf("tick", "match"), f.requests.map { it.what }); assertEquals("Arun Kumar and Meena Lakshmi", f.names(f.events!![0].people))
        assertEquals(Together.Read.Own("p-7f3a", "on"), read(TogetherExamples.LIFORA.replaceFirst("\"state\"", "\"test\": true, \"state\"")))
    }

    @Test fun `a file that is not right is refused as a whole`() {
        for (bad in listOf(
            "", "{", "[]", "null", "[".repeat(100_000), TogetherExamples.SOCIAL_LINK, good.replace("social-link-lifora", "other"), good.replaceFirst("\"social-link\"", "\"third\""), good.replace("\"on\"", "\"maybe\""),
            good.replace("41", "-1"), good.replaceFirst("\"version\": 1", "\"version\": \"1\""), good.replaceFirst("\"people\": [", "\"people\": \"x\", \"rest\": ["), " ".repeat(Together.MAX_BYTES) + good,
            good.replaceFirst("\"joined\": [", "\"joined\": [" + "{},".repeat(2000)),
        )) assertTrue(bad.take(80), read(bad) is Together.Read.Bad)
        assertTrue(read(good, "another") is Together.Read.Bad); assertTrue(Together.read(byteArrayOf(-1, -2, 3), null) is Together.Read.Bad)
        assertEquals(Together.Read.Newer, read(good.replaceFirst("\"version\": 1", "\"version\": 2")))
    }

    @Test fun `a bad entry is left out the others stay and unknown things do not matter`() {
        assertEquals("--01-02", ok(good.replace("1991-02-10", "1991-02-30")).people!!.single().birthday)
        assertEquals("its person is still there", setOf("c_arun", "c_meena"), ok(good.replace("1991-02-10", "1991-02-30")).known)
        assertTrue(ok(good.replace("\"18:30\"", "\"25:00\"")).reminders!!.isEmpty()); assertTrue(ok(good.replace("Ask about the lunch", "x".repeat(201))).reminders!!.isEmpty())
        assertEquals("line breaks and hidden signs are only space", "Ask b", ok(good.replace("Ask about the lunch", "Ask\\n\u202e b").replace("  b", " b")).reminders!![0].title.replace(Regex(" +"), " "))
        assertEquals(2, ok(good.replaceFirst("\"people\": [", "\"new\": {\"a\": [1]}, \"people\": [7, null, ")).people!!.size)
        assertNull(ok(good.replaceFirst("\"reminders\"", "\"later\"")).reminders)
    }

    // ---- other ----

    @Test fun `off means that nothing of it exists and a backup holds no connection`() {
        val s = state(Task("t", "A", people = listOf(arun)))
        assertTrue(listOf("together", "togetherAsks", "togetherDone").none { it in Together.withoutLink(s.toJson()) })
        assertEquals(null, Together.forget(s).tasks[0].people); assertNull(Together.link(Together.end(s)))
        Together.on = false; assertNull(Together.link(s)); assertEquals(s, take(s, file(tick("t"))).state)
    }
}
