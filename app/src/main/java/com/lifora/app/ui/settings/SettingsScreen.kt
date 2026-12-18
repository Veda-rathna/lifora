package com.lifora.app.ui.settings

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.data.SyncStatus
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Offline
import com.lifora.app.core.toJson
import com.lifora.app.domain.StateRules
import com.lifora.app.model.Category
import com.lifora.app.model.Settings
import com.lifora.app.ui.add.parseOffsets
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.Ask
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CURRENCIES = listOf("INR", "USD", "EUR", "GBP", "AED", "SGD", "AUD", "CAD", "LKR", "MYR")

/**
 * The Settings page (More.tsx Settings): one long scroll, every change saved at once. [focus] is not used (the web ignores it too). [initialScroll] (pixels) is only for screenshots.
 * Sections: Account, Notifications, Planning, Money and reminders, Life areas, Categories, Templates, Google Calendar, App, Extras, Backup.
 */
@Composable
fun SettingsScreen(focus: String?, initialScroll: Int = 0) {
    val app = LocalApp.current
    val state = appState()
    val s = state.settings
    val status by app.store.status.collectAsState()
    val lastSynced by app.store.lastSynced.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = System.currentTimeMillis() } }
    val scroll = rememberScrollState()
    LaunchedEffect(Unit) { if (initialScroll > 0) scroll.scrollTo(initialScroll) }
    var syncing by remember { mutableStateOf(false) }
    var exp by remember { mutableStateOf<String?>(null) }
    fun set(f: (Settings) -> Settings) = app.update { it.copy(settings = f(it.settings)) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        PageHeader("Settings")
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().verticalScroll(scroll).padding(start = Space.pageX, end = Space.pageX, top = Space.sm, bottom = 32.dp)) {
                // ---- 8.1 Account
                SCard {
                    SBlock {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(app.user.name.ifEmpty { app.user.email }, style = MaterialTheme.typography.titleSmall)
                            if (app.user.name.isNotEmpty()) Text(app.user.email, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val text = when (status) {
                                SyncStatus.SAVED -> "Saved"; SyncStatus.SAVING -> "Saving\u2026"; SyncStatus.LOADING -> "Loading\u2026"
                                SyncStatus.OFFLINE -> "Offline, changes wait on this device"; SyncStatus.ERROR -> "Could not save, retrying soon"
                            }
                            Text("$text \u00b7 synced ${Offline.agoText(lastSynced, now)}", style = MaterialTheme.typography.bodySmall, color = if (status == SyncStatus.ERROR) Lc.bad else Lc.muted)
                        }
                        BtnRow {
                            WrapBtn(if (syncing) "Syncing\u2026" else "Sync now", {
                                syncing = true
                                app.scope.launch { try { app.store.load() } finally { syncing = false } }
                            }, enabled = !syncing && status != SyncStatus.LOADING)
                            WrapBtn("Sign out", { app.signOut() })
                        }
                    }
                }

                // ---- 8.2 Notifications (reminders work)
                SHead("Notifications")
                SCard { Column(Modifier.padding(vertical = Space.xs)) { NotifySettings() } }
                SNote("Quiet hours: no alerts from 10 PM to 7 AM (${s.timezone ?: "your time zone"}).")

                // ---- 8.3 Planning
                PlanSettings()

                // ---- 8.4 Money and reminders
                SHead("Money and reminders")
                SCard {
                    SRow("Currency", desc = "Used for every amount", controlWidth = CONTROL_W) {
                        SelectField(CURRENCIES.map { it to it }, s.currency, { v -> set { it.copy(currency = v) } }, sheetTitle = "Currency")
                    }
                    SRow("Task reminders", desc = "Days before the due date, e.g. 1 or 3, 1", controlWidth = CONTROL_W) {
                        OffsetsBox(s.taskReminders, "Task reminder days") { v -> set { it.copy(taskReminders = v) } }
                    }
                    SRow("Bill reminders", desc = "Days before a subscription renews, e.g. 7, 1", controlWidth = CONTROL_W) {
                        OffsetsBox(s.subReminders, "Subscription reminder days") { v -> set { it.copy(subReminders = v) } }
                    }
                }

                // ---- 8.5 Life areas, 8.6 Categories, 8.7 Templates
                AreaSettings()
                CategorySettings()
                TemplateSettings()

                // ---- 8.8 Google Calendar (Google work)
                SHead("Google Calendar")
                SCard { Column(Modifier.padding(vertical = Space.xs)) { GoogleSettings() } }

                // ---- 8.9 App, 8.10 Extras
                AppSettings()

                // ---- 8.11 Backup
                BackupSection(onExport = { exp = it })
                exp?.let { k -> if (k == "excel") ExcelModal({ exp = null }) else PdfModal({ exp = null }) }

                Text(
                    "Lifora \u00b7 signed in as ${app.user.email} \u00b7 ${Dates.today()}", style = MaterialTheme.typography.bodySmall, color = Lc.muted,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = Space.xl),
                )
            }
        }
    }
}

/** Comma separated day offsets in a plain text box (ui.tsx OffsetsInput). */
@Composable
private fun OffsetsBox(value: List<Int>, description: String, onChange: (List<Int>) -> Unit) {
    var text by remember { mutableStateOf(value.joinToString(", ")) }
    LTextField(
        text, { t -> text = t; onChange(parseOffsets(t)) }, description = description, placeholder = "e.g. 7, 1, 0",
        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
    )
}

/** Settings > Categories: colour dot, name, remove; then a row to add one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategorySettings() {
    val app = LocalApp.current
    val state = appState()
    var newCat by remember { mutableStateOf("") }
    fun add() {
        val n = newCat.trim()
        if (n.isEmpty()) return
        app.update { it.copy(categories = it.categories + Category(Ids.uid(), n, "#4c78a8")) }
        newCat = ""
    }
    SHead("Categories")
    SCard {
        SBlock {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                for (c in state.categories) Row(
                    Modifier.widthIn(max = 280.dp).clip(CircleShape).background(Lc.panel2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ColorDot(c.color, "${c.name} colour") { v -> app.update { s -> s.copy(categories = s.categories.map { if (it.id == c.id) it.copy(color = v) else it }) } }
                    Text(c.name, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    IconButton({ app.update { s -> s.copy(categories = s.categories.filter { it.id != c.id }) } }, Modifier.size(Space.tap)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Remove ${c.name}", tint = Lc.muted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        SBlock {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Box(Modifier.weight(1f)) {
                    LTextField(newCat, { newCat = it }, placeholder = "New category", description = "New category",
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }))
                }
                WrapBtn("Add", { add() }, enabled = newCat.trim().isNotEmpty())
            }
        }
    }
}

/** Settings > Backup: JSON backup and restore, Excel, PDF, reminder, erase (More.tsx; inventory 8.11, 12.1). */
@Composable
private fun BackupSection(onExport: (String) -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val s = state.settings
    val ctx = LocalContext.current
    var pendingJson by remember { mutableStateOf<String?>(null) }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = pendingJson
        pendingJson = null
        if (uri == null || text == null) return@rememberLauncherForActivityResult
        app.scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null }.getOrDefault(false) }
            if (ok) {
                // the dates move only once the file is really written; they drive the backup reminder
                app.update { it.copy(settings = it.settings.copy(lastBackup = Dates.today(), lastExport = Dates.today())) }
                app.toast("Backup saved")
            } else app.toast("Could not save the file")
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        app.scope.launch { restore(app, ctx, uri) }
    }

    SHead("Backup")
    SCard {
        SBlock {
            Text(
                "Your data is saved in your account. You can also keep a copy" + (if (!s.lastBackup.isNullOrEmpty()) " (last one: ${Dates.nice(s.lastBackup, true)})" else "") + ". Only the backup file can be restored.",
                style = MaterialTheme.typography.bodySmall, color = Lc.muted,
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val big = LocalDensity.current.fontScale > 1.15f
                val cols = if (maxWidth < 280.dp || big) 1 else if (maxWidth >= 640.dp) 4 else 2
                val items: List<@Composable (Modifier) -> Unit> = listOf(
                    { m -> WrapBtn("Download backup", { pendingJson = BackupFile.write(app.store.rawJson()); create.launch(BackupFile.name(Dates.today())) }, m, primary = true) },
                    { m -> WrapBtn("Download Excel", { onExport("excel") }, m) },
                    { m -> WrapBtn("Download PDF", { onExport("pdf") }, m) },
                    { m -> WrapBtn("Restore from file", { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, m) },
                )
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    for (rowItems in items.chunked(cols)) Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        for (it in rowItems) it(Modifier.weight(1f))
                        repeat(cols - rowItems.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        }
        SRow("Backup reminder", desc = "How often to remind you to download a copy", controlWidth = CONTROL_W) {
            SelectField(
                listOf("14" to "Every 2 weeks", "30" to "Monthly", "90" to "Every 3 months", "0" to "Never"), (s.backupEvery ?: 30).toString(),
                { v -> app.update { it.copy(settings = it.settings.copy(backupEvery = v.toInt())) } }, sheetTitle = "Backup reminder",
            )
        }
        SRow("Erase all data", desc = "Removes everything on every device. This cannot be undone.") {
            WrapBtn("Erase", {
                app.scope.launch {
                    if (app.ask("Erase all data?", "Everything in your account is erased, on every device. This cannot be undone. Download a backup first if you may need it.", ok = "Erase everything", danger = true)) {
                        // replace, not update: an update would keep fields of the old data that this app does not know
                        app.store.replaceRaw(StateRules.emptyState().toJson())
                        app.toast("All data erased")
                    }
                }
            }, danger = true)
        }
    }
}

/** Reads the chosen file, checks it, asks, then replaces the data (More.tsx restore). */
private suspend fun restore(app: com.lifora.app.ui.shell.AppController, ctx: Context, uri: android.net.Uri) {
    val restored = try {
        val text = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } } ?: throw BackupError("The file could not be read.")
        BackupFile.readRaw(text)
    } catch (e: Exception) {
        app.ask(Ask("This file cannot be restored", e.message?.ifEmpty { null } ?: "This file is not a Lifora backup.", ok = "OK", cancel = null))
        return
    }
    if (app.ask("Restore this backup?", "All current data in your account is replaced with the data in the file.", ok = "Replace my data", danger = true)) {
        // as the web's replace(file): the file's own fields are kept and nothing of the current data is mixed in
        app.store.replaceRaw(restored)
        app.toast("Backup restored")
    }
}
