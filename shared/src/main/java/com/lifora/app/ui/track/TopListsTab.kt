package com.lifora.app.ui.track

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.TopLists
import com.lifora.app.model.State
import com.lifora.app.model.TopItem
import com.lifora.app.model.TopList
import com.lifora.app.ui.add.formEdit
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.FormFooter
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.MoveWall
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.tasks.TChip
import com.lifora.app.ui.tasks.TSheet
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** "Top lists" on the page Goals: a card for each list, with its items in their order. */
internal fun LazyListScope.topListItems(columns: Int, state: State, onEdit: (String) -> Unit) {
    if (state.topLists.isEmpty()) { item("top-empty") { TipEmpty("top-lists", { onEdit(NEW) }) }; return }
    item("top-wall") { MoveWall("top-lists", state.topLists.map { l -> l.id to { TopListCard(l) { onEdit(l.id) } } }, columns, gap = Space.sm) }
}

@Composable
private fun TopListCard(l: TopList, onOpen: () -> Unit) {
    val items = TopLists.ranked(l)
    LCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        CardTitle(l.name)
        Cap("Top ${l.size}")
        Column(Modifier.padding(top = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            for (x in items.take(l.size)) RankRow(x)
            if (items.isEmpty()) Cap("Nothing in it yet")
            // the list was made shorter: what no longer fits stays, and is named for what it is
            if (items.size > l.size) { Cap("Just below"); for (x in items.drop(l.size)) RankRow(x, quiet = true) }
        }
    }
}

@Composable
private fun RankRow(x: TopItem, quiet: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Rank(x.rank)
        Text(x.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = if (quiet) Lc.muted else Lc.ink)
    }
}

/** The place in the list; all names beside it begin on one line. */
@Composable
private fun Rank(n: Int) = Text("$n", Modifier.widthIn(min = 24.dp), style = MaterialTheme.typography.titleSmall, color = Lc.muted, textAlign = TextAlign.Center)

/** A new list, or [list] to edit: its name, how long it is, and a line for each place. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopListForm(list: TopList?, onClose: () -> Unit) {
    val app = LocalApp.current
    var l by remember { mutableStateOf(list ?: TopList(Ids.uid(), "", createdAt = Dates.today())) }
    fun filled(have: List<TopItem>, n: Int) = have + List((n - have.size).coerceAtLeast(0)) { TopItem(Ids.uid(), "") }
    var lines by remember { mutableStateOf(filled(TopLists.ranked(l), TopLists.lines(l))) }
    val named = l.name.isNotBlank()
    fun save() {
        if (!named) return
        val out = TopLists.fromForm(l, lines)
        app.update { st -> st.copy(topLists = if (list == null) st.topLists + out else st.topLists.map { if (it.id == list.id) formEdit(list, out, it) else it }) }
        app.toast(if (list != null) "List saved" else "List added")
        onClose()
    }
    fun resize(n: Int) {
        l = l.copy(size = n)
        // empty lines go first; what is written stays
        val keep = lines.toMutableList()
        while (keep.size > n) { val i = keep.indexOfLast { it.name.isBlank() }; if (i < 0) break; keep.removeAt(i) }
        lines = filled(keep, n)
    }
    fun swap(i: Int, j: Int) { lines = lines.toMutableList().also { val x = it[i]; it[i] = it[j]; it[j] = x } }

    TSheet(if (list != null) "Edit list" else "New list", onClose, footer = {
        FormFooter(onClose, "Save", { save() }, named, if (list != null) "Delete" else null, {
            app.delete("List deleted") { st -> st.copy(topLists = st.topLists.filter { it.id != l.id }) }; onClose()
        }, true, "Cancel", "Name the list")
    }) {
        LTextField(l.name, { l = l.copy(name = it) }, label = "Name", placeholder = "e.g. Books", wraps = true)
        if (list == null && !named) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) { for (idea in TopLists.IDEAS) TChip(idea, false, { l = l.copy(name = idea) }) }
        Field("How many") { Segmented(TopLists.SIZES.map { it to "Top $it" }, l.size, { resize(it) }) }
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            for ((i, x) in lines.withIndex()) key(x.id) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Rank(i + 1)
                    LTextField(x.name, { v -> lines = lines.map { if (it.id == x.id) it.copy(name = v) else it } }, Modifier.weight(1f).padding(start = Space.sm), description = "Number ${i + 1}", wraps = true)
                    IconButton({ swap(i, i - 1) }, enabled = i > 0) { Icon(Icons.Outlined.ArrowUpward, "Move number ${i + 1} up", tint = if (i > 0) Lc.muted else Lc.line2) }
                    IconButton({ swap(i, i + 1) }, enabled = i < lines.lastIndex) { Icon(Icons.Outlined.ArrowDownward, "Move number ${i + 1} down", tint = if (i < lines.lastIndex) Lc.muted else Lc.line2) }
                }
            }
        }
    }
}
