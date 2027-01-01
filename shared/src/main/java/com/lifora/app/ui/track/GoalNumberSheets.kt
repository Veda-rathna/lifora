package com.lifora.app.ui.track

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lifora.app.core.StateMerge
import com.lifora.app.domain.Dates
import com.lifora.app.domain.GoalNumbers
import com.lifora.app.domain.Ids
import com.lifora.app.model.Goal
import com.lifora.app.model.GoalNumber
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.FormFooter
import com.lifora.app.ui.components.GroupTitle
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.Sparkline
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.TSheet
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** The numbers of [goal] on its card, each with its bar; a tap writes down a new one. */
@Composable
internal fun GoalNumberRows(goal: Goal, color: Color, modifier: Modifier = Modifier) {
    val numbers = goal.numbers.orEmpty()
    if (numbers.isEmpty()) return
    var open by remember { mutableStateOf<String?>(null) }
    Column(modifier.fillMaxWidth()) {
        for (n in numbers) key(n.id) {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Log ${n.name}") { open = n.id }.heightIn(min = Space.tap),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Box(Modifier.weight(1f)) { Measure(n.name, GoalNumbers.line(n), GoalNumbers.part(n), color) }
                Icon(Icons.Outlined.Edit, null, Modifier.size(20.dp), tint = Lc.muted)
            }
        }
    }
    open?.let { LogNumberSheet(goal.id, it) { open = null } }
}

@Composable
private fun NumberField(text: String, onChange: (String) -> Unit, label: String, unit: String?, placeholder: String = "") = LTextField(
    text, onChange, label = label, placeholder = placeholder, suffix = unit?.trim()?.ifEmpty { null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    error = if (text.isNotBlank() && GoalNumbers.parse(text) == null) "Only a number" else null,
)

/** Writes down how a number of a goal is on a day, and shows how it went. */
@Composable
internal fun LogNumberSheet(goalId: String, numberId: String, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val goal = state.goals.find { it.id == goalId }
    val n = goal?.numbers?.find { it.id == numberId } ?: return
    val today = Dates.today()
    var text by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(today) }
    val value = GoalNumbers.parse(text)
    fun change(msg: String, f: (com.lifora.app.model.State) -> com.lifora.app.model.State) {
        val before = app.state
        app.update(f)
        val after = app.state
        app.toast(msg) { app.update { StateMerge.back(before, after, it) } }
    }
    fun save() {
        val v = value ?: return
        change("${n.name}: ${GoalNumbers.text(v, n)}") { GoalNumbers.log(it, goalId, numberId, date, v) }
        onClose()
    }
    TSheet(n.name, onClose, footer = { FormFooter(onClose, "Save", { save() }, value != null, null, null, false, "Cancel", "Enter a number") }) {
        Note("${GoalNumbers.line(n)}. Started at ${GoalNumbers.text(n.start, n)}.")
        Grid2({ NumberField(text, { text = it }, "How is it now?", n.unit) }, { DateField(date, { if (it != null) date = it }, label = "Day", max = today) })
        val all = GoalNumbers.entries(n)
        if (all.size > 1) Sparkline(all.map { it.second.toFloat() }, color = parseHexColor(goal.color), description = "${n.name} from ${GoalNumbers.text(all.first().second, n)} to ${GoalNumbers.text(all.last().second, n)}")
        if (all.isNotEmpty()) {
            GroupTitle("Written down")
            Column { for ((d, v) in all.asReversed().take(SHOWN)) key(d) {
                Row(Modifier.fillMaxWidth().heightIn(min = Space.tap), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Text(Dates.nice(d, true), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    Text(GoalNumbers.text(v, n), style = MaterialTheme.typography.bodyMedium)
                    IconButton({ change("Removed") { GoalNumbers.unlog(it, goalId, numberId, d) } }) { Icon(Icons.Outlined.Close, "Remove ${Dates.nice(d)}", tint = Lc.muted) }
                }
            } }
            if (all.size > SHOWN) Note("And ${all.size - SHOWN} older ones.")
        }
    }
}

private const val SHOWN = 30

/** A number of a goal: its name, unit, where it starts and where it should get to. The goal's form saves it. */
@Composable
internal fun GoalNumberForm(number: GoalNumber?, onSave: (GoalNumber) -> Unit, onRemove: () -> Unit, onClose: () -> Unit) {
    var n by remember { mutableStateOf(number ?: GoalNumber(Ids.uid(), "", target = 0.0)) }
    var start by remember { mutableStateOf(if (number == null) "" else GoalNumbers.text(number.start)) }
    var target by remember { mutableStateOf(if (number == null) "" else GoalNumbers.text(number.target)) }
    val from = if (start.isBlank()) 0.0 else GoalNumbers.parse(start); val to = GoalNumbers.parse(target)
    val missing = if (n.name.isBlank()) "Name the number" else if (from == null || to == null) "Add the target" else if (from == to) "Start and target are the same" else null
    TSheet(if (number == null) "New number" else "Edit number", onClose, footer = {
        FormFooter(onClose, "Done", { if (missing == null) { onSave(n.copy(name = n.name.trim(), unit = n.unit?.trim()?.ifEmpty { null }, start = from!!, target = to!!)); onClose() } }, missing == null,
            if (number != null) "Remove" else null, { onRemove(); onClose() }, false, "Cancel", missing)
    }) {
        Grid2({ LTextField(n.name, { n = n.copy(name = it) }, label = "What you measure", placeholder = "e.g. Longest run") }, { LTextField(n.unit.orEmpty(), { n = n.copy(unit = it) }, label = "Unit (optional)", placeholder = "e.g. km") })
        Grid2({ NumberField(start, { start = it }, "Starts at", n.unit, "0") }, { NumberField(target, { target = it }, "Target", n.unit) })
        Note("The target can also be lower than the start, such as a weight.")
    }
}
