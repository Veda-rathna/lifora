package com.lifora.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Buffer
import com.lifora.app.domain.Critical
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Item
import com.lifora.app.domain.TaskFlow
import com.lifora.app.model.SubStatus
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

internal fun kindIcon(kind: String): ImageVector = when (kind) {
    "task" -> Icons.Outlined.TaskAlt; "maintenance" -> Icons.Outlined.Build; "subscription" -> Icons.Outlined.Repeat; "warranty" -> Icons.Outlined.Shield
    "income" -> Icons.Outlined.Payments; "budget" -> Icons.Outlined.BarChart; "renewal" -> Icons.Outlined.Autorenew; "goal" -> Icons.Outlined.Flag
    "account" -> Icons.Outlined.AccountBalance; else -> Icons.Outlined.Download
}

/** Where tapping an item goes (Home.tsx openItem). */
internal fun openItem(app: AppController, item: Item) {
    val tab = if (item.kind == "task") Tab.TASKS else if (item.kind == "subscription" || item.kind == "income" || item.kind == "budget") Tab.MONEY else Tab.ASSETS
    val focus = if (item.kind == "maintenance") app.state.schedules.find { it.id == item.id }?.assetId else item.id
    app.go(tab, focus)
}

/** The label of an item's main action (Home.tsx ItemRow doneLabel). */
internal fun doneLabel(app: AppController, item: Item): String {
    val sub = if (item.kind == "subscription") app.state.subscriptions.find { it.id == item.id } else null
    return when {
        item.kind == "maintenance" -> "Record service"
        item.kind == "subscription" -> if (sub?.status == SubStatus.TRIAL) "Keep" else "Paid"
        item.kind == "warranty" -> "Dismiss"
        item.kind == "income" -> "Received"
        item.kind == "budget" -> "View"
        item.key.startsWith("waiting:") -> "Got it"
        else -> "Done"
    }
}

/** Snooze: moves a follow-up date, records a push on a task (may open the push offer), or sets snoozedUntil. */
internal fun snoozeItem(app: AppController, item: Item, until: String) {
    val isFollow = item.key.startsWith("waiting:")
    if (isFollow) {
        app.update { st -> st.copy(tasks = st.tasks.map { t -> if (t.id == item.id && t.waiting != null) t.copy(waiting = t.waiting.copy(followUp = until)) else t }) }
        app.toast("Follow up on ${Dates.nice(until)}")
        return
    }
    if (item.kind == "task") {
        val cur = app.state.tasks.find { it.id == item.id }
        if (cur != null) {
            val n = TaskFlow.snoozeTask(cur, until)
            app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == item.id) n else it }) }
            app.toast("Snoozed until ${Dates.nice(until)}")
            app.offerAfterPush(n)
            return
        }
    }
    app.update { st ->
        when (item.kind) {
            "maintenance" -> st.copy(schedules = st.schedules.map { if (it.id == item.id) it.copy(snoozedUntil = until) else it })
            "subscription" -> st.copy(subscriptions = st.subscriptions.map { if (it.id == item.id) it.copy(snoozedUntil = until) else it })
            "income" -> st.copy(incomes = st.incomes.map { if (it.id == item.id) it.copy(snoozedUntil = until) else it })
            else -> st
        }
    }
    app.toast("Snoozed until ${Dates.nice(until)}")
}

/** The main action of an item: finish a task, record a service, renew a subscription, receive income... */
internal fun doneItem(app: AppController, item: Item, onRecord: (String) -> Unit = { app.go(Tab.ASSETS, app.state.schedules.find { s -> s.id == it }?.assetId) }) {
    val ref = Dates.today()
    val st = app.state
    if (item.key.startsWith("waiting:")) {
        val prev = st.tasks.find { it.id == item.id }?.waiting
        app.update { s -> s.copy(tasks = s.tasks.map { if (it.id == item.id) it.copy(waiting = null) else it }) }
        app.toast("Got it, back on your lists") { app.update { s -> s.copy(tasks = s.tasks.map { if (it.id == item.id) it.copy(waiting = prev) else it }) } }
        return
    }
    when (item.kind) {
        "task" -> {
            val t = st.tasks.find { it.id == item.id } ?: return
            app.update { s -> s.copy(tasks = s.tasks.map { if (it.id == item.id) Engine.completeTask(it, ref) else it }) }
            val undo = { app.update { s -> s.copy(tasks = s.tasks.map { if (it.id == item.id) Engine.undoComplete(it) else it }) } }
            app.toast(if (t.recurrence != null) "Done. Next occurrence scheduled." else "Marked done", undo)
            Blocking.notifyDone(st.tasks, item.id, { m, u -> app.toast(m, u) }, undo)
        }
        "maintenance" -> onRecord(item.id)
        "subscription" -> {
            app.update { s ->
                s.copy(subscriptions = s.subscriptions.map {
                    if (it.id != item.id) it
                    else if (it.status == SubStatus.TRIAL) it.copy(status = SubStatus.ACTIVE, nextRenewal = it.trialEnds ?: it.nextRenewal, trialEnds = null)
                    else Engine.renewSub(it, ref)
                })
            }
            app.toast("Subscription updated")
        }
        "income" -> {
            app.update { s -> s.copy(incomes = s.incomes.map { if (it.id == item.id) Finance.receiveIncome(it, ref) else it }) }
            app.toast("Income received")
        }
        "budget" -> app.go(Tab.MONEY, item.id)
        "warranty" -> {
            app.update { s -> s.copy(settings = s.settings.copy(dismissedWarranty = s.settings.dismissedWarranty + item.id)) }
            app.toast("Warranty reminder dismissed")
        }
    }
}

/** One row of the Today shelf (Home.tsx ItemRow compact): kind icon, title, one line of facts, and a menu of actions. */
@Composable
fun ItemRow(item: Item, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val cur = state.settings.currency
    val noSnooze = item.kind == "warranty" || item.kind == "budget"
    val isFollow = item.key.startsWith("waiting:")
    val task = if (item.kind == "task") state.tasks.find { it.id == item.id } else null
    val pushed = task?.pushes?.size ?: 0
    val crit = task?.let { t -> Critical.criticalTasks(state, ref).find { it.task.id == t.id } }
    val inBuffer = task != null && Buffer.bufferState(task, ref) == "buffer"
    val label = doneLabel(app, item)
    val title = buildAnnotatedString {
        append(item.title)
        if ((item.priority == "urgent" || item.priority == "high") && crit == null) withStyle(SpanStyle(color = Lc.muted, fontWeight = FontWeight.SemiBold)) { append(" !") }
        if (crit != null) withStyle(SpanStyle(color = Lc.muted, fontWeight = FontWeight.SemiBold)) { append(" !") }
    }
    val sub = buildAnnotatedString {
        if (inBuffer) withStyle(SpanStyle(color = Lc.warn)) { append("Buffer used") }
        else if (item.status == "overdue") withStyle(SpanStyle(color = Lc.bad)) { append("Overdue") }
        else if (item.kind == "task" && !isFollow) append("Task") else append(item.detail)
        if (item.amount != null) append(" · ${fmtMoney(item.amount, cur)}")
        if (item.date != null) append(" · ${Dates.relative(item.date, ref)}")
        if (pushed >= 2) append(" · Pushed $pushed times")
    }
    val overdue = item.status == "overdue"
    var recordId by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = Space.xs, end = 0.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(Lc.panel2), contentAlignment = Alignment.Center) {
            if (overdue) Box(Modifier.align(Alignment.CenterStart).width(2.dp).fillMaxHeight().background(Lc.bad))
            Icon(kindIcon(item.kind), null, Modifier.size(18.dp), tint = Lc.muted)
        }
        Column(
            Modifier.weight(1f).heightIn(min = 44.dp).clickable(role = Role.Button) { openItem(app, item) }.padding(vertical = 2.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (crit != null && crit.reasons.firstOrNull() != "High") Text(crit.reasons[0], style = MaterialTheme.typography.bodySmall, color = Lc.faint, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        MoreMenu(
            "Actions for ${item.title}",
            listOf(
                MoreItem("Snooze until tomorrow", Icons.Outlined.Schedule, { snoozeItem(app, item, Dates.addDays(ref, 1)) }, hidden = noSnooze),
                MoreItem("Snooze 3 days", Icons.Outlined.Schedule, { snoozeItem(app, item, Dates.addDays(ref, 3)) }, hidden = noSnooze),
                MoreItem("Snooze 1 week", Icons.Outlined.Schedule, { snoozeItem(app, item, Dates.addDays(ref, 7)) }, hidden = noSnooze),
                MoreItem("Edit", Icons.Outlined.Edit, { openItem(app, item) }),
                MoreItem(label, when (item.kind) { "maintenance" -> Icons.Outlined.Build; "budget" -> Icons.Outlined.ChevronRight; else -> Icons.Outlined.CheckCircle }, { doneItem(app, item, onRecord = { recordId = it }) }),
            ),
        )
    }
    recordId?.let { com.lifora.app.ui.assets.RecordServiceModal(it) { recordId = null } }
}
