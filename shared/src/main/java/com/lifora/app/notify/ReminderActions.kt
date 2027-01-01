package com.lifora.app.notify

import com.lifora.app.domain.Bills
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Habits
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.model.ItemRef
import com.lifora.app.model.State
import com.lifora.app.model.SubStatus
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.notify.Reminders.Kind
import com.lifora.app.notify.Reminders.Reminder
import java.time.LocalDate
import java.time.ZoneId

/**
 * The two buttons of a reminder on a phone. The first does what the tick in Lifora does (Done, Paid, Received). Snooze shows the same reminder
 * once more a little later, on this device only; the task itself stays as it is. A reminder can lie there for days, so each button first looks
 * whether the reminder still holds: a second tap, or one on an old reminder, must never tick the next date of something that repeats.
 */
object ReminderActions {
    /** What a button did, in words, and how to take it back. */
    class Did(val text: String, val undo: (State) -> State)

    /** The first button's word, or null when there is nothing one tap could finish (a service needs its cost, a budget only wants to be seen). */
    fun doneLabel(st: State, kind: String, id: String, key: String): String? = when (kind) {
        "habit" -> "Done"
        "task" -> if (key.startsWith("n:waiting:")) null else "Done"
        "subscription" -> st.subscriptions.find { it.id == id }?.let { if (it.status == SubStatus.TRIAL) "Keep" else if (it.autopay == true) null else "Paid" }
        "income" -> "Received"
        else -> null
    }

    /** Minutes until a snoozed reminder comes again; null when it cannot be snoozed (summaries). */
    fun snoozeMin(r: Reminder): Int? = when {
        r.item == null -> null
        r.kind == Kind.START -> 10
        r.kind == Kind.DAY -> 60
        else -> null
    }

    fun snoozeLabel(minutes: Int): String = if (minutes >= 60) "Snooze ${minutes / 60} hour" else "Snooze $minutes min"

    private fun startOf(r: Reminder): Int? = (r.first ?: r.key).substringAfterLast(':').toIntOrNull()

    /** Whether what [r] says is still so. [sameTime]: a task moved to another time of the same day counts as changed. */
    fun holds(st: State, r: Reminder, sameTime: Boolean = true): Boolean {
        val item = r.item ?: return false
        if (r.day.isEmpty()) return false
        if (r.kind != Kind.START) return Engine.generateNotifications(st.copy(notifications = emptyList()), r.day).any { "n:${it.key}" == (r.first ?: r.key) }
        return CalendarRules.buildEvents(st, r.day, r.day, r.day).any { it.kind == item.kind && it.refId == item.id && !it.done && (!sameTime || it.start == startOf(r)) }
    }

    /** Whether what a reminder was about is no longer there: deleted here or on another device, or hidden ([st] is what may be seen). Done or moved is not gone. */
    fun gone(st: State, item: ItemRef): Boolean = when (item.kind) {
        "task" -> st.tasks.none { it.id == item.id }
        "habit" -> st.habits.none { it.id == item.id }
        "subscription" -> st.subscriptions.none { it.id == item.id }
        "income" -> st.incomes.none { it.id == item.id }
        "maintenance" -> st.schedules.none { it.id == item.id }
        "renewal" -> st.renewals.none { it.id == item.id }
        "warranty" -> st.assets.none { it.id == item.id }
        "budget" -> st.budgets.none { it.id == item.id }
        else -> false
    }

    /** [st] after the first button of [r] on [ref], and what to say; null when [r] no longer holds. */
    fun done(st: State, r: Reminder, ref: String = Dates.today()): Pair<State, Did>? {
        val item = r.item ?: return null
        if (doneLabel(st, item.kind, item.id, r.first ?: r.key) == null || !holds(st, r, sameTime = false)) return null
        when (item.kind) {
            "task" -> {
                val old = st.tasks.find { it.id == item.id && it.status == TaskStatus.ACTIVE } ?: return null
                fun put(s: State, t: Task) = s.copy(tasks = s.tasks.map { if (it.id == t.id) t else it })
                return put(st, Engine.completeTask(if (r.kind == Kind.START) onDay(old, r.day) else old, ref)) to Did("${old.title} done") { put(it, old) }
            }
            "habit" -> {
                val old = st.habits.find { it.id == item.id } ?: return null
                val new = Habits.checkIn(old, r.day)
                val said = if (Habits.doneOn(new, r.day)) "${old.name} done" else "${old.name}: ${Habits.countOn(new, r.day)} of ${old.target}"
                return st.copy(habits = st.habits.map { if (it.id == old.id) new else it }) to Did(said) { s -> s.copy(habits = s.habits.map { if (it.id == old.id) old else it }) }
            }
            "subscription" -> {
                val old = st.subscriptions.find { it.id == item.id } ?: return null
                return Bills.pay(st, old.id, ref) to Did("${old.name} ${if (old.status == SubStatus.TRIAL) "kept" else "paid"}") { Bills.unpay(it, old) }
            }
            "income" -> {
                val old = st.incomes.find { it.id == item.id } ?: return null
                return st.copy(incomes = st.incomes.map { if (it.id == old.id) Finance.receiveIncome(old, ref) else it }) to
                    Did("${old.name} received") { s -> s.copy(incomes = s.incomes.map { if (it.id == old.id) old else it }) }
            }
        }
        return null
    }

    /** A repeating task that is still open from days before, brought to the day the reminder was about: "Done" means that day, not the first one missed. */
    private fun onDay(t: Task, day: String): Task {
        val due = t.dueDate
        if (t.recurrence == null || due == null || due >= day) return t
        return t.copy(dueDate = day, deadline = t.deadline?.let { Engine.shiftStamp(it, Dates.diffDays(due, day)) })
    }

    /** Remembers to show [r] again; the caller then sets its alarms again ([coming]). */
    fun snooze(log: ReminderLog, r: Reminder, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()) {
        val at = now + (snoozeMin(r) ?: return) * 60_000L
        val first = r.first ?: r.key
        val start = startOf(r)
        val body = if (r.kind != Kind.START || start == null || at < Reminders.momentOf(LocalDate.parse(r.day), start, zone)) r.body
        else Reminders.startText(r.item?.kind == "habit", true, ScheduleRules.niceTime(ScheduleRules.fromMin(start)))
        log.snoozed = log.snoozed.filter { (it.first ?: it.key) != first } + r.copy(key = "again:$at:$first", first = first, atMs = at, body = body, alsoMark = emptyList())
    }

    /** What the phone has to show from now on: the reminders by the rules ([Reminders.compute]) and those snoozed here, soonest first. */
    fun coming(st: State, now: Long, log: ReminderLog, days: Int = 2, google: ((taskId: String, day: LocalDate, start: Int, atMs: Long) -> Boolean)? = null): List<Reminder> {
        val fired = log.firedKeys(now)
        val was = log.snoozed
        val again = was.filter { it.key !in fired && it.atMs > now - LATE_MS && holds(st, it) }
        if (again.size != was.size) log.snoozed = again
        return (Reminders.compute(st, now, fired, days = days, google = google) + again.map { it.copy(atMs = maxOf(it.atMs, now + Reminders.SOON_MS)) }).sortedBy { it.atMs }
    }

    /** A snoozed reminder whose time went by while the phone was off still comes within this time. */
    private const val LATE_MS = 3 * 60 * 60_000L
}
