package com.lifora.app.domain

import com.lifora.app.model.ExpenseGroup
import com.lifora.app.model.GroupExpense
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.PersonEntry
import com.lifora.app.model.PersonEntryKind
import com.lifora.app.model.Trade
import kotlin.math.floor

data class OwedTotals(val owedToMe: Double, val iOwe: Double)
data class Transfer(val from: String, val to: String, val amount: Double)
data class MemberSummary(val paid: Map<String, Double>, val share: Map<String, Double>)
data class QuickExpense(val title: String, val amount: Double)
data class CloseResult(val closed: Trade, val open: Trade? = null)
data class MonthPnl(val month: String, val pnl: Double)
data class SymbolStat(val symbol: String, val pnl: Double, val trades: Int)

data class TradeStats(
    val realized: Double,
    val unrealized: Double,
    val unpriced: Int,
    val fees: Double,
    val openCount: Int,
    val openInvested: Double,
    val closedCount: Int,
    val wins: Int,
    val losses: Int,
    val winRate: Double,
    val avgWin: Double,
    val avgLoss: Double,
    /** gross profit / gross loss; Infinity when there are no losses */
    val profitFactor: Double,
    val best: Double,
    val worst: Double,
    val byMonth: List<MonthPnl>,
    val bySymbol: List<SymbolStat>,
)

/** Money between people: who owes you, shared-expense groups (trips), and the trading journal. Ported from src/lib/ledger.ts. */
object Ledger {
    const val ME = "me"

    /** Thousandths, so that currencies with three decimals add up too. */
    private fun mills(n: Double): Long = floor(n * 1000 + 0.5).toLong()

    /* ---------- people ---------- */

    /** +1 when the entry makes them owe you more, -1 when it makes you owe them more. */
    val ENTRY_SIGN: Map<String, Int> = mapOf(PersonEntryKind.LENT to 1, PersonEntryKind.PAID to 1, PersonEntryKind.REPAID to -1, PersonEntryKind.BORROWED to -1)

    /** > 0: they owe you. < 0: you owe them. */
    fun personBalance(p: MoneyPerson): Double = roundMoney(p.entries.fold(0.0) { n, e -> n + (ENTRY_SIGN[e.kind] ?: 0) * e.amount })

    /** Totals over everyone: what people owe you and what you owe people. */
    fun peopleTotals(people: List<MoneyPerson>): OwedTotals {
        var owedToMe = 0.0
        var iOwe = 0.0
        for (p in people) {
            val b = personBalance(p)
            if (b > 0) owedToMe += b else iOwe -= b
        }
        return OwedTotals(roundMoney(owedToMe), roundMoney(iOwe))
    }

    /** The entry kind that clears a balance: they pay you back, or you pay them back. */
    fun settleKind(balance: Double): String = if (balance > 0) PersonEntryKind.REPAID else PersonEntryKind.PAID

    /** Entries newest first (same day: the one added last first). */
    fun sortedEntries(entries: List<PersonEntry>): List<PersonEntry> =
        entries.withIndex().sortedWith { a, b ->
            if (a.value.date == b.value.date) b.index - a.index else if (a.value.date < b.value.date) 1 else -1
        }.map { it.value }

    /* ---------- groups ---------- */

    /**
     * How an expense is shared, member id -> amount. Exact shares win; otherwise an equal split
     * among `among` (all members when empty), worked out in whole hundredths (thousandths when the amount has them) so the parts add up exactly.
     */
    fun expenseShares(x: GroupExpense, members: List<String>): Map<String, Double> {
        if (x.kind == "settle") return emptyMap()
        val exact = x.shares
        if (!exact.isNullOrEmpty()) {
            val out = LinkedHashMap<String, Double>()
            for ((k, v) in exact) if (v != 0.0) out[k] = v
            return out
        }
        val who = (if (!x.among.isNullOrEmpty()) x.among else members).filter { it in members }
        if (who.isEmpty()) return emptyMap()
        val total = mills(x.amount)
        val unit = if (total % 10 == 0L) 10L else 1L
        val base = Math.floorDiv(total / unit, who.size.toLong())
        var extra = total / unit - base * who.size
        val out = LinkedHashMap<String, Double>()
        for (m in who) {
            out[m] = (base + (if (extra > 0) 1 else 0)) * unit / 1000.0
            if (extra > 0) extra--
        }
        return out
    }

    /** Net per member: > 0 the group owes them, < 0 they owe the group. */
    fun groupBalances(g: ExpenseGroup): Map<String, Double> {
        val ids = g.members.map { it.id }
        val net = LinkedHashMap<String, Long>()
        for (id in ids) net[id] = 0L
        for (x in g.expenses) {
            if (x.paidBy !in net) net[x.paidBy] = 0L
            if (x.kind == "settle") {
                val to = x.to
                if (to.isNullOrEmpty()) continue
                if (to !in net) net[to] = 0L
                net[x.paidBy] = net.getValue(x.paidBy) + mills(x.amount)
                net[to] = net.getValue(to) - mills(x.amount)
                continue
            }
            net[x.paidBy] = net.getValue(x.paidBy) + mills(x.amount)
            for ((m, v) in expenseShares(x, ids)) net[m] = (net[m] ?: 0L) - mills(v)
        }
        return net.mapValuesTo(LinkedHashMap<String, Double>()) { it.value / 1000.0 }
    }

    /** The fewest simple payments that settle everyone up (largest debtor pays largest creditor). */
    fun settleUp(net: Map<String, Double>): List<Transfer> {
        class Row(val id: String, var c: Long)
        val cred = net.map { (id, v) -> Row(id, mills(v)) }.filter { it.c > 0 }.sortedByDescending { it.c }
        val debt = net.map { (id, v) -> Row(id, -mills(v)) }.filter { it.c > 0 }.sortedByDescending { it.c }
        val out = mutableListOf<Transfer>()
        var i = 0
        var j = 0
        while (i < debt.size && j < cred.size) {
            val pay = minOf(debt[i].c, cred[j].c)
            if (pay > 0) out += Transfer(debt[i].id, cred[j].id, pay / 1000.0)
            debt[i].c -= pay
            cred[j].c -= pay
            if (debt[i].c == 0L) i++
            if (cred[j].c == 0L) j++
        }
        return out
    }

    /** Spent by the whole group (settlements not counted). */
    fun groupTotal(g: ExpenseGroup): Double = roundMoney(g.expenses.fold(0.0) { n, x -> n + (if (x.kind == "expense") x.amount else 0.0) })

    /** Your own part of every expense. */
    fun myGroupShare(g: ExpenseGroup): Double {
        val ids = g.members.map { it.id }
        return roundMoney(g.expenses.fold(0.0) { n, x -> n + (expenseShares(x, ids)[ME] ?: 0.0) })
    }

    /** Per member: how much they paid and how much of the spending was theirs. */
    fun memberSummary(g: ExpenseGroup): MemberSummary {
        val ids = g.members.map { it.id }
        val paid = LinkedHashMap<String, Double>()
        val share = LinkedHashMap<String, Double>()
        for (x in g.expenses) {
            if (x.kind != "expense") continue
            paid[x.paidBy] = roundMoney((paid[x.paidBy] ?: 0.0) + x.amount)
            for ((m, v) in expenseShares(x, ids)) share[m] = roundMoney((share[m] ?: 0.0) + v)
        }
        return MemberSummary(paid, share)
    }

    /** A member can be removed only while nothing in the group mentions them. */
    fun memberInUse(g: ExpenseGroup, id: String): Boolean =
        g.expenses.any { x -> x.paidBy == id || x.to == id || x.among?.contains(id) == true || (x.shares != null && id in x.shares) }

    private val SUFFIX_RE = Regex("(\\d)\\s+(k|thousand|l|lac|lakh|lakhs|cr|crore|crores)\\b", RegexOption.IGNORE_CASE)

    /**
     * Reads a quick entry like "Dinner 1800", "1800 dinner", "Petrol 2.5k" or just "450".
     * The amount is the first or last word that reads as an amount.
     */
    fun parseQuickExpense(text: String, style: MoneyStyle = MoneyStyle.INR): QuickExpense? {
        val clean = style.marked(text.trim()).replace(SUFFIX_RE, "$1$2")
        val words = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        fun amt(w: String): Double? = InputsParse.parseAmountText(w, style).valueOrNull?.takeIf { it > 0 }
        val last = amt(words.last())
        if (last != null) return QuickExpense(words.dropLast(1).joinToString(" ").ifEmpty { "Expense" }, last)
        val first = amt(words.first())
        if (first != null) return QuickExpense(words.drop(1).joinToString(" ").ifEmpty { "Expense" }, first)
        return null
    }

    /* ---------- trading ---------- */

    private fun dir(t: Trade): Int = if (t.side == "short") -1 else 1
    fun isOpen(t: Trade): Boolean = t.exitPrice == null
    fun invested(t: Trade): Double = roundMoney(t.entryPrice * t.qty)

    /** Profit after charges: booked for closed trades, on paper (last price) for open ones. Null when there is no price. */
    fun tradePnl(t: Trade): Double? {
        val price = (if (isOpen(t)) t.lastPrice else t.exitPrice) ?: return null
        return roundMoney((price - t.entryPrice) * t.qty * dir(t) - (t.fees ?: 0.0))
    }

    fun tradeReturn(t: Trade): Double? {
        val p = tradePnl(t)
        val base = invested(t)
        return if (p == null || base == 0.0) null else p / base
    }

    /**
     * Close all or part of an open trade. A part close splits it: the closed part becomes its own
     * trade, charges already paid are shared by quantity, and the exit charges go to the closed part.
     * Returns the closed trade and (for a part close) the trade that stays open.
     */
    fun closeTrade(t: Trade, qty: Double, price: Double, date: String, exitFees: Double, newId: String): CloseResult {
        val q = minOf(qty, t.qty)
        if (q >= t.qty) return CloseResult(t.copy(exitPrice = price, exitDate = date, fees = roundMoney((t.fees ?: 0.0) + exitFees), lastPrice = null))
        val part = q / t.qty
        val feesPart = roundMoney((t.fees ?: 0.0) * part)
        return CloseResult(
            closed = t.copy(id = newId, qty = q, exitPrice = price, exitDate = date, fees = roundMoney(feesPart + exitFees), lastPrice = null),
            open = t.copy(qty = roundMoney(t.qty - q), fees = roundMoney((t.fees ?: 0.0) - feesPart)),
        )
    }

    fun tradeStats(trades: List<Trade>): TradeStats {
        val closed = trades.filter { !isOpen(it) }
        val open = trades.filter { isOpen(it) }
        val pnls = closed.map { tradePnl(it) ?: 0.0 }
        val wins = pnls.filter { it > 0 }
        val losses = pnls.filter { it < 0 }
        fun sum(xs: List<Double>): Double = roundMoney(xs.fold(0.0) { n, x -> n + x })
        val byMonth = LinkedHashMap<String, Double>()
        for (t in closed) {
            val m = (t.exitDate ?: t.entryDate).take(7)
            byMonth[m] = roundMoney((byMonth[m] ?: 0.0) + (tradePnl(t) ?: 0.0))
        }
        val bySymbol = LinkedHashMap<String, Pair<Double, Int>>()
        for (t in closed) {
            val k = t.symbol.uppercase()
            val r = bySymbol[k] ?: (0.0 to 0)
            bySymbol[k] = roundMoney(r.first + (tradePnl(t) ?: 0.0)) to (r.second + 1)
        }
        val unpriced = open.count { it.lastPrice == null }
        return TradeStats(
            realized = sum(pnls),
            unrealized = sum(open.map { tradePnl(it) ?: 0.0 }),
            unpriced = unpriced,
            fees = sum(trades.map { it.fees ?: 0.0 }),
            openCount = open.size,
            openInvested = sum(open.map { invested(it) }),
            closedCount = closed.size,
            wins = wins.size,
            losses = losses.size,
            winRate = if (closed.isNotEmpty()) wins.size.toDouble() / closed.size else 0.0,
            avgWin = if (wins.isNotEmpty()) sum(wins) / wins.size else 0.0,
            avgLoss = if (losses.isNotEmpty()) sum(losses) / losses.size else 0.0,
            profitFactor = if (losses.isNotEmpty()) sum(wins) / -sum(losses) else if (wins.isNotEmpty()) Double.POSITIVE_INFINITY else 0.0,
            best = if (pnls.isNotEmpty()) pnls.max() else 0.0,
            worst = if (pnls.isNotEmpty()) pnls.min() else 0.0,
            byMonth = byMonth.entries.sortedBy { it.key }.map { MonthPnl(it.key, it.value) },
            bySymbol = bySymbol.entries.map { SymbolStat(it.key, it.value.first, it.value.second) }.sortedByDescending { it.pnl },
        )
    }
}
