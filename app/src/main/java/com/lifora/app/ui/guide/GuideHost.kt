package com.lifora.app.ui.guide

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lifora.app.domain.Guide
import com.lifora.app.domain.Sample
import com.lifora.app.model.State
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.sheets.QuickAddPanel
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private const val STEPS = 4

/** Opens the guide on request (Settings > Show guide), like the web's `lifora:guide` event. */
object GuideLauncher {
    internal var asked by mutableStateOf(false)
    internal var hidden by mutableStateOf(false)
    fun open() { hidden = false; asked = true }
}

/**
 * The first-run guide (Guide.tsx). Call once among the global sheets: it shows itself when the web would
 * (`Guide.shouldShowGuide`, not finished) or when [GuideLauncher.open] was called, and draws nothing otherwise.
 */
@Composable
fun GuideHost() {
    val app = LocalApp.current
    val state = appState()
    val ready by app.store.ready.collectAsState()
    LaunchedEffect(app.user.id) { GuideLauncher.hidden = false; GuideLauncher.asked = false }
    val show = ready && !GuideLauncher.hidden && (GuideLauncher.asked || Guide.shouldShowGuide(state)) && state.settings.guideDone != true
    if (show) GuideSheet(onClose = { GuideLauncher.hidden = true; GuideLauncher.asked = false })
}

private fun count(s: State) = s.tasks.size + s.assets.size + s.subscriptions.size + s.incomes.size + s.manualExpenses.size

/** The guide itself, drawn from the saved step (`settings.guideStep`). Shown by [GuideHost]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GuideSheet(onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val step = (state.settings.guideStep ?: 0).coerceIn(0, STEPS - 1)
    fun go(n: Int) = app.update { it.copy(settings = it.settings.copy(guideStep = n.coerceIn(0, STEPS - 1))) }
    fun finish() { app.update { it.copy(settings = it.settings.copy(guideDone = true)) }; onClose() }
    fun trySample() {
        val sample = Sample.sampleState()
        app.update { sample.copy(settings = sample.settings.copy(guideDone = false, guideStep = 1)) }
    }
    // back steps through the guide before closing it
    val back = { if (step > 0) go(step - 1) else onClose() }

    val sheet: @Composable () -> Unit = {
        val cfg = LocalConfiguration.current
        val maxH = minOf(cfg.screenHeightDp * 0.92f, 560f).dp
        com.lifora.app.ui.components.GlassPanel(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = maxH),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = if (cfg.screenWidthDp >= 600) 28.dp else 0.dp, bottomEnd = if (cfg.screenWidthDp >= 600) 28.dp else 0.dp),
        ) {
            Column(Modifier.navigationBarsPadding().padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Row(Modifier.fillMaxWidth().heightIn(min = Space.tap), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "Step ${step + 1} of $STEPS" },
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (i in 0 until STEPS) Box(
                            Modifier.size(width = if (i == step) 22.dp else 8.dp, height = 8.dp).clip(CircleShape)
                                .background(if (i == step) Lc.accent else if (i < step) Lc.muted else Lc.line2),
                        )
                    }
                    GhostButton("Skip", { finish() })
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    when (step) {
                        0 -> {
                            Heading("Welcome to Lifora")
                            Text("Tasks, bills, habits, money and renewals in one place. Lifora reminds you before things are due.", style = MaterialTheme.typography.bodyLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
                                if (Guide.isEmptyAccount(state)) SecondaryButton("Try with sample data", { trySample() })
                                PrimaryButton("Start fresh", { go(1) })
                            }
                        }
                        1 -> Areas()
                        2 -> First(onNext = { go(3) })
                        else -> Reminders()
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (step > 0) SecondaryButton("Back", { go(step - 1) })
                    Spacer(Modifier.weight(1f))
                    if (step == STEPS - 1) PrimaryButton("Done", { finish() }) else if (step > 0) PrimaryButton("Next", { go(step + 1) })
                }
            }
        }
    }

    if (LocalInlineSheets.current) {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)).statusBarsPadding(), contentAlignment = if (LocalConfiguration.current.screenWidthDp >= 600) Alignment.Center else Alignment.BottomCenter) { sheet() }
    } else {
        Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)) {
            com.lifora.app.ui.components.BlurBehind()
            Box(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentAlignment = if (LocalConfiguration.current.screenWidthDp >= 600) Alignment.Center else Alignment.BottomCenter) { sheet() }
        }
    }
    BackHandler(enabled = LocalInlineSheets.current && step > 0) { go(step - 1) }
}

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })

/** Step 1: what to keep track of (checkbox cards; saved in `settings.areas`). */
@Composable
private fun ColumnScope.Areas() {
    val app = LocalApp.current
    val on = appState().settings.areas ?: emptyList()
    fun toggle(id: String) = app.update { s ->
        val a = s.settings.areas ?: emptyList()
        s.copy(settings = s.settings.copy(areas = if (id in a) a - id else a + id))
    }
    Heading("What do you want to keep track of?")
    Text("Pick any. Nothing is hidden, you can use everything later.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        for (a in Guide.AREAS) {
            val sel = a.id in on
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) Lc.panel3 else Lc.panel2)
                    .then(if (sel) Modifier.border(1.dp, Lc.accent, RoundedCornerShape(12.dp)) else Modifier)
                    .clickable(role = Role.Checkbox) { toggle(a.id) }
                    .semantics(mergeDescendants = true) { selected = sel; stateDescription = if (sel) "Selected" else "Not selected" }
                    .padding(horizontal = Space.md, vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Box(
                    Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(if (sel) Color(0xFF8C9BFF) else Color.Transparent)
                        .border(1.5.dp, if (sel) Color(0xFF8C9BFF) else Color(0xFF4A4A52), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) { if (sel) Icon(Icons.Outlined.Check, null, tint = Color(0xFF0E0E10), modifier = Modifier.size(16.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(a.label, style = MaterialTheme.typography.labelLarge)
                    Text(a.hint, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
            }
        }
    }
}

/** Step 2: add the first thing; moves on by itself once the number of items grows. */
@Composable
private fun ColumnScope.First(onNext: () -> Unit) {
    val state = appState()
    val base = remember { count(state) }
    val n = count(state)
    LaunchedEffect(n) { if (n > base) onNext() }
    Heading("Add your first thing")
    Text("Type it in plain words and press Enter. Try: Pay rent 15k on 5th every month, or Gym 6am daily", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    QuickAddPanel(compact = true)
    GhostButton("Skip this", onNext)
}

/** Step 3: reminders. On the phone this asks for the notification permission instead of the browser's. */
@Composable
private fun ColumnScope.Reminders() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(NotificationManagerCompat.from(ctx).areNotificationsEnabled()) }
    var blocked by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { on = NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        on = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        blocked = !ok && !on
    }
    fun openSettings() = ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    Heading("Get reminders")
    Text("Lifora can nudge you on this device before a bill, renewal or task is due, even when the app is closed.", style = MaterialTheme.typography.bodyLarge)
    if (on) Text("Reminders are on for this device.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    else FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
        PrimaryButton("Turn on reminders", {
            if (Build.VERSION.SDK_INT >= 33 && !blocked) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else openSettings()
        }, icon = Icons.Outlined.Notifications)
        if (blocked) Text("Blocked on this device. Allow notifications for Lifora in the phone settings.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    }
}
