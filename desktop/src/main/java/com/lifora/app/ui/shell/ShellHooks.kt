package com.lifora.app.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import com.lifora.app.data.SyncStatus
import com.lifora.app.ui.login.rememberGoogleConnect
import com.lifora.app.ui.login.rememberSharedAccess
import kotlinx.coroutines.delay

/**
 * Background work while Lifora runs, with its window open or closed: watch the connection, keep the data in step with Google Drive (when the connection
 * returns and every minute; 20 seconds after something failed), and connect Drive when a page asks. Draws nothing but the "continue in your browser" box.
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
    LaunchedEffect(app) {
        app.session.sync()
        var since = 0L
        while (true) {
            delay(RETRY_MS); since += RETRY_MS
            val failing = app.store.status.value.let { it == SyncStatus.OFFLINE || it == SyncStatus.ERROR }
            if (failing || since >= PULL_MS) { since = 0; app.session.sync() }
        }
    }
}

private const val RETRY_MS = 20_000L
private const val PULL_MS = 60_000L
