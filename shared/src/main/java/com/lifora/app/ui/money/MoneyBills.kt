package com.lifora.app.ui.money

import com.lifora.app.platform.BackHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Check
import com.lifora.app.ui.tasks.TChip
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.FoldHeader
import com.lifora.app.domain.Finance
import com.lifora.app.model.Subscription
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.signedPercent
import com.lifora.app.ui.components.Legend
import com.lifora.app.ui.components.PeriodBar
import com.lifora.app.ui.components.WallTile
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.ui.components.cardRows
import com.lifora.app.ui.components.LegendDot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreditCard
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
import com.lifora.app.domain.Shares
import com.lifora.app.ui.components.Donut
import com.lifora.app.model.State
import com.lifora.app.model.SubStatus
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

/** Every bill in one list: subscriptions, what repeats, and tasks with an amount. [subsOnly] leaves the subscriptions. What has ended is folded at the end. */
internal fun LazyListScope.billsItems(
    state: State, ref: String, subsOnly: Boolean, setSubsOnly: (Boolean) -> Unit, onEditSub: (String) -> Unit, onAdd: () -> Unit, columns: Int = 1, onEditOnce: (String) -> Unit,
) {
    val subs = state.subscriptions.filter { !it.isExpense }.associateBy { it.id }
    fun Bills.Bill.sub() = if (kind == "sub") subs[id] else null
    val all = Bills.bills(state)
    val list = if (subsOnly) all.filter { it.sub() != null } else all
    val ended = state.subscriptions.filter { it.status == SubStatus.CANCELLED && (!subsOnly || !it.isExpense) }
    // the filter only says something where there is something else beside the subscriptions
    if (subsOnly || (subs.isNotEmpty() && all.any { it.sub() == null })) item("bill-filter") { TChip("Subscriptions only", subsOnly, { setSubsOnly(!subsOnly) }) }
    if (list.isEmpty() && ended.isEmpty()) { item("bill-empty") { TipEmpty(if (subsOnly) "money-subscriptions" else "money-bills", onAdd) }; return }
    val weekEnd = Dates.addDays(ref, 7)
    val monthly = Math.round(list.sumOf { it.monthly }).toDouble()
    val week = list.filter { it.next != null && it.next >= ref && it.next <= weekEnd }
    val auto = list.filter { it.autopay }
    val trials = list.count { it.sub()?.status == SubStatus.TRIAL }
    val stats = listOfNotNull(
        if (monthly > 0) StatItem("Per month", fm(monthly, state), if (trials > 0) "$trials ${if (trials == 1) "trial" else "trials"}" else null) else null,
        if (monthly > 0 && subsOnly) StatItem("Per year", fm(Math.round(list.sumOf { it.monthly } * 12).toDouble(), state)) else null,
        week.takeIf { it.isNotEmpty() }?.let { StatItem("Due in 7 days", fm(week.sumOf { it.amount }, state), "${week.size} bill${if (week.size == 1) "" else "s"}") },
        auto.takeIf { it.isNotEmpty() && !subsOnly }?.let { StatItem("On autopay", "${auto.size} / ${list.size}", "${fm(Math.round(auto.sumOf { it.monthly }).toDouble(), state)} a month") },
    )
    if (stats.isNotEmpty()) item("bill-head") { StatPanel(stats) }
    val anyCheck = list.any { checkable(it, weekEnd) }
    cardRows(list, columns, { it.kind + it.id }) { b -> BillRow(b, b.sub(), state, ref, weekEnd, anyCheck, onEditSub, onEditOnce) }
    if (ended.isNotEmpty()) item("bill-ended") {
        var open by rememberSaveable { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            FoldHeader("Ended", ended.size, open) { open = !open }
            if (open) for (s in ended) androidx.compose.runtime.key(s.id) {
                ListRow(s.name, meta = "${if (s.isExpense) "Ended" else "Cancelled"} ${Dates.nice(s.cancelledAt)}", onClick = { onEditSub(s.id) }, amount = fm(s.amount, state), quiet = true)
            }
        }
    }
    val chart = if (subsOnly) subsDonut(state) else billsDonut(state)
    if (hasRoom(columns) && list.isNotEmpty()) item("bill-room") {
        BillsRoom(state, ref, columns, if (subsOnly) state.copy(tasks = emptyList(), manualExpenses = emptyList(), subscriptions = subs.values.toList()) else state, chart)
    } else chart?.let { (_, show) -> item("bill-donut") { show() } }
}

private fun checkable(b: Bills.Bill, weekEnd: String) = !b.autopay && b.next != null && b.next <= weekEnd

/** One bill. [sub] is set when it is a subscription, which can also be a trial, be paid early and be cancelled. */
@Composable
private fun BillRow(b: Bills.Bill, sub: Subscription?, state: State, ref: String, weekEnd: String, keepGap: Boolean, onEditSub: (String) -> Unit, onEditOnce: (String) -> Unit) {
    val app = LocalApp.current
    val late = b.next != null && b.next < ref
    val trial = sub?.status == SubStatus.TRIAL
    val key = "pay:${b.id}"
    val open = { if (b.kind == "sub") onEditSub(b.id) else if (!b.repeats) onEditOnce(b.id) else app.go(Tab.TASKS, b.id) }
    val time = b.next?.let { if (trial) "Trial ends ${Dates.nice(it)}" else dueText(it, ref, if (sub != null) "Renews" else "Due") }
    ListRow(
        b.name,
        meta = listOfNotNull(if (b.kind == "sub" && b.next == null) "Paused" else null, time, com.lifora.app.domain.Foreigns.text(b.foreign, b.amount), if (b.autopay && !trial) "Autopay" else cycleText(b.cycle).takeIf { b.next == null || (!late && !trial && it.length <= 7) }).joinToString(" \u00B7 "),
        metaColor = if (late) Lc.bad else if (trial) Lc.warn else Lc.muted, onClick = open, amount = fm(b.amount, state), done = key in app.finishing,
        trailing = {
            if (checkable(b, weekEnd) && !trial) RowCheck("Mark ${b.name} paid", key in app.finishing) {
                if (b.kind == "sub") app.paySub(b.id, key) else app.finishTask(b.id, key = key) { it.copy(cost = b.amount) }
            } else if (keepGap) CheckGap()
            MoreMenu("More for ${b.name}", listOf(
                MoreItem("Edit", Icons.Outlined.Edit, open),
                MoreItem(if (b.autopay) "Turn off autopay" else "Turn on autopay", Icons.Outlined.CreditCard, { setAutopay(app, b, !b.autopay) }),
                // paid before its time: no circle, but still possible
                MoreItem("Mark paid", Icons.Outlined.Check, { app.paySub(b.id, key) }, hidden = sub?.status != SubStatus.ACTIVE || checkable(b, weekEnd)),
                MoreItem("Mark cancelled", Icons.Outlined.Close, {
                    val was = app.state.subscriptions.find { it.id == b.id }
                    fun set(to: (Subscription) -> Subscription) = app.update { d -> d.copy(subscriptions = d.subscriptions.map { if (it.id == b.id) to(it) else it }) }
                    set { it.copy(status = SubStatus.CANCELLED, cancelledAt = ref) }
                    app.toast("Marked cancelled") { if (was != null) set { was } }
                }, danger = true, hidden = sub == null),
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

/** One month beside the one before it. Opens from Expenses. */
internal fun LazyListScope.reportItems(state: State, onBack: () -> Unit, onAdd: () -> Unit) {
    item("report") {
        BackHandler { onBack() }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "All expenses", onBack)
                Text("Month report", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
            ReportBody(state, onAdd)
        }
    }
}

/** Income beside spending, month by month. */
@Composable
private fun CashFlow(state: State) {
    val ref = Dates.today()
    val flow = remember(state, ref) {
        Finance.monthsBack(6, ref).map { r ->
            Triple(Dates.short(r.from).substringAfter(' '), Finance.incomeIn(state, r).sumOf { it.amount }, Finance.spentIn(state, r).sumOf { it.amount })
        }
    }
    LCard(Modifier.fillMaxWidth()) {
        SubTitle("Cash flow, last 6 months")
        if (flow.all { it.second <= 0 && it.third <= 0 }) Text("No income or spending in the last 6 months yet.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        else {
            BarChart(
                flow.map { it.second.toFloat() }, labels = flow.map { it.first }, second = flow.map { it.third.toFloat() },
                color = Lc.accent, secondColor = barTone(), height = 150.dp, description = "Income and spending by month",
            )
            Row(Modifier.padding(top = Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.lg)) { LegendDot(Lc.accent, "Income"); LegendDot(barTone(), "Spending") }
        }
    }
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
            GhostButton("Export", { exporting = true })
        }
        if (exporting) ExcelDialog("month") { exporting = false }
        val stats = listOfNotNull(
            if (r.income != 0.0) StatItem("Income", f(r.income)) else null,
            if (r.spent != 0.0) StatItem("Spent", f(r.spent), if (r.prevSpent != 0.0) "${signedPercent(pct(r.spent, r.prevSpent))} vs ${Dates.nice(Dates.addDays("$m-01", -1)).substringAfter(' ').substringBefore(' ')}" else "No data last month", if (up) Lc.bad else Color.Unspecified) else null,
            if (r.saved != 0.0) StatItem(if (r.saved >= 0) "Left" else "Overspent", f(Math.abs(r.saved)), "${Math.round(Math.abs(r.rate) * 100)}% of income", if (r.saved < 0) Lc.bad else Color.Unspecified) else null,
            if (r.avg3 != 0.0) StatItem("3-month average", f(r.avg3), "${if (r.spent <= r.avg3) "Below" else "Above"} average") else null,
        )
        if (stats.isNotEmpty()) StatPanel(stats)
        LCard(Modifier.fillMaxWidth()) {
            SubTitle("Spending by day")
            if (r.daily.all { it == 0.0 }) Text("No spending recorded this month.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            else BarChart(r.daily.map { it.toFloat() }, labels = r.daily.indices.map { "${it + 1}" }, color = barTone(), description = "Spending by day")
        }
        TwoCol("report", listOf<WallTile>(
            "cash-flow" to { CashFlow(state) },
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
                    SubTitle("By type")
                    if (r.spent == 0.0) Text("Nothing spent this month.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    else {
                        Donut(remember(r) { Shares.split(r.bySource.map { (k, v) -> Shares.Share(SOURCE[k] ?: k, v) }) }, "Spent", ::f)
                        SubTitle("Biggest expenses", Modifier.padding(top = Space.lg))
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
