package com.lifora.app.ui.shell

import com.lifora.app.domain.APP
import com.lifora.app.platform.DEVICE
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lifora.app.data.SyncStatus
import com.lifora.app.launchInbox
import com.lifora.app.ui.login.rememberGoogleConnect
import com.lifora.app.ui.login.rememberSharedAccess
import com.lifora.app.notify.AutoSync
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    val google = rememberGoogleConnect(app.session) { e -> app.connected(e) }
    app.connectGoogle = { calendar -> google.start(app.user.email.ifEmpty { null }, calendar) }
    LaunchedEffect(google.busy) { app.connecting = google.busy }

    app.askShared = rememberSharedAccess(app.session, app::shared)
    com.lifora.app.ui.together.TogetherHooks()

    // the first start after the update from the old, account-based Lifora
    LaunchedEffect(app) {
        if (!app.session.justMoved) return@LaunchedEffect
        val yes = app.ask(
            "Your data is now on this $DEVICE", "$APP no longer uses a $APP account or the website. Connect your Google Drive to keep a safe copy there and to use $APP on another device.",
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

/** Android's back button walks the screen history; at its start the first press warns, a second one within 2 seconds closes the app. */
@Composable
fun LeaveOnBack(app: AppController, atStart: Boolean) {
    val activity = LocalContext.current as? Activity
    var armed by remember { mutableLongStateOf(0L) }
    BackHandler(enabled = atStart) {
        if (System.currentTimeMillis() < armed) activity?.finish()
        else { armed = System.currentTimeMillis() + 2000; app.toast("Press back again to close $APP") }
    }
}

private const val RETRY_MS = 20_000L
private const val PULL_MS = 60_000L
