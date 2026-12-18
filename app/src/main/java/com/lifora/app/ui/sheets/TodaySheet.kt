package com.lifora.app.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Brief
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Habits
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.domain.TaskFlow
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.RingProgress
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.home.greeting
import com.lifora.app.ui.home.hourNow
import com.lifora.app.ui.shell.LocalApp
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
    val cur = state.settings.currency
    val m = b.money
    val tasksById = state.tasks.associateBy { it.id }
    val toast: (String, (() -> Unit)?) -> Unit = { msg, undo -> app.toast(msg, undo) }
    fun finish(id: String) {
        val before = state.tasks
        app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) Engine.completeTask(it, ref) else it }) }
        app.toast("Marked done")
        Blocking.notifyDone(before, id, toast)
    }
    fun tomorrow(id: String) {
        val cur0 = tasksById[id] ?: return
        val n = TaskFlow.moveTask(cur0, Dates.addDays(ref, 1), "tomorrow")
        app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) n else it }) }
        app.toast("Moved to tomorrow")
        app.offerAfterPush(n)
    }
    fun canMove(id: String) = tasksById[id]?.let { it.recurrence == null } == true
    val timed = b.timed.filter { it.done != true }
    val due = b.dueToday.filter { it.done != true }
    val habits = state.habits.filter { h -> b.habitsLeft.any { it.id == h.id } }
    val bills = b.bills.filter { it.date <= Dates.addDays(ref, 7) }
    val billTotal = bills.sumOf { it.amount }
    val showMoney = state.settings.briefMoney != false && (m.hasIncome || m.spent > 0 || m.billsLeft > 0)
    val nothing = timed.isEmpty() && due.isEmpty() && b.overdue.isEmpty() && bills.isEmpty() && habits.isEmpty() && !showMoney && b.budgets.isEmpty() && b.renewals.isEmpty() && b.goal == null
    val go2 = { tab: Tab, focus: String? -> onClose(); app.go(tab, focus) }
    val narrow = LocalConfiguration.current.screenWidthDp < 340 || LocalDensity.current.fontScale > 1.15f

    @Composable
    fun row(id: String, title: String, sub: String, move: Boolean) {
        val text: @Composable (Modifier) -> Unit = { mod ->
            Column(mod, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        }
        val buttons: @Composable () -> Unit = {
            if (move) GhostButton("Tomorrow", { tomorrow(id) })
            SecondaryButton("Done", { finish(id) }, Modifier.semantics { contentDescription = "Mark $title done" })
        }
        if (narrow) Column(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            text(Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) { buttons() }
        } else Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            text(Modifier.weight(1f)); buttons()
        }
    }

    SheetFrame(greeting(hourNow()), onClose, subtitle = Dates.nice(ref, true), maxWidth = 720,
        footer = { PrimaryButton("Close", onClose, Modifier.weight(1f)) }) {
        if (nothing) Text("Nothing planned. A good day to get ahead.", color = Lc.muted)
        if (timed.isNotEmpty()) Block("Scheduled") { for (t in timed) row(t.id, t.title, ScheduleRules.niceTime(t.time), false) }
        if (due.isNotEmpty() || b.overdue.isNotEmpty()) Block("Due and overdue") {
            for (t in b.overdue) row(t.id, t.title, "Overdue since ${Dates.nice(t.date)}", canMove(t.id))
            for (t in due) row(t.id, t.title, "Due today", canMove(t.id))
        }
        if (bills.isNotEmpty()) Block("Bills in the next 7 days", trail = fmtMoney(billTotal, cur)) {
            for (x in bills) Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(x.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text((if (x.date == ref) "Today" else Dates.nice(x.date)) + if (x.autopay) " · Autopay" else "", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
                Text(fmtMoney(x.amount, cur), style = MaterialTheme.typography.bodyLarge)
            }
            GhostButton("Open bills", { go2(Tab.MONEY, "bills") })
        }
        if (habits.isNotEmpty()) Block("Habits") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                for (h in habits) Row(
                    Modifier.heightIn(min = 44.dp).clip(CircleShape).background(Lc.panel2).clickable(role = Role.Button) {
                        app.update { st -> st.copy(habits = st.habits.map { if (it.id == h.id) Habits.checkIn(it, ref) else it }) }
                    }.semantics { contentDescription = "Check in ${h.name}. Tap to check in" }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) { Icon(Icons.Outlined.LocalFireDepartment, null, tint = Lc.muted); Text(h.name, style = MaterialTheme.typography.labelLarge) }
            }
        }
        if (showMoney) Block("Money this month") {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(fmtMoney(if (m.hasIncome) m.left else m.spent, cur), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp))
                Text(if (m.hasIncome) " left" else " spent", style = MaterialTheme.typography.bodyMedium, color = Lc.muted, modifier = Modifier.padding(bottom = 6.dp))
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm), maxItemsInEachRow = 3) {
                if (m.hasIncome) Stat("Income", fmtMoney(m.income, cur), Modifier.weight(1f))
                Stat("Spent", fmtMoney(m.spent, cur), Modifier.weight(1f))
                Stat("Bills to pay", fmtMoney(m.billsLeft, cur), Modifier.weight(1f))
            }
            if (m.perDay != null) Text("${fmtMoney(Math.floor(m.perDay + 0.5), cur)} a day to stay on budget", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        if (b.budgets.isNotEmpty()) Block("Budgets near the limit") {
            for (x in b.budgets) Column(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(x.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text((if (x.left >= 0) "${fmtMoney(x.left, cur)} left" else "${fmtMoney(-x.left, cur)} over") + if (x.state == "pace") " · on pace to run over" else "", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                ProgressBar(x.pct / 100f, color = if (x.state == "over") Lc.bad else Lc.accent, height = 6.dp, description = "${x.pct}% used")
            }
        }
        if (b.renewals.isNotEmpty()) Block("Renewals soon") {
            for (r in b.renewals) Column(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalArrangement = Arrangement.Center) {
                Text(r.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(if (r.days < 0) "Expired ${Dates.nice(r.expires)}" else if (r.days == 0) "Expires today" else "Expires in ${r.days} day${if (r.days == 1) "" else "s"} · ${Dates.nice(r.expires)}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        }
        b.goal?.let { g ->
            Block("Goal") {
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button) { go2(Tab.TRACK, g.id) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    RingProgress(g.overall.toFloat(), "", size = 40.dp, stroke = 4.dp, description = "${Math.round(g.overall * 100)}% there")
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(g.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text("${Math.round(g.overall * 100)}% there", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier.widthIn(min = 96.dp).clip(RoundedCornerShape(12.dp)).background(Lc.panel2).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Block(title: String, trail: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = Lc.muted, modifier = Modifier.weight(1f))
            if (trail != null) Text(trail, style = MaterialTheme.typography.labelLarge)
        }
        content()
    }
}
