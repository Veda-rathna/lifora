package com.lifora.app.notify

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.shell.LocalApp

/** On, off, or not possible on this computer. */
enum class AlertState { ON, OFF, DENIED }

/** Turning alerts on and off for this computer. There is no permission to ask for: Windows and Linux have their own switch for each program. */
@Stable
class NotifyAccess internal constructor(context: PlatformContext, private val toast: (String) -> Unit) {
    private val log = ReminderLog(context)
    private fun look() = if (!SystemNotes.possible) AlertState.DENIED else if (log.enabled) AlertState.ON else AlertState.OFF
    var state by mutableStateOf(look())
        private set

    fun turnOn() {
        log.enabled = true; state = look()
        toast(if (state == AlertState.DENIED) "This computer has no way to show notifications from Lifora." else "Notifications are on for this device")
    }
    fun turnOff() { log.enabled = false; state = look(); toast("Notifications off for this device") }
    fun sendTest() { toast(if (SystemNotes.show(com.lifora.app.platform.APP_NAME, "Notifications are working on this device.")) "Test sent" else "Could not send") }

    @Composable
    fun Host() = Unit
}

@Composable
fun rememberNotifyAccess(): NotifyAccess {
    val app = LocalApp.current
    val context = platformContext
    return remember { NotifyAccess(context) { app.toast(it) } }
}
