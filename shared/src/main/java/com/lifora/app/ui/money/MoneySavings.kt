package com.lifora.app.ui.money

import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.MoveWall
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.pageColumns
import com.lifora.app.domain.money
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Remove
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
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.StatItem
import com.lifora.app.ui.components.StatPanel
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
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
    val cols = if (IS_COMPUTER) pageColumns() else if (screenWidthDp() >= 700) 2 else 1
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        val stats = listOfNotNull(
            goals.sumOf { Bills.goalInfo(it).saved }.takeIf { it != 0.0 }?.let { StatItem("Saved so far", fm(it, state)) },
            goals.sumOf { Bills.goalInfo(it).left }.takeIf { it != 0.0 }?.let { StatItem("Still to save", fm(it, state)) },
        )
        if (stats.isNotEmpty()) StatPanel(stats)
        if (goals.isEmpty()) TipEmpty("money-savings", { setAdding(true) })
        else MoveWall("savings", goals.map { g -> g.id to { GoalCard(g, state, { setGoalId(g.id) }, { dep = g.id to false }, { dep = g.id to true }) } }, cols, lines = true)
        if (hasRoom(cols)) SavingsRoom(state, cols) else savingsDonut(state)?.second?.invoke()
    }
    val editing = goals.find { it.id == goalId }
    if (adding || editing != null) GoalForm(editing, { setAdding(false); setGoalId(null) })
    dep?.let { (id, out) -> goals.find { it.id == id }?.let { DepositForm(it, out) { dep = null } } }
}

@Composable
private fun GoalCard(g: SavingsGoal, state: State, onOpen: () -> Unit, onAdd: () -> Unit, onTakeOut: () -> Unit) {
    val i = Bills.goalInfo(g)
    val behind = !i.done && i.late && i.eta != null
    ProgressCard(
        g.name, i.pct, Lc.accent, fm(i.saved, state), fm(g.target, state),
        if (i.done) "Reached. Well done." else if (behind) "Behind: at this pace, ${Dates.nice(i.eta, true)}"
        else if (!g.targetDate.isNullOrEmpty()) "${fm(Math.ceil(i.perMonth ?: 0.0), state)}/month to reach it by ${Dates.nice(g.targetDate, true)}"
        else if (i.eta != null) "At this pace: ${Dates.nice(i.eta, true)}" else "Add money to see when you will get there",
        if (behind) Lc.warn else Lc.muted, onClick = onOpen,
    ) {
        GlassIconButton(Icons.Outlined.Add, "Add money", onAdd)
        MoreMenu("More for ${g.name}", listOf(MoreItem("Take out", Icons.Outlined.Remove, onTakeOut), MoreItem("Edit", Icons.Outlined.Edit, onOpen)))
    }
}

// ---------- forms ----------

/** "New savings goal" / "Edit goal". */
@Composable
internal fun GoalForm(goal: SavingsGoal?, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.money
    var g by remember {
        mutableStateOf(goal ?: SavingsGoal(id = Ids.uid(), name = "", target = 0.0, color = GOAL_COLORS[state.savingsGoals.size % GOAL_COLORS.size], deposits = emptyList(), createdAt = Dates.today()))
    }
    var start by remember { mutableStateOf<Double?>(null) }
    val accounts = state.accounts.filter { it.archived != true && !it.liability }
    AddSheet(
        title = if (goal != null) "Edit goal" else "New savings goal", onClose = onClose, saveEnabled = g.name.trim().isNotEmpty() && g.target > 0,
        missing = if (g.name.trim().isEmpty()) "Say what you save for" else "Add a target",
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
                    app.delete("Savings goal deleted") { st -> st.copy(savingsGoals = st.savingsGoals.filter { it.id != g.id }) }; onClose()
                }
            }
        },
    ) {
        state.goals.find { it.savingsGoalId == g.id }?.let { Note("Part of ${it.name}") }
        if (goal != null && goal.targetDate != null) Bills.goalInfo(goal).let { if (!it.done && it.late && it.eta != null) Note("${fm(Math.ceil(it.perMonth ?: 0.0), state)}/month to reach it by ${Dates.nice(goal.targetDate, true)}") }
        LTextField(g.name, { g = g.copy(name = it) }, label = "Saving for", placeholder = "e.g. emergency fund")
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
                CardTitle("Money in and out")
                for (p in g.deposits.sortedByDescending { it.date }) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Column(Modifier.weight(1f)) {
                        Text(if (p.amount >= 0) "Added" else "Taken out", style = MaterialTheme.typography.bodyMedium)
                        Text(Dates.nice(p.date, true), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    }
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
        title = "${if (withdraw) "Take out of" else "Add to"} ${goal.name}", onClose = onClose, saveEnabled = (amt ?: 0.0) != 0.0, missing = "Add an amount",
        onSave = {
            val v = amt ?: return@AddSheet
            app.update { st ->
                st.copy(savingsGoals = st.savingsGoals.map { if (it.id == goal.id) it.copy(deposits = listOf(Payment(Ids.uid(), date, if (withdraw) -v else v)) + it.deposits) else it })
            }
            app.toast(if (withdraw) "Withdrawal saved" else "Added to ${goal.name}"); onClose()
        },
    ) {
        Grid2(
            { AmountField(amt, { amt = it }, label = "Amount", currency = state.settings.money) },
            { DateField(date, { v -> if (v != null) date = v }, label = "Date", max = Dates.today()) },
        )
    }
}
