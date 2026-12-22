package com.lifora.app.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.nowIsoString
import com.lifora.app.model.AppNotification
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import java.time.Instant

private sealed interface Entry {
    data class Head(val title: String) : Entry
    data class Row(val n: AppNotification) : Entry
}

/**
 * The Notifications page (More.tsx NotificationsPage): what Lifora has told the person, unread first.
 * Tap opens the item; the three dots snooze or mark read. [focus] is not used.
 */
@Composable
fun NotificationsScreen(focus: String?) {
    val app = LocalApp.current
    val state = appState()
    val list = Engine.visibleNotifications(state.notifications, nowIsoString())
        .sortedWith(compareBy<AppNotification> { it.read }.thenByDescending { it.createdAt })
    val unread = list.count { !it.read }
    val shown = list.take(60)
    val entries = buildList {
        val fresh = shown.filter { !it.read }
        val old = shown.filter { it.read }
        if (fresh.isNotEmpty()) { add(Entry.Head("New")); fresh.forEach { add(Entry.Row(it)) } }
        if (old.isNotEmpty()) { add(Entry.Head("Earlier")); old.forEach { add(Entry.Row(it)) } }
    }

    fun change(id: String, f: (AppNotification) -> AppNotification) = app.update { s -> s.copy(notifications = s.notifications.map { if (it.id == id) f(it) else it }) }
    fun markRead(id: String) = change(id) { it.copy(read = true) }
    fun snooze(id: String, hours: Long) = change(id) { it.copy(snoozedUntil = snoozeIso(hours), read = false) }
    fun open(n: AppNotification) {
        markRead(n.id)
        val kind = n.ref.kind
        val focusId = if (kind == "maintenance") app.state.schedules.find { it.id == n.ref.id }?.assetId else n.ref.id
        app.go(when (kind) { "backup" -> Tab.SETTINGS; "task" -> Tab.TASKS; "subscription", "income", "budget" -> Tab.MONEY; else -> Tab.ASSETS }, focusId)
    }

    GlassPage(header = { PageHeader("Notifications", showBell = false) }) { pad ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                if (unread > 0) item("tools") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("$unread unread", style = MaterialTheme.typography.labelLarge, color = Lc.muted, modifier = Modifier.weight(1f))
                        GhostButton("Mark all read", { app.update { s -> s.copy(notifications = s.notifications.map { it.copy(read = true) }) } })
                    }
                }
                if (list.isEmpty()) item("empty") { TipEmpty("notifications") }
                items(entries, key = { when (it) { is Entry.Head -> "h-" + it.title; is Entry.Row -> it.n.id } }) { e ->
                    when (e) {
                        is Entry.Head -> SectionHeader(e.title)
                        is Entry.Row -> NotifRow(e.n, onOpen = { open(e.n) }, onSnooze = { snooze(e.n.id, it) }, onRead = { markRead(e.n.id) })
                    }
                }
            }
        }
    }
}

private fun snoozeIso(hours: Long): String = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC).format(Instant.now().plusSeconds(hours * 3600))

@Composable
private fun NotifRow(n: AppNotification, onOpen: () -> Unit, onSnooze: (Long) -> Unit, onRead: () -> Unit) {
    val day = n.createdAt.take(10)
    val sub = n.body + if (day != Dates.today()) " \u00b7 ${Dates.relative(day)}" else ""
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Lc.panel).clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = Space.row).padding(start = Space.md, top = Space.xs, bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!n.read) Box(Modifier.size(8.dp).clip(CircleShape).background(Lc.accent).semantics { contentDescription = "Unread" })
                Text(n.title, style = MaterialTheme.typography.bodyLarge, color = if (n.read) Lc.muted else Lc.ink, modifier = Modifier.weight(1f))
            }
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        MoreMenu("More for ${n.title}", listOf(
            MoreItem("Snooze 1 hour", Icons.Outlined.Schedule, { onSnooze(1) }),
            MoreItem("Snooze until tomorrow", Icons.Outlined.CalendarToday, { onSnooze(24) }),
            MoreItem("Mark read", Icons.Outlined.Check, onRead, hidden = n.read),
        ))
    }
}
