package com.lifora.app.ui.settings

import com.lifora.app.domain.LifeOnly
import com.lifora.app.domain.MoneyOnly
import com.lifora.app.domain.Edition
import com.lifora.app.domain.APP
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.data.SyncStatus
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Together
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Offline
import com.lifora.app.domain.Sample
import com.lifora.app.model.Category
import com.lifora.app.model.Settings
import com.lifora.app.platform.APP_VERSION
import com.lifora.app.platform.BackHandler
import com.lifora.app.platform.DEVICE
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.Picked
import com.lifora.app.platform.ScrollBar
import com.lifora.app.platform.Updater
import com.lifora.app.platform.rememberFilePicker
import com.lifora.app.platform.screen
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.LTextField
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

/**
 * Settings: the account, a search for one option by name, and the pages in groups, each with a line that says what it is for ([SPage], [OPTIONS]).
 * Every change is saved at once. [focus] names a page to open, or one option of it ("backup:Erase all data").
 */
@Composable
fun SettingsScreen(focus: String?) {
    var page by rememberSaveable { mutableStateOf(SPage.of(focus)) }
    // the option that was looked for: its page scrolls to it and marks it for a moment
    var found by remember { mutableStateOf(focus?.substringAfter(':', "")) }
    var query by rememberSaveable { mutableStateOf("") }
    val open = { p: SPage? -> page = p; found = null }
    OnFocus(focus) { f -> SPage.of(f)?.let { page = it; found = f.substringAfter(':', "") } ?: if (f.substringBefore(':') == ACCOUNT) { query = ""; open(null) } else Unit }
    BackHandler(enabled = page != null || query.isNotEmpty()) { if (page != null) open(null) else query = "" }
    Showing(if (page == null) Place.SETTINGS else null)
    val pick = { f: SettingFound -> if (f.page == null) query = ""; page = f.page; found = f.option }

    CompositionLocalProvider(LocalFound provides found) {
        if (IS_COMPUTER && screen().screenWidthDp >= 760) SettingsBeside(page, query, { query = it }, open, pick)
        else PageFade(page) { at -> GlassPage(header = { PageHeader(at?.label ?: "Settings", onBack = if (at != null) ({ open(null) }) else null, width = if (IS_COMPUTER) Dp.Infinity else 760.dp) }) { pad ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp)) {
                    if (at != null) SettingsPage(at) else {
                        SearchField(query) { query = it }
                        Spacer(Modifier.height(Space.md))
                        if (query.isBlank()) SettingsHome(open) else Results(query, pick)
                    }
                }
            }
        } }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) = LTextField(query, onChange, placeholder = "Search settings", description = "Search settings", pill = true)

/** What fits the words typed, best first; the small line says on which page it is. */
@Composable
private fun Results(query: String, pick: (SettingFound) -> Unit) {
    val hits = remember(query) { findSettings(query) }
    if (hits.isEmpty()) Text("No setting found. Try another word, like colour, reminder or backup.", Modifier.padding(horizontal = Space.sm), style = MaterialTheme.typography.bodyMedium, color = Lc.quiet)
    else CompositionLocalProvider(LocalFound provides null) { SCard { for (h in hits) key(h.focus) { ActionRow(h.label, { pick(h) }, desc = h.place, icon = h.page?.icon ?: Icons.Outlined.AccountCircle) } } }
}

/** Settings in a window with room: the names of the pages on the left, the open one on the right. */
@Composable
private fun SettingsBeside(page: SPage?, query: String, onQuery: (String) -> Unit, open: (SPage?) -> Unit, pick: (SettingFound) -> Unit) = GlassPage(header = { PageHeader("Settings") }) { pad ->
    Row(Modifier.fillMaxSize().padding(start = Space.pageX, top = pad.calculateTopPadding() + Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
        Column(Modifier.width(240.dp)) {
            SearchField(query, onQuery)
            Column(Modifier.padding(top = Space.sm).verticalScroll(rememberScrollState()).padding(bottom = Space.lg)) {
                @Composable fun name(p: SPage?, label: String, icon: ImageVector) = Row(
                    Modifier.fillMaxWidth().heightIn(min = Space.tap).clip(Corners.Pill).background(if (p == page) Lc.pill else Color.Transparent).clickable(role = Role.Tab) { open(p) }
                        .semantics { selected = p == page }.padding(horizontal = Space.md),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    Icon(icon, null, Modifier.size(19.dp), tint = if (p == page) Lc.ink else Lc.muted)
                    Text(label, style = MaterialTheme.typography.labelLarge, color = if (p == page) Lc.ink else Lc.quiet)
                }
                if (query.isNotBlank()) Results(query, pick) else {
                    name(null, "Account", Icons.Outlined.AccountCircle)
                    for ((group, pages) in SPage.shown.groupBy { it.group }) {
                        group.label?.let { Text(it, Modifier.padding(start = Space.md, top = Space.sm, bottom = 2.dp).semantics { heading() }, style = MaterialTheme.typography.labelMedium, color = Lc.quiet) }
                        for (p in pages) name(p, p.label, p.icon)
                    }
                }
            }
        }
        PageFade(page, Modifier.weight(1f)) { at ->
            val scroll = rememberScrollState()
            Box(Modifier.fillMaxSize()) {
                ScrollBar(scroll)
                Column(Modifier.padding(end = Space.pageX).widthIn(max = 860.dp).fillMaxWidth().verticalScroll(scroll).padding(bottom = pad.calculateBottomPadding() + 32.dp)) {
                    // the names at the left do not say what a page is for, so the page does
                    Text(at?.label ?: "Account", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    Text(at?.about ?: "Your name, and where $APP keeps your data", Modifier.padding(top = 2.dp, bottom = Space.md), style = MaterialTheme.typography.bodyMedium, color = Lc.quiet)
                    // only the account: the list at the left already has every page
                    if (at == null) AccountCard() else SettingsPage(at)
                }
            }
        }
    }
}

/** The first page where no list stands at the side: the account, then every page with what it is for. In two columns where there is room. */
@Composable
private fun SettingsHome(open: (SPage) -> Unit) {
    AccountCard()
    val groups = SPage.shown.groupBy { it.group }.toList()
    @Composable fun cards(some: List<Pair<SGroup, List<SPage>>>) {
        for ((group, pages) in some) {
            // quieter than the heads inside a page: there are six of them, and the names of the pages matter more
            val head = group.label
            if (head == null) Spacer(Modifier.height(Space.md))
            else Text(head, Modifier.padding(start = Space.xs, top = Space.lg, bottom = Space.sm).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = Lc.quiet)
            SCard { for (p in pages) ActionRow(p.label, { open(p) }, desc = p.about, icon = p.icon) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (IS_COMPUTER && maxWidth >= 640.dp) Row(horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
            Column(Modifier.weight(1f)) { cards(groups.take(3)) }
            Column(Modifier.weight(1f)) { cards(groups.drop(3)) }
        } else Column { cards(groups) }
    }
    Text("$APP $APP_VERSION", style = MaterialTheme.typography.bodySmall, color = Lc.quiet, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = Space.xl))
}

private const val PRIVACY = "https://veda-rathna.github.io/lifora/privacy.html"

/** Settings > About and updates. */
@Composable
private fun AboutSettings() {
    val web = LocalUriHandler.current
    SCard {
        // where Lifora looks for new versions itself, that row says which one this is
        if (Updater.on) UpdateRows() else SRow("Version", desc = APP_VERSION)
        // Google Play asks for this link inside the app; openUri throws where there is no browser
        ActionRow("Privacy policy", { runCatching { web.openUri(PRIVACY) } }, desc = "What $APP keeps, and where")
        DeviceLastRows()
    }
    // the notes are about Lifora
    if (!Edition.money) News()
}

@Composable
private fun SettingsPage(page: SPage) {
    when (page) {
        SPage.GUIDE -> GuidePage()
        SPage.USE -> UseSettings()
        SPage.NOTIFY -> NotifySettings()
        SPage.PLANNING -> PlanSettings()
        SPage.GOOGLE_CALENDAR -> GoogleCalendarSettings()
        SPage.SOCIAL_LINK -> com.lifora.app.ui.together.TogetherSettings()
        SPage.AREAS -> AreaSettings()
        SPage.CATEGORIES -> CategorySettings()
        SPage.TEMPLATES -> TemplateSettings()
        SPage.LOOK -> LookSettings()
        SPage.CURRENCY -> CurrencySettings()
        SPage.LOCK -> LockSettings()
        SPage.ASSISTANTS -> AssistantSettings()
        SPage.GENERAL -> AppSettings()
        SPage.ABOUT -> AboutSettings()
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
                Text(if (name.isEmpty()) if (Edition.money) "What $APP calls you" else "$APP greets you with it on Home." else "Your name in $APP", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
            Icon(Icons.Outlined.Edit, null, Modifier.size(20.dp), tint = Lc.muted)
        }
        SBlock {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (status == SyncStatus.PHONE) {
                    CardTitle("On this $DEVICE only")
                    Text(if (!Edition.google) "Keeping it in Google Drive comes later. Until then, save a copy now and then under Backup and export." else "Connect Google Drive to keep a safe copy and use $APP on another device.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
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
            if (Edition.google) BtnRow {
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
                        app.delete("${c.name} deleted") { s -> s.copy(categories = s.categories.filter { it.id != c.id }) }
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

    fun download() {
            saveJson(BackupFile.name(Dates.today()), BackupFile.write(Together.withoutLink(app.store.rawJson())).toByteArray(Charsets.UTF_8)) { ok ->
                // the dates move only once the file is really written; they drive the backup reminder
                if (ok) { app.update { it.copy(settings = it.settings.copy(lastBackup = Dates.today(), lastExport = Dates.today())) }; app.toast("Backup saved") }
            }
    }
    SCard {
        ActionRow("Download backup", ::download,
            desc = s.lastBackup?.takeIf { it.isNotEmpty() }?.let { "Last one: ${Dates.nice(it, true)}" } ?: "Everything in $APP, in one file")
        ActionRow("Restore from file", open, desc = "Brings back a backup you downloaded")
        SRow("Backup reminder", controlWidth = CONTROL_W) {
            SelectField(
                listOf("14" to "Every 2 weeks", "30" to "Monthly", "90" to "Every 3 months", "0" to "Never"), (s.backupEvery ?: 30).toString(),
                { v -> app.update { it.copy(settings = it.settings.copy(backupEvery = v.toInt())) } }, sheetTitle = "Backup reminder",
            )
        }
    }
    SHead("Export")
    SCard {
        ActionRow("Download Excel", { onExport("excel") }, desc = if (Edition.money) "A spreadsheet of your money" else "A spreadsheet of your lists")
        ActionRow("Download PDF", { onExport("pdf") }, desc = if (Edition.money) "A report to read, print or send" else "Your open tasks, to read, print or send")
    }
    MoneyRecordsCard(::download)
    if (!IS_COMPUTER) BinCards()
    SHead("Start again")
    SCard {
        if (Sample.has(state)) ActionRow("Remove sample data", {
            app.scope.launch {
                if (app.ask("Remove the sample data?", "Everything that came with \"Try with sample data\" goes, also what you changed in it. What you added yourself stays. This cannot be undone.", ok = "Remove sample", danger = true)) {
                    app.update(Sample::remove)
                    app.toast("Sample data removed")
                }
            }
        }, desc = "Keeps everything you added yourself. Asks first")
        ActionRow("Erase all data", {
            app.scope.launch {
                if (app.ask("Erase all data?", (if (app.user.email.isEmpty()) "Everything in $APP is erased from this $DEVICE." else "Everything in $APP is erased, here, in your Google Drive and on your other devices.") + (if (app.state.googleCalendars.isEmpty()) "" else " The $APP calendar in Google Calendar goes too.") + (if (Edition.money || LifeOnly.own(app.store.state.value) == 0) "" else " Your money records from before are erased too, if you did not save them for the app Money.") + " This cannot be undone. Download a backup first if you may need it.", ok = "Erase everything", danger = true)) {
                    app.session.erase()
                    app.focus.forget()
                    app.toast("All data erased")
                }
            }
        }, desc = "Deletes everything in $APP. Asks first", danger = true)
    }
}

/** Reads the chosen file, checks it, asks, then replaces the data (More.tsx restore). */
private suspend fun restore(app: com.lifora.app.ui.shell.AppController, file: Picked) {
    val restored = try {
        val text = withContext(Dispatchers.IO) { runCatching { file.bytes().toString(Charsets.UTF_8) }.getOrNull() } ?: throw BackupError("The file could not be read.")
        BackupFile.readRaw(text)
    } catch (e: Exception) {
        app.ask(Ask("This file cannot be restored", e.message?.ifEmpty { null } ?: "This file is not a $APP backup.", ok = "OK", cancel = null))
        return
    }
    val (data, left) = if (Edition.money) MoneyOnly.read(restored) else restored to LifeOnly.about(restored)
    if (app.ask("Restore this backup?", "All current data is replaced with the data in the file." + left, ok = "Replace my data", danger = true)) {
        // the file's own fields are kept and nothing of the current data is mixed in
        app.store.replaceRaw(data)
        app.toast("Backup restored")
    }
}
