package com.lifora.app.domain

import com.lifora.app.model.SavingsGoal
import com.lifora.app.model.State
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
    )

    private val DAYS = mapOf("day" to 1.0, "week" to 7.0, "month" to 30.4375, "year" to 365.25)

    fun bills(st: State): List<Bill> {
        val out = mutableListOf<Bill>()
        for (s in st.subscriptions) {
            if (s.status == SubStatus.CANCELLED) continue
            out += Bill(
                "sub", s.id, s.name, s.amount, "every ${Dates.unitLabel(s.cycleEvery, s.cycleUnit)}", Engine.subDue(s),
                s.autopay == true, s.categoryId, if (s.status == SubStatus.PAUSED) 0.0 else Engine.monthlyEquivalent(s),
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
            )
        }
        return out.sortedWith { a, b -> JsCompat.localeCompare(a.next ?: "9999", b.next ?: "9999") }
    }

    /** [s] after "Paid" on [on]; for a trial, after "Keep": it becomes a normal subscription. */
    fun paidOrKept(s: Subscription, on: String = Dates.today()): Subscription =
        if (s.status == SubStatus.TRIAL) s.copy(status = SubStatus.ACTIVE, nextRenewal = s.trialEnds ?: s.nextRenewal, trialEnds = null) else Engine.renewSub(s, on)

    data class Paid(val name: String, val amount: Double, val date: String)
    data class AutopayResult(val state: State, val paid: List<Paid>)

    /** Records autopay bills and renewals whose date has come. Returns the new state and what was paid. */
    fun processAutopay(d: State, ref: String = Dates.today()): AutopayResult {
        val paid = mutableListOf<Paid>()
        val subs = d.subscriptions.map { s ->
            var x = s
            var g = 0
            while (g < 60 && x.autopay == true && x.status == SubStatus.ACTIVE && x.nextRenewal <= ref) {
                paid += Paid(x.name, x.amount, x.nextRenewal)
                x = Engine.renewSub(x, x.nextRenewal)
                g++
            }
            x
        }
        val tasks = d.tasks.map { t ->
            var x = t
            var g = 0
            while (g < 60 && x.autopay == true && (x.amount ?: 0.0) != 0.0 && x.status == TaskStatus.ACTIVE && x.dueDate != null && x.dueDate!! <= ref) {
                paid += Paid(x.title, x.amount!!, x.dueDate!!)
                val cost = x.amount
                x = Engine.completeTask(x, x.dueDate!!) { it.copy(cost = cost, notes = "Autopay") }
                g++
            }
            x
        }
        return AutopayResult(d.copy(subscriptions = subs, tasks = tasks), paid)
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
        /** keys: task, service, subscription, manual, group */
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
        val bySource = linkedMapOf("task" to 0.0, "service" to 0.0, "subscription" to 0.0, "manual" to 0.0, "group" to 0.0)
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
