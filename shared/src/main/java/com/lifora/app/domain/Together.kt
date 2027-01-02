package com.lifora.app.domain

import com.lifora.app.platform.MONEY_APP
import com.lifora.app.core.LiforaJson
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.PersonEntryKind
import com.lifora.app.model.PersonRef
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.TogetherAsk
import com.lifora.app.model.TogetherDone
import com.lifora.app.model.TogetherLink
import com.lifora.app.platform.LAB
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.floor

/** What Social Link's file says, checked. A list that is null is not shared. */
data class SocialLink(
    val pair: String,
    val state: String,
    val basis: Long,
    val written: String,
    val people: List<Person>? = null,
    /** every id in the list of people, also of those whose entry could not be read: they are not gone */
    val known: Set<String> = emptySet(),
    val joined: Map<String, String> = emptyMap(),
    val reminders: List<Plan>? = null,
    val events: List<Plan>? = null,
    val requests: List<Request> = emptyList(),
    val answers: List<Answer> = emptyList(),
) {
    /** [birthday]: "1991-02-10", or "--02-10" without a year */
    data class Person(val id: String, val name: String, val nick: String? = null, val birthday: String? = null)
    /** A reminder or an event. [asked]: ticked or unticked here, and Social Link has not answered yet. */
    data class Plan(val id: String, val title: String, val people: List<String>, val date: String, val time: String? = null, val place: String? = null, val done: Boolean = false, val asked: Boolean = false)
    data class Request(val id: String, val at: String, val what: String, val of: String, val date: String = "", val person: String? = null)
    data class Answer(val id: String, val ok: Boolean, val why: String? = null)
    data class Birthday(val person: Person, val date: String, /** how old they get; null without a year */ val age: Int?)

    fun name(id: String): String? = people?.find { it.id == id }?.name
    /** "Arun Kumar and Meena Lakshmi" */
    fun names(ids: List<String>): String = ids.mapNotNull(::name).let { l -> if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString() + " and " + l.last() }
}

/**
 * Lifora and Social Link together: the rules of the two shared files. The format is a contract with the other app, docs/together/FORMAT.md in the repository
 * Veda-rathna/social-link; never change something here alone. Nothing in this file talks to Google (data/TogetherSync.kt does) or shows anything.
 *
 * Until somebody connects, Lifora only shows where it can be done. "Lifora Test" ([test]) connects with the test version of Social Link only.
 */
object Together {
    /** Whether this Lifora can be connected with Social Link at all. False in the app Money, and in tests that see what Lifora is without it. */
    var on: Boolean = !MONEY_APP
    /** "Lifora Test": its files carry a mark, so that a test and a real connection never mix. */
    var test: Boolean = LAB

    const val FORMAT = "social-link-lifora"
    const val VERSION = 1
    const val MINE = "lifora"
    const val THEIRS = "social-link"
    val FOLDER get() = if (test) "Social Link and Lifora (test)" else "Social Link and Lifora"
    const val MY_FILE = "from-lifora.json"
    const val THEIR_FILE = "from-social-link.json"
    /** What links that open Social Link begin with. */
    val SCHEME get() = if (test) "sociallink-test" else "sociallink"

    const val MAX_BYTES = 2 * 1024 * 1024
    private const val MAX_PEOPLE = 5000
    private const val MAX_ITEMS = 2000
    private const val MAX_TEXT = 200
    private const val MAX_ID = 120
    private const val MAX_IN_ITEM = 100
    /** Deeper than any file can be; a file made to break the reader is refused before it is read. */
    private const val MAX_DEPTH = 12
    private const val DONE_DAYS = 30
    private const val KEEP_DONE_DAYS = 90
    private val KINDS = setOf(PersonEntryKind.LENT, PersonEntryKind.REPAID, PersonEntryKind.BORROWED, PersonEntryKind.PAID)

    /** The ids of the made-up files of a connection that is only tried out begin with this (data/SharedFiles.kt). */
    const val PRETEND = "pretend-"
    fun pretended(l: TogetherLink) = l.mine.startsWith(PRETEND)

    /** The connection in use; the same one on every device. One that is only tried out never wins over a real one. */
    fun link(st: State): TogetherLink? = if (on) st.together.filter { it.ending != true }.minWithOrNull(compareBy({ pretended(it) }, { it.id })) else null

    /** More than the format allows in one list. Nothing is cut off: what is missing would look deleted in Social Link. */
    fun tooMuch(file: JsonObject) = file.values.any { it is JsonArray && it.size > MAX_ITEMS }

    // ---- reading ----

    sealed interface Read {
        data class Ok(val file: SocialLink) : Read
        /** Lifora's own file, recognised when the person picked the two files. */
        data class Own(val pair: String, val state: String) : Read
        /** Written by a newer version: what was there stays, and this app needs an update. */
        data object Newer : Read
        data class Bad(val why: String) : Read
    }

    /** Checks a file like one from a stranger. [pair]: the connection it must belong to; null while connecting. */
    fun read(bytes: ByteArray, pair: String?): Read {
        if (bytes.size > MAX_BYTES) return Read.Bad("too large")
        if (!shallow(bytes)) return Read.Bad("not readable")
        val o = runCatching { LiforaJson.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")) as? JsonObject }.getOrNull() ?: return Read.Bad("not readable")
        if (o.text("format") != FORMAT) return Read.Bad("format")
        if (((o["test"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true) != test) return Read.Bad("test")
        val version = o.number("version") ?: return Read.Bad("version")
        if (version > VERSION) return Read.Newer
        if (version < 1) return Read.Bad("version")
        val p = id(o["pair"]) ?: return Read.Bad("pair")
        if (pair != null && p != pair) return Read.Bad("pair")
        val state = o.text("state").takeIf { it in listOf("new", "on", "off") } ?: return Read.Bad("state")
        val basis = o.number("basis")?.takeIf { it >= 0 } ?: return Read.Bad("basis")
        val app = o.text("app")
        if (app == MINE) return Read.Own(p, state)
        if (app != THEIRS) return Read.Bad("app")

        fun list(k: String, max: Int = MAX_ITEMS): List<JsonObject>? = when (val v = o[k]) {
            null -> null
            is JsonArray -> if (v.size > max) throw TooMany() else v.filterIsInstance<JsonObject>()
            else -> throw TooMany()
        }
        return try {
            val people = list("people", MAX_PEOPLE)
            Read.Ok(SocialLink(
                pair = p, state = state, basis = basis, written = o.text("written").orEmpty().takeIf(::isInstant).orEmpty(),
                people = people?.mapNotNull(::person)?.distinctBy { it.id },
                known = people.orEmpty().mapNotNullTo(HashSet()) { id(it["id"]) },
                joined = list("joined").orEmpty().mapNotNull { j -> id(j["from"])?.let { f -> id(j["to"])?.let { t -> f to t } } }.toMap(),
                reminders = list("reminders")?.mapNotNull { plan(it, reminder = true) }?.distinctBy { it.id },
                events = list("events")?.mapNotNull { plan(it, reminder = false) }?.distinctBy { it.id },
                requests = list("requests").orEmpty().mapNotNull(::request).distinctBy { it.id },
                answers = list("answers").orEmpty().mapNotNull { a ->
                    val ok = (a["ok"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
                    id(a["id"])?.let { i -> ok?.let { SocialLink.Answer(i, it, a.text("why")) } }
                }.distinctBy { it.id },
            ))
        } catch (_: TooMany) { Read.Bad("too many") }
    }
    private class TooMany : Exception()

    private fun person(o: JsonObject): SocialLink.Person? {
        val b = o["birthday"]
        val birthday = o.text("birthday")
        if (b != null && (birthday == null || !isBirthday(birthday))) return null
        return SocialLink.Person(id(o["id"]) ?: return null, text(o["name"]) ?: return null, if ("nick" in o) text(o["nick"]) ?: return null else null, birthday)
    }

    private fun plan(o: JsonObject, reminder: Boolean): SocialLink.Plan? {
        val people = (o["people"] as? JsonArray)?.map { id(it) ?: return null }?.distinct()?.takeIf { it.size in 1..MAX_IN_ITEM } ?: return null
        val time = o.text("time")
        if ("time" in o && (time == null || !TIME.matches(time))) return null
        val done = if (reminder) (o["done"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: return null else false
        val place = if (!reminder && "place" in o) text(o["place"]) ?: return null else null
        return SocialLink.Plan(id(o["id"]) ?: return null, text(o["title"]) ?: return null, people, o.text("date")?.takeIf(::isDate) ?: return null, time, place, done)
    }

    private fun request(o: JsonObject): SocialLink.Request? {
        val date = if ("date" in o) o.text("date")?.takeIf { it.isEmpty() || isDate(it) } ?: return null else ""
        val person = if ("person" in o) id(o["person"]) ?: return null else null
        return SocialLink.Request(id(o["id"]) ?: return null, o.text("at")?.takeIf(::isInstant) ?: return null, o.text("do")?.takeIf { it.length in 1..20 } ?: return null, id(o["of"]) ?: return null, date, person)
    }

    private val TIME = Regex("([01][0-9]|2[0-3]):[0-5][0-9]")
    private val DATE = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
    private val INSTANT = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z")
    private fun isDate(s: String) = DATE.matches(s) && s >= "1000" && runCatching { LocalDate.parse(s) }.isSuccess
    private fun isBirthday(s: String) = if (s.startsWith("--")) isDate("2000-" + s.drop(2)) else isDate(s)
    private fun isInstant(s: String) = INSTANT.matches(s) && runCatching { Instant.parse(s) }.isSuccess

    private fun JsonObject.text(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    private fun JsonObject.number(k: String): Long? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.contentOrNull?.toLongOrNull()
    private fun id(e: JsonElement?): String? = (e as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotEmpty() && length(it) <= MAX_ID }
    /** A name or title; signs that are not text, such as line breaks or ones that turn the writing around, become spaces. */
    private fun text(e: JsonElement?): String? {
        val s = (e as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        return if (length(s) > MAX_TEXT) null else tidy(s).ifEmpty { null }
    }
    private fun tidy(s: String) = s.map { c -> if (c < ' ' || c in '\u007f'..'\u009f' || c in '\u2028'..'\u202e' || c in '\u2066'..'\u2069') ' ' else c }.joinToString("").trim()
    /** Letters as people count them nearly do: two halves of one sign are one. */
    private fun length(s: String) = s.count { !it.isLowSurrogate() }
    private fun cut(s: String): String {
        val t = tidy(s)
        if (length(t) <= MAX_TEXT) return t
        var n = 0
        return t.takeWhile { c -> if (!c.isLowSurrogate()) n++; n <= MAX_TEXT }.trim()
    }

    private fun shallow(b: ByteArray): Boolean {
        var depth = 0; var inText = false; var skip = false
        for (x in b) {
            val c = x.toInt().toChar()
            when {
                skip -> skip = false
                inText -> if (c == '\\') skip = true else if (c == '"') inText = false
                c == '"' -> inText = true
                c == '{' || c == '[' -> if (++depth > MAX_DEPTH) return false
                c == '}' || c == ']' -> depth--
            }
        }
        return true
    }

    // ---- writing ----

    /** A file before its app wrote it, or after the connection ended. */
    fun envelope(pair: String, app: String, state: String, basis: Long, now: Instant = Instant.now()): JsonObject = buildJsonObject {
        put("format", FORMAT); put("version", VERSION); put("app", app); put("pair", pair); put("state", state); put("basis", basis); put("written", stamp(now))
        if (test) put("test", true)
        putJsonArray("requests") {}; putJsonArray("answers") {}
    }

    /**
     * What Lifora's file should say. Hidden tasks are taken out here, whoever calls and whatever they pass: nothing that is hidden in Lifora may reach another app.
     * [requests] are the ones now in Social Link's file: only those need an answer.
     */
    fun build(all: State, link: TogetherLink, requests: List<SocialLink.Request>, basis: Long, now: Instant = Instant.now(), today: String = Dates.today()): JsonObject {
        val st = Hidden.without(LifeOnly.without(all))
        val sample = ofSample(st)
        // a tick that holds what was paid is not taken back from there
        val paid = all.tasks.filter { t -> t.status == TaskStatus.DONE && (t.history.firstOrNull()?.cost ?: 0.0) != 0.0 }.map { it.id }.toSet()
        fun make(notes: Boolean, last: Int) = JsonObject(envelope(link.id, MINE, "on", basis, now) + buildJsonObject {
            if (link.tasks) putJsonArray("tasks") { for (t in tasks(st, today)) if (t.id !in sample) add(task(t, st, t.id in paid)) }
            if (link.money && Edition.money) putJsonArray("owed") { for (p in st.people.filter { it.id !in sample }) owed(p, st.settings.currency, notes, last)?.let { add(it) } }
            if (link.people && Edition.money) putJsonArray("names") {
                for (n in real(st)) add(buildJsonObject { put("key", n.key); put("name", n.name); put("from", n.from) })
            }
            putJsonArray("requests") {
                for (a in st.togetherAsks.filter { it.pair == link.id }.sortedWith(compareBy({ it.at }, { it.id })).take(MAX_ITEMS))
                    add(buildJsonObject { put("id", a.id); put("at", a.at); put("do", a.what); put("of", a.of); put("date", a.date) })
            }
            val done = st.togetherDone.filter { it.pair == link.id }.associateBy { it.id }
            putJsonArray("answers") { for (r in requests) done[r.id]?.let { d -> add(buildJsonObject { put("id", d.id); put("ok", d.ok); d.why?.let { put("why", it) } }) } }
        })
        // years of data with long notes: what helps least goes first
        return sequenceOf(true to 5, false to 5, false to 1, false to 0).map { (n, l) -> make(n, l) }.let { s -> s.firstOrNull { bytes(it).size <= MAX_BYTES } ?: make(false, 0) }
    }

    fun bytes(o: JsonObject): ByteArray = LiforaJson.encodeToString(JsonObject.serializer(), o).encodeToByteArray()

    /** Whether two files say the same. Who wrote it last, and when, does not count: two devices would answer each other for ever. */
    fun same(a: JsonObject, b: JsonObject): Boolean = a - OF_THE_WRITER == b - OF_THE_WRITER
    private val OF_THE_WRITER = setOf("basis", "written")

    private fun stamp(now: Instant) = Instant.ofEpochSecond(now.epochSecond).toString()

    private fun linked(t: Task) = t.people.orEmpty().filter { it.gone != true && !SampleLink.owns(it.id) && it.id.isNotEmpty() && length(it.id) <= MAX_ID }.map { it.id }.distinct().take(MAX_IN_ITEM)

    /** The tasks Social Link may see: those with one of its people. [st] is already without what is hidden. */
    private fun tasks(st: State, today: String): List<Task> {
        val paused = st.plans.filter { it.paused }.mapTo(HashSet()) { it.id }
        val since = Dates.addDays(today, -DONE_DAYS)
        return st.tasks.filter { t ->
            length(t.id) in 1..MAX_ID && tidy(t.title).isNotEmpty() && linked(t).isNotEmpty() && when (t.status) {
                TaskStatus.ACTIVE -> t.planId == null || t.planId !in paused
                TaskStatus.DONE -> (t.history.firstOrNull()?.doneDate ?: "") >= since
                else -> false
            }
        }.sortedBy { it.status != TaskStatus.ACTIVE }
    }

    private fun task(t: Task, st: State, paid: Boolean) = buildJsonObject {
        put("id", t.id); put("title", cut(t.title))
        putJsonArray("people") { for (p in linked(t)) add(JsonPrimitive(p)) }
        t.dueDate?.takeIf(::isDate)?.let { d -> put("date", d); t.dueTime?.takeIf { TIME.matches(it) }?.let { put("time", it) } }
        put("done", t.status == TaskStatus.DONE); put("tick", !paid && free(t, st))
    }

    /** False when Lifora has to ask something before this can be ticked, or the tick taken back: what a bill cost and how it was paid, or that it waits for another task. */
    private fun free(t: Task, st: State): Boolean =
        if (t.status == TaskStatus.DONE) t.history.firstOrNull().let { (it?.cost ?: 0.0) == 0.0 } else (t.amount ?: 0.0) == 0.0 && TaskFlow.openBlockers(t, st.tasks).isEmpty()

    private fun owed(p: MoneyPerson, currency: String, notes: Boolean, last: Int): JsonObject? {
        if (length(p.id) !in 1..MAX_ID || tidy(p.name).isEmpty() || !Regex("[A-Z]{3}").matches(currency)) return null
        val balance = amount(Ledger.personBalance(p)) ?: return null
        return buildJsonObject {
            put("id", p.id); put("name", cut(p.name)); tied(p.person)?.let { put("person", it) }
            put("balance", balance); put("currency", currency)
            p.dueDate?.takeIf(::isDate)?.let { put("due", it) }
            putJsonArray("last") {
                for (e in Ledger.sortedEntries(p.entries).filter { it.kind in KINDS && isDate(it.date) && amount(it.amount) != null }.take(last)) add(buildJsonObject {
                    put("date", e.date); put("kind", e.kind); put("amount", amount(e.amount))
                    e.note?.takeIf { notes }?.let(::cut)?.ifEmpty { null }?.let { put("note", it) }
                })
            }
        }
    }

    /** "500" or "-12.50": a point and no sign of a currency, wherever the person lives. Null for what is not an amount. */
    internal fun amount(d: Double): String? {
        if (!d.isFinite() || abs(d) >= 1e12) return null
        val mills = floor(abs(d) * 1000 + 0.5).toLong()
        val part = (mills % 1000).toString().padStart(3, '0')
        return (if (d < 0 && mills != 0L) "-" else "") + mills / 1000 + when { part == "000" -> ""; part.endsWith("0") -> "." + part.take(2); else -> ".$part" }
    }

    // ---- who is who ----

    /** Someone Lifora knows by name only. [key] is an owed person's id, or "trip:" with the trip and the member. */
    data class Name(val key: String, val name: String, val from: String)

    /** Two names that are the same for a reader: capitals, accents and extra spaces do not count. Signs that belong to a script (Tamil, Arabic) do. */
    fun plain(name: String): String = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD).replace(Regex("[\\u0300-\\u036f]"), "").trim().replace(Regex("\\s+"), " ")

    /** [names] without those of the sample data: made-up people are never tied to real ones. */
    fun real(st: State): List<Name> = ofSample(st).let { sample -> names(st).filter { n -> sample.none { n.key == it || n.key.startsWith("trip:$it:") } } }
    private fun ofSample(st: State) = if (test) emptySet() else st.settings.sampleIds.orEmpty().toSet()

    /** The person of the real Social Link that an entry is tied to: one of the sample data counts as nobody. */
    private fun tied(person: String?) = person?.takeIf { !SampleLink.owns(it) }

    /** Who is not matched yet. The same name in Money owed and on trips is one entry: it would otherwise never count as the only one. */
    fun names(st: State): List<Name> {
        val out = st.people.filter { tied(it.person) == null }.map { Name(it.id, cut(it.name), "owed") }.toMutableList()
        val have = st.people.mapTo(HashSet()) { plain(it.name) }
        for (g in st.groups) if (g.archived != true) for (m in g.members) {
            if (m.id == Ledger.ME || tied(m.person) != null || !have.add(plain(m.name))) continue
            out += Name(tripKey(g.id, m.id), cut(m.name), "trip")
        }
        return out.filter { it.name.isNotEmpty() && length(it.key) in 1..MAX_ID }
    }
    private fun tripKey(group: String, member: String) = "trip:$group:$member"

    /** The one in Social Link with exactly this name, when nobody else there or in Lifora has it. Offered, never taken without asking. */
    fun exact(name: String, people: List<SocialLink.Person>, names: List<String>): SocialLink.Person? {
        val p = plain(name)
        return if (p.isEmpty() || names.count { plain(it) == p } > 1) null else people.filter { plain(it.name) == p }.singleOrNull()
    }

    /** Ties a name to a person of Social Link, or unties it ([person] null). Null when there is nobody with that key. */
    fun match(st: State, key: String, person: String?): State? {
        val p = st.people.find { it.id == key }
        if (p != null) {
            val out = st.copy(people = st.people.map { if (it.id == key) it.copy(person = person) else it })
            // the entry stood for this name on trips too, unless two people in Money owed have it
            return if (st.people.count { plain(it.name) == plain(p.name) } > 1) out else onTrips(out, plain(p.name), if (person == null) p.person else null, person)
        }
        val m = st.groups.firstNotNullOfOrNull { g -> g.members.find { it.id != Ledger.ME && tripKey(g.id, it.id) == key } } ?: return null
        // one entry stood for this name on every trip (names), so the answer is for all of them
        return onTrips(st, plain(m.name), m.person, person)
    }
    private fun onTrips(st: State, name: String, was: String?, person: String?) =
        st.copy(groups = st.groups.map { g -> g.copy(members = g.members.map { if (it.id != Ledger.ME && it.person == was && plain(it.name) == name) it.copy(person = person) else it }) })
    private fun matched(st: State, key: String): String? = st.people.find { it.id == key }.let { p -> if (p != null) p.person else st.groups.firstNotNullOfOrNull { g -> g.members.find { tripKey(g.id, it.id) == key } }?.person }

    // ---- what the other file brings ----

    /** [lines]: what to tell the person, in short sentences. */
    class Taken(val state: State, val lines: List<String>)

    /** Puts Social Link's file into the data: joined and missing people, its answers, and what it asks for. Nothing of it is kept here, only what follows from it. */
    fun take(was: State, file: SocialLink, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Taken {
        val link = link(was)?.takeIf { it.id == file.pair } ?: return Taken(was, emptyList())
        val lines = mutableListOf<String>()
        var st = Bin.along(was) { people(it, file) } // what an assistant deleted may come back

        val answers = file.answers.associateBy { it.id }
        for (a in st.togetherAsks) if (a.pair == link.id) answers[a.id]?.let { r -> if (!r.ok) lines += refused(a, r.why) }
        if (st.togetherAsks.any { it.pair == link.id && it.id in answers }) st = st.copy(togetherAsks = st.togetherAsks.filter { !(it.pair == link.id && it.id in answers) })

        val known = st.togetherDone.mapTo(HashSet()) { it.id }
        for (r in file.requests.sortedWith(compareBy({ Instant.parse(it.at) }, { it.id }))) {
            if (r.id in known) continue
            val why = runCatching { carryOut(st, link, file, r, now, zone) }.getOrElse { Done(st, "gone") }
            st = why.state.copy(togetherDone = why.state.togetherDone + TogetherDone(r.id, link.id, why.why == null, why.why, now.toString()))
        }
        // ids are forgotten after 90 days, but never while the request is still there
        val asked = file.requests.mapTo(HashSet()) { it.id }
        val old = now.minusSeconds(KEEP_DONE_DAYS * 86_400L)
        fun keep(d: TogetherDone) = d.id in asked || runCatching { Instant.parse(d.at) }.getOrNull()?.isAfter(old) == true
        if (!st.togetherDone.all(::keep)) st = st.copy(togetherDone = st.togetherDone.filter(::keep))
        return Taken(st, lines)
    }

    private fun refused(a: TogetherAsk, why: String?): String = "Social Link could not ${if (a.what == "untick") "reopen" else "tick"} ${a.title.ifEmpty { "a reminder" }}" + when (why) {
        "moved" -> ": it has another date now."
        "gone" -> ": it is no longer there."
        "ask" -> ": open it there."
        "off" -> ": it is not shared any more."
        else -> "."
    }

    private fun people(st: State, file: SocialLink): State {
        val people = file.people ?: return st // not shared: nobody is gone
        val byId = people.associateBy { it.id }
        fun now(id: String): String {
            var x = id
            val seen = HashSet<String>()
            while (x !in file.known && seen.add(x)) x = file.joined[x] ?: return if (x in file.known) x else id
            return if (x in file.known) x else id
        }
        fun ref(r: PersonRef): PersonRef = if (SampleLink.owns(r.id)) r else now(r.id).let { i -> r.copy(id = i, name = byId[i]?.name ?: r.name, gone = if (i in file.known) null else true) }
        fun owner(id: String?): String? = id?.let(::now)?.takeIf { it in file.known }
        val out = st.copy(
            tasks = st.tasks.map { t -> if (t.people.isNullOrEmpty()) t else t.people.map(::ref).distinctBy { it.id }.let { if (it == t.people) t else t.copy(people = it) } },
            people = st.people.map { p -> owner(p.person).let { if (it == p.person) p else p.copy(person = it) } },
            groups = st.groups.map { g -> if (g.members.all { owner(it.person) == it.person }) g else g.copy(members = g.members.map { it.copy(person = owner(it.person)) }) },
        )
        return if (out == st) st else out
    }

    /** [why] null = done. */
    private class Done(val state: State, val why: String? = null)

    private fun carryOut(st: State, link: TogetherLink, file: SocialLink, r: SocialLink.Request, now: Instant, zone: ZoneId): Done = when (r.what) {
        "tick", "untick" -> tick(st, link, r, now, zone)
        "match", "unmatch" -> when {
            !link.people -> Done(st, "off")
            r.what == "unmatch" -> if (matched(st, r.of) != null && (r.person == null || matched(st, r.of) == r.person)) Done(match(st, r.of, null) ?: st) else Done(st)
            r.person == null || r.person !in file.known -> Done(st, "gone")
            // matched in Lifora meanwhile, with someone else: that stays until the person unties it
            matched(st, r.of).let { it != null && it != r.person } -> Done(st, "taken")
            else -> match(st, r.of, r.person)?.let { Done(it) } ?: Done(st, "gone")
        }
        else -> Done(st, "unknown")
    }

    private fun tick(st: State, link: TogetherLink, r: SocialLink.Request, now: Instant, zone: ZoneId): Done {
        if (!link.tasks) return Done(st, "off")
        val day = Dates.of(now.atZone(zone).toLocalDate())
        val seen = Hidden.without(LifeOnly.without(st))
        // what is not in the file does not exist for Social Link; a hidden task is not even said to be there
        val t = tasks(seen, day).find { it.id == r.of } ?: return Done(st, "gone")
        val repeats = t.recurrence != null
        val done = t.status == TaskStatus.DONE
        val next = if (r.what == "tick") {
            if (repeats && r.date != t.dueDate.orEmpty()) return Done(st, "moved")
            if (done) return Done(st)
            if (!free(t, seen)) return Done(st, "ask")
            val on = Dates.of(Instant.parse(r.at).atZone(zone).toLocalDate()).let { if (it > day) day else it }
            // its id comes from the request, so two devices that do this at the same moment add one and the same
            Engine.completeTask(t, on) { it.copy(id = "sl-" + r.id) }
        } else {
            val last = t.history.firstOrNull { it.skipped != true }
            // not done (any more): nothing to take back
            if (if (repeats) r.date == t.dueDate.orEmpty() else !done) return Done(st)
            // it names the date that was ticked; a repeating task has moved on since
            if (repeats && last?.dueDate != r.date) return Done(st, "moved")
            if ((st.tasks.first { it.id == t.id }.history.find { it.id == last?.id }?.cost ?: 0.0) != 0.0) return Done(st, "ask")
            Engine.untick(t)
        }
        return Done(LifeOnly.keep(st, st.copy(tasks = st.tasks.map { if (it.id == t.id) next else it })))
    }

    // ---- what is shown ----

    /** Social Link's reminders and events with what was ticked here and is not answered yet. */
    fun shown(file: SocialLink, st: State): SocialLink {
        val asks = st.togetherAsks.filter { it.pair == file.pair }.sortedBy { it.at }.associateBy { it.of }
        return if (asks.isEmpty()) file else file.copy(reminders = file.reminders?.map { r -> asks[r.id]?.let { r.copy(done = it.what == "tick", asked = file.pair != SampleLink.PAIR) } ?: r })
    }

    /** Ticks a reminder of Social Link, or takes the tick back. A tick it has not heard of yet simply goes away. */
    fun ask(st: State, r: SocialLink.Plan, done: Boolean, now: Instant = Instant.now(), id: String = Ids.uid()): State {
        val pair = if (SampleLink.owns(r.id)) SampleLink.PAIR else (link(st) ?: return st).id
        val rest = st.togetherAsks.filter { !(it.pair == pair && it.of == r.id) }
        if (rest.size < st.togetherAsks.size) return st.copy(togetherAsks = rest)
        return st.copy(togetherAsks = rest + TogetherAsk(id, pair, stamp(now), if (done) "tick" else "untick", r.id, r.date, cut(r.title)))
    }

    /** Who has a birthday from [from] to [to], the first one first. Someone born on 29 February has it on 1 March in other years, as in Social Link. */
    fun birthdays(file: SocialLink, from: String, to: String): List<SocialLink.Birthday> = file.people.orEmpty().flatMap { p ->
        val b = p.birthday ?: return@flatMap emptyList()
        val md = b.takeLast(5)
        val born = if (b.startsWith("--")) null else b.take(4).toInt()
        (from.take(4).toInt()..to.take(4).toInt()).mapNotNull { y ->
            val d = if (md == "02-29" && Dates.daysInMonth(y, 2) == 28) "$y-03-01" else "$y-$md"
            if (d < from || d > to || born != null && y < born) null else SocialLink.Birthday(p, d, born?.let { y - it }?.takeIf { it in 1..130 })
        }
    }.sortedWith(compareBy({ it.date }, { it.person.name.lowercase() }))

    // ---- starting and ending ----

    fun end(st: State): State = st.copy(together = st.together.map { it.copy(ending = true) }, togetherAsks = emptyList())

    /** "Remove what came from Social Link": its people at tasks, in Money owed and on trips. The entries themselves stay. */
    fun forget(all: State): State = Bin.along(all) { st -> st.copy(
        tasks = st.tasks.map { if (it.people == null) it else it.copy(people = null) },
        people = st.people.map { if (it.person == null) it else it.copy(person = null) },
        groups = st.groups.map { g -> if (g.members.all { it.person == null }) g else g.copy(members = g.members.map { it.copy(person = null) }) },
    ) }

    /** The connection belongs to this data in this Drive, so it is not part of a backup file. */
    fun withoutLink(raw: JsonObject): JsonObject = JsonObject(raw - setOf("together", "togetherAsks", "togetherDone"))
}
