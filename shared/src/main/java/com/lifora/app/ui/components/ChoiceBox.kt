package com.lifora.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.ScrollBar
import com.lifora.app.platform.screen
import com.lifora.app.ui.theme.Lc

/**
 * One line to choose in a [ChoiceBox]. [sub] stands below the name, in red when [late]; [end] at the right. A line gets an [icon] in a tile, or only a [dot]
 * of its colour. Lines with the same [group] stand below one title.
 */
class Choice(val id: String, val name: String, val sub: String? = null, val end: String? = null, val icon: ImageVector? = null, val dot: Color? = null, val group: String? = null, val late: Boolean = false)

/** From so many choices on, a box has a line to search in. */
private const val SEARCH_FROM = 12

/** The computer's list to choose one thing from. Typing searches a long list; the arrow keys and Enter work too. */
@Composable
fun ChoiceBox(title: String?, choices: List<Choice>, value: String?, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val rich = choices.any { it.icon != null }
    GlassDialog(onDismiss, Modifier.width(if (rich) 460.dp else 380.dp).heightIn(max = minOf(620, screen().screenHeightDp * 4 / 5).dp)) {
        val search = choices.size >= SEARCH_FROM
        var q by remember { mutableStateOf("") }
        val shown = remember(q, choices) { q.trim().let { w -> if (w.isEmpty()) choices else choices.filter { it.name.contains(w, true) || it.sub?.contains(w, true) == true } } }
        var at by remember { mutableIntStateOf(choices.indexOfFirst { it.id == value }.coerceAtLeast(0)) }
        // group titles are lines of the list as well
        val lines = remember(shown) { buildList { shown.forEachIndexed { i, c -> if (c.group != null && c.group != shown.getOrNull(i - 1)?.group) add(c.group to -1); add(null to i) } } }
        val list = rememberLazyListState((lines.indexOfFirst { it.second == at } - 3).coerceAtLeast(0))
        var keys by remember { mutableIntStateOf(0) }
        LaunchedEffect(keys) {
            if (keys == 0) return@LaunchedEffect
            val line = lines.indexOfFirst { it.second == at }
            val seen = list.layoutInfo.visibleItemsInfo
            if (line <= (seen.firstOrNull()?.index ?: 0)) list.animateScrollToItem((line - 1).coerceAtLeast(0))
            else if (line >= (seen.lastOrNull()?.index ?: 0)) list.animateScrollToItem((line - seen.size + 3).coerceAtLeast(0))
        }
        Column(Modifier.fillMaxWidth().typeAtOnce().onPreviewKeyEvent { e ->
            when (e.key) {
                Key.DirectionDown, Key.DirectionUp -> { if (e.type == KeyEventType.KeyDown && shown.isNotEmpty()) { at = (at + if (e.key == Key.DirectionDown) 1 else -1).coerceIn(shown.indices); keys++ }; true }
                Key.Enter, Key.NumPadEnter -> { if (e.type == KeyEventType.KeyDown) shown.getOrNull(at)?.let { onPick(it.id) }; true }
                else -> false
            }
        }.then(if (search) Modifier else Modifier.focusable())) {
            if (title != null) SheetHeader(title, onDismiss)
            if (search) Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = if (title == null) 16.dp else 2.dp, bottom = 8.dp).clip(CircleShape).background(Lc.field).heightIn(min = 38.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.Search, null, Modifier.size(18.dp), tint = Lc.muted)
                BasicTextField(
                    q, { q = it; at = 0 }, Modifier.weight(1f).semantics { contentDescription = "Search" }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = Lc.ink), cursorBrush = SolidColor(Lc.ink),
                    decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { if (q.isEmpty()) Text("Search", style = MaterialTheme.typography.bodyMedium, color = Lc.faint); inner() } },
                )
            }
            Box(Modifier.weight(1f, fill = false)) {
                LazyColumn(Modifier.fillMaxWidth().fadeEnds({ list.canScrollBackward }, { list.canScrollForward }), list, contentPadding = PaddingValues(start = 10.dp, end = 14.dp, top = if (title == null && !search) 10.dp else 0.dp, bottom = 12.dp)) {
                    if (shown.isEmpty()) item { Text("Nothing found", Modifier.padding(horizontal = 10.dp, vertical = 14.dp), style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
                    items(lines.size) { l ->
                        val (group, i) = lines[l]
                        if (group != null) Text(group, Modifier.padding(start = 10.dp, top = if (l == 0) 4.dp else 14.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.labelMedium, color = Lc.muted)
                        else ChoiceLine(shown[i], shown[i].id == value, i == at && (keys > 0 || q.isNotEmpty())) { onPick(shown[i].id) }
                    }
                }
                ScrollBar(list)
            }
        }
    }
}

@Composable
private fun ChoiceLine(c: Choice, on: Boolean, marked: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 1.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Lc.pill else if (marked) Lc.field else Color.Transparent)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on }
            .heightIn(min = if (c.icon != null) 50.dp else 38.dp).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (c.icon != null) Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(c.dot?.copy(alpha = .20f) ?: Lc.field), contentAlignment = Alignment.Center) {
            Icon(c.icon, null, Modifier.size(18.dp), tint = c.dot ?: Lc.muted)
        } else if (c.dot != null) Box(Modifier.size(10.dp).clip(CircleShape).background(c.dot))
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.bodyMedium, color = Lc.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (c.sub != null) Text(c.sub, style = MaterialTheme.typography.bodySmall, color = if (c.late) Lc.bad else Lc.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (c.end != null) Text(c.end, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1)
        if (on) Icon(Icons.Outlined.Check, "Selected", Modifier.size(18.dp), tint = Lc.ink)
    }
}
