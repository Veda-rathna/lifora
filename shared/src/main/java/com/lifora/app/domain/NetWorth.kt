package com.lifora.app.domain

import com.lifora.app.model.Asset
import com.lifora.app.model.NetWorthSnap
import com.lifora.app.model.State
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow

/** Net worth: what you own minus what you owe, and a month-by-month history of it. Ported from src/lib/networth.ts. */
object NetWorth {

    /** Yearly drop in value by kind of asset. */
    val DEPRECIATION: Map<String, Double> = mapOf("vehicle" to 0.15, "electronics" to 0.25, "appliance" to 0.15, "machine" to 0.1, "property" to 0.0, "other" to 0.1)
    const val STALE_DAYS = 45

    /** Whether an asset's value is a guess from its age rather than a figure you entered. */
    fun isEstimated(a: Asset, depreciationOn: Boolean): Boolean =
        a.currentValue == null && (a.purchasePrice ?: 0.0) != 0.0 && !a.purchaseDate.isNullOrEmpty() && depreciationOn &&
            a.noDepreciation != true && (DEPRECIATION[a.type] ?: Double.NaN) > 0

    fun assetValue(a: Asset, ref: String, depreciationOn: Boolean): Double {
        val cv = a.currentValue
        if (cv != null) return max(0.0, cv)
        val price = a.purchasePrice
        val pd = a.purchaseDate
        if (price != null && price != 0.0 && !pd.isNullOrEmpty() && depreciationOn && a.noDepreciation != true) {
            val years = max(0.0, Dates.diffDays(pd, ref) / 365.25)
            val rate = DEPRECIATION[a.type] ?: Double.NaN
            return max(0.0, floor(price * (1 - rate).pow(years) + 0.5))
        }
        return price ?: 0.0
    }

    data class Ref(val type: String, val id: String)
    /** kind is 'own' or 'owe'. */
    data class NetRow(val key: String, val label: String, val amount: Double, val kind: String, val stale: Boolean? = null, val ref: Ref? = null)
    data class Parts(val accounts: Double, val savings: Double, val trading: Double, val owedToYou: Double, val youOwe: Double, val assets: Double, val loans: Double)
    data class Summary(val total: Double, val assets: Double, val liabilities: Double, val parts: Parts, val rows: List<NetRow>)

    fun netWorth(st: State, ref: String): Summary {
        val rows = mutableListOf<NetRow>()
        var accounts = 0.0
        var loans = 0.0
        val moved = Accounts.moved(st, ref)
        val changed = Accounts.lastChange(st, ref)
        for (a in st.accounts) {
            if (a.archived == true) continue
            val stale = Dates.diffDays(changed.getValue(a.id), ref) > STALE_DAYS
            // no rate yet for its currency: it waits, and the page says so
            val bal = Accounts.worth(st, a, moved) ?: continue
            if (a.liability) { loans += bal; rows += NetRow(a.id, a.name, bal, "owe", stale, Ref("account", a.id)) }
            else { accounts += bal; rows += NetRow(a.id, a.name, bal, "own", stale, Ref("account", a.id)) }
        }
        var savings = 0.0
        for (g in st.savingsGoals) if (g.accountId.isNullOrEmpty()) savings += g.deposits.fold(0.0) { n, p -> n + p.amount }
        var trading = 0.0
        for (t in st.trades) {
            if (!Ledger.isOpen(t)) continue
            val last = t.lastPrice ?: t.entryPrice
            trading += if (t.side == "short") t.qty * (t.entryPrice - last) else t.qty * last
        }
        var owedToYou = 0.0
        var youOwe = 0.0
        for (p in st.people) {
            val b = Ledger.personBalance(p)
            if (b > 0) owedToYou += b else youOwe -= b
        }
        for (g in st.groups) {
            val b = Ledger.groupBalances(g)[Ledger.ME] ?: 0.0
            if (b > 0) owedToYou += b else if (b < 0) youOwe -= b
        }
        val on = st.settings.netWorthDepreciation != false
        var assets = 0.0
        for (a in st.assets) {
            val v = assetValue(a, ref, on)
            assets += v
            if (v > 0) rows += NetRow(a.id, a.name, v, "own", ref = Ref("asset", a.id))
        }
        savings = roundMoney(savings); trading = roundMoney(trading); owedToYou = roundMoney(owedToYou); youOwe = roundMoney(youOwe)
        accounts = roundMoney(accounts); loans = roundMoney(loans); assets = roundMoney(assets)
        if (savings != 0.0) rows += NetRow("savings", "Savings goals", savings, "own", ref = Ref("goals", "goals"))
        if (trading != 0.0) rows += NetRow("trading", "Open trades", trading, "own", ref = Ref("trading", "trading"))
        if (owedToYou != 0.0) rows += NetRow("owedToYou", "Owed to you", owedToYou, "own", ref = Ref("owed", "owed"))
        if (youOwe != 0.0) rows += NetRow("youOwe", "You owe", youOwe, "owe", ref = Ref("owed", "owed"))
        val own = roundMoney(accounts + savings + trading + owedToYou + assets)
        val owe = roundMoney(loans + youOwe)
        return Summary(roundMoney(own - owe), own, owe, Parts(accounts, savings, trading, owedToYou, youOwe, assets, loans), rows)
    }

    private fun monthOf(d: String) = d.take(7)
    fun prevMonth(ref: String): String = monthOf(Dates.addMonths(ref.take(7) + "-01", -1))

    /** The snapshot for last month, taken the first time the app runs in a new month. */
    fun snapshotIfDue(st: State, ref: String): NetWorthSnap? {
        val id = prevMonth(ref)
        if (st.netWorthSnaps.any { it.id == id }) return null
        // a new user's first month has no "last month" yet: only save it if something existed before this month
        if (!hadDataBefore(st, monthOf(ref) + "-01")) return null
        val nw = netWorth(st, ref)
        if (nw.rows.isEmpty()) return null
        val p = nw.parts
        return NetWorthSnap(
            id, ref, nw.total, nw.assets, nw.liabilities,
            linkedMapOf(
                "accounts" to p.accounts, "savings" to p.savings, "trading" to p.trading, "owedToYou" to p.owedToYou,
                "youOwe" to p.youOwe, "assets" to p.assets, "loans" to p.loans,
            ),
        )
    }

    data class SeriesPoint(val month: String, val total: Double, val live: Boolean? = null)

    /** Stored months in order, then this month's live figure. */
    fun monthlySeries(st: State, ref: String, months: Int = 24): List<SeriesPoint> {
        val cur = monthOf(ref)
        val pts = st.netWorthSnaps.filter { it.id < cur }.sortedBy { it.id }.map { SeriesPoint(it.id, it.total) }.toMutableList()
        val nw = netWorth(st, ref)
        if (nw.rows.isNotEmpty()) pts += SeriesPoint(cur, nw.total, true)
        return pts.takeLast(months)
    }

    /** True when any net-worth item is dated before `start` ('YYYY-MM-DD'). */
    fun hadDataBefore(st: State, start: String): Boolean {
        fun before(d: String?) = !d.isNullOrEmpty() && d.take(10) < start
        return st.accounts.any { before(it.createdAt) || before(it.asOf) } ||
            st.savingsGoals.any { g -> g.deposits.any { before(it.date) } } ||
            st.trades.any { (it.exitPrice ?: 0.0) == 0.0 && before(it.entryDate) } ||
            st.people.any { p -> p.entries.any { before(it.date) } } ||
            st.assets.any { before(it.purchaseDate) && ((it.purchasePrice ?: 0.0) != 0.0 || (it.currentValue ?: 0.0) != 0.0) }
    }
}
