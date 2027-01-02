package com.lifora.app.ui.sheets

import com.lifora.app.domain.Edition
import com.lifora.app.platform.screen
import com.lifora.app.domain.money
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import com.lifora.app.domain.Accounts
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.MoneyTalk
import com.lifora.app.domain.Parsed
import com.lifora.app.domain.Quick
import com.lifora.app.model.Habit
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.Payment
import com.lifora.app.model.Priority
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.TaskStep
import com.lifora.app.ui.add.CategoryField
import com.lifora.app.ui.add.Grid2List
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.components.WIDE_DP
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.voice.VoiceButton
import kotlinx.coroutines.delay

private val HABIT_COLORS = listOf("#6fd6ff", "#6be3b0", "#ffc15e", "#ff8fa3", "#b69cff", "#8fbcff", "#f2a0c0")
internal val RECEIVED_TYPES = listOf("onetime" to "One-time", "gift" to "Gift", "refund" to "Refund", "cashback" to "Cashback", "reimbursed" to "Reimbursed")

/** What an entry can be, the most used first. */
private val KINDS get() = if (Edition.money) listOf("expense", "bill", "income", "received") else listOf("task", "habit")

private fun needsAmount(p: Parsed) = p is Parsed.Bill || p is Parsed.Expense || p is Parsed.Income || p is Parsed.Received

private fun amountOf(p: Parsed): Double = when (p) { is Parsed.Bill -> p.amount; is Parsed.Expense -> p.amount; is Parsed.Income -> p.amount; is Parsed.Received -> p.amount; else -> 0.0 }

internal fun quickValid(p: Parsed): Boolean {
    if (needsAmount(p) && !(amountOf(p) > 0)) return false
    return when (p) {
        is Parsed.Expense, is Parsed.Received -> true
        is Parsed.Habit -> p.name.trim().isNotEmpty()
        is Parsed.Income -> p.name.trim().isNotEmpty()
        is Parsed.Bill -> p.title.trim().isNotEmpty()
        is Parsed.TaskItem -> p.title.trim().isNotEmpty()
    }
}

internal fun quickTitle(p: Parsed): String = when (p) {
    is Parsed.Habit -> p.name; is Parsed.Income -> p.name; is Parsed.Received -> Quick.receivedName(p.type, p.from)
    is Parsed.Expense -> p.note.ifEmpty { "Expense" }; is Parsed.Bill -> p.title; is Parsed.TaskItem -> p.title
}

internal fun quickIcon(kind: String) = when (kind) {
    "bill" -> Icons.Outlined.Repeat; "habit" -> Icons.Outlined.CheckCircle; "expense" -> Icons.Outlined.Receipt
    "income" -> Icons.Outlined.Payments; "received" -> Icons.Outlined.CardGiftcard; else -> Icons.Outlined.CheckBox
}

/** "Every month on the 5th", null for something that happens once. */
internal fun repeatOf(p: Parsed): String? = when (p) {
    is Parsed.Habit -> Quick.describeRepeat(null, p.days ?: listOf(0, 1, 2, 3, 4, 5, 6))
    is Parsed.Bill -> p.recurrence?.let { r -> Quick.describeRepeat(r) + (p.times?.let { ", $it payments" } ?: "") }
    is Parsed.TaskItem -> p.recurrence?.let { Quick.describeRepeat(it) }
    else -> null
}

/** Edits one field of the parsed entry. */
private fun edit(p: Parsed, f: Edit): Parsed = when (p) {
    is Parsed.TaskItem -> p.copy(title = f.title ?: p.title, dueDate = if (f.clearDate) null else f.date ?: p.dueDate, dueTime = if (f.clearTime) null else f.time ?: p.dueTime, categoryId = if (f.setCat) f.cat else p.categoryId)
    is Parsed.Bill -> p.copy(title = f.title ?: p.title, amount = f.amount ?: p.amount, dueDate = f.date ?: p.dueDate, categoryId = if (f.setCat) f.cat else p.categoryId)
    is Parsed.Habit -> p.copy(name = f.title ?: p.name, time = if (f.clearTime) null else f.time ?: p.time, durationMin = if (f.clearTime) null else if (f.time != null) (p.durationMin ?: 30) else p.durationMin)
    is Parsed.Expense -> p.copy(amount = f.amount ?: p.amount, date = f.date ?: p.date, categoryId = if (f.setCat) f.cat else p.categoryId, note = f.note ?: p.note)
    is Parsed.Income -> p.copy(name = f.title ?: p.name, amount = f.amount ?: p.amount, date = f.date ?: p.date)
    is Parsed.Received -> p.copy(from = f.from ?: p.from, amount = f.amount ?: p.amount, type = f.type ?: p.type, date = f.date ?: p.date)
}

private data class Edit(
    val title: String? = null, val date: String? = null, val clearDate: Boolean = false, val time: String? = null, val clearTime: Boolean = false,
    val amount: Double? = null, val cat: String? = null, val setCat: Boolean = false, val note: String? = null, val from: String? = null, val type: String? = null,
)

/** [st] with what was read as [p] added under [id]; [MoneyTalk.remove] takes it out again. */
internal fun quickPut(st: State, p: Parsed, id: String, day: String): State = when (p) {
    is Parsed.TaskItem, is Parsed.Bill -> st.copy(tasks = listOf(Task(
        id = id, title = (if (p is Parsed.TaskItem) p.title else (p as Parsed.Bill).title).trim(),
        priority = if (p is Parsed.TaskItem) p.priority else Priority.MEDIUM, status = TaskStatus.ACTIVE,
        dueDate = if (p is Parsed.TaskItem) p.dueDate else (p as Parsed.Bill).dueDate,
        dueTime = (p as? Parsed.TaskItem)?.dueTime,
        recurrence = if (p is Parsed.TaskItem) p.recurrence else (p as Parsed.Bill).recurrence,
        categoryId = if (p is Parsed.TaskItem) p.categoryId else (p as Parsed.Bill).categoryId,
        reminders = st.settings.taskReminders, history = emptyList(), createdAt = day,
        goalId = if (p is Parsed.TaskItem) p.goalId else (p as Parsed.Bill).goalId,
        areaId = (p as? Parsed.TaskItem)?.areaId,
        // a task with no date at all goes to the inbox
        inbox = if (p is Parsed.TaskItem && p.dueDate.isNullOrEmpty() && p.recurrence == null) true else null,
        amount = if (p is Parsed.TaskItem) p.amount else (p as Parsed.Bill).amount,
        steps = (p as? Parsed.TaskItem)?.steps?.map { TaskStep(Ids.uid(), it, false) },
        notes = (p as? Parsed.Bill)?.times?.let { "$it payments in all" },
    )) + st.tasks)
    is Parsed.Expense -> st.copy(manualExpenses = listOf(ManualExpense(id, p.date, p.amount, p.categoryId ?: "other", p.note.trim().ifEmpty { null }, Accounts.defaultFrom(st))) + st.manualExpenses)
    is Parsed.Income -> {
        val into = Accounts.defaultInto(st)
        st.copy(incomes = listOf(IncomeSource(id = id, accountId = into, name = p.name.trim(), type = if (Regex("salary", RegexOption.IGNORE_CASE).containsMatchIn(p.name)) "salary" else "other",
            amount = p.amount, active = false, receipts = listOf(Payment(Ids.uid(), p.date, p.amount, into)), createdAt = day)) + st.incomes)
    }
    is Parsed.Received -> st.copy(received = listOf(ReceivedMoney(id, p.date, p.amount, p.type, p.from?.trim()?.ifEmpty { null }, p.note.trim().ifEmpty { null }, day, Accounts.defaultInto(st))) + st.received)
    is Parsed.Habit -> st.copy(habits = st.habits + Habit(
        id = id, name = p.name.trim(), color = HABIT_COLORS[st.habits.size % HABIT_COLORS.size], target = 1, log = emptyMap(), createdAt = day,
        days = p.days, time = p.time, durationMin = if (p.time != null) p.durationMin else null, goalId = p.goalId, areaId = p.areaId,
    ))
}

/** "Open full form": hands [p] to the matching form. */
internal fun openFull(app: AppController, p: Parsed) {
    val state = app.seen
    val day = Dates.today()
    when (p) {
        is Parsed.TaskItem -> { app.addPrefill = Task(id = "", title = p.title, dueDate = p.dueDate, dueTime = p.dueTime, recurrence = p.recurrence, categoryId = p.categoryId, priority = p.priority, goalId = p.goalId, amount = p.amount, areaId = p.areaId, steps = p.steps?.map { TaskStep(Ids.uid(), it, false) }, reminders = state.settings.taskReminders, createdAt = day); app.add = AddKind.TASK }
        is Parsed.Bill -> { app.addPrefill = Task(id = "", title = p.title, dueDate = p.dueDate, recurrence = p.recurrence, categoryId = p.categoryId, priority = Priority.MEDIUM, goalId = p.goalId, amount = p.amount, notes = p.times?.let { "$it payments in all" }, reminders = state.settings.taskReminders, createdAt = day); app.add = if (p.recurrence?.weekdays == null || Edition.money) AddKind.BILL else AddKind.TASK }
        is Parsed.Expense -> { app.addPrefill = ManualExpense("", p.date, p.amount, p.categoryId ?: "other", p.note.ifEmpty { null }); app.add = AddKind.EXPENSE }
        is Parsed.Income -> { app.addPrefill = IncomeSource(id = "", name = p.name, amount = p.amount, type = if (Regex("salary", RegexOption.IGNORE_CASE).containsMatchIn(p.name)) "salary" else "other"); app.add = AddKind.INCOME }
        is Parsed.Received -> { app.addPrefill = ReceivedMoney("", p.date, p.amount, p.type, p.from, p.note.ifEmpty { null }, day); app.add = AddKind.RECEIVED }
        is Parsed.Habit -> { app.addPrefill = Habit(id = "", name = p.name, color = "", target = 1, log = emptyMap(), createdAt = "", days = p.days, time = p.time, durationMin = p.durationMin, goalId = p.goalId, areaId = p.areaId); app.add = AddKind.HABIT }
    }
}

/**
 * Plain-words entry (QuickAdd.tsx): one sentence, the fields it was read as, Save. [compact] is the Home version. [onDone] is
 * called after saving or after handing the entry to the full form.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickAddPanel(modifier: Modifier = Modifier, initialText: String = "", compact: Boolean = false, onDone: (() -> Unit)? = null) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.money
    var text by remember { mutableStateOf(initialText) }
    var forced by remember { mutableStateOf<String?>(null) }
    var parsed by remember { mutableStateOf<Parsed?>(null) }
    var read by remember { mutableStateOf("") } // the text [parsed] is about
    val focus = remember { FocusRequester() }

    // the sentence is read 150 ms after the last key
    LaunchedEffect(text, forced) {
        if (text.isBlank()) { parsed = null; return@LaunchedEffect }
        if (parsed != null) delay(150)
        parsed = Quick.parseEntry(text, Dates.today(), app.seen, forced); read = text
    }

    fun save() {
        val typed = text.takeIf { it.isNotBlank() } ?: return
        // Save can come before the last letters were read
        val p = (if (read == typed) parsed else Quick.parseEntry(typed, Dates.today(), app.seen, forced)) ?: return
        if (!quickValid(p)) return
        val id = Ids.uid()
        app.update { quickPut(it, p, id, Dates.today()) }
        app.toast("Added: ${quickTitle(p)}") { app.update { MoneyTalk.remove(it, id) } }
        text = ""; parsed = null; forced = null
        onDone?.invoke()
    }

    /** The account Save puts it on, said before saving; another one is chosen in the full form. */
    fun accountOf(p: Parsed): String? {
        val id = when (p) { is Parsed.Expense -> Accounts.defaultFrom(state); is Parsed.Income, is Parsed.Received -> Accounts.defaultInto(state); else -> null }
        return state.accounts.find { it.id == id }?.let { (if (p is Parsed.Expense) "Paid from " else "Into ") + it.name }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            LTextField(
                text, { text = it; forced = null }, Modifier.weight(1f).focusRequester(focus), placeholder = if (Edition.money) "Petrol 500" else "Call the bank tomorrow", description = "Type it", pill = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (parsed?.let(::quickValid) == true) save() }),
            )
            // once there is a sentence it has the full width
            if (text.isEmpty()) VoiceButton()
        }
        val p = parsed
        if (p != null) {
            val alts = if (p.confidence == "low" && p.alternatives != null) listOf(p.kind) + p.alternatives!! else null
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                // not sure what it is: the likely kinds stand side by side. Sure: any other kind can still be chosen
                if (alts != null) Segmented(alts.map { it to (Quick.KIND_LABEL[it] ?: it) }, p.kind, { forced = it })
                else SelectField(KINDS.map { it to Quick.KIND_LABEL.getValue(it) }, p.kind, { forced = it }, label = "Add as")
                val fields: List<@Composable () -> Unit> = when (p) {
                    is Parsed.TaskItem -> listOf(
                        { LTextField(p.title, { parsed = edit(p, Edit(title = it)) }, label = "What") },
                        { DateField(p.dueDate, { parsed = edit(p, if (it == null) Edit(clearDate = true) else Edit(date = it)) }, label = "Date", optional = true) },
                        { TimeField(p.dueTime, { parsed = edit(p, if (it == null) Edit(clearTime = true) else Edit(time = it)) }, label = "Time", optional = true) },
                        { CategoryField(state, p.categoryId, { parsed = edit(p, Edit(cat = it, setCat = true)) }) },
                    )
                    is Parsed.Bill -> listOf(
                        { LTextField(p.title, { parsed = edit(p, Edit(title = it)) }, label = "Name") },
                        { AmountField(p.amount.takeIf { it != 0.0 }, { parsed = edit(p, Edit(amount = it ?: 0.0)) }, label = "Amount", currency = cur) },
                        { DateField(p.dueDate, { if (it != null) parsed = edit(p, Edit(date = it)) }, label = "Due") },
                        { CategoryField(state, p.categoryId, { parsed = edit(p, Edit(cat = it, setCat = true)) }) },
                    )
                    is Parsed.Habit -> listOf(
                        { LTextField(p.name, { parsed = edit(p, Edit(title = it)) }, label = "Habit") },
                        { TimeField(p.time, { parsed = edit(p, if (it == null) Edit(clearTime = true) else Edit(time = it)) }, label = "Time", optional = true) },
                    )
                    is Parsed.Expense -> listOf(
                        { AmountField(p.amount.takeIf { it != 0.0 }, { parsed = edit(p, Edit(amount = it ?: 0.0)) }, label = "Amount", currency = cur) },
                        { DateField(p.date, { if (it != null) parsed = edit(p, Edit(date = it)) }, label = "Date") },
                        { CategoryField(state, p.categoryId, { parsed = edit(p, Edit(cat = it, setCat = true)) }, emptyLabel = "Other") },
                        { LTextField(p.note, { parsed = edit(p, Edit(note = it)) }, label = "Note") },
                    )
                    is Parsed.Income -> listOf(
                        { LTextField(p.name, { parsed = edit(p, Edit(title = it)) }, label = "Name") },
                        { AmountField(p.amount.takeIf { it != 0.0 }, { parsed = edit(p, Edit(amount = it ?: 0.0)) }, label = "Amount", currency = cur) },
                        { DateField(p.date, { if (it != null) parsed = edit(p, Edit(date = it)) }, label = "Date") },
                    )
                    is Parsed.Received -> listOf(
                        { LTextField(p.from ?: "", { parsed = edit(p, Edit(from = it)) }, label = "From", placeholder = "Anyone") },
                        { AmountField(p.amount.takeIf { it != 0.0 }, { parsed = edit(p, Edit(amount = it ?: 0.0)) }, label = "Amount", currency = cur) },
                        { SelectField(RECEIVED_TYPES, p.type, { parsed = edit(p, Edit(type = it)) }, label = "Kind") },
                        { DateField(p.date, { if (it != null) parsed = edit(p, Edit(date = it)) }, label = "Date") },
                    )
                }
                val cfg = screen()
                // phones: the two short fields (amount and date, date and time) share a line when the text is not large
                val pair = when (p) { is Parsed.TaskItem, is Parsed.Bill, is Parsed.Income -> 1; is Parsed.Expense -> 0; else -> -1 }
                if (cfg.screenWidthDp in 360 until WIDE_DP && cfg.fontScale <= 1.1f && pair >= 0) {
                    for (i in fields.indices) if (i == pair) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Column(Modifier.weight(1f)) { fields[i]() }
                        Column(Modifier.weight(1f)) { fields[i + 1]() }
                    } else if (i != pair + 1) fields[i]()
                } else Grid2List(fields)
                (accountOf(p) ?: repeatOf(p))?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lc.muted) }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
                    GhostButton("Open full form", { openFull(app, p); text = ""; parsed = null; forced = null; onDone?.invoke() })
                    PrimaryButton("Save", { save() }, enabled = quickValid(p))
                }
            }
        }
    }
}
