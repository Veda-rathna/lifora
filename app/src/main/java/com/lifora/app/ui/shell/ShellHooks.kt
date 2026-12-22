package com.lifora.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lifora.app.data.SyncStatus
import com.lifora.app.domain.Offline
import com.lifora.app.launchInbox
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.glass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Offline state for the header: no connection, or the last save failed for lack of one (App.tsx `offline`). */
@Composable
fun isOffline(app: AppController): Boolean {
    val status by app.store.status.collectAsState()
    val online by app.net.online.collectAsState()
    return status == SyncStatus.OFFLINE || !online
}

/**
 * What the floating note says right now: "Offline" for a few seconds when the connection is really gone (short gaps say nothing),
 * and "All changes saved" for 3 seconds when changes made offline have reached the server. The cloud in the page header stays for as long as the phone is offline.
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
    val text = if (!off) Offline.SAVED_TEXT else if (LocalConfiguration.current.screenWidthDp < 600) Offline.offlineShort(pending) else Offline.offlineText(pending)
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

/**
 * Background work the web app runs from App.tsx while it is open: watch the connection, open links and shortcuts,
 * upload files waiting in the outbox, save or load data when the connection returns or the app comes back, and the Google Calendar sync.
 * Draws nothing.
 */
@Composable
fun ShellHooks() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val inbox = remember { ctx.launchInbox }

    DisposableEffect(app) { app.net.start(); onDispose { app.net.stop() } }

    // links, shortcuts and notifications ("lifora.open") that asked for something
    if (inbox != null) {
        val pending by inbox.pending.collectAsState()
        LaunchedEffect(pending) { pending?.let { app.awaitScreens(); app.handleLaunch(it); inbox.clearPending() } }
    }

    // files attached while offline: at start and whenever the connection returns
    LaunchedEffect(app) {
        suspend fun drain() {
            if (app.net.online.value) app.outbox.drainTo(app.user.id, app.store, onDropped = { e, why -> app.toast("${e.name} could not be uploaded: $why") })
        }
        app.outbox.refreshCount(app.user.id)
        drain()
        app.net.backOnline.collect { drain() }
    }

    // like the web store: back online or back in the app, save what is waiting or load what changed
    LaunchedEffect(app) { app.net.backOnline.collect { syncData(app) } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { syncData(app) }
    // web store.ts: every 60 s while on screen, and 20 s after a save or load failed (offline, server trouble), so
    // waiting edits do not sit unsaved when the connection itself never dropped
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(app) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var since = 0L
            while (true) {
                delay(RETRY_MS); since += RETRY_MS
                val failing = app.store.status.value.let { it == SyncStatus.OFFLINE || it == SyncStatus.ERROR }
                if (failing || since >= PULL_MS) { since = 0; syncNow(app) }
            }
        }
    }

    GoogleAutoSync(app)
}

private const val RETRY_MS = 20_000L
private const val PULL_MS = 60_000L

private fun syncData(app: AppController) {
    app.scope.launch { syncNow(app) }
}

private suspend fun syncNow(app: AppController) { if (app.store.pending.value > 0) app.store.flush() else app.store.load() }

/** Google auto-sync (App.tsx): status at start, then a sync when started, every 5 minutes while the app is on screen, when back online, and 6 seconds after tasks change once saved. */
@Composable
private fun GoogleAutoSync(app: AppController) {
    val g by app.google.status.collectAsState()
    val on = g?.syncing == true
    val saveStatus by app.store.status.collectAsState()
    val tasks = appState().tasks
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(app) { app.google.reload() }
    LaunchedEffect(on, saveStatus, tasks) {
        if (on && saveStatus == SyncStatus.SAVED) { delay(6000); app.google.syncOnce() }
    }
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            app.google.syncOnce() // when started, and each time the app comes back to the screen
            while (true) { delay(5 * 60_000L); app.google.syncOnce() }
        }
    }
    LaunchedEffect(on) { if (on) app.net.backOnline.collect { app.google.syncOnce() } }
}
