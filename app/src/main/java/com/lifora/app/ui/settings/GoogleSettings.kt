package com.lifora.app.ui.settings

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.ui.Alignment
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassForm
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.shell.Ask
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.lifora.app.data.ApiError
import com.lifora.app.data.GooglePreview
import com.lifora.app.data.GoogleAuth
import com.lifora.app.data.googlePreviewTyped
import com.lifora.app.data.googleRemoveTyped
import com.lifora.app.data.googleStartTyped
import com.lifora.app.data.googleSyncTyped
import com.lifora.app.data.googleUndoTyped
import com.lifora.app.domain.GoogleText
import com.lifora.app.ui.components.CheckRow
import com.lifora.app.ui.components.FormSheet
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/** One settings row: a label, one small line under it, and "..." or the main button. */
@Composable
private fun GRow(label: String, desc: String? = null, warn: Boolean = false, menu: List<MoreItem> = emptyList(), account: String = "", content: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                if (account.isNotEmpty()) Text(account, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MoreMenu("More Google Calendar actions", menu)
        }
        // full width, so a warning does not wrap into a narrow column
        if (desc != null) Text(desc, style = MaterialTheme.typography.bodySmall, color = if (warn) Lc.warn else Lc.muted)
        content?.invoke()
    }
}

/**
 * Settings, Google Calendar (SettingsMore.tsx GoogleSettings, inventory 8.8 and 13.4): one status line and one main button (connect,
 * check and start, sync now); pause, undo, details, disconnect and remove from Google are in "...". Draws only the section body.
 */
@Composable
fun GoogleSettingsBody() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val google by app.google.status.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf("") }
    val g = google

    fun act(f: suspend () -> String) {
        app.scope.launch {
            busy = true
            try { app.toast(f()) } catch (e: ApiError) { app.toast(e.message ?: "Error") } finally { busy = false; app.google.reload() }
        }
    }
    fun connect() {
        app.scope.launch {
            try {
                if (!GoogleAuth(ctx, app.api).startConnect()) app.toast("Could not open the browser.")
            } catch (e: ApiError) {
                app.toast(if (e.status == 0 || e.status == 401) (e.message ?: "Error") else "Could not start Google. Please try again.")
            }
        }
    }
    fun sync() = act {
        val r = app.api.googleSyncTyped()
        if (r.changed) app.store.refresh()
        GoogleText.syncToast(r.paused, r.pulled, r.pushed, r.removed)
    }

    Column(Modifier.fillMaxWidth()) {
        when {
            g == null -> GRow("Checking\u2026")
            !g.configured -> GRow("Google Calendar is not set up in this app yet.")
            g.connected -> {
                val mode = g.effectiveMode
                val reconnect = g.needsReconnect == true
                val last = g.last?.takeIf { !it.undone }
                val details = listOfNotNull(
                    GoogleText.calendarLine(g.calendar),
                    last?.let { GoogleText.lastLine(it.at, it.summary.pushed, it.summary.removed, it.summary.pulled) },
                ).joinToString("\n\n")
                val menu = listOf(
                    MoreItem("Sync now", Icons.Outlined.Sync, { sync() }, hidden = !(reconnect && mode == "on")),
                    MoreItem("Pause", Icons.Outlined.Pause, { act { app.api.googlePause(); "Google sync paused" } }, hidden = mode != "on"),
                    MoreItem("Undo last sync", Icons.Outlined.Undo, {
                        app.scope.launch {
                            if (!app.ask("Undo the last sync?", "Its changes are taken back in Google and in Lifora, and sync is paused so you can check things.", ok = "Undo sync")) return@launch
                            act {
                                val r = app.api.googleUndoTyped()
                                if (r.local > 0) app.store.refresh()
                                GoogleText.undoToast(r.google, r.local)
                            }
                        }
                    }, hidden = last == null),
                    MoreItem("Sync details", Icons.Outlined.Info, { app.scope.launch { app.ask(Ask("Sync details", details, ok = "OK", cancel = null)) } }),
                    MoreItem("Disconnect", Icons.Outlined.LinkOff, {
                        app.scope.launch {
                            if (!app.ask("Disconnect Google Calendar?", "Events already in Google stay there. To delete them, use Remove from Google first.", ok = "Disconnect", danger = true)) return@launch
                            runCatching { app.api.googleDisconnect() }
                            app.google.reload()
                            app.toast("Google Calendar disconnected")
                        }
                    }),
                    MoreItem("Remove from Google", Icons.Outlined.Delete, { dialog = "remove" }, danger = true),
                )
                GRow(
                    "Connected",
                    if (reconnect) "Connect again to use a separate calendar." else GoogleText.statusLine(mode, g.lastError, g.lastSync),
                    warn = reconnect || g.lastError != null, menu = if (busy) emptyList() else menu, account = g.email,
                ) {
                    when {
                        reconnect -> PrimaryButton("Connect again", { connect() }, enabled = !busy)
                        mode == "on" -> SecondaryButton(if (busy) "Working\u2026" else "Sync now", { sync() }, enabled = !busy, icon = Icons.Outlined.Sync)
                        else -> PrimaryButton(if (mode == "review") "Check and start sync" else "Check and resume", { dialog = "preview" }, enabled = !busy)
                    }
                }
            }
            else -> GRow("Not connected", "See Google events here and your timed tasks there") {
                PrimaryButton("Connect", {
                    app.scope.launch { if (app.ask(GoogleText.CONNECT_TITLE, GoogleText.CONNECT_BODY, ok = "Go to Google")) connect() }
                })
            }
        }
    }
    if (dialog == "preview") GooglePreviewDialog(onClose = { dialog = "" }, onStarted = { dialog = ""; app.google.reloadLater() })
    if (dialog == "remove") GoogleRemoveDialog(onClose = { dialog = "" }, onDone = { dialog = ""; app.google.reloadLater() })
}

/** The first few titles; "Show more" brings the list up to eight. */
@Composable
private fun TitleList(titles: List<String>) {
    var all by remember { mutableStateOf(false) }
    val shown = if (all) 8 else 3
    Column(Modifier.padding(top = Space.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (t in titles.take(shown)) Text(t, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (all) GoogleText.more(titles)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
        else if (titles.size > shown) GhostButton("Show ${minOf(titles.size, 8) - shown} more", { all = true })
    }
}

/** "Check before syncing": shows exactly what the first (or next) sync will do and starts it only on "Start sync". */
@Composable
fun GooglePreviewDialog(onClose: () -> Unit, onStarted: () -> Unit, initial: GooglePreview? = null) {
    val app = LocalApp.current
    var pv by remember { mutableStateOf(initial) }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (initial == null) try { pv = app.api.googlePreviewTyped() } catch (e: ApiError) { err = e.message ?: "Error" }
    }
    val p = pv
    val nothing = p != null && p.toGoogle.create + p.toGoogle.update + p.toGoogle.remove + p.toGoogle.move + p.fromGoogle.add + p.fromGoogle.update == 0
    FormSheet(
        title = "Check before syncing", onDismiss = onClose, cancelLabel = "Not now",
        primaryLabel = if (busy) "Starting\u2026" else "Start sync", primaryEnabled = p != null && !busy && !p.needsReconnect,
        onPrimary = {
            if (p == null) return@FormSheet
            app.scope.launch {
                busy = true
                try {
                    val r = app.api.googleStartTyped(p.toGoogle.create)
                    if (r.changed) app.store.refresh()
                    app.toast(GoogleText.startToast(r.paused, r.pushed, r.pulled))
                    onStarted()
                } catch (e: ApiError) { app.toast(e.message ?: "Error") } finally { busy = false }
            }
        },
    ) {
        when {
            err.isNotEmpty() -> Text(err, color = Lc.warn)
            p == null -> Text("Working out what would change. Nothing is changed yet\u2026", color = Lc.muted)
            else -> Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                if (p.needsReconnect) Text("Connect Google Calendar again first, so Lifora can use its own separate calendar.", color = Lc.warn)
                Column {
                    Text("To Google", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    Text(GoogleText.toGoogleFirst(p.toGoogle.create) + GoogleText.toGoogleRest(p.toGoogle.update, p.toGoogle.remove, p.toGoogle.move), style = MaterialTheme.typography.titleSmall)
                    TitleList(p.toGoogle.titles)
                }
                Column {
                    Text("Into Lifora", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    Text(GoogleText.fromGoogleFirst(p.fromGoogle.add) + " copied as tasks" + GoogleText.fromGoogleRest(p.fromGoogle.update), style = MaterialTheme.typography.titleSmall)
                    TitleList(p.fromGoogle.titles)
                }
                Text(
                    "Events go to a separate \u201C${p.calendar}\u201D calendar; your main one is not written to. " +
                        if (nothing) "Right now nothing needs to change." else "Only tasks with a time are sent, never sample data.",
                    style = MaterialTheme.typography.bodySmall, color = Lc.muted,
                )
            }
        }
    }
}

/** "Remove from Google Calendar": deletes what Lifora put in Google; optionally the tasks copied from Google. */
@Composable
fun GoogleRemoveDialog(onClose: () -> Unit, onDone: () -> Unit) {
    val app = LocalApp.current
    val copied = appState().tasks.count { it.source == "google" }
    var tasks by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    GlassForm("Remove from Google", onClose, footer = {
        GhostButton("Cancel", onClose)
        SecondaryButton(if (busy) "Removing\u2026" else "Remove", {
            app.scope.launch {
                busy = true
                try {
                    val r = app.api.googleRemoveTyped(tasks)
                    if (r.tasks > 0) app.store.refresh()
                    app.toast(GoogleText.removeToast(r.removed, r.tasks))
                    onDone()
                } catch (e: ApiError) { app.toast(e.message ?: "Error") } finally { busy = false }
            }
        }, enabled = !busy, danger = true)
    }) {
        Text("This deletes every event Lifora added to Google Calendar, never your own events.")
        Text("Sync stops; your tasks stay in Lifora.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        if (copied > 0) CheckRow(GoogleText.removeCopied(copied), tasks, { tasks = it })
    }
}
