package com.lifora.app.domain

import com.lifora.app.model.Habit
import com.lifora.app.model.State
import com.lifora.app.model.TaskStatus
import kotlin.math.max

/**
 * Daily brief: the morning summary and the evening "what's left" nudge. Ported from src/lib/brief.ts.
 * Pure, so the same text can be built for notifications.
 */
object Brief {
    data class BriefItem(val id: String, val title: String, val time: String? = null, val end: Int? = null, val done: Boolean? = null, val date: String? = null)
    data class BriefBill(val id: String, val label: String, val date: String, val amount: Double, val autopay: Boolean)
    data class BriefMoney(val income: Double, val incomeExpected: Double, val spent: Double, val billsLeft: Double, val left: Double, val hasIncome: Boolean, val perDay: Double? = null)
    /** state is 'warn', 'over' or 'pace'. */
    data class BriefBudget(val id: String, val name: String, val pct: Int, val left: Double, val state: String)
    data class BriefRenewal(val id: String, val title: String, val expires: String, val days: Int)
    data class BriefGoal(val id: String, val name: String, val overall: Double)
    data class HabitLeft(val id: String, val name: String)
    data class DailyBrief(
        val date: String,
        val timed: List<BriefItem>,
        val dueToday: List<BriefItem>,
        val overdue: List<BriefItem>,
        val bills: List<BriefBill>,
        val habitsLeft: List<HabitLeft>,
        val habitsPlanned: Int,
        val doneToday: Int,
        val focusMin: Int,
        val money: BriefMoney,
        val budgets: List<BriefBudget>,
        val renewals: List<BriefRenewal>,
        val goal: BriefGoal? = null,
        /** L3: a life area with nothing done lately (days 0 = never) */
        val nudge: Balance.NudgeArea? = null,
    )

    /** What the calendar gives the brief: only task events matter here, so only those are built. */
    private class CalEvent(val kind: String, val refId: String, val title: String, val date: String, val start: Int?, val end: Int?, val done: Boolean)

    /**
     * Calendar events between two dates. Ported privately from src/lib/calendar.ts buildEvents, task events only
     * (the brief keeps only kind 'task', so the other kinds are left out).
     */
    // TODO(merge): use CalendarRules
    private fun buildEvents(st: State, from: String, to: String, ref: String = Dates.today(), showDone: Boolean = false): List<CalEvent> {
        val out = mutableListOf<CalEvent>()
        val paused = ScheduleRules.pausedPlanIds(st)
        val dflt = st.settings.defaultDurationMin ?: ScheduleRules.DEFAULT_DURATION
        fun taskEvent(t: com.lifora.app.model.Task, d: String, done: Boolean): CalEvent {
            val start = if (!t.dueTime.isNullOrEmpty()) ScheduleRules.toMin(t.dueTime) else null
            val end = start?.let { minOf(24 * 60, it + max(15, t.durationMin ?: dflt)) }
            return CalEvent("task", t.id, t.title, d, start, end, done)
        }
        for (t in st.tasks) {
            if (!t.planId.isNullOrEmpty() && t.planId in paused) continue
            if (showDone) {
                for (h in t.history) {
                    if (h.skipped == true || h.dueDate < from || h.dueDate > to) continue
                    out += taskEvent(t, h.dueDate, true)
                }
            }
            if (t.status != TaskStatus.ACTIVE || t.someday == true) continue // Someday ideas have no date to show
            for (d in ScheduleRules.occurrences(t, from, to)) out += taskEvent(t, d, false)
        }
        return out.sortedWith { x, y ->
            val c = x.date.compareTo(y.date)
            if (c != 0) c else {
                val s = (x.start ?: -1) - (y.start ?: -1)
                if (s != 0) s else JsCompat.localeCompare(x.title, y.title)
            }
        }
    }

    /** Bills, subscription renewals and amount tasks still due from ref to a last day (overdue amount tasks included). */
    private fun billsBetween(st: State, ref: String, end: String): List<BriefBill> {
        val subs = st.subscriptions.associateBy { it.name }
        val bills = Engine.upcomingObligations(st, max(0, Dates.diffDays(ref, end)), ref).map { o ->
            val s = subs[o.label]
            BriefBill(s?.id ?: o.label, o.label, o.date, o.amount, s?.autopay == true)
        }.toMutableList()
        for (t in st.tasks) {
            val amount = t.amount
            if (t.status != TaskStatus.ACTIVE || amount == null || amount == 0.0) continue
            for (d in ScheduleRules.occurrences(t, ref, end)) bills += BriefBill(t.id, t.title, d, amount, t.autopay == true)
            val dd = t.dueDate
            if (!dd.isNullOrEmpty() && dd < ref) bills += BriefBill(t.id, t.title, dd, amount, t.autopay == true)
        }
        return bills.sortedWith { a, b -> JsCompat.localeCompare(a.date, b.date) }
    }

    private fun moneyBrief(st: State, ref: String): BriefMoney {
        val month = Finance.periodRange("month", ref)
        val received = Finance.incomeIn(st, month).fold(0.0) { n, p -> n + p.amount }
        val incomeExpected = Finance.expectedIncome(st, month).fold(0.0) { n, p -> n + p.amount }
        val income = received + incomeExpected
        val spent = Finance.spentIn(st, month).fold(0.0) { n, e -> n + e.amount }
        val billsLeft = billsBetween(st, ref, month.to).fold(0.0) { n, b -> n + b.amount }
        val all = st.budgets.find { it.period == "month" && it.categoryId.isNullOrEmpty() }
        return BriefMoney(income, incomeExpected, spent, billsLeft, income - spent - billsLeft, income > 0, all?.let { Finance.budgetInfo(st, it, ref).perDay })
    }

    private fun budgetsBrief(st: State, ref: String): List<BriefBudget> {
        val rows = mutableListOf<BriefBudget>()
        for (b in st.budgets) {
            val i = Finance.budgetInfo(st, b, ref)
            val state = if (i.state == "over") "over" else if (i.state == "warn") "warn" else if (Finance.paceOver(i, ref)) "pace" else null
            if (state != null) rows += BriefBudget(b.id, b.name, JsCompat.round(i.pct * 100).toInt(), i.left, state)
        }
        val rank = mapOf("over" to 0, "warn" to 1, "pace" to 2)
        return rows.sortedWith { a, b ->
            val c = rank[a.state]!! - rank[b.state]!!
            if (c != 0) c else b.pct - a.pct
        }.take(3)
    }

    private fun renewalsBrief(st: State, ref: String): List<BriefRenewal> =
        st.renewals.filter { it.notRenewing != true && Dates.diffDays(ref, it.expires) <= 30 }
            .sortedWith { a, b -> JsCompat.localeCompare(a.expires, b.expires) }.take(3)
            .map { BriefRenewal(it.id, it.title, it.expires, Dates.diffDays(ref, it.expires)) }

    private fun goalBrief(st: State, ref: String): BriefGoal? {
        val open = st.goals.filter { it.done != true }
        if (open.isEmpty()) return null
        val dated = open.filter { !it.targetDate.isNullOrEmpty() }.sortedBy { it.targetDate!! }
        val g = dated.find { it.targetDate!! >= ref } ?: dated.firstOrNull() ?: open.sortedByDescending { it.createdAt }[0]
        return BriefGoal(g.id, g.name, Goals.goalProgress(st, g, ref).overall)
    }

    fun dailyBrief(st: State, ref: String = Dates.today()): DailyBrief {
        val evs = buildEvents(st, ref, ref, ref, showDone = true).filter { it.kind == "task" }
        val timed = evs.filter { it.start != null }
            .map { BriefItem(it.refId, it.title, time = ScheduleRules.fromMin(it.start!!), end = it.end, done = it.done) }
        val dueToday = evs.filter { it.start == null }.map { BriefItem(it.refId, it.title, done = it.done) }
        val paused = ScheduleRules.pausedPlanIds(st)
        val overdue = st.tasks
            .filter { !(!it.planId.isNullOrEmpty() && it.planId in paused) && !TaskFlow.isParked(it, st.tasks) && Engine.taskStatus(it, ref) == "overdue" }
            .map { BriefItem(it.id, it.title, date = it.dueDate) }
            .sortedWith { a, b -> JsCompat.localeCompare(a.date ?: "", b.date ?: "") }
        val bills = billsBetween(st, ref, Dates.addDays(ref, 7))
        val live = st.habits.filter { it.archived != true && plannedOn(it, ref) }
        val doneToday = st.tasks.fold(0) { n, t -> n + t.history.count { it.skipped != true && it.doneDate == ref } }
        val focusMin = st.focusSessions.filter { LocalDay.of(it.start) == ref }.fold(0) { n, s -> n + s.minutes }
        return DailyBrief(
            date = ref, timed = timed, dueToday = dueToday, overdue = overdue, bills = bills,
            habitsLeft = live.filter { !doneOn(it, ref) }.map { HabitLeft(it.id, it.name) },
            habitsPlanned = live.size, doneToday = doneToday, focusMin = focusMin,
            money = moneyBrief(st, ref), budgets = budgetsBrief(st, ref), renewals = renewalsBrief(st, ref), goal = goalBrief(st, ref),
            nudge = Balance.nudgeArea(st, ref),
        )
    }

    /** L3: the nudge sentence, shared by the morning summary and Home. */
    fun nudgeText(n: Balance.NudgeArea): String =
        "${n.name}: ${if (n.days > 0) "nothing done in ${n.days} day${if (n.days == 1) "" else "s"}" else "nothing done yet"}. Add one small step?"

    private fun list(xs: List<String>, max: Int = 3): String =
        xs.take(max).joinToString(", ") + if (xs.size > max) " and ${xs.size - max} more" else ""

    /** `new Intl.NumberFormat('en-IN', { style: 'currency', currency, maximumFractionDigits: 0 }).format(n)`: Indian grouping, no decimals. */
    private fun money(n: Double, cur: String = "INR"): String {
        if (!n.isFinite()) return JsCompat.num(n)
        val abs = Math.floor(Math.abs(n) + 0.5) // halves round away from zero
        val sign = if (n < 0 && abs != 0.0) "-" else ""
        return sign + InputsParse.currencySymbol(cur) + InputsParse.groupAmount(abs, "INR")
    }

    data class BriefText(val title: String, val body: String)

    /** Notification text. kind is 'morning' or 'evening'. Evening returns null when nothing is left. */
    fun briefText(b: DailyBrief, kind: String, nowMin: Int = 18 * 60, currency: String = "INR", showMoney: Boolean = true): BriefText? {
        val lines = mutableListOf<String>()
        if (kind == "morning") {
            val todo = b.timed.filter { it.done != true }
            if (todo.isNotEmpty()) lines += "${todo.size} scheduled: ${list(todo.map { "${ScheduleRules.niceTime(it.time)} ${it.title}" })}"
            val due = b.dueToday.filter { it.done != true }
            if (due.isNotEmpty()) lines += "${due.size} due today: ${list(due.map { it.title })}"
            if (b.overdue.isNotEmpty()) lines += "${b.overdue.size} overdue: ${list(b.overdue.map { it.title }, 2)}"
            val manual = b.bills.filter { !it.autopay }
            if (b.bills.isNotEmpty()) {
                lines += "Bills this week: ${list(b.bills.map { "${it.label} ${money(it.amount, currency)} ${if (it.date == b.date) "today" else Dates.nice(it.date)}" }, 2)}" +
                    if (manual.size < b.bills.size) " (${b.bills.size - manual.size} on autopay)" else ""
            }
            if (showMoney && (b.money.hasIncome || b.money.spent > 0)) {
                lines += if (b.money.hasIncome) "Money left this month: ${money(b.money.left, currency)}" else "Spent this month: ${money(b.money.spent, currency)}"
            }
            val bud = b.budgets.find { it.state != "pace" } ?: b.budgets.firstOrNull()
            if (bud != null) {
                lines += if (bud.state == "over") "${bud.name} budget is over the limit"
                else if (bud.state == "pace") "${bud.name} budget is on pace to run over"
                else "${bud.name} budget ${bud.pct}% used"
            }
            val ren = b.renewals.firstOrNull()
            if (ren != null) {
                lines += if (ren.days < 0) "${ren.title} expired ${-ren.days} day${if (ren.days == -1) "" else "s"} ago"
                else if (ren.days == 0) "${ren.title} expires today"
                else "${ren.title} expires in ${ren.days} day${if (ren.days == 1) "" else "s"}"
            }
            if (b.habitsPlanned != 0) lines += "Habits: ${b.habitsPlanned} for today"
            val cap = if (b.nudge != null) 3 else 4
            while (lines.size > cap) lines.removeAt(lines.size - 1)
            if (b.nudge != null) lines += nudgeText(b.nudge)
            if (lines.isEmpty()) lines += "Nothing planned. A good day to get ahead."
            return BriefText("Your day", lines.joinToString("\n"))
        }
        val later = b.timed.filter { it.done != true && (it.end ?: 0) > nowMin }
        val due = b.dueToday.filter { it.done != true }
        if (later.isNotEmpty()) lines += "Still scheduled: ${list(later.map { "${ScheduleRules.niceTime(it.time)} ${it.title}" })}"
        if (due.isNotEmpty()) lines += "Not done yet: ${list(due.map { it.title })}"
        if (b.habitsLeft.isNotEmpty()) lines += "Habits left: ${list(b.habitsLeft.map { it.name })}"
        if (lines.isEmpty()) return null
        return BriefText("What's left today", lines.joinToString("\n"))
    }

    /** "3 days ago" style helper used by the brief card. */
    fun daysLate(date: String?, ref: String = Dates.today()): Int = if (!date.isNullOrEmpty()) Dates.diffDays(date, ref) else 0

    // TODO(merge): use Habits
    private fun plannedOn(h: Habit, d: String): Boolean = h.days.isNullOrEmpty() || h.days.contains(Dates.weekday(d))

    // TODO(merge): use Habits
    private fun countOn(h: Habit, d: String): Int = h.log[d] ?: 0

    // TODO(merge): use Habits
    private fun doneOn(h: Habit, d: String): Boolean = countOn(h, d) >= max(1, h.target)
}
