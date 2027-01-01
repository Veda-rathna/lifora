package com.lifora.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.lifora.app.assist.AssistApps
import com.lifora.app.assist.AssistError
import com.lifora.app.assist.Assistant
import com.lifora.app.assist.Assistants
import com.lifora.app.assist.Did
import com.lifora.app.domain.Dates
import com.lifora.app.platform.openOutside
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassDialog
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** Settings > AI assistants: connect one, what it may use, and everything it did with a way back ([Assistants]). */
@Composable
internal fun AssistantSettings() {
    val app = LocalApp.current
    val dir = platformContext.filesDir
    val apps = remember(dir) { Assistants.apps(dir) }
    var step by remember { mutableStateOf<Step?>(null) }
    var busy by remember { mutableStateOf<Assistant?>(null) }

    fun connect(a: Assistant) {
        if (busy != null) return
        if (!apps.possible) { app.toast("Install Lifora first. This copy runs without being installed."); return }
        app.scope.launch {
            if (apps.found(a) == false) {
                if (app.ask("${a.app} is not on this computer", "Lifora did not find it. Install it and open it once, then press Connect again.", ok = "Get ${a.app}", cancel = "Not now")) openOutside(a.site)
                return@launch
            }
            if (a == Assistant.CLAUDE && !app.ask("Connect Claude?", "Lifora closes Claude and opens it again, connected. If Claude is working on something, let it finish first.", ok = "Connect")) return@launch
            busy = a
            try {
                val key = Assistants.newKey(a)
                step = Step(a, key, withContext(Dispatchers.IO) { apps.connect(a, key) })
            } catch (e: AssistError) { Assistants.drop(a); app.toast(e.message.orEmpty()) } finally { busy = null }
        }
    }
    fun remove(a: Assistant) = app.scope.launch {
        if (!app.ask("Remove ${a.label}?", "It can no longer use Lifora. What it did stays, and you can still undo it.", ok = "Remove")) return@launch
        Assistants.drop(a)
        if (a == Assistant.GROK) app.toast("Removed. You can also delete Lifora under Connect apps in Grok Bot.")
        try { apps.remove(a) } catch (e: Exception) { app.toast("${a.label} cannot use Lifora any more. Its own settings still name Lifora; you can delete that there.") }
    }

    val linked = Assistants.links.isNotEmpty()
    if (linked || Assistants.on) {
        SCard { SwitchRow("Let AI assistants use Lifora", Assistants.on, { Assistants.turn(it) }, desc = if (Assistants.on) "Off stops all of them at once" else "Off. No assistant can see or change anything.") }
        SHead("Your assistants")
    } else SCard { SBlock {
        CardTitle("Ask an assistant about your day")
        Text("Connect an AI app you already use on this computer. Then you can write there: \"What is on my list today?\" or \"Add a dentist visit on Friday at 4.\"", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    } }.also { SHead("Choose your assistant") }
    SCard {
        for (a in Assistant.entries) {
            val link = Assistants.links[a]
            SRow(a.label, desc = when { link == null -> a.about; link.used != null -> "Connected, last used ${time(link.used)}"; link.met -> "Connected"; else -> "One step left in ${a.app}" }) {
                if (link == null) PrimaryButton(if (busy == a) "Please wait" else "Connect", { connect(a) }, enabled = busy == null)
                else BtnRow { if (!link.met) SecondaryButton(if (busy == a) "Please wait" else "Continue", { connect(a) }, enabled = busy == null); SecondaryButton("Remove", { remove(a) }) }
            }
        }
    }
    SNote("What an assistant reads here goes to the company that makes it, through your own account there. Lifora must be running, but its window may be closed.")

    val may = Assistants.allowed
    SHead("What assistants may use")
    SCard {
        SwitchRow("Tasks and habits", may.tasks, { Assistants.allow(may.copy(tasks = it)) }, desc = "See, add, change and tick off, with your calendar, goals, bucket list and top lists")
        // what belongs to the first switch cannot be deleted without it
        if (may.tasks) SwitchRow("Delete", may.delete, { Assistants.allow(may.copy(delete = it)) }, desc = "Tasks, habits, goals and plans. You are asked before more than ${Assistants.FEW} go, and can put everything back")
        SwitchRow("Add money entries", may.addMoney, { Assistants.allow(may.copy(addMoney = it)) }, desc = "Expenses, income and money received, and rough costs on your bucket list")
        SwitchRow("Read money", may.seeMoney, { Assistants.allow(may.copy(seeMoney = it)) }, desc = "Balances, entries, bills and debts, with renewals, things you own and rough costs on your bucket list")
    }
    SNote("They can never delete for good or see hidden items, files, document numbers and settings. While Lifora is locked they see nothing.")

    BinCards()
    if (linked || Assistants.log.isNotEmpty()) History()
    step?.let { s -> LastStep(s, apps.program.orEmpty()) { step = null } }
}

/** Everything they looked at and changed, with a way back. */
@Composable
private fun History() {
    val app = LocalApp.current
    SHead("What they did")
    var all by remember { mutableStateOf(false) }
    val today = Assistants.day(System.currentTimeMillis())
    SCard {
        if (Assistants.log.isEmpty()) SBlock { Text("Nothing yet. Every look and every change will be listed here for 30 days.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
        val can = Assistants.undoable(appState())
        val undo = Assistants.log.count { it.id in can && Assistants.day(it.at) == today }
        if (undo > 1) SBlock { BtnRow { SecondaryButton("Undo all from today", { app.scope.launch { if (app.ask("Undo all $undo changes from today?", "What you changed yourself since then stays.", ok = "Undo all")) Assistants.undoToday() } }) } }
        for (d in if (all) Assistants.log.toList() else Assistants.log.take(FEW)) key(d.id) { Line(d, d.id in can) }
        if (Assistants.log.size > FEW) SBlock { BtnRow { SecondaryButton(if (all) "Show fewer" else "Show all ${Assistants.log.size}", { all = !all }) } }
    }
}

@Composable
private fun Line(d: Did, can: Boolean) {
    val app = LocalApp.current
    val names = Assistants.words(d, app.state)
    val what = d.what.replaceFirstChar { it.lowercase() }
    SRow("${d.app?.label ?: d.who} $what", desc = listOfNotNull(names.ifEmpty { null }, time(d.at) + if (d.times > 1) ", ${d.times} times" else "", d.undone).joinToString("\n"),
        control = if (!can) null else if (d.gone > Assistants.FEW) ({ GhostButton("Rewind", { rewind(app, d) }) }) else ({ GhostButton("Undo", { Assistants.undo(d.id) }) }))
}

/** Back to just before a large delete: also what assistants did after it, which may build on it. */
private fun rewind(app: AppController, d: Did) = app.scope.launch {
    val n = Assistants.since(d, app.state).size
    val more = if (n > 1) " The ${n - 1} ${if (n == 2) "change" else "changes"} assistants made after it ${if (n == 2) "is" else "are"} taken back too." else ""
    if (app.ask("Rewind to before this?", "The ${d.gone} deleted items come back.$more What you changed yourself stays.", ok = "Rewind")) Assistants.rewind(d.id)
}

/** What is left to do in the other app. Lifora does not keep the [key]. [opened]: Lifora has opened the app already. */
private class Step(val who: Assistant, val key: String, val opened: Boolean)

/** The last step, one line for each thing to do, and a sign that changes by itself once the assistant is there. */
@Composable
private fun LastStep(s: Step, program: String, onClose: () -> Unit) = GlassDialog(onClose, Modifier.padding(Space.lg).widthIn(max = 460.dp)) {
    val met = Assistants.links[s.who]?.met == true
    Column(Modifier.padding(Space.lg).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        CardTitle(if (met) "${s.who.label} is connected" else if (s.opened) "Opening ${s.who.app}" else "One last step in ${s.who.app}")
        if (!met) when (s.who) {
            Assistant.CLAUDE -> Steps(if (s.opened) listOf("Wait until Claude is open. This can take a minute.") else listOf("Close Claude completely. On Windows, also right-click its icon beside the clock and choose Quit.", "Open Claude again."))
            Assistant.CHATGPT -> Steps(listOf("Close ChatGPT completely. On Windows, also right-click its icon beside the clock and choose Quit.", "Open ChatGPT again and start a new chat."))
            Assistant.GEMINI -> Steps(listOf("Close Google Antigravity if it is open.", "Open it again. The Gemini app itself cannot do this yet, so ask in Antigravity."))
            Assistant.GROK -> {
                Steps(listOf("In Grok Bot, open Connect apps and choose Add a custom connector at the bottom.", "Name it Lifora and choose Command as the type. If it asks where to run, choose this computer.", "Copy these two lines into it and save:"))
                Copy("Command", program); Copy("Arguments", AssistApps.argument(s.key))
            }
        }
        if (met) Text("Try it. Write there: \"What is on my list in Lifora today?\"", style = MaterialTheme.typography.bodyMedium)
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            CircularProgressIndicator(Modifier.size(16.dp), color = Lc.muted, strokeWidth = 2.dp)
            Text("Waiting for ${s.who.app}. This changes by itself.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        BtnRow { if (met) PrimaryButton("Done", onClose) else SecondaryButton("Close", onClose) }
    }
}

@Composable
private fun Steps(all: List<String>) = all.forEachIndexed { i, t ->
    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) { if (all.size > 1) Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted); Text(t, style = MaterialTheme.typography.bodyMedium) }
}

/** A line to take over into the other app. */
@Composable
private fun Copy(name: String, text: String) {
    val clipboard = LocalClipboardManager.current
    var done by remember { mutableStateOf(false) }
    SRow(name, desc = if (text.length > 44) text.take(44) + "\u2026" else text, line = false) { SecondaryButton(if (done) "Copied" else "Copy", { clipboard.setText(AnnotatedString(text)); done = true }) }
}

private fun time(at: Long): String = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).let { t ->
    "%02d:%02d".format(t.hour, t.minute).let(com.lifora.app.domain.ScheduleRules::niceTime).let { h -> if (t.toLocalDate() == Assistants.day(System.currentTimeMillis())) "today, $h" else "${Dates.nice(t.toLocalDate().toString())}, $h" }
}

private const val FEW = 8
