package com.lifora.app.notify

import com.lifora.app.domain.Edition
import com.lifora.app.domain.money
import com.lifora.app.domain.Brief
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Insights
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.model.ItemRef
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Which reminders are due, and when, worked out on the phone. The rules are the ones the web server uses to send
 * web push (api/_lib/notify.ts `duePushes`), turned from "what is due right now" into "when will each one fire":
 *
 *  1. timed tasks and habits: from `leadMin` before the start until 10 minutes after it;
 *  2. the morning brief: from the brief time for 4 hours;
 *  3. day reminders (`Engine.generateNotifications`: due, overdue, bills, renewals, service, budgets, backup): from the
 *     brief time (8:00 without a brief) until the day ends, at most 3 shown (2 and "N more reminders" when there are more);
 *  4. the evening nudge: from its time for 3 hours, only when something is left;
 *  5. the month review on the 1st: from the brief time (9:00 without one) for 4 hours.
 *
 * In the quiet hours ([Quiet]) nothing comes: what is still worth saying afterwards waits until they end. Two things pass, because the person chose the
 * time: a summary set to a time inside them, and tasks and habits with a time, unless Settings says otherwise.
 *
 * Every reminder has the same `key` the server records in push_log. A key that has already fired is not scheduled again
 * ([ReminderLog] keeps them on the device). Pure Kotlin: no Android classes, so the rules are unit-tested.
 */
object Reminders {
    /** What the person can keep Lifora from reminding of ([com.lifora.app.model.Settings.quiet]); the briefs have switches of their own. */
    enum class About(private val called: String, val desc: String? = null) {
        TIMED("Tasks with a time", "Shortly before they start"),
        HABITS("Habits with a time"),
        TASKS("Due and overdue tasks", "Once, in the morning"),
        BILLS("Bills and income"),
        RENEWALS("Renewals, services and warranties"),
        BUDGETS("Budgets"),
        BACKUP("Backups");

        /** In the app Money a task is a bill that comes once. */
        val label get() = if (this == TASKS && Edition.money) "Bills that come once" else called

        companion object {
            val shown get() = if (Edition.money) listOf(TASKS, BILLS, BUDGETS, BACKUP) else entries - setOf(BILLS, BUDGETS)
            fun of(kind: String) = when (kind) {
                "task" -> TASKS
                "maintenance", "warranty", "renewal" -> RENEWALS
                "budget" -> BUDGETS
                "backup" -> BACKUP
                else -> BILLS
            }
        }
    }

    enum class Kind { START, BRIEF, DAY, MORE, EVENING, MONTH }

    /**
     * One notification to show at [atMs]. [url] is the web app's link (`/?tab=tasks&focus=ID`) the tap opens.
     * [alsoMark] are keys that count as shown when this one fires (day reminders the brief already covers).
     * @property item what it is about ("habit" too), null for summaries; [day] is the day it was made for
     * @property done the word on its first button, null without one ([ReminderActions.doneLabel])
     * @property first the key of the reminder this one shows again after Snooze
     */
    @Serializable data class Reminder(
        val key: String,
        val kind: Kind,
        val atMs: Long,
        val title: String,
        val body: String,
        val url: String,
        val tag: String,
        val alsoMark: List<String> = emptyList(),
        val item: ItemRef? = null,
        val day: String = "",
        val done: String? = null,
        val first: String? = null,
    )

    /** The hours without reminders, in minutes of the day; [to] may be the next morning. */
    data class Quiet(val from: Int, val to: Int) {
        operator fun contains(min: Int): Boolean = (min % DAY_MIN).let { if (from < to) it in from until to else it >= from || it < to }
    }

    const val QUIET_FROM = "22:00"
    const val QUIET_TO = "07:00"

    /** Null when they are switched off, or start and end at the same time. */
    fun quietHours(s: Settings): Quiet? {
        val from = s.quietFrom ?: QUIET_FROM
        if (from.isEmpty()) return null
        return Quiet(ScheduleRules.toMin(from), ScheduleRules.toMin(s.quietTo?.takeIf { it.isNotEmpty() } ?: QUIET_TO)).takeIf { it.from != it.to }
    }

    fun momentOf(d: LocalDate, min: Int, zone: ZoneId): Long =
        LocalDateTime.of(d, LocalTime.MIDNIGHT).plusMinutes(min.toLong()).atZone(zone).toInstant().toEpochMilli()

    /** What a reminder of a task or habit with a time says. */
    fun startText(habit: Boolean, started: Boolean, clock: String): String = "${if (habit) "Habit \u00B7 " else ""}${if (started) "Started" else "Starts"} at $clock"

    /** How soon a reminder whose time has already come (inside its window) is shown. */
    const val SOON_MS = 5_000L

    /** Minutes before a task with a time, until the person picks another number. */
    const val LEAD_MIN = 15

    private const val DAY_MIN = 24 * 60

    /** The month review goes out on the 1st from the brief time (09:00 without one) for 4 hours (server `monthReportDue`). */
    fun monthReportDue(monthReport: Boolean?, briefMorning: String?, localDate: String, localMin: Int, alreadySent: Boolean): Boolean {
        if (monthReport == false || alreadySent || localDate.substring(8, 10) != "01") return false
        val at = if (!briefMorning.isNullOrEmpty()) ScheduleRules.toMin(briefMorning) else 9 * 60
        return localMin >= at && localMin < at + 240
    }

    /** Where the notification for a stored item opens, as the server builds it (`tab` in duePushes). */
    fun tabFor(kind: String): String = when (kind) {
        "task" -> "tasks"
        "backup" -> "settings"
        "maintenance", "warranty", "renewal" -> "assets"
        else -> "money"
    }

    fun zoneOf(st: State): ZoneId = try {
        st.settings.timezone?.takeIf { it.isNotBlank() }?.let { ZoneId.of(it) } ?: ZoneId.systemDefault()
    } catch (_: Exception) { ZoneId.systemDefault() }

    /**
     * Reminders that have not fired yet, soonest first, for today and the next [days] - 1 days in the person's time zone.
     * A reminder whose time has passed but whose window is still open is due [SOON_MS] after [nowMs].
     * [google]: Google Calendar reminds of this task on this device ([com.lifora.app.data.GoogleRings]), so it is left out here.
     */
    fun compute(st: State, nowMs: Long, fired: Set<String>, zone: ZoneId = zoneOf(st), days: Int = 2, google: ((taskId: String, day: LocalDate, start: Int, atMs: Long) -> Boolean)? = null): List<Reminder> {
        val s = st.settings
        val out = ArrayList<Reminder>()
        fun wanted(a: About) = s.quiet?.contains(a.name) != true
        val today = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMs), zone).toLocalDate()
        val nowIso = Instant.ofEpochMilli(nowMs).toString()
        val lead = s.leadMin ?: LEAD_MIN
        val morning = s.briefMorning ?: "07:30"
        val evening = s.briefEvening ?: ""

        val quiet = quietHours(s)
        fun at(d: LocalDate, min: Int): Long = momentOf(d, min, zone)
        fun minuteOf(ms: Long): Int = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), zone).let { it.hour * 60 + it.minute }
        /** When something whose window is [from, to) minutes of day d goes off, not in [silent] hours; null when the window is over. */
        fun fireAt(d: LocalDate, from: Int, to: Int, silent: Quiet?): Long? {
            if (nowMs >= at(d, to)) return null
            val t = maxOf(at(d, from), nowMs + SOON_MS)
            if (silent == null || minuteOf(t) !in silent) return t
            val on = LocalDateTime.ofInstant(Instant.ofEpochMilli(t), zone).toLocalDate()
            val over = at(on, silent.to).let { if (it > t) it else at(on.plusDays(1), silent.to) }
            return over.takeIf { it < at(d, to) }
        }
        /** A summary comes at the time the person chose, also in the quiet hours; one that is late (the computer was off) keeps to them. */
        fun forSummary(min: Int) = quiet?.takeIf { min !in it }

        for (i in 0 until days) {
            val d = today.plusDays(i.toLong())
            val ref = d.toString()

            // 1. timed tasks and habits, shortly before they start
            for (e in CalendarRules.buildEvents(st, ref, ref, ref)) {
                val start = e.start ?: continue
                if ((e.kind != "task" && e.kind != "habit") || e.done || !wanted(if (e.kind == "habit") About.HABITS else About.TIMED)) continue
                val key = "start:${e.refId}:$ref:$start"
                if (key in fired) continue
                val from = maxOf(0, start - lead)
                val t = fireAt(d, from, start + 10, quiet.takeIf { s.quietTimed == true }) ?: continue
                if (e.kind == "task" && google != null && google(e.refId, d, start, at(d, from))) continue
                val clock = ScheduleRules.niceTime(ScheduleRules.fromMin(start))
                out += Reminder(
                    key, Kind.START, t, e.title,
                    startText(e.kind == "habit", t >= at(d, start), clock),
                    if (e.kind == "habit") "/?tab=track&focus=${e.refId}" else "/?tab=calendar", "start:${e.refId}",
                    item = ItemRef(e.kind, e.refId), day = ref, done = ReminderActions.doneLabel(st, e.kind, e.refId, key),
                )
            }

            // 2. morning brief
            var brief: Reminder? = null
            if (morning.isNotEmpty() && "brief:$ref" !in fired) {
                val m = ScheduleRules.toMin(morning)
                fireAt(d, m, m + 240, forSummary(m))?.let { t ->
                    val txt = Brief.briefText(Brief.dailyBrief(st, ref), "morning", minuteOf(t), s.money, s.briefMoney != false)
                    if (txt != null) brief = Reminder("brief:$ref", Kind.BRIEF, t, txt.title, txt.body, "/?view=today", "brief")
                }
            }

            // 3. day reminders, from the brief time until the day ends
            val wish = if (morning.isNotEmpty()) ScheduleRules.toMin(morning) else 8 * 60
            // quiet hours that end only tomorrow leave nothing of today
            val dayStart = if (quiet == null || wish !in quiet) wish else if (quiet.to > wish) quiet.to else DAY_MIN
            val dayAt = if (dayStart < DAY_MIN) fireAt(d, dayStart, DAY_MIN, quiet) else null
            val dayReminders = ArrayList<Reminder>()
            if (dayAt != null) {
                val fresh = Engine.generateNotifications(st.copy(notifications = emptyList()), ref, nowIso).filter { "n:${it.key}" !in fired && wanted(About.of(it.ref.kind)) }
                val b = brief
                val briefCovers = b != null && b.atMs >= dayAt
                val show = if (briefCovers) emptyList() else fresh.take(if (fresh.size > 3) 2 else 3)
                for (n in show) dayReminders += Reminder("n:${n.key}", Kind.DAY, dayAt, n.title, s.money.inSentence(n.body), "/?tab=${tabFor(n.ref.kind)}&focus=${n.ref.id}", n.key,
                    item = n.ref, day = ref, done = ReminderActions.doneLabel(st, n.ref.kind, n.ref.id, "n:${n.key}"))
                val rest = fresh.drop(show.size)
                if (briefCovers && b != null) brief = b.copy(alsoMark = rest.map { "n:${it.key}" })
                else if (rest.isNotEmpty() && !briefCovers) {
                    dayReminders += Reminder(
                        "more:$ref:$dayStart", Kind.MORE, dayAt, "${rest.size} more reminder${if (rest.size > 1) "s" else ""}",
                        rest.take(3).joinToString(", ") { it.title }, "/?tab=notifications", "more", alsoMark = rest.map { "n:${it.key}" },
                    )
                }
            }
            brief?.let { out += it }
            out += dayReminders

            // 4. evening nudge
            if (evening.isNotEmpty() && "eve:$ref" !in fired) {
                val m = ScheduleRules.toMin(evening)
                fireAt(d, m, m + 180, forSummary(m))?.let { t ->
                    Brief.briefText(Brief.dailyBrief(st, ref), "evening", minuteOf(t), s.money)?.let {
                        out += Reminder("eve:$ref", Kind.EVENING, t, it.title, it.body, "/?tab=home", "evening")
                    }
                }
            }

            // 5. month review on the 1st
            if (ref.substring(8, 10) == "01") {
                val prev = Insights.periodRange("month", ref, -1)
                val key = "month-report-${prev.from.take(7)}"
                if (s.monthReport != false && key !in fired) {
                    val m = if (morning.isNotEmpty()) ScheduleRules.toMin(morning) else 9 * 60
                    fireAt(d, m, m + 240, forSummary(m))?.let { t ->
                        val r = Insights.insights(st, prev.from, prev.to, ref)
                        val h = Math.round(r.focusMin / 6.0) / 10.0
                        val parts = mutableListOf("${r.tasks.done} task${if (r.tasks.done == 1) "" else "s"} done")
                        if (r.tasks.done > 0) parts += "${Math.round(r.tasks.onTime.toDouble() / r.tasks.done * 100)}% on time"
                        if (r.focusMin > 0) parts += "${if (h == Math.floor(h)) h.toLong().toString() else h.toString()} h focus"
                        out += Reminder(key, Kind.MONTH, t, "Your ${prev.label.substringBefore(' ')} in review is ready", "${parts.joinToString(", ")}. Tap to see more.", "/?tab=track&focus=insights", "month-report")
                    }
                }
            }
        }
        return out.sortedBy { it.atMs }
    }
}
