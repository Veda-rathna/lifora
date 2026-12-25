package com.lifora.app.ui.guide

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lifora.app.notify.SystemNotes
import com.lifora.app.platform.PlatformContext
import com.lifora.app.ui.theme.Lc

internal fun remindersAllowed(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext): Boolean = SystemNotes.possible

/** Step 3: reminders. A computer shows them only while Lifora runs, so that is what this says. */
@Composable
internal fun ColumnScope.GuideReminders(on: Boolean, @Suppress("UNUSED_PARAMETER") onChange: (Boolean) -> Unit) {
    Heading("Get reminders")
    Text("A nudge on this computer before a bill, renewal or task is due.", style = MaterialTheme.typography.bodyLarge)
    Text(
        if (on) "They come while Lifora is running. It keeps running " + (if (com.lifora.app.platform.IS_MAC) "in the Dock" else "in the tray") + " when you close its window; Settings, Window and shortcuts has the choices." else "This computer cannot show notifications from Lifora. Your phone still does.",
        style = MaterialTheme.typography.bodyMedium, color = Lc.muted,
    )
}

@Composable
internal fun GuideWindow(onBack: () -> Unit, sheet: @Composable () -> Unit) =
    Dialog(onBack, DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) { androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) { sheet() }; com.lifora.app.ui.components.BlurBehind() }
