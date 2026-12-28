package com.lifora.app.ui.add

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.domain.Accounts
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Ids
import com.lifora.app.domain.money
import com.lifora.app.model.Payment
import com.lifora.app.model.State
import com.lifora.app.model.SubKind
import com.lifora.app.model.SubStatus
import com.lifora.app.model.Subscription
import com.lifora.app.model.TimeUnit
import com.lifora.app.ui.components.DaysBeforeField
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.IntervalField
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import kotlinx.coroutines.launch

/** A repeating expense to start from: every month, added by itself. */
internal fun newRepeat(state: State) = Subscription(
    id = Ids.uid(), name = "", amount = 0.0, nextRenewal = today(), kind = SubKind.EXPENSE, autopay = true,
    reminders = state.settings.taskReminders, createdAt = today(), accountId = Accounts.defaultFrom(state),
)

/** "every month", "every 2 weeks". */
internal fun repeatWords(s: Subscription): String = "every " + Dates.unitLabel(s.cycleEvery, s.cycleUnit).removePrefix("1 ")

/** How an expense repeats: in the expense form and in the form of a repeating expense. [from]: the date it is counted from. */
@Composable
internal fun RepeatFields(s: Subscription, onChange: (Subscription) -> Unit, from: String) {
    IntervalField(s.cycleEvery, { onChange(s.copy(cycleEvery = it)) }, s.cycleUnit, { onChange(s.copy(cycleUnit = it)) },
        listOf(TimeUnit.DAY to "days", TimeUnit.WEEK to "weeks", TimeUnit.MONTH to "months", TimeUnit.YEAR to "years"), "Every", max = 99)
    DateField(s.ends, { onChange(s.copy(ends = it?.ifEmpty { null })) }, label = "Last date", optional = true, min = from)
    ToggleRow("Autopay", s.autopay == true, { onChange(s.copy(autopay = it)) }, sub = if (s.autopay == true) "Added to your expenses on its day" else "Waits for your tick, then it is added")
}

/** "New repeating expense" / "Edit repeating expense": rent, fees, house help and anything else that comes back and is not a subscription. */
@Composable
fun RepeatForm(item: Subscription?, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var s by remember { mutableStateOf(item ?: newRepeat(state).copy(categoryId = "bills".takeIf { id -> state.categories.any { it.id == id } })) }
    var more by remember { mutableStateOf(false) }
    val paid = remember(state.manualExpenses) { state.manualExpenses.filter { it.repeatId == s.id }.sortedByDescending { it.date }.take(24) }
    AddSheet(
        title = if (item != null) "Edit repeating expense" else "New repeating expense", onClose = onClose, saveEnabled = s.name.isNotBlank() && s.amount > 0,
        missing = if (s.name.isBlank()) "Add a name" else "Add an amount",
        onSave = {
            val out = s.copy(name = s.name.trim(), anchorDay = if (item != null && item.nextRenewal == s.nextRenewal) s.anchorDay else Engine.anchorDayOf(s.nextRenewal))
            app.update { st -> st.copy(subscriptions = st.subscriptions.replaceOrAddFirst({ it.id == out.id }, formEdit(item, out, st.subscriptions.find { it.id == out.id }))) }
            app.toast("Repeating expense saved"); onClose()
        },
        deleteLabel = if (item != null) "Delete" else null,
        onDelete = {
            app.scope.launch {
                if (app.ask("Delete this repeating expense?", "What was already spent stays in your expenses.", ok = "Delete", danger = true)) {
                    app.delete("Repeating expense deleted") { st -> st.copy(subscriptions = st.subscriptions.filter { it.id != s.id }) }; onClose()
                }
            }
        },
    ) {
        LTextField(s.name, { s = s.copy(name = it) }, label = "Name", placeholder = "e.g. House rent, school fees, milk")
        Grid2(
            { MoneyField(Paid(s.amount, s.foreign), { s = s.copy(amount = it.amount, foreign = it.foreign) }, today(), label = "Amount", coming = true) { s = s.copy(accountId = accountFor(state, s.accountId, it)) } },
            { CategoryField(state, s.categoryId, { s = s.copy(categoryId = it) }) },
        )
        DateField(s.nextRenewal, { v -> if (v != null) s = s.copy(nextRenewal = v).let { if (Engine.runsOn(it, v)) it else it.copy(ends = null) } }, label = "Next date")
        RepeatFields(s, { s = it }, s.nextRenewal)
        AccountField(state, s.accountId, { id -> s = s.copy(accountId = id); paidWith(app.session.rates, state, id, Paid(s.amount, s.foreign), today())?.let { s = s.copy(amount = it.amount, foreign = it.foreign) } }, "Paid from", Accounts.payable(state))
        if (item != null) SelectField(
            listOf(SubStatus.ACTIVE to "Active", SubStatus.PAUSED to "Paused", SubStatus.CANCELLED to "Ended"), s.status,
            { v -> s = s.copy(status = v, cancelledAt = if (v == SubStatus.CANCELLED) today() else null, ends = s.ends.takeIf { v == SubStatus.CANCELLED || Engine.runsOn(s, s.nextRenewal) }) }, label = "Status",
        )
        if (s.autopay != true || paid.isNotEmpty()) MoreDetails(more, { more = it }) {
            if (s.autopay != true) DaysBeforeField(s.reminders, { s = s.copy(reminders = it) }, label = "Remind me before")
            if (paid.isNotEmpty()) PaymentList("Payments", paid.map { Payment(it.id, it.date, it.amount, foreign = it.foreign) }, state.settings.money)
        }
    }
}
