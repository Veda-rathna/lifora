package com.lifora.app.ui.money

import com.lifora.app.ui.components.signedPercent
import com.lifora.app.ui.components.Legend
import com.lifora.app.ui.components.PeriodBar
import com.lifora.app.ui.components.tight
import com.lifora.app.ui.components.WallTile
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.ui.components.cardRows
import com.lifora.app.ui.components.LegendDot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Bills
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.model.State
import com.lifora.app.model.SubStatus
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.components.BarChart
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.StatItem
import com.lifora.app.ui.components.StatPanel
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.ui.graphics.Color
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.finishTask
import com.lifora.app.ui.shell.paySub
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

// ---------- Bills (5.10) ----------

private val CYCLE_ONE = mapOf("day" to "Daily", "week" to "Weekly", "month" to "Monthly", "year" to "Yearly")
internal fun cycleText(c: String): String {
    val m = Regex("^every (?:1 )?(day|week|month|year)$").find(c)
    return if (m != null) CYCLE_ONE.getValue(m.groupValues[1]) else c.replaceFirstChar { it.uppercase() }
}

/** "Overdue 1 day" when past, else "[word] 22 Dec". */
internal fun dueText(date: String, ref: String, word: String = "Due"): String {
    val late = Dates.diffDays(date, ref)
    return if (late > 0) "Overdue $late ${if (late == 1) "day" else "days"}" else "$word ${Dates.nice(date)}"
}

internal fun LazyListScope.billsItems(state: State, ref: String, onEditSub: (String) -> Unit, onAddBill: () -> Unit, columns: Int = 1) {
    val list = Bills.bills(state)
    val weekEnd = Dates.addDays(ref, 7)
    if (list.isEmpty()) { item("bill-empty") { TipEmpty("money-bills", onAddBill) }; return }
    item("bill-head") {
        val auto = list.filter { it.autopay }
        val week = list.filter { it.next != null && it.next >= ref && it.next <= weekEnd }
        val items = listOfNotNull(
            list.sumOf { it.monthly }.takeIf { it > 0 }?.let { StatItem("Per month", fm(Math.round(it).toDouble(), state)) },
            week.takeIf { it.isNotEmpty() }?.let { StatItem("Due in 7 days", fm(week.sumOf { it.amount }, state), "${week.size} bill${if (week.size == 1) "" else "s"}") },
            auto.takeIf { it.isNotEmpty() }?.let { StatItem("On autopay", "${auto.size} / ${list.size}", "${fm(Math.round(auto.sumOf { it.monthly }).toDouble(), state)} a month") },
        )
        if (items.isNotEmpty()) StatPanel(items)
    }
    val anyCheck = list.any { checkable(it, weekEnd) }
    cardRows(list, columns, { it.kind + it.id }) { b -> BillRow(b, state, ref, weekEnd, anyCheck, onEditSub) }
    if (hasRoom(columns)) item("bill-room") { BillsRoom(state, ref, columns) }
}

// ---------- Repeating expenses ----------

/** Everything that repeats and is not a subscription: rent, fees, house help, and tasks with an amount that come back. */
internal fun LazyListScope.repeatItems(state: State, ref: String, onEdit: (String) -> Unit, onAdd: () -> Unit, columns: Int = 1) {
    val list = Bills.bills(state).filter { it.repeats }
    val ended = state.subscriptions.filter { it.isExpense && it.status == SubStatus.CANCELLED }
    if (list.isEmpty() && ended.isEmpty()) { item("rep-empty") { TipEmpty("money-repeats", onAdd) }; return }
    val weekEnd = Dates.addDays(ref, 7)
    val monthly = list.sumOf { it.monthly }
    if (monthly > 0) item("rep-head") {
        StatPanel(listOf(StatItem("Per month", fm(Math.round(monthly).toDouble(), state)), StatItem("Per year", fm(Math.round(monthly * 12).toDouble(), state))))
    }
    val anyCheck = list.any { checkable(it, weekEnd) }
    cardRows(list, columns, { it.kind + it.id }) { b -> BillRow(b, state, ref, weekEnd, anyCheck, onEdit) }
    if (ended.isNotEmpty()) {
        item("rep-ended") { SectionHeader("Ended") }
        cardRows(ended, columns, { "x" + it.id }) { s ->
            ListRow(s.name, meta = "Ended ${Dates.nice(s.cancelledAt)}", onClick = { onEdit(s.id) }, amount = fm(s.amount, state), quiet = true)
        }
    }
    if (hasRoom(columns) && list.isNotEmpty()) item("rep-room") {
        BillsRoom(state, ref, columns, state.copy(tasks = state.tasks.filter { it.recurrence != null }, subscriptions = state.subscriptions.filter { it.isExpense }))
    }
}

private fun checkable(b: Bills.Bill, weekEnd: String) = !b.autopay && b.next != null && b.next <= weekEnd

@Composable
private fun BillRow(b: Bills.Bill, state: State, ref: String, weekEnd: String, keepGap: Boolean, onEditSub: (String) -> Unit) {
    val app = LocalApp.current
    val late = b.next != null && b.next < ref
    val key = "pay:${b.id}"
    val open = { if (b.kind == "sub") onEditSub(b.id) else app.go(Tab.TASKS, b.id) }
    ListRow(
        b.name,
        meta = listOfNotNull(if (b.kind == "sub" && b.next == null) "Paused" else null, b.next?.let { dueText(it, ref) }, if (b.autopay) "Autopay" else cycleText(b.cycle).takeIf { b.next == null || (!late && it.length <= 7) }).joinToString(" \u00B7 "),
        metaColor = if (late) Lc.bad else Lc.muted, onClick = open, amount = fm(b.amount, state), done = key in app.finishing,
        trailing = {
            if (checkable(b, weekEnd)) RowCheck("Mark ${b.name} paid", key in app.finishing) {
                if (b.kind == "sub") app.paySub(b.id, key) else app.finishTask(b.id, key = key) { it.copy(cost = b.amount) }
            } else if (keepGap) CheckGap()
            MoreMenu("More for ${b.name}", listOf(
                MoreItem(if (b.autopay) "Turn off autopay" else "Turn on autopay", Icons.Outlined.CreditCard, { setAutopay(app, b, !b.autopay) }),
                MoreItem("Edit", Icons.Outlined.Edit, open),
            ))
        },
    )
}

private fun setAutopay(app: com.lifora.app.ui.shell.AppController, b: Bills.Bill, on: Boolean) {
    app.update { d ->
        if (b.kind == "sub") d.copy(subscriptions = d.subscriptions.map { if (it.id == b.id) it.copy(autopay = on) else it })
        else d.copy(tasks = d.tasks.map { if (it.id == b.id) it.copy(autopay = on) else it })
    }
    app.toast(if (on) "${b.name} set to autopay" else "${b.name}: you pay it yourself")
}

// ---------- Report (5.11) ----------

private val SOURCE = mapOf("manual" to "Everyday spending", "subscription" to "Subscriptions", "repeat" to "Repeating expenses", "task" to "Bills and tasks", "service" to "Servicing", "group" to "Your share in groups")

internal fun LazyListScope.reportItems(state: State, onAdd: () -> Unit) {
    item("report") { ReportBody(state, onAdd) }
}

@Composable
private fun ReportBody(state: State, onAdd: () -> Unit) {
    val months = remember(state) { Bills.reportMonths(state) }
    var m by rememberSaveable { mutableStateOf(months.first()) }
    if (m !in months) m = months.first()
    var exporting by remember { mutableStateOf(false) }
    val r = remember(state, m) { Bills.monthReport(state, m) }
    val i = months.indexOf(m)
    fun f(n: Double) = fm(Math.round(n).toDouble(), state)
    fun pct(a: Double, b: Double) = if (b != 0.0) Math.round((a - b) / b * 100).toInt() else 0
    fun change(now: Double, prev: Double) = if (prev != 0.0) signedPercent(pct(now, prev)) else "new"
    val maxCat = maxOf(1.0, r.byCat.maxOfOrNull { maxOf(it.amount, it.prev) } ?: 0.0)
    val up = r.prevSpent != 0.0 && r.spent > r.prevSpent
    if (months.size == 1 && r.income == 0.0 && r.spent == 0.0) {
        TipEmpty("money-report", onAdd)
        return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        PeriodBar(rangeLabel("$m-01", "$m-28", "month"), { m = months[i + 1] }, { m = months[i - 1] }, "Older month", "Newer month", canBack = i < months.size - 1, canNext = i > 0) {
            MoreMenu("More for the report", listOf(MoreItem("Export", Icons.Outlined.Download, { exporting = true })))
        }
        if (exporting) ExcelDialog("month") { exporting = false }
        val stats = listOfNotNull(
            if (r.income != 0.0) StatItem("Income", f(r.income)) else null,
            if (r.spent != 0.0) StatItem("Spent", f(r.spent), if (r.prevSpent != 0.0) "${signedPercent(pct(r.spent, r.prevSpent))} vs ${Dates.nice(Dates.addDays("$m-01", -1)).substringAfter(' ').substringBefore(' ')}" else "No data last month", if (up) Lc.bad else Color.Unspecified) else null,
            if (r.saved != 0.0) StatItem(if (r.saved >= 0) "Saved" else "Overspent", f(Math.abs(r.saved)), "${Math.round(r.rate * 100)}% of income", if (r.saved < 0) Lc.bad else Color.Unspecified) else null,
            if (r.avg3 != 0.0) StatItem("3-month average", f(r.avg3), "${if (r.spent <= r.avg3) "Below" else "Above"} average") else null,
        )
        if (stats.isNotEmpty()) StatPanel(stats)
        LCard(Modifier.fillMaxWidth()) {
            SubTitle("Spending by day")
            if (r.daily.all { it == 0.0 }) Text("No spending recorded this month.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            else BarChart(r.daily.map { it.toFloat() }, labels = r.daily.indices.map { "${it + 1}" }, color = barTone(), description = "Spending by day")
        }
        TwoCol("report", listOf<WallTile>(
            "categories" to {
                LCard(Modifier.fillMaxWidth()) {
                    SubTitle("By category")
                    // the two bars of each row
                    Legend(Modifier.padding(bottom = Space.sm)) {
                        LegendDot(barTone(), "This month"); LegendDot(Lc.faint.copy(alpha = 0.55f), "Last month")
                    }
                    if (r.byCat.isEmpty()) Text("No spending recorded this month.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val amountWidth = maxOf(columnWidth(r.byCat.map { f(it.amount) }, MaterialTheme.typography.bodyMedium), columnWidth(r.byCat.map { change(it.amount, it.prev) }, MaterialTheme.typography.bodySmall))
                        r.byCat.forEachIndexed { k, c ->
                            NameBar(c.name, { side ->
                                Column(side.width(amountWidth), horizontalAlignment = Alignment.End) {
                                    Text(f(c.amount), maxLines = 1, softWrap = false, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        change(c.amount, c.prev), maxLines = 1, softWrap = false,
                                        style = MaterialTheme.typography.bodySmall, color = if (c.prev != 0.0 && c.amount > c.prev) Lc.bad else Lc.muted,
                                    )
                                }
                            }) { bars ->
                                Column(bars, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    ProgressBar((c.amount / maxCat).toFloat(), if (k == 0) Lc.accent else barTone(), height = 6.dp)
                                    // last month: a lighter bar that still shows on the track
                                    ProgressBar((c.prev / maxCat).toFloat(), Lc.faint.copy(alpha = 0.55f), height = 4.dp)
                                }
                            }
                        }
                    }
                }
            },
            "types" to {
                LCard(Modifier.fillMaxWidth()) {
                    SubTitle("By type", gap = Space.xs)
                    if (r.spent == 0.0) Text("Nothing spent this month.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    else {
                        for ((k, v) in r.bySource.entries.filter { it.value != 0.0 }.sortedByDescending { it.value }) MiniLine(SOURCE[k] ?: k, f(v), "${Math.round(v / r.spent * 100)}%")
                        SubTitle("Biggest expenses", Modifier.padding(top = Space.md))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val w = columnWidth(r.top.map { Dates.short(it.date) }, MaterialTheme.typography.bodySmall)
                            for (e in r.top) DatedLine(Dates.short(e.date), w, e.label, f(e.amount))
                        }
                    }
                }
            },
        ))
    }
}

/** One line of a mini list: name, amount, share of the total. */
@Composable
private fun MiniLine(name: String, amount: String, share: String) {
    val tight = tight()
    if (tight) Text(name, Modifier.padding(top = Space.sm), style = MaterialTheme.typography.bodyMedium)
    Row(Modifier.fillMaxWidth().heightIn(min = if (tight) 0.dp else 38.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        if (!tight) Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(amount, if (tight) Modifier.weight(1f) else Modifier, style = MaterialTheme.typography.bodyMedium)
        Text(share, Modifier.width(columnWidth(listOf("100%"), MaterialTheme.typography.bodySmall)), style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = TextAlign.End, maxLines = 1, softWrap = false)
    }
}
