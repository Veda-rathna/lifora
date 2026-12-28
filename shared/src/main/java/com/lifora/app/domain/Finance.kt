package com.lifora.app.domain

import com.lifora.app.model.Budget
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.Payment
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.State
import kotlin.math.ceil

data class Range(val from: String, val to: String)

/** One income receipt with the name and type of its source (a Payment plus name/type). */
data class IncomeReceipt(val id: String, val date: String, val amount: Double, val name: String, val type: String, val foreign: com.lifora.app.model.Foreign? = null)

data class BudgetInfo(
    val range: Range,
    /** amount plus any money carried over from last month */
    val limit: Double,
    val carried: Double,
    val spent: Double,
    val left: Double,
    val pct: Double,
    val daysTotal: Int,
    val daysLeft: Int,
    /** how much can be spent per day for the rest of the period */
    val perDay: Double,
    /** spend at the end of the period if the current pace continues */
    val projected: Double,
    /** 'ok' | 'warn' | 'over' */
    val state: String,
)

data class BudgetSuggestion(val categoryId: String, val name: String, val avg: Double, val suggested: Double, val hasBudget: Boolean)
data class BudgetSuggestions(val rows: List<BudgetSuggestion>, val fullMonths: Int)
data class BudgetHint(val name: String, val left: Double, val daysLeft: Int, val after: Double, val over: Boolean)
data class ExpectedIncome(val date: String, val name: String, val amount: Double)

/** Income, budgets and period maths, ported from src/lib/finance.ts. */
object Finance {
    /** The period window that contains [ref]. Weeks run Monday to Sunday. [period] is a model BudgetPeriod string. */
    fun periodRange(period: String, ref: String = Dates.today(), start: String? = null, end: String? = null): Range {
        val (y, m, _) = Dates.parse(ref)
        return when (period) {
            "week" -> {
                val dow = (Dates.weekday(ref) + 6) % 7
                val from = Dates.addDays(ref, -dow)
                Range(from, Dates.addDays(from, 6))
            }
            "month" -> {
                val from = Dates.fmt(y, m, 1)
                Range(from, Dates.addDays(Dates.addMonths(from, 1), -1))
            }
            "quarter" -> {
                val qm = ((m - 1) / 3) * 3 + 1
                val from = Dates.fmt(y, qm, 1)
                Range(from, Dates.addDays(Dates.addMonths(from, 3), -1))
            }
            "year" -> Range(Dates.fmt(y, 1, 1), Dates.fmt(y, 12, 31))
            else -> Range(start ?: ref, end ?: start ?: ref) // 'custom'
        }
    }

    fun shiftRange(period: String, r: Range, n: Int): Range {
        if (period == "week") return Range(Dates.addDays(r.from, 7 * n), Dates.addDays(r.to, 7 * n))
        if (period == "custom") {
            val len = Dates.diffDays(r.from, r.to) + 1
            return Range(Dates.addDays(r.from, len * n), Dates.addDays(r.to, len * n))
        }
        val months = when (period) { "month" -> 1; "quarter" -> 3; else -> 12 }
        val from = Dates.addMonths(r.from, months * n)
        return Range(from, Dates.addDays(Dates.addMonths(from, months), -1))
    }

    fun inRange(d: String, r: Range): Boolean = d >= r.from && d <= r.to

    fun spentIn(st: State, r: Range, categoryId: String? = null): List<Expense> =
        Engine.expenses(st).filter { inRange(it.date, r) && (categoryId.isNullOrEmpty() || it.categoryId == categoryId) }

    /** Income receipts in a range, newest first. */
    fun incomeIn(st: State, r: Range): List<IncomeReceipt> =
        st.incomes.flatMap { i -> i.receipts.filter { inRange(it.date, r) }.map { IncomeReceipt(it.id, it.date, it.amount, i.name, i.type, it.foreign) } }
            .sortedByDescending { it.date }

    /** Received money (gifts, refunds, cashback...) in a range, newest first. Not income. */
    fun receivedIn(st: State, r: Range): List<ReceivedMoney> =
        st.received.filter { inRange(it.date, r) }.sortedByDescending { it.date }

    /** Unspent money carried into this month (at most one month's worth, from the month before only). */
    private fun carryOver(st: State, b: Budget, range: Range): Double {
        if (b.period != "month" || b.rollover != true) return 0.0
        val prev = shiftRange("month", range, -1)
        if (b.createdAt > prev.to) return 0.0
        val prevSpent = spentIn(st, prev, b.categoryId).fold(0.0) { s, e -> s + e.amount }
        return maxOf(0.0, minOf(b.amount, b.amount - prevSpent))
    }

    fun budgetInfo(st: State, b: Budget, ref: String = Dates.today()): BudgetInfo {
        val range = periodRange(b.period, ref, b.start, b.end)
        val spent = spentIn(st, range, b.categoryId).fold(0.0) { s, e -> s + e.amount }
        val carried = carryOver(st, b, range)
        val limit = b.amount + carried
        val daysTotal = Dates.diffDays(range.from, range.to) + 1
        val elapsed = minOf(daysTotal, maxOf(1, Dates.diffDays(range.from, ref) + 1))
        val daysLeft = maxOf(0, Dates.diffDays(ref, range.to) + 1)
        val left = limit - spent
        val pct = if (limit > 0) spent / limit else 0.0
        val projected = if (ref < range.from) 0.0 else (spent / elapsed) * daysTotal
        return BudgetInfo(
            range = range, limit = limit, carried = carried, spent = spent, left = left, pct = pct, daysTotal = daysTotal, daysLeft = daysLeft,
            perDay = if (daysLeft != 0) maxOf(0.0, left) / daysLeft else 0.0,
            projected = projected,
            state = if (pct >= 1) "over" else if (pct >= (b.warnAt ?: 0.8) || projected > limit * 1.05) "warn" else "ok",
        )
    }

    /** Spending is on course to pass the limit before the period ends (not shown in the first 5 days). */
    fun paceOver(info: BudgetInfo, ref: String = Dates.today()): Boolean =
        info.projected > info.limit && Dates.diffDays(info.range.from, ref) + 1 >= 6 && info.pct < 1

    /** Suggest monthly budgets from the average of the last 3 full calendar months. */
    fun suggestBudgets(st: State, ref: String = Dates.today()): BudgetSuggestions {
        val months = monthsBack(4, ref).take(3)
        val all = Engine.expenses(st)
        val earliest = all.fold("9999-12-31") { m, e -> if (e.date < m) e.date else m }
        val full = months.filter { earliest <= it.from }
        if (full.isEmpty()) return BudgetSuggestions(emptyList(), 0)
        val totals = LinkedHashMap<String, Double>()
        for (e in all) {
            val c = e.categoryId
            if (!c.isNullOrEmpty() && full.any { inRange(e.date, it) }) totals[c] = (totals[c] ?: 0.0) + e.amount
        }
        val rows = mutableListOf<BudgetSuggestion>()
        for ((categoryId, sum) in totals) {
            val avg = sum / full.size
            if (avg < 200) continue
            rows += BudgetSuggestion(
                categoryId, st.categories.find { it.id == categoryId }?.name ?: "Other", avg, ceil(avg / 500) * 500,
                st.budgets.any { it.categoryId == categoryId && it.period == "month" },
            )
        }
        return BudgetSuggestions(rows.sortedByDescending { it.avg }, full.size)
    }

    /** What the budget covering this category looks like, and how it changes with one more expense. */
    fun budgetHint(st: State, categoryId: String, amount: Double, ref: String = Dates.today()): BudgetHint? {
        val live = st.budgets.filter { b ->
            val r = periodRange(b.period, ref, b.start, b.end)
            ref >= r.from && ref <= r.to
        }
        val b = live.find { it.categoryId == categoryId } ?: live.find { it.categoryId.isNullOrEmpty() } ?: return null
        val info = budgetInfo(st, b, ref)
        val after = info.left - amount
        return BudgetHint(b.name, info.left, info.daysLeft, after, after < 0)
    }

    /** Mark a repeating income (salary) as received and move to the next pay date. Returns the updated income. */
    fun receiveIncome(i: IncomeSource, on: String = Dates.today(), amount: Double = i.amount): IncomeSource {
        val receipts = listOf(Payment(Ids.uid(), on, amount, i.accountId, Foreigns.again(i.foreign, amount))) + i.receipts
        val every = i.every
        val unit = i.unit
        val nextDate = i.nextDate
        if (every == null || every == 0 || unit.isNullOrEmpty() || nextDate.isNullOrEmpty()) return i.copy(receipts = receipts)
        var next = Dates.addInterval(nextDate, every, unit, i.anchorDay)
        while (next <= on) next = Dates.addInterval(next, every, unit, i.anchorDay)
        return i.copy(receipts = receipts, nextDate = next, snoozedUntil = null)
    }

    fun monthlyIncome(i: IncomeSource): Double {
        val every = i.every
        val unit = i.unit
        if (!i.active || every == null || every == 0 || unit.isNullOrEmpty()) return 0.0
        val perDay = (when (unit) { "day" -> 1.0; "week" -> 7.0; "month" -> 30.4375; "year" -> 365.25; else -> Double.NaN }) * every
        return (i.amount / perDay) * 30.4375
    }

    /** Expected income dates inside a range (for planning). */
    fun expectedIncome(st: State, r: Range): List<ExpectedIncome> {
        val rows = mutableListOf<ExpectedIncome>()
        for (i in st.incomes) {
            val every = i.every
            val unit = i.unit
            val first = i.nextDate
            if (!i.active || every == null || every == 0 || unit.isNullOrEmpty() || first.isNullOrEmpty()) continue
            var d: String = first
            var guard = 0
            while (d <= r.to && guard++ < 400) {
                if (d >= r.from) rows += ExpectedIncome(d, i.name, i.amount)
                d = Dates.addInterval(d, every, unit, i.anchorDay)
            }
        }
        return rows.sortedBy { it.date }
    }

    /** The last [n] calendar months ending with the month of [ref], oldest first. */
    fun monthsBack(n: Int, ref: String = Dates.today()): List<Range> {
        val first = ref.take(8) + "01"
        return List(n) { k ->
            val from = Dates.addMonths(first, k - n + 1)
            Range(from, Dates.addDays(Dates.addMonths(from, 1), -1))
        }
    }
}
