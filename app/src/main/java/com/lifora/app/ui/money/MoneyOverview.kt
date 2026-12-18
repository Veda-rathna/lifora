package com.lifora.app.ui.money

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Bills
import com.lifora.app.domain.Ledger
import com.lifora.app.domain.NetWorth
import com.lifora.app.domain.Range
import com.lifora.app.model.State
import com.lifora.app.ui.components.BarChart
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.LegendDot
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.RingProgress
import com.lifora.app.ui.components.rateColor
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Overview (inventory 5.3). [goTo] opens another sub-tab. */
internal fun LazyListScope.overviewItems(state: State, range: Range, ref: String, goTo: (String) -> Unit, addExpense: () -> Unit) {
    item("overview") { OverviewBody(state, range, ref, goTo, addExpense) }
}

@Composable
private fun OverviewBody(state: State, range: Range, ref: String, goTo: (String) -> Unit, addExpense: () -> Unit) {
    val cur = state.settings.currency
    val spent = remember(state, range) { Finance.spentIn(state, range) }
    val earned = remember(state, range) { Finance.incomeIn(state, range) }
    val got = remember(state, range) { Finance.receivedIn(state, range) }
    val totalSpent = spent.sumOf { it.amount }
    val totalIn = earned.sumOf { it.amount }
    val totalGot = got.sumOf { it.amount }
    val saved = totalIn - totalSpent
    val rate = if (totalIn > 0) saved / totalIn else 0.0
    val byCat = remember(state, range) {
        val m = LinkedHashMap<String, Double>()
        for (e in spent) { val k = e.categoryId ?: "other"; m[k] = (m[k] ?: 0.0) + e.amount }
        m.map { (k, v) -> val c = state.categories.find { it.id == k }; Triple(c?.name ?: "Other", v, c?.color ?: "#888") }.sortedByDescending { it.second }
    }
    val maxCat = maxOf(1.0, byCat.maxOfOrNull { it.second } ?: 0.0)
    val flow = remember(state, ref) {
        Finance.monthsBack(6, ref).map { r ->
            Triple(Dates.nice(r.from).replace(Regex("^1 "), ""), Finance.incomeIn(state, r).sumOf { it.amount }, Finance.spentIn(state, r).sumOf { it.amount })
        }
    }
    val maxFlow = maxOf(1.0, flow.maxOf { maxOf(it.second, it.third) })
    val expected = remember(state, ref) { Finance.expectedIncome(state, Range(ref, Dates.addDays(ref, 30))) }
    val upcoming = remember(state, ref) { Engine.upcomingObligations(state, 30, ref) }
    val worth = remember(state, ref) { NetWorth.netWorth(state, ref).total }
    val totals = Ledger.peopleTotals(state.people)
    val inSavings = state.savingsGoals.sumOf { Bills.goalInfo(it).saved }
    val realized = Ledger.tradeStats(state.trades).realized

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        if (totalIn == 0.0 && totalSpent == 0.0) TipEmpty("money-overview", addExpense)
        CardGrid(listOf(
            { StatTile("Income", fm(totalIn, state)) },
            { StatTile("Spent", fm(totalSpent, state), bad = true) },
            { StatTile(if (saved >= 0) "Saved" else "Overspent", fm(Math.abs(saved), state), bad = saved < 0) },
            {
                StatTile("Savings rate", "") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.padding(top = 2.dp)) {
                        RingProgress(maxOf(0.0, rate).toFloat(), "", size = 40.dp, stroke = 5.dp, color = rateColor(rate.toFloat()), description = "Savings rate ${Math.round(rate * 100)}%")
                        Text(
                            "${Math.round(rate * 100)}%", style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp), fontWeight = FontWeight.SemiBold,
                            color = if (rate < 0) Lc.bad else Lc.ink,
                        )
                    }
                }
            },
        ))
        TwoCol(listOf(
            {
                LCard(Modifier.fillMaxWidth()) {
                    SubTitle("Cash flow, last 6 months")
                    if (maxFlow <= 1.0) Text("No income or spending in the last 6 months yet.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    else {
                        BarChart(
                            flow.map { it.second.toFloat() }, labels = flow.map { it.first }, second = flow.map { it.third.toFloat() },
                            color = barTone(), secondColor = Lc.panel3, height = 150.dp, description = "Income and spending by month",
                        )
                        Row(Modifier.padding(top = Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                            LegendDot(barTone(), "Income"); LegendDot(Lc.panel3, "Spending")
                        }
                    }
                }
            },
            {
                LCard(Modifier.fillMaxWidth()) {
                    SubTitle("Where the money went")
                    if (byCat.isEmpty()) Text("No spending in this period.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        byCat.forEachIndexed { k, r -> BarRow(r.first, r.second / maxCat, fm(r.second, state), top = k == 0) }
                    }
                }
            },
            {
                LCard(Modifier.fillMaxWidth()) {
                    SubTitle("Next 30 days")
                    val rows = (expected.map { Triple(it.date, it.name, it.amount) to true } + upcoming.map { Triple(it.date, it.label, it.amount) to false })
                        .sortedBy { it.first.first }.take(10)
                    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        for ((r, isIn) in rows) Row(
                            Modifier.fillMaxWidth().border(1.dp, Lc.line, RoundedCornerShape(12.dp)).padding(horizontal = Space.md, vertical = Space.sm),
                            verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Space.sm),
                        ) {
                            Text(Dates.nice(r.first), Modifier.width(56.dp), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                            Text(r.second, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text((if (isIn) "+" else MINUS) + fm(r.third, state), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                        if (rows.isEmpty()) Text("No bills or income due in the next 30 days.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    }
                }
            },
            {
                LCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.lg, vertical = Space.md)) {
                    SubTitle("Beyond spending")
                    LinkRow("Net worth", fm(worth, state)) { goTo("networth") }
                    LinkRow("Received, not income", (if (totalGot != 0.0) "+" else "") + fm(totalGot, state)) { goTo("received") }
                    LinkRow("People owe you", fm(totals.owedToMe, state)) { goTo("owed") }
                    LinkRow("You owe", fm(totals.iOwe, state), bad = totals.iOwe != 0.0) { goTo("owed") }
                    LinkRow("In savings goals", fm(inSavings, state)) { goTo("goals") }
                    LinkRow("Trading, booked", (if (realized < 0) MINUS else if (realized > 0) "+" else "") + fm(Math.abs(realized), state)) { goTo("trading") }
                }
            },
            {
                LCard(Modifier.fillMaxWidth()) {
                    SubTitle("Budgets now")
                    if (state.budgets.isEmpty()) {
                        Text("No budgets yet.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                        GhostButton("Create one", { goTo("budgets") })
                    } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (b in state.budgets.take(5)) {
                            val bi = Finance.budgetInfo(state, b)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                                Text(b.name, Modifier.weight(0.9f), style = MaterialTheme.typography.bodyMedium)
                                ProgressBar(bi.pct.toFloat(), if (bi.state == "over") Lc.bad else barTone(), Modifier.weight(1f), height = 6.dp)
                                Text("${Math.round(bi.pct * 100)}%", Modifier.width(44.dp), style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            }
                        }
                    }
                }
            },
        ))
    }
}

@Composable
private fun LinkRow(label: String, value: String, bad: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = if (bad) Lc.bad else Lc.ink)
        Icon(Icons.Outlined.ChevronRight, null, Modifier.width(18.dp), tint = Lc.muted)
    }
}
