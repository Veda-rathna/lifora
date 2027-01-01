package com.lifora.app.domain

import com.lifora.app.model.Asset
import com.lifora.app.model.Schedule
import com.lifora.app.model.State
import com.lifora.app.model.SubStatus
import com.lifora.app.model.TaskStatus

/** What the wide pages of the computer app show beside their lists: what comes in the next months, and what happened in the last ones. */
object Outlook {
    /** One calendar month ("YYYY-MM") and its amount. */
    data class Month(val month: String, val amount: Double)
    data class Service(val schedule: Schedule, val asset: Asset, val info: MaintInfo)
    data class Named(val name: String, val amount: Double)

    /** The dates from [first] to [end]. One already late counts once, for today. */
    private fun dates(first: String, ref: String, end: String, next: ((String) -> String)?): List<String> {
        val out = mutableListOf<String>()
        var d = first
        if (d < ref) {
            out += ref
            if (next == null) return out
            var guard = 0
            while (d <= ref && guard++ < 2000) { val n = next(d); if (n <= d) return out; d = n }
        }
        while (d <= end) {
            out += d
            val n = next?.invoke(d) ?: break
            if (n <= d) break
            d = n
        }
        return out
    }

    private fun monthsAhead(n: Int, ref: String): List<Range> = Finance.monthsBack(n, Dates.addMonths(ref.take(8) + "01", n - 1))

    private fun byMonth(months: List<Range>, all: List<Obligation>): List<Month> =
        months.map { r -> Month(Dates.monthKey(r.from), roundMoney(all.filter { Finance.inRange(it.date, r) }.sumOf { it.amount })) }

    /** Every bill still to pay up to [end]: subscriptions and tasks with an amount, by date. */
    fun billsUntil(st: State, end: String, ref: String = Dates.today()): List<Obligation> {
        val out = mutableListOf<Obligation>()
        for (s in st.subscriptions) {
            if (s.status == SubStatus.CANCELLED || s.status == SubStatus.PAUSED) continue
            val first = Engine.subDue(s) ?: continue
            for (d in dates(first, ref, end) { Dates.addInterval(it, s.cycleEvery, s.cycleUnit, s.anchorDay) }) if (Engine.runsOn(s, d)) out += Obligation(d, s.name, s.amount)
        }
        for (t in st.tasks) {
            val amount = t.amount
            val due = t.dueDate
            if (t.status != TaskStatus.ACTIVE || amount == null || amount == 0.0 || due.isNullOrEmpty()) continue
            val r = t.recurrence
            for (d in dates(due, ref, end, r?.let { rule -> { d: String -> ScheduleRules.stepRecurrence(d, rule, t.skips) } })) out += Obligation(d, t.title, amount)
        }
        return out.sortedBy { it.date }
    }

    /** [all] to show as a list: what comes more than four times in it (milk every morning) stands there once, with its first date. */
    fun onceIfOften(all: List<Obligation>): List<Obligation> {
        val often = all.groupingBy { it.label }.eachCount().filterValues { it > 4 }.keys
        val seen = HashSet<String>()
        return all.filter { it.label !in often || seen.add(it.label) }
    }

    /** What the bills come to in this month and the ones after it, [n] in all. */
    fun billMonths(st: State, n: Int = 12, ref: String = Dates.today()): List<Month> =
        monthsAhead(n, ref).let { m -> byMonth(m, billsUntil(st, m.last().to, ref)) }

    /** Renewals with a cost up to [end], by date; the ones that are not renewed are left out. */
    fun renewalsUntil(st: State, end: String, ref: String = Dates.today()): List<Obligation> = st.renewals.flatMap { r ->
        val cost = r.cost ?: 0.0
        if (r.notRenewing == true || r.expires.isEmpty()) emptyList()
        else dates(r.expires, ref, end, if (r.every == null || r.every == 0 || r.unit.isNullOrEmpty()) null else { d -> Renewals.nextExpiry(d, r.every, r.unit) ?: d }).map { Obligation(it, r.title, cost) }
    }.sortedBy { it.date }

    fun renewalMonths(st: State, n: Int = 12, ref: String = Dates.today()): List<Month> =
        monthsAhead(n, ref).let { m -> byMonth(m, renewalsUntil(st, m.last().to, ref)) }

    /** Every service plan with its asset, the most urgent first. */
    fun services(st: State, ref: String = Dates.today()): List<Service> {
        val order = listOf("overdue", "due", "soon", "ok", "none")
        val byId = st.assets.associateBy { it.id }
        return st.schedules.mapNotNull { s -> byId[s.assetId]?.let { Service(s, it, Engine.maintInfo(s, it, ref)) } }
            .sortedWith(compareBy({ order.indexOf(it.info.status) }, { it.info.effectiveDate ?: "9999" }, { it.schedule.title }))
    }

    /** Service costs of the last [n] months, this one included. */
    fun serviceMonths(st: State, n: Int = 12, ref: String = Dates.today()): List<Month> {
        val all = st.schedules.flatMap { s -> s.records.map { Obligation(it.date, s.title, it.cost ?: 0.0) } }
        return byMonth(Finance.monthsBack(n, ref), all)
    }

    /** Income received in each of the last [n] months. */
    fun incomeMonths(st: State, n: Int = 12, ref: String = Dates.today()): List<Month> =
        byMonth(Finance.monthsBack(n, ref), st.incomes.flatMap { i -> i.receipts.map { Obligation(it.date, i.name, it.amount) } })

    /** What was in the savings goals at the end of each of the last [n] months. */
    fun savedMonths(st: State, n: Int = 12, ref: String = Dates.today()): List<Month> {
        val all = st.savingsGoals.flatMap { it.deposits }
        return Finance.monthsBack(n, ref).map { r -> Month(Dates.monthKey(r.from), roundMoney(all.filter { it.date.take(10) <= r.to }.sumOf { it.amount })) }
    }

    /** This month's spending in the categories that no running budget watches, the largest first. Empty when a budget watches all spending. */
    fun unbudgeted(st: State, ref: String = Dates.today()): List<Named> {
        val live = st.budgets.filter { Finance.inRange(ref, Finance.periodRange(it.period, ref, it.start, it.end)) }
        if (live.any { it.categoryId.isNullOrEmpty() }) return emptyList()
        val watched = live.map { it.categoryId }.toSet()
        return Finance.spentIn(st, Finance.periodRange("month", ref)).filter { it.categoryId !in watched }.groupBy { it.categoryId }
            .map { (id, l) -> Named(st.categories.find { it.id == id }?.name ?: "No category", roundMoney(l.sumOf { it.amount })) }.filter { it.amount > 0 }.sortedByDescending { it.amount }
    }
}
