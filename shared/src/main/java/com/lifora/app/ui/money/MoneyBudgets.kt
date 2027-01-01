package com.lifora.app.ui.money

import com.lifora.app.domain.APP
import com.lifora.app.ui.components.tight
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.add.MoreDetails
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.MoveWall
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.domain.money
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Ids
import com.lifora.app.ui.Tips
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.tasks.tipIcon
import com.lifora.app.model.Budget
import com.lifora.app.model.State
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.CheckRow
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private val PERIOD_LABEL = linkedMapOf("week" to "Weekly", "month" to "Monthly", "quarter" to "Quarterly", "year" to "Yearly", "custom" to "Custom dates")

// ---------- list (5.6) ----------

internal fun LazyListScope.budgetsItems(state: State, onEdit: (Budget) -> Unit, onNew: () -> Unit, cols: Int) {
    item("bud-suggest-host") { SuggestHost(state, onNew) }
    if (state.budgets.isEmpty()) return
    val sorted = state.budgets.sortedByDescending { Finance.budgetInfo(state, it).pct }
    item("bud-wall") { MoveWall("budgets", sorted.map { b -> b.id to { BudgetCard(b, state, onEdit) } }, cols, gap = Space.sm, across = Space.md, lines = true) }
    if (hasRoom(cols)) item("bud-room") { BudgetsRoom(state, cols) }
    else unbudgetedDonut(state, Dates.today())?.let { (_, chart) -> item("bud-donut") { chart() } }
}

/** The empty state or the "Budgets" heading with its menu; owns the suggest sheet. */
@Composable
private fun SuggestHost(state: State, onNew: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (state.budgets.isEmpty()) {
        val tip = Tips.of("money-budgets")
        // Lifora can only suggest after a full month of spending; until then the button makes a budget by hand
        val known = remember(state.manualExpenses, state.tasks, state.subscriptions) { Finance.suggestBudgets(state).rows.isNotEmpty() }
        EmptyState(tip.title, tip.text, tip.example, if (known) "Set up from my spending" else tip.actionLabel, if (known) ({ open = true }) else onNew, tipIcon(tip.icon))
    } else if (tight()) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        CardTitle("Budgets")
        GhostButton("Set up from my spending", { open = true })
    } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CardTitle("Budgets", Modifier.weight(1f))
        GhostButton("Set up from my spending", { open = true })
    }
    if (open) SuggestBudgets { open = false }
}

@Composable
private fun BudgetCard(b: Budget, state: State, onOpen: (Budget) -> Unit) {
    val info = Finance.budgetInfo(state, b)
    val over = info.left < 0
    val fast = !over && info.state != "over" && info.projected > info.limit
    ProgressCard(
        b.name, info.pct, if (info.state == "over") Lc.bad else Lc.accent, fm(info.spent, state), fm(info.limit, state),
        if (over) "${fm(-info.left, state)} over budget" else if (fast) "At this pace: ${fm(Math.round(info.projected).toDouble(), state)} by ${Dates.nice(info.range.to)}" else "${fm(info.left, state)} left",
        if (over) Lc.bad else if (fast) Lc.warn else Lc.muted, onClick = { onOpen(b) },
    )
}

// ---------- form (5.6) ----------

/** "New budget" / "Edit budget". */
@Composable
internal fun BudgetForm(budget: Budget?, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val today = Dates.today()
    var b by remember { mutableStateOf(budget ?: Budget(id = Ids.uid(), name = "", amount = 0.0, period = "month", createdAt = today)) }
    val ok = b.amount > 0 && (b.period != "custom" || (!b.start.isNullOrEmpty() && !b.end.isNullOrEmpty() && b.start!! <= b.end!!))
    var more by remember { mutableStateOf(budget?.warnAt != null && budget.warnAt != 0.8) }
    val warn = Math.round((b.warnAt ?: 0.8) * 100).toInt()
    AddSheet(
        title = if (budget != null) "Edit budget" else "New budget", onClose = onClose, saveEnabled = ok,
        missing = if (b.amount <= 0) "Add a limit" else if (b.start.isNullOrEmpty()) "Pick a From date" else if (b.end.isNullOrEmpty()) "Pick a To date" else "Pick a later To date",
        onSave = {
            val cat = state.categories.find { it.id == b.categoryId }
            val out = b.copy(name = b.name.trim().ifEmpty { cat?.name ?: "All spending" })
            app.update { st ->
                val i = st.budgets.indexOfFirst { it.id == out.id }
                st.copy(budgets = if (i >= 0) st.budgets.toMutableList().also { it[i] = out } else st.budgets + out)
            }
            app.toast("Budget saved"); onClose()
        },
        deleteLabel = if (budget != null) "Delete" else null,
        onDelete = {
            val old = budget!!
            app.delete("Budget deleted") { st -> st.copy(budgets = st.budgets.filter { it.id != old.id }) }
            onClose()
        },
    ) {
        if (budget != null) {
            val info = Finance.budgetInfo(state, budget)
            Note(
                "${Dates.nice(info.range.from)} to ${Dates.nice(info.range.to)}" +
                    (if (info.left >= 0) " \u00B7 ${fm(Math.round(info.perDay).toDouble(), state)}/day for ${info.daysLeft} days" else "") +
                    (if (info.carried > 0) " \u00B7 ${fm(info.carried, state)} carried over" else ""),
            )
        }
        SelectField(PERIOD_LABEL.map { it.key to it.value }, b.period, { p ->
                b = b.copy(
                    period = p, rollover = if (p == "month") b.rollover else null,
                    start = if (p == "custom") b.start ?: today else null, end = if (p == "custom") b.end ?: Dates.addDays(today, 29) else null,
                )
            }, label = "Time period")
        if (b.period == "custom") Grid2(
            { DateField(b.start, { v -> if (v != null) b = b.copy(start = v) }, label = "From", max = b.end) },
            { DateField(b.end, { v -> if (v != null) b = b.copy(end = v) }, label = "To", min = b.start) },
        )
        Grid2(
            { SelectField(listOf("" to "All spending") + state.categories.map { it.id to it.name }, b.categoryId ?: "", { b = b.copy(categoryId = it.ifEmpty { null }) }, label = "Applies to") },
            { AmountField(if (b.amount == 0.0) null else b.amount, { b = b.copy(amount = it ?: 0.0) }, label = "Limit", currency = state.settings.money) },
        )
        LTextField(b.name, { b = b.copy(name = it) }, label = "Name (optional)", placeholder = "e.g. Diwali shopping")
        if (b.period == "month") ToggleRow("Carry over unspent money to next month", b.rollover == true, { b = b.copy(rollover = if (it) true else null) })
        MoreDetails(more, { more = it }, sub = "Warns you at $warn% and when the limit is crossed") {
            SelectField(listOf(50, 60, 70, 80, 90, 95).map { it.toString() to "$it%" }, warn.toString(), { b = b.copy(warnAt = it.toDouble() / 100) }, label = "Warn me at")
            Note("You'll get an alert at $warn% and when the limit is crossed.")
        }
    }
}

/** "Set up from my spending": suggested monthly budgets from the last full months. */
@Composable
private fun SuggestBudgets(onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.money
    val sug = remember { Finance.suggestBudgets(state) }
    val on = remember { mutableStateMapOf<String, Boolean>().also { m -> sug.rows.forEach { m[it.categoryId] = !it.hasBudget } } }
    val amt = remember { mutableStateMapOf<String, Double>().also { m -> sug.rows.forEach { m[it.categoryId] = it.suggested } } }
    val picked = sug.rows.filter { on[it.categoryId] == true && (amt[it.categoryId] ?: 0.0) > 0 }
    AddSheet(
        title = "Set up from my spending", onClose = onClose, saveEnabled = sug.fullMonths >= 1 && picked.isNotEmpty(),
        missing = if (sug.fullMonths < 1) "Add a month of expenses first" else if (sug.rows.isEmpty()) "Add more expenses first" else "Tick a category with an amount",
        saveLabel = "Create ${picked.size} ${if (picked.size == 1) "budget" else "budgets"}",
        onSave = {
            app.update { st ->
                st.copy(budgets = st.budgets + picked.map {
                    Budget(id = Ids.uid(), name = it.name, categoryId = it.categoryId, amount = amt[it.categoryId] ?: 0.0, period = "month", createdAt = Dates.today())
                })
            }
            app.toast("${picked.size} budget${if (picked.size > 1) "s" else ""} created"); onClose()
        },
    ) {
        if (sug.fullMonths < 1) Note("Add expenses for a month first, then $APP can suggest budgets.")
        else if (sug.rows.isEmpty()) Note("No category has enough spending to suggest a budget yet.")
        else {
            Note("Based on your average over the last ${sug.fullMonths} full ${if (sug.fullMonths == 1) "month" else "months"}. Change any amount before you create them.")
            for (r in sug.rows) Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                CheckRow(
                    r.name, on[r.categoryId] == true, { on[r.categoryId] = it },
                    sub = "you spend about ${fm(Math.round(r.avg).toDouble(), state)}/month" + (if (r.hasBudget) " \u00B7 has a budget" else ""),
                )
                Box(Modifier.padding(start = Space.xl)) {
                    AmountField(amt[r.categoryId]?.takeIf { it != 0.0 }, { amt[r.categoryId] = it ?: 0.0 }, currency = cur)
                }
            }
        }
    }
}
