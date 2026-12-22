package com.lifora.app.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.lifora.app.ui.voice.MicButton
import com.lifora.app.ui.voice.MicStatus
import com.lifora.app.ui.voice.rememberMic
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
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Parsed
import com.lifora.app.domain.Quick
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.model.Habit
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.Payment
import com.lifora.app.model.Priority
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.TaskStep
import com.lifora.app.ui.add.CategoryField
import com.lifora.app.ui.add.Grid2List
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LChip
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.delay

private val HABIT_COLORS = listOf("#6fd6ff", "#6be3b0", "#ffc15e", "#ff8fa3", "#b69cff", "#8fbcff", "#f2a0c0")
private val DAY_NAMES = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
private val RECEIVED_TYPES = listOf("onetime" to "One-time", "gift" to "Gift", "refund" to "Refund", "cashback" to "Cashback", "reimbursed" to "Reimbursed")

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

private fun titleOf(p: Parsed): String = when (p) {
    is Parsed.Habit -> p.name; is Parsed.Income -> p.name; is Parsed.Received -> Quick.receivedName(p.type, p.from)
    is Parsed.Expense -> p.note.ifEmpty { "Expense" }; is Parsed.Bill -> p.title; is Parsed.TaskItem -> p.title
}

private fun kindIcon(kind: String) = when (kind) {
    "bill" -> Icons.Outlined.Repeat; "habit" -> Icons.Outlined.LocalFireDepartment; "expense" -> Icons.Outlined.Receipt
    "income" -> Icons.Outlined.Payments; "received" -> Icons.Outlined.CardGiftcard; else -> Icons.Outlined.CheckBox
}

private fun summaryLine(p: Parsed, cur: String): String {
    fun d(x: String?) = if (x.isNullOrEmpty()) "" else if (x == Dates.today()) "today" else Dates.nice(x)
    fun t(x: String?) = if (x.isNullOrEmpty()) "" else ScheduleRules.niceTime(x)
    val when_ = when (p) {
        is Parsed.TaskItem -> listOf(d(p.dueDate), t(p.dueTime)).filter { it.isNotEmpty() }.joinToString(" ")
        is Parsed.Bill -> d(p.dueDate)
        is Parsed.Habit -> t(p.time)
        is Parsed.Expense -> d(p.date); is Parsed.Income -> d(p.date); is Parsed.Received -> d(p.date)
    }
    val a = amountOf(p)
    val amt = if (a != 0.0) fmtMoney(a, cur) else ""
    val days = if (p is Parsed.Habit && p.days != null) p.days.joinToString(" ") { DAY_NAMES[it] } else ""
    return listOf(amt, when_, days).filter { it.isNotEmpty() }.joinToString(" · ")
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

/**
 * Plain-words entry (QuickAdd.tsx): one sentence, a preview card, Save. [compact] is the Home version. [onDone] is
 * called after saving or after handing the entry to the full form.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickAddPanel(modifier: Modifier = Modifier, initialText: String = "", autoFocus: Boolean = false, compact: Boolean = false, voice: Boolean = false, onDone: (() -> Unit)? = null) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.currency
    var text by remember { mutableStateOf(initialText) }
    var forced by remember { mutableStateOf<String?>(null) }
    var parsed by remember { mutableStateOf<Parsed?>(null) }
    val focus = remember { FocusRequester() }

    // the sentence is read 150 ms after the last key
    LaunchedEffect(text, forced) {
        if (text.isBlank()) { parsed = null; return@LaunchedEffect }
        if (parsed != null) delay(150)
        parsed = Quick.parseEntry(text, Dates.today(), app.state, forced)
    }
    if (autoFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    fun save() {
        val p = parsed ?: return
        if (!quickValid(p)) return
        val id = Ids.uid()
        val day = Dates.today()
        val title: String
        when (p) {
            is Parsed.TaskItem, is Parsed.Bill -> {
                val t = Task(
                    id = id, title = (if (p is Parsed.TaskItem) p.title else (p as Parsed.Bill).title).trim(),
                    priority = if (p is Parsed.TaskItem) p.priority else Priority.MEDIUM, status = TaskStatus.ACTIVE,
                    dueDate = if (p is Parsed.TaskItem) p.dueDate else (p as Parsed.Bill).dueDate,
                    dueTime = (p as? Parsed.TaskItem)?.dueTime,
                    recurrence = if (p is Parsed.TaskItem) p.recurrence else (p as Parsed.Bill).recurrence,
                    categoryId = if (p is Parsed.TaskItem) p.categoryId else (p as Parsed.Bill).categoryId,
                    reminders = state.settings.taskReminders, history = emptyList(), createdAt = day,
                    goalId = if (p is Parsed.TaskItem) p.goalId else (p as Parsed.Bill).goalId,
                    areaId = (p as? Parsed.TaskItem)?.areaId,
                    // a task with no date at all goes to the inbox
                    inbox = if (p is Parsed.TaskItem && p.dueDate.isNullOrEmpty() && p.recurrence == null) true else null,
                    amount = if (p is Parsed.TaskItem) p.amount else (p as Parsed.Bill).amount,
                    steps = (p as? Parsed.TaskItem)?.steps?.map { TaskStep(Ids.uid(), it, false) },
                    notes = (p as? Parsed.Bill)?.times?.let { "$it payments in all" },
                )
                app.update { it.copy(tasks = listOf(t) + it.tasks) }
                title = t.title
                app.toast("Added: $title") { app.update { st -> st.copy(tasks = st.tasks.filter { it.id != id }) } }
            }
            is Parsed.Expense -> {
                val e = ManualExpense(id, p.date, p.amount, p.categoryId ?: "other", p.note.trim().ifEmpty { null })
                app.update { it.copy(manualExpenses = listOf(e) + it.manualExpenses) }
                title = titleOf(p)
                app.toast("Added: $title") { app.update { st -> st.copy(manualExpenses = st.manualExpenses.filter { it.id != id }) } }
            }
            is Parsed.Income -> {
                val i = IncomeSource(id = id, name = p.name.trim(), type = if (Regex("salary", RegexOption.IGNORE_CASE).containsMatchIn(p.name)) "salary" else "other",
                    amount = p.amount, active = false, receipts = listOf(Payment(Ids.uid(), p.date, p.amount)), createdAt = day)
                app.update { it.copy(incomes = listOf(i) + it.incomes) }
                title = titleOf(p)
                app.toast("Added: $title") { app.update { st -> st.copy(incomes = st.incomes.filter { it.id != id }) } }
            }
            is Parsed.Received -> {
                val r = ReceivedMoney(id, p.date, p.amount, p.type, p.from?.trim()?.ifEmpty { null }, p.note.trim().ifEmpty { null }, day)
                app.update { it.copy(received = listOf(r) + it.received) }
                title = titleOf(p)
                app.toast("Added: $title") { app.update { st -> st.copy(received = st.received.filter { it.id != id }) } }
            }
            is Parsed.Habit -> {
                val h = Habit(
                    id = id, name = p.name.trim(), color = HABIT_COLORS[state.habits.size % HABIT_COLORS.size], target = 1, log = emptyMap(), createdAt = day,
                    days = p.days, time = p.time, durationMin = if (p.time != null) p.durationMin else null, goalId = p.goalId, areaId = p.areaId,
                )
                app.update { it.copy(habits = it.habits + h) }
                title = titleOf(p)
                app.toast("Added: $title") { app.update { st -> st.copy(habits = st.habits.filter { it.id != id }) } }
            }
        }
        text = ""; parsed = null; forced = null
        onDone?.invoke()
    }

    /** "Open full form": hands the entry to the matching form . */
    fun openFull(p: Parsed) {
        val day = Dates.today()
        when (p) {
            is Parsed.TaskItem -> { app.addPrefill = Task(id = "", title = p.title, dueDate = p.dueDate, dueTime = p.dueTime, recurrence = p.recurrence, categoryId = p.categoryId, priority = p.priority, goalId = p.goalId, amount = p.amount, areaId = p.areaId, steps = p.steps?.map { TaskStep(Ids.uid(), it, false) }, reminders = state.settings.taskReminders, createdAt = day); app.add = AddKind.TASK }
            is Parsed.Bill -> { app.addPrefill = Task(id = "", title = p.title, dueDate = p.dueDate, recurrence = p.recurrence, categoryId = p.categoryId, priority = Priority.MEDIUM, goalId = p.goalId, amount = p.amount, notes = p.times?.let { "$it payments in all" }, reminders = state.settings.taskReminders, createdAt = day); app.add = AddKind.TASK }
            is Parsed.Expense -> { app.addPrefill = ManualExpense("", p.date, p.amount, p.categoryId ?: "other", p.note.ifEmpty { null }); app.add = AddKind.EXPENSE }
            is Parsed.Income -> { app.addPrefill = IncomeSource(id = "", name = p.name, amount = p.amount, type = if (Regex("salary", RegexOption.IGNORE_CASE).containsMatchIn(p.name)) "salary" else "other"); app.add = AddKind.INCOME }
            is Parsed.Received -> { app.addPrefill = ReceivedMoney("", p.date, p.amount, p.type, p.from, p.note.ifEmpty { null }, day); app.add = AddKind.RECEIVED }
            is Parsed.Habit -> { app.addPrefill = Habit(id = "", name = p.name, color = "", target = 1, log = emptyMap(), createdAt = "", days = p.days, time = p.time, durationMin = p.durationMin, goalId = p.goalId, areaId = p.areaId); app.add = AddKind.HABIT }
        }
        text = ""; parsed = null; forced = null
        onDone?.invoke()
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        val mic = rememberMic(onText = { text = it; forced = null }, onFallback = { runCatching { focus.requestFocus() } }, autoStart = voice)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            LTextField(
                text, { text = it; forced = null }, Modifier.weight(1f).focusRequester(focus), placeholder = "e.g. Pay rent 15k on 5th every month", description = "Type it", pill = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (parsed?.let(::quickValid) == true) save() }),
            )
            MicButton(mic)
        }
        MicStatus(mic)
        val p = parsed
        if (p != null) {
            val alts = if (p.confidence == "low" && p.alternatives != null) listOf(p.kind) + p.alternatives!! else null
            val names = alts?.mapIndexed { i, k -> if (i > 0) Quick.KIND_LABEL[k]!!.lowercase() else Quick.KIND_LABEL[k]!! }
            val question = if (!names.isNullOrEmpty()) names.dropLast(1).joinToString(", ") + (if (names.size > 1) " or " else "") + names.last() + "?" else ""
            Column(Modifier.fillMaxWidth().background(Lc.panel2, RoundedCornerShape(16.dp)).padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(kindIcon(p.kind), null, Modifier.padding(0.dp), tint = Lc.ink)
                        Text(Quick.KIND_LABEL[p.kind] ?: p.kind, style = MaterialTheme.typography.labelLarge)
                    }
                    val sl = summaryLine(p, cur)
                    if (sl.isNotEmpty()) Text(sl, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
                if (alts != null) Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(question, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        for (k in alts) LChip(Quick.KIND_LABEL[k] ?: k, k == p.kind, { forced = k })
                    }
                }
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
                Grid2List(fields)
                if (p is Parsed.Received) Text("One-time, kept apart from regular income", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                if (p is Parsed.Bill || p is Parsed.TaskItem || p is Parsed.Habit) {
                    val rep = when (p) {
                        is Parsed.Habit -> Quick.describeRepeat(null, p.days ?: listOf(0, 1, 2, 3, 4, 5, 6))
                        is Parsed.Bill -> Quick.describeRepeat(p.recurrence)
                        is Parsed.TaskItem -> Quick.describeRepeat(p.recurrence)
                        else -> ""
                    }
                    Text("Repeat: $rep" + if (p is Parsed.Bill && p.times != null) ", ${p.times} payments" else "", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
                    GhostButton("Open full form", { openFull(p) })
                    PrimaryButton("Save", { save() }, enabled = quickValid(p))
                }
            }
        }
    }
}
