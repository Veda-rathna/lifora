package com.lifora.app.ui.guide

import com.lifora.app.platform.platformContext
import com.lifora.app.platform.BackHandler
import com.lifora.app.platform.screen
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.settings.CurrencyField
import com.lifora.app.domain.Guide
import com.lifora.app.domain.Sample
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.sheets.QuickAddPanel
import com.lifora.app.ui.theme.Corners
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
        val s = state.settings
        app.update { sample.copy(googleCalendars = it.googleCalendars, settings = sample.settings.copy(currency = s.currency, moneySign = s.moneySign, moneyPlace = s.moneyPlace, moneyNumbers = s.moneyNumbers, moneyDecimals = s.moneyDecimals, guideDone = false, guideStep = 1)) }
    }
    val ctx = platformContext
    var alertsOn by remember { mutableStateOf(remindersAllowed(ctx)) }
    // back steps through the guide before closing it
    val back = { if (step > 0) go(step - 1) else onClose() }

    val sheet: @Composable () -> Unit = {
        val cfg = screen()
        val maxH = minOf(cfg.screenHeightDp * 0.92f, 680f).dp
        com.lifora.app.ui.components.GlassPanel(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = maxH),
            shape = if (cfg.screenWidthDp >= 600) Corners.Window else Corners.Sheet,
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
                            Text("Tasks, bills, habits, money and renewals in one place, with a reminder before things are due.", style = MaterialTheme.typography.bodyLarge)
                            CurrencyField()
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
                                if (Guide.isEmptyAccount(state)) SecondaryButton("Try with sample data", { trySample() })
                                PrimaryButton("Start fresh", { go(1) })
                            }
                            if (Guide.isEmptyAccount(state)) Text("Sample data shows you a filled Lifora. You can remove it later in Settings, under Backup and export.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                        }
                        1 -> Areas()
                        2 -> First(onNext = { go(3) })
                        else -> GuideReminders(alertsOn, { alertsOn = it })
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (step > 0) SecondaryButton("Back", { go(step - 1) })
                    Spacer(Modifier.weight(1f))
                    // one white button per step: "Save" (step 2) and "Turn on reminders" (step 3) come first
                    if (step == STEPS - 1) { if (alertsOn) PrimaryButton("Done", { finish() }) else SecondaryButton("Done", { finish() }) }
                    else if (step == 2) SecondaryButton("Next", { go(3) }) else if (step > 0) PrimaryButton("Next", { go(step + 1) })
                }
            }
        }
    }

    if (LocalInlineSheets.current) {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)).statusBarsPadding(), contentAlignment = if (screen().screenWidthDp >= 600) Alignment.Center else Alignment.BottomCenter) { sheet() }
    } else {
        GuideWindow(back) { sheet() }
    }
    BackHandler(enabled = LocalInlineSheets.current && step > 0) { go(step - 1) }
}

@Composable
internal fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })

/** Step 1: what to keep track of (checkbox cards; saved in `settings.areas`). */
@Composable
private fun ColumnScope.Areas() {
    val app = LocalApp.current
    val on = appState().settings.areas ?: emptyList()
    fun toggle(id: String) = app.update { s ->
        val a = s.settings.areas ?: emptyList()
        s.copy(settings = s.settings.copy(areas = if (id in a) a - id else a + id))
    }
    Heading("What do you want to track?")
    Text("Home shows what you pick first. You can use everything, whatever you choose.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        for (a in Guide.AREAS) {
            val sel = a.id in on
            ListRow(
                a.label, Modifier.semantics { role = Role.Checkbox; selected = sel; stateDescription = if (sel) "Selected" else "Not selected" },
                meta = a.hint, onClick = { toggle(a.id) }, leading = { GlassCheck(sel) },
            )
        }
    }
}

/** Step 2: add the first thing; moves on by itself once the number of items grows. */
@Composable
private fun ColumnScope.First(onNext: () -> Unit) {
    val state = appState()
    val base = remember { Guide.entries(state) }
    val n = Guide.entries(state)
    LaunchedEffect(n) { if (n > base) onNext() }
    Heading("Add your first thing")
    Text("Type it in plain words, like Gym 6am daily.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    QuickAddPanel(compact = true)
}
