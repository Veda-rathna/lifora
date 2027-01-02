package com.lifora.app.domain

import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.PersonRef
import com.lifora.app.model.Task
import com.lifora.app.model.TogetherLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sample shows what Social Link brings, and none of it ever reaches a real connection. */
class SampleLinkTest {
    private val st = Sample.sampleState()
    private val day = st.settings.sampleDay!!
    private val link = TogetherLink("pair", "m", "t")

    @Test fun `the sample ties its people to tasks debts and birthdays`() {
        val f = SampleLink.of(st)!!
        assertEquals(listOf("Selvi Prakash" to 0, "Priya Dharshini" to 16, "Arun Kumar" to 40, "Karthik Subramanian Venkataraman" to 66).map { (n, d) -> n to Dates.addDays(day, d) }, Together.birthdays(f, day, Dates.addDays(day, 70)).map { it.person.name to it.date })
        val used = st.tasks.flatMap { it.people.orEmpty() }.map { it.id } + st.people.mapNotNull { it.person } + st.groups.flatMap { g -> g.members.mapNotNull { it.person } } + f.reminders!!.flatMap { it.people } + f.events!!.flatMap { it.people }
        assertEquals(f.known, used.toSet())
        for (t in st.tasks) for (p in t.people.orEmpty()) assertEquals(f.name(p.id), p.name)
    }

    @Test fun `a tick stays with the sample and goes with it`() {
        val r = SampleLink.of(st)!!.reminders!!.first()
        val done = Together.ask(st, r, true)
        Together.shown(SampleLink.of(done)!!, done).reminders!!.first().let { assertTrue(it.done); assertFalse("nobody is told", it.asked) }
        assertFalse(Together.shown(SampleLink.of(done)!!, Together.ask(done, r, false)).reminders!!.first().done)
        assertTrue(Sample.remove(done).togetherAsks.isEmpty())
    }

    @Test fun `a real connection takes its place and hears nothing of it`() {
        val own = Task(id = "own", title = "My own", createdAt = day, people = listOf(SampleLink.PRIYA))
        val s = Together.ask(st, SampleLink.of(st)!!.reminders!!.first(), true).let { it.copy(tasks = it.tasks + own, people = it.people + MoneyPerson("mine", "Somebody", person = SampleLink.RAVI.id), together = listOf(link)) }
        assertNull(SampleLink.of(s))
        val said = com.lifora.app.inMoney { Together.bytes(Together.build(s, link, emptyList(), 1)).decodeToString() }
        assertFalse(said, "sample-" in said); assertFalse(said, "Priya" in said || "Kumar" in said || "My own" in said); assertTrue("one's own entry still goes, without the sample person", "Somebody" in said)
        assertEquals("and can still be matched", listOf("mine"), Together.real(s).map { it.key })
        val real = SocialLink("pair", "on", 1, "", listOf(SocialLink.Person("c1", "Ravi")), setOf("c1"))
        val after = Together.take(s, real).state
        assertNull("nobody is marked as gone", after.tasks.first { it.id == "own" }.people!!.first().gone)
    }

    @Test fun `removing the sample leaves no made-up people behind`() {
        val s = st.copy(tasks = st.tasks + Task(id = "own", title = "My own", createdAt = day, people = listOf(SampleLink.PRIYA, PersonRef("c1", "Real"))), people = st.people + MoneyPerson("mine", "Mine", person = SampleLink.RAVI.id))
        val left = Sample.remove(s)
        assertNull(SampleLink.of(left)); assertNull(left.settings.sampleDay)
        assertEquals(listOf("c1"), left.tasks.single().people!!.map { it.id }); assertNull(left.people.single().person)
    }

    @Test fun `nothing without the sample or with one from an earlier version`() {
        assertNull(SampleLink.of(StateRules.emptyState())); assertNull(SampleLink.of(st.copy(settings = st.settings.copy(sampleDay = null)))); assertNotNull(SampleLink.of(st))
    }
}
