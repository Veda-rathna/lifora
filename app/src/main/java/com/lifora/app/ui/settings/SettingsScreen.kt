package com.lifora.app.ui.settings

import com.lifora.app.ui.shell.Showing
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.components.PageFade
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.runtime.key
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.SecondaryButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.data.SyncStatus
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Offline
import com.lifora.app.core.toJson
import com.lifora.app.domain.StateRules
import com.lifora.app.BuildConfig
import com.lifora.app.model.Category
import com.lifora.app.model.Settings
import com.lifora.app.ui.add.parseOffsets
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.Ask
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.OnFocus
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The pages of Settings, in the three cards of its first page. [key] is what a link may name as focus. */
private enum class SPage(val key: String, val label: String, val icon: ImageVector, val card: Int) {
    NOTIFY("notifications", "Notifications", Icons.Outlined.Notifications, 0),
    PLANNING("planning", "Planning", Icons.Outlined.Schedule, 0),
    AREAS("areas", "Life areas", Icons.Outlined.Spa, 1),
    CATEGORIES("categories", "Categories", Icons.Outlined.Sell, 1),
    TEMPLATES("templates", "Templates", Icons.Outlined.ContentCopy, 1),
    CURRENCY("currency", "Currency", Icons.Outlined.Payments, 2),
    GENERAL("general", "General", Icons.Outlined.Tune, 2),
    BACKUP("backup", "Backup and export", Icons.Outlined.Backup, 2);

    companion object {
        /** A notification names a backup as "backup:2026-12". */
        fun of(focus: String?) = entries.find { it.key == focus?.substringBefore(':') }
    }
}

/**
 * Settings (More.tsx Settings): the account and a short list of pages, one per subject (the web has all of it in one long scroll).
 * Every change is saved at once. [focus] names a page to open (see [SPage]).
 */
@Composable
fun SettingsScreen(focus: String?) {
    var page by rememberSaveable { mutableStateOf(SPage.of(focus)) }
    OnFocus(focus) { f -> SPage.of(f)?.let { page = it } }
    BackHandler(enabled = page != null) { page = null }
    Showing(if (page == null) Place.SETTINGS else null)

    PageFade(page) { at -> GlassPage(header = { PageHeader(at?.label ?: "Settings", onBack = if (at != null) ({ page = null }) else null) }) { pad ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp)) {
                if (at == null) SettingsHome { page = it } else SettingsPage(at)
            }
        }
    } }
}

/** The first page: the account, then every page by name. */
@Composable
private fun SettingsHome(open: (SPage) -> Unit) {
    val app = LocalApp.current
    AccountCard()
    for (card in SPage.entries.groupBy { it.card }.values) {
        Spacer(Modifier.height(Space.md))
        SCard { for (p in card) ActionRow(p.label, { open(p) }, icon = p.icon) }
    }
    Text(
        "Lifora ${BuildConfig.VERSION_NAME} \u00b7 ${Dates.nice(Dates.today(), true)}", style = MaterialTheme.typography.bodySmall, color = Lc.muted,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = Space.xl),
    )
}

@Composable
private fun SettingsPage(page: SPage) {
    val app = LocalApp.current
    val s = appState().settings
    fun set(f: (Settings) -> Settings) = app.update { it.copy(settings = f(it.settings)) }
    when (page) {
        SPage.NOTIFY -> {
            SCard { Column(Modifier.padding(vertical = Space.xs)) { NotifySettings() } }
            SHead("Remind me before")
            SCard {
                SRow("Tasks", desc = "Days before", controlWidth = CONTROL_W) { OffsetsBox(s.taskReminders, "Task reminder days") { v -> set { it.copy(taskReminders = v) } } }
                SRow("Bills", desc = "Days before", controlWidth = CONTROL_W) { OffsetsBox(s.subReminders, "Subscription reminder days") { v -> set { it.copy(subReminders = v) } } }
            }
        }
        SPage.PLANNING -> PlanSettings()
        SPage.AREAS -> AreaSettings()
        SPage.CATEGORIES -> CategorySettings()
        SPage.TEMPLATES -> TemplateSettings()
        SPage.CURRENCY -> CurrencySettings()
        SPage.GENERAL -> AppSettings()
        SPage.BACKUP -> {
            var exp by remember { mutableStateOf<String?>(null) }
            BackupSection(onExport = { exp = it })
            exp?.let { k -> if (k == "excel") ExcelModal({ exp = null }) else PdfModal({ exp = null }) }
        }
    }
}

/** Where the data is: only on this phone (with the button to connect Google Drive), or in Google Drive (state, Sync now, Sign out). */
@Composable
private fun AccountCard() {
    val app = LocalApp.current
    val status by app.store.status.collectAsState()
    val problem by app.store.problem.collectAsState()
    val lastSynced by app.store.lastSynced.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = System.currentTimeMillis() } }
    var syncing by remember { mutableStateOf(false) }
    val connecting = if (app.connecting) "Please wait" else null
    SCard {
        SBlock {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (status == SyncStatus.PHONE) {
                    Text("On this phone only", style = MaterialTheme.typography.titleSmall)
                    Text("Connect Google Drive to keep a safe copy and use Lifora on another phone.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                } else {
                    Text("Google Drive", style = MaterialTheme.typography.titleSmall)
                    Text(app.user.email, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val ago = "last saved ${Offline.agoText(lastSynced, now)}"
                    val text = when (status) {
                        SyncStatus.SAVING -> "Saving\u2026"; SyncStatus.LOADING -> "Checking\u2026"
                        SyncStatus.OFFLINE -> "Offline, changes wait on this phone \u00b7 $ago"
                        SyncStatus.SIGN_IN -> "Google needs you to sign in again. Your changes are safe on this phone."
                        SyncStatus.ERROR -> problem ?: "Could not save, trying again soon"
                        else -> "Saved ${Offline.agoText(lastSynced, now)}"
                    }
                    Text(text, style = MaterialTheme.typography.bodySmall, color = if (status == SyncStatus.ERROR || status == SyncStatus.SIGN_IN) Lc.warn else Lc.muted)
                }
            }
            BtnRow {
                when (status) {
                    SyncStatus.PHONE -> PrimaryButton(connecting ?: "Connect Google Drive", { app.connectDrive() }, enabled = connecting == null)
                    SyncStatus.SIGN_IN -> PrimaryButton(connecting ?: "Sign in again", { app.connectDrive() }, enabled = connecting == null)
                    else -> SecondaryButton(if (syncing) "Syncing\u2026" else "Sync now", {
                        syncing = true
                        app.scope.launch { try { app.session.sync() } finally { syncing = false } }
                    }, enabled = !syncing)
                }
                if (status != SyncStatus.PHONE) SecondaryButton("Sign out", { app.signOut() })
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

/** Settings > Categories: one row each; rename, colour and delete are in "...". */
@Composable
private fun CategorySettings() {
    val app = LocalApp.current
    val state = appState()
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var colouring by remember { mutableStateOf<String?>(null) }
    fun change(id: String, f: (Category) -> Category) = app.update { s -> s.copy(categories = s.categories.map { if (it.id == id) f(it) else it }) }
    SCard {
        for (c in state.categories) key(c.id) {
            SItem(c.name, c.color, onClick = { renaming = c.id }, menu = listOf(
                    MoreItem("Rename", Icons.Outlined.Edit, { renaming = c.id }),
                    MoreItem("Colour", Icons.Outlined.Palette, { colouring = c.id }),
                    MoreItem("Delete", Icons.Outlined.Delete, {
                        val at = state.categories.indexOf(c)
                        app.update { s -> s.copy(categories = s.categories.filter { it.id != c.id }) }
                        app.toast("${c.name} deleted") { app.update { s -> s.copy(categories = s.categories.toMutableList().also { it.add(at.coerceIn(0, it.size), c) }) } }
                    }, danger = true),
                ))
        }
        SBlock { SecondaryButton("Add category", { adding = true }, icon = Icons.Outlined.Add) }
    }
    if (adding) NameDialog("New category", "", { n -> app.update { it.copy(categories = it.categories + Category(Ids.uid(), n, "#4c78a8")) } }, { adding = false })
    state.categories.find { it.id == renaming }?.let { c -> NameDialog("Category name", c.name, { n -> change(c.id) { it.copy(name = n) } }, { renaming = null }) }
    state.categories.find { it.id == colouring }?.let { c -> ColorDialog(c.color, "${c.name} colour", { v -> change(c.id) { it.copy(color = v) } }, { colouring = null }) }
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

    SCard {
        ActionRow("Download backup", { pendingJson = BackupFile.write(app.store.rawJson()); create.launch(BackupFile.name(Dates.today())) },
            desc = s.lastBackup?.takeIf { it.isNotEmpty() }?.let { "Last one: ${Dates.nice(it, true)}" })
        ActionRow("Download Excel", { onExport("excel") })
        ActionRow("Download PDF", { onExport("pdf") })
        ActionRow("Restore from file", { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, desc = "Backup files only")
        SRow("Backup reminder", controlWidth = CONTROL_W) {
            SelectField(
                listOf("14" to "Every 2 weeks", "30" to "Monthly", "90" to "Every 3 months", "0" to "Never"), (s.backupEvery ?: 30).toString(),
                { v -> app.update { it.copy(settings = it.settings.copy(backupEvery = v.toInt())) } }, sheetTitle = "Backup reminder",
            )
        }
        ActionRow("Erase all data", {
            app.scope.launch {
                if (app.ask("Erase all data?", (if (app.user.email.isEmpty()) "Everything in Lifora is erased from this phone." else "Everything in Lifora is erased, here, in your Google Drive and on your other phones.") + " This cannot be undone. Download a backup first if you may need it.", ok = "Erase everything", danger = true)) {
                    app.session.erase()
                    app.toast("All data erased")
                }
            }
        }, danger = true)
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
    if (app.ask("Restore this backup?", "All current data is replaced with the data in the file.", ok = "Replace my data", danger = true)) {
        // the file's own fields are kept and nothing of the current data is mixed in
        app.store.replaceRaw(restored)
        app.toast("Backup restored")
    }
}
