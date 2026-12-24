package com.lifora.app.ui.settings

import androidx.compose.runtime.Composable
import com.lifora.app.platform.Unlocker
import com.lifora.app.ui.shell.DeviceUnlock
import com.lifora.app.ui.shell.LocalApp
import kotlinx.coroutines.launch

/** When the lock closes; the window of a computer stays open, so the time counts from the last key or mouse movement in it. */
internal val LOCK_AFTER = listOf("0" to "When closed", "5" to "After 5 minutes", "15" to "After 15 minutes", "60" to "After 1 hour")
internal const val LOCK_AFTER_WHAT = "When the window is closed or minimised, or when nobody used Lifora for this long"

/** The PIN of the lock. */
@Composable
internal fun LockRows(unlock: DeviceUnlock) {
    val app = LocalApp.current
    val u = unlock as? Unlocker ?: return
    ActionRow(if (u.hasPin) "Change the PIN" else "Set a PIN", { app.scope.launch { if ((!u.ready || u.ask("Change the PIN")) && u.newPin()) app.toast("PIN saved") } })
}
