package com.lifora.app.ui.shell

import com.lifora.app.platform.screen
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.data.SyncStatus
import com.lifora.app.domain.Offline
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.LocalGlassBackdrop
import com.lifora.app.ui.components.liquidGlass
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.glass
import kotlinx.coroutines.delay

val Tab.icon: ImageVector
    get() = when (this) {
        Tab.HOME -> Icons.Outlined.Home; Tab.CALENDAR -> Icons.Outlined.CalendarMonth; Tab.TASKS -> Icons.Outlined.CheckBox
        Tab.MONEY -> Icons.Outlined.AccountBalanceWallet; Tab.TRACK -> Icons.Outlined.Timeline; Tab.ASSETS -> Icons.Outlined.Inventory2
        Tab.SETTINGS -> Icons.Outlined.Settings; Tab.NOTIFICATIONS -> Icons.Outlined.Notifications
    }

/** A short message, with Undo when there is one: one pill of the same glass, width and side gaps as the tab bar under it. */
@Composable
internal fun MessagePill(d: SnackbarData) {
    val action = d.visuals.actionLabel
    MessageGlass(end = if (action != null) 6.dp else 22.dp) {
        Text(d.visuals.message, Modifier.weight(1f).padding(vertical = 12.dp), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = Lc.ink)
        if (action != null) Box(
            Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button) { d.performAction() }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center,
        ) { Text(action, style = androidx.compose.material3.MaterialTheme.typography.labelLarge, color = Lc.ink, maxLines = 1) }
    }
}

/** The glass pill of every message at the bottom. [wrap]: only as wide as its text. */
@Composable
internal fun MessageGlass(wrap: Boolean = false, end: androidx.compose.ui.unit.Dp = 22.dp, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    // on tablets there is no page to blur, so the pill is solid and the rows under it never show through
    val look = if (LocalGlassBackdrop.current != null) Modifier.liquidGlass(MessageShape, blur = 14.dp, tint = Lc.glassMessage) else Modifier.glass(Lc, MessageShape, Lc.glassBar)
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 400.dp).then(if (wrap) Modifier else Modifier.fillMaxWidth()).then(look).heightIn(min = if (wrap) 44.dp else 52.dp).padding(start = if (wrap) 16.dp else 22.dp, end = end),
            verticalAlignment = Alignment.CenterVertically, content = content,
        )
    }
}
private val MessageShape = RoundedCornerShape(26.dp)

/** Offline state for the header: no connection, or the last save failed for lack of one (App.tsx `offline`). */
@Composable
fun isOffline(app: AppController): Boolean {
    val status by app.store.status.collectAsState()
    if (status == SyncStatus.PHONE) return false // nothing to sync, so the connection does not matter
    val online by app.net.online.collectAsState()
    return status == SyncStatus.OFFLINE || !online
}

/**
 * What the floating note says right now: "Offline" for a few seconds when the connection is really gone (short gaps say nothing),
 * and "All changes saved" for 3 seconds when changes made offline have reached Google Drive. The cloud in the page header stays for as long as the phone is offline.
 */
@Composable
fun syncNote(app: AppController): Offline.Bar {
    val status by app.store.status.collectAsState()
    val pending by app.store.pending.collectAsState()
    val offline = isOffline(app)
    val saved = !offline && status == SyncStatus.SAVED
    var note by remember { mutableStateOf(Offline.Bar.NONE) }
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(offline, pending > 0) { if (offline && pending > 0) waiting = true }
    LaunchedEffect(offline, saved) {
        if (offline) { delay(1500); note = Offline.Bar.OFFLINE }
        else if (saved && waiting) { waiting = false; note = Offline.Bar.SAVED }
        else if (note == Offline.Bar.OFFLINE) note = Offline.Bar.NONE
    }
    LaunchedEffect(note) { if (note != Offline.Bar.NONE) { delay(if (note == Offline.Bar.SAVED) 3000 else 5000); note = Offline.Bar.NONE } }
    return note
}

/** The sync note: a small glass pill that floats over the page. The page under it never moves. */
@Composable
fun SyncPill(bar: Offline.Bar, pending: Int) {
    if (bar == Offline.Bar.NONE) return
    val off = bar == Offline.Bar.OFFLINE
    val text = if (!off) Offline.SAVED_TEXT else if (screen().screenWidthDp < 600) Offline.offlineShort(pending) else Offline.offlineText(pending)
    MessageGlass(wrap = true) {
        Icon(if (off) Icons.Outlined.CloudOff else Icons.Outlined.CloudDone, null, Modifier.size(18.dp), tint = if (off) Lc.warn else Lc.muted)
        Text(text, Modifier.weight(1f, fill = false).padding(start = 10.dp, top = 10.dp, bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = Lc.ink)
    }
}

/** The small cloud in a page header while the phone is offline; a tap says what that means. */
@Composable
fun OfflineCloud() {
    val app = LocalApp.current
    if (!isOffline(app)) return
    val pending by app.store.pending.collectAsState()
    GlassIconButton(Icons.Outlined.CloudOff, "Offline", { app.toast(Offline.offlineText(pending)) })
}

