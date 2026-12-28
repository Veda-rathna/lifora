package com.lifora.app.ui.money

import com.lifora.app.ui.theme.Space
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.BarChart
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.ui.components.cardRows
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Icon
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Foreigns
import com.lifora.app.domain.Range
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.State
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.components.StatItem
import com.lifora.app.ui.components.StatPanel
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.receiveIncome
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc

// ---------- Expenses (5.4) ----------

internal fun LazyListScope.expensesItems(
    state: State, range: Range, onEdit: (ManualExpense) -> Unit, onAdd: () -> Unit, openGroup: (String) -> Unit, columns: Int = 1, onReport: (() -> Unit)? = null,
) {
    val report: LazyListScope.() -> Unit = { if (onReport != null) item("exp-report") { ListRow("Month report", meta = "This month beside the last one", onClick = onReport, leading = { Icon(Icons.Outlined.BarChart, null, Modifier.size(20.dp), tint = Lc.muted) }, trailing = { Icon(Icons.Outlined.ChevronRight, null, Modifier.padding(end = Space.sm), tint = Lc.muted) }) } }
    val spent = Finance.spentIn(state, range)
    if (spent.isEmpty()) { item("exp-empty") { TipEmpty("money-expenses", onAdd) }; report(); return }
    item("exp-head") {
        StatPanel(listOf(StatItem("Spent in period", fm(spent.sumOf { it.amount }, state)), StatItem("Entries", "${spent.size}")))
    }
    report()
    spentDonut(state, range)?.let { (_, chart) -> item("exp-donut") { chart() } }
    // looked up once for the list, not in every row that scrolls in
    val categories = state.categories.associateBy { it.id }; val byHand = state.manualExpenses.associateBy { it.id }
    cardRows(spent.withIndex().toList(), columns, { "e${it.index}-${it.value.id}" }) { (_, e) ->
        val cat = categories[e.categoryId]
        val manual = byHand[e.id]
        val group = if (manual == null && e.source == "group") state.groups.firstOrNull { g -> g.expenses.any { it.id == e.id } } else null
        val from = if (e.source == "group") listOfNotNull(cat?.name, "your share").joinToString(" \u00B7 ") else if (e.source == "repeat") listOfNotNull(cat?.name, "repeats").joinToString(" \u00B7 ") else if (e.source != "manual") "from ${e.source}" else cat?.name
        ListRow(
            e.label, meta = listOfNotNull(Dates.nice(e.date), Foreigns.meta(e.foreign, e.amount), from).joinToString(" \u00B7 "),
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
                if (month != 0.0) StatItem("Paid this month", fm(month, state)) else null,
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
                    (if (next!! < ref) "Was due " else "Next ") + Dates.nice(next), Foreigns.text(i.foreign, i.amount),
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
    if (!hasRoom(columns)) incomeDonut(state, ref)?.let { (_, chart) -> item("inc-donut") { chart() } }
    if (earned.isNotEmpty()) {
        item("inc-hist-title") { SectionHeader("Paid to you, ${Dates.nice(range.from)} \u2013 ${Dates.nice(range.to)}") }
        cardRows(earned, columns, { "r" + it.id }) { e -> ListRow(e.name, meta = listOfNotNull(Dates.nice(e.date, true), Foreigns.meta(e.foreign, e.amount)).joinToString(" \u00B7 "), amount = "+" + fm(e.amount, state), amountColor = Lc.ok) }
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
    if (state.received.isEmpty()) { item("rec-empty") { TipEmpty("money-received", onAdd) }; return }
    item("rec-note") { Note("Gifts, refunds and cashback. It is not counted as income." + if (got.isEmpty()) " Nothing in this period." else "") }
    if (got.isEmpty()) return
    item("rec-head") {
        StatPanel(listOf(StatItem("Received in period", fm(got.sumOf { it.amount }, state)), StatItem("All time", fm(state.received.sumOf { it.amount }, state))))
    }
    receivedDonut(state, range)?.let { (_, chart) -> item("rec-donut") { chart() } }
    cardRows(got, columns, { it.id }) { e ->
        ListRow(
            receivedTitle(e), meta = listOfNotNull(Dates.nice(e.date), Foreigns.meta(e.foreign, e.amount), e.note?.ifEmpty { null }).joinToString(" \u00B7 "), onClick = { onEdit(e) },
            leading = { Icon(RECEIVED_ICON[e.kind] ?: Icons.Outlined.Payments, null, Modifier.size(20.dp), tint = Lc.muted) },
            amount = "+" + fm(e.amount, state), amountColor = Lc.ok,
        )
    }
}


