package com.lifora.app.ui.money

import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.ui.components.cardRows
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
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
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.components.StatItem
import com.lifora.app.ui.components.StatPanel
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.paySub
import com.lifora.app.ui.shell.receiveIncome
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

// ---------- Expenses (5.4) ----------

internal fun LazyListScope.expensesItems(
    state: State, range: Range, onEdit: (ManualExpense) -> Unit, onAdd: () -> Unit, openGroup: (String) -> Unit, columns: Int = 1,
) {
    val spent = Finance.spentIn(state, range)
    if (spent.isEmpty()) { item("exp-empty") { TipEmpty("money-expenses", onAdd) }; return }
    item("exp-head") {
        StatPanel(listOf(StatItem("Spent in period", fm(spent.sumOf { it.amount }, state)), StatItem("Entries", "${spent.size}")))
    }
    cardRows(spent.withIndex().toList(), columns, { "e${it.index}-${it.value.id}" }) { (_, e) ->
        val cat = state.categories.find { it.id == e.categoryId }
        val manual = state.manualExpenses.find { it.id == e.id }
        val group = if (manual == null && e.source == "group") state.groups.firstOrNull { g -> g.expenses.any { it.id == e.id } } else null
        val from = if (e.source == "group") "your share" else if (e.source == "repeat") listOfNotNull(cat?.name, "repeats").joinToString(" \u00B7 ") else if (e.source != "manual") "from ${e.source}" else cat?.name
        ListRow(
            e.label, meta = listOfNotNull(Dates.nice(e.date), from).joinToString(" \u00B7 "),
            onClick = if (manual != null) ({ onEdit(manual) }) else if (group != null) ({ openGroup(group.id) }) else null,
            leading = { Dot(cat?.color ?: "#888") }, amount = MINUS + fm(e.amount, state),
        )
    }
}

// ---------- Income (5.8) ----------

internal val INCOME_ICON: Map<String, ImageVector> = mapOf(
    "salary" to Icons.Outlined.Payments, "business" to Icons.Outlined.Store, "freelance" to Icons.Outlined.Code,
    "rent" to Icons.Outlined.Apartment, "interest" to Icons.Outlined.AccountBalance, "other" to Icons.Outlined.Add,
)

internal fun LazyListScope.incomeItems(state: State, ref: String, range: Range, onEdit: (IncomeSource) -> Unit, onAdd: () -> Unit, columns: Int = 1) {
    val earned = Finance.incomeIn(state, range)
    if (state.incomes.isEmpty()) item("inc-empty") { TipEmpty("money-income", onAdd) }
    else {
        item("inc-head") {
            val expected = Finance.expectedIncome(state, Range(ref, Dates.addDays(ref, 30)))
            val monthly = state.incomes.sumOf { Finance.monthlyIncome(it) }
            val month = Finance.incomeIn(state, Finance.periodRange("month", ref)).sumOf { it.amount }
            val items = listOfNotNull(
                if (monthly != 0.0) StatItem("Regular / month", fm(monthly, state)) else null,
                if (month != 0.0) StatItem("Received this month", fm(month, state)) else null,
                expected.firstOrNull()?.let { StatItem("Next payday", Dates.nice(it.date)) },
            ).take(2)
            if (items.isNotEmpty()) StatPanel(items)
        }
        val anyDue = state.incomes.any { it.active && !it.nextDate.isNullOrEmpty() }
        cardRows(state.incomes, columns, { it.id }) { i ->
            val app = LocalApp.current
            // the cycle only where it fits beside the date
            val roomy = androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.15f
            val every = i.every
            val unit = i.unit
            val next = i.nextDate
            val due = i.active && !next.isNullOrEmpty()
            ListRow(
                i.name,
                meta = if (due) listOfNotNull(
                    (if (next!! < ref) "Was due " else "Next ") + Dates.nice(next),
                    if (roomy && every != null && every != 0 && unit != null) cycleText("every ${Dates.unitLabel(every, unit)}") else null,
                ).joinToString(" \u00B7 ") else "One-time",
                onClick = { onEdit(i) }, amount = fm(i.amount, state), done = "income:${i.id}" in app.finishing,
                leading = if (screenWidthDp() >= 400) ({ Icon(INCOME_ICON[i.type] ?: Icons.Outlined.Add, null, Modifier.size(20.dp), tint = Lc.muted) }) else null,
                trailing = if (due) ({
                    RowCheck("Mark ${i.name} received", "income:${i.id}" in app.finishing) { app.receiveIncome(i.id, "income:${i.id}") }
                }) else if (anyDue) ({ CheckGap() }) else null,
            )
        }
    }
    if (earned.isNotEmpty()) {
        item("inc-hist-title") { SectionHeader("Received ${Dates.nice(range.from)} \u2013 ${Dates.nice(range.to)}") }
        cardRows(earned, columns, { "r" + it.id }) { e -> ListRow(e.name, meta = Dates.nice(e.date, true), amount = fm(e.amount, state)) }
    }
    if (hasRoom(columns) && state.incomes.isNotEmpty()) item("inc-room") { IncomeRoom(state, ref, columns) }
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

internal fun LazyListScope.receivedItems(state: State, range: Range, onEdit: (ReceivedMoney) -> Unit, onAdd: () -> Unit, columns: Int = 1) {
    val got = Finance.receivedIn(state, range)
    if (got.isEmpty()) { item("rec-empty") { TipEmpty("money-received", onAdd) }; return }
    item("rec-head") {
        StatPanel(listOf(StatItem("Received in period", fm(got.sumOf { it.amount }, state)), StatItem("All time", fm(state.received.sumOf { it.amount }, state))))
    }
    val by = RECEIVED_LABEL.keys.map { k -> k to got.filter { it.kind == k }.sumOf { it.amount } }.filter { it.second > 0 }.sortedByDescending { it.second }
    if (by.size > 1) item("rec-kinds") { ByKind(by, state) }
    cardRows(got, columns, { it.id }) { e ->
        ListRow(
            receivedTitle(e), meta = Dates.nice(e.date) + (if (!e.note.isNullOrEmpty()) " \u00B7 ${e.note}" else ""), onClick = { onEdit(e) },
            leading = { Icon(RECEIVED_ICON[e.kind] ?: Icons.Outlined.Payments, null, Modifier.size(20.dp), tint = Lc.muted) },
            amount = "+" + fm(e.amount, state), amountColor = Lc.ok,
        )
    }
}

/** "By kind", closed until tapped. */
@Composable
private fun ByKind(by: List<Pair<String, Double>>, state: State) {
    var open by rememberSaveable { mutableStateOf(false) }
    val max = maxOf(1.0, by.maxOf { it.second })
    LCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = Space.lg, vertical = Space.xs)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Space.tap).clickable(role = Role.Button, onClickLabel = if (open) "Hide" else "Show") { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CardTitle("By kind", Modifier.weight(1f))
            Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = Lc.muted)
        }
        if (open) Column(Modifier.padding(bottom = Space.sm), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val w = columnWidth(by.map { fm(it.second, state) }, MaterialTheme.typography.bodyMedium)
            for ((k, v) in by) BarRow(RECEIVED_LABEL.getValue(k), v / max, fm(v, state), w)
        }
    }
}

// ---------- Subscriptions (5.7) ----------

internal fun LazyListScope.subsItems(state: State, ref: String, onEdit: (Subscription) -> Unit, onAdd: () -> Unit, columns: Int = 1) {
    val subs = state.subscriptions.filter { !it.isExpense }.sortedBy { Engine.subDue(it) ?: "9999" }
    if (subs.isEmpty()) { item("sub-empty") { TipEmpty("money-subscriptions", onAdd) }; return }
    val live = subs.filter { it.status == SubStatus.ACTIVE || it.status == SubStatus.TRIAL }
    val monthly = live.sumOf { Engine.monthlyEquivalent(it) }
    val trials = subs.count { it.status == SubStatus.TRIAL }
    item("sub-head") {
        val items = listOfNotNull(
            if (monthly != 0.0) StatItem("Per month", fm(monthly, state), "${live.size} active" + if (trials > 0) ", $trials ${if (trials == 1) "trial" else "trials"}" else "") else null,
            if (monthly != 0.0) StatItem("Per year", fm(monthly * 12, state)) else null,
            if (trials > 0 && monthly == 0.0) StatItem("Trials", "$trials", "running") else null,
        )
        if (items.isNotEmpty()) StatPanel(items)
    }
    val anyCheck = subs.any { it.status == SubStatus.ACTIVE }
    cardRows(subs, columns, { it.id }) { s -> SubRow(s, state, ref, anyCheck, onEdit) }
    if (hasRoom(columns)) item("sub-room") { BillsRoom(state, ref, columns, state.copy(tasks = emptyList(), manualExpenses = emptyList(), subscriptions = subs)) }
}

@Composable
private fun SubRow(s: Subscription, state: State, ref: String, keepGap: Boolean, onEdit: (Subscription) -> Unit) {
    val app = LocalApp.current
    val st = Engine.subStatus(s, ref)
    val due = Engine.subDue(s)
    val cycle = cycleText("every ${Dates.unitLabel(s.cycleEvery, s.cycleUnit)}")
    val meta = when (s.status) {
        SubStatus.CANCELLED -> "Cancelled ${Dates.nice(s.cancelledAt)}"
        SubStatus.PAUSED -> "Paused \u00B7 $cycle"
        else -> {
            val time = due?.let { if (s.status == SubStatus.TRIAL) "Trial ends ${Dates.nice(it)}" else dueText(it, ref, "Renews") }
            // the cycle only where it fits: a short date and not the usual monthly one
            listOfNotNull(time, cycle.takeIf { time == null || (it != "Monthly" && time.length <= 13) }).joinToString(" \u00B7 ")
        }
    }
    val live = s.status == SubStatus.ACTIVE || s.status == SubStatus.TRIAL
    ListRow(
        s.name, meta = meta, metaColor = if (live && st == "overdue") Lc.bad else if (s.status == SubStatus.TRIAL || (live && st != "ok")) Lc.warn else Lc.muted,
        onClick = { onEdit(s) }, amount = fm(s.amount, state), done = "pay:${s.id}" in app.finishing,
        trailing = {
            if (s.status == SubStatus.ACTIVE) RowCheck("Mark ${s.name} paid", "pay:${s.id}" in app.finishing) { app.paySub(s.id, "pay:${s.id}") }
            else if (keepGap) CheckGap()
            MoreMenu("More for ${s.name}", listOf(
                MoreItem("Edit", Icons.Outlined.Edit, { onEdit(s) }),
                MoreItem("Mark cancelled", Icons.Outlined.Close, {
                    app.update { d -> d.copy(subscriptions = d.subscriptions.map { if (it.id == s.id) it.copy(status = SubStatus.CANCELLED, cancelledAt = ref) else it }) }
                    app.toast("Marked cancelled") { app.update { d -> d.copy(subscriptions = d.subscriptions.map { if (it.id == s.id) s else it }) } }
                }, danger = true, hidden = s.status == SubStatus.CANCELLED),
            ))
        },
    )
}
