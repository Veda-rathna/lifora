package com.lifora.app.ui.settings

import androidx.compose.ui.unit.Dp
import com.lifora.app.ui.components.CardTitle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.core.toJson
import com.lifora.app.data.SyncStatus
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Offline
import com.lifora.app.domain.StateRules
import com.lifora.app.model.Category
import com.lifora.app.model.Settings
import com.lifora.app.platform.APP_VERSION
import com.lifora.app.platform.BackHandler
import com.lifora.app.platform.DEVICE
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.platform.Picked
import com.lifora.app.platform.ScrollBar
import com.lifora.app.platform.rememberFilePicker
import com.lifora.app.platform.screen
import com.lifora.app.ui.components.DaysBeforeField
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.PageFade
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.Ask
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.OnFocus
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.Showing
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The pages of Settings, in the three cards of its first page. [key] is what a link may name as focus. */
internal enum class SPage(val key: String, val label: String, val icon: ImageVector, val card: Int, private val computer: Boolean = false) {
    NOTIFY("notifications", "Notifications", Icons.Outlined.Notifications, 0),
    PLANNING("planning", "Planning", Icons.Outlined.Schedule, 0),
    GOOGLE_CALENDAR("google-calendar", "Google Calendar", Icons.Outlined.Event, 0),
    AREAS("areas", "Life areas", Icons.Outlined.Spa, 1),
    CATEGORIES("categories", "Categories", Icons.Outlined.Sell, 1),
    TEMPLATES("templates", "Templates", Icons.Outlined.ContentCopy, 1),
    LOOK("look", "Themes and colours", Icons.Outlined.Palette, 2),
    CURRENCY("currency", "Currency", Icons.Outlined.Payments, 2),
    LOCK("lock", "Lock and hidden", Icons.Outlined.Lock, 2),
    ASSISTANTS("assistants", "AI assistants", Icons.Outlined.AutoAwesome, 2, computer = true),
    GENERAL("general", "General", Icons.Outlined.Tune, 2),
    BACKUP("backup", "Backup and export", Icons.Outlined.Backup, 2);

    companion object {
        /** Those this device has. */
        val shown = entries.filter { IS_COMPUTER || !it.computer }
        /** A notification names a backup as "backup:2026-12". */
        fun of(focus: String?) = shown.find { it.key == focus?.substringBefore(':') }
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

    if (IS_COMPUTER && screen().screenWidthDp >= 760) return SettingsBeside(page) { page = it }
    PageFade(page) { at -> GlassPage(header = { PageHeader(at?.label ?: "Settings", onBack = if (at != null) ({ page = null }) else null, width = if (IS_COMPUTER) Dp.Infinity else 760.dp) }) { pad ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp)) {
                if (at == null) SettingsHome { page = it } else SettingsPage(at)
            }
        }
    } }
}

/** Settings in a window with room: the names of the pages on the left, the open one on the right. */
@Composable
private fun SettingsBeside(page: SPage?, open: (SPage?) -> Unit) = GlassPage(header = { PageHeader("Settings") }) { pad ->
    Row(Modifier.fillMaxSize().padding(start = Space.pageX, top = pad.calculateTopPadding() + Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
        Column(Modifier.width(220.dp).verticalScroll(rememberScrollState()).padding(bottom = Space.lg), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            @Composable fun name(p: SPage?, label: String, icon: ImageVector) = Row(
                Modifier.fillMaxWidth().heightIn(min = Space.tap).clip(Corners.Pill).background(if (p == page) Lc.pill else Color.Transparent).clickable(role = Role.Tab) { open(p) }
                    .semantics { selected = p == page }.padding(horizontal = Space.md),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Icon(icon, null, Modifier.size(19.dp), tint = if (p == page) Lc.ink else Lc.muted)
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (p == page) Lc.ink else Lc.muted)
            }
            name(null, "Account", Icons.Outlined.AccountCircle)
            for (p in SPage.shown) name(p, p.label, p.icon)
        }
        PageFade(page, Modifier.weight(1f)) { at ->
            val scroll = rememberScrollState()
            Box(Modifier.fillMaxSize()) {
                ScrollBar(scroll)
                Column(Modifier.padding(end = Space.pageX).widthIn(max = 860.dp).fillMaxWidth().verticalScroll(scroll).padding(bottom = pad.calculateBottomPadding() + 32.dp)) {
                    if (at == null) { AccountCard(); VersionLine() } else SettingsPage(at)
                }
            }
        }
    }
}

/** The first page: the account, then every page by name. */
@Composable
private fun SettingsHome(open: (SPage) -> Unit) {
    val app = LocalApp.current
    AccountCard()
    for (card in SPage.shown.groupBy { it.card }.values) {
        Spacer(Modifier.height(Space.md))
        SCard { for (p in card) ActionRow(p.label, { open(p) }, icon = p.icon) }
    }
    VersionLine()
}

@Composable
private fun VersionLine() {
    Text(
        "Lifora ${APP_VERSION} \u00b7 ${Dates.nice(Dates.today(), true)}", style = MaterialTheme.typography.bodySmall, color = Lc.muted,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = Space.xl),
    )
    // Google Play asks for this link inside the app
    if (!IS_COMPUTER) {
        val web = androidx.compose.ui.platform.LocalUriHandler.current
        // openUri throws where there is no browser
        Box(Modifier.fillMaxWidth().padding(top = Space.xs), contentAlignment = Alignment.Center) { GhostButton("Privacy policy", { runCatching { web.openUri(PRIVACY) } }) }
    }
}

private const val PRIVACY = "https://veda-rathna.github.io/lifora/privacy.html"

@Composable
private fun SettingsPage(page: SPage) {
    val app = LocalApp.current
    val s = appState().settings
    fun set(f: (Settings) -> Settings) = app.update { it.copy(settings = f(it.settings)) }
    when (page) {
        SPage.NOTIFY -> {
            SCard { Column(Modifier.padding(vertical = Space.xs)) { NotifySettings() } }
            RemindOfSection()
            SHead("Remind me before")
            SCard {
                SRow("Tasks", controlWidth = CONTROL_W) { DaysBeforeField(s.taskReminders, { v -> set { it.copy(taskReminders = v) } }, description = "Remind me before tasks") }
                SRow("Bills", controlWidth = CONTROL_W) { DaysBeforeField(s.subReminders, { v -> set { it.copy(subReminders = v) } }, description = "Remind me before bills") }
            }
        }
        SPage.PLANNING -> PlanSettings()
        SPage.GOOGLE_CALENDAR -> GoogleCalendarSettings()
        SPage.AREAS -> AreaSettings()
        SPage.CATEGORIES -> CategorySettings()
        SPage.TEMPLATES -> TemplateSettings()
        SPage.LOOK -> LookSettings()
        SPage.CURRENCY -> CurrencySettings()
        SPage.LOCK -> LockSettings()
        SPage.ASSISTANTS -> AssistantSettings()
        SPage.GENERAL -> AppSettings()
        SPage.BACKUP -> {
            var exp by remember { mutableStateOf<String?>(null) }
            BackupSection(onExport = { exp = it })
            exp?.let { k -> if (k == "excel") ExcelModal({ exp = null }) else PdfModal({ exp = null }) }
        }
    }
}

/** The person's name, which they can change, and where the data is: only on this phone (with the button to connect Google Drive), or in Google Drive (state, Sync now, Sign out). */
@Composable
private fun AccountCard() {
    val app = LocalApp.current
    val status by app.store.status.collectAsState()
    val problem by app.store.problem.collectAsState()
    val lastSynced by app.store.lastSynced.collectAsState()
    val pending by app.store.pending.collectAsState()
    val name = appState().settings.myName?.trim() ?: app.myName
    var naming by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = System.currentTimeMillis() } }
    var syncing by remember { mutableStateOf(false) }
    val connecting = if (app.connecting) "Please wait" else null
    SCard {
        Row(
            Modifier.fillMaxWidth().topLine().clickable(role = Role.Button, onClickLabel = "Change your name") { naming = true }.heightIn(min = Space.row).padding(vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name.ifEmpty { "Add your name" }, style = MaterialTheme.typography.titleMedium, color = Lc.ink)
                Text(if (name.isEmpty()) "Lifora greets you with it on Home." else "Your name in Lifora", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
            Icon(Icons.Outlined.Edit, null, Modifier.size(20.dp), tint = Lc.muted)
        }
        SBlock {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (status == SyncStatus.PHONE) {
                    CardTitle("On this $DEVICE only")
                    Text("Connect Google Drive to keep a safe copy and use Lifora on another device.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                } else {
                    CardTitle("Google Drive")
                    Text(app.user.email, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val ago = "last saved ${Offline.agoText(lastSynced, now)}"
                    val text = when (status) {
                        SyncStatus.SAVING -> "Saving\u2026"; SyncStatus.LOADING -> "Checking\u2026"
                        SyncStatus.SAVED -> if (pending > 0) "Saving\u2026" else "Saved ${Offline.agoText(lastSynced, now)}"
                        SyncStatus.OFFLINE -> "Offline, changes wait on this $DEVICE \u00b7 $ago"
                        SyncStatus.SIGN_IN -> "Google needs you to sign in again. Your changes are safe on this $DEVICE."
                        SyncStatus.ERROR -> problem ?: "Could not save, trying again soon"
                        SyncStatus.PHONE -> ""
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
    if (naming) NameDialog("Your name", name, { n -> app.update { it.copy(settings = it.settings.copy(myName = n)) } }, { naming = false })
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
    val saveJson = com.lifora.app.ui.money.rememberExportSaver("application/json")
    val open = rememberFilePicker(listOf("application/json", "text/plain", "application/octet-stream")) { files -> files.firstOrNull()?.let { app.scope.launch { restore(app, it) } } }

    SCard {
        ActionRow("Download backup", {
            saveJson(BackupFile.name(Dates.today()), BackupFile.write(app.store.rawJson()).toByteArray(Charsets.UTF_8)) { ok ->
                // the dates move only once the file is really written; they drive the backup reminder
                if (ok) { app.update { it.copy(settings = it.settings.copy(lastBackup = Dates.today(), lastExport = Dates.today())) }; app.toast("Backup saved") }
            }
        },
            desc = s.lastBackup?.takeIf { it.isNotEmpty() }?.let { "Last one: ${Dates.nice(it, true)}" })
        ActionRow("Download Excel", { onExport("excel") })
        ActionRow("Download PDF", { onExport("pdf") })
        ActionRow("Restore from file", open, desc = "Backup files only")
        SRow("Backup reminder", controlWidth = CONTROL_W) {
            SelectField(
                listOf("14" to "Every 2 weeks", "30" to "Monthly", "90" to "Every 3 months", "0" to "Never"), (s.backupEvery ?: 30).toString(),
                { v -> app.update { it.copy(settings = it.settings.copy(backupEvery = v.toInt())) } }, sheetTitle = "Backup reminder",
            )
        }
        ActionRow("Erase all data", {
            app.scope.launch {
                if (app.ask("Erase all data?", (if (app.user.email.isEmpty()) "Everything in Lifora is erased from this $DEVICE." else "Everything in Lifora is erased, here, in your Google Drive and on your other devices.") + (if (app.state.googleCalendars.isEmpty()) "" else " The Lifora calendar in Google Calendar goes too.") + " This cannot be undone. Download a backup first if you may need it.", ok = "Erase everything", danger = true)) {
                    app.session.erase()
                    app.toast("All data erased")
                }
            }
        }, danger = true)
    }
}

/** Reads the chosen file, checks it, asks, then replaces the data (More.tsx restore). */
private suspend fun restore(app: com.lifora.app.ui.shell.AppController, file: Picked) {
    val restored = try {
        val text = withContext(Dispatchers.IO) { runCatching { file.bytes().toString(Charsets.UTF_8) }.getOrNull() } ?: throw BackupError("The file could not be read.")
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
