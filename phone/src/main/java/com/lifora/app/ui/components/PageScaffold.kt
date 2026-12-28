package com.lifora.app.ui.components

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.widthIn
import com.lifora.app.data.SyncStatus
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

/**
 * The header every page shares (App.tsx app-head): title, sync chip, search, bell with unread
 * count, and the page's own add button (a round "+" with [addLabel] as its accessible name).
 * [voice]: a mic for money entries beside it.
 * [extra]: a button only this page has, before the shared ones.
 * [width]: how wide the page below is at most, so that on a tablet the title and the buttons stand over its two edges.
 */
@Composable
fun PageHeader(title: String, addLabel: String? = null, onAdd: (() -> Unit)? = null, showBell: Boolean = true, onBack: (() -> Unit)? = null, voice: Boolean = false, width: Dp = Dp.Infinity, extra: (@Composable () -> Unit)? = null) {
    val app = LocalApp.current
    val state = appState()
    val status by app.store.status.collectAsState()
    val unread = state.notifications.count { !it.read && (it.snoozedUntil == null || it.snoozedUntil <= com.lifora.app.domain.Dates.today()) }
    Row(Modifier.widthIn(max = width).fillMaxWidth().padding(start = if (onBack != null) 12.dp else 20.dp, end = 13.dp, top = Space.sm, bottom = Space.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        if (onBack != null) GlassIconButton(androidx.compose.material.icons.Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack, Modifier.padding(end = 6.dp))
        val big = MaterialTheme.typography.headlineMedium
        // a long name gets smaller beside the buttons, with large words it takes a second line; it is never cut
        Text(
            title, style = big, maxLines = if (tight()) 2 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() },
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = big.fontSize * .45f, maxFontSize = big.fontSize),
        )
        if (title == Tab.HOME.label && onBack == null) com.lifora.app.ui.shell.HeaderUpdate()
        // the data is always safe on this phone, so ordinary saving to Google Drive says nothing; only trouble does
        val chip = if (status == SyncStatus.ERROR || status == SyncStatus.SIGN_IN) "Not saved" else null
        // offline shows as a cloud instead of the chip
        val offline = com.lifora.app.ui.shell.isOffline(app)
        com.lifora.app.ui.shell.OfflineCloud()
        if (chip != null && !offline) Box(Modifier.heightIn(min = Space.tap).clickable(role = Role.Button, onClickLabel = "Open Settings") { app.go(Tab.SETTINGS) }, contentAlignment = Alignment.Center) { Pill(chip, color = Lc.warn) }
        extra?.invoke()
        // a page opened from another one keeps to Back, its name and its own action
        if (onBack == null) GlassIconButton(Icons.Outlined.Search, "Search everything", { app.modal = ShellModal.Search })
        if (showBell && onBack == null) GlassIconButton(Icons.Outlined.Notifications, "Notifications, $unread unread", { app.go(Tab.NOTIFICATIONS) }, badge = if (unread > 0) { {
            Badge(containerColor = Lc.ink, contentColor = Lc.bg) {
                // the badge is a fixed 16dp pill, so its number does not grow with the font size (it spilled out at 1.3x)
                val fsz = with(androidx.compose.ui.platform.LocalDensity.current) { 11.dp.toSp() }
                Text(if (unread > 99) "99+" else "$unread", fontSize = fsz, lineHeight = fsz)
            }
        } } else null)
        if (voice) com.lifora.app.ui.voice.VoiceButton(money = true)
        if (addLabel != null && onAdd != null) GlassIconButton(Icons.Outlined.Add, addLabel, onAdd, primary = true)
    }
}
