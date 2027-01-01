package com.lifora.app.ui.home

import com.lifora.app.domain.Use
import com.lifora.app.domain.Uses
import com.lifora.app.domain.Workload
import com.lifora.app.ui.components.tight
import com.lifora.app.ui.components.WallTile
import com.lifora.app.ui.components.MoveWall
import com.lifora.app.platform.IS_COMPUTER
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveable
import com.lifora.app.domain.Brief
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Goals
import com.lifora.app.domain.Guide
import com.lifora.app.domain.Inbox
import com.lifora.app.domain.MoneyStyle
import com.lifora.app.domain.money
import com.lifora.app.platform.ScrollBar
import com.lifora.app.platform.screen
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.GroupTitle
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.StatItem
import com.lifora.app.ui.components.StatPanel
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.sheets.QuickAddPanel
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.OnFocus
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.pressRow
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.together.SocialHome
import com.lifora.app.ui.together.homeItems
import com.lifora.app.ui.together.socialLink

/** Width in dp from which Home shows the right panel (Today / Focus) beside its content, like the web's wide layout. */
const val HOME_TWO_COLUMNS_DP = 840

private const val PHONE_DP = 600

/**
 * The Home tab (Home.tsx): greeting, quick add, the Today shelf, a word when the week is too full, the month at a glance,
 * the budgets to watch and the goals. From 840dp wide the brief and the focus timer sit in a right panel.
 */
@Composable
fun HomeScreen(focus: String?) {
    val app = LocalApp.current
    OnFocus(focus) { if (it == "today") app.modal = ShellModal.Today }
    val wide = screen().screenWidthDp >= HOME_TWO_COLUMNS_DP
    GlassPage(header = { if (IS_COMPUTER) PageHeader("Home") else PageHeader("Home", "Add", { app.add = AddKind.MENU }) }) { pad ->
        val rows = rememberLazyListState()
        if (!wide) ScrollBar(rows)
        if (wide) Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(if (IS_COMPUTER) 1f else 1.55f)) { ScrollBar(rows); LazyColumn(Modifier.fillMaxSize(), rows, contentPadding = PaddingValues(start = Space.pageX, end = if (IS_COMPUTER) 20.dp else Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp), verticalArrangement = Arrangement.spacedBy(Space.sm)) { homeContent() } }
            SidePanel(Modifier.padding(top = pad.calculateTopPadding()).then(if (IS_COMPUTER) Modifier.width((if (screen().screenWidthDp >= 1200) 384.dp else 320.dp) + Space.pageX) else Modifier.weight(1f).widthIn(min = 320.dp, max = 420.dp)))
        } else LazyColumn(Modifier.fillMaxSize(), rows, contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp), verticalArrangement = Arrangement.spacedBy(Space.sm)) { homeContent() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.homeContent() {
    item(key = "home-body") { HomeBody() }
}

/** Everything under the header. One item so section state (more/less) recomposes simply. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeBody() {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val cur = state.settings.money
    val width = screen().screenWidthDp
    val phone = width < PHONE_DP

    val items = remember(state, ref) { Engine.allItems(state, ref) }
    val attention = Engine.needsAttention(items, ref)
    val overdue = items.count { it.status == "overdue" }
    val week = items.count { it.date != null && it.date >= ref && it.date <= Dates.addDays(ref, 7) }
    val activeGoals = state.goals.filter { it.done != true }.map { it to Goals.goalProgress(state, it, ref) }
    val month = Finance.periodRange("month", ref)
    val inc = Finance.incomeIn(state, month).sumOf { it.amount }
    val out = Finance.spentIn(state, month).sumOf { it.amount }
    val overall = state.budgets.find { it.categoryId.isNullOrEmpty() && it.period == "month" }
    val ob = overall?.let { Finance.budgetInfo(state, it, ref) }
    val hello = greeting(hourNow())
    val first = app.myName.split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotEmpty() }

    val byId = state.tasks.associateBy { it.id }
    // late first, then by the clock, then what can be done at any time
    val todayList = attention.filter { it.status == "overdue" || it.status == "due" || it.date == ref }
        .sortedWith(compareBy({ it.status != "overdue" }, { (if (it.status == "overdue") it.date else byId[it.id]?.dueTime?.ifEmpty { null }) ?: "~" }))
    val habitsLeft = remember(state, ref) { Brief.dailyBrief(state, ref).habitsLeft }.mapNotNull { left -> state.habits.find { it.id == left.id } }
    val watch = state.budgets.map { it to Finance.budgetInfo(state, it, ref) }.filter { it.second.state != "ok" || Finance.paceOver(it.second, ref) }.sortedByDescending { it.second.pct }.take(3)
    // a few minutes too many are not worth a row
    val tooFull = remember(state, ref) { Workload.workload(state, ref, 7, minuteNow()) }.let { it.plannedMin > 0 && it.overBy >= 15 }
    val social = socialLink()
    val fromSocial = remember(social, ref) { social?.let { homeItems(it, ref) }.orEmpty() }
    val inbox = Inbox.inboxCount(state.tasks)
    val money = Uses.used(state.settings, Use.MONEY)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        // greeting
        val facts = listOfNotNull("$overdue overdue".takeIf { overdue > 0 }, "$week this week".takeIf { week > 0 }, "$inbox to sort".takeIf { inbox > 0 })
        Column(Modifier.fillMaxWidth().padding(top = Space.xs)) {
            Text("$hello${if (first != null) ", $first" else ""}", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            val tight = tight()
            val line: @Composable (Modifier) -> Unit = { m ->
                Box(
                    m.then(if (inbox > 0) Modifier.pressRow(Modifier.clickable(role = Role.Button, onClickLabel = "Sort them") { app.go(Tab.TASKS, "inbox") }) else Modifier).heightIn(min = Space.tap),
                    contentAlignment = Alignment.CenterStart,
                ) { Text(if (facts.isEmpty()) "Nothing urgent. Enjoy your day." else facts.joinToString(", ") { it.replace(' ', '\u00A0') }, style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
            }
            if (tight) line(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (!tight) line(Modifier.weight(1f))
                GhostButton("Summary", { app.modal = ShellModal.Today })
            }
        }

        // quick add
        QuickAddPanel(Modifier.padding(top = Space.xs), compact = true)

        // Today shelf
        val today: @Composable () -> Unit = { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            SectionHeader("Today", count = todayList.size.takeIf { it > 0 }) {
                GhostButton("All tasks", { app.go(Tab.TASKS) })
            }
            if (todayList.isEmpty()) TipEmpty("home-today", { app.add = AddKind.TASK })
            else TodayRows(todayList, phone, "today", { it.key }) { i, m, gap -> ItemRow(i, m, gap) }
            if (habitsLeft.isNotEmpty()) {
                GroupTitle("Habits")
                TodayRows(habitsLeft, phone, "habits", { it.id }) { h, m, gap -> HabitRow(h, m, gap) }
            }
        } }

        val blocks = buildList<WallTile> {
            add("today" to today)
            if (social != null && fromSocial.isNotEmpty()) add("social-link" to { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) { SocialHome(social, fromSocial, ref) } })
            if (tooFull) add("week" to { WorkloadMeter(Modifier.padding(top = Space.lg)) })

            // this month at a glance
            if (money) add("month" to { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) { StatStrip(inc, out, cur, if (ob != null && overall != null) Triple(ob.pct, if (ob.left >= 0) "${fmtMoney(Math.floor(ob.perDay + 0.5), cur)}/day left" else "Over budget", overall.id) else null) } })
        }

        // further sections
        val sections = buildList<WallTile> {
            if (money && watch.isNotEmpty()) add("watch" to {
                SectionHeader("Budgets to watch")
                for ((b, info) in watch) ListRow(
                    b.name, onClick = { app.go(Tab.MONEY, "budgets") },
                    amount = if (info.left >= 0) "${fmtMoney(info.left, cur)} left" else "${fmtMoney(-info.left, cur)} over", amountColor = if (info.left < 0) Lc.bad else Color.Unspecified,
                ) { ProgressBar(info.pct.toFloat(), color = if (info.state == "over") Lc.bad else Lc.accent, height = 6.dp, description = "${Math.round(info.pct * 100)}% of ${b.name} used") }
            })
            if (activeGoals.isNotEmpty()) add("goals" to {
                SectionHeader("Goals") { GhostButton("See all", { app.go(Tab.TRACK, "goals") }) }
                for ((g, p) in activeGoals.take(3)) ListRow(
                    g.name, onClick = { app.go(Tab.TRACK, g.id) }, leading = { Box(Modifier.size(8.dp).clip(CircleShape).background(parseHexColor(g.color))) },
                    amount = "${Math.round(p.overall * 100)}%",
                ) { ProgressBar(p.overall.toFloat(), height = 6.dp, description = "${Math.round(p.overall * 100)}% of ${g.name}") }
            })
        }
        val further = sections.map { (k, show) -> k to @Composable { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) { show() } } }
        if (IS_COMPUTER) {
            MoveWall("home", Guide.homeOrder(state, blocks), 1, gap = Space.sm, bare = true)
            if (further.isNotEmpty()) BoxWithConstraints(Modifier.fillMaxWidth()) { MoveWall("home-further", Guide.homeOrder(state, further), if (maxWidth >= 1080.dp) 3 else if (maxWidth >= 640.dp) 2 else 1, bare = true) }
        } else MoveWall("home", Guide.homeOrder(state, blocks + further), 1, gap = Space.sm, bare = true)
    }
}

/** How many rows of today a phone shows before the rest folds. One or two rows more are not worth a button. */
private const val TODAY_ROWS = 6

/** The rows of today, side by side where there is room. On a [phone] a long list ends with how many more there are, and opens in place. */
@Composable
private fun <T> TodayRows(all: List<T>, phone: Boolean, name: String, id: (T) -> String, row: @Composable (T, Modifier, Dp) -> Unit) {
    var open by rememberSaveable(key = "home-$name") { mutableStateOf(false) }
    val fold = phone && all.size > TODAY_ROWS + 1
    val rows = if (fold && !open) all.take(TODAY_ROWS) else all
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = if (IS_COMPUTER && maxWidth >= 1080.dp) 3 else 2
        if (maxWidth >= 560.dp) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                for (pair in rows.chunked(across)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    for (i in pair) androidx.compose.runtime.key(id(i)) { row(i, Modifier.weight(1f), 0.dp) }
                    repeat(across - pair.size) { Box(Modifier.weight(1f)) }
                }
            }
        } else Column(Modifier.fillMaxWidth()) { // each row carries its own gap, so the gap goes with it when the row leaves
            for ((n, i) in rows.withIndex()) androidx.compose.runtime.key(id(i)) { row(i, Modifier, if (n < rows.lastIndex) Space.sm else 0.dp) }
        }
    }
    if (fold) SecondaryButton(if (open) "Show less" else "${all.size - TODAY_ROWS} more ${if (name == "habits") "habits" else "today"}", { open = !open }, Modifier.fillMaxWidth())
}

/** "This month": income, spent, left (or over) and the monthly budget. Tap opens Money. Hidden while there is nothing to show. */
@Composable
private fun StatStrip(inc: Double, out: Double, cur: MoneyStyle, budget: Triple<Double, String, String>?) {
    val app = LocalApp.current
    if (inc == 0.0 && out == 0.0) return
    SectionHeader("This month")
    StatPanel(listOfNotNull(
        StatItem("Income", fmtMoney(inc, cur)),
        StatItem("Spent", fmtMoney(out, cur)),
        StatItem(if (inc - out >= 0) "Left" else "Overspent", fmtMoney(Math.abs(inc - out), cur), color = if (inc - out < 0) Lc.bad else Color.Unspecified),
        budget?.let { StatItem("Budget used", "${Math.round(it.first * 100)}%", it.second, if (it.first > 1) Lc.bad else Color.Unspecified) },
    ), Modifier.clip(Corners.Box).clickable(role = Role.Button, onClickLabel = "Open Money") { app.go(Tab.MONEY, budget?.third) })
}
