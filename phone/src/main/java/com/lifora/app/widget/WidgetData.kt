package com.lifora.app.widget

import com.lifora.app.domain.money
import com.lifora.app.domain.MoneyStyle
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Bills
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Goals
import com.lifora.app.domain.Habits
import com.lifora.app.domain.Inbox
import com.lifora.app.domain.Item
import com.lifora.app.domain.Ledger
import com.lifora.app.domain.NetWorth
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.domain.Shares
import com.lifora.app.domain.TaskFlow
import com.lifora.app.model.State
import com.lifora.app.model.Task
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
    /** Something on its way to a limit or a goal. [part] is 0..1; [bad] draws the bar red. */
    data class Bar(val title: String, val meta: String?, val right: String, val part: Double, val link: String, val color: String? = null, val bad: Boolean = false) : WRow
    data class Event(val time: String, val title: String, val color: String, val link: String) : WRow
}

data class ListModel(val title: String, val sub: String, val rows: List<WRow>, val empty: String)
data class DayModel(val done: Int, val total: Int, val overdue: Int, val next: String?, val nextAt: String?)
data class MoneyModel(val spent: String, val income: String, val left: String, val over: Boolean, val budgetPct: Int?, val budgetText: String?)
data class MonthCell(val date: String, val day: Int, val inMonth: Boolean, val today: Boolean, val dots: List<String>, val events: Int)
/** One number of the overview. [part] draws a small ring, else [icon] is shown. */
data class Tile(val key: String, val big: String, val label: String, val link: String, val part: Float? = null, val icon: String = "", val bad: Boolean = false)
data class WeekModel(val title: String, val sub: String, val days: List<MonthCell>, val list: ListModel)
data class HeatModel(val title: String, val sub: String, val weeks: List<List<Habits.HeatCell>>, val color: String?, val link: String)
/** [amount] is for the size of the slice or bar, [text] for the eye. */
data class Slice(val name: String, val color: String, val amount: Double, val text: String)
data class SpendingModel(val total: String, val sub: String, val slices: List<Slice>, val bars: List<Slice>, val now: Int)
data class NetWorthModel(val total: String, val negative: Boolean, val sub: String, val own: String, val owe: String, val line: List<Double>)
data class MonthModel(val month: String, val year: String, val weeks: List<List<MonthCell>>)

/**
 * What each home screen widget says, worked out from the saved data. No Android here, so it is all tested ([WidgetDataTest]).
 * The rules are the app's own ([Engine], [Bills], [Habits]...): a widget never has a rule of its own.
 */
object WidgetData {
    /** The task lists a widget can show, beside those of the life areas. */
    val TASK_LISTS = listOf("today" to "Today", "week" to "Next 7 days", "overdue" to "Overdue", "all" to "All tasks", "inbox" to "To sort", "waiting" to "Waiting")

    /** More rows than anyone scrolls in a widget; the phone limits how much one may send. */
    const val MAX_ROWS = 30
    private const val MAX_SLICES = 6
    const val HIDDEN = "\u2022\u2022\u2022\u2022"
    /** A bill can be ticked as paid from this many days before it is due. */
    private const val PAY_AHEAD = 7

    fun link(tab: String, focus: String? = null) = "tab=$tab" + if (focus != null) "&focus=" + URLEncoder.encode(focus, "UTF-8") else ""

    /** The same data with autopay bills whose day has come already recorded, as the app does when it opens. */
    private fun settled(st: State, ref: String) = Bills.processAutopay(st, ref).state

    /** An amount, or dots when the widget hides them. */
    private fun amt(n: Double, cur: MoneyStyle, hide: Boolean) = if (hide) HIDDEN else fmtMoney(n, cur)
    /** Without paise: widgets are narrow. */
    private fun whole(n: Double, cur: MoneyStyle, hide: Boolean) = amt(Math.floor(n + 0.5), cur, hide)

    private fun span(days: Int) = if (days == 14) "2 weeks" else "$days days"

    private fun plural(n: Int, one: String) = "$n $one${if (n == 1) "" else "s"}"

    /** The Today list, as on Home. [state] is the data now; [shown] the same with things ticked a moment ago put back ([ticked]). */
    fun today(state: State, shown: State = state, ticked: Set<String> = emptySet(), ref: String = Dates.today(), hide: Boolean = false): ListModel {
        val st = settled(shown, ref)
        val items = Engine.needsAttention(Engine.allItems(st, ref), ref).filter { it.status == "overdue" || it.status == "due" || it.date == ref }
        val left = items.count { "${it.kind}:${it.id}" !in ticked }
        val done = day(state, 0, ref).done
        return ListModel(
            "Today", if (items.isEmpty()) longDate(ref) else listOfNotNull("$left left", "$done done".takeIf { done > 0 }).joinToString(" · "),
            items.take(MAX_ROWS).map { itemRow(st, it, ticked, ref, hide) }, "All clear for today",
        )
    }

    private fun itemRow(st: State, i: Item, ticked: Set<String>, ref: String, hide: Boolean): WRow.Line {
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
            link(tab, focus), bad = overdue && !leaving, amount = i.amount?.let { amt(it, st.settings.money, hide) }, income = i.kind == "income", leaving = leaving,
        )
    }

    /** One of the task lists of [TASK_LISTS], or a life area's tasks. A list that is gone falls back to Today. */
    fun tasks(state: State, list: String, shown: State = state, ticked: Set<String> = emptySet(), ref: String = Dates.today(), hide: Boolean = false): ListModel {
        val area = Areas.areaById(state, list.removePrefix("area:").takeIf { list.startsWith("area:") })
        val name = area?.name ?: TASK_LISTS.find { it.first == list }?.second
        if (list == "today" || name == null) return today(state, shown, ticked, ref, hide)
        val st = settled(shown, ref)
        val rows: List<WRow.Line>
        when (list) {
            "week" -> rows = Engine.needsAttention(Engine.allItems(st, ref), ref).filter { it.date == null || it.date <= Dates.addDays(ref, 7) }.sortedBy { it.date ?: ref }.map { itemRow(st, it, ticked, ref, hide) }
            "overdue" -> rows = Engine.needsAttention(Engine.allItems(st, ref), ref).filter { it.status == "overdue" }.map { itemRow(st, it, ticked, ref, hide) }
            else -> {
                val tab = when (list) { "inbox" -> Inbox.TAB_INBOX; "waiting" -> Inbox.TAB_WAITING; else -> Inbox.TAB_ACTIVE }
                rows = Inbox.listFor(tab, st.tasks).filter { area == null || it.areaId == area.id }.sortedWith(compareBy<Task> { it.dueDate.isNullOrEmpty() }.thenBy { it.dueDate.orEmpty() }.thenBy { it.dueTime ?: "99" })
                    .map { taskRow(st, it, ticked, ref, hide) }
            }
        }
        val left = rows.count { !it.leaving }
        val empty = when (list) { "week" -> "Nothing in the next 7 days"; "overdue" -> "Nothing is late"; "inbox" -> "Nothing to sort"; "waiting" -> "Waiting for nobody"; else -> "No tasks here" }
        return ListModel(name, if (rows.isEmpty()) longDate(ref) else if (list == "overdue") "$left late" else if (list == "waiting") plural(left, "task") else "$left left", rows.take(MAX_ROWS), empty)
    }

    /** Where the heading of a task list leads. */
    fun tasksLink(list: String) = when {
        list == "inbox" || list.startsWith("area:") -> link("tasks", list)
        list == "today" || list == "week" || list == "overdue" -> "tab=home"
        else -> "tab=tasks"
    }

    private fun taskRow(st: State, t: Task, ticked: Set<String>, ref: String, hide: Boolean): WRow.Line {
        val leaving = "task:${t.id}" in ticked
        val held = t.waiting != null || TaskFlow.openBlockers(t, st.tasks).isNotEmpty()
        val due = t.dueDate?.takeIf { it.isNotEmpty() }
        val late = due != null && due < ref && !held
        val meta = when {
            leaving -> "Done"
            t.waiting != null -> t.waiting.who.takeIf { it.isNotEmpty() }?.let { "Waiting for $it" } ?: "Waiting"
            held -> "Waits for another task"
            due == null -> null
            late -> overdueText(due, ref)
            else -> whenText(due, t.dueTime, ref, weekday = true)
        }
        return WRow.Line(
            t.title, meta, if (held && !leaving) Lead.Icon("waiting") else Lead.Tick(Act(Act.TASK, t.id, t.dueDate.orEmpty(), leaving), leaving), link("tasks", t.id),
            bad = late && !leaving, amount = t.amount?.takeIf { it != 0.0 }?.let { amt(it, st.settings.money, hide) }, leaving = leaving,
        )
    }

    /** Done and planned today, and what comes next by the clock. */
    fun day(st: State, nowMin: Int, ref: String = Dates.today()): DayModel {
        val b = com.lifora.app.domain.Brief.dailyBrief(st, ref)
        val all = b.timed + b.dueToday
        val next = b.timed.filter { it.done != true && (it.end ?: 0) > nowMin }.minByOrNull { it.time.orEmpty() }
        return DayModel(all.count { it.done == true }, all.size, b.overdue.size, next?.title, next?.let { ScheduleRules.niceTime(it.time) })
    }

    /** The same for habits: how many of today's are checked in, and the next one to do. */
    fun habitDay(st: State, ref: String = Dates.today()): DayModel {
        val live = Habits.stacked(st.habits).filter { it.archived != true && Habits.plannedOn(it, ref) }
        val left = live.filter { !Habits.doneOn(it, ref) }
        return DayModel(live.size - left.size, live.size, 0, left.firstOrNull()?.name, left.firstOrNull()?.let { if (left.size == 1) "Last one today" else "${left.size} to go" })
    }

    /** Minutes from midnight at which something timed ends later today: the widgets are drawn again then. */
    fun nextEnd(st: State, nowMin: Int, ref: String = Dates.today()): Int? =
        CalendarRules.buildEvents(st, ref, ref, ref).mapNotNull { it.end }.filter { it > nowMin && it < 24 * 60 }.minOrNull()

    /** The days ahead with their events, a heading for each day. */
    fun comingUp(state: State, nowMin: Int, ref: String = Dates.today(), days: Int = 14, habits: Boolean = true): ListModel {
        val st = settled(state, ref)
        val evs = CalendarRules.buildEvents(st, ref, Dates.addDays(ref, days - 1), ref, habits = habits).filter { it.date > ref || it.end == null || it.end > nowMin }
        val rows = ArrayList<WRow>()
        for ((d, list) in evs.groupBy { it.date }) {
            if (rows.size >= MAX_ROWS - 1) break
            rows += WRow.Head(whenText(d, null, ref, weekday = true))
            for (e in list) rows += WRow.Event(e.start?.let { CalendarRules.labelTime(it) } ?: "All day", e.title, e.color, link("calendar", d))
        }
        val now = evs.count { it.date == ref }
        return ListModel("Coming up", if (now > 0) "$now today" else longDate(ref), rows.take(MAX_ROWS), if (days == 1) "Nothing more today" else "Nothing planned for ${span(days)}")
    }

    fun habits(st: State, ref: String = Dates.today(), hideDone: Boolean = false): ListModel {
        val live = Habits.stacked(st.habits).filter { it.archived != true && Habits.plannedOn(it, ref) }
        val done = live.count { Habits.doneOn(it, ref) }
        val rows = live.filter { !hideDone || !Habits.doneOn(it, ref) }.take(MAX_ROWS).map { h ->
            val c = Habits.countOn(h, ref)
            val on = Habits.doneOn(h, ref)
            val streak = Habits.streak(h, ref).current
            WRow.Line(
                h.name, if (h.target > 1) "$c of ${h.target} today" else if (streak > 0) "$streak day streak" else "Start a streak today",
                Lead.Tick(Act(Act.HABIT, h.id, "$ref/$c"), on, h.color, if (h.target > 1 && !on) "$c" else null), link("track", h.id),
                week = List(7) { Habits.doneOn(h, Dates.addDays(ref, it - 6)) },
            )
        }
        return ListModel("Habits", if (live.isEmpty()) longDate(ref) else "$done of ${live.size} done", rows, if (live.isNotEmpty()) "All done today" else if (st.habits.any { it.archived != true }) "Rest day, nothing planned" else "No habits yet")
    }

    /** Bills, subscriptions and renewals of the next [days] days, late ones first. */
    fun bills(shown: State, ticked: Set<String> = emptySet(), ref: String = Dates.today(), days: Int = 30, hide: Boolean = false): ListModel {
        val st = settled(shown, ref)
        val end = Dates.addDays(ref, days)
        val cur = st.settings.money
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
                if (kind == Act.SUB) link("money", "bills") else link("tasks", b.id), bad = due < ref && !leaving, amount = amt(b.amount, cur, hide), leaving = leaving,
            )
        }
        for (r in st.renewals) {
            if (r.notRenewing == true || r.expires > end || Dates.diffDays(ref, r.expires) < -30) continue
            r.cost?.let { total += it }
            val late = r.expires < ref
            rows += r.expires to WRow.Line(
                r.title, if (late) "Expired ${Dates.relative(r.expires, ref)}" else "Expires ${Dates.relative(r.expires, ref)}", Lead.Icon("renewal"), link("assets", r.id),
                bad = late, amount = r.cost?.let { amt(it, cur, hide) },
            )
        }
        val list = rows.sortedBy { it.first }.map { it.second }
        return ListModel("Bills", if (list.isEmpty()) "Next $days days" else if (hide) "${plural(list.size, "bill")} in $days days" else "${fmtMoney(total, cur)} in $days days", list.take(MAX_ROWS), "No bills in the next $days days")
    }

    /** "This month", the same numbers as on Home, or this week or year ([period] is a budget period). */
    fun money(state: State, ref: String = Dates.today(), period: String = "month", hide: Boolean = false): MoneyModel {
        val st = settled(state, ref)
        val cur = st.settings.money
        val month = Finance.periodRange(period, ref)
        val inc = Finance.incomeIn(st, month).sumOf { it.amount }
        val out = Finance.spentIn(st, month).sumOf { it.amount }
        val b = st.budgets.find { it.categoryId.isNullOrEmpty() && it.period == period }?.let { Finance.budgetInfo(st, it, ref) }
        val whole = { n: Double -> whole(n, cur, hide) }
        return MoneyModel(
            whole(out), whole(inc), whole(abs(inc - out)), inc - out < 0, b?.let { (it.pct * 100).roundToInt() },
            b?.let { if (it.left < 0) "Over budget" else if (hide) plural(it.daysLeft, "day") + " left" else "${whole(it.perDay)} a day left" },
        )
    }

    private fun cells(state: State, days: List<String>, ref: String, habits: Boolean): Map<String, MonthCell> {
        val byDay = CalendarRules.buildEvents(settled(state, ref), days.first(), days.last(), ref, habits = habits).groupBy { it.date }
        return days.associateWith { d ->
            val evs = byDay[d].orEmpty()
            MonthCell(d, d.takeLast(2).toInt(), true, d == ref, evs.map { it.color }.distinct().take(3), evs.size)
        }
    }

    /** Seven days in a row, and what is left of them as a list. [start]: "week" for Monday to Sunday, else from today. */
    fun week(state: State, nowMin: Int, start: String = "week", ref: String = Dates.today(), habits: Boolean = true): WeekModel {
        val from = if (start == "week") CalendarRules.weekStart(ref) else ref
        val days = List(7) { Dates.addDays(from, it) }
        val list = comingUp(state, nowMin, ref, Dates.diffDays(ref, days.last()) + 1, habits)
        return WeekModel(if (start == "week") "This week" else "Next 7 days", "${Dates.short(days.first())} to ${Dates.short(days.last())}", cells(state, days, ref, habits).values.toList(), list)
    }

    /** The month as the app's calendar shows it (Monday first), with up to three dots in the events' colours. */
    fun month(state: State, ref: String = Dates.today(), habits: Boolean = true): MonthModel {
        val first = CalendarRules.monthStart(ref)
        val days = CalendarRules.viewRange(CalendarRules.CalView.MONTH, ref).days
        val cells = cells(state, days, ref, habits)
        val weeks = days.chunked(7).filter { w -> w.any { it.take(7) == first.take(7) } }.map { w ->
            w.map { d -> cells.getValue(d).copy(inMonth = d.take(7) == first.take(7)) }
        }
        val name = Dates.toLocal(ref).month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
        return MonthModel(name, ref.take(4), weeks)
    }

    /** The chosen numbers of the overview, in the order they were chosen. */
    fun overview(state: State, nowMin: Int, tiles: List<String>, ref: String = Dates.today(), hide: Boolean = false): List<Tile> {
        val st = settled(state, ref)
        val cur = st.settings.money
        val short = { n: Double -> if (hide) HIDDEN else shortMoney(n, cur) }
        return tiles.mapNotNull { key ->
            when (key) {
                "today" -> day(st, nowMin, ref).let { Tile(key, if (it.total > 0) "${it.done}/${it.total}" else "0", "Today", "view=today", if (it.total > 0) it.done.toFloat() / it.total else 0f) }
                "habits" -> habitDay(st, ref).let { Tile(key, if (it.total > 0) "${it.done}/${it.total}" else "0", "Habits", "tab=track", if (it.total > 0) it.done.toFloat() / it.total else 0f) }
                "next" -> day(st, nowMin, ref).let { if (it.nextAt != null) Tile(key, it.nextAt, it.next.orEmpty(), "tab=calendar", icon = "calendar") else Tile(key, "None", "Next", "tab=calendar", icon = "calendar") }
                "money", "spent" -> {
                    val r = Finance.periodRange("month", ref)
                    val out = Finance.spentIn(st, r).sumOf { it.amount }
                    val left = Finance.incomeIn(st, r).sumOf { it.amount } - out
                    if (key == "spent") Tile(key, short(out), "Spent", "tab=money&focus=report", icon = "receipt")
                    else Tile(key, short(abs(left)), if (left < 0) "Over" else "Left", "tab=money", icon = "wallet", bad = left < 0)
                }
                "bill" -> {
                    val b = Bills.bills(st).filter { !it.next.isNullOrEmpty() }.minByOrNull { it.next.orEmpty() }
                    val on = b?.next
                    if (b == null || on == null) Tile(key, "None", "Bills", "tab=money&focus=bills", icon = "subscription")
                    else Tile(key, short(b.amount), if (on < ref) "Bill late" else if (on == ref) "Bill today" else "Bill ${Dates.short(on)}", "tab=money&focus=bills", icon = "subscription", bad = on < ref)
                }
                "overdue" -> day(st, nowMin, ref).overdue.let { Tile(key, "$it", "Overdue", "tab=home", icon = "alert", bad = it > 0) }
                "inbox" -> Tile(key, "${Inbox.inboxCount(st.tasks)}", "To sort", "tab=tasks&focus=inbox", icon = "inbox")
                "focus" -> Tile(key, minutes(Focus.focusToday(st.focusSessions, ref)), "Focus", "tab=track&focus=timer", icon = "timer")
                "networth" -> NetWorth.netWorth(st, ref).total.let { Tile(key, short(it), "Net worth", "tab=money&focus=networth", icon = "trend", bad = it < 0) }
                else -> null
            }
        }
    }

    /** "45m", "1h 20m". */
    fun minutes(min: Int) = if (min < 60) "${min}m" else "${min / 60}h" + if (min % 60 != 0) " ${min % 60}m" else ""

    /** Large amounts said short, the way they are spoken: "₹1.2L", "₹3.4Cr", "$1.2M". */
    fun shortMoney(n: Double, cur: MoneyStyle): String = cur.short(n)

    /** Check-ins of all habits, or of the one with id [habit], for the last [weeks] weeks. */
    fun heat(st: State, habit: String?, weeks: Int, ref: String = Dates.today()): HeatModel {
        val h = st.habits.find { it.id == habit && it.archived != true }
        if (h != null) {
            val s = Habits.streak(h, ref)
            return HeatModel(h.name, "${plural(s.current, "day")} in a row, best ${s.best}", Habits.heatmap(listOf(h), ref, weeks), h.color, link("track", h.id))
        }
        val live = st.habits.filter { it.archived != true }
        return HeatModel("Habits", if (live.isEmpty()) "No habits yet" else "Last $weeks weeks", Habits.heatmap(live, ref, weeks), null, "tab=track")
    }

    fun budgets(state: State, ref: String = Dates.today(), hide: Boolean = false): ListModel {
        val st = settled(state, ref)
        val cur = st.settings.money
        val all = st.budgets.map { it to Finance.budgetInfo(st, it, ref) }.sortedByDescending { it.second.pct }
        val over = all.count { it.second.left < 0 }
        val rows = all.take(MAX_ROWS).map { (b, i) ->
            val pct = "${(i.pct * 100).roundToInt()}%"
            val far = if (hide) "${plural(i.daysLeft, "day")} to go" else "${whole(i.spent, cur, false)} of ${whole(i.limit, cur, false)}"
            WRow.Bar(
                b.name, if (hide || i.left < 0) far else "$far, ${whole(i.perDay, cur, false)} a day", if (hide) pct else "${whole(abs(i.left), cur, false)} ${if (i.left < 0) "over" else "left"}",
                i.pct, "tab=money&focus=budgets", st.categories.find { it.id == b.categoryId }?.color, i.left < 0,
            )
        }
        return ListModel("Budgets", if (all.isEmpty()) longDate(ref) else if (over > 0) "$over over" else "All within budget", rows, "No budgets yet")
    }

    /** Goals still open and savings goals; a savings goal that belongs to a goal in the list is not said twice. */
    fun goals(state: State, show: String = "all", ref: String = Dates.today(), hide: Boolean = false): ListModel {
        val cur = state.settings.money
        val open = if (show == "savings") emptyList() else state.goals.filter { it.done != true }
        fun by(date: String?, days: Int?) = if (date.isNullOrEmpty() || days == null) null else if (days < 0) "${plural(-days, "day")} late" else if (days == 0) "due today" else "${plural(days, "day")} left"
        val rows = ArrayList<WRow>()
        for (g in open) {
            val p = Goals.goalProgress(state, g, ref)
            val how = p.steps?.let { "${it.done} of ${plural(it.total, "step")}" } ?: p.money?.let { if (hide) null else "${whole(it.saved, cur, false)} of ${whole(it.target, cur, false)}" }
            rows += WRow.Bar(g.name, listOfNotNull(how, by(g.targetDate, p.daysLeft)).joinToString(", ").ifEmpty { null }, "${(p.overall * 100).roundToInt()}%", p.overall, link("track", g.id), g.color)
        }
        if (show != "goals") for (g in state.savingsGoals) {
            if (open.any { it.savingsGoalId == g.id }) continue
            val i = Bills.goalInfo(g, ref)
            val how = if (i.done) "Saved" else listOfNotNull(if (hide) null else "${whole(i.saved, cur, false)} of ${whole(g.target, cur, false)}", by(g.targetDate, i.daysLeft)).joinToString(", ")
            rows += WRow.Bar(g.name, how.ifEmpty { null }, "${(i.pct * 100).roundToInt()}%", i.pct, "tab=money&focus=goals", g.color)
        }
        return ListModel(if (show == "savings") "Savings" else "Goals", if (rows.isEmpty()) longDate(ref) else "${rows.size} open", rows.take(MAX_ROWS), "No goals yet")
    }

    /** This month by category or by day, or the last 6 months. */
    fun spending(state: State, chart: String = "category", ref: String = Dates.today(), hide: Boolean = false): SpendingModel {
        val st = settled(state, ref)
        val cur = st.settings.money
        val r = Bills.monthReport(st, ref.take(7))
        val by = r.byCat.filter { it.amount > 0 }
        val part = { n: Double -> if (hide) "${(n / r.spent * 100).roundToInt()}%" else whole(n, cur, false) }
        // the categories chosen for the charts in the app, or the largest ones
        val chosen = st.settings.chartCategories?.take(Shares.CHOSEN)
        val (own, rest) = if (!chosen.isNullOrEmpty()) by.partition { it.id in chosen } else if (by.size > MAX_SLICES) by.take(MAX_SLICES - 1) to by.drop(MAX_SLICES - 1) else by to emptyList()
        val slices = own.map { Slice(it.name, it.color, it.amount, part(it.amount)) }.toMutableList()
        if (rest.isNotEmpty()) rest.sumOf { it.amount }.let { slices += Slice("The rest", "#7f7f7f", it, part(it)) }
        val sub = if (r.avg3 > 0 && !hide) "Usual month ${whole(r.avg3, cur, false)}" else "This month"
        if (chart == "month") {
            val months = Finance.monthsBack(6, ref)
            val bars = months.map { m -> Finance.spentIn(st, m).sumOf { it.amount }.let { Slice(Dates.short(m.from).substringAfter(' '), "", it, if (hide) "" else shortMoney(it, cur)) } }
            return SpendingModel(whole(r.spent, cur, hide), sub, slices, bars, bars.lastIndex)
        }
        val bars = r.daily.mapIndexed { n, d -> Slice("${n + 1}", "", d, whole(d, cur, hide)) }
        return SpendingModel(whole(r.spent, cur, hide), sub, slices, bars, ref.takeLast(2).toInt() - 1)
    }

    fun netWorth(state: State, months: Int = 12, ref: String = Dates.today(), hide: Boolean = false): NetWorthModel {
        val st = settled(state, ref)
        val cur = st.settings.money
        val n = NetWorth.netWorth(st, ref)
        val line = NetWorth.monthlySeries(st, ref, months)
        val change = if (line.size > 1) line.last().total - line[line.size - 2].total else null
        val sub = when {
            n.rows.isEmpty() -> "Add an account to begin"
            change == null || change == 0.0 -> "Same as last month".takeIf { change != null } ?: "Now"
            hide -> if (change > 0) "Up this month" else "Down this month"
            else -> "${if (change > 0) "Up" else "Down"} ${whole(abs(change), cur, false)} this month"
        }
        return NetWorthModel(whole(n.total, cur, hide), n.total < 0, sub, if (hide) HIDDEN else shortMoney(n.assets, cur), if (hide) HIDDEN else shortMoney(n.liabilities, cur), line.map { it.total })
    }

    /** Documents, warranties and services, the nearest first. */
    fun renewals(state: State, show: String = "all", days: Int = 90, ref: String = Dates.today(), hide: Boolean = false): ListModel {
        val kinds = when (show) { "renewals" -> setOf("renewal", "warranty"); "upkeep" -> setOf("maintenance"); else -> setOf("renewal", "warranty", "maintenance") }
        val end = Dates.addDays(ref, days)
        val list = Engine.allItems(state, ref).filter { it.kind in kinds && (it.status == "overdue" || it.status == "due" || (it.date != null && it.date <= end)) }.sortedBy { it.date ?: ref }
        val late = list.count { it.status == "overdue" }
        return ListModel(
            if (show == "upkeep") "Upkeep" else if (show == "renewals") "Renewals" else "Renewals and upkeep", if (late > 0) "$late late" else "Next $days days",
            list.take(MAX_ROWS).map { i -> itemRow(state, i, emptySet(), ref, hide).let { if (i.kind == "maintenance" && i.date != null) it.copy(meta = "${it.meta} · ${i.detail.substringBefore(" · ")}") else it } }, "Nothing in the next $days days",
        )
    }

    /** People with an open balance, the largest first. */
    fun owed(st: State, show: String = "all", ref: String = Dates.today(), hide: Boolean = false): ListModel {
        val cur = st.settings.money
        val list = st.people.map { it to Ledger.personBalance(it) }.filter { (_, b) -> if (show == "me") b > 0 else if (show == "them") b < 0 else b != 0.0 }.sortedByDescending { abs(it.second) }
        val t = Ledger.peopleTotals(st.people)
        val sub = if (list.isEmpty()) longDate(ref) else if (hide) plural(list.size, "person").replace("persons", "people")
            else if (show == "me") "${whole(t.owedToMe, cur, false)} to you" else if (show == "them") "You owe ${whole(t.iOwe, cur, false)}"
            else listOfNotNull("${whole(t.owedToMe, cur, false)} to you".takeIf { t.owedToMe > 0 }, "you owe ${whole(t.iOwe, cur, false)}".takeIf { t.iOwe > 0 }).joinToString(", ").replaceFirstChar { it.uppercase() }
        val rows = list.take(MAX_ROWS).map { (p, b) ->
            val due = p.dueDate?.takeIf { it.isNotEmpty() }
            WRow.Line(p.name, (if (b > 0) "Owes you" else "You owe") + (due?.let { if (it < ref) ", ${overdueText(it, ref).lowercase()}" else ", by ${Dates.short(it)}" } ?: ""), Lead.Icon("person"),
                "tab=money&focus=owed", bad = due != null && due < ref, amount = amt(abs(b), cur, hide), income = b > 0)
        }
        return ListModel("Owed", sub, rows, if (show == "them") "You owe nobody" else if (show == "me") "Nobody owes you" else "All settled")
    }

    /** "Tue 22 Dec". */
    fun longDate(d: String) = "${dayName(d)} ${Dates.short(d)}"

    fun cellText(c: MonthCell) = "${Dates.nice(c.date)}${if (c.events > 0) ", " + plural(c.events, "event") else ""}"
}
