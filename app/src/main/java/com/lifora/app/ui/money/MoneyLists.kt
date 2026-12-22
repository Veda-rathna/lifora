package com.lifora.app.ui.money

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Range
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.State
import com.lifora.app.model.SubStatus
import com.lifora.app.model.Subscription
import com.lifora.app.ui.calendar.StatusPill
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.Pill
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private fun unitWord(every: Int, unit: String) = Dates.unitLabel(every, unit).replace(Regex("^1 "), "")

// ---------- Expenses (5.4) ----------

internal fun LazyListScope.expensesItems(
    state: State, range: Range, onEdit: (ManualExpense) -> Unit, onAdd: () -> Unit, openGroup: (String) -> Unit,
) {
    item("exp-head") { ExpensesHead(state, range) }
    val spent = Finance.spentIn(state, range)
    if (spent.isEmpty()) { item("exp-empty") { TipEmpty("money-expenses", onAdd) }; return }
    items(spent.size, key = { "e$it-${spent[it].id}" }) { k ->
        val e = spent[k]
        val icon = when (e.source) { "manual" -> Icons.Outlined.Receipt; "service" -> Icons.Outlined.Build; "subscription" -> Icons.Outlined.Repeat; "group" -> Icons.Outlined.Group; else -> Icons.Outlined.Check }
        MRow(
            icon, androidx.compose.ui.text.AnnotatedString(e.label),
            onClick = {
                val m = state.manualExpenses.find { it.id == e.id }
                if (m != null) onEdit(m)
                else if (e.source == "group") state.groups.firstOrNull { g -> g.expenses.any { it.id == e.id } }?.let { openGroup(it.id) }
            },
            meta = { MetaLine(state, e.categoryId, Dates.nice(e.date) + (if (e.source == "group") " \u00B7 your share" else if (e.source != "manual") " \u00B7 from ${e.source}" else "")) },
            trailing = { Text(MINUS + fm(e.amount, state), Modifier.padding(end = Space.md), style = MaterialTheme.typography.bodyLarge) },
        )
    }
}

@Composable
private fun ExpensesHead(state: State, range: Range) {
    val spent = Finance.spentIn(state, range)
    var exporting by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        CardGrid(listOf({ StatTile("Spent in period", fm(spent.sumOf { it.amount }, state), bad = true) }, { StatTile("Entries", "${spent.size}") }))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            com.lifora.app.ui.components.SecondaryButton("Export", { exporting = true }, icon = Icons.Outlined.Download)
        }
    }
    if (exporting) ExcelDialog("month") { exporting = false }
}

// ---------- Income (5.8) ----------

internal val INCOME_ICON: Map<String, ImageVector> = mapOf(
    "salary" to Icons.Outlined.Payments, "business" to Icons.Outlined.Store, "freelance" to Icons.Outlined.Code,
    "rent" to Icons.Outlined.Apartment, "interest" to Icons.Outlined.AccountBalance, "other" to Icons.Outlined.Add,
)

internal fun LazyListScope.incomeItems(state: State, ref: String, range: Range, onEdit: (IncomeSource) -> Unit, onAdd: () -> Unit) {
    item("inc-head") {
        val expected = Finance.expectedIncome(state, Range(ref, Dates.addDays(ref, 30)))
        StatPanel(listOf(
            Stat("Regular / month", fm(state.incomes.sumOf { Finance.monthlyIncome(it) }, state)),
            Stat("Received this month", fm(Finance.incomeIn(state, Finance.periodRange("month", ref)).sumOf { it.amount }, state)),
            Stat("Next payday", expected.firstOrNull()?.let { Dates.nice(it.date) } ?: "\u2014"),
        ), threeAcross = true)
    }
    if (state.incomes.isEmpty()) item("inc-empty") { TipEmpty("money-income", onAdd) }
    else items(state.incomes, key = { it.id }) { i ->
        val app = LocalApp.current
        val every = i.every
        val unit = i.unit
        MRow(
            INCOME_ICON[i.type] ?: Icons.Outlined.Add,
            titleWithTail(i.name, fm(i.amount, state) + (if (every != null && every != 0 && unit != null) " / ${unitWord(every, unit)}" else ""), Lc.muted),
            onClick = { onEdit(i) },
            meta = {
                val next = i.nextDate
                Text(
                    (if (!next.isNullOrEmpty() && i.active) "Next ${Dates.nice(next)} (${Dates.relative(next, ref)})" else "One-time") +
                        (i.receipts.firstOrNull()?.let { " \u00B7 last received ${Dates.nice(it.date)}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = Lc.muted,
                )
            },
            trailing = {
                if (i.active && !i.nextDate.isNullOrEmpty()) RowButton("Received", {
                    app.update { st -> st.copy(incomes = st.incomes.map { if (it.id == i.id) Finance.receiveIncome(it, ref) else it }) }
                    app.toast("${i.name} received")
                })
            },
        )
    }
    val earned = Finance.incomeIn(state, range)
    if (earned.isNotEmpty()) {
        item("inc-hist-title") { SubTitle("Received ${Dates.nice(range.from)} \u2013 ${Dates.nice(range.to)}") }
        items(earned, key = { "r" + it.id }) { e -> HistoryLine("${Dates.nice(e.date, true)} \u00B7 ${e.name} \u00B7 ${fm(e.amount, state)}") }
    }
}

// ---------- Received (5.9) ----------

internal val RECEIVED_LABEL = linkedMapOf("onetime" to "One-time", "gift" to "Gift", "refund" to "Refund", "cashback" to "Cashback", "reimbursed" to "Reimbursed")
internal val RECEIVED_ICON: Map<String, ImageVector> = mapOf(
    "onetime" to Icons.Outlined.Payments, "gift" to Icons.Outlined.CardGiftcard, "refund" to Icons.Outlined.Undo, "cashback" to Icons.Outlined.CreditCard, "reimbursed" to Icons.Outlined.ReceiptLong,
)

/** "Gift from Uncle", "From Amma", "Refund from Amazon", or just the kind (receivedTitle). */
internal fun receivedTitle(r: ReceivedMoney): String {
    val from = r.from
    val label = RECEIVED_LABEL[r.kind]
    return if (from.isNullOrEmpty()) (if (r.kind == "onetime") "One-time money" else label ?: "Received money")
    else if (r.kind == "onetime" || label == null) "From $from" else "$label from $from"
}

internal fun LazyListScope.receivedItems(state: State, range: Range, onEdit: (ReceivedMoney) -> Unit, onAdd: () -> Unit) {
    val got = Finance.receivedIn(state, range)
    item("rec-head") {
        CardGrid(listOf(
            { StatTile("Received in period", fm(got.sumOf { it.amount }, state)) },
            { StatTile("Entries", "${got.size}") },
            { StatTile("All time", fm(state.received.sumOf { it.amount }, state)) },
        ))
    }
    if (got.isNotEmpty()) {
        val by = RECEIVED_LABEL.keys.map { k -> k to got.filter { it.kind == k }.sumOf { it.amount } }.filter { it.second > 0 }.sortedByDescending { it.second }
        if (by.size > 1) item("rec-kinds") {
            val max = maxOf(1.0, by.maxOf { it.second })
            LCard(Modifier.fillMaxWidth()) {
                SubTitle("By kind")
                androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((k, v) in by) BarRow(RECEIVED_LABEL.getValue(k), v / max, fm(v, state))
                }
            }
        }
    }
    if (got.isEmpty()) { item("rec-empty") { TipEmpty("money-received", onAdd) }; return }
    items(got, key = { it.id }) { e ->
        MRow(
            RECEIVED_ICON[e.kind] ?: Icons.Outlined.Payments, androidx.compose.ui.text.AnnotatedString(receivedTitle(e)), onClick = { onEdit(e) },
            meta = { Text(Dates.nice(e.date) + (if (!e.note.isNullOrEmpty()) " \u00B7 ${e.note}" else ""), style = MaterialTheme.typography.bodySmall, color = Lc.muted) },
            trailing = { Text("+" + fm(e.amount, state), Modifier.padding(end = Space.md), style = MaterialTheme.typography.bodyLarge) },
        )
    }
}

// ---------- Subscriptions (5.7) ----------

internal fun LazyListScope.subsItems(state: State, ref: String, onEdit: (Subscription) -> Unit, onAdd: () -> Unit) {
    val subs = state.subscriptions.sortedBy { Engine.subDue(it) ?: "9999" }
    val live = subs.filter { it.status == SubStatus.ACTIVE || it.status == SubStatus.TRIAL }
    val monthly = live.sumOf { Engine.monthlyEquivalent(it) }
    item("sub-head") {
        StatPanel(listOf(
            Stat("Per month", fm(monthly, state), "${live.size} active"),
            Stat("Per year", fm(monthly * 12, state)),
            Stat("Trials", "${subs.count { it.status == SubStatus.TRIAL }}", "running"),
        ), threeAcross = true)
    }
    if (subs.isEmpty()) { item("sub-empty") { TipEmpty("money-subscriptions", onAdd) }; return }
    items(subs, key = { it.id }) { s -> SubRow(s, state, ref, onEdit) }
}

@Composable
private fun SubRow(s: Subscription, state: State, ref: String, onEdit: (Subscription) -> Unit) {
    val app = LocalApp.current
    val st = Engine.subStatus(s, ref)
    val due = Engine.subDue(s)
    val wide = screenWidthDp() >= 600
    MRow(
        Icons.Outlined.Repeat, titleWithTail(s.name, "${fm(s.amount, state)} / ${unitWord(s.cycleEvery, s.cycleUnit)}", Lc.muted),
        onClick = { onEdit(s) }, accent = if (st == "overdue") Lc.bad else null, showIcon = screenWidthDp() >= 360,
        meta = {
            val line = when (s.status) {
                SubStatus.TRIAL -> "Trial ends ${Dates.nice(due)} (${Dates.relative(due ?: ref, ref)})"
                SubStatus.CANCELLED -> "Cancelled ${Dates.nice(s.cancelledAt)}"
                SubStatus.PAUSED -> "Paused"
                else -> "Renews ${Dates.nice(due)} (${Dates.relative(due ?: ref, ref)})"
            } + (if (!s.paymentLabel.isNullOrEmpty()) " \u00B7 ${s.paymentLabel}" else "")
            MetaLine(state, s.categoryId, line)
            if (!wide && (s.status != SubStatus.ACTIVE || st != "ok") || (wide && s.status != SubStatus.ACTIVE)) SubPill(s, st, Modifier.padding(top = 4.dp))
        },
        trailing = {
            if (wide && s.status == SubStatus.ACTIVE) SubPill(s, st, Modifier)
            if (s.status == SubStatus.ACTIVE) RowButton("Paid", {
                app.update { d -> d.copy(subscriptions = d.subscriptions.map { if (it.id == s.id) Engine.renewSub(it, ref) else it }) }
                app.toast("Payment recorded, next renewal moved")
            })
            MoreMenu("More for ${s.name}", listOf(
                MoreItem("Edit", Icons.Outlined.Edit, { onEdit(s) }),
                MoreItem("Mark cancelled", Icons.Outlined.Close, {
                    app.update { d -> d.copy(subscriptions = d.subscriptions.map { if (it.id == s.id) it.copy(status = SubStatus.CANCELLED, cancelledAt = ref) else it }) }
                    app.toast("Marked cancelled")
                }, danger = true, hidden = s.status == SubStatus.CANCELLED),
            ))
        },
    )
}

@Composable
private fun SubPill(s: Subscription, st: String, modifier: Modifier) {
    when {
        s.status == SubStatus.TRIAL -> Pill("Trial", modifier, if (st == "overdue") Lc.bad else Lc.warn, if (st == "overdue") Lc.badBg else Lc.warnBg)
        s.status == SubStatus.CANCELLED -> Pill("Cancelled", modifier)
        else -> StatusPill(st, modifier)
    }
}
