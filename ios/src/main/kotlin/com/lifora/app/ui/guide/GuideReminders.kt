@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lifora.app.ui.guide

import com.lifora.app.platform.DEVICE
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lifora.app.notify.PhoneNotes
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.openSettings
import com.lifora.app.platform.screen
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.theme.Lc

/** True when the iPhone lets Lifora show reminders. */
internal fun remindersAllowed(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext): Boolean = PhoneNotes.allowed

/** Step 3: reminders. Asks the iPhone for the permission. */
@Composable
internal fun ColumnScope.GuideReminders(on: Boolean, onChange: (Boolean) -> Unit) {
    LaunchedEffect(PhoneNotes.allowed) { onChange(PhoneNotes.allowed) }
    Heading("Get reminders")
    Text("A nudge on this device before a bill, renewal or task is due.", style = MaterialTheme.typography.bodyLarge)
    if (on) Text("Reminders are on for this device.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    else PrimaryButton("Turn on reminders", { if (PhoneNotes.denied) openSettings() else PhoneNotes.ask { } }, icon = Icons.Outlined.Notifications)
    if (!on && PhoneNotes.denied) Text("Blocked on this device. Allow notifications for Lifora in the $DEVICE settings.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
}

/** The window the guide sits in: at the bottom on phones, centred on wide screens. */
@Composable
internal fun GuideWindow(onBack: () -> Unit, sheet: @Composable () -> Unit) =
    Dialog(onBack, DialogProperties(usePlatformDefaultWidth = false, usePlatformInsets = false, useSoftwareKeyboardInset = false, dismissOnClickOutside = false)) {
        com.lifora.app.ui.components.BlurBehind()
        Box(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentAlignment = if (screen().screenWidthDp >= 600) Alignment.Center else Alignment.BottomCenter) { com.lifora.app.ui.theme.SameSize(sheet) }
    }
