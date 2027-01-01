package com.lifora.app.domain

import com.lifora.app.model.Anchor
import com.lifora.app.model.GoogleCalendar
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.TimeUnit
import com.lifora.app.notify.Reminders
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.security.MessageDigest

/** What Lifora shows in Google Calendar: the same things as its own calendar, in Google's words. No network here ([com.lifora.app.data.CalendarSync]). */
object CalendarOut {
    const val NAME = "Lifora"
    const val ABOUT = "Made by the Lifora app. A new event made here is offered in Lifora as a task. Changes to the events Lifora made are not taken over. To remove it: Lifora, Settings, Google Calendar."

    /** Lifora's marks on an event: what it stands for, and a fingerprint of what was written. */
    const val KEY = "lifora"
    const val VERSION = "liforaVersion"

    /** Overdue things older than this are left out. */
    private const val PAST_DAYS = 30

    /** @property id made from [key], so every device gives the same thing the same id and it can never be there twice */
    data class Event(val key: String, val id: String, val title: String, val date: String, val time: String?, val body: JsonObject) {
        val version: String get() = ((body["extendedProperties"] as JsonObject)["private"] as JsonObject).getValue(VERSION).let { (it as JsonPrimitive).content }
    }

    /** Everything that belongs in [cal], by date. [st] must be without hidden things ([Hidden.without]). */
    fun events(st: State, cal: GoogleCalendar, ref: String = Dates.today()): List<Event> {
        val out = ArrayList<Event>()
        val oldest = Dates.addDays(ref, -PAST_DAYS)
        val paused = ScheduleRules.pausedPlanIds(st)
        val usual = st.settings.defaultDurationMin ?: ScheduleRules.DEFAULT_DURATION
        for (t in st.tasks) {
            val date = t.dueDate
            if (t.status != TaskStatus.ACTIVE || t.someday == true || t.planId in paused || !isDate(date)) continue
            // sample data is not the person's; what once came from Google Calendar is there already
            if (t.sample == true || t.source == "google") continue
            val time = t.dueTime?.takeIf { TIME.matches(it) }
            if (time == null && !cal.days) continue
            val repeat = t.recurrence?.takeIf { it.anchor == Anchor.SCHEDULE }?.let { rule(date!!, it) }
            if (date!! < oldest && repeat == null) continue
            out += event("task:${t.id}", t.title, date, time, maxOf(15, t.durationMin ?: usual), repeat, cal.zone, t.notes, if (cal.remind) st.settings.leadMin ?: Reminders.LEAD_MIN else null,
                t.skips?.keys.orEmpty().filter { isDate(it) && it > date }.sorted())
        }
        // only tasks say that they are samples; while there are some, the bills beside them are samples too
        if (cal.bills && st.tasks.none { it.sample == true }) {
            fun day(key: String, title: String, date: String?, repeat: String? = null) {
                if (isDate(date) && (date!! >= oldest || repeat != null)) out += event(key, title, date, null, 0, repeat, cal.zone, null)
            }
            for (s in st.subscriptions) {
                val due = Engine.subDue(s) ?: continue
                if (s.isExpense && s.cycleUnit == TimeUnit.DAY && s.cycleEvery < 7) continue // milk every morning would fill every day
                if (!Engine.runsOn(s, due)) continue
                if (s.status == "trial") day("subscription:${s.id}", "${s.name} trial ends", due)
                else day("subscription:${s.id}", if (s.isExpense) "${s.name} due" else "${s.name} renews", due,
                    if (isDate(due)) rule(due, Recurrence(s.cycleEvery, s.cycleUnit, anchorDay = s.anchorDay), s.ends) else null)
            }
            val assets = st.assets.associateBy { it.id }
            for (s in st.schedules) day("maintenance:${s.id}", listOfNotNull(s.title, assets[s.assetId]?.name).joinToString(", "), Engine.maintInfo(s, assets[s.assetId], ref).effectiveDate)
            for (a in st.assets) if (a.id !in st.settings.dismissedWarranty) day("warranty:${a.id}", "${a.name} warranty ends", a.warrantyUntil)
            for (r in st.renewals) if (r.notRenewing != true && !r.id.startsWith("warranty-")) day("renewal:${r.id}", "${r.title} expires", r.expires)
        }
        return out.sortedWith(compareBy({ it.date }, { it.time.orEmpty() }, { it.title }))
    }

    private val DATE = Regex("\\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])")
    private val TIME = Regex("([01]\\d|2[0-3]):[0-5]\\d")
    private fun isDate(d: String?) = d != null && DATE.matches(d)

    private fun event(key: String, title: String, date: String, time: String?, minutes: Int, repeat: String?, zone: String, notes: String?, remind: Int? = null, without: List<String> = emptyList()): Event {
        val plain = buildJsonObject {
            put("summary", title.trim().ifEmpty { "(No title)" }.take(1000))
            put("description", notes.orEmpty().take(8000)) // Google's limit is 8192
            put("status", "confirmed")
            if (time == null) {
                putJsonObject("start") { put("date", date) }
                putJsonObject("end") { put("date", Dates.addDays(date, 1)) }
                put("transparency", "transparent") // a thing to do some time that day does not make the day busy
            } else {
                val from = ScheduleRules.toMin(time)
                val to = minOf(24 * 60, from + minutes) // like Lifora's own calendar: a task ends with its day
                putJsonObject("start") { put("dateTime", "${date}T$time:00"); put("timeZone", zone) }
                putJsonObject("end") { put("dateTime", if (to == 24 * 60) "${Dates.addDays(date, 1)}T00:00:00" else "${date}T${ScheduleRules.fromMin(to)}:00"); put("timeZone", zone) }
            }
            if (repeat != null) putJsonArray("recurrence") {
                add(repeat)
                // the dates taken out of the repeat, said the same way as the start
                if (without.isNotEmpty()) add(
                    if (time == null) "EXDATE;VALUE=DATE:" + without.joinToString(",") { it.replace("-", "") }
                    else "EXDATE;TZID=$zone:" + without.joinToString(",") { it.replace("-", "") + "T" + time.replace(":", "") + "00" },
                )
            }
            // never the calendar's own reminders: they would come on top. Google cannot remind on the day of something without a time (only before its midnight), so that stays with Lifora
            putJsonObject("reminders") {
                put("useDefault", false)
                // as in Lifora: not before the day itself
                if (remind != null && time != null) putJsonArray("overrides") { addJsonObject { put("method", "popup"); put("minutes", remind.coerceIn(0, ScheduleRules.toMin(time))) } }
            }
        }
        val marks = buildJsonObject { putJsonObject("private") { put(KEY, key.take(500)); put(VERSION, hash(plain.toString()).take(16)) } }
        return Event(key, idOf(key), title, date, time, JsonObject(plain + ("extendedProperties" to marks)))
    }

    /** The id in Google of the event that stands for [key]. */
    fun idOf(key: String) = "lifora" + hash(key).take(32)

    internal fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    private val DAYS = listOf("SU", "MO", "TU", "WE", "TH", "FR", "SA")

    /** The repeat in the calendar standard's words (RFC 5545), on the same days as [ScheduleRules.stepRecurrence]. Null when it cannot be said; then only the next one is shown. */
    internal fun rule(start: String, r: Recurrence, ends: String? = null): String? {
        if (r.every < 1) return null
        val (_, month, day) = Dates.parse(start)
        val anchor = r.anchorDay ?: day
        val step = if (r.every > 1) ";INTERVAL=${r.every}" else ""
        /** The 31st is the last day in shorter months, as in Lifora; the standard alone would skip those months. */
        fun onDay() = if (anchor > 28) ";BYMONTHDAY=${(28..anchor).joinToString(",")};BYSETPOS=-1" else if (anchor != day) ";BYMONTHDAY=$anchor" else ""
        val f = when {
            !r.weekdays.isNullOrEmpty() && r.unit == TimeUnit.DAY -> if (r.every > 1) return null else "WEEKLY;BYDAY=" + r.weekdays.filter { it in 0..6 }.joinToString(",") { DAYS[it] }
            r.unit == TimeUnit.DAY -> "DAILY$step"
            r.unit == TimeUnit.WEEK -> "WEEKLY$step"
            r.unit == TimeUnit.MONTH -> "MONTHLY$step${onDay()}"
            r.unit == TimeUnit.YEAR -> "YEARLY$step" + onDay().let { if (it.isEmpty()) "" else ";BYMONTH=$month$it" }
            else -> return null
        }
        return "RRULE:FREQ=$f" + if (isDate(ends)) ";UNTIL=${ends!!.replace("-", "")}" else ""
    }
}
