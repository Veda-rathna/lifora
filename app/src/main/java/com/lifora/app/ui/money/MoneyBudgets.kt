package com.lifora.app.ui.money

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.withStyle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Ids
import com.lifora.app.model.Budget
import com.lifora.app.model.State
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.CheckRow
import com.lifora.app.ui.components.ChoiceChips
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.RingProgress
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private val PERIOD_LABEL = linkedMapOf("week" to "Weekly", "month" to "Monthly", "quarter" to "Quarterly", "year" to "Yearly", "custom" to "Custom dates")

// ---------- list (5.6) ----------

internal fun LazyListScope.budgetsItems(state: State, onEdit: (Budget) -> Unit, onAdd: () -> Unit, cols: Int) {
    item("bud-suggest-host") { SuggestHost(state.budgets.isEmpty(), onAdd) }
    if (state.budgets.isEmpty()) return
    val sorted = state.budgets.sortedByDescending { Finance.budgetInfo(state, it).pct }
    items(sorted.chunked(cols), key = { row -> row.first().id }) { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            for (b in row) Box(Modifier.weight(1f)) { BudgetCard(b, state, onEdit) }
            if (row.size < cols) Box(Modifier.weight(cols - row.size.toFloat())) {}
        }
    }
}

/** The empty tip (with "Set up from my spending") or the "Budgets" heading with that button; owns the suggest sheet. */
@Composable
private fun SuggestHost(empty: Boolean, onAdd: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (empty) Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        TipEmpty("money-budgets", onAdd)
        SecondaryButton("Set up from my spending", { open = true }, Modifier.fillMaxWidth())
    } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Budgets", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        GhostButton("Set up from my spending", { open = true })
    }
    if (open) SuggestBudgets { open = false }
}

@Composable
private fun BudgetCard(b: Budget, state: State, onOpen: (Budget) -> Unit) {
    val info = Finance.budgetInfo(state, b)
    val ring = if (info.state == "over") Lc.bad else Lc.accent
    val narrow = screenWidthDp() < 360
    LCard(Modifier.fillMaxWidth(), onClick = { onOpen(b) }) {
        val ringBox: @Composable () -> Unit = {
            RingProgress(info.pct.toFloat(), "${Math.round(info.pct * 100)}%\nused", size = 92.dp, stroke = 8.dp, color = ring, description = "${Math.round(info.pct * 100)}% used")
        }
        val body: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        append(b.name)
                        if (Finance.paceOver(info)) withStyle(androidx.compose.ui.text.SpanStyle(color = Lc.muted, fontSize = 12.sp, fontWeight = FontWeight.Normal)) { append("   Spending too fast") }
                    }, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text("${PERIOD_LABEL[b.period] ?: b.period} \u00B7 ${Dates.nice(info.range.from)} to ${Dates.nice(info.range.to)}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)) { append(fm(info.spent, state)) }
                        withStyle(androidx.compose.ui.text.SpanStyle(color = Lc.muted)) {
                            append(" of ${fm(info.limit, state)}")
                            if (info.carried > 0) append(" (${fm(b.amount, state)} + ${fm(info.carried, state)} carried over)")
                        }
                    }, style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    if (info.left >= 0) "${fm(info.left, state)} left \u00B7 ${fm(Math.round(info.perDay).toDouble(), state)}/day for ${info.daysLeft} days" else "${fm(-info.left, state)} over budget",
                    style = MaterialTheme.typography.bodySmall, color = if (info.left < 0) Lc.bad else Lc.ink,
                )
                if (info.state != "over" && info.projected > info.limit) {
                    Text("At this pace: ${fm(Math.round(info.projected).toDouble(), state)} by ${Dates.nice(info.range.to)}", style = MaterialTheme.typography.bodySmall, color = Lc.warn)
                }
            }
        }
        if (narrow) Column(verticalArrangement = Arrangement.spacedBy(Space.md)) { ringBox(); body(Modifier.fillMaxWidth()) }
        else Row(horizontalArrangement = Arrangement.spacedBy(Space.lg), verticalAlignment = Alignment.CenterVertically) { ringBox(); body(Modifier.weight(1f)) }
    }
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
    val warn = Math.round((b.warnAt ?: 0.8) * 100).toInt()
    AddSheet(
        title = if (budget != null) "Edit budget" else "New budget", onClose = onClose, saveEnabled = ok,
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
        onDelete = { app.update { st -> st.copy(budgets = st.budgets.filter { it.id != b.id }) }; app.toast("Budget deleted"); onClose() },
    ) {
        Field("Time period") {
            ChoiceChips(PERIOD_LABEL.map { it.key to it.value }, b.period, { p ->
                b = b.copy(
                    period = p, rollover = if (p == "month") b.rollover else null,
                    start = if (p == "custom") b.start ?: today else null, end = if (p == "custom") b.end ?: Dates.addDays(today, 29) else null,
                )
            })
        }
        if (b.period == "custom") Grid2(
            { DateField(b.start, { v -> if (v != null) b = b.copy(start = v) }, label = "From", max = b.end) },
            { DateField(b.end, { v -> if (v != null) b = b.copy(end = v) }, label = "To", min = b.start) },
        )
        Grid2(
            { SelectField(listOf("" to "All spending") + state.categories.map { it.id to it.name }, b.categoryId ?: "", { b = b.copy(categoryId = it.ifEmpty { null }) }, label = "Applies to") },
            { AmountField(if (b.amount == 0.0) null else b.amount, { b = b.copy(amount = it ?: 0.0) }, label = "Limit", currency = state.settings.currency) },
        )
        LTextField(b.name, { b = b.copy(name = it) }, label = "Name (optional)", placeholder = "e.g. Diwali shopping")
        SelectField(listOf(50, 60, 70, 80, 90, 95).map { it.toString() to "$it%" }, warn.toString(), { b = b.copy(warnAt = it.toDouble() / 100) }, label = "Warn me at")
        if (b.period == "month") CheckRow("Carry over unspent money to next month", b.rollover == true, { b = b.copy(rollover = if (it) true else null) })
        Note("You'll get an alert at $warn% and when the limit is crossed. Spending counts expenses you add, services, paid bills and subscription payments.")
    }
}

/** "Set up from my spending": suggested monthly budgets from the last full months. */
@Composable
private fun SuggestBudgets(onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.currency
    val sug = remember { Finance.suggestBudgets(state) }
    val on = remember { mutableStateMapOf<String, Boolean>().also { m -> sug.rows.forEach { m[it.categoryId] = !it.hasBudget } } }
    val amt = remember { mutableStateMapOf<String, Double>().also { m -> sug.rows.forEach { m[it.categoryId] = it.suggested } } }
    val picked = sug.rows.filter { on[it.categoryId] == true && (amt[it.categoryId] ?: 0.0) > 0 }
    AddSheet(
        title = "Set up from my spending", onClose = onClose, saveEnabled = sug.fullMonths >= 1 && picked.isNotEmpty(),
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
        if (sug.fullMonths < 1) Note("Add expenses for a month first, then Lifora can suggest budgets.")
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
