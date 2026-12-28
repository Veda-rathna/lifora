package com.lifora.app.ui.money

import com.lifora.app.ui.components.GroupTitle
import com.lifora.app.ui.components.ListRow
import androidx.compose.foundation.layout.size
import com.lifora.app.ui.components.WallTile
import com.lifora.app.domain.money
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Outlook
import com.lifora.app.domain.Bills
import com.lifora.app.domain.Ledger
import com.lifora.app.domain.NetWorth
import com.lifora.app.domain.Accounts
import com.lifora.app.domain.Range
import com.lifora.app.domain.Uses
import com.lifora.app.model.State
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.NotUsed
import com.lifora.app.ui.components.NotUsedPage
import com.lifora.app.ui.components.StatItem
import com.lifora.app.ui.components.StatPanel
import androidx.compose.ui.graphics.Color
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** The map of Money: how the month stands, what is due next, and a line for every page with the number people open it for. */
internal fun LazyListScope.overviewItems(state: State, ref: String, open: (String) -> Unit, addExpense: () -> Unit) {
    // the pages are named in an empty app too: nothing has to be looked for
    if (nothingYet(state)) {
        item("overview") { TipEmpty("money-overview", addExpense) }
        item("pages") { MoneyPages(state, ref, open) }
    } else item("overview") { OverviewBody(state, ref, open) }
}

@Composable
private fun OverviewBody(state: State, ref: String, open: (String) -> Unit) {
    val month = remember(ref) { Finance.periodRange("month", ref) }
    val spent = remember(state, month) { Finance.spentIn(state, month).sumOf { it.amount } }
    val earned = remember(state, month) { Finance.incomeIn(state, month).sumOf { it.amount } }
    val left = earned - spent
    val upcoming = remember(state, ref) { Engine.upcomingObligations(state, 30, ref) }
    val expected = remember(state, ref) { Finance.expectedIncome(state, Range(ref, Dates.addDays(ref, 30))) }
    val next = (expected.map { Triple(it.date, it.name, it.amount) to true } + Outlook.onceIfOften(upcoming).map { Triple(it.date, it.label, it.amount) to false }).sortedBy { it.first.first }.take(NEXT)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        if (spent != 0.0 || earned != 0.0) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            GroupTitle(rangeLabel(month.from, month.to, "month"))
            StatPanel(listOfNotNull(
                if (earned != 0.0) StatItem("Income", fm(earned, state)) else null,
                if (spent != 0.0) StatItem("Spent", fm(spent, state)) else null,
                if (left != 0.0) StatItem(if (left >= 0) "Left" else "Overspent", fm(Math.abs(left), state), if (earned > 0) "${Math.round(Math.abs(left / earned) * 100)}% of income" else null, color = if (left < 0) Lc.bad else Color.Unspecified) else null,
            ))
        }
        TwoCol("money", listOf<WallTile>(
            "next" to {
                LCard(Modifier.fillMaxWidth()) {
                    SubTitle("Due next")
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val w = columnWidth(next.map { Dates.short(it.first.first) }, MaterialTheme.typography.bodySmall)
                        for ((r, isIn) in next) DatedLine(Dates.short(r.first), w, r.second, (if (isIn) "+" else MINUS) + fm(r.third, state), bold = true)
                        if (next.isEmpty()) Text("No bills or income due in the next 30 days.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    }
                }
            },
            "pages" to { MoneyPages(state, ref, open) },
        ))
    }
}

/** A line for every page the person uses, and the others under "Not used yet". */
@Composable
private fun MoneyPages(state: State, ref: String, open: (String) -> Unit) {
    val lines = remember(state, ref) { mapLines(state, ref) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        for (l in lines) ListRow(
            l.name, meta = l.meta, metaColor = if (l.bad) Lc.bad else Color.Unspecified, amount = l.amount, onClick = { open(l.id) },
            leading = { Icon(moneyIcon(l.id), null, Modifier.size(20.dp), tint = Lc.muted) },
        )
        NotUsed(Uses.unused(state.settings, inMoney = true).map { u -> NotUsedPage(u.label, u.about, moneyIcon(u.id)) { open(u.id) } })
    }
}

/** How many payments "Due next" names; the others are on Bills. */
private const val NEXT = 5

/** One page of Money on the map: its name, a few words and its number. */
private class MapLine(val id: String, val name: String, val meta: String, val amount: String? = null, val bad: Boolean = false)

private fun mapLines(state: State, ref: String): List<MapLine> {
    val money = { n: Double -> fm(n, state) }
    val month = Finance.periodRange("month", ref)
    fun plural(n: Int, one: String) = "$n $one${if (n == 1) "" else "s"}"
    return MONEY_VIEWS.filter { (id, _) -> id != "overview" && Uses.money(id)?.let { Uses.used(state.settings, it) } != false }.map { (id, name) ->
        fun line(meta: String, amount: String? = null, bad: Boolean = false) = MapLine(id, name, meta, amount, bad)
        when (id) {
            "expenses" -> spentByCategory(state, month).filter { it.amount > 0 }.let { l -> l.maxByOrNull { it.amount }?.let { line("Most for ${it.name}", money(l.sumOf { it.amount })) } } ?: line("Nothing spent this month")
            "bills" -> {
                val all = Bills.bills(state)
                val late = all.filter { it.next != null && it.next < ref && !it.autopay }
                val week = all.filter { it.next != null && it.next >= ref && it.next <= Dates.addDays(ref, 7) }
                if (late.isNotEmpty()) line("${late.size} overdue", money(late.sumOf { it.amount }), bad = true)
                else if (week.isNotEmpty()) line("${week.size} due in 7 days", money(week.sumOf { it.amount }))
                else if (all.isEmpty()) line("Rent, subscriptions, what repeats") else line("In a usual month", money(Math.round(all.sumOf { it.monthly }).toDouble()))
            }
            "budgets" -> state.budgets.map { it to Finance.budgetInfo(state, it, ref) }.maxByOrNull { it.second.pct }
                ?.let { (b, i) -> line(if (i.left < 0) "${b.name} is over" else "Fullest: ${b.name}", "${Math.round(i.pct * 100)}%", bad = i.left < 0) } ?: line("A limit for what you spend")
            "income" -> Finance.expectedIncome(state, Range(ref, Dates.addDays(ref, 30))).minByOrNull { it.date }?.let { line("Next ${Dates.nice(it.date)}", money(it.amount)) }
                ?: Finance.incomeIn(state, month).sumOf { it.amount }.let { if (it > 0) line("This month", money(it)) else line("Salary, gifts, refunds") }
            "accounts" -> {
                val worth = NetWorth.netWorth(state, ref)
                if (Accounts.receivable(state).isNotEmpty()) line("In hand. Net worth ${money(worth.total)}", money(Accounts.inHand(state, ref)))
                else if (worth.rows.isNotEmpty()) line("Net worth", money(worth.total)) else line("Cash, bank, cards and loans")
            }
            "goals" -> if (state.savingsGoals.isEmpty()) line("Save for something") else line(plural(state.savingsGoals.size, "goal"), money(state.savingsGoals.sumOf { Bills.goalInfo(it).saved }))
            "owed" -> {
                val t = Ledger.peopleTotals(state.people)
                val groups = state.groups.count { it.archived != true }
                if (t.owedToMe != 0.0) line(if (t.iOwe != 0.0) "Owed to you. You owe ${money(t.iOwe)}" else "Owed to you", money(t.owedToMe))
                else if (t.iOwe != 0.0) line("You owe", money(t.iOwe))
                else line(if (groups > 0) plural(groups, "group") else "Money lent, trips, shared homes")
            }
            else -> {
                val done = Ledger.tradeStats(state.trades).realized
                if (state.trades.isEmpty()) line("Buys and sells") else line("Closed trades", (if (done < 0) MINUS else if (done > 0) "+" else "") + money(Math.abs(done)))
            }
        }
    }
}

/** No money data of any kind yet. */
private fun nothingYet(s: State) = s.manualExpenses.isEmpty() && s.incomes.isEmpty() && s.received.isEmpty() && s.budgets.isEmpty() && s.subscriptions.isEmpty() &&
    s.savingsGoals.isEmpty() && s.people.isEmpty() && s.groups.isEmpty() && s.trades.isEmpty() && s.accounts.isEmpty() && s.assets.isEmpty() &&
    Finance.spentIn(s, Range("0000-01-01", "9999-12-31")).isEmpty()
