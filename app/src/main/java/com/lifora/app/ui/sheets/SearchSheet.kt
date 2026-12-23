package com.lifora.app.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Hit
import com.lifora.app.domain.Quick
import com.lifora.app.domain.Search
import com.lifora.app.domain.money
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.shell.icon
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import org.json.JSONArray

private const val RECENT_KEY = "remember.recentSearch"

private val KIND = mapOf(
    "task" to "Task", "asset" to "Asset", "subscription" to "Subscription", "income" to "Income", "received" to "Received", "expense" to "Expense", "plan" to "Plan",
    "habit" to "Habit", "goal" to "Savings", "person" to "Owed", "group" to "Group", "trade" to "Trade", "renewal" to "Renewal", "account" to "Account", "lifegoal" to "Goal",
)

private fun kindIcon(kind: String): ImageVector = when (kind) {
    "add" -> Icons.Outlined.Add; "task" -> Icons.Outlined.CheckBox; "asset" -> Icons.Outlined.Inventory2; "subscription", "renewal" -> Icons.Outlined.Repeat
    "income" -> Icons.Outlined.Payments; "received" -> Icons.Outlined.CardGiftcard; "expense" -> Icons.Outlined.Receipt; "plan" -> Icons.Outlined.ViewList
    "habit" -> Icons.Outlined.LocalFireDepartment; "goal" -> Icons.Outlined.Savings; "person" -> Icons.Outlined.Person; "group" -> Icons.Outlined.Group
    "trade" -> Icons.Outlined.TrendingUp; "account" -> Icons.Outlined.AccountBalance; else -> Icons.Outlined.Flag
}

private fun readRecent(raw: String?): List<String> = try {
    val a = JSONArray(raw ?: "[]")
    (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotEmpty() } }.take(5)
} catch (_: Exception) { emptyList() }

/** Search everything (Search.tsx). Phones: nearly full screen under the status bar; wider: a 560dp panel at the top. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchSheet(onClose: () -> Unit, initialQuery: String = "") {
    val app = LocalApp.current
    val state = appState()
    var q by remember { mutableStateOf(initialQuery) }
    val found = remember(state, q) { Search.searchAll(state, q) }
    // a sentence that reads like an entry gets "Add: ..." as the first result
    val entry = remember(state, q) { if (Quick.looksLikeEntry(q, state.settings.money)) Quick.summarize(Quick.parseEntry(q, Dates.today(), state), state.settings.money).replace(Regex("\\d{4}-\\d{2}-\\d{2}")) { Dates.nice(it.value).replace(' ', '\u00a0') } else "" }
    val hits = remember(entry, found) { if (entry.isNotEmpty()) listOf(Hit("add", "quick-add", "Add: $entry", "Quick add", "tasks", "", 0)) + found else found }
    val tags = remember(state) { Search.allTags(state).take(12) }
    val recent = remember { readRecent(app.prefs.get(RECENT_KEY)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    fun saveRecent(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val next = (listOf(t) + readRecent(app.prefs.get(RECENT_KEY)).filter { !it.equals(t, ignoreCase = true) }).take(5)
        app.prefs.set(RECENT_KEY, JSONArray(next).toString())
    }
    fun open(h: Hit) {
        if (h.kind == "add") { app.modal = ShellModal.Quick(q.trim()); return }
        saveRecent(q)
        val tab = Tab.entries.firstOrNull { it.route == h.tab }
        onClose()
        if (tab != null) app.go(tab, h.focus.ifEmpty { null })
    }

    val wide = LocalConfiguration.current.screenWidthDp >= 700
    val h = LocalConfiguration.current.screenHeightDp
    val body: @Composable () -> Unit = {
        Column(if (wide) Modifier.fillMaxWidth() else Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = Space.lg, end = Space.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Icon(Icons.Outlined.Search, null, tint = Lc.muted)
                BasicTextField(
                    q, { q = it }, Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Search everything" }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Lc.ink), cursorBrush = SolidColor(Lc.ink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { hits.firstOrNull()?.let(::open) }),
                    decorationBox = { inner -> Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) { if (q.isEmpty()) Text("Search everything", style = MaterialTheme.typography.bodyLarge, color = Lc.faint); inner() } },
                )
                GlassIconButton(Icons.Outlined.Close, "Close", onClose)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
            if (q.isBlank()) LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = !wide), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.sm, vertical = Space.md)) {
                item { Label("Go to") }
                items(Place.entries) { p -> RecentRow(p.icon, p.label) { onClose(); app.open(p) } }
                item { RecentRow(Tab.NOTIFICATIONS.icon, Tab.NOTIFICATIONS.label) { onClose(); app.go(Tab.NOTIFICATIONS) } }
                if (recent.isNotEmpty()) {
                    item { Label("Recent") }
                    items(recent) { r -> RecentRow(Icons.Outlined.Search, r) { q = r } }
                }
                if (tags.isNotEmpty()) {
                    item { Label("Tags") }
                    item {
                        FlowRow(Modifier.fillMaxWidth().padding(horizontal = Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            for (t in tags) Row(
                                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(50)).background(Lc.panel2).clickable(role = Role.Button) { q = "#${t.tag}" }.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) { Text("#${t.tag}", style = MaterialTheme.typography.labelLarge); Text("${t.count}", style = MaterialTheme.typography.labelSmall, color = Lc.muted) }
                        }
                    }
                }
            } else if (hits.isEmpty()) Text(
                "Nothing found for \u201C$q\u201D. Try a shorter word, or type a sentence like 'Petrol 500' to add it.",
                color = Lc.muted, modifier = Modifier.padding(Space.lg),
            ) else LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = !wide), contentPadding = androidx.compose.foundation.layout.PaddingValues(6.dp)) {
                items(hits.size) { i ->
                    val h = hits[i]
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (i == 0) Lc.panel2 else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable(role = Role.Button) { open(h) }.heightIn(min = Space.row).padding(horizontal = Space.md, vertical = Space.sm),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
                    ) {
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(if (i == 0) Lc.panel3 else Lc.panel2), contentAlignment = Alignment.Center) { Icon(kindIcon(h.kind), null, Modifier.size(18.dp), tint = Lc.muted) }
                        Column(Modifier.weight(1f)) {
                            Text(h.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (h.sub.isNotEmpty()) Text(h.sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val kind = if (h.kind == "add") "Quick add" else KIND[h.kind] ?: h.kind
                        if (kind != h.sub) Text(kind, style = MaterialTheme.typography.labelSmall, color = Lc.muted, maxLines = 1)
                    }
                }
            }
        }
    }

    val panel: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().systemBarsPadding().imePadding().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose).padding(top = if (wide) 48.dp else 12.dp, start = 12.dp, end = 12.dp, bottom = 12.dp), contentAlignment = Alignment.TopCenter) {
            com.lifora.app.ui.components.GlassPanel(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().then(if (wide) Modifier.heightIn(max = (h * 0.7f).dp) else Modifier.fillMaxHeight())
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            ) { body() }
        }
    }
    if (LocalInlineSheets.current) panel()
    else Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { com.lifora.app.ui.components.BlurBehind(); panel() }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = Lc.muted, modifier = Modifier.padding(start = Space.sm, top = Space.md, bottom = Space.xs))
}

@Composable
private fun RecentRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = Lc.muted)
        Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
