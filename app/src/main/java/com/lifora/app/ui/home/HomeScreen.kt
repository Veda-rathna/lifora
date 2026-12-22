package com.lifora.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.Balance
import com.lifora.app.domain.Brief
import com.lifora.app.domain.Buffer
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Goals
import com.lifora.app.domain.Inbox
import com.lifora.app.domain.Item
import com.lifora.app.model.Priority
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.ui.Tips
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.RingProgress
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.sheets.QuickAddPanel
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.glass
import com.lifora.app.ui.theme.Space

/** Width in dp from which Home shows the right panel (Today / Focus) beside its content, like the web's wide layout. */
const val HOME_TWO_COLUMNS_DP = 840

/** Below this width (web max-width 899px) only the first two further sections show until "Show more". */
private const val NARROW_DP = 900
private const val PHONE_DP = 600

/**
 * The Home tab (Home.tsx): greeting, quick add, the Today shelf, this week's workload, nudges, the month at a glance
 * and the further sections. From 840dp wide the brief and the focus timer sit in a right panel.
 */
@Composable
fun HomeScreen(focus: String?) {
    val app = LocalApp.current
    if (focus == "today") LaunchedEffect(Unit) { app.modal = ShellModal.Today }
    val wide = LocalConfiguration.current.screenWidthDp >= HOME_TWO_COLUMNS_DP
    GlassPage(header = { PageHeader("Home", "Add", { app.add = AddKind.MENU }) }) { pad ->
        if (wide) Row(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.weight(1.55f).fillMaxSize(), contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp), verticalArrangement = Arrangement.spacedBy(Space.sm)) { homeContent() }
            SidePanel(Modifier.padding(top = pad.calculateTopPadding()).weight(1f).widthIn(min = 320.dp, max = 420.dp))
        } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp), verticalArrangement = Arrangement.spacedBy(Space.sm)) { homeContent() }
    }
}

@Composable
private fun ShelfHeader(title: String, count: Int? = null, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = Space.md), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp), modifier = Modifier.semantics { heading() })
            if (count != null) Text("$count", style = MaterialTheme.typography.bodyMedium, color = Lc.faint, modifier = Modifier.padding(bottom = 1.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

@Composable
private fun ShelfLink(text: String, muted: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = if (muted) Lc.faint else Lc.muted, maxLines = 1)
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
    val cur = state.settings.currency
    val width = LocalConfiguration.current.screenWidthDp
    val phone = width < PHONE_DP
    val narrow = width < NARROW_DP

    val items = remember(state, ref) { Engine.allItems(state, ref) }
    val attention = Engine.needsAttention(items, ref)
    val overdue = items.count { it.status == "overdue" }
    val week = items.count { it.date != null && it.date >= ref && it.date <= Dates.addDays(ref, 7) }
    val renewals = Engine.upcomingObligations(state, 30, ref).sumOf { it.amount }
    val monthly = state.subscriptions.filter { it.status == "active" || it.status == "trial" }.sumOf { Engine.monthlyEquivalent(it) }
    val activeGoals = state.goals.filter { it.done != true }.map { it to Goals.goalProgress(state, it, ref) }
    val month = Finance.periodRange("month", ref)
    val inc = Finance.incomeIn(state, month).sumOf { it.amount }
    val out = Finance.spentIn(state, month).sumOf { it.amount }
    val overall = state.budgets.find { it.categoryId.isNullOrEmpty() && it.period == "month" }
    val ob = overall?.let { Finance.budgetInfo(state, it, ref) }
    val hello = greeting(hourNow())
    val first = app.user.name?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { it.isNotEmpty() }

    val todayList = attention.filter { it.status == "overdue" || it.status == "due" || it.date == ref }
    val later = attention.filter { it !in todayList && it.kind != "budget" }
    val watch = state.budgets.map { it to Finance.budgetInfo(state, it, ref) }.filter { it.second.state != "ok" || Finance.paceOver(it.second, ref) }.sortedByDescending { it.second.pct }.take(3)
    val plans = state.plans.map { p ->
        val mine = state.tasks.filter { it.planId == p.id && it.status != TaskStatus.ARCHIVED }
        val done = mine.count { it.status == TaskStatus.DONE || it.history.any { h -> h.skipped != true } }
        Triple(p, done, mine.size)
    }
    val bills = remember(state, ref) { Engine.upcomingObligations(state, 30, ref) }
    val nudge = remember(state, ref) { Balance.nudgeArea(state, ref) }
    var nudgeGone by remember(ref) { mutableStateOf(app.prefs.get("bal-nudge-$ref") != null) }
    var more by remember { mutableStateOf(app.prefs.get("home-more") == "1") }
    val inbox = Inbox.inboxCount(state.tasks)
    val showWeek = remember(state, ref) { com.lifora.app.domain.Workload.workload(state, ref, 7, minuteNow()).plannedMin > 0 }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        // greeting
        Column(Modifier.fillMaxWidth().padding(top = Space.xs)) {
            Text("$hello${if (first != null) ", $first" else ""}", style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp), modifier = Modifier.semantics { heading() })
            Text(
                if (overdue > 0) "$overdue thing${if (overdue > 1) "s" else ""} overdue, $week due this week." else if (week > 0) "$week thing${if (week > 1) "s" else ""} due this week. You're on track." else "Nothing urgent. Enjoy your day.",
                style = MaterialTheme.typography.bodyMedium, color = Lc.muted, modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                "Today's summary", style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 10.dp).heightIn(min = 40.dp).glass(Lc).clickable(role = Role.Button) { app.modal = ShellModal.Today }.padding(horizontal = 16.dp).wrapContentHeight(Alignment.CenterVertically),
            )
        }

        NowBar(Modifier.padding(top = Space.xs))

        // quick add
        QuickAddPanel(Modifier.padding(top = Space.xs), compact = true)

        // Today shelf
        ShelfHeader("Today", todayList.size) {
            if (inbox > 0) ShelfLink("$inbox to sort", muted = true) { app.go(Tab.TASKS, "inbox") }
            ShelfLink("All tasks") { app.go(Tab.TASKS) }
        }
        if (todayList.isEmpty()) {
            val tip = Tips.TIPS["home-today"]!!
            EmptyState(tip.title, tip.text, tip.example, tip.actionLabel, { app.add = AddKind.TASK })
        } else {
            val rows = if (phone) todayList.take(4) else todayList
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 560.dp) {
                    Column(Modifier.fillMaxWidth()) {
                        for (pair in rows.chunked(2)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                            for (i in pair) ItemRow(i, Modifier.weight(1f))
                            if (pair.size == 1) Box(Modifier.weight(1f))
                        }
                    }
                } else Column(Modifier.fillMaxWidth()) { for (i in rows) ItemRow(i) }
            }
        }

        // this week
        if (showWeek) LCard(Modifier.padding(top = Space.sm), padding = PaddingValues(horizontal = Space.lg, vertical = Space.md)) {
            Text("This week", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = Space.xs).semantics { heading() })
            WorkloadMeter(asRow = true)
        }

        // life-area nudge
        if (nudge != null && !nudgeGone) AreaNudge(
            Brief.nudgeText(nudge),
            onAdd = {
                app.addPrefill = Task(id = "", title = "", priority = Priority.MEDIUM, status = TaskStatus.ACTIVE, dueDate = ref, reminders = state.settings.taskReminders, createdAt = ref, areaId = nudge.areaId)
                app.add = AddKind.TASK
            },
            onDismiss = { app.prefs.set("bal-nudge-$ref", "1"); nudgeGone = true },
        )

        // this month at a glance
        StatStrip(
            phone, inc, out, renewals, monthly, cur,
            ring = if (ob != null && overall != null) Triple(ob.pct, if (ob.left >= 0) "${fmtMoney(Math.floor(ob.perDay + 0.5), cur)}/day left" else "Over budget", overall.id) else null,
        )

        // further sections
        val sections = buildList<Pair<String, @Composable () -> Unit>> {
            if (activeGoals.isNotEmpty()) add("goals" to {
                ShelfHeader("Goals") { ShelfLink("See all") { app.go(Tab.TRACK, "goals") } }
                for ((g, p) in activeGoals.take(3)) Column(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { app.go(Tab.TRACK, g.id) }.heightIn(min = 48.dp).padding(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(parseHexColor(g.color)))
                            Text(g.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("${Math.round(p.overall * 100)}%", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    }
                    ProgressBar(p.overall.toFloat(), height = 6.dp, description = "${Math.round(p.overall * 100)}% of ${g.name}")
                }
            })
            if (watch.isNotEmpty()) add("watch" to {
                ShelfHeader("Budgets to watch")
                for ((b, info) in watch) Column(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { app.go(Tab.MONEY, "budgets") }.heightIn(min = 48.dp).padding(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.CenterVertically) {
                        Text(b.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (info.left >= 0) "${fmtMoney(info.left, cur)} left" else "${fmtMoney(-info.left, cur)} over", style = MaterialTheme.typography.bodySmall, color = if (info.left < 0) Lc.bad else Lc.muted)
                    }
                    ProgressBar(info.pct.toFloat(), color = if (info.state == "over") Lc.bad else Lc.accent, height = 6.dp, description = "${Math.round(info.pct * 100)}% of ${b.name} used")
                }
            })
            if (later.isNotEmpty()) add("later" to {
                ShelfHeader("Due this week", later.size) { if (!phone && later.size > 6) ShelfLink("See all") { app.go(Tab.TASKS) } }
                if (phone) for (i in later) ItemCard(i)
                else {
                    val shown = later.take(6)
                    shown.forEachIndexed { k, i ->
                        if (k == 0 || shown[k - 1].date != i.date) Text(if (i.date != null) "${dayName(i.date)} ${dayNum(i.date)}" else "No date", style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.padding(top = 10.dp, start = 2.dp, bottom = 2.dp))
                        ItemCard(i)
                    }
                }
            })
            if (plans.isNotEmpty()) add("plans" to {
                ShelfHeader("Active plans", plans.size) { ShelfLink("Manage") { app.go(Tab.TASKS, "plans") } }
                LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    items(plans, key = { it.first.id }) { (p, done, total) ->
                        Tile(onClick = { app.go(Tab.TASKS, "plans") }, title = p.name, sub = if (p.paused) "Paused" else "$done of $total done", dim = p.paused, phone = phone) {
                            RingProgress(if (total > 0) done.toFloat() / total else 0f, "${if (total > 0) Math.round(done.toDouble() / total * 100) else 0}%", size = 64.dp, stroke = 5.dp)
                        }
                    }
                }
            })
            if (bills.isNotEmpty()) add("bills" to {
                ShelfHeader("Bills coming up", bills.size) { ShelfLink("All bills") { app.go(Tab.MONEY, "bills") } }
                if (phone) for (b in bills) Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { app.go(Tab.MONEY, "bills") }.heightIn(min = 56.dp).padding(vertical = Space.sm),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    DateBlock(b.date)
                    Column(Modifier.weight(1f)) {
                        Text(b.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${fmtMoney(b.amount, cur)} · ${Dates.relative(b.date, ref)}", style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    items(bills.size) { k ->
                        val b = bills[k]
                        Tile(onClick = { app.go(Tab.MONEY, "bills") }, title = b.label, sub = "${fmtMoney(b.amount, cur)} · ${Dates.relative(b.date, ref)}", phone = false) { DateBlock(b.date, big = true) }
                    }
                }
            })
            if (state.plans.isNotEmpty() || state.tasks.any { !it.dueTime.isNullOrEmpty() && it.status == TaskStatus.ACTIVE }) add("health" to { Box(Modifier.padding(top = Space.md)) { HealthCard() } })
        }
        val collapsed = narrow && sections.size > 2 && !more
        for ((k, s) in (if (collapsed) sections.take(2) else sections)) androidx.compose.runtime.key(k) { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) { s() } }
        if (narrow && sections.size > 2) SecondaryButton(if (more) "Show less" else "Show more", {
            more = !more; app.prefs.set("home-more", if (more) "1" else "0")
        }, Modifier.fillMaxWidth().padding(top = Space.sm))
    }
}

@Composable
private fun DateBlock(date: String, big: Boolean = false) {
    Column(Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${dayNum(date)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(dayName(date), style = MaterialTheme.typography.labelSmall, color = Lc.muted, maxLines = 1)
    }
}

/** A card on a sideways shelf: art, title, one line (plans, bills). */
@Composable
private fun Tile(onClick: () -> Unit, title: String, sub: String, phone: Boolean, dim: Boolean = false, art: @Composable () -> Unit) {
    Column(Modifier.width(if (phone) 140.dp else 168.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 96.dp).clip(RoundedCornerShape(10.dp)).background(Lc.panel2), contentAlignment = Alignment.Center) { art() }
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (dim) Lc.muted else Lc.ink)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A row of the "Due this week" list (Home.tsx ItemCard, list mode): date or icon, title, facts. */
@Composable
private fun ItemCard(item: Item) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val t = if (item.kind == "task") state.tasks.find { it.id == item.id } else null
    val inBuffer = t != null && Buffer.bufferState(t, ref) == "buffer"
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { openItem(app, item) }.heightIn(min = 56.dp).padding(vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) {
            if (item.date != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${dayNum(item.date)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = if (item.status == "overdue") Lc.bad else Lc.ink)
                Text(dayName(item.date), style = MaterialTheme.typography.labelSmall, color = Lc.muted, maxLines = 1)
            } else Icon(kindIcon(item.kind), null, Modifier.size(20.dp), tint = Lc.muted)
        }
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    if (inBuffer) withStyleWarn { append("Buffer used · ") }
                    append(item.detail)
                    if (item.amount != null) append(" · ${fmtMoney(item.amount, state.settings.currency)}")
                    if (item.date != null) append(" · ${Dates.relative(item.date, ref)}")
                },
                style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private inline fun androidx.compose.ui.text.AnnotatedString.Builder.withStyleWarn(block: androidx.compose.ui.text.AnnotatedString.Builder.() -> Unit) {
    pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFE8B350))); block(); pop()
}

/** "This month at a glance": income, spent, left (or over), renewals, subscriptions, and the monthly budget ring. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatStrip(phone: Boolean, inc: Double, out: Double, renewals: Double, monthly: Double, cur: String, ring: Triple<Double, String, String>?) {
    val app = LocalApp.current
    val Lc0 = Lc.line2
    val cells = buildList<Pair<String, String>> {
        add("Income this month" to fmtMoney(inc, cur))
        add("Spent this month" to fmtMoney(out, cur))
        add((if (inc - out >= 0) "Left" else "Over") to fmtMoney(Math.abs(inc - out), cur))
        if (!phone) { add("Renewals, 30 days" to fmtMoney(renewals, cur)); add("Subscriptions / month" to fmtMoney(Math.round(monthly).toDouble(), cur)) }
    }
    val ringCell: @Composable () -> Unit = {
        if (ring != null) Row(
            Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { app.go(Tab.MONEY, ring.third) }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            RingProgress(ring.first.toFloat(), "", size = 40.dp, stroke = 4.dp, color = if (ring.first > 1) Lc.bad else Lc.accent, description = "${Math.round(ring.first * 100)}% of monthly budget")
            Column {
                Text("${Math.round(ring.first * 100)}% of budget", style = MaterialTheme.typography.labelSmall, color = Lc.muted, maxLines = 1)
                Text(ring.second, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = Space.md).semantics { heading() }) {
        Text("This month at a glance", style = MaterialTheme.typography.labelLarge, color = Lc.muted, modifier = Modifier.padding(bottom = Space.xs))
        if (phone) {
            Column(Modifier.fillMaxWidth().drawBehind { drawRect(Lc0, Offset.Zero, Size(size.width, 1.dp.toPx())); drawRect(Lc0, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }.padding(vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    for ((l, v) in cells) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(l, style = MaterialTheme.typography.labelSmall, color = Lc.muted, maxLines = 1, softWrap = false)
                        Text(v, style = MaterialTheme.typography.titleSmall.copy(fontSize = 18.sp), maxLines = 1, softWrap = false)
                    }
                    ringCell()
                }
                if (renewals + monthly > 0) Text(
                    "Renewals and subscriptions: details", style = MaterialTheme.typography.bodySmall, color = Lc.muted,
                    modifier = Modifier.padding(top = Space.sm).heightIn(min = 40.dp).clickable(role = Role.Button) { app.go(Tab.MONEY, "bills") }.wrapContentHeight(Alignment.CenterVertically),
                )
            }
        } else LCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 20.dp, vertical = Space.lg)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp), maxItemsInEachRow = 3) {
                for ((l, v) in cells) Column(Modifier.weight(1f).widthIn(min = 120.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(l, style = MaterialTheme.typography.labelSmall, color = Lc.muted)
                    Text(v, style = MaterialTheme.typography.titleSmall.copy(fontSize = 18.sp), maxLines = 1)
                }
                if (ring != null) Box(Modifier.weight(1f).widthIn(min = 120.dp)) { ringCell() }
            }
        }
    }
}
