package com.lifora.app.domain

import com.lifora.app.model.PersonRef
import com.lifora.app.model.State

/**
 * What Social Link would share with the sample data: the same made-up people, birthdays and plans as in Social Link's own sample (agreed with it: change both). It is only shown, never written to or read from a file, and it
 * makes way for a real connection. Neither app puts its sample into the shared files (docs/TOGETHER.md).
 */
object SampleLink {
    /** In place of a connection's id, and the start of the made-up ids. */
    const val PAIR = "sample"
    private const val ID = "$PAIR-"
    fun owns(id: String) = id.startsWith(ID)

    private fun person(key: String, name: String, birthday: String? = null) = SocialLink.Person(ID + key, name, null, birthday)
    val KUMAR = PersonRef(ID + "kumar", "Kumar")
    val RAVI = PersonRef(ID + "ravi", "Ravi Shankar")
    val SELVI = PersonRef(ID + "selvi", "Selvi Prakash")
    val ARUN = PersonRef(ID + "arun", "Arun Kumar")
    val PRIYA = PersonRef(ID + "priya", "Priya Dharshini")
    val KARTHIK = PersonRef(ID + "karthik", "Karthik Subramanian Venkataraman")

    /** Null without the sample, with a real connection, and for samples from before 3.23.0. The days count from the day the sample was filled in, so they pass like real ones. */
    fun of(st: State): SocialLink? {
        val day = st.settings.sampleDay ?: return null
        if (!Together.on || !Sample.has(st) || Together.link(st) != null) return null
        fun on(days: Int) = Dates.addDays(day, days)
        fun born(year: Int, days: Int) = "$year" + on(days).drop(4)
        val people = listOf(
            person("kumar", KUMAR.name), person("ravi", RAVI.name), person("selvi", SELVI.name, birthday = born(1993, 0)), person("arun", ARUN.name, birthday = born(1991, 40)),
            person("priya", PRIYA.name, birthday = born(1991, 16)), person("karthik", KARTHIK.name, birthday = born(1961, 66)),
        )
        return SocialLink(
            PAIR, "on", 0, "", people, people.mapTo(HashSet()) { it.id },
            reminders = listOf(SocialLink.Plan(ID + "photos", "Share the trek photos", listOf(ARUN.id), on(2))),
            events = listOf(
                SocialLink.Plan(ID + "dinner", "Dinner with friends", listOf(ARUN.id), on(0), "19:30", "Besant Nagar"),
                SocialLink.Plan(ID + "reunion", "College reunion", listOf(ARUN.id, PRIYA.id), on(20), "11:00", "Anna University"),
            ),
        )
    }
}
