package com.lifora.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.lifora.app.domain.Bin
import com.lifora.app.domain.Offline
import com.lifora.app.model.Binned
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import kotlinx.coroutines.launch

/** What AI assistants deleted, with the way back ([Bin]). On a computer it stands with the assistants, on a phone with the backups. Nothing while there is nothing. */
@Composable
internal fun BinCards() {
    val app = LocalApp.current
    val all = Bin.shown(appState())
    if (all.isEmpty()) return
    SHead("Deleted by assistants")
    SCard {
        for (b in all) key(b.id) { Entry(app, b) }
        ActionRow("Delete these for good", { app.scope.launch { empty(app, all) } }, desc = "Asks first", danger = true)
    }
    SNote("Everything stays here until you put it back or delete it for good. Assistants can do neither.")
}

@Composable
private fun Entry(app: AppController, b: Binned) {
    var open by rememberSaveable { mutableStateOf(false) }
    val rows = Bin.rows(b)
    val by = "Deleted by ${b.who} ${Offline.agoText(b.at)}"
    if (rows.size > 1) SRow("${rows.size} items", desc = by) { SecondaryButton("Put all back", { back(app, b, null, "${rows.size} items are") }) }
    for (r in if (open) rows else rows.take(SHOWN)) key(r.id) {
        SRow(r.name, desc = if (rows.size > 1) r.about else "${r.about}\n$by") { GhostButton("Put back", { back(app, b, r.id, if (r.name == Bin.HIDDEN) "It is" else "\u201c${r.name}\u201d is") }) }
    }
    if (rows.size > SHOWN) SBlock { BtnRow { SecondaryButton(if (open) "Show fewer" else "Show all ${rows.size}", { open = !open }) } }
}

private fun back(app: AppController, b: Binned, id: String?, what: String) { app.update { Bin.restore(it, b.id, id) }; app.toast("$what back") }

private suspend fun empty(app: AppController, all: List<Binned>) {
    if (!app.ask("Delete for good?", "What assistants deleted is gone then, with its history. This cannot be undone.", ok = "Delete for good", danger = true)) return
    val files = Bin.files(app.state)
    // not what came in while the question was open
    app.update { st -> Bin.empty(st, all.map { it.id }.toSet()) }
    app.dropFiles(files)
    app.toast("Deleted for good")
}

private const val SHOWN = 4
