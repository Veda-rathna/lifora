package com.lifora.app.ui.money

import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.CheckRow
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.add.AddSheet
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.lifora.app.domain.Accounts
import com.lifora.app.domain.Bills
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Ledger
import com.lifora.app.domain.NetWorth
import com.lifora.app.domain.Range
import com.lifora.app.domain.Shares
import com.lifora.app.domain.Shares.Share
import com.lifora.app.model.ExpenseGroup
import com.lifora.app.model.State
import com.lifora.app.model.SubStatus
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.Donut
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.WallTile
import com.lifora.app.ui.components.tight
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

// The donut charts of the Money pages: what each one splits. How one looks is in ui/components/Donut.kt, how a sum is cut into slices in domain/Shares.kt.
// Each is a tile, or null when there are not two parts to compare. A computer's wide window shows it among the cards under the list, other screens in the page.

/** A card with a donut. [note] says which time or which part of the money it is about, [whole] is the word in the ring. */
@Composable
internal fun DonutCard(title: String, note: String?, whole: String, rows: List<Share>, state: State) {
    val split = remember(rows) { Shares.split(rows) }
    DonutBox(title, whole, split, state) { if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Lc.muted) }
}

/** Spending by category. The button beside the title is for choosing the categories with a slice of their own ([ChartCategories]); the choice counts for each of these charts. */
@Composable
internal fun SpentCard(title: String, rows: List<Share>, state: State) {
    var choosing by remember { mutableStateOf(false) }
    val chosen = state.settings.chartCategories
    DonutBox(title, "Spent", remember(rows, chosen) { Shares.splitChosen(rows, chosen) }, state) {
        GlassIconButton(Icons.Outlined.Tune, "Choose categories", { choosing = true })
    }
    if (choosing) ChartCategories(rows, state) { choosing = false }
}

/** [side] stands at the right of the title, or below it when there is little room. */
@Composable
private fun DonutBox(title: String, whole: String, split: Shares.Split, state: State, side: @Composable () -> Unit) {
    LCard(Modifier.fillMaxWidth()) {
        if (tight()) Column(Modifier.fillMaxWidth().padding(bottom = Space.md)) { CardTitle(title); side() }
        else Row(Modifier.fillMaxWidth().padding(bottom = Space.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) { CardTitle(title, Modifier.weight(1f)); side() }
        Donut(split, whole, { fm(Math.round(it).toDouble(), state) })
    }
}

private fun tile(key: String, title: String, note: String?, whole: String, rows: List<Share>, state: State): WallTile? =
    if (rows.count { it.amount > 0 } < 2) null else key to { DonutCard(title, note, whole, rows, state) }

/** What was spent in [range] by category, each in the colour the person gave it. */
internal fun spentByCategory(state: State, range: Range): List<Share> {
    val cats = state.categories.associateBy { it.id }
    return Finance.spentIn(state, range).groupBy { cats[it.categoryId] ?: cats["other"] }.map { (c, l) -> Share(c?.name ?: "Other", l.sumOf { it.amount }, c?.color ?: "#7f7f7f", c?.id ?: "other") }
}

internal fun spentDonut(state: State, range: Range): WallTile? {
    val rows = spentByCategory(state, range)
    return if (rows.count { it.amount > 0 } < 2) null else "by-category" to { SpentCard("By category", rows, state) }
}

/** Which categories have a slice of their own in the charts of spending: the largest ones, or up to five of the person's choice. [rows]: what the chart shows now. */
@Composable
internal fun ChartCategories(rows: List<Share>, state: State, onClose: () -> Unit) {
    val app = LocalApp.current
    val spent = remember(rows) { rows.filter { it.amount > 0 }.sortedByDescending { it.amount } }
    val known = remember(state.categories) { state.categories.map { it.id }.toSet() }
    val saved = state.settings.chartCategories.orEmpty().filter { it in known }
    var own by remember { mutableStateOf(saved.isNotEmpty()) }
    // a first choice starts with what the chart shows by itself
    var picked by remember { mutableStateOf(saved.ifEmpty { spent.mapNotNull { it.id }.filter { it in known }.take(Shares.CHOSEN) }) }
    // the order stays while the boxes are ticked: what costs most first, then the others as in Settings
    val list = remember(state.categories, spent) { state.categories.sortedBy { c -> spent.indexOfFirst { it.id == c.id }.let { if (it < 0) spent.size else it } } }
    AddSheet("Categories in the chart", onClose, saveEnabled = !own || picked.isNotEmpty(), missing = "Tick a category", onSave = {
        app.update { st -> st.copy(settings = st.settings.copy(chartCategories = if (own) picked else null)) }
        app.toast("Chart changed"); onClose()
    }) {
        Segmented(listOf(false to "The largest", true to "My choice"), own, { own = it })
        if (!own) Note("The categories you spend most on have a slice each. The smaller ones go together as others.")
        else {
            Note("${picked.size} of ${Shares.CHOSEN} chosen. Everything else goes together as others." + if (picked.size == Shares.CHOSEN) " Untick one to choose another." else "")
            Column {
                for (c in list) {
                    val on = c.id in picked
                    CheckRow(c.name, on, { picked = if (on) picked - c.id else picked + c.id }, sub = spent.find { it.id == c.id }?.let { fm(it.amount, state) }, enabled = on || picked.size < Shares.CHOSEN)
                }
            }
        }
    }
}

internal fun receivedDonut(state: State, range: Range) = tile("by-kind", "By kind", null, "Received",
    Finance.receivedIn(state, range).groupBy { it.kind }.map { (k, l) -> Share(RECEIVED_LABEL[k] ?: "Other", l.sumOf { it.amount }) }, state)

/** Where the income of the last 12 months came from. */
internal fun incomeDonut(state: State, ref: String): WallTile? {
    val year = Finance.monthsBack(12, ref).let { Range(it.first().from, it.last().to) }
    return tile("where-it-came-from", "Where it came from", "Last 12 months", "Income", Finance.incomeIn(state, year).groupBy { it.name }.map { (n, l) -> Share(n, l.sumOf { it.amount }) }, state)
}

/** What each bill takes in a usual month. */
internal fun billsDonut(state: State) = tile("each-month", "What costs most", "In a usual month", "Bills", Bills.bills(state).map { Share(it.name, it.monthly) }, state)

/** The same for what repeats and is not a subscription. */
internal fun repeatDonut(state: State) = tile("each-month", "What costs most", "In a usual month", "In all", Bills.bills(state).filter { it.repeats }.map { Share(it.name, it.monthly) }, state)

internal fun subsDonut(state: State) = tile("each-month", "What costs most", "In a usual month", "In all",
    state.subscriptions.filter { !it.isExpense && (it.status == SubStatus.ACTIVE || it.status == SubStatus.TRIAL) }.map { Share(it.name, Engine.monthlyEquivalent(it)) }, state)

/** What was spent this month without a budget that watches it. */
internal fun unbudgetedDonut(state: State, ref: String): WallTile? {
    val colors = state.categories.associate { it.name to it.color }
    return tile("without-a-budget", "Without a budget", "This month", "Spent", com.lifora.app.domain.Outlook.unbudgeted(state, ref).map { Share(it.name, it.amount, colors[it.name] ?: "#7f7f7f") }, state)
}

internal fun savingsDonut(state: State) = tile("saved-by-goal", "Saved by goal", null, "Saved", state.savingsGoals.map { Share(it.name, Bills.goalInfo(it).saved, it.color) }, state)

/** The cash and bank accounts with money in them. */
internal fun accountsDonut(state: State): WallTile? {
    val moved = Accounts.moved(state)
    return tile("where-it-is", "Where your money is", null, "In hand", Accounts.receivable(state).map { Share(it.name, Accounts.balance(it, moved)) }, state)
}

/** What the person owns, by kind. Loans are not part of it. */
internal fun ownedDonut(nw: NetWorth.Summary, state: State): WallTile? {
    fun sum(type: String) = nw.rows.filter { it.kind == "own" && it.ref?.type == type }.sumOf { it.amount }
    return tile("what-you-own", "What you own", "Before loans", "Owned",
        listOf("account" to "Accounts", "asset" to "Vehicles and home", "goals" to "Savings goals", "trading" to "Open trades", "owed" to "Owed to you").map { (type, name) -> Share(name, sum(type)) }, state)
}

internal fun owedToYouDonut(state: State) = tile("owed-to-you", "Who owes you", null, "Owed to you", state.people.map { Share(it.name, Ledger.personBalance(it)) }, state)

internal fun youOweDonut(state: State) = tile("you-owe", "Who you owe", null, "You owe", state.people.map { Share(it.name, -Ledger.personBalance(it)) }, state)

/** Who paid for a trip or a home so far. */
internal fun paidDonut(g: ExpenseGroup, state: State): WallTile? {
    val paid = Ledger.memberSummary(g).paid
    return tile("who-paid", "Who paid", null, "Paid", g.members.map { Share(if (it.id == Ledger.ME) "You" else it.name, paid[it.id] ?: 0.0) }, state)
}

/** What a trip or a home was spent on, everybody's part together. */
internal fun groupCategoryDonut(g: ExpenseGroup, state: State): WallTile? {
    val cats = state.categories.associateBy { it.id }
    return tile("by-category", "By category", null, "Spent", g.expenses.filter { it.kind == "expense" }.groupBy { cats[g.categoryOf(it)] ?: cats["other"] }
        .map { (c, l) -> Share(c?.name ?: "Other", l.sumOf { it.amount }, c?.color ?: "#7f7f7f") }, state)
}

/** The money in open trades, by symbol. */
internal fun holdingsDonut(state: State) = tile("what-you-hold", "What you hold", "At the price you paid", "Invested",
    state.trades.filter { Ledger.isOpen(it) }.groupBy { it.symbol }.map { (s, l) -> Share(s, l.sumOf { Ledger.invested(it) }) }, state)
