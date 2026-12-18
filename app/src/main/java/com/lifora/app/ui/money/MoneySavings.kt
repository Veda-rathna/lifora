package com.lifora.app.ui.money

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.withStyle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Bills
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.model.Payment
import com.lifora.app.model.SavingsGoal
import com.lifora.app.model.State
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.add.Grid2List
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.RingProgress
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

private val GOAL_COLORS = listOf("#6fd6ff", "#6be3b0", "#ffc15e", "#b69cff", "#ff8fa3")

/** Savings (inventory 5.12). [goalId] is the goal being edited (also set by focus), [adding] opens the new-goal form. */
internal fun LazyListScope.goalsItems(state: State, goalId: String?, setGoalId: (String?) -> Unit, adding: Boolean, setAdding: (Boolean) -> Unit) {
    item("goals") { GoalsBody(state, goalId, setGoalId, adding, setAdding) }
}

@Composable
private fun GoalsBody(state: State, goalId: String?, setGoalId: (String?) -> Unit, adding: Boolean, setAdding: (Boolean) -> Unit) {
    val goals = state.savingsGoals
    var dep by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val cols = if (screenWidthDp() >= 700) 2 else 1
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        if (goals.isNotEmpty()) CardGrid(listOf(
            { StatTile("Saved so far", fm(goals.sumOf { Bills.goalInfo(it).saved }, state)) },
            { StatTile("Still to save", fm(goals.sumOf { Bills.goalInfo(it).left }, state)) },
        ))
        if (goals.isEmpty()) TipEmpty("money-savings", { setAdding(true) })
        else for (row in goals.chunked(cols)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            for (g in row) Box(Modifier.weight(1f)) { GoalCard(g, state, { setGoalId(g.id) }, { dep = g.id to false }, { dep = g.id to true }) }
            if (row.size < cols) Box(Modifier.weight(cols - row.size.toFloat())) {}
        }
    }
    val editing = goals.find { it.id == goalId }
    if (adding || editing != null) GoalForm(editing, { setAdding(false); setGoalId(null) })
    dep?.let { (id, out) -> goals.find { it.id == id }?.let { DepositForm(it, out) { dep = null } } }
}

@Composable
private fun GoalCard(g: SavingsGoal, state: State, onOpen: () -> Unit, onAdd: () -> Unit, onTakeOut: () -> Unit) {
    val i = Bills.goalInfo(g)
    val life = state.goals.find { it.savingsGoalId == g.id }
    LCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(Space.lg)) {
        Row(
            Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onOpen), horizontalArrangement = Arrangement.spacedBy(Space.lg), verticalAlignment = Alignment.CenterVertically,
        ) {
            RingProgress(i.pct.toFloat(), "${Math.round(i.pct * 100)}%", size = 84.dp, stroke = 7.dp, color = Lc.accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(g.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        append(fm(i.saved, state))
                        withStyle(androidx.compose.ui.text.SpanStyle(color = Lc.muted)) { append(" of ${fm(g.target, state)}") }
                    }, style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    if (i.done) "Reached. Well done." else if (!g.targetDate.isNullOrEmpty()) "${fm(Math.ceil(i.perMonth ?: 0.0), state)}/month to reach it by ${Dates.nice(g.targetDate, true)}"
                    else if (i.eta != null) "At this pace: ${Dates.nice(i.eta, true)}" else "Add money to see when you will get there",
                    style = MaterialTheme.typography.bodySmall, color = Lc.muted,
                )
                if (life != null) Text("Part of ${life.name}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                if (i.late && i.eta != null) Text("Behind: at this pace you reach it on ${Dates.nice(i.eta, true)}", style = MaterialTheme.typography.bodySmall, color = Lc.warn)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            RowButton("Add money", onAdd, primary = false, icon = Icons.Outlined.Add)
            MoreMenu("More for ${g.name}", listOf(MoreItem("Take out", Icons.Outlined.Remove, onTakeOut)))
        }
    }
}

// ---------- forms ----------

/** "New savings goal" / "Edit goal". */
@Composable
internal fun GoalForm(goal: SavingsGoal?, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.currency
    var g by remember {
        mutableStateOf(goal ?: SavingsGoal(id = Ids.uid(), name = "", target = 0.0, color = GOAL_COLORS[state.savingsGoals.size % GOAL_COLORS.size], deposits = emptyList(), createdAt = Dates.today()))
    }
    var start by remember { mutableStateOf<Double?>(null) }
    val accounts = state.accounts.filter { it.archived != true && !it.liability }
    AddSheet(
        title = if (goal != null) "Edit goal" else "New savings goal", onClose = onClose, saveEnabled = g.name.trim().isNotEmpty() && g.target > 0,
        onSave = {
            val out = g.copy(name = g.name.trim(), deposits = if (goal == null && (start ?: 0.0) != 0.0) listOf(Payment(Ids.uid(), Dates.today(), start!!)) else g.deposits)
            app.update { st ->
                val i = st.savingsGoals.indexOfFirst { it.id == g.id }
                st.copy(savingsGoals = if (i >= 0) st.savingsGoals.toMutableList().also { it[i] = out } else st.savingsGoals + out)
            }
            app.toast("Goal saved"); onClose()
        },
        deleteLabel = if (goal != null) "Delete" else null,
        onDelete = {
            app.scope.launch {
                if (app.ask("Delete this goal?", ok = "Delete", danger = true)) {
                    app.update { st -> st.copy(savingsGoals = st.savingsGoals.filter { it.id != g.id }) }; onClose()
                }
            }
        },
    ) {
        LTextField(g.name, { g = g.copy(name = it) }, label = "Saving for", placeholder = "e.g. Japan trip 2027, emergency fund, new bike")
        Grid2List(listOfNotNull<@Composable () -> Unit>(
            { AmountField(if (g.target == 0.0) null else g.target, { g = g.copy(target = it ?: 0.0) }, label = "Target", currency = cur) },
            { DateField(g.targetDate, { g = g.copy(targetDate = it?.ifEmpty { null }) }, label = "By (optional)", optional = true) },
            if (accounts.isNotEmpty()) ({
                SelectField(
                    listOf("" to "Not in an account") + accounts.map { it.id to it.name }, g.accountId ?: "", { g = g.copy(accountId = it.ifEmpty { null }) },
                    label = "Kept in account", hint = "So it is not counted twice in net worth",
                )
            }) else null,
            if (goal == null) ({ AmountField(start, { start = it }, label = "Already saved (optional)", currency = cur) }) else null,
        ))
        if (goal != null && g.deposits.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text("Money in and out", style = MaterialTheme.typography.titleSmall)
                for (p in g.deposits.sortedByDescending { it.date }) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Text(Dates.nice(p.date, true), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    Text(if (p.amount >= 0) "Added" else "Taken out", style = MaterialTheme.typography.bodyMedium)
                    Text((if (p.amount >= 0) "+" else MINUS) + fm(Math.abs(p.amount), state), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = if (p.amount >= 0) Lc.ink else Lc.bad)
                    IconButton({ g = g.copy(deposits = g.deposits.filter { it.id != p.id }) }, Modifier.size(48.dp)) { Icon(Icons.Outlined.Close, "Remove this entry", Modifier.size(16.dp)) }
                }
                Note("Removed entries are gone once you press Save.")
            }
        }
    }
}

/** "Add to <goal>" / "Take out of <goal>". */
@Composable
internal fun DepositForm(goal: SavingsGoal, withdraw: Boolean, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var amt by remember { mutableStateOf<Double?>(null) }
    var date by remember { mutableStateOf(Dates.today()) }
    AddSheet(
        title = "${if (withdraw) "Take out of" else "Add to"} ${goal.name}", onClose = onClose, saveEnabled = (amt ?: 0.0) != 0.0,
        onSave = {
            val v = amt ?: return@AddSheet
            app.update { st ->
                st.copy(savingsGoals = st.savingsGoals.map { if (it.id == goal.id) it.copy(deposits = listOf(Payment(Ids.uid(), date, if (withdraw) -v else v)) + it.deposits) else it })
            }
            app.toast(if (withdraw) "Withdrawal saved" else "Added to ${goal.name}"); onClose()
        },
    ) {
        Grid2(
            { AmountField(amt, { amt = it }, label = "Amount", currency = state.settings.currency) },
            { DateField(date, { v -> if (v != null) date = v }, label = "Date", max = Dates.today()) },
        )
    }
}
