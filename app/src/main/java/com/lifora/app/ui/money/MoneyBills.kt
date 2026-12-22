package com.lifora.app.ui.money

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Bills
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.model.State
import com.lifora.app.ui.components.BarChart
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

// ---------- Bills (5.10) ----------

private val CYCLE_ONE = mapOf("day" to "Daily", "week" to "Weekly", "month" to "Monthly", "year" to "Yearly")
private fun cycleText(c: String): String {
    val m = Regex("^every (?:1 )?(day|week|month|year)$").find(c)
    return if (m != null) CYCLE_ONE.getValue(m.groupValues[1]) else c.replaceFirstChar { it.uppercase() }
}

internal fun LazyListScope.billsItems(state: State, ref: String, onEditSub: (String) -> Unit, onAddBill: () -> Unit) {
    val list = Bills.bills(state)
    val weekEnd = Dates.addDays(ref, 7)
    item("bill-head") {
        val auto = list.filter { it.autopay }
        val week = list.filter { it.next != null && it.next >= ref && it.next <= weekEnd }
        StatPanel(listOf(
            Stat("Bills per month", fm(Math.round(list.sumOf { it.monthly }).toDouble(), state)),
            Stat("On autopay", "${auto.size} / ${list.size}", "${fm(Math.round(auto.sumOf { it.monthly }).toDouble(), state)} a month"),
            Stat("Due in 7 days", fm(week.sumOf { it.amount }, state), "${week.size} bill${if (week.size == 1) "" else "s"}"),
            Stat("Pay yourself", "${list.size - auto.size}", "need you to pay"),
        ))
    }
    item("bill-hint") { Note("Autopay bills are recorded as paid on their date.") }
    if (list.isEmpty()) { item("bill-empty") { TipEmpty("money-bills", onAddBill) }; return }
    items(list, key = { it.kind + it.id }) { b -> BillRow(b, state, ref, weekEnd, onEditSub) }
}

@Composable
private fun BillRow(b: Bills.Bill, state: State, ref: String, weekEnd: String, onEditSub: (String) -> Unit) {
    val app = LocalApp.current
    val late = b.next != null && b.next < ref
    MRow(
        if (b.autopay) Icons.Outlined.CreditCard else if (b.kind == "sub") Icons.Outlined.Repeat else Icons.Outlined.Receipt,
        titleWithTail(b.name, fm(b.amount, state), Lc.muted),
        onClick = { if (b.kind == "sub") onEditSub(b.id) else app.go(Tab.TASKS, b.id) },
        accent = if (late) Lc.bad else null, showIcon = screenWidthDp() >= 400,
        meta = {
            MetaLine(state, b.categoryId, (if (b.next != null) "${if (late) "Was due" else "Next"} ${Dates.nice(b.next)} (${Dates.relative(b.next, ref)}) \u00B7 " else "") + cycleText(b.cycle), color = if (late) Lc.bad else Lc.muted)
            Row(
                Modifier.heightIn(min = 40.dp).clickable(role = Role.Switch) { setAutopay(app, b, !b.autopay) }
                    .semantics(mergeDescendants = true) { stateDescription = if (b.autopay) "On" else "Off" },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Switch(
                    b.autopay, null,
                    colors = SwitchDefaults.colors(checkedThumbColor = Lc.onAccent, checkedTrackColor = Lc.accent, uncheckedThumbColor = Lc.muted, uncheckedTrackColor = Lc.panel3, uncheckedBorderColor = Lc.line2),
                )
                Text("Autopay", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        },
        trailing = {
            if (!b.autopay && b.next != null && b.next <= weekEnd) RowButton("Paid", {
                app.update { d ->
                    if (b.kind == "sub") d.copy(subscriptions = d.subscriptions.map { if (it.id == b.id) Engine.renewSub(it, ref) else it })
                    else d.copy(tasks = d.tasks.map { if (it.id == b.id) Engine.completeTask(it, ref) { c -> c.copy(cost = it.amount) } else it })
                }
                app.toast("Payment recorded")
            }, modifier = Modifier.padding(end = Space.xs))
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

private val SOURCE = mapOf("manual" to "Everyday spending", "subscription" to "Subscriptions", "task" to "Bills and tasks", "service" to "Servicing", "group" to "Your share in groups")

internal fun LazyListScope.reportItems(state: State) {
    item("report") { ReportBody(state) }
}

@Composable
private fun ReportBody(state: State) {
    val months = remember(state) { Bills.reportMonths(state) }
    var m by rememberSaveable { mutableStateOf(months.first()) }
    if (m !in months) m = months.first()
    var exporting by remember { mutableStateOf(false) }
    val r = remember(state, m) { Bills.monthReport(state, m) }
    val i = months.indexOf(m)
    fun f(n: Double) = fm(Math.round(n).toDouble(), state)
    fun pct(a: Double, b: Double) = if (b != 0.0) Math.round((a - b) / b * 100).toInt() else 0
    val maxCat = maxOf(1.0, r.byCat.maxOfOrNull { maxOf(it.amount, it.prev) } ?: 0.0)
    val up = r.prevSpent != 0.0 && r.spent > r.prevSpent
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ m = months[i + 1] }, enabled = i < months.size - 1) { Icon(Icons.Outlined.ChevronLeft, "Older month") }
            Text(rangeLabel("$m-01", "$m-28", "month"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            IconButton({ m = months[i - 1] }, enabled = i > 0) { Icon(Icons.Outlined.ChevronRight, "Newer month") }
            SecondaryButton("Export", { exporting = true }, icon = Icons.Outlined.Download)
        }
        if (exporting) ExcelDialog("month") { exporting = false }
        StatPanel(listOf(
            Stat("Income", f(r.income)),
            Stat("Spent", f(r.spent), if (r.prevSpent != 0.0) "${if (pct(r.spent, r.prevSpent) > 0) "+" else ""}${pct(r.spent, r.prevSpent)}% vs last month" else "No data last month", bad = up, capBad = up),
            Stat(if (r.saved >= 0) "Saved" else "Overspent", f(Math.abs(r.saved)), "${Math.round(r.rate * 100)}% of income", bad = r.saved < 0),
            Stat("3-month average", f(r.avg3), if (r.avg3 != 0.0) "${if (r.spent <= r.avg3) "Below" else "Above"} average" else null, capBad = r.avg3 != 0.0 && r.spent > r.avg3),
        ))
        LCard(Modifier.fillMaxWidth()) {
            SubTitle("Spending by day")
            if (r.daily.all { it == 0.0 }) Text("No spending recorded this month.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            else BarChart(r.daily.map { it.toFloat() }, labels = r.daily.indices.map { "${it + 1}" }, color = barTone(), description = "Spending by day")
        }
        TwoCol(listOf(
            {
                LCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("By category", style = MaterialTheme.typography.titleSmall)
                        Text("  vs last month", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    }
                    Box0()
                    if (r.byCat.isEmpty()) Text("No spending recorded this month.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        r.byCat.forEachIndexed { k, c ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                                Text(c.name, Modifier.weight(0.9f), style = MaterialTheme.typography.bodyMedium)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    ProgressBar((c.amount / maxCat).toFloat(), if (k == 0) Lc.accent else barTone(), height = 6.dp)
                                    // last month: a lighter bar that still shows on the track
                                    ProgressBar((c.prev / maxCat).toFloat(), Lc.faint.copy(alpha = 0.55f), height = 4.dp)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(f(c.amount), style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        if (c.prev != 0.0) "${if (pct(c.amount, c.prev) > 0) "+" else ""}${pct(c.amount, c.prev)}%" else "new",
                                        style = MaterialTheme.typography.bodySmall, color = if (c.prev != 0.0 && c.amount > c.prev) Lc.bad else Lc.muted,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            {
                LCard(Modifier.fillMaxWidth()) {
                    SubTitle("By type")
                    if (r.spent == 0.0) Text("Nothing spent this month.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    else {
                        for ((k, v) in r.bySource.entries.filter { it.value != 0.0 }.sortedByDescending { it.value }) MiniLine(SOURCE[k] ?: k, f(v), "${Math.round(v / r.spent * 100)}%", boldFirst = true)
                        SubTitle("Biggest expenses", Modifier.padding(top = Space.md))
                        for (e in r.top) MiniLine(Dates.nice(e.date), f(e.amount), null, title = e.label)
                    }
                }
            },
        ))
    }
}

@Composable
private fun Box0() { androidx.compose.foundation.layout.Spacer(Modifier.padding(top = Space.sm)) }

/** One line of a mini list: [first] (muted, or bold), optional [title], amount, optional share. */
@Composable
private fun MiniLine(first: String, amount: String, share: String?, boldFirst: Boolean = false, title: String? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 38.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        if (boldFirst) Text(first, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        else {
            Text(first, Modifier.width(56.dp), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            Text(title ?: "", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
        Text(amount, style = MaterialTheme.typography.bodyMedium)
        if (share != null) Text(share, Modifier.width(40.dp), style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = TextAlign.End)
    }
}
