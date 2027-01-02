package com.lifora.app.notify

import com.lifora.app.domain.APP
import com.lifora.app.platform.DEVICE
import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lifora.app.ui.components.ExplainDialog
import com.lifora.app.ui.shell.LocalApp

/** Wording shared by the Settings section, the first-run guide and screenshots (web: NotifySettings, lib/device.ts). */
object NotifyTexts {
    const val EXPLAIN_TITLE = "Turn on alerts for this device?"
    val EXPLAIN_BODY get() = (if (com.lifora.app.domain.Edition.money) "Reminders, the morning brief and bill alerts" else "Reminders and the morning brief") + ", even when $APP is closed. Your $DEVICE asks once next: choose Allow."
    val BLOCKED get() = "Notifications are blocked. Allow them for $APP in your $DEVICE's settings."
    const val HOW_TITLE = "Allow notifications"
    val HOW_BODY get() = "Open $APP's notification settings on your $DEVICE, turn notifications on, then come back and turn alerts on."
    const val ON = "Notifications are on for this device"
    const val OFF = "Notifications off for this device"
    const val TEST_SENT = "Test sent. It should arrive in a few seconds."
    const val TEST_FAILED = "Could not send. Turn notifications on first."
}

/** The web's pushState(): on, off, denied (blocked). "unsupported" never happens on a phone. */
enum class AlertState { ON, OFF, DENIED }

fun alertState(context: Context): AlertState {
    val log = ReminderLog(context)
    val system = Notifier.allowed(context)
    return when {
        system && log.enabled -> AlertState.ON
        !system && (Build.VERSION.SDK_INT < 33 || log.asked) -> AlertState.DENIED
        else -> AlertState.OFF
    }
}

/**
 * Turning alerts on and off for this phone (web: enablePush / disablePush). Android 13 and newer first need the person's
 * "Allow" on the system box, which is explained in the app's own box first. Draw [Host] once wherever this is used.
 */
@Stable
class NotifyAccess internal constructor(private val context: Context, private val toast: (String) -> Unit, private val launch: () -> Unit) {
    var state by mutableStateOf(alertState(context))
        private set

    /** The explanation box is showing. */
    var explaining by mutableStateOf(false)
        private set
    var howToAllow by mutableStateOf(false)
        private set

    fun refresh() { state = alertState(context) }

    /** "Turn on": explain, then ask the system when the permission is still missing. */
    fun turnOn() {
        refresh()
        when {
            state == AlertState.DENIED -> howToAllow = true
            Build.VERSION.SDK_INT >= 33 && !Notifier.allowed(context) -> explaining = true
            else -> enable()
        }
    }

    internal fun continueAfterExplain() { explaining = false; ReminderLog(context).asked = true; launch() }
    internal fun cancelExplain() { explaining = false }
    internal fun closeHow() { howToAllow = false }

    internal fun onPermissionResult(granted: Boolean) {
        if (granted) enable() else { refresh(); toast(NotifyTexts.BLOCKED) }
    }

    private fun enable() {
        ReminderLog(context).enabled = true
        Notifier.createChannels(context)
        NotifyRuntime.rescheduleNow(context)
        refresh()
        toast(NotifyTexts.ON)
    }

    fun turnOff() {
        ReminderLog(context).enabled = false
        NotifyRuntime.rescheduleNow(context)
        refresh()
        toast(NotifyTexts.OFF)
    }

    fun sendTest() {
        if (!Notifier.allowed(context)) { toast(NotifyTexts.TEST_FAILED); return }
        Notifier.showTest(context)
        toast(NotifyTexts.TEST_SENT)
    }

    /** Opens the phone's own notification settings for Lifora. */
    fun openSystemSettings() {
        closeHow()
        val i = if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** The boxes this flow shows. */
    @Composable
    fun Host() {
        if (explaining) ExplainDialog(NotifyTexts.EXPLAIN_TITLE, NotifyTexts.EXPLAIN_BODY, "Continue", "Not now", ::continueAfterExplain, ::cancelExplain)
        if (howToAllow) ExplainDialog(NotifyTexts.HOW_TITLE, NotifyTexts.HOW_BODY, "Open settings", "Not now", ::openSystemSettings, ::closeHow)
    }
}

@Composable
fun rememberNotifyAccess(): NotifyAccess {
    val app = LocalApp.current
    val context = LocalContext.current
    val holder = remember { arrayOfNulls<NotifyAccess>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { holder[0]?.onPermissionResult(it) }
    val access = remember {
        NotifyAccess(context.applicationContext, { app.toast(it) }) {
            if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else holder[0]?.onPermissionResult(true)
        }.also { holder[0] = it }
    }
    // the person may have changed it in the phone's settings meanwhile
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { access.refresh() }
    return access
}
