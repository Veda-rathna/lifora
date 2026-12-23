package com.lifora.app.ui.money

import com.lifora.app.ui.components.pageColumns
import com.lifora.app.platform.IS_COMPUTER
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Range
import com.lifora.app.model.Budget
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.Subscription
import com.lifora.app.platform.ScrollBar
import com.lifora.app.platform.pageWidth
import com.lifora.app.ui.add.ExpenseForm
import com.lifora.app.ui.add.IncomeForm
import com.lifora.app.ui.add.ReceivedForm
import com.lifora.app.ui.add.SubscriptionForm
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.OptionSheet
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.liquidGlass
import com.lifora.app.ui.money.more.AccountsView
import com.lifora.app.ui.money.more.GroupsView
import com.lifora.app.ui.money.more.NetWorthView
import com.lifora.app.ui.money.more.OwedView
import com.lifora.app.ui.money.more.TradingView
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.OnFocus
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/**
 * The tabs of Money. The web has 14 sections (Money.tsx VIEWS); the ones that belong together share a tab here, with a switch at
 * the top of the page. The first three fit on every phone, the other six are the tiles under More.
 */
private class MoneyTab(val label: String, val icon: ImageVector, val views: List<String>)

private val MONEY_TABS = listOf(
    MoneyTab("Overview", Icons.Outlined.PieChart, listOf("overview")),
    MoneyTab("Expenses", Icons.Outlined.ShoppingCart, listOf("expenses", "report")),
    MoneyTab("Bills", Icons.Outlined.Receipt, listOf("bills", "subs")),
    MoneyTab("Budgets", Icons.Outlined.DonutLarge, listOf("budgets")),
    MoneyTab("Income", Icons.Outlined.Payments, listOf("income", "received")),
    MoneyTab("Accounts", Icons.Outlined.AccountBalance, listOf("accounts", "networth")),
    MoneyTab("Savings", Icons.Outlined.Savings, listOf("goals")),
    MoneyTab("Shared", Icons.Outlined.Groups, listOf("owed", "groups")),
    MoneyTab("Trading", Icons.AutoMirrored.Outlined.ShowChart, listOf("trading")),
)

/** Section ids and names, as on the web. */
internal val MONEY_VIEWS = listOf(
    "overview" to "Overview", "expenses" to "Expenses", "accounts" to "Accounts", "budgets" to "Budgets", "bills" to "Bills", "subs" to "Subscriptions",
    "income" to "Income", "received" to "Received", "goals" to "Savings", "networth" to "Net worth", "report" to "Report",
    "owed" to "Owed", "groups" to "Groups", "trading" to "Trading",
)

private val FOCUS_TABS = setOf("accounts", "bills", "budgets", "report", "owed", "groups", "trading", "goals", "networth", "received", "expenses", "income", "subs")
private val NARROW = pageWidth(760.dp)
private val WIDE = pageWidth(1100.dp)

/** What the Money tab shows: a section, or the account or group [open] in it. */
private data class MoneyPage(val view: String, val open: String?) { val wide get() = view == "overview" || view == "report" }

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
    var accountId by rememberSaveable { mutableStateOf<String?>(null) }
    var personId by rememberSaveable { mutableStateOf<String?>(null) }
    val range = Range(from, to)
    var exporting by remember { mutableStateOf(false) }
    val hasSpent = remember(state) { Finance.spentIn(state, Range("0000-01-01", "9999-12-31")).isNotEmpty() }

    OnFocus(focus) { f ->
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
            st.accounts.any { it.id == f } -> { view = "accounts"; accountId = f }
            f in FOCUS_TABS -> view = f
        }
    }

    // the header add button follows the open view
    val addLabel: String? = when (view) {
        "goals" -> "New savings goal"; "budgets" -> "New budget"; "income" -> "Add income"; "received" -> "Add received money"
        "subs" -> "New subscription"; "bills" -> "New bill"; "owed" -> "Add money owed"
        "groups" -> if (groupId != null && state.groups.any { it.id == groupId }) null else "New group"
        "trading" -> "New trade"; "networth" -> "New account"
        "accounts" -> if (accountId != null && state.accounts.any { it.id == accountId }) "Add to Money" else "New account"
        "overview" -> "Add to Money"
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
            "accounts" -> app.add = if (accountId != null && state.accounts.any { it.id == accountId }) AddKind.MONEY_MENU else AddKind.ACCOUNT
            "overview" -> app.add = AddKind.MONEY_MENU
            else -> app.add = AddKind.EXPENSE
        }
    }

    val tab = MONEY_TABS.first { view in it.views }
    // where each section was scrolled to, for the way back from one account or one group; a section picked in the tabs starts at its top
    val scrolls = remember { HashMap<String, LazyListState>() }
    val show = { v: String -> if (v != view) scrolls.remove(v); groupId = null; accountId = null; view = v }
    // one account or one group can be open: the page is about that, with its own way back
    val page = MoneyPage(view, accountId.takeIf { view == "accounts" && state.accounts.any { a -> a.id == it } } ?: groupId.takeIf { view == "groups" && state.groups.any { g -> g.id == it } })

    val columns = pageColumns()
    val budCols = if (IS_COMPUTER) columns else if (screenWidthDp() >= 700) 2 else 1
    GlassPage(page, header = {
        PageHeader("Money", addLabel, onAdd, voice = true)
        // the tabs share the list's width and left edge on a tablet
        Box(Modifier.widthIn(max = if (page.wide) WIDE else NARROW).fillMaxWidth().padding(start = Space.pageX, end = Space.pageX, bottom = Space.xs)) { MoneySubNav(MONEY_TABS.map { it.views.first() to it.label }, tab.views.first(), onChange = show, icons = MONEY_TABS.associate { it.views.first() to it.icon }) }
    }) { at, pad ->
        val sameTab = tab.takeIf { at.view in it.views }
        val list = if (at.open != null) rememberLazyListState() else remember(at, scrolls[at.view]) { scrolls.getOrPut(at.view) { LazyListState() } }
        ScrollBar(list)
        LazyColumn(
            Modifier.widthIn(max = if (at.wide) WIDE else NARROW).fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter),
            state = list,
            contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            val setPeriod = { p: String ->
                period = p
                val r = if (p == "custom") Range(Dates.addDays(ref, -29), ref) else Finance.periodRange(p, ref)
                from = r.from; to = r.to
            }
            val setRange = { r: Range -> from = r.from; to = r.to }
            fun LazyListScope.picker(more: List<MoreItem> = emptyList()) { item("period") { PeriodPicker(period, setPeriod, range, setRange, more) } }
            val switch = MONEY_TABS.first { at.view in it.views }.views
            if (switch.size > 1 && at.open == null) item("switch") { Segmented(MONEY_VIEWS.filter { it.first in switch }, if (sameTab != null) view else at.view, show) }
            when (at.view) {
                "overview" -> { if (state.manualExpenses.isNotEmpty() || state.incomes.isNotEmpty() || hasSpent) picker(); overviewItems(state, range, ref, { view = it }, { app.add = AddKind.EXPENSE }, { accountId = it; view = "accounts" }, { app.add = AddKind.ACCOUNT }) }
                "accounts" -> item("accounts") { AccountsView(at.open, { accountId = it }) }
                "expenses" -> { if (hasSpent) picker(if (Finance.spentIn(state, range).isEmpty()) emptyList() else listOf(MoreItem("Export", Icons.Outlined.Download, { exporting = true }))); expensesItems(state, range, { editing = Editing.Expense(it) }, { app.add = AddKind.EXPENSE }, { groupId = it; view = "groups" }, columns) }
                "budgets" -> budgetsItems(state, { editing = Editing.Budget(it) }, budCols)
                "bills" -> billsItems(state, ref, { id -> state.subscriptions.find { it.id == id }?.let { editing = Editing.Sub(it) } }, { app.add = AddKind.SUB }, columns)
                "subs" -> subsItems(state, ref, { editing = Editing.Sub(it) }, { app.add = AddKind.SUB }, columns)
                "income" -> incomeItems(state, ref, range, { editing = Editing.Income(it) }, { app.add = AddKind.INCOME }, columns)
                "received" -> { if (state.received.isNotEmpty()) picker(); receivedItems(state, range, { editing = Editing.Received(it) }, { app.add = AddKind.RECEIVED }, columns) }
                "goals" -> goalsItems(state, goalId, { goalId = it }, addingGoal, { addingGoal = it })
                "report" -> reportItems(state) { app.add = AddKind.EXPENSE }
                "owed" -> item("owed") { OwedView(personId, { personId = it }) }
                "groups" -> item("groups") { GroupsView(at.open, { groupId = it }) }
                "trading" -> item("trading") { TradingView() }
                "networth" -> item("networth") { NetWorthView() }
            }
        }
    }

    if (exporting) ExcelDialog("month") { exporting = false }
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
 * "More" tab. The open section always has a visible tab. Progress uses it too. Back returns to the section the page opened on.
 */
@Composable
internal fun MoneySubNav(items: List<Pair<String, String>>, value: String, onChange: (String) -> Unit, tabletCap: Int = 5, wideCap: Int = 7, icons: Map<String, ImageVector> = emptyMap()) =
    com.lifora.app.ui.components.OverflowTabs(items, value, onChange, tabletCap = tabletCap, wideCap = wideCap, icons = icons)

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

/** The range on one short line: "Dec 2026", "Oct\u2013Dec", "2026", "14\u201320 Dec". */
private fun shortLabel(from: String, to: String, mode: String): String {
    val mon = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val (fy, fm, _) = Dates.parse(from)
    val (_, tm, _) = Dates.parse(to)
    return when (mode) {
        "month" -> "${mon[fm - 1]} $fy"
        "quarter" -> "${mon[fm - 1]}\u2013${mon[tm - 1]}" + (if (fy != Dates.toLocal(Dates.today()).year) " $fy" else "")
        else -> rangeLabel(from, to, mode)
    }
}

/** One 48dp row: period, previous / next arrows round the range, "..." for [more]; Custom shows From and To dates (PeriodPicker). */
@Composable
internal fun PeriodPicker(period: String, setPeriod: (String) -> Unit, range: Range, setRange: (Range) -> Unit, more: List<MoreItem> = emptyList()) {
    var choosing by remember { mutableStateOf(false) }
    val name = PERIODS.first { it.first == period }.second
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(Modifier.fillMaxWidth().heightIn(min = Space.tap), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.height(Space.tap).clip(CircleShape).liquidGlass().clickable(role = Role.DropdownList) { choosing = true }
                    .semantics { contentDescription = "Period: $name" }.padding(start = 14.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(18.dp), tint = Lc.muted)
            }
            if (period != "custom") {
                IconButton({ setRange(Finance.shiftRange(period, range, -1)) }, Modifier.width(40.dp)) { Icon(Icons.Outlined.ChevronLeft, "Previous") }
                Text(
                    shortLabel(range.from, range.to, period), if (IS_COMPUTER) Modifier.widthIn(min = 96.dp) else Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                IconButton({ setRange(Finance.shiftRange(period, range, 1)) }, Modifier.width(40.dp)) { Icon(Icons.Outlined.ChevronRight, "Next") }
                if (IS_COMPUTER) Spacer(Modifier.weight(1f))
            } else Spacer(Modifier.weight(1f))
            MoreMenu("More for this period", more)
        }
        if (period == "custom") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
            DateField(range.from, { v -> if (v != null) setRange(range.copy(from = v)) }, Modifier.weight(1f), label = "From", max = range.to)
            DateField(range.to, { v -> if (v != null) setRange(range.copy(to = v)) }, Modifier.weight(1f), label = "To", min = range.from)
        }
    }
    if (choosing) OptionSheet("Period", PERIODS, period, { choosing = false }) { setPeriod(it); choosing = false }
}
