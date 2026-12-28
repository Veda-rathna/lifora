package com.lifora.app.ui.add

import com.lifora.app.domain.money
import com.lifora.app.domain.MoneyStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lifora.app.domain.Accounts
import com.lifora.app.domain.Bills
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Foreigns
import com.lifora.app.domain.Ids
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.Payment
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.SubStatus
import com.lifora.app.model.Subscription
import com.lifora.app.model.TimeUnit
import com.lifora.app.ui.components.DaysBeforeField
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.IntervalField
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.voice.VoiceButton
import kotlinx.coroutines.launch

// ---------- expense ----------

/** "Add expense" / "Edit expense". [initial] is a ready draft for a new expense (quick add full form). */
@Composable
fun ExpenseForm(expense: ManualExpense?, onClose: () -> Unit, initial: ManualExpense? = null) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.money
    var e by remember { mutableStateOf(expense ?: (initial?.let { if (it.id.isBlank()) it.copy(id = Ids.uid()) else it } ?: ManualExpense(Ids.uid(), today(), 0.0, "food")).let { it.copy(accountId = it.accountId ?: Accounts.defaultFrom(state)) }) }
    // an expense that comes from a repeating one already repeats; any other can start to
    val from = e.repeatId?.let { id -> state.subscriptions.find { it.id == id } }
    var again by remember { mutableStateOf<Subscription?>(null) }
    val hint = if (expense == null && e.amount > 0) Finance.budgetHint(state, e.categoryId ?: "", e.amount) else null
    val catName = state.categories.find { it.id == e.categoryId }?.name ?: hint?.name

    AddSheet(
        title = if (expense != null) "Edit expense" else "Add expense", onClose = onClose, saveEnabled = e.amount > 0, missing = "Add an amount",
        onSave = {
            val rule = again?.copy(name = e.note?.trim()?.ifEmpty { null } ?: state.categories.find { it.id == e.categoryId }?.name ?: "Expense")
            app.update { st ->
                val saved = st.copy(manualExpenses = st.manualExpenses.replaceOrAddFirst({ it.id == e.id }, e))
                if (rule == null) saved else Bills.startRepeating(saved, e, rule)
            }
            app.toast(if (rule != null) "Saved, repeats ${repeatWords(rule)}" else if (expense != null) "Expense saved" else "Expense added"); onClose()
        },
        deleteLabel = if (expense != null) "Delete" else null,
        onDelete = {
            val id = expense!!.id
            app.delete("Expense deleted") { st -> st.copy(manualExpenses = st.manualExpenses.filter { it.id != id }) }
            onClose()
        },
    ) {
        Field("Amount") {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                MoneyField(Paid(e.amount, e.foreign), { e = e.copy(amount = it.amount, foreign = it.foreign) }, e.date, Modifier.weight(1f)) { e = e.copy(accountId = accountFor(state, e.accountId, it)) }
                // saying it instead closes this form, so only while nothing is filled in
                if (expense == null && Paid(e.amount, e.foreign).typed == 0.0 && e.note.isNullOrEmpty()) VoiceButton(money = true, onOpen = onClose)
            }
        }
        // most used categories first
        val cats = run {
            val n = state.manualExpenses.groupingBy { it.categoryId ?: "" }.eachCount()
            state.categories.sortedByDescending { n[it.id] ?: 0 }
        }
        // nothing to choose from (every category deleted): no empty field
        if (cats.isNotEmpty()) SelectField(cats.map { it.id to it.name }, e.categoryId ?: "", { e = e.copy(categoryId = it) }, label = "Category", placeholder = "Choose a category")
        AccountField(state, e.accountId, { id -> e = e.copy(accountId = id); paidWith(app.session.rates, state, id, Paid(e.amount, e.foreign), e.date)?.let { e = e.copy(amount = it.amount, foreign = it.foreign) } }, "Paid from", Accounts.payable(state), date = e.date)
        if (hint != null) {
            if (hint.over) Note("This puts $catName ${money(-hint.after, cur)} over budget", bad = true)
            else Note("${hint.name} budget: ${money(hint.left, cur)} left, ${hint.daysLeft} ${if (hint.daysLeft == 1) "day" else "days"} to go")
        }
        Grid2(
            { DateField(e.date, { v -> if (v != null) e = e.copy(date = v) }, label = "Date") },
            { LTextField(e.note ?: "", { e = e.copy(note = it.ifEmpty { null }) }, label = "Note", placeholder = if (again != null) "e.g. Rent" else "e.g. Vegetables") },
        )
        if (from != null) Note("Comes from the repeating expense ${from.name}. Changes here are for this one only.")
        else {
            ToggleRow("Repeats", again != null, { on -> again = if (on) newRepeat(state) else null })
            again?.let { s -> RepeatFields(s, { again = it }, e.date) }
        }
    }
}

// ---------- income ----------

private val INCOME_LABEL = linkedMapOf("salary" to "Salary", "business" to "Business", "freelance" to "Freelance", "rent" to "Rent", "interest" to "Interest", "other" to "Other income")

/**
 * "Add income" / "Edit income". [initial] is a ready draft for a new income (quick add); with it the form starts with "Repeats" off.
 */
@Composable
fun IncomeForm(income: IncomeSource?, onClose: () -> Unit, initial: IncomeSource? = null) =
    if (income == null) NewIncome(false, onClose, initial) else PartsSheet(incomeParts(income, onClose), onClose)

@Composable
internal fun incomeParts(income: IncomeSource?, onClose: () -> Unit, initial: IncomeSource? = null): FormParts {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.money
    var i by remember {
        val base = IncomeSource(
            id = Ids.uid(), name = "Salary", type = "salary", amount = 0.0, every = 1, unit = TimeUnit.MONTH,
            nextDate = Dates.addMonths(today().take(8) + "01", 1), active = true, receipts = emptyList(), createdAt = today(),
        )
        // as the web { ...defaults, ...initial }: the draft's fields over the defaults (repeat, next date, createdAt stay filled in)
        mutableStateOf(
            (income ?: initial?.let { p ->
                p.copy(
                    id = p.id.ifBlank { base.id }, every = p.every ?: base.every, unit = p.unit ?: base.unit,
                    nextDate = p.nextDate ?: base.nextDate, createdAt = p.createdAt.ifBlank { base.createdAt },
                )
            } ?: base).let { if (income == null && it.accountId == null) it.copy(accountId = Accounts.defaultInto(state)) else it },
        )
    }
    var repeat by remember { mutableStateOf(if (income != null) (income.every ?: 0) != 0 else initial == null || initial.every != null) }
    // money that comes again is only set up; whether the first one is already here, the person says. Money that comes once is written down because it came
    var already by remember { mutableStateOf(false) }
    val receivedNow = income == null && (already || !repeat)
    var more by remember { mutableStateOf(false) }
    var recvDate by remember { mutableStateOf(today()) }
    val ok = i.name.trim().isNotEmpty() && i.amount > 0

    return FormParts(
        title = if (income != null) "Edit income" else "Add income", draft = if (repeat) i else i.copy(every = null, unit = null), saveEnabled = ok,
        missing = if (i.name.trim().isEmpty()) "Add a name" else "Add an amount",
        onSave = {
            var out = if (repeat) i.copy(name = i.name.trim(), anchorDay = i.nextDate?.takeIf { it.isNotEmpty() }?.let { Engine.anchorDayOf(it) })
            else i.copy(name = i.name.trim(), every = null, unit = null, nextDate = null, active = false)
            if (receivedNow) out = out.copy(receipts = listOf(Payment(Ids.uid(), recvDate, out.amount, out.accountId, if (repeat) Foreigns.again(out.foreign, out.amount) else out.foreign)) + out.receipts)
            app.update { st -> st.copy(incomes = st.incomes.replaceOrAddFirst({ it.id == out.id }, formEdit(income, out, st.incomes.find { it.id == out.id }))) }
            app.toast(if (income != null) "Income saved" else "Income added"); onClose()
        },
        deleteLabel = if (income != null) "Delete" else null,
        onDelete = {
            app.scope.launch {
                if (app.ask("Delete this income?", "Its history is deleted too.", ok = "Delete", danger = true)) {
                    app.delete("Income deleted") { st -> st.copy(incomes = st.incomes.filter { it.id != i.id }) }; onClose()
                }
            }
        },
    ) {
        SelectField(INCOME_LABEL.map { it.key to it.value }, i.type, { t ->
            i = i.copy(type = t, name = if (i.name.isEmpty() || i.name in INCOME_LABEL.values) INCOME_LABEL[t]!! else i.name)
        }, label = "Type")
        Grid2(
            { LTextField(i.name, { i = i.copy(name = it) }, label = "Name") },
            { MoneyField(Paid(i.amount, i.foreign), { i = i.copy(amount = it.amount, foreign = it.foreign) }, recvDate, label = "Amount", placeholder = "e.g. 45,000", coming = repeat) { i = i.copy(accountId = accountFor(state, i.accountId, it, true)) } },
        )
        AccountField(state, i.accountId, { id -> i = i.copy(accountId = id); paidWith(app.session.rates, state, id, Paid(i.amount, i.foreign), recvDate)?.let { i = i.copy(amount = it.amount, foreign = it.foreign) } }, "Into", Accounts.receivable(state), "Not into an account", if (income == null && receivedNow) recvDate else null)
        ToggleRow("Repeats", repeat, { repeat = it })
        if (repeat) {
            IntervalField(i.every ?: 1, { i = i.copy(every = it) }, i.unit ?: TimeUnit.MONTH, { i = i.copy(unit = it) },
                listOf(TimeUnit.WEEK to "weeks", TimeUnit.MONTH to "months", TimeUnit.YEAR to "years"), "Every", max = 99)
            DateField(i.nextDate, { i = i.copy(nextDate = it) }, label = "Next payment date", optional = true)
        }
        if (income == null) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            if (repeat) ToggleRow("Already received", already, { already = it }, sub = if (already) "Counted as income on this day" else "Nothing is counted until you mark it received")
            if (receivedNow) DateField(recvDate, { v -> if (v != null) recvDate = v }, label = "Received on", max = today())
        }
        if (income != null && income.receipts.isNotEmpty()) MoreDetails(more, { more = it }) {
            PaymentList("Received", income.receipts.take(24), cur)
        }
    }
}

/** Past payments, one per line. */
@Composable
internal fun PaymentList(title: String, list: List<Payment>, currency: MoneyStyle) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        for (p in list) Note(listOfNotNull(Dates.nice(p.date, true), money(p.amount, currency), Foreigns.meta(p.foreign, p.amount)).joinToString(" \u00B7 "))
    }
}

// ---------- received money ----------

private val RECEIVED_LABEL = linkedMapOf("onetime" to "One-time", "gift" to "Gift", "refund" to "Refund", "cashback" to "Cashback", "reimbursed" to "Reimbursed")
private val RECEIVED_FROM_HINT = mapOf(
    "onetime" to "e.g. Dad, a friend, a client", "gift" to "e.g. Uncle, friends", "refund" to "e.g. Amazon, IRCTC",
    "cashback" to "e.g. Credit card, Paytm", "reimbursed" to "e.g. Office",
)

/** "Add received money" / "Edit received money": one-time money, kept apart from income. */
@Composable
fun ReceivedForm(item: ReceivedMoney?, onClose: () -> Unit, initial: ReceivedMoney? = null) =
    if (item == null) NewIncome(true, onClose, received = initial) else PartsSheet(receivedParts(item, onClose), onClose)

@Composable
internal fun receivedParts(item: ReceivedMoney?, onClose: () -> Unit, initial: ReceivedMoney? = null): FormParts {
    val app = LocalApp.current
    val state = appState()
    var r by remember { mutableStateOf(item ?: (initial?.let { if (it.id.isBlank()) it.copy(id = Ids.uid()) else it } ?: ReceivedMoney(Ids.uid(), today(), 0.0, "onetime", createdAt = today())).let { it.copy(accountId = it.accountId ?: Accounts.defaultInto(state)) }) }
    return FormParts(
        title = if (item != null) "Edit received money" else "Add received money", draft = r, saveEnabled = r.amount > 0, missing = "Add an amount",
        onSave = {
            val out = r.copy(from = r.from?.trim()?.ifEmpty { null }, note = r.note?.trim()?.ifEmpty { null })
            app.update { st -> st.copy(received = st.received.replaceOrAddFirst({ it.id == out.id }, out)) }
            app.toast(if (item != null) "Saved" else "Received money added"); onClose()
        },
        deleteLabel = if (item != null) "Delete" else null,
        onDelete = {
            app.delete("Received money deleted") { st -> st.copy(received = st.received.filter { it.id != r.id }) }
            onClose()
        },
    ) {
        MoneyField(Paid(r.amount, r.foreign), { r = r.copy(amount = it.amount, foreign = it.foreign) }, r.date, label = "Amount") { r = r.copy(accountId = accountFor(state, r.accountId, it, true)) }
        SelectField(RECEIVED_LABEL.map { it.key to it.value }, r.kind ?: "", { r = r.copy(kind = it) }, label = "Type")
        Grid2(
            { LTextField(r.from ?: "", { r = r.copy(from = it) }, label = "From", placeholder = RECEIVED_FROM_HINT[r.kind] ?: "") },
            { DateField(r.date, { v -> if (v != null) r = r.copy(date = v) }, label = "Date") },
        )
        AccountField(state, r.accountId, { id -> r = r.copy(accountId = id); paidWith(app.session.rates, state, id, Paid(r.amount, r.foreign), r.date)?.let { r = r.copy(amount = it.amount, foreign = it.foreign) } }, "Into", Accounts.receivable(state), "Not into an account", r.date)
        LTextField(r.note ?: "", { r = r.copy(note = it) }, label = "Note", placeholder = "e.g. For college fees, sold old bike")
    }
}

// ---------- subscription ----------

/** "New subscription" / "Edit subscription". */
@Composable
fun SubscriptionForm(sub: Subscription?, onClose: () -> Unit) =
    if (sub == null) NewBill(true, onClose) else PartsSheet(subscriptionParts(sub, onClose), onClose)

/** [typed]: what was filled in already as the other kind. */
@Composable
internal fun subscriptionParts(sub: Subscription?, onClose: () -> Unit, typed: Subscription? = null): FormParts {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.money
    var s by remember {
        mutableStateOf(
            sub ?: Subscription(
                id = Ids.uid(), name = "", amount = 0.0, cycleEvery = 1, cycleUnit = TimeUnit.MONTH, nextRenewal = Dates.addMonths(today(), 1), status = SubStatus.ACTIVE,
                reminders = state.settings.subReminders, payments = emptyList(), createdAt = today(), categoryId = "entertainment", accountId = Accounts.defaultFrom(state),
            ).typed(typed, Dates.addMonths(today(), 1)),
        )
    }
    var more by remember { mutableStateOf(!s.paymentLabel.isNullOrEmpty() || s.reminders != state.settings.subReminders) }
    val ok = s.name.trim().isNotEmpty() && s.amount >= 0 && s.nextRenewal.isNotEmpty()
    return FormParts(
        title = if (sub != null) "Edit subscription" else "New subscription", draft = s, saveEnabled = ok,
        missing = if (s.name.trim().isEmpty()) "Add a name" else if (s.amount < 0) "Enter zero or more" else "Pick the next renewal date",
        onSave = {
            val out = s.copy(name = s.name.trim(), anchorDay = Engine.anchorDayOf(s.nextRenewal))
            app.update { st -> st.copy(subscriptions = st.subscriptions.replaceOrAddFirst({ it.id == out.id }, formEdit(sub, out, st.subscriptions.find { it.id == out.id }))) }
            app.toast("Subscription saved"); onClose()
        },
        deleteLabel = if (sub != null) "Delete" else null,
        onDelete = {
            app.scope.launch {
                if (app.ask("Delete this subscription?", "Its payment history is deleted too.", ok = "Delete", danger = true)) {
                    app.delete("Subscription deleted") { st -> st.copy(subscriptions = st.subscriptions.filter { it.id != s.id }) }; onClose()
                }
            }
        },
    ) {
        LTextField(s.name, { s = s.copy(name = it) }, label = "Name", placeholder = "e.g. Netflix, gym, broadband")
        val amount: @Composable () -> Unit = { MoneyField(Paid(s.amount, s.foreign), { s = s.copy(amount = it.amount, foreign = it.foreign) }, today(), label = "Amount", coming = true) { s = s.copy(accountId = accountFor(state, s.accountId, it)) } }
        val renewal: @Composable () -> Unit = { DateField(s.nextRenewal, { v -> if (v != null) s = s.copy(nextRenewal = v) }, label = "Next renewal date") }
        val trialEnds: @Composable () -> Unit = { DateField(s.trialEnds, { v -> s = s.copy(trialEnds = v, nextRenewal = v?.ifEmpty { null } ?: s.nextRenewal) }, label = "Trial ends", optional = true) }
        val every: @Composable () -> Unit = {
            IntervalField(s.cycleEvery, { s = s.copy(cycleEvery = it) }, s.cycleUnit, { s = s.copy(cycleUnit = it) },
                listOf(TimeUnit.DAY to "days", TimeUnit.WEEK to "weeks", TimeUnit.MONTH to "months", TimeUnit.YEAR to "years"), "Billed every", max = 99)
        }
        if (sub == null) {
            Grid2(amount, renewal)
            every()
            // a new one runs from today; paused and cancelled only come later
            ToggleRow("Free trial", s.status == SubStatus.TRIAL, { on -> s = if (on) s.copy(status = SubStatus.TRIAL) else s.copy(status = SubStatus.ACTIVE, trialEnds = null) }, sub = "Costs nothing until the trial ends")
            if (s.status == SubStatus.TRIAL) trialEnds()
        } else {
            Grid2(
                amount,
                {
                    SelectField(
                        listOf(SubStatus.TRIAL to "Free trial", SubStatus.ACTIVE to "Active", SubStatus.PAUSED to "Paused", SubStatus.CANCELLED to "Cancelled"), s.status,
                        { v -> s = s.copy(status = v, cancelledAt = if (v == SubStatus.CANCELLED) today() else null) }, label = "Status",
                    )
                },
            )
            every()
            Grid2(renewal, if (s.status == SubStatus.TRIAL) trialEnds else null)
        }
        AccountField(state, s.accountId, { id -> s = s.copy(accountId = id); paidWith(app.session.rates, state, id, Paid(s.amount, s.foreign), today())?.let { s = s.copy(amount = it.amount, foreign = it.foreign) } }, "Paid from", Accounts.payable(state))
        ToggleRow("Autopay", s.autopay == true, { s = s.copy(autopay = it) }, sub = "Recorded as paid on the renewal date")
        MoreDetails(more, { more = it }) {
            CategoryField(state, s.categoryId, { s = s.copy(categoryId = it) })
            LTextField(
                s.paymentLabel ?: "", { v -> s = s.copy(paymentLabel = v.replace(Regex("\\d{9,}"), "").ifEmpty { null }) },
                label = "Paid with", hint = "A label only, never a full card number", placeholder = "e.g. HDFC card, UPI",
            )
            DaysBeforeField(s.reminders, { s = s.copy(reminders = it) }, label = "Remind me before")
            if (sub != null && sub.payments.isNotEmpty()) PaymentList("Payments", sub.payments, cur)
        }
    }
}
