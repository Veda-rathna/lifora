package com.lifora.app.domain

import com.lifora.app.model.Task
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.SavingsGoal
import com.lifora.app.model.State
import com.lifora.app.model.SubKind
import com.lifora.app.model.SubStatus
import com.lifora.app.model.Subscription
import com.lifora.app.model.TaskStatus
import kotlin.math.ceil
import kotlin.math.max

/** Bills and subscriptions with autopay, the monthly spending report, and savings goals. Ported from src/lib/bills.ts. */
object Bills {
    /** kind is 'sub' or 'task'. */
    data class Bill(
        val kind: String,
        val id: String,
        val name: String,
        val amount: Double,
        val cycle: String,
        val next: String?,
        val autopay: Boolean,
        val categoryId: String?,
        val monthly: Double,
        /** repeats, and is not a subscription */
        val repeats: Boolean = false,
        val foreign: com.lifora.app.model.Foreign? = null,
    )

    private val DAYS = mapOf("day" to 1.0, "week" to 7.0, "month" to 30.4375, "year" to 365.25)

    fun bills(st: State): List<Bill> {
        val out = mutableListOf<Bill>()
        for (s in st.subscriptions) {
            if (s.status == SubStatus.CANCELLED) continue
            out += Bill(
                "sub", s.id, s.name, s.amount, "every ${Dates.unitLabel(s.cycleEvery, s.cycleUnit)}", Engine.subDue(s),
                s.autopay == true, s.categoryId, if (s.status == SubStatus.PAUSED) 0.0 else Engine.monthlyEquivalent(s),
                repeats = s.isExpense, foreign = s.foreign,
            )
        }
        for (t in st.tasks) {
            val amount = t.amount
            if (t.status != TaskStatus.ACTIVE || amount == null || amount == 0.0) continue
            val r = t.recurrence
            out += Bill(
                "task", t.id, t.title, amount, if (r != null) "every ${Dates.unitLabel(r.every, r.unit)}" else "one time", t.dueDate,
                t.autopay == true, t.categoryId,
                if (r != null) (amount / ((DAYS[r.unit] ?: Double.NaN) * r.every)) * 30.4375 else 0.0,
                repeats = r != null, foreign = t.foreign,
            )
        }
        return out.sortedWith { a, b -> JsCompat.localeCompare(a.next ?: "9999", b.next ?: "9999") }
    }

    /** [s] after "Paid" on [on]; for a trial, after "Keep": it becomes a normal subscription. */
    fun paidOrKept(s: Subscription, on: String = Dates.today()): Subscription =
        if (s.status == SubStatus.TRIAL) s.copy(status = SubStatus.ACTIVE, nextRenewal = s.trialEnds ?: s.nextRenewal, trialEnds = null) else Engine.renewSub(s, on)

    /* ---------- Repeating expenses: a Subscription of kind "expense" ---------- */

    /** The id of the expense made for one due date. Always the same one, so two devices that add it by themselves add it once. */
    fun expenseId(s: Subscription, due: String): String = "${s.id}:$due"

    /** The date after [d] on which [s] is due again. */
    fun after(s: Subscription, d: String): String = Dates.addInterval(d, s.cycleEvery, s.cycleUnit, s.anchorDay)

    /** The expense made for the date [s] is due now, dated [on]; and [s] waiting for its next date, or ended when that was the last. */
    private fun spend(s: Subscription, on: String): Pair<ManualExpense, Subscription> {
        val next = after(s, s.nextRenewal)
        val moved = s.copy(nextRenewal = next, snoozedUntil = null)
        return ManualExpense(expenseId(s, s.nextRenewal), on, s.amount, s.categoryId, s.name, s.accountId, s.id, Foreigns.again(s.foreign, s.amount)) to
            if (Engine.runsOn(s, next)) moved else moved.copy(status = SubStatus.CANCELLED, cancelledAt = on)
    }

    private fun List<ManualExpense>.plusOnce(e: ManualExpense) = if (any { it.id == e.id }) this else listOf(e) + this

    /** [st] after the subscription or repeating expense [id] was ticked on [on]. */
    fun pay(st: State, id: String, on: String = Dates.today()): State {
        val s = st.subscriptions.find { it.id == id } ?: return st
        val (e, new) = if (s.isExpense) spend(s, on) else null to paidOrKept(s, on)
        return st.copy(subscriptions = st.subscriptions.map { if (it.id == id) new else it }, manualExpenses = if (e == null) st.manualExpenses else st.manualExpenses.plusOnce(e))
    }

    /** Undoes [pay]: puts [old] back as it was before, and takes away the expense it made. */
    fun unpay(st: State, old: Subscription): State {
        val made = if (old.isExpense) expenseId(old, old.nextRenewal) else null
        return st.copy(subscriptions = st.subscriptions.map { if (it.id == old.id) old else it }, manualExpenses = if (made == null) st.manualExpenses else st.manualExpenses.filter { it.id != made })
    }

    /**
     * An expense that starts to repeat: [e] is its first payment and [s] holds how it repeats. Its next date is the first one from [ref] on;
     * dates that went by before are not made up. An expense dated after [ref] is not spent yet: it waits for its day.
     */
    fun startRepeating(st: State, e: ManualExpense, s: Subscription, ref: String = Dates.today()): State {
        var sub = s.copy(kind = SubKind.EXPENSE, amount = e.amount, categoryId = e.categoryId, accountId = e.accountId, foreign = e.foreign, nextRenewal = e.date, anchorDay = Engine.anchorDayOf(e.date))
        val rest = st.manualExpenses.filter { it.id != e.id }
        if (e.date > ref) return st.copy(subscriptions = listOf(sub) + st.subscriptions, manualExpenses = rest)
        var next = after(sub, e.date)
        while (next < ref) next = after(sub, next)
        sub = sub.copy(nextRenewal = next)
        if (!Engine.runsOn(sub, next)) sub = sub.copy(status = SubStatus.CANCELLED, cancelledAt = ref)
        val i = st.manualExpenses.indexOfFirst { it.id == e.id }.coerceAtLeast(0)
        return st.copy(subscriptions = listOf(sub) + st.subscriptions, manualExpenses = rest.take(i) + e.copy(repeatId = sub.id) + rest.drop(i))
    }

    /**
     * A bill that comes once is a task with an amount and a date. [s] holds what the form of a bill says; what else [t] has stays.
     * A later date than before counts as moved, as in the form of a task.
     */
    fun once(t: Task, s: Subscription): Task {
        val due = s.nextRenewal.ifEmpty { null }
        val moved = if (due != null && !t.dueDate.isNullOrEmpty()) TaskFlow.moveTask(t, due) else t.copy(dueDate = due)
        return moved.copy(title = s.name.trim(), amount = s.amount, foreign = s.foreign, categoryId = s.categoryId, accountId = s.accountId, autopay = if (s.autopay == true) true else null, reminders = s.reminders)
    }

    data class Paid(val name: String, val amount: Double, val date: String)
    data class AutopayResult(val state: State, val paid: List<Paid>)

    /** The id of what autopay records for [item] on [due]. The same on every device: two phones that both do it before they have synced must not count the cost twice. */
    const val AUTO = "auto:"
    private fun autoId(item: String, due: String) = "$AUTO$item:$due"

    /** Records autopay bills and renewals whose date has come. Returns the new state and what was paid. */
    fun processAutopay(d: State, ref: String = Dates.today()): AutopayResult {
        val paid = mutableListOf<Paid>()
        var spent = d.manualExpenses
        val subs = d.subscriptions.map { s ->
            var x = s
            var g = 0
            while (g < 60 && x.autopay == true && x.status == SubStatus.ACTIVE && x.nextRenewal <= ref) {
                val id = autoId(x.id, x.nextRenewal)
                // recorded before, and the date was set back since: what was paid then stays as it is
                val again = x.payments.takeIf { l -> l.any { it.id == id } }
                if (again == null) paid += Paid(x.name, x.amount, x.nextRenewal)
                if (x.isExpense) { val (e, next) = spend(x, x.nextRenewal); spent = spent.plusOnce(e); x = next }
                else x = Engine.renewSub(x, x.nextRenewal, id).let { n -> if (again == null) n else n.copy(payments = again) }
                g++
            }
            x
        }
        val tasks = d.tasks.map { t ->
            var x = t
            var g = 0
            while (g < 60 && x.autopay == true && (x.amount ?: 0.0) != 0.0 && x.status == TaskStatus.ACTIVE && x.dueDate != null && x.dueDate!! <= ref) {
                val cost = x.amount; val id = autoId(x.id, x.dueDate!!)
                val again = x.history.takeIf { l -> l.any { it.id == id } }
                if (again == null) paid += Paid(x.title, x.amount!!, x.dueDate!!)
                x = Engine.completeTask(x, x.dueDate!!) { it.copy(id = id, cost = cost, notes = "Autopay") }.let { n -> if (again == null) n else n.copy(history = again) }
                g++
            }
            x
        }
        return AutopayResult(d.copy(subscriptions = subs, tasks = tasks, manualExpenses = spent), paid)
    }

    data class ByCat(val id: String, val name: String, val color: String, val amount: Double, val prev: Double)
    data class MonthReport(
        val month: String,
        val from: String,
        val to: String,
        val income: Double,
        val spent: Double,
        val saved: Double,
        val rate: Double,
        val prevSpent: Double,
        val avg3: Double,
        val byCat: List<ByCat>,
        /** keys: task, service, subscription, repeat, manual, group */
        val bySource: Map<String, Double>,
        val top: List<Expense>,
        val daily: List<Double>,
    )

    private fun sum(xs: List<Double>): Double = xs.fold(0.0) { n, e -> n + e }

    fun monthReport(st: State, month: String): MonthReport {
        val from = "$month-01"
        val to = Dates.addDays(Dates.addMonths(from, 1), -1)
        val cur = Finance.spentIn(st, Range(from, to))
        val prevFrom = Dates.addMonths(from, -1)
        val prev = Finance.spentIn(st, Range(prevFrom, Dates.addDays(from, -1)))
        val income = sum(Finance.incomeIn(st, Range(from, to)).map { it.amount })
        val spent = sum(cur.map { it.amount })
        val past3 = (1..3).map { k ->
            val f = Dates.addMonths(from, -k)
            sum(Finance.spentIn(st, Range(f, Dates.addDays(Dates.addMonths(f, 1), -1))).map { it.amount })
        }
        val cats = st.categories.associateBy { it.id }
        class Row(val id: String, val name: String, val color: String, var amount: Double = 0.0, var prev: Double = 0.0)
        val by = LinkedHashMap<String, Row>()
        fun row(id: String?): Row {
            val k = if (!id.isNullOrEmpty() && cats[id] != null) id else "other"
            return by.getOrPut(k) { Row(k, cats[k]?.name ?: "Other", cats[k]?.color ?: "#7f7f7f") }
        }
        for (e in cur) row(e.categoryId).amount += e.amount
        for (e in prev) row(e.categoryId).prev += e.amount
        val bySource = linkedMapOf("task" to 0.0, "service" to 0.0, "subscription" to 0.0, "repeat" to 0.0, "manual" to 0.0, "group" to 0.0)
        for (e in cur) bySource[e.source] = (bySource[e.source] ?: Double.NaN) + e.amount
        val days = Dates.diffDays(from, to) + 1
        val daily = MutableList(days) { 0.0 }
        for (e in cur) daily[Dates.diffDays(from, e.date)] += e.amount
        return MonthReport(
            month, from, to, income, spent, income - spent, if (income > 0) (income - spent) / income else 0.0,
            sum(prev.map { it.amount }), sum(past3) / 3,
            by.values.filter { it.amount != 0.0 || it.prev != 0.0 }.sortedByDescending { it.amount }.map { ByCat(it.id, it.name, it.color, it.amount, it.prev) },
            bySource, cur.sortedByDescending { it.amount }.take(5), daily,
        )
    }

    /** Months that have any spending or income, newest first (always includes this month). */
    fun reportMonths(st: State, ref: String = Dates.today()): List<String> {
        val set = LinkedHashSet<String>()
        set += ref.take(7)
        for (e in Engine.expenses(st)) set += e.date.take(7)
        for (i in st.incomes) for (r in i.receipts) set += r.date.take(7)
        return set.filter { it <= ref.take(7) }.sorted().reversed()
    }

    data class GoalInfo(
        val saved: Double,
        val left: Double,
        val pct: Double,
        val daysLeft: Int?,
        val perMonth: Double?,
        val pace: Double,
        val eta: String?,
        val done: Boolean,
        val late: Boolean,
    )

    fun goalInfo(g: SavingsGoal, ref: String = Dates.today()): GoalInfo {
        val saved = g.deposits.fold(0.0) { n, p -> n + p.amount }
        val left = max(0.0, g.target - saved)
        val pct = if (g.target > 0) minOf(1.0, saved / g.target) else 0.0
        val daysLeft = if (!g.targetDate.isNullOrEmpty()) Dates.diffDays(ref, g.targetDate) else null
        val monthsLeft = daysLeft?.let { max(0.0, it / 30.4375) }
        val perMonth = if (monthsLeft == null || left == 0.0) null else left / max(1.0, ceil(monthsLeft))
        // pace from the last 90 days of deposits
        val recent = g.deposits.filter { Dates.diffDays(it.date, ref) <= 90 }.fold(0.0) { n, p -> n + p.amount }
        // need about a month of history before a pace means anything
        val first = g.deposits.fold<_, String?>(null) { m, p -> if (m == null || p.date < m) p.date else m }
        val enough = first != null && Dates.diffDays(first, ref) >= 30
        val pace = if (enough) recent / 3 else 0.0
        val eta = if (left == 0.0) ref else if (pace > 0) Dates.addDays(ref, ceil((left / pace) * 30.4375).toInt()) else null
        return GoalInfo(
            saved, left, pct, daysLeft, perMonth, pace, eta, left == 0.0 && g.target > 0,
            !g.targetDate.isNullOrEmpty() && eta != null && eta > g.targetDate,
        )
    }
}
