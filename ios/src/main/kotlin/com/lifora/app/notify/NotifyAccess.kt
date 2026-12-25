package com.lifora.app.notify

import com.lifora.app.platform.DEVICE
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.openSettings
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.components.ExplainDialog
import com.lifora.app.ui.shell.LocalApp

/** On, off, or blocked in the iPhone's Settings. */
enum class AlertState { ON, OFF, DENIED }

/** Turning alerts on and off for this phone. The iPhone asks once; after a "no" only its Settings can change it. Draw [Host] once wherever this is used. */
@Stable
class NotifyAccess internal constructor(context: PlatformContext, private val toast: (String) -> Unit) {
    private val log = ReminderLog(context)
    private var enabled by mutableStateOf(log.enabled)
    val state: AlertState get() = if (PhoneNotes.denied) AlertState.DENIED else if (enabled && PhoneNotes.allowed) AlertState.ON else AlertState.OFF
    private var explaining by mutableStateOf(false)
    private var howToAllow by mutableStateOf(false)

    fun turnOn() { if (PhoneNotes.denied) howToAllow = true else if (PhoneNotes.allowed) enable() else explaining = true }
    private fun enable() { log.enabled = true; enabled = true; PhoneNotes.planNow(); toast("Notifications are on for this device") }
    fun turnOff() { log.enabled = false; enabled = false; PhoneNotes.planNow(); toast("Notifications off for this device") }
    fun sendTest() { PhoneNotes.show("Lifora", "Notifications are working on this device."); toast("Test sent. It should arrive in a few seconds.") }

    @Composable
    fun Host() {
        if (explaining) ExplainDialog(
            "Turn on alerts for this device?", "Reminders, the morning brief and bill alerts, even when Lifora is closed. Your $DEVICE asks once next: choose Allow.", "Continue", "Not now",
            { explaining = false; PhoneNotes.ask { ok -> if (ok) enable() else toast("Notifications are blocked. Allow them for Lifora in your $DEVICE's settings.") } }, { explaining = false },
        )
        if (howToAllow) ExplainDialog(
            "Allow notifications", "Open Lifora's page in your $DEVICE's settings, turn notifications on, then come back and turn alerts on.", "Open settings", "Not now",
            { howToAllow = false; openSettings() }, { howToAllow = false },
        )
    }
}

@Composable
fun rememberNotifyAccess(): NotifyAccess {
    val app = LocalApp.current
    val context = platformContext
    // the person may have changed it in the phone's settings meanwhile
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { PhoneNotes.look() }
    return remember { NotifyAccess(context) { app.toast(it) } }
}
