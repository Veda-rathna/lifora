package com.lifora.app.ui.add

import com.lifora.app.ui.theme.Lc
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.lifora.app.domain.Quick
import com.lifora.app.domain.Edition
import com.lifora.app.model.Subscription
import com.lifora.app.ui.components.SecondaryButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.domain.Accounts
import com.lifora.app.domain.Bills
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Ids
import com.lifora.app.domain.money
import com.lifora.app.model.Task
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.DaysBeforeField
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import kotlinx.coroutines.launch

/**
 * "New bill": a name, an amount, the day it is due, and whether it comes once or again. One that comes again is kept as a repeating expense ([RepeatForm]), one that comes
 * once as a task with an amount ([Bills.once]). [bill] is such a task to edit; [prefill] is a draft for a new bill (quick add).
 */
@Composable
fun BillForm(bill: Task?, onClose: () -> Unit, prefill: Task? = null) =
    if (bill == null) NewBill(false, onClose, prefill) else PartsSheet(billParts(bill, onClose), onClose)

/** [typed]: what was filled in already as the other kind. */
@Composable
internal fun billParts(bill: Task?, onClose: () -> Unit, prefill: Task? = null, typed: Subscription? = null): FormParts {
    val app = LocalApp.current
    val state = appState()
    // the task a bill that comes once is kept in, with all it has besides
    val base = remember { bill ?: (prefill ?: Task(id = "", title = "")).copy(id = Ids.uid(), recurrence = null, createdAt = today()) }
    var s by remember {
        val from = bill ?: prefill
        val new = newRepeat(state)
        mutableStateOf(
            if (from == null || typed != null) new.copy(categoryId = "bills".takeIf { id -> state.categories.any { it.id == id } }, autopay = null, reminders = state.settings.subReminders).typed(typed, today())
            else new.copy(
                name = from.title, amount = from.amount ?: 0.0, foreign = from.foreign, categoryId = from.categoryId, nextRenewal = from.dueDate ?: if (bill == null) today() else "", autopay = from.autopay,
                reminders = if (bill == null) state.settings.subReminders else from.reminders, notes = from.notes, accountId = if (bill == null) new.accountId else from.accountId,
                cycleEvery = from.recurrence?.every ?: new.cycleEvery, cycleUnit = from.recurrence?.unit ?: new.cycleUnit,
            ),
        )
    }
    var again by remember { mutableStateOf(bill == null && (prefill == null || prefill.recurrence != null || typed != null)) }
    var more by remember { mutableStateOf(false) }
    return FormParts(
        title = if (bill != null) "Edit bill" else "New bill", saveEnabled = s.name.isNotBlank() && s.amount > 0 && (bill != null || s.nextRenewal.isNotEmpty()),
        missing = if (s.name.isBlank()) "Add a name" else if (s.amount <= 0) "Add an amount" else "Pick the due date",
        onSave = {
            if (again) {
                val out = s.copy(name = s.name.trim(), anchorDay = Engine.anchorDayOf(s.nextRenewal))
                app.update { st -> st.copy(subscriptions = listOf(out) + st.subscriptions) }
            } else {
                val out = Bills.once(base, s)
                app.update { st -> st.copy(tasks = st.tasks.replaceOrAddFirst({ it.id == out.id }, formEdit(bill, out, st.tasks.find { it.id == out.id }))) }
            }
            app.toast(if (bill != null) "Bill saved" else "Bill added"); onClose()
        },
        deleteLabel = if (bill != null) "Delete" else null,
        onDelete = if (bill != null) ({
            app.scope.launch {
                if (app.ask("Delete this bill?", ok = "Delete", danger = true)) {
                    app.delete("Bill deleted", bill.attachments) { st -> st.copy(tasks = Blocking.dropBlocker(st.tasks.filter { it.id != bill.id }, bill.id)) }; onClose()
                }
            }
        }) else null,
        draft = s,
    ) {
        LTextField(s.name, { s = s.copy(name = it) }, label = "Name", placeholder = "e.g. Electricity, school fees")
        Grid2(
            { MoneyField(Paid(s.amount, s.foreign), { s = s.copy(amount = it.amount, foreign = it.foreign) }, today(), label = "Amount", coming = true) { s = s.copy(accountId = accountFor(state, s.accountId, it)) } },
            { DateField(s.nextRenewal.ifEmpty { null }, { v -> if (v != null) s = s.copy(nextRenewal = v).let { if (Engine.runsOn(it, v)) it else it.copy(ends = null) } }, label = "Due date") },
        )
        if (bill == null) Segmented(listOf(false to "Once", true to "Repeats"), again, { again = it })
        if (again) RepeatFields(s, { s = it }, s.nextRenewal)
        else ToggleRow("Autopay", s.autopay == true, { s = s.copy(autopay = it) }, sub = if (s.autopay == true) "Marked paid on the due date" else "Waits for your tick")
        MoreDetails(more, { more = it }) {
            CategoryField(state, s.categoryId, { s = s.copy(categoryId = it) })
            AccountField(state, s.accountId, { id -> s = s.copy(accountId = id); paidWith(app.session.rates, state, id, Paid(s.amount, s.foreign), today())?.let { s = s.copy(amount = it.amount, foreign = it.foreign) } }, "Paid from", Accounts.payable(state))
            if (s.autopay != true) DaysBeforeField(s.reminders, { s = s.copy(reminders = it) }, label = "Remind me before")
        }
        bill?.recurrence?.let { r -> if (Edition.money) Text("Repeats: ${Quick.describeRepeat(r)}", style = MaterialTheme.typography.bodySmall, color = Lc.muted) }
        if (bill != null && !Edition.money) SecondaryButton("Open as task", { onClose(); app.go(Tab.TASKS, bill.id) })
    }
}
