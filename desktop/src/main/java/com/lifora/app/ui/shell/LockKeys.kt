package com.lifora.app.ui.shell

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import com.lifora.app.data.Session
import com.lifora.app.domain.Offline
import com.lifora.app.platform.Pin
import com.lifora.app.platform.PinEntry
import com.lifora.app.platform.SystemUnlock
import com.lifora.app.platform.Zoom
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassAsk
import com.lifora.app.ui.components.SecondaryButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.AWTEvent
import java.awt.Toolkit
import java.awt.event.AWTEventListener

/** What opens the lock page on a computer: Lifora's PIN, and Windows Hello or Touch ID where there is one, which is asked for at once when the window is in front. */
@Composable
internal fun LockKeys(session: Session) {
    val ctx = platformContext
    val prefs = remember(ctx) { UiPrefs(ctx) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var forgot by remember { mutableStateOf(false) }
    val front = LocalWindowInfo.current.isWindowFocused
    fun ask() {
        if (busy) return
        busy = true
        scope.launch { try { if (SystemUnlock.ask("Unlock Lifora")) AppLock.open() } finally { busy = false } }
    }
    LaunchedEffect(Unit) { SystemUnlock.look() }
    var asked by remember { mutableStateOf(0) }
    LaunchedEffect(AppLock.asks, SystemUnlock.name, front) { if (front && SystemUnlock.name != null && asked != AppLock.asks) { asked = AppLock.asks; ask() } }

    PinEntry(prefs, "Unlock", wide = true) { AppLock.open() }
    SystemUnlock.name?.let { n -> SecondaryButton("Use $n", ::ask, Modifier.fillMaxWidth(), enabled = !busy) }
    GhostButton("Forgot PIN?", { forgot = true })
    if (forgot) Forgot(session, prefs) { forgot = false }
}

/** The lock page hides the whole window, so it has the window's own buttons once more. */
@Composable
internal fun BoxScope.LockBar() {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density * 100f / Zoom.percent, d.fontScale)) { WindowBar(Modifier.align(Alignment.TopCenter)) }
}

/** Nobody can tell a forgotten PIN, so Lifora starts anew on this computer; what is in Google Drive comes back with the sign-in. */
@Composable
private fun Forgot(session: Session, prefs: UiPrefs, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val auth = session.auth.value as? Session.Auth.SignedIn
    val drive = auth?.user?.email.orEmpty().isNotEmpty()
    fun anew(force: Boolean) = scope.launch { if (session.signOut(force)) { Pin.clear(prefs); AppLock.clear(prefs) } }
    if (drive) {
        val left = auth?.store?.pending?.value ?: 0
        GlassAsk("Sign out of Lifora?", "Lifora is removed from this computer. Everything in your Google Drive stays; sign in again to get it back, then set a new PIN." + if (left > 0) " " + Offline.lostChangesBody(left) else "",
            "Sign out", "Cancel", danger = true, { onClose(); anew(true) }, onClose)
    } else GlassAsk("Erase Lifora on this computer?", "Your data is on this computer only, so without the PIN it cannot be opened. Lifora can only start again empty. This cannot be undone.",
        "Erase everything", "Cancel", danger = true, { onClose(); anew(true) }, onClose)
}

/** Tells [AppLock] when the window is used, and when it is closed or minimised ([shown] false). */
@Composable
fun LockWatch(window: java.awt.Window, shown: Boolean) {
    LaunchedEffect(shown) { if (!shown) AppLock.left() else AppLock.look() }
    DisposableEffect(window) {
        val l = AWTEventListener { AppLock.used() }
        Toolkit.getDefaultToolkit().addAWTEventListener(l, AWTEvent.KEY_EVENT_MASK or AWTEvent.MOUSE_EVENT_MASK or AWTEvent.MOUSE_MOTION_EVENT_MASK or AWTEvent.MOUSE_WHEEL_EVENT_MASK)
        onDispose { Toolkit.getDefaultToolkit().removeAWTEventListener(l) }
    }
    LaunchedEffect(Unit) { AppLock.used(); while (true) { delay(5_000); AppLock.look() } }
}
