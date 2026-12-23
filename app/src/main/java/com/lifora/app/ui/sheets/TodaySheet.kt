package com.lifora.app.ui.sheets

import com.lifora.app.domain.money
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Brief
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Habits
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.domain.TaskFlow
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.RingProgress
import com.lifora.app.ui.components.StatItem
import com.lifora.app.ui.components.StatPanel
import com.lifora.app.ui.home.RowLead
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.home.greeting
import com.lifora.app.ui.home.hourNow
import com.lifora.app.ui.home.rowCheck
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.checkHabit
import com.lifora.app.ui.shell.finishTask
import com.lifora.app.ui.shell.habitKey
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

const val TODAY_SEEN_KEY = "remember.todaySeen"

/** The full morning summary (Today.tsx): the day, money this month, budgets, renewals and the nearest goal. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodaySheet(onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val b = remember(state, ref) { Brief.dailyBrief(state, ref) }
    LaunchedEffect(ref) { app.prefs.set(TODAY_SEEN_KEY, ref) }
    val cur = state.settings.money
    val m = b.money
    val tasksById = state.tasks.associateBy { it.id }
    fun tomorrow(id: String) {
        val cur0 = tasksById[id] ?: return
        val n = TaskFlow.moveTask(cur0, Dates.addDays(ref, 1), "tomorrow")
        app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) n else it }) }
        app.toast("Moved to tomorrow") { app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) cur0 else it }) } }
        app.offerAfterPush(n)
    }
    fun canMove(id: String) = tasksById[id]?.let { it.recurrence == null } == true
    val timed = b.timed.filter { it.done != true }
    val due = b.dueToday.filter { it.done != true }
    val habits = state.habits.filter { h -> b.habitsLeft.any { it.id == h.id } }
    val bills = b.bills.filter { it.date <= Dates.addDays(ref, 7) }
    // a bill that is also a task due now stands once, in "Due and overdue", with its amount
    val listed = (timed + due + b.overdue).map { it.id }.toSet()
    val otherBills = bills.filter { it.id !in listed }
    val showMoney = state.settings.briefMoney != false && (m.hasIncome || m.spent > 0 || m.billsLeft > 0)
    val nothing = timed.isEmpty() && due.isEmpty() && b.overdue.isEmpty() && bills.isEmpty() && habits.isEmpty() && !showMoney && b.budgets.isEmpty() && b.renewals.isEmpty() && b.goal == null
    val go2 = { tab: Tab, focus: String? -> onClose(); app.go(tab, focus) }

    @Composable
    fun row(id: String, title: String, meta: String, metaColor: Color = Color.Unspecified) = ListRow(
        title, leaving = id in app.finishing, meta = meta.ifEmpty { null }, metaColor = metaColor, onClick = { go2(Tab.TASKS, id) },
        leading = { GlassCheck(id in app.finishing, Modifier.rowCheck().semantics { contentDescription = "Mark $title done" }, onChange = { app.finishTask(id) }) },
        amount = tasksById[id]?.amount?.takeIf { it != 0.0 }?.let { fmtMoney(it, cur) },
        trailing = {
            MoreMenu("More actions for $title", listOf(
                MoreItem("Tomorrow", Icons.Outlined.Event, { tomorrow(id) }, hidden = !canMove(id)),
                MoreItem("Edit", Icons.Outlined.Edit, { go2(Tab.TASKS, id) }),
            ))
        },
    )

    SheetFrame(greeting(hourNow()), onClose, subtitle = Dates.nice(ref, true), maxWidth = 720, messages = true) {
        if (nothing) EmptyState("Nothing planned", "A good day to get ahead.", icon = Icons.Outlined.WbSunny)
        if (timed.isNotEmpty()) Block("Scheduled") { for (t in timed) row(t.id, t.title, ScheduleRules.niceTime(t.time)) }
        if (due.isNotEmpty() || b.overdue.isNotEmpty()) Block("Due and overdue") {
            for (t in b.overdue) {
                val n = t.date?.let { Dates.diffDays(it, ref) } ?: 0
                row(t.id, t.title, if (n > 0) "Overdue $n day${if (n == 1) "" else "s"}" else "Overdue", Lc.bad)
            }
            for (t in due) row(t.id, t.title, "Due today")
        }
        if (otherBills.isNotEmpty()) Block("Bills in the next 7 days", trail = fmtMoney(otherBills.sumOf { it.amount }, cur)) {
            for (x in otherBills) ListRow(
                x.label, meta = (if (x.date == ref) "Due today" else if (x.date < ref) "Overdue" else "Due ${Dates.nice(x.date)}") + if (x.autopay) " \u00B7 Autopay" else "",
                metaColor = if (x.date < ref) Lc.bad else Lc.muted, amount = fmtMoney(x.amount, cur), onClick = { go2(Tab.MONEY, "bills") },
                leading = { Box(Modifier.width(RowLead), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Receipt, null, Modifier.size(20.dp), tint = Lc.muted) } },
            )
        }
        if (habits.isNotEmpty()) Block("Habits") {
            for (h in habits) {
                val going = habitKey(h.id) in app.finishing
                ListRow(h.name, meta = if (h.target > 1) "${Habits.countOn(h, ref)} of ${h.target}" else null, leaving = going, leading = {
                    GlassCheck(going, Modifier.rowCheck().semantics { contentDescription = "Check in ${h.name}" }, onChange = { app.checkHabit(h.id, leaves = true) })
                })
            }
        }
        if (showMoney) Block("Money this month") {
            StatPanel(listOfNotNull(
                if (m.hasIncome) StatItem("Left", fmtMoney(m.left, cur), m.perDay?.let { "${fmtMoney(Math.floor(it + 0.5), cur)} a day" }, if (m.left < 0) Lc.bad else Color.Unspecified) else null,
                if (m.hasIncome) StatItem("Income", fmtMoney(m.income, cur)) else null,
                StatItem("Spent", fmtMoney(m.spent, cur), if (m.hasIncome) null else m.perDay?.let { "${fmtMoney(Math.floor(it + 0.5), cur)} a day left" }),
                StatItem("Bills to pay", fmtMoney(m.billsLeft, cur)),
            ))
        }
        if (b.budgets.isNotEmpty()) Block("Budgets near the limit") {
            for (x in b.budgets) ListRow(
                x.name, meta = (if (x.left >= 0) "${fmtMoney(x.left, cur)} left" else "${fmtMoney(-x.left, cur)} over") + if (x.state == "pace") " \u00B7 on pace to run over" else "",
                metaColor = if (x.state == "over") Lc.bad else Lc.muted,
                below = { ProgressBar(x.pct / 100f, color = if (x.state == "over") Lc.bad else Lc.accent, height = 6.dp, description = "${x.pct}% used") },
            )
        }
        if (b.renewals.isNotEmpty()) Block("Renewals soon") {
            for (r in b.renewals) ListRow(r.title, meta = if (r.days < 0) "Expired ${Dates.nice(r.expires)}" else if (r.days == 0) "Expires today" else "Expires ${Dates.nice(r.expires)}", metaColor = if (r.days < 0) Lc.bad else Lc.muted)
        }
        b.goal?.let { g ->
            Block("Goal") {
                ListRow(g.name, meta = "${Math.round(g.overall * 100)}% there", onClick = { go2(Tab.TRACK, g.id) }, leading = { RingProgress(g.overall.toFloat(), "", size = 40.dp, stroke = 4.dp, description = "${Math.round(g.overall * 100)}% there") })
            }
        }
    }
}

@Composable
private fun Block(title: String, trail: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = Lc.muted, modifier = Modifier.weight(1f))
            if (trail != null) Text(trail, style = MaterialTheme.typography.labelLarge)
        }
        content()
    }
}
