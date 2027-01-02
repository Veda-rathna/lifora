package com.lifora.app.ui.shell

import com.lifora.app.domain.APP
import com.lifora.app.platform.DEVICE
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.lifora.app.data.Session
import com.lifora.app.platform.rememberUnlock
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.theme.Lc
import kotlinx.coroutines.launch

/** Only the window of a computer has a bar of its own. */
@Composable
internal fun BoxScope.LockBar() = Unit

/** What opens the lock page on a phone: its own fingerprint, face or screen lock, asked for at once and again by the button. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun LockKeys(session: Session) {
    val unlock = rememberUnlock()
    val scope = rememberCoroutineScope()
    val life = LocalLifecycleOwner.current.lifecycle
    var busy by remember { mutableStateOf(false) }
    suspend fun ask() {
        if (busy || !unlock.ready) return
        busy = true
        try { if (unlock.ask("Unlock $APP")) AppLock.open() } finally { busy = false }
    }
    LaunchedEffect(AppLock.asks) { life.withResumed { }; ask() }
    if (unlock.ready) PrimaryButton("Unlock", { scope.launch { ask() } }, Modifier.fillMaxWidth())
    else {
        // only who knows the screen lock can take it off, so nobody is kept out for it
        Text("This $DEVICE has no screen lock any more, so there is nothing to ask for.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted, textAlign = TextAlign.Center)
        PrimaryButton("Open $APP", { AppLock.open() }, Modifier.fillMaxWidth())
    }
}
