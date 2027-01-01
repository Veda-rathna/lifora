package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import com.lifora.app.domain.SocialLink
import com.lifora.app.domain.Together
import com.lifora.app.model.ExpenseGroup
import com.lifora.app.model.GroupMember
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.PersonEntry
import com.lifora.app.model.PersonRef
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TogetherLink
import com.lifora.app.platform.LAB
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.ZoneId

/** Writes what Lifora would share to build/together, for checking it against the format's schema.json. */
class TogetherSchemaTest {
    @Before fun on() { Together.test = true }
    @After fun off() { Together.on = true; Together.test = LAB }

    private val utc = ZoneId.of("UTC")
    private val now = Instant.parse("2027-01-01T12:00:00Z")
    private val today = "2027-01-01"
    private val link = TogetherLink("p", "m", "t")
    private val arun = PersonRef("c_arun", "Arun Kumar")
    private val people = listOf(SocialLink.Person("c_arun", "Arun Kumar", birthday = "1991-02-10"), SocialLink.Person("c_meena", "Meena", birthday = "--01-02"))
    private fun state(vararg t: Task, f: (State) -> State = { it }) = f(State(tasks = t.toList(), together = listOf(link), settings = Settings(currency = "INR")))
    private fun tick(of: String, date: String = "", id: String = "r1", what: String = "tick", at: String = "2027-01-01T11:00:00Z") = SocialLink.Request(id, at, what, of, date)
    private fun build(s: State, r: List<SocialLink.Request> = emptyList(), l: TogetherLink = link) = Together.build(s, l, r, 7, now, today)
    private fun file(vararg r: SocialLink.Request) = SocialLink("p", "on", 1, "", people = people, known = people.map { it.id }.toSet(), requests = r.toList())
    private fun take(s: State, f: SocialLink) = Together.take(s, f, now, utc)

    /** For checking against schema.json of the format: python3 -m jsonschema. */
    @Test fun `written out for the schema`() {
        val s = Together.ask(take(state(Task("t", "A", people = listOf(arun), dueDate = today)) { it.copy(people = listOf(MoneyPerson("m", "Ravi", entries = listOf(PersonEntry("e", today, "borrowed", 12.5, "Tea")))), groups = listOf(ExpenseGroup("g", "G", listOf(GroupMember("x", "Meena"))))) }, file(tick("t"), tick("z", id = "r2"))).state, SocialLink.Plan("e", "Call", listOf("c"), today), true, now)
        File("build/together").apply { mkdirs() }.resolve("from-lifora.json").writeBytes(Together.bytes(build(s, listOf(tick("t"), tick("z", id = "r2")))))
        assertEquals(build(s), LiforaJson.parseToJsonElement(build(s).toString()))
    }
}
