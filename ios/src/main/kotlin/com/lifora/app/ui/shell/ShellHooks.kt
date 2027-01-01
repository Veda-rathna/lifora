package com.lifora.app.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lifora.app.data.SyncStatus
import com.lifora.app.notify.PhoneNotes
import com.lifora.app.ui.login.rememberGoogleConnect
import com.lifora.app.ui.login.rememberSharedAccess
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid

/**
 * Background work while the app is open: watch the connection, keep the data in step with Google Drive (when the connection returns, when the app
 * comes back, and every minute), and connect Drive when a screen asks. Draws nothing.
 */
@Composable
fun ShellHooks() {
    val app = LocalApp.current
    DisposableEffect(app) { app.net.start(); onDispose { app.net.stop() } }

    val google = rememberGoogleConnect(app.session) { e -> app.connected(e) }
    app.connectGoogle = { calendar -> google.start(app.user.email.ifEmpty { null }, calendar) }
    LaunchedEffect(google.busy) { app.connecting = google.busy }

    app.askShared = rememberSharedAccess(app.session, app::shared)
    com.lifora.app.ui.together.TogetherHooks()

    LaunchedEffect(app) { app.net.backOnline.collect { app.session.sync() } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { PhoneNotes.look { PhoneNotes.planNow() }; app.scope.launch { app.session.sync() } }
    // what was changed just before leaving is still sent: the iPhone gives about half a minute for that when asked
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        app.session.finishWriting()
        if (app.user.email.isEmpty() || (app.store.pending.value == 0 && app.session.files.waiting.value.isEmpty())) return@LifecycleEventEffect
        val phone = UIApplication.sharedApplication
        var task = UIBackgroundTaskInvalid
        fun end() { if (task != UIBackgroundTaskInvalid) { phone.endBackgroundTask(task); task = UIBackgroundTaskInvalid } }
        task = phone.beginBackgroundTaskWithExpirationHandler { end() }
        app.scope.launch { try { app.session.sync() } finally { end() } }
    }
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

/** An iPhone has no back button and no way for an app to close itself. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun LeaveOnBack(app: AppController, atStart: Boolean) = Unit

private const val RETRY_MS = 20_000L
private const val PULL_MS = 60_000L
