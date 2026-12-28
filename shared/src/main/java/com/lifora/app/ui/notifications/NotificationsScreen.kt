package com.lifora.app.ui.notifications

import com.lifora.app.ui.theme.cardFace
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.Columns
import com.lifora.app.ui.components.pageColumns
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.MoneyStyle
import com.lifora.app.domain.money
import com.lifora.app.domain.nowIsoString
import com.lifora.app.model.AppNotification
import com.lifora.app.platform.ScrollBar
import com.lifora.app.platform.pageWidth
import com.lifora.app.ui.Tips
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.PageTabs
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import java.time.Instant

/** As wide as a computer's list of notifications gets, under the title: it is read from top to bottom, not across the window. */
private val READING = 880.dp

/** What a notification is about: the computer's tabs, and the icon and word on each of its rows. */
private enum class About(val word: String, val icon: ImageVector) {
    TASKS("Tasks", Icons.Outlined.CheckBox),
    MONEY("Money", Icons.Outlined.AccountBalanceWallet),
    ASSETS("Vehicles and home", Icons.Outlined.Inventory2),
    OTHER("Other", Icons.Outlined.Notifications);

    companion object {
        /** By the same kinds that [NotificationsScreen] opens. */
        fun of(n: AppNotification) = when (n.ref.kind) {
            "task" -> TASKS
            "subscription", "income", "budget" -> MONEY
            "maintenance", "renewal", "warranty" -> ASSETS
            else -> OTHER
        }
    }
}

private sealed interface Entry {
    data class Head(val title: String) : Entry
    data class Row(val n: List<AppNotification>) : Entry
}

/**
 * The Notifications page (More.tsx NotificationsPage): what Lifora has told the person, unread first.
 * Tap opens the item; the three dots snooze or mark read. [focus] is not used.
 * A computer shows one column, with a tab for each kind of thing there is something about.
 */
@Composable
fun NotificationsScreen(focus: String?) {
    val app = LocalApp.current
    val state = appState()
    val all = Engine.visibleNotifications(state.notifications, nowIsoString())
        .sortedWith(compareBy<AppNotification> { it.read }.thenByDescending { it.createdAt })
    val kinds = About.entries.filter { k -> all.any { About.of(it) == k } }
    // "" is everything, also when the last one of the chosen kind has gone
    var picked by rememberSaveable { mutableStateOf("") }
    val kind = kinds.find { it.name == picked }
    val list = if (kind == null) all else all.filter { About.of(it) == kind }
    val unread = list.count { !it.read }
    val currency = state.settings.money
    val shown = list.take(60)
    val columns = if (IS_COMPUTER) 1 else pageColumns()
    val width = if (IS_COMPUTER) READING else pageWidth(720.dp)
    val entries = buildList {
        val fresh = shown.filter { !it.read }
        val old = shown.filter { it.read }
        if (fresh.isNotEmpty()) { add(Entry.Head("New")); fresh.chunked(columns).forEach { add(Entry.Row(it)) } }
        if (old.isNotEmpty()) { add(Entry.Head("Earlier")); old.chunked(columns).forEach { add(Entry.Row(it)) } }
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

    GlassPage(header = {
        PageHeader("Notifications", showBell = false, width = width)
        if (IS_COMPUTER && kinds.size > 1) {
            val tabs = listOf("" to "All") + kinds.map { it.name to it.word }
            val counts = tabs.associate { (name, _) -> name to all.count { !it.read && (name == "" || About.of(it).name == name) } }
            // the header centres what is narrower than the window; these start under the title
            Box(Modifier.fillMaxWidth()) { PageTabs(tabs, kind?.name ?: "", { picked = it }, Modifier.widthIn(max = width).padding(horizontal = Space.pageX), counts) }
        }
    }) { pad ->
        Box(Modifier.fillMaxSize(), contentAlignment = if (IS_COMPUTER) Alignment.TopStart else Alignment.TopCenter) {
            val rows = rememberLazyListState()
            ScrollBar(rows)
            LazyColumn(
                Modifier.widthIn(max = width).fillMaxWidth(), rows,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                if (list.isEmpty()) item("empty") {
                    val tip = Tips.TIPS.getValue("notifications")
                    EmptyState(tip.title, tip.text, icon = Icons.Outlined.Notifications)
                }
                items(entries, key = { when (it) { is Entry.Head -> "h-" + it.title; is Entry.Row -> it.n[0].id } }) { e ->
                    when (e) {
                        is Entry.Head -> SectionHeader(e.title, Modifier.heightIn(min = if (IS_COMPUTER) 44.dp else 72.dp)) {
                            if (unread > 0 && e == entries.first()) GhostButton(if (IS_COMPUTER && kind != null) "Mark these read" else "Mark all read", {
                                // only what is on the tab; on All also what is snoozed, as before
                                val ids = if (IS_COMPUTER && kind != null) list.map { it.id }.toSet() else null
                                app.update { s -> s.copy(notifications = s.notifications.map { if (ids == null || it.id in ids) it.copy(read = true) else it }) }
                            })
                        }
                        is Entry.Row -> Columns(e.n, columns) { n -> androidx.compose.runtime.key(n.id) { NotifRow(n, currency, onOpen = { open(n) }, onSnooze = { snooze(n.id, it) }, onRead = { markRead(n.id) }) } }
                    }
                }
            }
        }
    }
}

private fun snoozeIso(hours: Long): String = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC).format(Instant.now().plusSeconds(hours * 3600))

@Composable
private fun NotifRow(n: AppNotification, currency: MoneyStyle, onOpen: () -> Unit, onSnooze: (Long) -> Unit, onRead: () -> Unit) {
    val day = n.createdAt.take(10)
    val body = currency.inSentence(n.body)
    val about = About.of(n)
    // shaped like ListRow, but the message may take two lines: it is the content and is shown nowhere else
    Row(
        Modifier.fillMaxWidth().clip(Corners.Box).cardFace(Lc, Corners.Box).clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 60.dp).padding(start = Space.lg, end = Space.xs, top = if (IS_COMPUTER) Space.sm else Space.md, bottom = if (IS_COMPUTER) Space.sm else Space.md),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        // the word beside it says the same
        if (IS_COMPUTER) Icon(about.icon, null, Modifier.padding(end = Space.sm).size(20.dp), tint = Lc.muted)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(n.title, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge, color = if (n.read) Lc.muted else Lc.ink)
                if (!n.read) Box(Modifier.size(8.dp).clip(CircleShape).background(Lc.accent).semantics { contentDescription = "Unread" })
            }
            val told = if (day != Dates.today()) "${Dates.relative(day).replaceFirstChar { it.uppercase() }} \u00b7 $body" else body
            Text(if (IS_COMPUTER) "${about.word} \u00b7 $told" else told, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        MoreMenu("More for ${n.title}", listOf(
            MoreItem("Snooze 1 hour", Icons.Outlined.Schedule, { onSnooze(1) }),
            MoreItem("Snooze until tomorrow", Icons.Outlined.CalendarToday, { onSnooze(24) }),
            MoreItem("Mark read", Icons.Outlined.Check, onRead, hidden = n.read),
        ))
    }
}
