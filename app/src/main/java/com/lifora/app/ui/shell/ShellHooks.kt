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
import com.lifora.app.ui.login.rememberGoogleConnect
import com.lifora.app.notify.AutoSync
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
 * Background work while the app is open: watch the connection, open links and shortcuts, keep the data in step with Google Drive
 * (when the connection returns, when the app comes back, and every minute), and connect Drive when a screen asks. Draws nothing.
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

    val google = rememberGoogleConnect(app.session) { e -> app.toast(e?.message ?: "Google Drive connected") }
    app.connectDrive = { google.start(app.user.email.ifEmpty { null }) }
    LaunchedEffect(google.busy) { app.connecting = google.busy }

    // the first start after the update from the old, account-based Lifora
    LaunchedEffect(app) {
        if (!app.session.justMoved) return@LaunchedEffect
        val yes = app.ask(
            "Your data is now on this phone", "Lifora no longer uses a Lifora account or the website. Connect your Google Drive to keep a safe copy there and to use Lifora on another phone.",
            ok = "Connect Google Drive", cancel = "Not now",
        )
        app.session.justMoved = false
        if (yes) app.connectDrive()
    }

    LaunchedEffect(app) { app.net.backOnline.collect { app.session.sync() } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { app.scope.launch { app.session.sync() } }
    // what was changed just before leaving is sent in the background, so it is there when another phone is picked up
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (app.user.email.isNotEmpty() && (app.store.pending.value > 0 || app.session.files.waiting.value.isNotEmpty())) AutoSync.saveWhenOnline(ctx) }
    // every 60 s while on screen, and 20 s after a save or load failed, so waiting edits do not sit unsaved when the
    // connection itself never dropped
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(app) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var since = 0L
            while (true) {
                delay(RETRY_MS); since += RETRY_MS
                val failing = app.store.status.value.let { it == SyncStatus.OFFLINE || it == SyncStatus.ERROR }
                if (failing || since >= PULL_MS) { since = 0; app.session.sync() }
            }
        }
    }
}

private const val RETRY_MS = 20_000L
private const val PULL_MS = 60_000L
