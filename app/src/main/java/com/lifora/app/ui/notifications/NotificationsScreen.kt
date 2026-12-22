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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Notifications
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.nowIsoString
import com.lifora.app.model.AppNotification
import com.lifora.app.ui.Tips
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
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
    val currency = state.settings.currency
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
                if (list.isEmpty()) item("empty") {
                    val tip = Tips.TIPS.getValue("notifications")
                    EmptyState(tip.title, tip.text, icon = Icons.Outlined.Notifications)
                }
                items(entries, key = { when (it) { is Entry.Head -> "h-" + it.title; is Entry.Row -> it.n.id } }) { e ->
                    when (e) {
                        is Entry.Head -> SectionHeader(e.title, Modifier.heightIn(min = 72.dp)) {
                            if (unread > 0 && e == entries.first()) GhostButton("Mark all read", { app.update { s -> s.copy(notifications = s.notifications.map { it.copy(read = true) }) } })
                        }
                        is Entry.Row -> NotifRow(e.n, currency, onOpen = { open(e.n) }, onSnooze = { snooze(e.n.id, it) }, onRead = { markRead(e.n.id) })
                    }
                }
            }
        }
    }
}

private fun snoozeIso(hours: Long): String = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC).format(Instant.now().plusSeconds(hours * 3600))

/** The stored sentence with money in the person's currency and dates written out (the stored text stays as it is). */
private fun readable(body: String, currency: String): String {
    fun money(v: String) = v.toDoubleOrNull()?.let { fmtMoney(it, currency) } ?: v
    return body
        .replace(Regex("""^(\d+(?:\.\d+)?)(?= due on | left for | will be charged)""")) { money(it.value) }
        .replace(Regex("""(?<=^Spent |spend )(\d+) of (\d+)$""")) { "${money(it.groupValues[1])} of ${money(it.groupValues[2])}" }
        .replace(Regex("""\d{4}-\d{2}-\d{2}""")) { Dates.nice(it.value) }
}

@Composable
private fun NotifRow(n: AppNotification, currency: String, onOpen: () -> Unit, onSnooze: (Long) -> Unit, onRead: () -> Unit) {
    val day = n.createdAt.take(10)
    val body = readable(n.body, currency)
    // shaped like ListRow, but the message may take two lines: it is the content and is shown nowhere else
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Lc.card).clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 60.dp).padding(start = Space.lg, end = Space.xs, top = Space.md, bottom = Space.md),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(n.title, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge, color = if (n.read) Lc.muted else Lc.ink)
                if (!n.read) Box(Modifier.size(8.dp).clip(CircleShape).background(Lc.accent).semantics { contentDescription = "Unread" })
            }
            Text(if (day != Dates.today()) "${Dates.relative(day).replaceFirstChar { it.uppercase() }} \u00b7 $body" else body, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        MoreMenu("More for ${n.title}", listOf(
            MoreItem("Snooze 1 hour", Icons.Outlined.Schedule, { onSnooze(1) }),
            MoreItem("Snooze until tomorrow", Icons.Outlined.CalendarToday, { onSnooze(24) }),
            MoreItem("Mark read", Icons.Outlined.Check, onRead, hidden = n.read),
        ))
    }
}
