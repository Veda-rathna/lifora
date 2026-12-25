package com.lifora.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lifora.app.assist.AssistError
import com.lifora.app.assist.Assistant
import com.lifora.app.assist.Assistants
import com.lifora.app.assist.Did
import com.lifora.app.assist.canUndo
import com.lifora.app.domain.Dates
import com.lifora.app.platform.openOutside
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassDialog
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** Settings > AI assistants: connect one, what it may use, and everything it did with a way back ([Assistants]). */
@Composable
internal fun AssistantSettings() {
    val app = LocalApp.current
    val dir = platformContext.filesDir
    val apps = remember(dir) { Assistants.apps(dir) }
    var last by remember { mutableStateOf<Assistant?>(null) }

    fun connect(a: Assistant) {
        if (!apps.possible) { app.toast("Install Lifora first. This copy runs without being installed."); return }
        try { apps.connect(a, Assistants.newKey(a)); last = a } catch (e: AssistError) { Assistants.drop(a); app.toast(e.message.orEmpty()) }
        if (last == Assistant.CLAUDE) openOutside(apps.claudeFile.absolutePath)
    }
    fun remove(a: Assistant) = app.scope.launch {
        if (!app.ask("Remove ${a.label}?", "It can no longer use Lifora. What it did stays, and you can still undo it.", ok = "Remove")) return@launch
        Assistants.drop(a)
        try { apps.remove(a) } catch (e: Exception) { app.toast("${a.label} cannot use Lifora any more. Its own settings still name Lifora; you can delete that there.") }
    }

    SCard { SwitchRow("Let AI assistants use Lifora", Assistants.on, { Assistants.turn(it) }, desc = if (Assistants.on) "Off stops all of them at once" else "Off. No assistant can see or change anything.") }
    SNote("What an assistant reads here goes to the company that makes it, through your own account there. Lifora must be running on this computer, its window may be closed.")

    SHead("Connect")
    SCard {
        for (a in Assistant.entries) {
            val link = Assistants.links[a]
            SRow(a.label, desc = if (link == null) a.about else "Connected " + Dates.nice(Assistants.day(link.since).toString()) + if (link.used == null) ", not used yet" else ", last used ${time(link.used)}") {
                if (link == null) PrimaryButton("Connect", { connect(a) }) else SecondaryButton("Remove", { remove(a) })
            }
        }
    }

    val may = Assistants.allowed
    SHead("What they may use")
    SCard {
        SwitchRow("Tasks and habits", may.tasks, { Assistants.allow(may.copy(tasks = it)) }, desc = "See, add, change and tick off, with your calendar and goals")
        SwitchRow("Add money entries", may.addMoney, { Assistants.allow(may.copy(addMoney = it)) }, desc = "Expenses, income and money received")
        SwitchRow("Read money", may.seeMoney, { Assistants.allow(may.copy(seeMoney = it)) }, desc = "Balances, entries, bills and debts, with renewals and things you own")
    }
    SNote("They can never delete anything, or see hidden items, files, document numbers and settings. While Lifora is locked they see nothing.")

    SHead("What they did")
    var all by remember { mutableStateOf(false) }
    val today = Assistants.day(System.currentTimeMillis())
    SCard {
        if (Assistants.log.isEmpty()) SBlock { Text("Nothing yet. Every look and every change will be listed here for 30 days.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
        val undo = Assistants.log.count { it.canUndo && Assistants.day(it.at) == today }
        if (undo > 1) SBlock { BtnRow { SecondaryButton("Undo all from today", { app.scope.launch { if (app.ask("Undo all $undo changes from today?", "What you changed yourself since then stays.", ok = "Undo all")) Assistants.undoToday() } }) } }
        for (d in if (all) Assistants.log.toList() else Assistants.log.take(FEW)) key(d.id) { Line(d) }
        if (Assistants.log.size > FEW) SBlock { BtnRow { SecondaryButton(if (all) "Show fewer" else "Show all ${Assistants.log.size}", { all = !all }) } }
    }
    last?.let { a -> LastStep(a, { last = null }, showFile = { openOutside(apps.claudeFile.parentFile.absolutePath) }) }
}

@Composable
private fun Line(d: Did) {
    val app = LocalApp.current
    val names = Assistants.words(d, app.state)
    val what = d.what.replaceFirstChar { it.lowercase() }
    SRow("${d.app?.label ?: d.who} $what", desc = listOfNotNull(names.ifEmpty { null }, time(d.at) + if (d.times > 1) ", ${d.times} times" else "", d.undone).joinToString("\n"),
        control = if (d.canUndo) ({ GhostButton("Undo", { Assistants.undo(d.id) }) }) else null)
}

/** What is left to do in the other app. */
@Composable
private fun LastStep(a: Assistant, onClose: () -> Unit, showFile: () -> Unit) = GlassDialog(onClose, Modifier.padding(Space.lg).widthIn(max = 440.dp)) {
    Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        CardTitle("One last step in ${if (a == Assistant.GEMINI) "Antigravity" else a.label}")
        for (t in when (a) {
            Assistant.CLAUDE -> listOf("Claude opens now and asks whether to install Lifora. Press Install.", "Nothing opened? In Claude, go to Settings, then Extensions, and drag the file Lifora.mcpb into it.")
            Assistant.CHATGPT -> listOf("Close the ChatGPT app and open it again. Lifora is then in its Settings, under MCP servers.", "ChatGPT asks you before it changes something.")
            Assistant.GEMINI -> listOf("Open Google Antigravity. If it is open already, close it and open it again. Lifora is then in its list of MCP servers.", "The Gemini app itself cannot use programs on a computer yet.")
        }) Text(t, style = MaterialTheme.typography.bodyMedium)
        Text("Then try: \"What is on my list in Lifora today?\"", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        BtnRow { PrimaryButton("Done", onClose); if (a == Assistant.CLAUDE) SecondaryButton("Show the file", showFile) }
    }
}

private fun time(at: Long): String = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).let { t ->
    "%02d:%02d".format(t.hour, t.minute).let(com.lifora.app.domain.ScheduleRules::niceTime).let { h -> if (t.toLocalDate() == Assistants.day(System.currentTimeMillis())) "today, $h" else "${Dates.nice(t.toLocalDate().toString())}, $h" }
}

private const val FEW = 8
