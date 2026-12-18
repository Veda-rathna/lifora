package com.lifora.app.ui.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import com.lifora.app.domain.Parsed
import com.lifora.app.domain.Quick
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.voice.MicButton
import com.lifora.app.ui.voice.MicStatus
import com.lifora.app.ui.voice.rememberMic
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Ids
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.Payment
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.SubStatus
import com.lifora.app.model.Subscription
import com.lifora.app.model.TimeUnit
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.CheckRow
import com.lifora.app.ui.components.ChoiceChips
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.components.OptionSheet
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

// ---------- expense ----------

private const val MORE = "\u0000more"

/** "Add expense" / "Edit expense". [initial] is a ready draft for a new expense (quick add full form). */
@Composable
fun ExpenseForm(expense: ManualExpense?, onClose: () -> Unit, initial: ManualExpense? = null) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.currency
    var e by remember { mutableStateOf(expense ?: initial?.let { if (it.id.isBlank()) it.copy(id = Ids.uid()) else it } ?: ManualExpense(Ids.uid(), today(), 0.0, "food")) }
    var allCats by remember { mutableStateOf(false) }
    val hint = if (expense == null && e.amount > 0) Finance.budgetHint(state, e.categoryId ?: "", e.amount) else null
    val catName = state.categories.find { it.id == e.categoryId }?.name ?: hint?.name

    AddSheet(
        title = if (expense != null) "Edit expense" else "Add expense", onClose = onClose, saveEnabled = e.amount > 0,
        onSave = {
            app.update { st ->
                st.copy(manualExpenses = st.manualExpenses.replaceOrAddFirst({ it.id == e.id }, e))
            }
            app.toast(if (expense != null) "Expense saved" else "Expense added"); onClose()
        },
        deleteLabel = if (expense != null) "Delete" else null,
        onDelete = { app.update { st -> st.copy(manualExpenses = st.manualExpenses.filter { it.id != e.id }) }; app.toast("Expense deleted"); onClose() },
    ) {
        AmountField(if (e.amount == 0.0) null else e.amount, { e = e.copy(amount = it ?: 0.0) }, label = "Amount", currency = cur)
        if (expense == null) {
            // "Say it, e.g. Petrol 500": the words are read like Quick add; an expense fills amount, date, category and note
            val mic = rememberMic(onText = { t ->
                val r = Quick.parseEntry(t, today(), state)
                if (r is Parsed.Expense) e = e.copy(amount = r.amount, date = r.date, categoryId = r.categoryId ?: e.categoryId, note = r.note.ifEmpty { null })
            })
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                MicButton(mic, label = "Say it, e.g. Petrol 500")
                Text("Or say it, e.g. \"Petrol 500\"", style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.weight(1f))
            }
            MicStatus(mic)
        }
        // the 5 most used categories as chips, the rest behind "More..."
        val top = run {
            val n = HashMap<String, Int>()
            for (x in state.manualExpenses) x.categoryId?.takeIf { it.isNotEmpty() }?.let { n[it] = (n[it] ?: 0) + 1 }
            val order = state.categories.withIndex().sortedWith(compareBy({ -(n[it.value.id] ?: 0) }, { it.index })).take(5).map { it.value }
            val sel = state.categories.find { it.id == e.categoryId }
            if (sel != null && sel !in order) order.take(4) + sel else order
        }
        val rest = state.categories.filter { it !in top }
        Field("Category") {
            ChoiceChips(top.map { it.id to it.name } + (if (rest.isNotEmpty()) listOf(MORE to "More\u2026") else emptyList()), e.categoryId ?: "", { v -> if (v == MORE) allCats = true else e = e.copy(categoryId = v) })
        }
        if (allCats) OptionSheet("All categories", rest.map { it.id to it.name }, e.categoryId, { allCats = false }) { e = e.copy(categoryId = it); allCats = false }
        if (hint != null) {
            if (hint.over) Note("This puts $catName ${money(-hint.after, cur)} over budget", bad = true)
            else Note("${hint.name} budget: ${money(hint.left, cur)} left, ${hint.daysLeft} ${if (hint.daysLeft == 1) "day" else "days"} to go")
        }
        Grid2(
            { DateField(e.date, { v -> if (v != null) e = e.copy(date = v) }, label = "Date") },
            { LTextField(e.note ?: "", { e = e.copy(note = it.ifEmpty { null }) }, label = "Note", placeholder = "e.g. Vegetables") },
        )
    }
}

// ---------- income ----------

private val INCOME_LABEL = linkedMapOf("salary" to "Salary", "business" to "Business", "freelance" to "Freelance", "rent" to "Rent", "interest" to "Interest", "other" to "Other income")

/**
 * "Add income" / "Edit income". [initial] is a ready draft for a new income (quick add); with it the form starts with "Repeats" off.
 */
@Composable
fun IncomeForm(income: IncomeSource?, onClose: () -> Unit, initial: IncomeSource? = null) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.currency
    var i by remember {
        val base = IncomeSource(
            id = Ids.uid(), name = "Salary", type = "salary", amount = 0.0, every = 1, unit = TimeUnit.MONTH,
            nextDate = Dates.addMonths(today().take(8) + "01", 1), active = true, receipts = emptyList(), createdAt = today(),
        )
        // as the web { ...defaults, ...initial }: the draft's fields over the defaults (repeat, next date, createdAt stay filled in)
        mutableStateOf(
            income ?: initial?.let { p ->
                p.copy(
                    id = p.id.ifBlank { base.id }, every = p.every ?: base.every, unit = p.unit ?: base.unit,
                    nextDate = p.nextDate ?: base.nextDate, createdAt = p.createdAt.ifBlank { base.createdAt },
                )
            } ?: base,
        )
    }
    var repeat by remember { mutableStateOf(if (income != null) (income.every ?: 0) != 0 else initial == null) }
    var receivedNow by remember { mutableStateOf(income == null) }
    var recvDate by remember { mutableStateOf(today()) }
    val ok = i.name.trim().isNotEmpty() && i.amount > 0

    AddSheet(
        title = if (income != null) "Edit income" else "Add income", onClose = onClose, saveEnabled = ok,
        onSave = {
            var out = if (repeat) i.copy(name = i.name.trim(), anchorDay = i.nextDate?.takeIf { it.isNotEmpty() }?.let { Engine.anchorDayOf(it) })
            else i.copy(name = i.name.trim(), every = null, unit = null, nextDate = null, active = false)
            if (receivedNow) out = out.copy(receipts = listOf(Payment(Ids.uid(), recvDate, out.amount)) + out.receipts)
            app.update { st -> st.copy(incomes = st.incomes.replaceOrAddFirst({ it.id == out.id }, out)) }
            app.toast(if (income != null) "Income saved" else "Income added"); onClose()
        },
        deleteLabel = if (income != null) "Delete" else null,
        onDelete = {
            app.scope.launch {
                if (app.ask("Delete this income?", "Its history is deleted too.", ok = "Delete", danger = true)) {
                    app.update { st -> st.copy(incomes = st.incomes.filter { it.id != i.id }) }; onClose()
                }
            }
        },
    ) {
        ChoiceChips(INCOME_LABEL.map { it.key to it.value }, i.type, { t ->
            i = i.copy(type = t, name = if (i.name.isEmpty() || i.name in INCOME_LABEL.values) INCOME_LABEL[t]!! else i.name)
        })
        Grid2(
            { LTextField(i.name, { i = i.copy(name = it) }, label = "Name") },
            { AmountField(if (i.amount == 0.0) null else i.amount, { i = i.copy(amount = it ?: 0.0) }, label = "Amount", currency = cur, placeholder = "e.g. 45,000") },
        )
        CheckRow("Repeats (salary, rent, interest)", repeat, { repeat = it })
        if (repeat) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            NumberField(i.every ?: 1, { i = i.copy(every = it ?: 1) }, label = "Every", min = 1, max = 99)
            SelectField(listOf(TimeUnit.WEEK to "weeks", TimeUnit.MONTH to "months", TimeUnit.YEAR to "years"), i.unit ?: TimeUnit.MONTH, { i = i.copy(unit = it) }, sheetTitle = "Repeat unit")
            DateField(i.nextDate, { i = i.copy(nextDate = it) }, label = "Next payment date", optional = true)
        }
        if (income == null) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            CheckRow("Already received on", receivedNow, { receivedNow = it })
            if (receivedNow) DateField(recvDate, { v -> if (v != null) recvDate = v }, label = "Received on", max = today())
        }
        if (income != null && income.receipts.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                androidx.compose.material3.Text("Received", style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                for (p in income.receipts.take(24)) Note("${Dates.nice(p.date, true)} \u00B7 ${money(p.amount, cur)}")
            }
        }
    }
}

// ---------- received money ----------

private val RECEIVED_LABEL = linkedMapOf("onetime" to "One-time", "gift" to "Gift", "refund" to "Refund", "cashback" to "Cashback", "reimbursed" to "Reimbursed")
private val RECEIVED_FROM_HINT = mapOf(
    "onetime" to "Anyone, e.g. Dad, a friend, a client", "gift" to "e.g. Uncle, friends", "refund" to "e.g. Amazon, IRCTC",
    "cashback" to "e.g. Credit card, Paytm", "reimbursed" to "e.g. Office",
)

/** "Add received money" / "Edit received money": one-time money, kept apart from income. */
@Composable
fun ReceivedForm(item: ReceivedMoney?, onClose: () -> Unit, initial: ReceivedMoney? = null) {
    val app = LocalApp.current
    val state = appState()
    var r by remember { mutableStateOf(item ?: initial?.let { if (it.id.isBlank()) it.copy(id = Ids.uid()) else it } ?: ReceivedMoney(Ids.uid(), today(), 0.0, "onetime", createdAt = today())) }
    AddSheet(
        title = if (item != null) "Edit received money" else "Add received money", onClose = onClose, saveEnabled = r.amount > 0,
        onSave = {
            val out = r.copy(from = r.from?.trim()?.ifEmpty { null }, note = r.note?.trim()?.ifEmpty { null })
            app.update { st -> st.copy(received = st.received.replaceOrAddFirst({ it.id == out.id }, out)) }
            app.toast(if (item != null) "Saved" else "Received money added"); onClose()
        },
        deleteLabel = if (item != null) "Delete" else null,
        onDelete = {
            val old = item!!
            app.update { st -> st.copy(received = st.received.filter { it.id != r.id }) }
            app.toast("Received money deleted") { app.update { st -> st.copy(received = listOf(old) + st.received) } }
            onClose()
        },
    ) {
        Note("For money you got one time, from anyone, that does not repeat. It is kept apart from your regular income and does not change your savings rate.")
        AmountField(if (r.amount == 0.0) null else r.amount, { r = r.copy(amount = it ?: 0.0) }, label = "Amount", currency = state.settings.currency)
        Field("Type (optional)") { ChoiceChips(RECEIVED_LABEL.map { it.key to it.value }, r.kind, { r = r.copy(kind = it) }) }
        Grid2(
            { LTextField(r.from ?: "", { r = r.copy(from = it) }, label = "From", placeholder = RECEIVED_FROM_HINT[r.kind] ?: "") },
            { DateField(r.date, { v -> if (v != null) r = r.copy(date = v) }, label = "Date") },
        )
        LTextField(r.note ?: "", { r = r.copy(note = it) }, label = "Note", placeholder = "e.g. For college fees, sold old bike")
    }
}

// ---------- subscription ----------

/** "New subscription" / "Edit subscription". */
@Composable
fun SubscriptionForm(sub: Subscription?, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.currency
    var s by remember {
        mutableStateOf(
            sub ?: Subscription(
                id = Ids.uid(), name = "", amount = 0.0, cycleEvery = 1, cycleUnit = TimeUnit.MONTH, nextRenewal = Dates.addMonths(today(), 1), status = SubStatus.ACTIVE,
                reminders = state.settings.subReminders, payments = emptyList(), createdAt = today(), categoryId = "entertainment",
            ),
        )
    }
    val ok = s.name.trim().isNotEmpty() && s.amount >= 0 && s.nextRenewal.isNotEmpty()
    AddSheet(
        title = if (sub != null) "Edit subscription" else "New subscription", onClose = onClose, saveEnabled = ok,
        onSave = {
            val out = s.copy(name = s.name.trim(), anchorDay = Engine.anchorDayOf(s.nextRenewal))
            app.update { st -> st.copy(subscriptions = st.subscriptions.replaceOrAddFirst({ it.id == out.id }, out)) }
            app.toast("Subscription saved"); onClose()
        },
        deleteLabel = if (sub != null) "Delete" else null,
        onDelete = {
            app.scope.launch {
                if (app.ask("Delete this subscription?", "Its payment history is deleted too.", ok = "Delete", danger = true)) {
                    app.update { st -> st.copy(subscriptions = st.subscriptions.filter { it.id != s.id }) }; onClose()
                }
            }
        },
    ) {
        LTextField(s.name, { s = s.copy(name = it) }, label = "Name", placeholder = "e.g. Netflix, gym, broadband")
        Grid2(
            { AmountField(if (s.amount == 0.0) null else s.amount, { s = s.copy(amount = it ?: 0.0) }, label = "Amount", currency = cur) },
            {
                SelectField(
                    listOf(SubStatus.TRIAL to "Free trial", SubStatus.ACTIVE to "Active", SubStatus.PAUSED to "Paused", SubStatus.CANCELLED to "Cancelled"), s.status,
                    { v -> s = s.copy(status = v, cancelledAt = if (v == SubStatus.CANCELLED) today() else null) }, label = "Status",
                )
            },
        )
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            NumberField(s.cycleEvery, { s = s.copy(cycleEvery = it ?: 1) }, label = "Billed every", min = 1, max = 99, hint = "(3 months = quarterly)")
            SelectField(listOf(TimeUnit.DAY to "days", TimeUnit.WEEK to "weeks", TimeUnit.MONTH to "months", TimeUnit.YEAR to "years"), s.cycleUnit, { s = s.copy(cycleUnit = it) }, sheetTitle = "Billing unit")
        }
        Grid2(
            { DateField(s.nextRenewal, { v -> if (v != null) s = s.copy(nextRenewal = v) }, label = "Next renewal date") },
            if (s.status == SubStatus.TRIAL) ({ DateField(s.trialEnds, { v -> s = s.copy(trialEnds = v, nextRenewal = v?.ifEmpty { null } ?: s.nextRenewal) }, label = "Trial ends", optional = true) }) else null,
            { CategoryField(state, s.categoryId, { s = s.copy(categoryId = it) }) },
            {
                LTextField(
                    s.paymentLabel ?: "", { v -> s = s.copy(paymentLabel = v.replace(Regex("\\d{9,}"), "").ifEmpty { null }) },
                    label = "Paid with", hint = "A label only, never a full card number", placeholder = "e.g. HDFC card, UPI",
                )
            },
        )
        CheckRow("Autopay: paid automatically by bank or card (recorded as paid on the renewal date)", s.autopay == true, { s = s.copy(autopay = it) })
        OffsetsField(s.reminders, { s = s.copy(reminders = it) }, "Remind me (days before)")
        if (sub != null && sub.payments.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                androidx.compose.material3.Text("Payments", style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                for (p in sub.payments) Note("${Dates.nice(p.date, true)} \u00B7 ${money(p.amount, cur)}")
            }
        }
    }
}
