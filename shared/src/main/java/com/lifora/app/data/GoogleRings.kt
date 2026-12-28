package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import com.lifora.app.domain.CalendarOut
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.model.State
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.googleCalendarHere
import com.lifora.app.platform.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Which reminders the person gets from Google Calendar on this device, so that Lifora leaves out the same ones.
 *
 * A reminder that comes twice is a nuisance, one that never comes is a missed appointment. So Lifora is quiet only about an event that this device has seen in Google
 * exactly as it should be now, and early enough for Google to pass it on. Everything else (just changed, offline, waiting for a yes, paused, no permission) it reminds of itself.
 */
class GoogleRings(private val context: PlatformContext) {
    /** What time it is; a test sets its own, like Dates.clock. */
    internal var clock: () -> Long = { System.currentTimeMillis() }

    /** @property calendar the calendar [events] are in: key to version ([CalendarOut.Event]) and since when they are there */
    @Serializable private data class Held(val calendar: String = "", val events: Map<String, Since> = emptyMap())
    @Serializable private data class Since(val version: String, val at: Long)

    private val prefs = context.prefs("lifora.calendar")
    private fun held(): Held = prefs.getString("held", null)?.let { runCatching { LiforaJson.decodeFromString(Held.serializer(), it) }.getOrNull() } ?: Held()

    private val _changes = MutableStateFlow(0)
    /** Goes up when the reminders have to be worked out again although the data is the same. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    /** Google's reminders arrive on this device, so Lifora leaves them out. Until the person says so: where the Google Calendar app is. */
    var here: Boolean
        get() = if (prefs.contains("here")) prefs.getBoolean("here", false) else googleCalendarHere(context)
        set(v) { prefs.edit().putBoolean("here", v).apply(); _changes.value++ }

    /** What Google holds now of [calendar]: key to version, only what is as it should be. */
    fun holds(calendar: String, events: Map<String, String>, now: Long = clock()) {
        val was = held()
        val next = Held(calendar, events.mapValues { (k, v) -> was.events[k]?.takeIf { was.calendar == calendar && it.version == v } ?: Since(v, now) })
        if (next == was) return
        prefs.edit().putString("held", LiforaJson.encodeToString(Held.serializer(), next)).apply()
        _changes.value++
    }

    fun clear() { prefs.edit().clear().apply(); _changes.value++ }

    /** Whether Google reminds of a task on a day, at a minute of it, with the reminder due at a moment (ms). Null when Lifora does all of it here. */
    fun of(st: State, zone: ZoneId): ((taskId: String, day: LocalDate, start: Int, atMs: Long) -> Boolean)? {
        val cal = CalendarSync.active(st) ?: return null
        if (!cal.remind || !here) return null
        val held = held()
        if (held.calendar != cal.id || held.events.isEmpty()) return null
        val there = runCatching { ZoneId.of(cal.zone) }.getOrNull() ?: return null
        return fun(id, day, start, atMs): Boolean {
            val since = held.events["task:$id"] ?: return false
            if (since.at + ON_ITS_WAY_MS > atMs) return false
            val e = CalendarOut.events(st.copy(tasks = st.tasks.filter { it.id == id }), cal.copy(bills = false), day.toString()).singleOrNull() ?: return false
            val date = LocalDate.parse(e.date)
            return e.version == since.version && e.time == ScheduleRules.fromMin(start) && (day == date || "recurrence" in e.body && day > date) &&
                moment(day, start, zone) == moment(day, start, there)
        }
    }

    private fun moment(day: LocalDate, minute: Int, zone: ZoneId) = LocalDateTime.of(day, LocalTime.MIDNIGHT).plusMinutes(minute.toLong()).atZone(zone).toInstant()

    private companion object {
        /** A new event needs a while from Google to its app on the phone; what was written later than this before its reminder is reminded of here. */
        const val ON_ITS_WAY_MS = 5 * 60_000L
    }
}
