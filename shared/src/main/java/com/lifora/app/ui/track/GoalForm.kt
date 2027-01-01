package com.lifora.app.ui.track

import com.lifora.app.ui.add.MoreDetails
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.domain.money
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.GoalNumbers
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Wishes
import com.lifora.app.model.Goal
import com.lifora.app.model.SavingsGoal
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.Wish
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.CheckRow
import com.lifora.app.ui.components.ColorField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.FormFooter
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.TSheet
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

private const val NEW_SAVING = "__new"

/** "New goal" / "Edit goal" (Goals.tsx GoalForm). [goal] is the goal to edit (null = new). [from]: the wish of the bucket list that becomes this new goal. */
@Composable
fun GoalForm(goal: Goal?, onClose: () -> Unit, from: Wish? = null) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.money
    var g by remember { mutableStateOf(goal ?: Goal(id = Ids.uid(), name = from?.name.orEmpty(), note = from?.note, color = TRACK_COLORS[state.goals.size % TRACK_COLORS.size], createdAt = Dates.today())) }
    var saving by remember { mutableStateOf(goal?.savingsGoalId ?: if ((from?.cost ?: 0.0) > 0) NEW_SAVING else "") }
    var newTarget by remember { mutableStateOf(from?.cost) }
    var more by remember { mutableStateOf(!g.areaId.isNullOrEmpty() || saving.isNotEmpty() || !g.note.isNullOrEmpty()) }
    var pick by remember { mutableStateOf<String?>(null) }
    // the number that is open: its id, or NEW
    var number by remember { mutableStateOf<String?>(null) }
    val live = if (goal != null) state.goals.find { it.id == goal.id } ?: goal else null
    val tasks = state.tasks.filter { it.goalId == g.id && it.status != TaskStatus.ARCHIVED }
    val habits = state.habits.filter { it.goalId == g.id && it.archived != true }
    val freeSavings = state.savingsGoals.filter { s -> s.id == goal?.savingsGoalId || state.goals.none { it.savingsGoalId == s.id && it.id != g.id } }

    fun save() {
        if (g.name.trim().isEmpty()) return
        var out = g.copy(name = g.name.trim(), note = g.note?.trim()?.ifEmpty { null }, savingsGoalId = if (saving.isNotEmpty() && saving != NEW_SAVING) saving else null)
        app.update { st ->
            var s = st
            val nt = newTarget
            if (saving == NEW_SAVING && nt != null && nt != 0.0) {
                val sg = SavingsGoal(id = Ids.uid(), name = out.name, target = nt, targetDate = out.targetDate?.takeIf { it.isNotEmpty() }, color = out.color, deposits = emptyList(), createdAt = Dates.today())
                s = s.copy(savingsGoals = s.savingsGoals + sg)
                out = out.copy(savingsGoalId = sg.id)
            }
            if (from != null) s = s.copy(bucket = s.bucket.map { if (it.id == from.id) it.copy(goalId = out.id) else it })
            val i = s.goals.indexOfFirst { it.id == out.id }
            s.copy(goals = if (i >= 0) s.goals.toMutableList().also { it[i] = com.lifora.app.ui.add.formEdit(goal, out, it[i]) } else s.goals + out)
        }
        app.toast(if (goal != null) "Goal saved" else "Goal added")
        onClose()
    }

    fun link(kind: String, ids: List<String>) = app.update { st ->
        if (kind == "tasks") st.copy(tasks = st.tasks.map { if (it.id in ids) it.copy(goalId = g.id) else if (it.goalId == g.id) it.copy(goalId = null) else it })
        else st.copy(habits = st.habits.map { if (it.id in ids) it.copy(goalId = g.id) else if (it.goalId == g.id) it.copy(goalId = null) else it })
    }
    fun unlink(kind: String, id: String) = app.update { st ->
        if (kind == "tasks") st.copy(tasks = st.tasks.map { if (it.id == id) it.copy(goalId = null) else it })
        else st.copy(habits = st.habits.map { if (it.id == id) it.copy(goalId = null) else it })
    }

    fun markDone() {
        app.scope.launch {
            val archive = habits.isNotEmpty() && app.ask(
                "Archive its habits too?", "${habits.size} linked habit${if (habits.size == 1) "" else "s"} will move to Archived. Their streaks are kept.", ok = "Archive habits", cancel = "Keep habits",
            )
            app.update { was ->
                val st = Wishes.withGoal(was, g.id, true)
                st.copy(
                    goals = st.goals.map { if (it.id == g.id) it.copy(done = true, doneAt = Dates.today()) else it },
                    habits = if (archive) st.habits.map { if (it.goalId == g.id) it.copy(archived = true) else it } else st.habits,
                )
            }
            app.toast("Goal done. Well done.")
            onClose()
        }
    }
    fun remove() {
        app.scope.launch {
            if (!app.ask("Delete this goal?", "Its tasks, habits and savings goal are kept, just no longer linked.", ok = "Delete", danger = true)) return@launch
            app.delete("Goal deleted") { was ->
                val st = Wishes.withoutGoal(was, g.id)
                st.copy(
                    goals = st.goals.filter { it.id != g.id },
                    tasks = st.tasks.map { if (it.goalId == g.id) it.copy(goalId = null) else it },
                    habits = st.habits.map { if (it.goalId == g.id) it.copy(goalId = null) else it },
                )
            }
            onClose()
        }
    }

    TSheet(if (goal != null) "Edit goal" else "New goal", onClose, footer = {
        val named = g.name.trim().isNotEmpty()
        FormFooter(
            onClose, "Save", { save() }, named && (saving != NEW_SAVING || (newTarget ?: 0.0) > 0), if (goal != null) "Delete" else null, { remove() }, true, "Cancel",
            if (named) "Add how much to save" else "Name the goal",
        )
    }) {
        LTextField(g.name, { g = g.copy(name = it) }, label = "Goal", placeholder = "e.g. Japan 2027")
        Grid2(
            { DateField(g.targetDate, { g = g.copy(targetDate = it) }, label = "Target date (optional)", optional = true) },
            { ColorField(g.color, { g = g.copy(color = it) }, label = "Colour") },
        )
        if (goal != null) {
            for (line in progressLines(state, live ?: goal)) Cap(line)
            ToggleRow("Done", live?.done == true, { on ->
                if (on) markDone() else {
                    app.update { st -> Wishes.withGoal(st, g.id, false).copy(goals = st.goals.map { if (it.id == g.id) it.copy(done = false, doneAt = null) else it }) }
                    onClose()
                }
            })
        }
        CardTitle("Numbers")
        if (g.numbers.isNullOrEmpty()) Text("Something you can measure, such as km, kg or pages.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        else for (n in g.numbers.orEmpty()) Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Edit ${n.name}") { number = n.id }.heightIn(min = Space.tap), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(n.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Cap("${GoalNumbers.text(n.start)} to ${GoalNumbers.text(n.target, n)}")
        }
        SecondaryButton("Add a number", { number = NEW })
        MoreDetails(more, { more = it }, sub = "Area, savings goal, note") {
            AreaSelectField(state, g.areaId, { g = g.copy(areaId = it) })
            SelectField(
                listOf("" to "None") + freeSavings.map { it.id to it.name } + (NEW_SAVING to "Create a new savings goal"), saving, { saving = it },
                label = "Savings goal", placeholder = "None",
            )
            if (saving == NEW_SAVING) AmountField(newTarget, { newTarget = it }, label = "Amount to save", hint = "A savings goal with this name, colour and date is created", currency = cur)
            LTextField(g.note ?: "", { g = g.copy(note = it.ifEmpty { null }) }, label = "Note", singleLine = false, minLines = 2)
        }
        if (goal != null) {
            CardTitle("Linked tasks")
            if (tasks.isEmpty()) Text("No tasks linked.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            else for (t in tasks) LinkRow(t.title) { unlink("tasks", t.id) }
            SecondaryButton("Link tasks", { pick = "tasks" })
            CardTitle("Linked habits")
            if (habits.isEmpty()) Text("No habits linked.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            else for (h in habits) LinkRow(h.name) { unlink("habits", h.id) }
            SecondaryButton("Link habits", { pick = "habits" })
        }
    }
    number?.let { id ->
        val all = g.numbers.orEmpty()
        GoalNumberForm(all.find { it.id == id }, { n -> g = g.copy(numbers = if (all.any { it.id == n.id }) all.map { if (it.id == n.id) n else it } else all + n) }, { g = g.copy(numbers = all.filter { it.id != id }.ifEmpty { null }) }) { number = null }
    }
    if (pick == "tasks") LinkPicker("Link tasks", state.tasks.filter { (it.status == TaskStatus.ACTIVE || it.goalId == g.id) && it.status != TaskStatus.ARCHIVED }.map { it.id to it.title }, tasks.map { it.id }, { link("tasks", it) }) { pick = null }
    if (pick == "habits") LinkPicker("Link habits", state.habits.filter { it.archived != true }.map { it.id to it.name }, habits.map { it.id }, { link("habits", it) }) { pick = null }
}

@Composable
private fun LinkRow(title: String, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        IconButton(onRemove) { Icon(Icons.Outlined.Close, "Remove $title", tint = Lc.muted) }
    }
}

/** A checkbox list of items in a sheet ("Link tasks", "Link habits"). */
@Composable
private fun LinkPicker(title: String, items: List<Pair<String, String>>, chosen: List<String>, onSave: (List<String>) -> Unit, onClose: () -> Unit) {
    var sel by remember { mutableStateOf(chosen.toSet()) }
    TSheet(title, onClose, footer = {
        Spacer(Modifier.weight(1f))
        GhostButton("Cancel", onClose)
        PrimaryButton("Save", { onSave(sel.toList()); onClose() })
    }) {
        if (items.isEmpty()) Text("Nothing to pick.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        else for ((id, label) in items) CheckRow(label, id in sel, { on -> sel = if (on) sel + id else sel - id })
    }
}
