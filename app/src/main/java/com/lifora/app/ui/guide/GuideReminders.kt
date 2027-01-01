package com.lifora.app.ui.guide

import com.lifora.app.domain.APP
import com.lifora.app.platform.DEVICE
import android.content.Context
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Step 3: reminders. On the phone this asks for the notification permission instead of the browser's. */
@Composable
internal fun ColumnScope.GuideReminders(on: Boolean, onChange: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    var blocked by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { onChange(NotificationManagerCompat.from(ctx).areNotificationsEnabled()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val now = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        onChange(now)
        blocked = !ok && !now
    }
    fun openSettings() = ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    Heading("Get reminders")
    Text("A nudge on this device before a bill, renewal or task is due.", style = MaterialTheme.typography.bodyLarge)
    if (on) Text("Reminders are on for this device.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    else FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
        PrimaryButton("Turn on reminders", {
            if (Build.VERSION.SDK_INT >= 33 && !blocked) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else openSettings()
        }, icon = Icons.Outlined.Notifications)
        if (blocked) Text("Blocked on this device. Allow notifications for $APP in the $DEVICE settings.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    }
}

/** True when the system lets Lifora show reminders. */
internal fun remindersAllowed(ctx: Context): Boolean = NotificationManagerCompat.from(ctx).areNotificationsEnabled()

/** The window the guide sits in: at the bottom on phones, centred on wide screens. */
@Composable
internal fun GuideWindow(onBack: () -> Unit, sheet: @Composable () -> Unit) =
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)) {
        com.lifora.app.ui.components.BlurBehind()
        Box(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentAlignment = if (LocalConfiguration.current.screenWidthDp >= 600) Alignment.Center else Alignment.BottomCenter) { com.lifora.app.ui.theme.SameSize(sheet) }
    }
