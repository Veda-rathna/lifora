package com.lifora.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.data.SyncStatus
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

/**
 * The header every page shares (App.tsx app-head): title, sync chip, search, bell with unread
 * count, and the page's own add button (a round "+" with [addLabel] as its accessible name).
 */
@Composable
fun PageHeader(title: String, addLabel: String? = null, onAdd: (() -> Unit)? = null, showBell: Boolean = true) {
    val app = LocalApp.current
    val state = appState()
    val status by app.store.status.collectAsState()
    val unread = state.notifications.count { !it.read && (it.snoozedUntil == null || it.snoozedUntil <= java.time.LocalDate.now().toString()) }
    Row(Modifier.fillMaxWidth().padding(start = Space.pageX, end = Space.sm, top = Space.sm, bottom = Space.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        val chip = when (status) { SyncStatus.LOADING -> "Loading"; SyncStatus.SAVING -> "Saving"; SyncStatus.OFFLINE -> "Offline"; SyncStatus.ERROR -> "Not saved"; SyncStatus.SAVED -> null }
        // like the web: the chip is hidden while the offline bar under the header shows
        val offline = com.lifora.app.ui.shell.isOffline(app)
        if (chip != null && !offline) Pill(chip, color = if (status == SyncStatus.OFFLINE || status == SyncStatus.ERROR) Lc.warn else Lc.muted)
        IconButton(onClick = { app.modal = ShellModal.Search }) { Icon(Icons.Outlined.Search, contentDescription = "Search everything") }
        if (showBell) IconButton(onClick = { app.go(Tab.NOTIFICATIONS) }) {
            BadgedBox(badge = { if (unread > 0) Badge(containerColor = Lc.ink, contentColor = Lc.onAccent) {
                // the badge is a fixed 16dp pill, so its number does not grow with the font size (it spilled out at 1.3x)
                val fsz = with(androidx.compose.ui.platform.LocalDensity.current) { 11.dp.toSp() }
                Text(if (unread > 99) "99+" else "$unread", fontSize = fsz, lineHeight = fsz)
            } }) {
                Icon(Icons.Outlined.Notifications, contentDescription = "Notifications, $unread unread")
            }
        }
        if (addLabel != null && onAdd != null) FilledIconButton(onClick = onAdd, shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Lc.accent, contentColor = Lc.onAccent)) { Icon(Icons.Outlined.Add, contentDescription = addLabel) }
    }
}

/** A page: header plus a scrolling list with the page's side padding and room for the bottom bar. */
@Composable
fun Page(title: String, addLabel: String? = null, onAdd: (() -> Unit)? = null, top: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        PageHeader(title, addLabel, onAdd)
        if (top != null) Column(Modifier.padding(horizontal = Space.pageX)) { top() }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = Space.sm, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            content = content,
        )
    }
}

/** Placeholder until the screen is ported. Remove when the real screen lands. */
@Composable
fun NotPortedYet(title: String) {
    Page(title) { item { EmptyState(title = "$title is being rebuilt", body = "This screen is part of the native rebuild.") } }
    Spacer(Modifier.size(1.dp))
}
