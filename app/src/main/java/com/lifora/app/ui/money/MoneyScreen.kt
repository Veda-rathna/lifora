package com.lifora.app.ui.money

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Range
import com.lifora.app.model.Budget
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.Subscription
import com.lifora.app.ui.add.ExpenseForm
import com.lifora.app.ui.add.IncomeForm
import com.lifora.app.ui.add.ReceivedForm
import com.lifora.app.ui.add.SubscriptionForm
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.OptionSheet
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.money.more.GroupsView
import com.lifora.app.ui.money.more.NetWorthView
import com.lifora.app.ui.money.more.OwedView
import com.lifora.app.ui.money.more.TradingView
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.GlassTabs
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Sub-tab ids and labels, in the web's order (Money.tsx VIEWS). */
internal val MONEY_VIEWS = listOf(
    "overview" to "Overview", "expenses" to "Expenses", "budgets" to "Budgets", "bills" to "Bills", "subs" to "Subscriptions",
    "income" to "Income", "received" to "Received", "goals" to "Savings", "networth" to "Net worth", "report" to "Report",
    "owed" to "Owed", "groups" to "Groups", "trading" to "Trading",
)

private val FOCUS_TABS = setOf("bills", "budgets", "report", "owed", "groups", "trading", "goals", "networth", "received")
private const val MORE_TAB = "__more"
private val NARROW = 760.dp
private val WIDE = 1100.dp

/** What is being edited in a form of this screen. */
private sealed interface Editing {
    data class Sub(val sub: Subscription) : Editing
    data class Income(val income: IncomeSource?) : Editing
    data class Received(val item: ReceivedMoney?) : Editing
    data class Expense(val expense: ManualExpense?) : Editing
    data class Budget(val budget: com.lifora.app.model.Budget?) : Editing
}

/**
 * The Money tab (Money.tsx). [focus] as the web: a sub-tab name (bills, budgets, report, owed, groups, trading, goals, networth, received)
 * or the id of a subscription (opens its form), income, received money (opens its form), budget, savings goal, person, group, trade or account.
 */
@Composable
fun MoneyScreen(focus: String?, initialView: String? = null) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    var view by rememberSaveable { mutableStateOf(initialView ?: "overview") }
    var period by rememberSaveable { mutableStateOf("month") }
    var from by rememberSaveable { mutableStateOf(Finance.periodRange("month", ref).from) }
    var to by rememberSaveable { mutableStateOf(Finance.periodRange("month", ref).to) }
    var editing by remember { mutableStateOf<Editing?>(null) }
    var addingGoal by rememberSaveable { mutableStateOf(false) }
    var goalId by rememberSaveable { mutableStateOf<String?>(null) }
    var groupId by rememberSaveable { mutableStateOf<String?>(null) }
    var personId by rememberSaveable { mutableStateOf<String?>(null) }
    val range = Range(from, to)

    LaunchedEffect(focus) {
        val f = focus ?: return@LaunchedEffect
        val st = app.state
        val sub = st.subscriptions.find { it.id == f }
        val rc = st.received.find { it.id == f }
        when {
            sub != null -> { view = "subs"; editing = Editing.Sub(sub) }
            st.incomes.any { it.id == f } -> view = "income"
            rc != null -> { view = "received"; editing = Editing.Received(rc) }
            st.budgets.any { it.id == f } -> view = "budgets"
            st.savingsGoals.any { it.id == f } -> { view = "goals"; goalId = f }
            st.people.any { it.id == f } -> { view = "owed"; personId = f }
            st.groups.any { it.id == f || it.expenses.any { x -> x.id == f } } -> {
                view = "groups"; groupId = st.groups.first { it.id == f || it.expenses.any { x -> x.id == f } }.id
            }
            st.trades.any { it.id == f } -> view = "trading"
            st.accounts.any { it.id == f } -> view = "networth"
            f in FOCUS_TABS -> view = f
        }
    }

    // the header add button follows the open view
    val addLabel: String? = when (view) {
        "goals" -> "New savings goal"; "budgets" -> "New budget"; "income" -> "Add income"; "received" -> "Add received money"
        "subs" -> "New subscription"; "bills" -> "New bill"; "owed" -> "Add money owed"
        "groups" -> if (groupId != null && state.groups.any { it.id == groupId }) null else "New group"
        "trading" -> "New trade"; "networth" -> "New account"
        else -> "Add expense"
    }
    val onAdd: () -> Unit = {
        when (view) {
            "goals" -> addingGoal = true
            "budgets" -> editing = Editing.Budget(null)
            "income" -> app.add = AddKind.INCOME
            "received" -> app.add = AddKind.RECEIVED
            "subs", "bills" -> app.add = AddKind.SUB
            "owed" -> com.lifora.app.ui.money.more.MoneyMoreAdd.owed()
            "groups" -> com.lifora.app.ui.money.more.MoneyMoreAdd.group()
            "trading" -> com.lifora.app.ui.money.more.MoneyMoreAdd.trade()
            "networth" -> com.lifora.app.ui.money.more.MoneyMoreAdd.account()
            else -> app.add = AddKind.EXPENSE
        }
    }

    val wide = view == "overview" || view == "report"
    val budCols = if (screenWidthDp() >= 700) 2 else 1
    GlassPage(header = {
        PageHeader("Money", addLabel, onAdd)
        Box(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(start = Space.pageX, end = Space.pageX, bottom = Space.xs)) { MoneySubNav(MONEY_VIEWS, view, onChange = { if (it == "groups" && view == "groups") groupId = null; view = it }) }
    }) { pad ->
        LazyColumn(
            Modifier.widthIn(max = if (wide) WIDE else NARROW).fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            val setPeriod = { p: String ->
                period = p
                val r = if (p == "custom") Range(Dates.addDays(ref, -29), ref) else Finance.periodRange(p, ref)
                from = r.from; to = r.to
            }
            val setRange = { r: Range -> from = r.from; to = r.to }
            val picker: LazyListScope.() -> Unit = { item("period") { PeriodPicker(period, setPeriod, range, setRange) } }
            when (view) {
                "overview" -> { picker(); overviewItems(state, range, ref, { view = it }, { app.add = AddKind.EXPENSE }) }
                "expenses" -> { picker(); expensesItems(state, range, { editing = Editing.Expense(it) }, { app.add = AddKind.EXPENSE }, { groupId = it; view = "groups" }) }
                "budgets" -> budgetsItems(state, { editing = Editing.Budget(it) }, { editing = Editing.Budget(null) }, budCols)
                "bills" -> billsItems(state, ref, { id -> state.subscriptions.find { it.id == id }?.let { editing = Editing.Sub(it) } }, { app.add = AddKind.SUB })
                "subs" -> subsItems(state, ref, { editing = Editing.Sub(it) }, { app.add = AddKind.SUB })
                "income" -> incomeItems(state, ref, range, { editing = Editing.Income(it) }, { app.add = AddKind.INCOME })
                "received" -> { picker(); receivedItems(state, range, { editing = Editing.Received(it) }, { app.add = AddKind.RECEIVED }) }
                "goals" -> goalsItems(state, goalId, { goalId = it }, addingGoal, { addingGoal = it })
                "report" -> reportItems(state)
                "owed" -> item("owed") { OwedView(personId, { personId = it }) }
                "groups" -> item("groups") { GroupsView(groupId, { groupId = it }) }
                "trading" -> item("trading") { TradingView() }
                "networth" -> item("networth") { NetWorthView() }
            }
        }
    }

    when (val e = editing) {
        is Editing.Sub -> SubscriptionForm(e.sub, { editing = null })
        is Editing.Income -> IncomeForm(e.income, { editing = null })
        is Editing.Received -> ReceivedForm(e.item, { editing = null })
        is Editing.Expense -> ExpenseForm(e.expense, { editing = null })
        is Editing.Budget -> BudgetForm(e.budget, { editing = null })
        null -> {}
    }
}

/**
 * Section tabs (SubNav with `show`): as many tabs as fit on one line (at most 5 from 600dp, 7 from 1200dp), the rest behind a final
 * "More" tab. The open section always has a visible tab. Track uses it too (show: tablet 6, wide 6). Back returns to the section the page opened on.
 */
@Composable
/** Section tabs: what does not fit goes behind "More". */
internal fun MoneySubNav(items: List<Pair<String, String>>, value: String, onChange: (String) -> Unit, tabletCap: Int = 5, wideCap: Int = 7) {
    val start = rememberSaveable { mutableListOf<Any?>(value) }
    BackHandler(enabled = value != start[0] && items.any { it.first == start[0] }) { onChange(start[0] as String) }
    val w = screenWidthDp()
    val cap = if (w >= 1200) wideCap else if (w >= 600) tabletCap else items.size
    var more by remember { mutableStateOf(false) }
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gap = 0
        val widths = items.mapIndexed { i, _ -> subcompose("m$i") { Tab(items[i].second, false) {} }.first().measure(loose).width }
        val moreW = subcompose("mm") { Tab("More", false) {} }.first().measure(loose).width
        val avail = constraints.maxWidth - 8.dp.roundToPx()
        val all = items.size
        val activeIdx = items.indexOfFirst { it.first == value }
        fun fits(n: Int, withMore: Boolean): Boolean {
            val ws = widths.take(n).toMutableList()
            if (activeIdx >= n && n > 0) ws[n - 1] = widths[activeIdx]
            if (withMore) ws += moreW
            return ws.sum() + gap * (ws.size - 1) <= avail
        }
        var n = if (cap >= all && fits(all, false)) all else {
            var k = minOf(cap, all - 1)
            while (k > 1 && !fits(k, true)) k--
            maxOf(1, k)
        }
        n = minOf(n, all)
        val shown = items.take(n).toMutableList()
        if (activeIdx >= n) shown[n - 1] = items[activeIdx]
        val hidden = items.filter { it !in shown }
        val placeables = subcompose("row") {
            GlassTabs(shown + (if (hidden.isNotEmpty()) listOf(MORE_TAB to "More") else emptyList()), value, { if (it == MORE_TAB) more = true else onChange(it) }, Modifier.fillMaxWidth(), stretch = true,
                description = { if (it == MORE_TAB) "More sections" else null })
        }.map { it.measure(constraints.copy(minHeight = 0)) }
        val h = placeables.maxOfOrNull { it.height } ?: 0
        layout(constraints.maxWidth, h) { placeables.forEach { it.placeRelative(0, 0) } }
    }
    if (more) {
        OptionSheet("More sections", items, value, { more = false }) { more = false; onChange(it) }
    }
}

@Composable
private fun Tab(label: String, on: Boolean, description: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(if (on) Lc.panel3 else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics { role = Role.Tab; selected = on; if (description != null) contentDescription = description }
            .heightIn(min = 40.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Lc.ink else Lc.muted, maxLines = 1, softWrap = false) }
}

/** "December 2026", "14\u201320 Dec", "2026", "1 Dec \u2013 31 Dec" (rangeLabel.ts). */
internal fun rangeLabel(from: String, to: String, mode: String): String {
    val months = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    val mon = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val (fy, fm, fd) = Dates.parse(from)
    val (ty, tm, td) = Dates.parse(to)
    val thisYear = Dates.toLocal(Dates.today()).year
    if (mode == "year") return fy.toString()
    if (mode == "month" || (fd == 1 && fy == ty && fm == tm && td >= 28)) return "${months[fm - 1]} $fy"
    if (mode == "week" && fy == ty && fm == tm) return "$fd\u2013$td ${mon[fm - 1]}${if (fy != thisYear) " $fy" else ""}"
    if (fy == ty && fy == thisYear) return "${Dates.nice(from)} \u2013 ${Dates.nice(to)}"
    return "${Dates.nice(from, true)} \u2013 ${Dates.nice(to, true)}"
}

private val PERIODS = listOf("week" to "Week", "month" to "Month", "quarter" to "Quarter", "year" to "Year", "custom" to "Custom")

/** Select "Period" with previous / next arrows and the range label; Custom shows From and To dates (PeriodPicker). */
@Composable
internal fun PeriodPicker(period: String, setPeriod: (String) -> Unit, range: Range, setRange: (Range) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            SelectField(PERIODS, period, setPeriod, Modifier.width(if (screenWidthDp() < 400) 112.dp else 130.dp), sheetTitle = "Period")
            if (period != "custom") {
                IconButton({ setRange(Finance.shiftRange(period, range, -1)) }) { Icon(Icons.Outlined.ChevronLeft, "Previous") }
                Text(
                    rangeLabel(range.from, range.to, period), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton({ setRange(Finance.shiftRange(period, range, 1)) }) { Icon(Icons.Outlined.ChevronRight, "Next") }
            }
        }
        if (period == "custom") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
            DateField(range.from, { v -> if (v != null) setRange(range.copy(from = v)) }, Modifier.weight(1f), label = "From", max = range.to)
            DateField(range.to, { v -> if (v != null) setRange(range.copy(to = v)) }, Modifier.weight(1f), label = "To", min = range.from)
        }
    }
}
