package com.lifora.app.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Ids
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.TaskStep
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** normTag (search.ts): lower case, no accents, "#" dropped, odd characters become "-", 30 characters at most. */
internal fun normTag(s: String): String =
    java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFKD).replace(Regex("[\\u0300-\\u036f]"), "")
        .replace(Regex("^#+"), "").replace(Regex("[^a-z0-9\\u0B80-\\u0BFF_-]+"), "-").replace(Regex("^-+|-+$"), "").take(30)

/** Every tag in use, most used first (allTags in search.ts). */
internal fun allTagNames(st: State): List<String> {
    val m = LinkedHashMap<String, Int>()
    for (t in st.tasks) for (g in t.tags.orEmpty()) m[g] = (m[g] ?: 0) + 1
    return m.entries.sortedWith(compareBy<Map.Entry<String, Int>>({ -it.value }, { it.key })).map { it.key }
}

/** "Tags": chips "#tag" you can remove, a box where comma, space or Enter adds one (12 at most), and known tags to tap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagField(value: List<String>, onChange: (List<String>) -> Unit, known: List<String>) {
    var text by remember { mutableStateOf("") }
    fun add(raw: String) {
        val t = normTag(raw)
        if (t.isNotEmpty() && t !in value) onChange((value + t).take(12))
        text = ""
    }
    Field("Tags") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            if (value.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                for (t in value) Box(Modifier.heightIn(min = Space.tap).clickable(role = Role.Button) { onChange(value - t) }.semantics { contentDescription = "Remove tag $t" }, contentAlignment = Alignment.Center) {
                    Row(Modifier.clip(CircleShape).background(Lc.panel2).border(1.dp, Lc.line2, CircleShape).padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("#$t", style = MaterialTheme.typography.labelLarge)
                        Icon(Icons.Outlined.Close, null, Modifier.padding(start = 6.dp).size(16.dp), tint = Lc.muted)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                LTextField(
                    text, { v -> if (v.isNotEmpty() && (v.last() == ',' || v.last().isWhitespace())) add(v) else text = v }, Modifier.weight(1f),
                    placeholder = if (value.isNotEmpty()) "Add tag" else "e.g. office", description = "Add tag",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add(text) }),
                )
                IconButton({ add(text) }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Add, contentDescription = "Add this tag") }
            }
            val sugg = known.filter { it !in value && (text.isEmpty() || it.startsWith(normTag(text))) }.take(6)
            if (sugg.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                for (t in sugg) Box(Modifier.heightIn(min = Space.tap).clickable(role = Role.Button) { add(t) }, contentAlignment = Alignment.Center) {
                    Text("#$t", style = MaterialTheme.typography.labelLarge, color = Lc.muted, modifier = Modifier.clip(CircleShape).border(1.dp, Lc.line2, CircleShape).padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
    }
}

/** "Steps": list with tick, editable name and a menu (move up / down / delete); an "Add a step" box; "done with steps" checkbox. A template has no ticks: [onDoneWith] is null there. [onTyping] tells of a step typed but not added yet. */
@Composable
internal fun StepsField(
    steps: List<TaskStep>?, doneWithSteps: Boolean?, onSteps: (List<TaskStep>?) -> Unit, onDoneWith: ((Boolean?) -> Unit)?, onTyping: (String) -> Unit = {},
) {
    var text by remember { mutableStateOf("") }
    val list = steps.orEmpty()
    fun put(l: List<TaskStep>) = onSteps(l.ifEmpty { null })
    fun add() { val n = text.trim(); if (n.isNotEmpty()) { put(list + TaskStep(Ids.uid(), n, false)); text = ""; onTyping("") } }
    fun move(i: Int, dir: Int) { val j = i + dir; if (i in list.indices && j in list.indices) put(list.toMutableList().also { val x = it[i]; it[i] = it[j]; it[j] = x }) }
    Field("Steps") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            list.forEachIndexed { i, s -> androidx.compose.runtime.key(s.id) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onDoneWith != null) GlassCheck(s.done, Modifier.semantics { contentDescription = "Done: ${s.title}" }, onChange = { put(list.map { x -> if (x.id == s.id) x.copy(done = !x.done) else x }) })
                    LTextField(s.title, { v -> put(list.map { x -> if (x.id == s.id) x.copy(title = v) else x }) }, Modifier.weight(1f), description = "Step name")
                    MoreMenu("More for step ${s.title}", listOf(
                        MoreItem("Move up", null, { move(i, -1) }, hidden = i == 0),
                        MoreItem("Move down", null, { move(i, 1) }, hidden = i == list.lastIndex),
                        MoreItem("Delete step", null, { put(list.filter { x -> x.id != s.id }) }, danger = true),
                    ))
                }
            } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                LTextField(text, { text = it; onTyping(it) }, Modifier.weight(1f), placeholder = "Add a step", description = "New step",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }))
                IconButton({ add() }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Add, contentDescription = "Add step") }
            }
            if (list.isNotEmpty() && onDoneWith != null) ToggleRow("Mark the task done when all steps are ticked", doneWithSteps == true, { onDoneWith(if (it) true else null) })
        }
    }
}

/** "Starts after": tasks this one waits for, with a search box for active tasks (6 hits) and a loop guard. [unnamed]: hidden tasks, which stay in the list without being shown. */
@Composable
internal fun BlockersField(t: Task, all: List<Task>, unnamed: List<String> = emptyList(), onChange: (List<String>?) -> Unit) {
    var q by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val chosen = t.blockedBy.orEmpty() - unnamed.toSet()
    val byId = all.associateBy { it.id }
    val needle = q.trim().lowercase()
    val hits = if (needle.isEmpty()) emptyList() else all.filter { it.status == TaskStatus.ACTIVE && it.id != t.id && it.id !in chosen && it.title.lowercase().contains(needle) }.take(6)
    fun pick(x: Task) {
        val withSelf = if (all.any { it.id == t.id }) all else all + t
        if (Blocking.wouldCycle(withSelf, t.id, x.id)) { note = "\"${x.title}\" already waits on this task, so it would loop."; return }
        note = ""; q = ""
        onChange(Blocking.addBlocker(t, x.id).blockedBy)
    }
    Field("Starts after") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            for (id in chosen) Row(
                Modifier.fillMaxWidth().clip(Corners.Box).background(Lc.panel2).padding(start = Space.md), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(byId[id]?.title ?: "Removed task", Modifier.weight(1f).padding(vertical = Space.sm), style = MaterialTheme.typography.bodyLarge)
                IconButton({ onChange(Blocking.removeBlocker(t, id).blockedBy) }, Modifier.size(Space.tap)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Remove ${byId[id]?.title ?: "blocker"}", tint = Lc.muted)
                }
            }
            LTextField(q, { q = it; note = "" }, placeholder = "Search tasks to wait for", description = "Search tasks to wait for")
            for (x in hits) Text(
                x.title, Modifier.fillMaxWidth().heightIn(min = Space.tap).clip(Corners.Box).clickable(role = Role.Button) { pick(x) }.padding(horizontal = Space.md, vertical = 12.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (needle.isNotEmpty() && hits.isEmpty()) Note("No matching active tasks.")
            if (note.isNotEmpty()) Note(note)
        }
    }
}

/** fmtDuration (focus.ts): "45 min", "1 h 30 min". */
internal fun fmtMinutes(min: Int): String = if (min < 60) "$min min" else "${min / 60} h${if (min % 60 != 0) " ${min % 60} min" else ""}"
