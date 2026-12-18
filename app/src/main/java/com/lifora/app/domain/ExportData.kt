package com.lifora.app.domain

import com.lifora.app.model.Asset
import com.lifora.app.model.Goal
import com.lifora.app.model.Habit
import com.lifora.app.model.Recurrence
import com.lifora.app.model.SavingsGoal
import com.lifora.app.model.State
import com.lifora.app.model.Task

/** A column of an export sheet (web `SheetColumn`). [type] is 'string', 'number', 'date' or 'money'. */
data class SheetColumn(val key: String, val header: String, val type: String, val width: Int)

/** One export table (web `Sheet`). A cell (row value) is `null`, a `String` or a `Double`. */
data class Sheet(val name: String, val columns: List<SheetColumn>, val rows: List<Map<String, Any?>>)

data class CategoryAmount(val name: String, val amount: Double, val pct: Int)
data class BudgetLine(val name: String, val limit: Double, val spent: Double, val left: Double, val pct: Int)
data class BillLine(val name: String, val date: String, val amount: Double)
data class TopExpense(val date: String, val label: String, val amount: Double)

/** Web `MonthReport` of exportData.ts. [netWorth] is null when unknown. */
data class MonthReport(
    val month: String,
    val range: Range,
    val income: Double,
    val spent: Double,
    val byCategory: List<CategoryAmount>,
    val budgets: List<BudgetLine>,
    val billsPaid: List<BillLine>,
    val billsDue: List<BillLine>,
    val netWorth: Double?,
    val topExpenses: List<TopExpense>,
)

/** Turns the app state into plain tables for Excel and PDF export, ported from src/lib/exportData.ts. Pure: no files, no libraries. */
object ExportData {
    private fun round2(n: Double): Double = JsCompat.round(n * 100) / 100.0
    private fun col(key: String, header: String, type: String = "string", width: Int = 16) = SheetColumn(key, header, type, width)

    private val WEEKDAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    /** WEEKDAYS[d].join(): an unknown day gives an empty string */
    private fun wd(d: Int) = WEEKDAYS.getOrNull(d) ?: ""

    /** Plain words for how a task or bill repeats. */
    fun repeatText(r: Recurrence?): String {
        if (r == null) return ""
        val w = r.weekdays
        if (w?.size == 5 && r.every == 1) return "Weekdays"
        if (w?.size == 2 && r.every == 1) return "Weekends"
        if (!w.isNullOrEmpty()) return w.joinToString(", ") { wd(it) }
        if (r.every == 1) return mapOf("day" to "Daily", "week" to "Weekly", "month" to "Monthly", "year" to "Yearly")[r.unit] ?: ""
        return "Every ${Dates.unitLabel(r.every, r.unit)}"
    }

    private fun cap(s: String) = if (s.isEmpty()) s else s.substring(0, 1).uppercase() + s.substring(1)
    private fun inR(d: String?, r: Range?) = r == null || (!d.isNullOrEmpty() && Finance.inRange(d, r))

    /**
     * Array.prototype.sort as V8 runs it for a comparator that is not consistent on ties
     * (`(a, b) => a.date < b.date ? 1 : -1` never returns 0): run detection plus binary insertion, which is exactly V8's TimSort for
     * fewer than 64 items; longer lists use the same runs of 32+ merged left to right (ties may then differ from V8).
     */
    private fun <T> jsSort(list: List<T>, cmp: (T, T) -> Int): List<T> {
        val a = list.toMutableList()
        val n = a.size
        if (n < 2) return a
        var minRun = n; var r = 0
        while (minRun >= 64) { r = r or (minRun and 1); minRun = minRun shr 1 }
        minRun += r
        val runs = ArrayList<Pair<Int, Int>>()
        var low = 0
        var remaining = n
        while (remaining != 0) {
            var runLen: Int
            // CountAndMakeRun
            if (low + 1 == low + remaining) runLen = 1 else {
                runLen = 2
                val desc = cmp(a[low + 1], a[low]) < 0
                var prev = a[low + 1]
                var idx = low + 2
                while (idx < low + remaining) {
                    val cur = a[idx]
                    val order = cmp(cur, prev)
                    if (desc) { if (order >= 0) break } else { if (order < 0) break }
                    prev = cur; runLen++; idx++
                }
                if (desc) a.subList(low, low + runLen).reverse()
            }
            if (runLen < minRun) {
                val forced = minOf(minRun, remaining)
                var start = low + runLen
                while (start < low + forced) {
                    var left = low; var right = start
                    val pivot = a[start]
                    while (left < right) { val mid = left + ((right - left) shr 1); if (cmp(pivot, a[mid]) < 0) right = mid else left = mid + 1 }
                    for (p in start downTo left + 1) a[p] = a[p - 1]
                    a[left] = pivot
                    start++
                }
                runLen = forced
            }
            runs.add(low to runLen)
            low += runLen; remaining -= runLen
        }
        // merge neighbouring runs left to right
        var merged = a.subList(runs[0].first, runs[0].first + runs[0].second).toList()
        for (k in 1 until runs.size) {
            val right = a.subList(runs[k].first, runs[k].first + runs[k].second)
            val out = ArrayList<T>(merged.size + right.size)
            var i = 0; var j = 0
            while (i < merged.size && j < right.size) { if (cmp(right[j], merged[i]) < 0) out.add(right[j++]) else out.add(merged[i++]) }
            while (i < merged.size) out.add(merged[i++])
            while (j < right.size) out.add(right[j++])
            merged = out
        }
        return merged
    }

    private val NEWEST_FIRST: (String, String) -> Int = { a, b -> if (a < b) 1 else -1 }

    fun sheets(st: State, range: Range? = null, ref: String = Dates.today()): List<Sheet> {
        val cat = st.categories.associate { it.id to it.name }
        fun catName(id: String?) = if (!id.isNullOrEmpty()) cat[id] ?: "" else ""
        val out = ArrayList<Sheet>()
        fun add(name: String, columns: List<SheetColumn>, rows: List<Map<String, Any?>>) { if (rows.isNotEmpty()) out.add(Sheet(name, columns, rows)) }
        val goalName = st.goals.associate { it.id to it.name }
        val assetName = st.assets.associate { it.id to it.name }

        add("Tasks", listOf(
            col("title", "Task", "string", 32), col("category", "Category"), col("priority", "Priority", "string", 10), col("status", "Status", "string", 10),
            col("due", "Due date", "date", 13), col("time", "Time", "string", 8), col("repeat", "Repeats", "string", 16), col("amount", "Amount", "money", 12),
            col("goal", "Goal"), col("tags", "Tags"), col("notes", "Notes", "string", 40),
        ), st.tasks.map { t ->
            linkedMapOf<String, Any?>(
                "title" to t.title, "category" to catName(t.categoryId), "priority" to cap(t.priority), "status" to cap(t.status),
                "due" to t.dueDate, "time" to (t.dueTime ?: ""), "repeat" to repeatText(t.recurrence), "amount" to t.amount,
                "goal" to if (!t.goalId.isNullOrEmpty()) goalName[t.goalId] ?: "" else "", "tags" to (t.tags ?: emptyList()).joinToString(", "), "notes" to (t.notes ?: ""),
            )
        })

        val bills = ArrayList<Map<String, Any?>>()
        for (t in st.tasks) if ((t.amount ?: 0.0) != 0.0 && t.status == "active") bills.add(linkedMapOf("name" to t.title, "amount" to t.amount, "next" to t.dueDate, "repeat" to repeatText(t.recurrence), "autopay" to if (t.autopay == true) "Yes" else "No"))
        for (s in st.subscriptions) if (s.status != "cancelled") bills.add(linkedMapOf("name" to s.name, "amount" to s.amount, "next" to s.nextRenewal, "repeat" to "Every ${Dates.unitLabel(s.cycleEvery, s.cycleUnit)}", "autopay" to if (s.autopay == true) "Yes" else "No"))
        add("Bills", listOf(col("name", "Bill", "string", 30), col("amount", "Amount", "money", 12), col("next", "Next date", "date", 13), col("repeat", "Repeats", "string", 16), col("autopay", "Autopay", "string", 9)), bills)

        val sourceWord = mapOf("task" to "Task cost", "service" to "Service", "subscription" to "Subscription", "manual" to "Manual", "group" to "Group share")
        add("Expenses", listOf(col("date", "Date", "date", 13), col("amount", "Amount", "money", 12), col("category", "Category"), col("note", "Note", "string", 34), col("source", "Source", "string", 14)),
            Engine.expenses(st).filter { inR(it.date, range) }.map { e ->
                linkedMapOf("date" to e.date, "amount" to e.amount, "category" to catName(e.categoryId), "note" to e.label, "source" to sourceWord[e.source])
            })

        data class Receipt(val date: String, val source: String, val type: String, val amount: Double)
        val receipts = jsSort(st.incomes.flatMap { i -> i.receipts.filter { inR(it.date, range) }.map { p -> Receipt(p.date, i.name, cap(i.type), p.amount) } }) { a, b -> NEWEST_FIRST(a.date, b.date) }
        add("Income", listOf(col("date", "Date", "date", 13), col("source", "Source", "string", 26), col("type", "Type", "string", 12), col("amount", "Amount", "money", 12)),
            receipts.map { linkedMapOf("date" to it.date, "source" to it.source, "type" to it.type, "amount" to it.amount) })

        val kindWord = mapOf("onetime" to "One-time", "gift" to "Gift", "refund" to "Refund", "cashback" to "Cashback", "reimbursed" to "Reimbursed")
        add("Received", listOf(col("date", "Date", "date", 13), col("kind", "Kind", "string", 14), col("from", "From", "string", 22), col("amount", "Amount", "money", 12), col("note", "Note", "string", 30)),
            jsSort(st.received.filter { inR(it.date, range) }) { a, b -> NEWEST_FIRST(a.date, b.date) }
                .map { x -> linkedMapOf("date" to x.date, "kind" to (kindWord[x.kind] ?: x.kind), "from" to (x.from ?: ""), "amount" to x.amount, "note" to (x.note ?: "")) })

        add("Subscriptions", listOf(col("name", "Name", "string", 28), col("amount", "Amount", "money", 12), col("cycle", "Every", "string", 12), col("next", "Next date", "date", 13), col("status", "Status", "string", 10), col("category", "Category"), col("autopay", "Autopay", "string", 9)),
            st.subscriptions.map { s -> linkedMapOf("name" to s.name, "amount" to s.amount, "cycle" to Dates.unitLabel(s.cycleEvery, s.cycleUnit), "next" to s.nextRenewal, "status" to cap(s.status), "category" to catName(s.categoryId), "autopay" to if (s.autopay == true) "Yes" else "No") })

        add("Budgets", listOf(col("name", "Budget", "string", 26), col("category", "Category"), col("period", "Period", "string", 10), col("limit", "Limit", "money", 12), col("spent", "Spent this period", "money", 16), col("left", "Left", "money", 12), col("warn", "Warn at (%)", "number", 11)),
            st.budgets.map { b ->
                val i = Finance.budgetInfo(st, b, ref)
                linkedMapOf("name" to b.name, "category" to if (!b.categoryId.isNullOrEmpty()) catName(b.categoryId) else "All spending", "period" to cap(b.period),
                    "limit" to round2(i.limit), "spent" to round2(i.spent), "left" to round2(i.left), "warn" to JsCompat.round((b.warnAt ?: 0.8) * 100).toDouble())
            })

        add("Savings", listOf(col("goal", "Goal", "string", 28), col("target", "Target", "money", 14), col("saved", "Saved", "money", 14), col("date", "Target date", "date", 13)),
            st.savingsGoals.map { g -> linkedMapOf("goal" to g.name, "target" to g.target, "saved" to round2(goalInfo(g, ref).saved), "date" to g.targetDate) })

        add("Owed", listOf(col("person", "Person", "string", 26), col("balance", "Balance", "money", 14), col("due", "Due date", "date", 13), col("note", "Note", "string", 30)),
            st.people.map { p -> linkedMapOf("person" to p.name, "balance" to Ledger.personBalance(p), "due" to p.dueDate, "note" to (p.note ?: "")) })
        val entryLabel = mapOf("lent" to "You lent", "repaid" to "They repaid", "borrowed" to "You borrowed", "paid" to "You repaid")
        add("Owed entries", listOf(col("person", "Person", "string", 26), col("date", "Date", "date", 13), col("kind", "Kind", "string", 14), col("amount", "Amount", "money", 12), col("note", "Note", "string", 30)),
            st.people.flatMap { p -> Ledger.sortedEntries(p.entries).map { e -> linkedMapOf("person" to p.name, "date" to e.date, "kind" to entryLabel[e.kind], "amount" to e.amount, "note" to (e.note ?: "")) } })

        val groupRows = ArrayList<Map<String, Any?>>()
        for (g in st.groups) {
            val who = g.members.associate { it.id to if (it.id == Ledger.ME) "You" else it.name }
            for (x in g.expenses) if (inR(x.date, range)) groupRows.add(linkedMapOf("group" to g.name, "date" to x.date, "title" to x.title, "amount" to x.amount, "paidBy" to (who[x.paidBy] ?: ""), "kind" to if (x.kind == "settle") "Settlement" else "Expense"))
        }
        add("Groups", listOf(col("group", "Group", "string", 22), col("date", "Date", "date", 13), col("title", "Title", "string", 28), col("amount", "Amount", "money", 12), col("paidBy", "Paid by", "string", 16), col("kind", "Kind", "string", 12)), groupRows)

        val marketLabel = mapOf("stocks" to "Stocks", "fno" to "F&O", "crypto" to "Crypto", "forex" to "Forex", "commodity" to "Commodity", "mf" to "Mutual funds", "other" to "Other")
        add("Trading", listOf(col("symbol", "Symbol", "string", 14), col("market", "Market", "string", 13), col("side", "Side", "string", 8), col("qty", "Quantity", "number", 10), col("entry", "Entry price", "money", 12), col("exit", "Exit price", "money", 12),
            col("entryDate", "Entry date", "date", 13), col("exitDate", "Exit date", "date", 13), col("fees", "Fees", "money", 10), col("pnl", "Profit or loss", "money", 14)),
            st.trades.filter { range == null || inR(it.entryDate, range) || inR(it.exitDate, range) }.map { t ->
                linkedMapOf("symbol" to t.symbol, "market" to marketLabel[t.market], "side" to if (t.side == "short") "Short" else "Long", "qty" to t.qty, "entry" to t.entryPrice,
                    "exit" to if (Ledger.isOpen(t)) null else t.exitPrice, "entryDate" to t.entryDate, "exitDate" to t.exitDate, "fees" to t.fees, "pnl" to Ledger.tradePnl(t))
            })

        val dep = st.settings.netWorthDepreciation != false
        add("Assets", listOf(col("name", "Name", "string", 26), col("type", "Type", "string", 12), col("make", "Make"), col("model", "Model"), col("id", "Identifier", "string", 18), col("date", "Purchase date", "date", 14), col("price", "Price", "money", 12), col("value", "Current value", "money", 14)),
            st.assets.map { a -> linkedMapOf("name" to a.name, "type" to cap(a.type), "make" to (a.make ?: ""), "model" to (a.model ?: ""), "id" to (a.identifier ?: ""), "date" to a.purchaseDate, "price" to a.purchasePrice, "value" to round2(assetValue(a, ref, dep))) })

        add("Renewals", listOf(col("title", "Title", "string", 28), col("kind", "Kind", "string", 22), col("asset", "Asset"), col("provider", "Provider"), col("number", "Number", "string", 18), col("expires", "Expires", "date", 13), col("cost", "Cost", "money", 12), col("status", "Status", "string", 12)),
            st.renewals.map { r ->
                linkedMapOf("title" to r.title, "kind" to (RENEWAL_KIND_LABELS[r.kind] ?: r.kind), "asset" to if (!r.assetId.isNullOrEmpty()) assetName[r.assetId] ?: "" else "", "provider" to (r.provider ?: ""), "number" to (r.number ?: ""),
                    "expires" to r.expires, "cost" to r.cost, "status" to if (r.notRenewing == true) "Not renewing" else if (r.expires < ref) "Expired" else "Active")
            })

        add("Habits", listOf(col("name", "Habit", "string", 26), col("days", "Days", "string", 22), col("time", "Time", "string", 8), col("done", "Done, last $HABIT_WINDOW days", "number", 18)),
            st.habits.filter { it.archived != true }.map { h ->
                var done = 0
                for (k in 0 until HABIT_WINDOW) { val d = Dates.addDays(ref, -k); if (d >= h.createdAt && plannedOn(h, d) && doneOn(h, d)) done++ }
                linkedMapOf("name" to h.name, "days" to if (!h.days.isNullOrEmpty()) h.days.joinToString(", ") { wd(it) } else "Every day", "time" to (h.time ?: ""), "done" to done.toDouble())
            })

        add("Goals", listOf(col("name", "Goal", "string", 28), col("date", "Target date", "date", 13), col("pct", "Progress (%)", "number", 13)),
            st.goals.map { g -> linkedMapOf("name" to g.name, "date" to g.targetDate, "pct" to JsCompat.round(goalProgress(st, g, ref).overall * 100).toDouble()) })

        val nwRows = monthlySeries(st, ref, 600).map { p ->
            val snap = st.netWorthSnaps.firstOrNull { it.id == p.month }
            val a = if (p.live || snap == null) netWorth(st, ref) else null
            linkedMapOf<String, Any?>("month" to p.month, "total" to p.total, "owned" to if (snap != null && !p.live) snap.assets else a?.assets ?: 0.0, "owed" to if (snap != null && !p.live) snap.liabilities else a?.liabilities ?: 0.0)
        }
        add("Net worth", listOf(col("month", "Month", "string", 12), col("total", "Net worth", "money", 14), col("owned", "Owned", "money", 14), col("owed", "Owed", "money", 14)), nwRows)

        return out
    }

    /* ---------- monthly report ---------- */

    fun monthReport(st: State, month: String, ref: String = Dates.today()): MonthReport {
        val range = Finance.periodRange("month", "$month-01")
        val all = Engine.expenses(st).filter { Finance.inRange(it.date, range) }
        val spent = round2(all.fold(0.0) { n, e -> n + e.amount })
        val income = round2(Finance.incomeIn(st, range).fold(0.0) { n, p -> n + p.amount })
        val cat = st.categories.associate { it.id to it.name }
        val by = LinkedHashMap<String, Double>()
        for (e in all) { val k = (if (!e.categoryId.isNullOrEmpty()) cat[e.categoryId] else null)?.takeIf { it.isNotEmpty() } ?: "No category"; by[k] = (by[k] ?: 0.0) + e.amount }
        val byCategory = by.map { (name, amount) -> CategoryAmount(name, round2(amount), if (spent != 0.0) JsCompat.round(amount / spent * 100).toInt() else 0) }.sortedByDescending { it.amount }
        // budgets measured as at the end of the month, or today for the current month
        val at = if (ref > range.to) range.to else if (ref < range.from) range.from else ref
        val budgets = st.budgets.map { b ->
            val i = Finance.budgetInfo(st, b, at)
            BudgetLine(b.name, round2(i.limit), round2(i.spent), round2(i.left), JsCompat.round(i.pct * 100).toInt())
        }
        val billsPaid = ArrayList<BillLine>()
        val billsDue = ArrayList<BillLine>()
        for (t in st.tasks) {
            val amount = t.amount
            if (amount == null || amount == 0.0) continue
            for (c in t.history) if (c.skipped != true && Finance.inRange(c.doneDate, range)) billsPaid.add(BillLine(t.title, c.doneDate, c.cost ?: amount))
            if (t.status == "active" && !t.dueDate.isNullOrEmpty() && Finance.inRange(t.dueDate, range)) billsDue.add(BillLine(t.title, t.dueDate, amount))
        }
        for (s in st.subscriptions) {
            for (p in s.payments) if (Finance.inRange(p.date, range)) billsPaid.add(BillLine(s.name, p.date, p.amount))
            if ((s.status == "active" || s.status == "trial") && Finance.inRange(s.nextRenewal, range)) billsDue.add(BillLine(s.name, s.nextRenewal, s.amount))
        }
        val byDate = Comparator<BillLine> { a, b -> JsCompat.localeCompare(a.date, b.date) }
        val paidSorted = billsPaid.sortedWith(byDate)
        val dueSorted = billsDue.sortedWith(byDate)
        val snap = st.netWorthSnaps.firstOrNull { it.id == month }
        val live = if (month == ref.take(7)) netWorth(st, ref) else null
        val nw: Double? = if (snap != null) snap.total else if (live != null && live.rows.isNotEmpty()) live.total else null
        val topExpenses = all.sortedByDescending { it.amount }.take(10).map { TopExpense(it.date, it.label, it.amount) }
        return MonthReport(month, range, income, spent, byCategory, budgets, paidSorted, dueSorted, nw, topExpenses)
    }

    // ---- TODO(merge): use RenewalRules / Renewals.RENEWAL_KINDS (renewals.ts; only the labels are copied here) ----
    private val RENEWAL_KIND_LABELS = mapOf(
        "insurance" to "Vehicle insurance", "health" to "Health insurance", "warranty" to "Warranty", "licence" to "Driving licence", "rc" to "RC (registration)",
        "puc" to "PUC certificate", "passport" to "Passport", "amc" to "AMC (service contract)", "fastag" to "FASTag", "rental" to "Rental agreement", "document" to "Document", "other" to "Other",
    )
    // ---- end TODO(merge) ----

    // ---- TODO(merge): use Habits.plannedOn / Habits.doneOn (habits.ts) ----
    private fun plannedOn(h: Habit, d: String): Boolean = h.days.isNullOrEmpty() || ScheduleRules.weekday(d) in h.days
    private fun countOn(h: Habit, d: String): Int = h.log[d] ?: 0
    private fun doneOn(h: Habit, d: String): Boolean = countOn(h, d) >= Math.max(1, h.target)
    // ---- end TODO(merge) ----

    // ---- TODO(merge): use Bills.goalInfo (bills.ts) ----
    private data class GoalInfo(val saved: Double, val left: Double, val pct: Double, val daysLeft: Int?, val perMonth: Double?, val pace: Double, val eta: String?, val done: Boolean, val late: Boolean)

    private fun goalInfo(g: SavingsGoal, ref: String = Dates.today()): GoalInfo {
        val saved = g.deposits.fold(0.0) { n, p -> n + p.amount }
        val left = Math.max(0.0, g.target - saved)
        val pct = if (g.target > 0) Math.min(1.0, saved / g.target) else 0.0
        val daysLeft = if (!g.targetDate.isNullOrEmpty()) Dates.diffDays(ref, g.targetDate) else null
        val monthsLeft = daysLeft?.let { Math.max(0.0, it / 30.4375) }
        val perMonth = if (monthsLeft == null || left == 0.0) null else left / Math.max(1.0, Math.ceil(monthsLeft))
        // pace from the last 90 days of deposits
        val recent = g.deposits.filter { Dates.diffDays(it.date, ref) <= 90 }.fold(0.0) { n, p -> n + p.amount }
        // need about a month of history before a pace means anything
        val first = g.deposits.fold<com.lifora.app.model.Payment, String?>(null) { m, p -> if (m == null || p.date < m) p.date else m }
        val enough = first != null && Dates.diffDays(first, ref) >= 30
        val pace = if (enough) recent / 3 else 0.0
        val eta = if (left == 0.0) ref else if (pace > 0) Dates.addDays(ref, Math.ceil(left / pace * 30.4375).toInt()) else null
        return GoalInfo(saved, left, pct, daysLeft, perMonth, pace, eta, left == 0.0 && g.target > 0, !g.targetDate.isNullOrEmpty() && eta != null && eta > g.targetDate)
    }
    // ---- end TODO(merge) ----

    // ---- TODO(merge): use Goals.goalProgress / Goals.HABIT_WINDOW / Goals.stepDone (goals.ts) ----
    private const val HABIT_WINDOW = 30

    private data class GoalProgress(val overall: Double)

    private fun stepDone(t: Task, ref: String = Dates.today()): Boolean {
        if (t.recurrence == null) return t.status == "done"
        return t.history.any { it.skipped != true } && Engine.taskStatus(t, ref) != "overdue"
    }

    private fun goalProgress(st: State, goal: Goal, ref: String = Dates.today()): GoalProgress {
        val parts = ArrayList<Double>()
        val target = goal.targetDate
        val sg = if (!goal.savingsGoalId.isNullOrEmpty()) st.savingsGoals.firstOrNull { it.id == goal.savingsGoalId } else null
        if (sg != null) {
            val end = target ?: sg.targetDate
            parts.add(goalInfo(sg.copy(targetDate = end), ref).pct)
        }
        val tasks = st.tasks.filter { it.goalId == goal.id && it.status != "archived" }
        if (tasks.isNotEmpty()) {
            val open = tasks.filter { !stepDone(it, ref) }
            parts.add((tasks.size - open.size).toDouble() / tasks.size)
        }
        val habits = st.habits.filter { it.goalId == goal.id && it.archived != true }
        if (habits.isNotEmpty()) {
            var planned = 0
            var done = 0
            for (h in habits) for (k in 0 until HABIT_WINDOW) {
                val d = Dates.addDays(ref, -k)
                if (d < h.createdAt || !plannedOn(h, d)) continue
                planned++
                if (doneOn(h, d)) done++
            }
            if (planned != 0) parts.add(done.toDouble() / planned)
        }
        return GoalProgress(if (parts.isNotEmpty()) parts.fold(0.0) { a, b -> a + b } / parts.size else 0.0)
    }
    // ---- end TODO(merge) ----

    // ---- TODO(merge): use NetWorth.assetValue / NetWorth.netWorth / NetWorth.monthlySeries (networth.ts) ----
    private val DEPRECIATION = mapOf("vehicle" to 0.15, "electronics" to 0.25, "appliance" to 0.15, "machine" to 0.1, "property" to 0.0, "other" to 0.1)
    private const val STALE_DAYS = 45

    private fun assetValue(a: Asset, ref: String, depreciationOn: Boolean): Double {
        if (a.currentValue != null) return Math.max(0.0, a.currentValue)
        val price = a.purchasePrice
        if (price != null && price != 0.0 && !a.purchaseDate.isNullOrEmpty() && depreciationOn && a.noDepreciation != true) {
            val years = Math.max(0.0, Dates.diffDays(a.purchaseDate, ref) / 365.25)
            return Math.max(0.0, JsCompat.round(price * Math.pow(1 - (DEPRECIATION[a.type] ?: 0.1), years)).toDouble())
        }
        return price ?: 0.0
    }

    private data class NetRow(val key: String, val label: String, val amount: Double, val kind: String, val stale: Boolean? = null)
    private data class NetWorthResult(val total: Double, val assets: Double, val liabilities: Double, val rows: List<NetRow>)

    private fun netWorth(st: State, ref: String): NetWorthResult {
        val rows = ArrayList<NetRow>()
        var accounts = 0.0; var loans = 0.0
        for (a in st.accounts) {
            if (a.archived == true) continue
            val stale = Dates.diffDays(a.asOf, ref) > STALE_DAYS
            if (a.liability) { loans += a.balance; rows.add(NetRow(a.id, a.name, a.balance, "owe", stale)) }
            else { accounts += a.balance; rows.add(NetRow(a.id, a.name, a.balance, "own", stale)) }
        }
        var savings = 0.0
        for (g in st.savingsGoals) if (g.accountId.isNullOrEmpty()) savings += g.deposits.fold(0.0) { n, p -> n + p.amount }
        var trading = 0.0
        for (t in st.trades) {
            if (!Ledger.isOpen(t)) continue
            val last = t.lastPrice ?: t.entryPrice
            trading += if (t.side == "short") t.qty * (t.entryPrice - last) else t.qty * last
        }
        var owedToYou = 0.0; var youOwe = 0.0
        for (p in st.people) { val b = Ledger.personBalance(p); if (b > 0) owedToYou += b else youOwe -= b }
        for (g in st.groups) { val b = Ledger.groupBalances(g)[Ledger.ME] ?: 0.0; if (b > 0) owedToYou += b else if (b < 0) youOwe -= b }
        val on = st.settings.netWorthDepreciation != false
        var assets = 0.0
        for (a in st.assets) {
            val v = assetValue(a, ref, on)
            assets += v
            if (v > 0) rows.add(NetRow(a.id, a.name, v, "own"))
        }
        savings = round2(savings); trading = round2(trading); owedToYou = round2(owedToYou); youOwe = round2(youOwe)
        accounts = round2(accounts); loans = round2(loans); assets = round2(assets)
        if (savings != 0.0) rows.add(NetRow("savings", "Savings goals", savings, "own"))
        if (trading != 0.0) rows.add(NetRow("trading", "Open trades", trading, "own"))
        if (owedToYou != 0.0) rows.add(NetRow("owedToYou", "Owed to you", owedToYou, "own"))
        if (youOwe != 0.0) rows.add(NetRow("youOwe", "You owe", youOwe, "owe"))
        val own = round2(accounts + savings + trading + owedToYou + assets)
        val owe = round2(loans + youOwe)
        return NetWorthResult(round2(own - owe), own, owe, rows)
    }

    private data class SeriesPoint(val month: String, val total: Double, val live: Boolean = false)

    /** Stored months in order, then this month's live figure. */
    private fun monthlySeries(st: State, ref: String, months: Int = 24): List<SeriesPoint> {
        val cur = ref.take(7)
        val pts = st.netWorthSnaps.filter { it.id < cur }.sortedWith { a, b -> if (a.id < b.id) -1 else 1 }.map { SeriesPoint(it.id, it.total) }.toMutableList()
        val nw = netWorth(st, ref)
        if (nw.rows.isNotEmpty()) pts.add(SeriesPoint(cur, nw.total, true))
        return pts.takeLast(months)
    }
    // ---- end TODO(merge) ----
}
