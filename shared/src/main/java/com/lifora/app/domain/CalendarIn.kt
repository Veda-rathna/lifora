package com.lifora.app.domain

import com.lifora.app.core.LiforaJson
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TimeUnit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * The other way round from [CalendarOut]: events that somebody else put into the Lifora calendar, such as the person or an assistant like Claude Duet.
 * They are only offered; one becomes a task when the person says so. No network here ([com.lifora.app.data.CalendarSync]).
 */
object CalendarIn {
    /**
     * @property id the event's id in Google
     * @property taskId the id its task gets, see [CalendarIn.taskId]
     * @property minutes null for a thing without a time
     * @property odd a task cannot say the same (guests, files, several days, an unusual repeat): it can only stay in Google
     */
    data class Offer(val id: String, val taskId: String, val title: String, val date: String, val time: String?, val minutes: Int?, val repeat: Recurrence?, val notes: String?, val odd: Boolean = false)

    /** How the ids of such tasks begin; StateMerge knows it. */
    const val TASK = "calendar-"

    /** Made from the event and what it says, so two devices that take it over make one task, and an event that was changed since is a new one. */
    fun taskId(e: JsonObject): String =
        TASK + CalendarOut.hash(listOf("id", "summary", "description", "location", "hangoutLink", "start", "end", "recurrence", "attendees", "attachments", "conferenceData").joinToString("\n") { k ->
            (e[k] as? JsonObject)?.let { o -> listOf("date", "dateTime", "timeZone").joinToString(" ") { o.text(it).orEmpty() } } ?: e[k]?.toString().orEmpty()
        }).take(32)

    /** What can still be offered: not taken over, not declined, and the calendar is in use. */
    fun open(all: List<Offer>, st: State): List<Offer> {
        val cal = st.googleCalendars.filter { it.remove != true }.minByOrNull { it.id }?.takeIf { it.running } ?: return emptyList()
        val tasks = st.tasks.mapTo(HashSet()) { it.id }
        return all.filter { it.taskId !in tasks && it.id !in cal.left.orEmpty() }
    }

    /** The offers as tasks in the data. One that cannot be a task, or is there already, changes nothing. */
    fun take(st: State, offers: List<Offer>, ref: String = Dates.today()): State {
        val tasks = st.tasks.mapTo(HashSet()) { it.id }
        val new = offers.filter { !it.odd && tasks.add(it.taskId) }.map {
            Task(id = it.taskId, title = it.title, notes = it.notes, dueDate = it.date, dueTime = it.time, durationMin = it.minutes, recurrence = it.repeat, reminders = st.settings.taskReminders, createdAt = ref).let { t -> t.copy(source = print(t)) }
        }
        return if (new.isEmpty()) st else st.copy(tasks = st.tasks + new)
    }

    /** What the task was when it was taken over, kept in [Task.source]. */
    private fun print(t: Task) = TASK + CalendarOut.hash(listOf(t.title, t.notes, t.dueDate, t.dueTime, t.durationMin, t.recurrence?.let { "${it.every} ${it.unit} ${it.weekdays}" }, t.reminders).joinToString("\n")).take(16)

    /** Whether nobody changed this task since it was taken over. */
    fun untouched(e: JsonElement): Boolean = runCatching {
        val t = LiforaJson.decodeFromJsonElement(Task.serializer(), e)
        t.source == print(t) && t == Task(id = t.id, title = t.title, notes = t.notes, dueDate = t.dueDate, dueTime = t.dueTime, durationMin = t.durationMin, recurrence = t.recurrence, reminders = t.reminders, createdAt = t.createdAt, source = t.source)
    }.getOrDefault(false)

    /** One event of Google as an offer, with its times in [zone]. Null for what is over, or what this does not understand. */
    fun read(e: JsonObject, zone: String, ref: String = Dates.today()): Offer? = try { offer(e, ZoneId.of(zone), ref) } catch (_: Exception) { null }

    private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull

    private fun offer(e: JsonObject, zone: ZoneId, ref: String): Offer? {
        val id = e.text("id")?.ifEmpty { null } ?: return null
        val start = e["start"] as? JsonObject ?: return null
        var date: String; var time: String? = null; var minutes: Int? = null
        // the event's last day, for one that goes over several
        val last: String
        val from = start.text("dateTime")
        if (from == null) {
            date = start.text("date")?.takeIf { DATE.matches(it) } ?: return null
            last = (e["end"] as? JsonObject)?.text("date")?.takeIf { DATE.matches(it) && it > date }?.let { Dates.addDays(it, -1) } ?: date
        } else {
            val a = ms(from)
            val b = (e["end"] as? JsonObject)?.text("dateTime")?.let(::ms) ?: a
            val here = java.time.Instant.ofEpochMilli(a).atZone(zone)
            date = Dates.of(here.toLocalDate())
            val at = here.toLocalTime().let { it.hour * 60 + it.minute }
            // midnight still belongs to the day before
            last = if (b > a) Dates.of(java.time.Instant.ofEpochMilli(b - 1).atZone(zone).toLocalDate()) else date
            time = ScheduleRules.fromMin(at)
            minutes = ((b - a) / 60_000).coerceIn(15L, maxOf(15L, 24L * 60 - at)).toInt()
        }
        val rules = (e["recurrence"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        val repeat = if (rules.isEmpty()) null else repeat(rules, date)
        // a repeat follows the clock of the event's own zone
        val elsewhere = rules.isNotEmpty() && from != null && !sameClock(start.text("timeZone"), zone, ms(from))
        val odd = (rules.isNotEmpty() && repeat == null) || elsewhere || last > date || (e["attendees"] as? JsonArray).orEmpty().isNotEmpty() ||
            (e["attachments"] as? JsonArray).orEmpty().isNotEmpty() || ("conferenceData" in e && "hangoutLink" !in e)
        if (repeat != null && !odd) {
            var guard = 0
            while (date < ref && guard++ < 5000) date = ScheduleRules.stepRecurrence(date, repeat)
        } else if (rules.isEmpty() && maxOf(date, last) < ref) return null
        val title = e.text("summary")?.trim()?.take(500)?.ifEmpty { null } ?: "(No title)"
        return Offer(id, taskId(e), title, date, time, minutes, repeat, listOfNotNull(e.text("description")?.let(::plain), e.text("location")?.trim(), e.text("hangoutLink")).filter { it.isNotEmpty() }.joinToString("\n").ifEmpty { null }, odd)
    }

    private fun ms(s: String): Long = OffsetDateTime.parse(s).toInstant().toEpochMilli()

    /** Whether two zones show the same time through the year after [from], also under different names (Asia/Calcutta, Asia/Kolkata). */
    private fun sameClock(name: String?, zone: ZoneId, from: Long): Boolean {
        val other = ZoneId.of(name ?: return false)
        return (0..12).all { i -> java.time.Instant.ofEpochMilli(from + i * 30L * 86_400_000).let { it.atZone(other).toLocalDateTime() == it.atZone(zone).toLocalDateTime() } }
    }

    private val DATE = Regex("\\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])")
    private val DAYS = listOf("SU", "MO", "TU", "WE", "TH", "FR", "SA")

    /** The calendar standard's words (RFC 5545) as Lifora repeats things. Null for everything it would not repeat on exactly the same days, such as one with an end. */
    internal fun repeat(rules: List<String>, start: String): Recurrence? {
        val rule = rules.singleOrNull()?.takeIf { it.startsWith("RRULE:") } ?: return null
        val p = rule.removePrefix("RRULE:").split(';').filter { it.isNotEmpty() }.associate { it.substringBefore('=') to it.substringAfter('=') }
        val every = (p["INTERVAL"] ?: "1").toIntOrNull()?.takeIf { it in 1..999 } ?: return null
        val rest = p.keys - setOf("FREQ", "INTERVAL", "WKST")
        val (_, month, day) = Dates.parse(start)
        return when (p["FREQ"]) {
            "DAILY" -> if (rest.isEmpty()) Recurrence(every, TimeUnit.DAY) else null
            "WEEKLY" -> {
                val days = p["BYDAY"]?.split(',')?.map { DAYS.indexOf(it) } ?: listOf(Dates.weekday(start))
                when {
                    (rest - "BYDAY").isNotEmpty() || Dates.weekday(start) !in days || -1 in days -> null
                    days.size == 1 -> Recurrence(every, TimeUnit.WEEK)
                    every == 1 -> Recurrence(1, TimeUnit.DAY, weekdays = days.distinct().sorted())
                    else -> null
                }
            }
            // the standard leaves out a month without a 31st, Lifora takes its last day
            "MONTHLY" -> if (day <= 28 && (rest.isEmpty() || rest == setOf("BYMONTHDAY") && p["BYMONTHDAY"] == "$day")) Recurrence(every, TimeUnit.MONTH) else null
            "YEARLY" -> if (rest.isEmpty() && !(month == 2 && day == 29)) Recurrence(every, TimeUnit.YEAR) else null
            else -> null
        }
    }

    /** Google keeps notes as a little HTML. */
    private fun plain(s: String): String = s.replace(Regex("(?i)<br\\s*/?>|</p>|</li>"), "\n").replace(Regex("</?[a-zA-Z][^>]*>"), "")
        .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&").trim().take(8000)
}
