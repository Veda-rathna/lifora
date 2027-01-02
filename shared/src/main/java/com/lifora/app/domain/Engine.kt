package com.lifora.app.domain

import com.lifora.app.model.AppNotification
import com.lifora.app.model.Asset
import com.lifora.app.model.Completion
import com.lifora.app.model.ItemRef
import com.lifora.app.model.Payment
import com.lifora.app.model.Reading
import com.lifora.app.model.Renewal
import com.lifora.app.model.Schedule
import com.lifora.app.model.State
import com.lifora.app.model.SubStatus
import com.lifora.app.model.Subscription
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.floor

/** JS `String(number)` for the cases the app prints: whole numbers have no ".0". */
internal fun jsNumToString(d: Double): String =
    if (d.isFinite() && d == floor(d) && kotlin.math.abs(d) < 1e15) d.toLong().toString() else d.toString()

private val ISO_MILLIS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

/** Like JS `new Date().toISOString()`: "2026-03-04T08:00:00.000Z". */
internal fun nowIsoString(): String = ISO_MILLIS.format(Instant.now())

/** The kind of a problem a meter reading may have: 'lower' | 'jump'. */
data class ReadingCheck(val ok: Boolean, val reason: String? = null, val message: String? = null)

data class MaintInfo(
    val lastDate: String,
    val lastReading: Double?,
    val dueDate: String?,
    val dueReading: Double?,
    val currentReading: Double?,
    val remainingUnits: Double?,
    val estDate: String?,
    val effectiveDate: String?,
    /** 'overdue' | 'due' | 'soon' | 'ok' | 'none' */
    val status: String,
)

/** state: 'expired' | 'soon' | 'ok' */
data class RenewalStatus(val days: Int, val state: String)

/** One row on the dashboard. kind is an ItemKind string, status 'overdue' | 'due' | 'soon' | 'ok' | 'none'. */
data class Item(
    val key: String,
    val kind: String,
    val id: String,
    val title: String,
    val detail: String,
    val date: String?,
    val status: String,
    val snoozedUntil: String? = null,
    val priority: String? = null,
    val amount: Double? = null,
)

/** source: 'task' | 'service' | 'subscription' | 'manual' | 'repeat' | 'group' */
data class Expense(val date: String, val amount: Double, val label: String, val categoryId: String? = null, val source: String, val id: String? = null, val foreign: com.lifora.app.model.Foreign? = null)

data class Obligation(val date: String, val label: String, val amount: Double)

/**
 * Scheduling engine: the rules from PRD section 13, as pure functions. Ported from src/lib/engine.ts.
 * Functions that change a task or subscription return the changed copy; nothing is mutated.
 * Status values are the strings 'overdue', 'due', 'soon', 'ok', 'none'.
 */
object Engine {
    private fun jsRound(x: Double): Long = floor(x + 0.5).toLong()
    private fun grouped(x: Double): String = InputsParse.groupAmount(jsRound(x).toDouble())
    private fun truthy(s: String?) = !s.isNullOrEmpty()

    /** A new id (web uid()). */
    fun uid(): String = Ids.uid()

    /* ---------- Tasks ---------- */

    /**
     * Where a task stands against [ref]. [now] is the wall clock (used only to tell that a deadline time has passed today);
     * it defaults to the clock date (Dates.clock) with the real time of day.
     */
    fun taskStatus(t: Task, ref: String = Dates.today(), now: LocalDateTime = LocalDateTime.of(Dates.clock(), LocalTime.now())): String {
        if (t.status != TaskStatus.ACTIVE || t.dueDate.isNullOrEmpty()) return "none"
        val due = ScheduleRules.effectiveDue(t)!!
        val n = Dates.diffDays(ref, due)
        if (n < 0) return "overdue"
        // a deadline with a time that has passed today is overdue already
        val dl = t.deadline
        if (n == 0 && dl != null && dl.contains('T') && ref == Dates.of(now.toLocalDate())) {
            val hm = "${now.hour.toString().padStart(2, '0')}:${now.minute.toString().padStart(2, '0')}"
            if (dl.substring(11, minOf(16, dl.length)) < hm) return "overdue"
        }
        if (n == 0) return "due"
        if (n <= maxOf(3, t.reminders.maxOrNull() ?: 3)) return "soon"
        return "ok"
    }

    /**
     * Complete a task (or skip an occurrence). For recurring tasks the same row advances
     * to its next occurrence; missed occurrences are caught up to the first one on or after today.
     * [extra] can change the new history entry (cost, notes, skipped ...). Returns the changed task.
     */
    fun completeTask(t: Task, doneDate: String = Dates.today(), extra: (Completion) -> Completion = { it }): Task {
        val due = t.dueDate ?: doneDate
        var c = extra(Completion(id = uid(), dueDate = due, doneDate = doneDate))
        // a bill paid from an account takes its cost out of it
        if ((c.cost ?: 0.0) != 0.0 && c.accountId == null) c = c.copy(accountId = t.accountId)
        if (c.foreign == null && c.cost != null && c.cost == t.amount) c = c.copy(foreign = Foreigns.again(t.foreign, t.amount))
        val r = t.recurrence
        if (r == null) {
            return t.copy(status = TaskStatus.DONE, snoozedUntil = null, history = listOf(c) + t.history)
        }
        var next: String
        var missed = 0
        if (r.anchor == "completion") {
            next = ScheduleRules.stepRecurrence(doneDate, r.copy(anchorDay = null))
        } else {
            next = ScheduleRules.stepRecurrence(due, r, t.skips)
            while (next < doneDate) {
                missed++
                next = ScheduleRules.stepRecurrence(next, r, t.skips)
            }
        }
        if (missed != 0) c = c.copy(missed = missed)
        // a deadline moves with its occurrence
        val deadline = t.deadline?.let { shiftStamp(it, Dates.diffDays(due, next)) }
        val steps = t.steps?.map { it.copy(done = false) } // steps start over for the next time
        return t.copy(steps = steps ?: t.steps, dueDate = next, deadline = deadline, snoozedUntil = null, history = listOf(c) + t.history)
    }

    /** Undo the latest completion: restore the previous due date and status. Returns the changed task. */
    fun undoComplete(t: Task): Task {
        val rest = t.history.drop(1)
        // finishing a one-time task left its dates alone
        if (t.recurrence == null) return t.copy(status = TaskStatus.ACTIVE, history = rest)
        val last = t.history.firstOrNull() ?: return t
        val dl = t.deadline
        val deadline = if (dl != null && t.dueDate != null) shiftStamp(dl, Dates.diffDays(t.dueDate, last.dueDate)) else dl
        return t.copy(status = TaskStatus.ACTIVE, dueDate = last.dueDate, deadline = deadline, history = rest)
    }

    /** Takes back the last time [t] was really done, with the dates skipped since. */
    fun untick(t: Task): Task {
        var x = t
        do { val skipped = x.history.firstOrNull()?.skipped == true; x = undoComplete(x) } while (skipped && x.history.isNotEmpty())
        return x
    }

    /** Shift a 'YYYY-MM-DD' or 'YYYY-MM-DDTHH:mm' stamp by n days. */
    fun shiftStamp(s: String, n: Int): String = Dates.addDays(s.take(10), n) + s.drop(10)

    /* ---------- Assets & maintenance ---------- */

    fun latestReading(a: Asset?): Reading? {
        if (a == null || a.readings.isEmpty()) return null
        return a.readings.sortedWith { x, y -> if (x.date == y.date) x.value.compareTo(y.value) else if (x.date < y.date) -1 else 1 }.last()
    }

    /** Average units per day from readings in the last 90 days (needs 2 readings 7+ days apart). */
    fun dailyUsage(a: Asset?, ref: String = Dates.today()): Double? {
        if (a == null) return null
        val from = Dates.addDays(ref, -90)
        var rs = a.readings.filter { it.date >= from }.sortedBy { it.date }
        // Only use readings after the last meter reset.
        val resetIdx = rs.map { it.reset == true }.lastIndexOf(true)
        if (resetIdx > 0) rs = rs.drop(resetIdx)
        if (rs.size < 2) {
            val all = a.readings.sortedBy { it.date }
            if (all.size < 2) return null
            rs = all.takeLast(2)
        }
        val first = rs.first()
        val last = rs.last()
        val days = Dates.diffDays(first.date, last.date)
        if (days < 7 || last.value <= first.value) return null
        return (last.value - first.value) / days
    }

    fun maintInfo(s: Schedule, a: Asset?, ref: String = Dates.today()): MaintInfo {
        val rec = s.records.sortedByDescending { it.date }.firstOrNull()
        val lastDate = rec?.date ?: s.baselineDate
        val lastReading = rec?.reading ?: s.baselineReading
        val timeEvery = s.timeEvery
        val timeUnit = s.timeUnit
        val dueDate = if (timeEvery != null && timeEvery != 0 && truthy(timeUnit)) Dates.addInterval(lastDate, timeEvery, timeUnit!!) else null
        val meterEvery = s.meterEvery
        val hasMeter = meterEvery != null && meterEvery != 0.0
        val dueReading = if (hasMeter && lastReading != null) lastReading + meterEvery!! else null
        val cur = latestReading(a)
        val currentReading = cur?.value
        var remainingUnits: Double? = null
        var estDate: String? = null
        if (dueReading != null) {
            val base = currentReading ?: lastReading ?: 0.0
            remainingUnits = dueReading - base
            val rate = dailyUsage(a, ref)
            if (rate != null && rate > 0) {
                val from = cur?.date ?: lastDate
                estDate = Dates.addDays(from, maxOf(0.0, floor(remainingUnits / rate)).toInt())
            }
        }
        val effectiveDate = Dates.minDate(dueDate, estDate)
        var status = "ok"
        val soonDays = maxOf(7, s.reminderDays)
        val soonUnits = s.reminderUnits ?: (if (hasMeter) meterEvery!! * 0.1 else 0.0)
        if ((dueDate != null && dueDate < ref) || (remainingUnits != null && remainingUnits < 0)) status = "overdue"
        else if ((dueDate != null && dueDate == ref) || (remainingUnits != null && remainingUnits == 0.0)) status = "due"
        else if (
            (effectiveDate != null && Dates.diffDays(ref, effectiveDate) <= soonDays) ||
            (remainingUnits != null && remainingUnits <= soonUnits)
        ) status = "soon"
        if (dueDate == null && dueReading == null) status = "none"
        return MaintInfo(lastDate, lastReading, dueDate, dueReading, currentReading, remainingUnits, estDate, effectiveDate, status)
    }

    fun checkReading(a: Asset, date: String, value: Double): ReadingCheck {
        val prev = a.readings.filter { it.date <= date }.sortedBy { it.date }.lastOrNull() ?: return ReadingCheck(true)
        if (value < prev.value)
            return ReadingCheck(false, "lower", "This is lower than the last reading (${jsNumToString(prev.value)} on ${prev.date}). Was the meter reset or replaced?")
        val days = maxOf(1, Dates.diffDays(prev.date, date))
        val limit = if (a.meterUnit == "hours") 24 else 1000
        if ((value - prev.value) / days > limit)
            return ReadingCheck(false, "jump", "That is ${jsRound((value - prev.value) / days)} ${a.meterUnit?.takeIf { it.isNotEmpty() } ?: "units"} per day since the last reading. Please confirm it is correct.")
        return ReadingCheck(true)
    }

    /* ---------- Subscriptions ---------- */

    fun subDue(s: Subscription): String? {
        if (s.status == SubStatus.CANCELLED || s.status == SubStatus.PAUSED) return null
        if (s.status == SubStatus.TRIAL && truthy(s.trialEnds)) return s.trialEnds
        return s.nextRenewal
    }

    fun subStatus(s: Subscription, ref: String = Dates.today()): String {
        val d = subDue(s) ?: return "none"
        val n = Dates.diffDays(ref, d)
        if (n < 0) return "overdue"
        if (n == 0) return "due"
        if (n <= maxOf(3, s.reminders.maxOrNull() ?: 3)) return "soon"
        return "ok"
    }

    /** Whether [date] is still within the time a repeating expense runs. */
    fun runsOn(s: Subscription, date: String): Boolean = s.ends.isNullOrEmpty() || date <= s.ends

    /** Mark a subscription renewed on [on]: next renewal date, a payment record with the id [id]. Returns the changed subscription. */
    fun renewSub(s: Subscription, on: String = Dates.today(), id: String = uid()): Subscription {
        val next = Dates.addInterval(s.nextRenewal, s.cycleEvery, s.cycleUnit, s.anchorDay)
        return s.copy(
            status = SubStatus.ACTIVE,
            trialEnds = null,
            nextRenewal = next,
            snoozedUntil = null,
            payments = listOf(Payment(id, on, s.amount, s.accountId, Foreigns.again(s.foreign, s.amount))) + s.payments,
        )
    }

    fun monthlyEquivalent(s: Subscription): Double {
        val perDay = (when (s.cycleUnit) { "day" -> 1.0; "week" -> 7.0; "month" -> 30.4375; "year" -> 365.25; else -> Double.NaN }) * s.cycleEvery
        return (s.amount / perDay) * 30.4375
    }

    /* ---------- Renewals ---------- */

    /** Days until it expires (negative = already expired) and whether it is within its longest reminder window. */
    fun renewalStatus(expires: String, reminders: List<Int>?, ref: String = Dates.today()): RenewalStatus {
        val days = Dates.diffDays(ref, expires)
        if (days < 0) return RenewalStatus(days, "expired")
        val window = maxOf(0, reminders?.maxOrNull() ?: 0)
        return RenewalStatus(days, if (days <= window) "soon" else "ok")
    }
    fun renewalStatus(r: Renewal, ref: String = Dates.today()): RenewalStatus = renewalStatus(r.expires, r.reminders, ref)

    private fun renewalTitle(title: String, days: Int): String =
        if (days < 0) "$title expired" else if (days == 0) "$title expires today" else "$title expires in $days day${if (days == 1) "" else "s"}"

    private fun hasWarrantyRenewal(st: State, assetId: String): Boolean = st.renewals.any { it.id == "warranty-$assetId" }

    /* ---------- Unified items for the dashboard ---------- */

    private val RANK = mapOf("overdue" to 0, "due" to 1, "soon" to 2, "ok" to 3, "none" to 4)

    private fun inWindow(d: String, r: Range): Boolean = d >= r.from && d <= r.to

    fun allItems(st: State, ref: String = Dates.today()): List<Item> {
        val out = mutableListOf<Item>()
        val assetById = st.assets.associateBy { it.id }
        val paused = ScheduleRules.pausedPlanIds(st)
        val planName = st.plans.associate { it.id to it.name }
        for (t in st.tasks) {
            if (t.status != TaskStatus.ACTIVE || t.dueDate.isNullOrEmpty() || (truthy(t.planId) && t.planId in paused) || TaskFlow.isParked(t, st.tasks)) continue
            val first = if (truthy(t.planId)) "Plan: ${planName[t.planId] ?: "Plan"}"
                else if (truthy(t.assetId)) (assetById[t.assetId]?.name ?: "Task")
                else if (t.recurrence != null) "Recurring task" else "Task"
            out += Item(
                key = "task:${t.id}", kind = "task", id = t.id, title = t.title,
                detail = listOf(first, ScheduleRules.niceTime(t.dueTime), if (truthy(t.deadline)) "deadline ${ScheduleRules.niceStamp(t.deadline)}" else "")
                    .filter { it.isNotEmpty() }.joinToString(" · "),
                date = t.dueDate, status = taskStatus(t, ref), snoozedUntil = t.snoozedUntil, priority = t.priority,
            )
        }
        out += WaitingRules.waitingItems(st, ref)
        for (s in st.schedules) {
            val a = assetById[s.assetId]
            val m = maintInfo(s, a, ref)
            if (m.status == "none") continue
            val parts = mutableListOf<String>()
            val rem = m.remainingUnits
            if (rem != null && truthy(a?.meterUnit))
                parts += if (rem < 0) "${grouped(-rem)} ${a!!.meterUnit} over" else "${grouped(rem)} ${a!!.meterUnit} left"
            out += Item(
                key = "maintenance:${s.id}", kind = "maintenance", id = s.id, title = s.title,
                detail = (listOf(a?.name ?: "Asset") + parts).joinToString(" · "),
                date = m.effectiveDate, status = m.status, snoozedUntil = s.snoozedUntil,
            )
        }
        for (s in st.subscriptions) {
            val d = subDue(s) ?: continue
            if (s.isExpense && s.autopay == true) continue // adds itself: nothing to do
            out += Item(
                key = "subscription:${s.id}", kind = "subscription", id = s.id,
                title = if (s.status == SubStatus.TRIAL) "${s.name} trial ends" else if (s.isExpense) "${s.name} due" else "${s.name} renews",
                detail = if (s.isExpense) "Repeating expense" else "Subscription", date = d, status = subStatus(s, ref), snoozedUntil = s.snoozedUntil, amount = s.amount,
            )
        }
        for (a in st.assets) {
            val w = a.warrantyUntil
            if (w.isNullOrEmpty() || a.id in st.settings.dismissedWarranty || hasWarrantyRenewal(st, a.id)) continue
            val n = Dates.diffDays(ref, w)
            if (n < -30) continue
            out += Item(
                key = "warranty:${a.id}", kind = "warranty", id = a.id, title = "${a.name} warranty ${if (n < 0) "ended" else "ends"}",
                detail = "Warranty", date = w,
                status = if (n < 0) "overdue" else if (n == 0) "due" else if (n <= 30) "soon" else "ok",
            )
        }
        for (r in st.renewals) {
            if (r.notRenewing == true) continue
            val rs = renewalStatus(r, ref)
            if (rs.days < -30) continue
            out += Item(
                key = "renewal:${r.id}", kind = "renewal", id = r.id, title = renewalTitle(r.title, rs.days),
                detail = "Renewal", date = r.expires, snoozedUntil = r.snoozedUntil, amount = r.cost,
                status = if (rs.state == "expired") "overdue" else if (rs.days == 0) "due" else if (rs.state == "soon") "soon" else "ok",
            )
        }
        for (i in st.incomes) {
            val nd = i.nextDate
            if (!i.active || nd.isNullOrEmpty()) continue
            val n = Dates.diffDays(ref, nd)
            if (n > 7) continue
            out += Item(
                key = "income:${i.id}", kind = "income", id = i.id, title = "${i.name} expected", detail = "Income",
                date = nd, status = if (n < 0) "overdue" else if (n == 0) "due" else "soon", snoozedUntil = i.snoozedUntil, amount = i.amount,
            )
        }
        for (b in st.budgets) {
            val info = Finance.budgetInfo(st, b, ref)
            if (!inWindow(ref, info.range)) continue
            if (info.state == "ok") {
                if (Finance.paceOver(info, ref) && info.pct < (b.warnAt ?: 0.8))
                    out += Item("budget:${b.id}", "budget", b.id, "${b.name}: spending too fast", "Budget · ${info.daysLeft} days left", null, "soon")
                continue
            }
            out += Item(
                key = "budget:${b.id}", kind = "budget", id = b.id,
                title = if (info.state == "over") "${b.name} budget exceeded" else "${b.name} budget ${jsRound(info.pct * 100)}% used",
                detail = "Budget · ${info.daysLeft} days left", date = null, status = if (info.state == "over") "overdue" else "soon",
            )
        }
        return out.sortedWith { x, y ->
            val c = (RANK[x.status] ?: 0) - (RANK[y.status] ?: 0)
            if (c != 0) c else (x.date ?: "9").compareTo(y.date ?: "9")
        }
    }

    fun needsAttention(items: List<Item>, ref: String = Dates.today()): List<Item> {
        val horizon = Dates.addDays(ref, 7)
        return items.filter { i ->
            (i.snoozedUntil.isNullOrEmpty() || i.snoozedUntil <= ref) &&
                (i.status == "overdue" || i.status == "due" || i.status == "soon" || (i.date != null && i.date <= horizon)) &&
                i.kind != "budget"
        }
    }

    /* ---------- Reminder engine ---------- */

    /**
     * Generate notifications that are due now (returns only the new ones; the caller adds them to the state).
     * Every reminder has a dedupe key (item + occurrence + offset) so it fires at most once, even after missed days.
     * [nowIso] stamps createdAt (web: new Date().toISOString()).
     */
    fun generateNotifications(st: State, ref: String = Dates.today(), nowIso: String = nowIsoString()): List<AppNotification> {
        val seen = st.notifications.map { it.key }.toMutableSet()
        val fresh = mutableListOf<AppNotification>()
        fun push(key: String, kind: String, id: String, title: String, body: String) {
            if (key in seen) return
            seen += key
            fresh += AppNotification(id = uid(), key = key, ref = ItemRef(kind, id), title = title, body = body, createdAt = nowIso, read = false)
        }
        fun offsetsFire(due: String, offsets: List<Int>, cb: (Int) -> Unit) {
            // Only the most recent eligible offset fires, so a user returning after a week gets one nudge, not three.
            val eligible = offsets.filter { Dates.diffDays(ref, due) <= it }.sorted()
            if (eligible.isNotEmpty()) cb(eligible[0])
        }
        val paused = ScheduleRules.pausedPlanIds(st)
        for (t in st.tasks) {
            if (t.status != TaskStatus.ACTIVE || t.dueDate.isNullOrEmpty() || TaskFlow.isParked(t, st.tasks) || (truthy(t.planId) && t.planId in paused)) continue
            val due = ScheduleRules.effectiveDue(t)!!
            if (due < ref) {
                val over = Dates.diffDays(due, ref)
                val step = if (over >= 7) 7 else if (over >= 3) 3 else 1
                push("task:${t.id}:$due:over$step", "task", t.id, "Overdue: ${t.title}", "Was due $over day${if (over > 1) "s" else ""} ago")
            } else {
                offsetsFire(due, t.reminders) { o ->
                    push("task:${t.id}:$due:$o", "task", t.id, t.title, if (o == 0 || due == ref) "Due today" else "Due in ${Dates.diffDays(ref, due)} days")
                }
            }
        }
        for (w in WaitingRules.waitingItems(st, ref)) push("${w.key}:${w.date}", "task", w.id, w.title, w.detail)
        val assetById = st.assets.associateBy { it.id }
        for (s in st.schedules) {
            val a = assetById[s.assetId]
            val m = maintInfo(s, a, ref)
            val occ = m.lastDate
            if (m.status == "overdue") push("mnt:${s.id}:$occ:over", "maintenance", s.id, "Overdue: ${s.title}", "${a?.name ?: ""} needs service")
            else if (m.status == "due" || m.status == "soon") {
                val rem = m.remainingUnits
                val why = if (rem != null && truthy(a?.meterUnit)) "${grouped(maxOf(0.0, rem))} ${a!!.meterUnit} left"
                    else if (truthy(m.effectiveDate)) "Due ${Dates.nice(m.effectiveDate)}" else "Due"
                push("mnt:${s.id}:$occ:soon", "maintenance", s.id, "${s.title} coming up", "${a?.name ?: ""} · $why")
            }
        }
        for (s in st.subscriptions) {
            val due = subDue(s) ?: continue
            if (s.isExpense) {
                if (s.autopay == true) continue
                if (due < ref) push("sub:${s.id}:$due:over", "subscription", s.id, "${s.name} is not marked paid", "It was due on $due")
                else offsetsFire(due, s.reminders) { o -> push("sub:${s.id}:$due:$o", "subscription", s.id, if (due == ref) "${s.name} is due today" else "${s.name} is due soon", "${jsNumToString(s.amount)} due on $due") }
                continue
            }
            if (due < ref) push("sub:${s.id}:$due:over", "subscription", s.id, "${s.name}: renewal date passed", "Mark it renewed or cancelled")
            else offsetsFire(due, if (s.status == SubStatus.TRIAL) listOf(1, 3) else s.reminders) { o ->
                push(
                    "sub:${s.id}:$due:$o", "subscription", s.id,
                    if (s.status == SubStatus.TRIAL) "${s.name} trial ends soon" else "${s.name} renews soon",
                    if (s.status == SubStatus.TRIAL) "Trial ends $due. Keep or cancel?" else "${jsNumToString(s.amount)} due on $due",
                )
            }
        }
        for (b in st.budgets) {
            val info = Finance.budgetInfo(st, b, ref)
            if (!inWindow(ref, info.range)) continue
            val warnAt = b.warnAt ?: 0.8
            if (info.pct >= 1) push("bud:${b.id}:${info.range.from}:100", "budget", b.id, "${b.name} budget exceeded", "Spent ${jsRound(info.spent)} of ${jsRound(info.limit)}")
            else if (info.pct >= warnAt) push("bud:${b.id}:${info.range.from}:${jsRound(warnAt * 100)}", "budget", b.id, "${b.name} budget ${jsRound(info.pct * 100)}% used", "${jsRound(info.left)} left for ${info.daysLeft} days")
            else if (Finance.paceOver(info, ref)) push("bud:${b.id}:${info.range.from}:pace", "budget", b.id, "${b.name}: spending too fast", "At this pace you'll spend ${jsRound(info.projected)} of ${jsRound(info.limit)}")
        }
        for (i in st.incomes) {
            val nd = i.nextDate
            if (i.active && !nd.isNullOrEmpty() && nd <= ref) push("inc:${i.id}:$nd", "income", i.id, "${i.name} due today", "Mark it received when it arrives")
        }
        for (r in st.renewals) {
            if (r.notRenewing == true || (truthy(r.snoozedUntil) && r.snoozedUntil!! > ref)) continue
            val n = Dates.diffDays(ref, r.expires)
            if (n < 0) { push("ren:${r.id}:${r.expires}:expired", "renewal", r.id, renewalTitle(r.title, n), "Expired ${r.expires}"); continue }
            offsetsFire(r.expires, r.reminders) { o -> push("ren:${r.id}:${r.expires}:$o", "renewal", r.id, renewalTitle(r.title, n), "Expires ${r.expires}") }
        }
        for (a in st.assets) {
            val w = a.warrantyUntil
            if (w.isNullOrEmpty() || a.id in st.settings.dismissedWarranty || hasWarrantyRenewal(st, a.id)) continue
            val n = Dates.diffDays(ref, w)
            if (n in 0..30) push("war:${a.id}:$w", "warranty", a.id, "${a.name} warranty ends soon", "Ends $w")
        }
        val back = backupDue(st, ref)
        if (back != null) push("backup:${ref.take(7)}", "backup", "settings", "Download a backup", "It has been $back days since your last backup.")
        return fresh
    }

    /** Days since the last backup or export, when a reminder is due; otherwise null. */
    fun backupDue(st: State, ref: String = Dates.today()): Int? {
        val every = st.settings.backupEvery ?: 30
        if (every <= 0) return null
        val hasData = st.tasks.isNotEmpty() || st.assets.isNotEmpty() || st.subscriptions.isNotEmpty() || st.incomes.isNotEmpty() ||
            st.manualExpenses.isNotEmpty() || st.budgets.isNotEmpty() || st.savingsGoals.isNotEmpty() || st.people.isNotEmpty() ||
            st.groups.isNotEmpty() || st.trades.isNotEmpty() || st.renewals.isNotEmpty() || st.accounts.isNotEmpty() ||
            st.habits.isNotEmpty() || st.goals.isNotEmpty() || st.bucket.isNotEmpty() || st.topLists.isNotEmpty()
        if (!hasData) return null
        // only people who have saved a copy before are reminded; the date is the newest of backup and export
        val since = listOfNotNull(st.settings.lastBackup, st.settings.lastExport).filter { it.isNotEmpty() }.sorted().lastOrNull() ?: return null
        val n = Dates.diffDays(since, ref)
        return if (n >= every) n else null
    }

    fun visibleNotifications(ns: List<AppNotification>, nowIso: String = nowIsoString()): List<AppNotification> =
        ns.filter { it.snoozedUntil.isNullOrEmpty() || it.snoozedUntil <= nowIso }

    /* ---------- Money ---------- */

    /** Every cost the app knows about (task costs, services, subscription payments, manual, group shares), newest first. */
    fun expenses(st: State): List<Expense> {
        val out = mutableListOf<Expense>()
        for (t in st.tasks) for (c in t.history) {
            val cost = c.cost
            if (cost != null && cost != 0.0) out += Expense(c.doneDate, cost, t.title, t.categoryId, "task", foreign = c.foreign)
        }
        for (c in st.hiddenCosts) out += Expense(c.date, c.amount, Hidden.COST_NAME, c.categoryId, "task")
        val assetById = st.assets.associateBy { it.id }
        for (s in st.schedules) for (r in s.records) {
            val cost = r.cost
            if (cost != null && cost != 0.0) {
                val a = assetById[s.assetId]
                out += Expense(r.date, cost, "${s.title} · ${a?.name ?: ""}", a?.categoryId, "service")
            }
        }
        for (s in st.subscriptions) for (p in s.payments) out += Expense(p.date, p.amount, s.name, s.categoryId, "subscription", foreign = p.foreign)
        for (m in st.manualExpenses) out += Expense(m.date, m.amount, m.note?.takeIf { it.isNotEmpty() } ?: "Expense", m.categoryId, if (m.repeatId.isNullOrEmpty()) "manual" else "repeat", m.id, m.foreign)
        // your own share of shared-group spending (trips), when the group counts it
        for (g in st.groups) {
            if (!g.countMyShare) continue
            val ids = g.members.map { it.id }
            for (x in g.expenses) {
                val mine = Ledger.expenseShares(x, ids)[Ledger.ME] ?: 0.0
                if (mine != 0.0) out += Expense(x.date, mine, "${x.title} · ${g.name}", g.categoryOf(x), "group", x.id)
            }
        }
        return out.sortedByDescending { it.date }
    }

    fun upcomingObligations(st: State, days: Int = 30, ref: String = Dates.today()): List<Obligation> {
        val end = Dates.addDays(ref, days)
        val rows = mutableListOf<Obligation>()
        for (s in st.subscriptions) {
            if (s.status == SubStatus.CANCELLED || s.status == SubStatus.PAUSED) continue
            var d = if (s.status == SubStatus.TRIAL && truthy(s.trialEnds)) s.trialEnds!! else s.nextRenewal
            var guard = 0
            while (d <= end && runsOn(s, d) && guard++ < 60) {
                if (d >= ref) rows += Obligation(d, s.name, s.amount)
                d = Dates.addInterval(d, s.cycleEvery, s.cycleUnit, s.anchorDay)
            }
        }
        return rows.sortedBy { it.date }
    }

    fun anchorDayOf(date: String): Int = Dates.parse(date).third
}
