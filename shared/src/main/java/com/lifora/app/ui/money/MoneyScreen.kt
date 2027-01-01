package com.lifora.app.ui.money

import androidx.compose.runtime.SideEffect
import com.lifora.app.platform.BackHandler
import com.lifora.app.domain.Edition
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.components.scrollToKey
import androidx.compose.runtime.LaunchedEffect
import com.lifora.app.ui.money.more.MoneyMoreAdd
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.add.BillForm
import com.lifora.app.model.Task
import com.lifora.app.ui.components.PeriodChoice
import com.lifora.app.ui.components.PeriodBar
import com.lifora.app.ui.components.pageColumns
import com.lifora.app.platform.IS_COMPUTER
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Range
import com.lifora.app.domain.Uses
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
import com.lifora.app.ui.add.RepeatForm
import com.lifora.app.ui.add.SubscriptionForm
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.OptionSheet
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.money.more.AccountsView
import com.lifora.app.ui.money.more.GroupsView
import com.lifora.app.ui.money.more.OwedView
import com.lifora.app.ui.money.more.TradingView
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.OnFocus
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Space

/**
 * The tabs of Money. The web has 14 sections (Money.tsx VIEWS); the ones that belong together share a tab here, with a switch at
 * the top of the page. The first three fit on every phone, the others are in the tiles behind "All".
 */
private class MoneyTab(val id: String, private val called: String, val icon: ImageVector) { val label get() = Uses.money(id)?.label ?: called }

private val MONEY_TABS = listOf(
    MoneyTab("overview", "Overview", Icons.Outlined.PieChart),
    MoneyTab("expenses", "Expenses", Icons.Outlined.ShoppingCart),
    MoneyTab("bills", "Bills", Icons.Outlined.Receipt),
    MoneyTab("budgets", "Budgets", Icons.Outlined.DonutLarge),
    MoneyTab("income", "Income", Icons.Outlined.Payments),
    MoneyTab("accounts", "Accounts", Icons.Outlined.AccountBalance),
    MoneyTab("goals", "Savings", Icons.Outlined.Savings),
    MoneyTab("owed", "Owed and shared", Icons.Outlined.Groups),
    MoneyTab("trading", "Trading", Icons.AutoMirrored.Outlined.ShowChart),
)

/** The pages of Money, by id and name. */
internal val MONEY_VIEWS get() = MONEY_TABS.map { it.id to it.label }
internal fun moneyIcon(id: String) = MONEY_TABS.first { it.id == id }.icon

/** What the app Money has in its bar; its other pages are under More. */
internal val MONEY_BAR = listOf("overview", "expenses", "bills", "budgets")

/** What stands on a page of Money under a heading or behind a button, with the page it is on. A link and the search open it by its id, as when it was a page of its own. */
internal class MoneyInside(val id: String, val label: String, val page: String)
internal val MONEY_INSIDE = listOf(
    MoneyInside("report", "Month report", "expenses"), MoneyInside("repeats", "Repeating expenses", "bills"), MoneyInside("subs", "Subscriptions", "bills"),
    MoneyInside("received", "Received money", "income"), MoneyInside("networth", "Net worth", "accounts"), MoneyInside("groups", "Groups", "owed"),
)

private val NARROW = pageWidth(760.dp)
private val WIDE = pageWidth(1100.dp)

/** Stands for the report where an open account or group has its id. */
private const val REPORT = "/report"

/** What the Money tab shows: a page, or the account, the group or the report [open] in it. */
private data class MoneyPage(val view: String, val open: String?) { val wide get() = view == "overview" || open == REPORT }

/** What is being edited in a form of this screen. */
private sealed interface Editing {
    data class Sub(val sub: Subscription) : Editing
    data class Repeat(val expense: Subscription) : Editing
    data class Bill(val task: Task) : Editing
    data class Income(val income: IncomeSource?) : Editing
    data class Received(val item: ReceivedMoney?) : Editing
    data class Expense(val expense: ManualExpense?) : Editing
    data class Budget(val budget: com.lifora.app.model.Budget?) : Editing
}

/**
 * The Money tab (Money.tsx). [focus] is an id of [MONEY_VIEWS] or [MONEY_INSIDE],
 * or the id of a subscription (opens its form), income, received money (opens its form), budget, savings goal, person, group, trade or account.
 */
@Composable
fun MoneyScreen(focus: String?, initialView: String? = null) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    var view by rememberSaveable { mutableStateOf(focus.takeIf { f -> Edition.money && MONEY_VIEWS.any { it.first == f } } ?: "overview") }
    var period by rememberSaveable { mutableStateOf("month") }
    var from by rememberSaveable { mutableStateOf(Finance.periodRange("month", ref).from) }
    var to by rememberSaveable { mutableStateOf(Finance.periodRange("month", ref).to) }
    var editing by remember { mutableStateOf<Editing?>(null) }
    var addingGoal by rememberSaveable { mutableStateOf(false) }
    var goalId by rememberSaveable { mutableStateOf<String?>(null) }
    var groupId by rememberSaveable { mutableStateOf<String?>(null) }
    var accountId by rememberSaveable { mutableStateOf<String?>(null) }
    var personId by rememberSaveable { mutableStateOf<String?>(null) }
    var report by rememberSaveable { mutableStateOf(false) }
    var subsOnly by rememberSaveable { mutableStateOf(false) }
    var jump by remember { mutableStateOf<String?>(null) }
    val range = Range(from, to)
    var exporting by remember { mutableStateOf(false) }
    val hasSpent = remember(state) { Finance.spentIn(state, Range("0000-01-01", "9999-12-31")).isNotEmpty() }

    fun openView(id: String) {
        view = MONEY_INSIDE.find { it.id == id }?.page ?: id
        Uses.money(view)?.let(app::bringBack)
        report = id == "report"; subsOnly = id == "subs"; groupId = null; accountId = null
        jump = id.takeIf { it == "received" || it == "groups" }
    }
    LaunchedEffect(Unit) { if (initialView != null) openView(initialView) }

    OnFocus(focus) { f ->
        val st = app.state
        val sub = st.subscriptions.find { it.id == f }
        val rc = st.received.find { it.id == f }
        val bill = st.tasks.find { it.id == f && it.amount != null }
        when {
            bill != null -> { openView("bills"); editing = Editing.Bill(bill) }
            sub != null -> { openView("bills"); editing = if (sub.isExpense) Editing.Repeat(sub) else Editing.Sub(sub) }
            st.incomes.any { it.id == f } -> openView("income")
            rc != null -> { openView("received"); editing = Editing.Received(rc) }
            st.budgets.any { it.id == f } -> openView("budgets")
            st.savingsGoals.any { it.id == f } -> { openView("goals"); goalId = f }
            st.people.any { it.id == f } -> { openView("owed"); personId = f }
            st.groups.any { it.id == f || it.expenses.any { x -> x.id == f } } -> {
                openView("owed"); groupId = st.groups.first { it.id == f || it.expenses.any { x -> x.id == f } }.id
            }
            st.trades.any { it.id == f } -> openView("trading")
            st.accounts.any { it.id == f } -> { openView("accounts"); accountId = f }
            MONEY_VIEWS.any { it.first == f } || MONEY_INSIDE.any { it.id == f } -> openView(f)
        }
    }

    // in the app Money every page is a place of its own, and the way back from it leads to the first one
    SideEffect { app.moneyView = view }
    BackHandler(Edition.money && view != "overview") { openView("overview") }

    // one account, one group or the report can be open: the page is about that, with its own way back
    val inAccount = view == "accounts" && state.accounts.any { it.id == accountId }
    val inGroup = view == "owed" && state.groups.any { it.id == groupId }
    val page = MoneyPage(view, if (inAccount) accountId else if (inGroup) groupId else if (view == "expenses" && report) REPORT else null)

    // the header add button follows the open page
    val add: Pair<String, () -> Unit>? = when (view) {
        "goals" -> "New savings goal" to { addingGoal = true }
        "budgets" -> "New budget" to { editing = Editing.Budget(null) }
        "income" -> "Add income" to { app.add = AddKind.INCOME }
        "bills" -> if (subsOnly) "New subscription" to { app.add = AddKind.SUB } else "New bill" to { app.add = AddKind.BILL }
        "owed" -> if (inGroup) null else "Add money owed" to { MoneyMoreAdd.owed() }
        "trading" -> "New trade" to { MoneyMoreAdd.trade() }
        "accounts" -> if (inAccount) "Add to Money" to { app.add = AddKind.MONEY_MENU } else "New account" to { app.add = AddKind.ACCOUNT }
        "overview" -> "Add to Money" to { app.add = AddKind.MONEY_MENU }
        else -> "Add expense" to { app.add = AddKind.EXPENSE }
    }

    val editBill = { id: String -> state.subscriptions.find { it.id == id }?.let { editing = if (it.isExpense) Editing.Repeat(it) else Editing.Sub(it) }; Unit }

    // where each section was scrolled to, for the way back from one account or one group; a section picked in the tabs starts at its top
    val scrolls = remember { HashMap<String, LazyListState>() }
    val show = { v: String -> if (v != view) scrolls.remove(v); openView(v) }
    val columns = pageColumns()
    val budCols = if (IS_COMPUTER) columns else if (screenWidthDp() >= 700) 2 else 1
    GlassPage(page, header = {
        PageHeader(if (Edition.money) MONEY_VIEWS.first { it.first == view }.second else "Money", add?.first, add?.second ?: {}, voice = true, width = if (page.wide) WIDE else NARROW)
        // the tabs share the list's width and left edge on a tablet
        if (!Edition.money) Box(Modifier.widthIn(max = if (page.wide) WIDE else NARROW).fillMaxWidth().padding(start = Space.pageX, end = Space.pageX, bottom = Space.xs)) { MoneySubNav(MONEY_VIEWS.filter { (id, _) -> id == view || Uses.money(id)?.let { Uses.used(state.settings, it) } != false }, view, onChange = show, icons = MONEY_TABS.associate { it.id to it.icon }, all = "All money pages") }
    }) { at, pad ->
        val list = if (at.open != null) rememberLazyListState() else remember(at, scrolls[at.view]) { scrolls.getOrPut(at.view) { LazyListState() } }
        ScrollBar(list)
        LaunchedEffect(jump) { if (at.view == view) jump?.let { list.scrollToKey(it); jump = null } }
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
            fun LazyListScope.picker(onExport: (() -> Unit)? = null) { item("period") { PeriodPicker(period, setPeriod, range, setRange, onExport) } }
            when (at.view) {
                "overview" -> overviewItems(state, ref, show) { app.add = AddKind.EXPENSE }
                "accounts" -> item("accounts") { AccountsView(at.open, { accountId = it }) }
                "expenses" -> if (at.open == REPORT) reportItems(state, { report = false }) { app.add = AddKind.EXPENSE } else {
                    if (hasSpent) picker(if (Finance.spentIn(state, range).isEmpty()) null else ({ exporting = true }))
                    expensesItems(state, range, { editing = Editing.Expense(it) }, { app.add = AddKind.EXPENSE }, { openView("owed"); groupId = it }, columns, if (hasSpent) ({ report = true }) else null)
                }
                "budgets" -> budgetsItems(state, { editing = Editing.Budget(it) }, { editing = Editing.Budget(null) }, budCols)
                "bills" -> billsItems(state, ref, subsOnly, { subsOnly = it }, editBill, { app.add = if (subsOnly) AddKind.SUB else AddKind.BILL }, columns, { id -> state.tasks.find { it.id == id }?.let { editing = Editing.Bill(it) } })
                "income" -> {
                    if (state.incomes.isNotEmpty() || state.received.isNotEmpty()) picker()
                    incomeItems(state, ref, range, { editing = Editing.Income(it) }, { app.add = AddKind.INCOME }, columns)
                    // the same page, and still never counted as income
                    item("received") { SectionHeader("Received money") { if (state.received.isNotEmpty()) GhostButton("Add received money", { app.add = AddKind.RECEIVED }) } }
                    receivedItems(state, range, { editing = Editing.Received(it) }, { app.add = AddKind.RECEIVED }, columns)
                }
                "goals" -> goalsItems(state, goalId, { goalId = it }, addingGoal, { addingGoal = it })
                "owed" -> {
                    if (at.open == null) {
                        item("owed-head") { SectionHeader("Money owed") }
                        item("owed") { OwedView(personId, { personId = it }) }
                        item("groups") { SectionHeader("Groups") { if (state.groups.isNotEmpty()) GhostButton("New group", { MoneyMoreAdd.group() }) } }
                    }
                    item("groups-list") { GroupsView(at.open, { groupId = it }) }
                }
                "trading" -> item("trading") { TradingView() }
            }
        }
    }

    if (exporting) ExcelDialog("month") { exporting = false }
    when (val e = editing) {
        is Editing.Sub -> SubscriptionForm(e.sub, { editing = null })
        is Editing.Repeat -> RepeatForm(e.expense, { editing = null })
        is Editing.Bill -> BillForm(e.task, { editing = null })
        is Editing.Income -> IncomeForm(e.income, { editing = null })
        is Editing.Received -> ReceivedForm(e.item, { editing = null })
        is Editing.Expense -> ExpenseForm(e.expense, { editing = null })
        is Editing.Budget -> BudgetForm(e.budget, { editing = null })
        null -> {}
    }
}

/**
 * Section tabs (SubNav with `show`): as many tabs as fit on one line (at most 5 from 600dp, 7 from 1200dp), the rest behind a final
 * "More" tab, or with [all] an "All" tab. The open section always has a visible tab. Progress uses it too. Back returns to the section the page opened on.
 */
@Composable
internal fun MoneySubNav(items: List<Pair<String, String>>, value: String, onChange: (String) -> Unit, tabletCap: Int = 5, wideCap: Int = 7, icons: Map<String, ImageVector> = emptyMap(), all: String? = null) =
    com.lifora.app.ui.components.OverflowTabs(items, value, onChange, tabletCap = tabletCap, wideCap = wideCap, icons = icons, all = all)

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

/** One 48dp row: period, previous / next arrows round the range, "Export" when there is something to ([onExport]); Custom shows From and To dates (PeriodPicker). */
@Composable
internal fun PeriodPicker(period: String, setPeriod: (String) -> Unit, range: Range, setRange: (Range) -> Unit, onExport: (() -> Unit)? = null) {
    var choosing by remember { mutableStateOf(false) }
    val name = PERIODS.first { it.first == period }.second
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        PeriodBar(
            if (period == "custom") null else shortLabel(range.from, range.to, period), { setRange(Finance.shiftRange(period, range, -1)) }, { setRange(Finance.shiftRange(period, range, 1)) },
            choice = PeriodChoice(name) { choosing = true },
        ) { if (onExport != null) GhostButton("Export", onExport) }
        if (period == "custom") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
            DateField(range.from, { v -> if (v != null) setRange(range.copy(from = v)) }, Modifier.weight(1f), label = "From", max = range.to)
            DateField(range.to, { v -> if (v != null) setRange(range.copy(to = v)) }, Modifier.weight(1f), label = "To", min = range.from)
        }
    }
    if (choosing) OptionSheet("Period", PERIODS, period, { choosing = false }) { setPeriod(it); choosing = false }
}
