package com.lifora.app.widget

import com.lifora.app.domain.Bills
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Habits
import com.lifora.app.domain.Item
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.domain.TaskFlow
import com.lifora.app.model.State
import com.lifora.app.ui.home.dayName
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.home.overdueText
import com.lifora.app.ui.home.whenText
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.roundToInt

/** What stands in front of a row: a tick that can be tapped, or a small icon for the item's kind. */
sealed interface Lead {
    /** [color] is the habit's own colour; null is the plain ring. [count] is shown inside the ring of a several-times-a-day habit. */
    data class Tick(val act: Act, val done: Boolean, val color: String? = null, val count: String? = null) : Lead
    data class Icon(val kind: String) : Lead
}

/** What tapping a tick does. [was] is what the row showed when it was drawn: a tap on an outdated row must not tick the next date. */
data class Act(val kind: String, val id: String, val was: String, val undo: Boolean = false) {
    val key: String get() = "$kind:$id"
    companion object { const val TASK = "task"; const val SUB = "sub"; const val HABIT = "habit" }
}

sealed interface WRow {
    data class Head(val text: String) : WRow
    data class Line(
        val title: String, val meta: String?, val lead: Lead, val link: String, val bad: Boolean = false,
        val amount: String? = null, val income: Boolean = false,
        /** ticked a moment ago: struck out, a tap on Undo takes it back */
        val leaving: Boolean = false,
        /** the last 7 days of a habit, today last */
        val week: List<Boolean>? = null,
    ) : WRow
    data class Event(val time: String, val title: String, val color: String, val link: String) : WRow
}

data class ListModel(val title: String, val sub: String, val rows: List<WRow>, val empty: String)
data class DayModel(val done: Int, val total: Int, val overdue: Int, val next: String?, val nextAt: String?)
data class MoneyModel(val spent: String, val income: String, val left: String, val over: Boolean, val budgetPct: Int?, val budgetText: String?)
data class MonthCell(val date: String, val day: Int, val inMonth: Boolean, val today: Boolean, val dots: List<String>, val events: Int)
data class MonthModel(val month: String, val year: String, val weeks: List<List<MonthCell>>)

/**
 * What each home screen widget says, worked out from the saved data. No Android here, so it is all tested ([WidgetDataTest]).
 * The rules are the app's own ([Engine], [Bills], [Habits]...): a widget never has a rule of its own.
 */
object WidgetData {
    /** More rows than anyone scrolls in a widget; the phone limits how much one may send. */
    const val MAX_ROWS = 30
    private const val BILL_DAYS = 30
    /** A bill can be ticked as paid from this many days before it is due. */
    private const val PAY_AHEAD = 7

    fun link(tab: String, focus: String? = null) = "tab=$tab" + if (focus != null) "&focus=" + URLEncoder.encode(focus, "UTF-8") else ""

    /** The same data with autopay bills whose day has come already recorded, as the app does when it opens. */
    private fun settled(st: State, ref: String) = Bills.processAutopay(st, ref).state

    private fun plural(n: Int, one: String) = "$n $one${if (n == 1) "" else "s"}"

    /** The Today list, as on Home. [state] is the data now; [shown] the same with things ticked a moment ago put back ([ticked]). */
    fun today(state: State, shown: State = state, ticked: Set<String> = emptySet(), ref: String = Dates.today()): ListModel {
        val st = settled(shown, ref)
        val items = Engine.needsAttention(Engine.allItems(st, ref), ref).filter { it.status == "overdue" || it.status == "due" || it.date == ref }
        val left = items.count { "${it.kind}:${it.id}" !in ticked }
        val done = day(state, 0, ref).done
        return ListModel(
            "Today", if (items.isEmpty()) longDate(ref) else listOfNotNull("$left left", "$done done".takeIf { done > 0 }).joinToString(" · "),
            items.take(MAX_ROWS).map { itemRow(st, it, ticked, ref) }, "All clear for today",
        )
    }

    private fun itemRow(st: State, i: Item, ticked: Set<String>, ref: String): WRow.Line {
        val follow = i.key.startsWith("waiting:")
        val task = if (i.kind == "task" && !follow) st.tasks.find { it.id == i.id } else null
        val overdue = i.status == "overdue"
        val date = i.date
        val meta = when {
            date == null -> i.detail
            overdue && date < ref -> overdueText(date, ref)
            date == ref && !task?.dueTime.isNullOrEmpty() -> ScheduleRules.niceTime(task?.dueTime)
            follow -> i.detail
            else -> whenText(date, task?.dueTime, ref, weekday = true)
        }
        val leaving = task != null && "task:${i.id}" in ticked
        val tab = if (i.kind == "task") "tasks" else if (i.kind == "subscription" || i.kind == "income" || i.kind == "budget") "money" else "assets"
        val focus = if (i.kind == "maintenance") st.schedules.find { it.id == i.id }?.assetId else i.id
        return WRow.Line(
            i.title, if (leaving) "Done" else meta,
            if (task != null) Lead.Tick(Act(Act.TASK, i.id, task.dueDate.orEmpty(), leaving), leaving) else Lead.Icon(if (follow) "waiting" else i.kind),
            link(tab, focus), bad = overdue && !leaving, amount = i.amount?.let { fmtMoney(it, st.settings.currency) }, income = i.kind == "income", leaving = leaving,
        )
    }

    /** Done and planned today, and what comes next by the clock. */
    fun day(st: State, nowMin: Int, ref: String = Dates.today()): DayModel {
        val b = com.lifora.app.domain.Brief.dailyBrief(st, ref)
        val all = b.timed + b.dueToday
        val next = b.timed.filter { it.done != true && (it.end ?: 0) > nowMin }.minByOrNull { it.time.orEmpty() }
        return DayModel(all.count { it.done == true }, all.size, b.overdue.size, next?.title, next?.let { ScheduleRules.niceTime(it.time) })
    }

    /** Minutes from midnight at which something timed ends later today: the widgets are drawn again then. */
    fun nextEnd(st: State, nowMin: Int, ref: String = Dates.today()): Int? =
        CalendarRules.buildEvents(st, ref, ref, ref).mapNotNull { it.end }.filter { it > nowMin && it < 24 * 60 }.minOrNull()

    /** The days ahead with their events, a heading for each day. */
    fun comingUp(state: State, nowMin: Int, ref: String = Dates.today()): ListModel {
        val st = settled(state, ref)
        val evs = CalendarRules.buildEvents(st, ref, Dates.addDays(ref, 13), ref).filter { it.date > ref || it.end == null || it.end > nowMin }
        val rows = ArrayList<WRow>()
        for ((d, list) in evs.groupBy { it.date }) {
            if (rows.size >= MAX_ROWS - 1) break
            rows += WRow.Head(whenText(d, null, ref, weekday = true))
            for (e in list) rows += WRow.Event(e.start?.let { CalendarRules.labelTime(it) } ?: "All day", e.title, e.color, link("calendar", d))
        }
        val now = evs.count { it.date == ref }
        return ListModel("Coming up", if (now > 0) "$now today" else longDate(ref), rows.take(MAX_ROWS), "Nothing planned for 2 weeks")
    }

    fun habits(st: State, ref: String = Dates.today()): ListModel {
        val live = st.habits.filter { it.archived != true && Habits.plannedOn(it, ref) }
        val done = live.count { Habits.doneOn(it, ref) }
        val rows = live.take(MAX_ROWS).map { h ->
            val c = Habits.countOn(h, ref)
            val on = Habits.doneOn(h, ref)
            val streak = Habits.streak(h, ref).current
            WRow.Line(
                h.name, if (h.target > 1) "$c of ${h.target} today" else if (streak > 0) "$streak day streak" else "Start a streak today",
                Lead.Tick(Act(Act.HABIT, h.id, "$ref/$c"), on, h.color, if (h.target > 1 && !on) "$c" else null), link("track", h.id),
                week = List(7) { Habits.doneOn(h, Dates.addDays(ref, it - 6)) },
            )
        }
        return ListModel("Habits", if (live.isEmpty()) longDate(ref) else "$done of ${live.size} done", rows, if (st.habits.any { it.archived != true }) "Rest day, nothing planned" else "No habits yet")
    }

    /** Bills, subscriptions and renewals of the next 30 days, late ones first. */
    fun bills(shown: State, ticked: Set<String> = emptySet(), ref: String = Dates.today()): ListModel {
        val st = settled(shown, ref)
        val end = Dates.addDays(ref, BILL_DAYS)
        val cur = st.settings.currency
        var total = 0.0
        val rows = ArrayList<Pair<String, WRow.Line>>()
        for (b in Bills.bills(st)) {
            val due = b.next?.takeIf { it.isNotEmpty() && it <= end } ?: continue
            val kind = if (b.kind == "sub") Act.SUB else Act.TASK
            val leaving = "$kind:${b.id}" in ticked
            val held = kind == Act.TASK && st.tasks.find { it.id == b.id }?.let { TaskFlow.openBlockers(it, st.tasks).isNotEmpty() } == true
            if (!leaving) total += b.amount
            rows += due to WRow.Line(
                b.name, if (leaving) "Paid" else if (due < ref) overdueText(due, ref) else whenText(due, null, ref, weekday = true) + if (b.autopay) " · Autopay" else "",
                if (leaving || (!b.autopay && !held && Dates.diffDays(ref, due) <= PAY_AHEAD)) Lead.Tick(Act(kind, b.id, due, leaving), leaving) else Lead.Icon("subscription"),
                if (kind == Act.SUB) link("money", "bills") else link("tasks", b.id), bad = due < ref && !leaving, amount = fmtMoney(b.amount, cur), leaving = leaving,
            )
        }
        for (r in st.renewals) {
            if (r.notRenewing == true || r.expires > end || Dates.diffDays(ref, r.expires) < -30) continue
            r.cost?.let { total += it }
            val late = r.expires < ref
            rows += r.expires to WRow.Line(
                r.title, if (late) "Expired ${Dates.relative(r.expires, ref)}" else "Expires ${Dates.relative(r.expires, ref)}", Lead.Icon("renewal"), link("assets", r.id),
                bad = late, amount = r.cost?.let { fmtMoney(it, cur) },
            )
        }
        val list = rows.sortedBy { it.first }.map { it.second }
        return ListModel("Bills", if (list.isEmpty()) "Next $BILL_DAYS days" else "${fmtMoney(total, cur)} in $BILL_DAYS days", list.take(MAX_ROWS), "No bills in the next $BILL_DAYS days")
    }

    /** "This month", the same numbers as on Home. */
    fun money(state: State, ref: String = Dates.today()): MoneyModel {
        val st = settled(state, ref)
        val cur = st.settings.currency
        val month = Finance.periodRange("month", ref)
        val inc = Finance.incomeIn(st, month).sumOf { it.amount }
        val out = Finance.spentIn(st, month).sumOf { it.amount }
        val b = st.budgets.find { it.categoryId.isNullOrEmpty() && it.period == "month" }?.let { Finance.budgetInfo(st, it, ref) }
        val whole = { n: Double -> fmtMoney(Math.floor(n + 0.5), cur) } // widgets are narrow: no paise
        return MoneyModel(
            whole(out), whole(inc), whole(abs(inc - out)), inc - out < 0, b?.let { (it.pct * 100).roundToInt() },
            b?.let { if (it.left >= 0) "${whole(it.perDay)} a day left" else "Over budget" },
        )
    }

    /** The month as the app's calendar shows it (Monday first), with up to three dots in the events' colours. */
    fun month(state: State, ref: String = Dates.today()): MonthModel {
        val first = CalendarRules.monthStart(ref)
        val days = CalendarRules.viewRange(CalendarRules.CalView.MONTH, ref).days
        val byDay = CalendarRules.buildEvents(settled(state, ref), days.first(), days.last(), ref).groupBy { it.date }
        val weeks = days.chunked(7).filter { w -> w.any { it.take(7) == first.take(7) } }.map { w ->
            w.map { d ->
                val evs = byDay[d].orEmpty()
                MonthCell(d, d.takeLast(2).toInt(), d.take(7) == first.take(7), d == ref, evs.map { it.color }.distinct().take(3), evs.size)
            }
        }
        val name = Dates.toLocal(ref).month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
        return MonthModel(name, ref.take(4), weeks)
    }

    /** "Tue 22 Dec". */
    fun longDate(d: String) = "${dayName(d)} ${Dates.short(d)}"

    fun cellText(c: MonthCell) = "${Dates.nice(c.date)}${if (c.events > 0) ", " + plural(c.events, "event") else ""}"
}
