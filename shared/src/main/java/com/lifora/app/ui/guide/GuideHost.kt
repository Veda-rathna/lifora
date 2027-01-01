package com.lifora.app.ui.guide

import com.lifora.app.domain.Edition
import com.lifora.app.platform.platformContext
import com.lifora.app.platform.screen
import com.lifora.app.platform.IS_COMPUTER
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.settings.CurrencyField
import com.lifora.app.domain.Guide
import com.lifora.app.domain.Use
import com.lifora.app.domain.Uses
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.NOT_USED
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Asks what the person uses when an account is empty and nobody asked yet (`settings.guideDone`). A new installation has asked by then (ui/login/SetupPages.kt). Call it among the global sheets. */
@Composable
fun GuideHost() {
    val app = LocalApp.current
    val state = appState()
    val ready by app.store.ready.collectAsState()
    var hidden by remember(app.user.id) { mutableStateOf(false) }
    if (ready && !hidden && Guide.shouldShowGuide(state)) GuideSheet(onClose = { hidden = true })
    else if (ready) ReminderAsk()
}

/** The same choice as on the first start (ui/login/SetupPages.kt) in one box, for an account that is empty again: everything was erased, or it is another account. */
@Composable
internal fun GuideSheet(onClose: () -> Unit) {
    val app = LocalApp.current
    var picked by rememberSaveable { mutableStateOf(Use.entries.filter { it.first }.map { it.name }) }
    val uses = Use.entries.filter { it.name in picked }.toSet()
    GuideBox(onClose) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Heading("Choose your features")
            Text((if (Edition.money) "Expenses and Bills are always there." else "Home, Calendar and Tasks are always there.") + " Pick what else you need. The rest waits under \u201c$NOT_USED\u201d.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            for ((money, name) in listOf(false to "Pages", true to "In Money")) if (if (money) Use.MONEY in uses else !Edition.money) {
                if (!Edition.money) CardTitle(name)
                FeatureGrid(Use.entries.filter { it.inMoney == money }, uses) { u, on -> picked = if (on) picked + u.name else picked - u.name }
                if (money) CurrencyField()
            }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
            SecondaryButton("Try with sample data", { app.update(Guide::sample); onClose() })
            PrimaryButton("Start", { app.update { Guide.start(it, uses) }; onClose() })
        }
    }
}

/** The preference that says this new installation has not been asked about reminders yet. Written by ui/login/Setup.kt, so nobody who had Lifora before is asked. */
internal const val ASK_REMINDERS = "remind.ask"

/** Asks for the permission to remind, once, when there is something to be reminded of. Before that the question would make no sense to anybody. */
@Composable
private fun ReminderAsk() {
    val app = LocalApp.current
    val ctx = platformContext
    var open by remember(app.user.id) { mutableStateOf(!IS_COMPUTER && app.prefs.get(ASK_REMINDERS) != null) }
    if (!open) return
    var on by remember { mutableStateOf(remindersAllowed(ctx)) }
    val allowed = remember { on }
    fun close() { app.prefs.set(ASK_REMINDERS, null); open = false }
    val state = appState()
    if (allowed) { LaunchedEffect(Unit) { close() }; return }
    if (app.add != null || !remember(state) { Uses.dated(state) }) return
    GuideBox(::close) {
        GuideReminders(on, { on = it })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { if (on) PrimaryButton("Done", ::close) else GhostButton("Not now", ::close) }
    }
}

/** The box both questions stand in: at the bottom on a phone, in the middle where there is room. */
@Composable
private fun GuideBox(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val sheet: @Composable () -> Unit = {
        val cfg = screen()
        com.lifora.app.ui.components.GlassPanel(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = minOf(cfg.screenHeightDp * 0.92f, 680f).dp),
            shape = if (cfg.screenWidthDp >= 600) Corners.Window else Corners.Sheet,
        ) { Column(Modifier.navigationBarsPadding().padding(start = Space.lg, end = Space.lg, top = Space.xl, bottom = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md), content = content) }
    }
    if (LocalInlineSheets.current) Box(Modifier.fillMaxSize().background(Color(0x99000000)).statusBarsPadding(), contentAlignment = if (screen().screenWidthDp >= 600) Alignment.Center else Alignment.BottomCenter) { sheet() }
    else GuideWindow(onClose) { sheet() }
}

@Composable
internal fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
