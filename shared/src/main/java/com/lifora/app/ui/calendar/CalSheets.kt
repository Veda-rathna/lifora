package com.lifora.app.ui.calendar

import com.lifora.app.ui.add.MoreDetails
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.shell.skipTask
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.CalendarRules.CalEvent
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Habits
import com.lifora.app.domain.Ids
import com.lifora.app.domain.OneDate
import com.lifora.app.model.Priority
import com.lifora.app.model.Task
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.home.overdueText
import com.lifora.app.ui.home.rowCheck
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.deleteTask
import com.lifora.app.ui.shell.finishAsking
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/* =====================================================================
   Sheet frame: bottom sheet on phones, centred dialog from 600dp, inline for screenshots
   ===================================================================== */

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CalSheet(title: String, onDismiss: () -> Unit, footer: (@Composable FlowRowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    com.lifora.app.ui.components.GlassForm(title, onDismiss, inline = LocalCalInline.current, footer = footer, asks = footer != null, content = content)


/* =====================================================================
   New task sheet: quick add with a live preview
   ===================================================================== */

/** The task a quick-add text stands for (taskFromQuick in Calendar.tsx). */
internal fun taskFromQuick(q: CalendarRules.QuickAdd, reminders: List<Int>, today: String = Dates.today()): Task = Task(
    id = Ids.uid(), title = q.title, priority = q.priority ?: Priority.MEDIUM, status = "active", dueDate = q.date, dueTime = q.time, durationMin = q.durationMin,
    recurrence = q.recurrence, categoryId = q.category, reminders = reminders, history = emptyList(), createdAt = today,
    inbox = if (q.date == null && q.recurrence == null) true else null, // no date at all goes to the inbox
)

/** A new task with the calendar's preset fields (TaskForm preset in the web app). */
internal fun presetTask(reminders: List<Int>, title: String = "", date: String? = Dates.today(), time: String? = null, durationMin: Int? = null,
                        recurrence: com.lifora.app.model.Recurrence? = null, categoryId: String? = null, priority: String = Priority.MEDIUM): Task =
    Task(id = "", title = title, priority = priority, status = "active", dueDate = date, dueTime = time, durationMin = durationMin, recurrence = recurrence,
        categoryId = categoryId, reminders = reminders, history = emptyList(), createdAt = Dates.today())

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NewEventSheet(initialText: String = "", onClose: () -> Unit, onMore: (Task) -> Unit, onFullForm: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var text by remember { mutableStateOf(initialText) }
    val q = if (text.isBlank()) null else CalendarRules.parseQuickAdd(text.trim(), Dates.today(), state.categories)
    fun add() {
        val qq = q ?: return
        if (qq.title.isEmpty()) return
        val t = taskFromQuick(qq, state.settings.taskReminders)
        app.update { st -> st.copy(tasks = listOf(t) + st.tasks) }
        val tm = t.dueTime?.let { ", " + CalLayout.timeLabel(it) } ?: ""
        app.toast("Added ${t.title}${t.dueDate?.let { " on ${Dates.nice(it)}" } ?: ""}$tm") { app.update { st -> st.copy(tasks = st.tasks.filter { it.id != t.id }) } }
        onClose()
    }
    fun more() {
        if (q == null) onFullForm()
        else onMore(presetTask(state.settings.taskReminders, q.title, q.date, q.time, q.durationMin, q.recurrence, q.category, q.priority ?: Priority.MEDIUM))
    }
    CalSheet("New task", onClose, footer = {
        Spacer(Modifier.weight(1f))
        GhostButton("More options", ::more)
        PrimaryButton("Add", ::add, enabled = q != null && q.title.isNotEmpty())
    }) {
        CalField(text, { text = it }, "Gym tomorrow 7pm", "What needs doing?", Modifier.fillMaxWidth(), leading = Icons.Outlined.Add, onDone = ::add)
        if (q != null) Text(summaryOf(q, state.categories), style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    }
}

/** What a quick-add text will make, as one plain line. */
private fun summaryOf(q: CalendarRules.QuickAdd, categories: List<com.lifora.app.model.Category>): String = listOfNotNull(
    q.title.ifEmpty { "Untitled" },
    q.date?.let { Dates.nice(it, true) } ?: "No date",
    q.time?.let { CalLayout.timeLabel(it) + (q.durationMin?.let { m -> ", $m min" } ?: "") },
    q.recurrence?.let { r -> if (r.weekdays != null) "weekdays" else "every ${if (r.every > 1) "${r.every} " else ""}${r.unit}${if (r.every > 1) "s" else ""}" },
    q.category?.let { id -> categories.find { it.id == id }?.name },
).joinToString(" · ")

/* =====================================================================
   Calendar filters and the task panel (the "Tasks & calendars" sheet)
   ===================================================================== */

private val FILTER_KINDS = listOf("task" to "Tasks", "habit" to "Habits", "subscription" to "Payments", "income" to "Income", "maintenance" to "Servicing", "warranty" to "Warranties", "day" to "Day types")

/** One box: what it shows or hides ([keys]). */
private class CalFilter(val keys: List<String>, val label: String, val color: String)

/** What the calendar shows: the kinds first, the areas and categories closed below. */
@Composable
internal fun CalFilters(hidden: List<String>, setHidden: (List<String>) -> Unit, showDone: Boolean, setShowDone: (Boolean) -> Unit, modifier: Modifier = Modifier, columns: Int? = null) {
    val state = appState()
    val usedCats = state.categories.filter { c -> state.tasks.any { it.categoryId == c.id } || state.subscriptions.any { it.categoryId == c.id } }
    val usedAreas = Areas.visibleAreas(state).filter { a -> state.tasks.any { it.areaId == a.id } || state.habits.any { it.areaId == a.id } }
    fun toggle(keys: List<String>) = setHidden(if (keys.all { it in hidden }) hidden - keys.toSet() else hidden + (keys - hidden.toSet()))
    val kinds = (FILTER_KINDS + listOfNotNull(if (com.lifora.app.ui.together.socialLink() != null) com.lifora.app.ui.together.SOCIAL_KIND to "Social Link" else null)).map { (k, l) -> CalFilter(listOf("kind:$k"), l, CalendarRules.KIND_COLOR.getValue(k)) }
    // an area and a category of the same name are one thing to a person: one box for both
    val folders = (usedAreas.map { CalFilter(listOf("area:${it.id}"), it.name, it.color) } + usedCats.map { CalFilter(listOf("cat:${it.id}"), it.name, it.color) })
        .groupBy { it.label.trim().lowercase() }.values.map { same -> CalFilter(same.flatMap { it.keys }, same[0].label, same[0].color) }
    var open by remember { mutableStateOf(false) }
    val out = folders.filter { f -> f.keys.all { it in hidden } }
    val list = @Composable { cols: Int ->
        Column(Modifier.fillMaxWidth()) {
            FilterGrid(kinds, cols, hidden, ::toggle)
            FilterItem("Show completed", null, showDone, { setShowDone(!showDone) }, Modifier.fillMaxWidth())
            if (folders.isNotEmpty()) MoreDetails(open, { open = it }, "Areas and categories", sub = if (out.isEmpty()) "All shown" else "Hidden: ${out.joinToString(", ") { it.label }}") {
                Column(Modifier.fillMaxWidth()) { FilterGrid(folders, cols, hidden, ::toggle) }
            }
        }
    }
    // a menu asks its content how large it wants to be, which BoxWithConstraints cannot answer (it breaks the app): there the caller names the columns
    if (columns != null) Box(modifier.fillMaxWidth()) { list(columns) }
    else BoxWithConstraints(modifier.fillMaxWidth()) { list(if (maxWidth >= 300.dp) 2 else 1) }
}

@Composable
private fun FilterGrid(items: List<CalFilter>, cols: Int, hidden: List<String>, toggle: (List<String>) -> Unit) {
    for (row in items.chunked(cols)) Row(Modifier.fillMaxWidth()) {
        for (f in row) FilterItem(f.label, hex(f.color), f.keys.any { it !in hidden }, { toggle(f.keys) }, Modifier.weight(1f))
        for (i in row.size until cols) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun FilterItem(label: String, swatch: Color?, on: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier.heightIn(min = 44.dp).clip(Corners.Box).clickable(role = Role.Checkbox, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassCheck(on, Modifier.padding(horizontal = 6.dp))
        if (swatch != null) Box(Modifier.padding(end = 8.dp).size(8.dp).clip(CircleShape).background(swatch))
        Text(label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

/** "Show or hide": what the calendar shows, and below it the open tasks. */
@Composable
internal fun ShowOrHideSheet(hidden: List<String>, setHidden: (List<String>) -> Unit, showDone: Boolean, setShowDone: (Boolean) -> Unit, onClose: () -> Unit, onOpenTask: (Task) -> Unit) =
    CalSheet("Show or hide", onClose) {
        CalFilters(hidden, setHidden, showDone, setShowDone)
        TaskPanel(onOpenTask)
    }

@Composable
internal fun TaskPanel(onOpenTask: (Task) -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    var text by remember { mutableStateOf("") }
    val active = state.tasks.filter { it.status == "active" && it.someday != true }
    val wk = Dates.addDays(ref, 7)
    val groups = listOf(
        "Overdue" to active.filter { !it.dueDate.isNullOrEmpty() && Engine.taskStatus(it, ref) == "overdue" },
        "Today" to active.filter { it.dueDate == ref && Engine.taskStatus(it, ref) != "overdue" },
        "No date" to active.filter { it.dueDate.isNullOrEmpty() },
        "Next 7 days" to active.filter { !it.dueDate.isNullOrEmpty() && it.dueDate > ref && it.dueDate <= wk },
    )
    fun add() {
        val q = CalendarRules.parseQuickAdd(text, ref, state.categories)
        if (q.title.isEmpty()) return
        val t = taskFromQuick(q, state.settings.taskReminders)
        app.update { st -> st.copy(tasks = listOf(t) + st.tasks) }
        app.toast(if (t.dueDate != null) "Added for ${Dates.nice(t.dueDate)}" else "Added. Open it to give it a date.")
        text = ""
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tasks", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        CalField(text, { text = it }, "Add a task", "Add a task", Modifier.fillMaxWidth(), onDone = ::add, trailing = {
            IconTap(Icons.Outlined.Add, "Add task", ::add, enabled = text.isNotBlank())
        })
        for ((g, list) in groups) if (list.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            var shown by remember { mutableStateOf(8) }
            Row(Modifier.fillMaxWidth().padding(top = Space.sm)) {
                Text(g, style = MaterialTheme.typography.labelLarge, color = if (g == "Overdue") Lc.bad else Lc.muted, modifier = Modifier.weight(1f).semantics { heading() })
                Text("${list.size}", style = MaterialTheme.typography.labelLarge, color = if (g == "Overdue") Lc.bad else Lc.muted)
            }
            for (t in list.take(shown)) {
                val cat = state.categories.find { it.id == t.categoryId }
                val sub = listOf(
                    if (t.dueDate.isNullOrEmpty() || g == "Today") "" else if (g == "Overdue") overdueText(t.dueDate, ref) else Dates.nice(t.dueDate),
                    t.dueTime?.takeIf { it.isNotEmpty() }?.let { CalLayout.timeLabel(it) } ?: "",
                    if (t.recurrence != null) "repeats" else "",
                ).filter { it.isNotEmpty() }.take(2).joinToString(" · ").replaceFirstChar { it.uppercase() }
                ListRow(
                    t.title, meta = sub.ifEmpty { null }, metaColor = if (g == "Overdue") Lc.bad else Color.Unspecified, onClick = { onOpenTask(t) }, leaving = t.id in app.finishing,
                    leading = {
                        GlassCheck(t.id in app.finishing, Modifier.rowCheck().semantics { contentDescription = "Mark ${t.title} done" }, onChange = { app.finishAsking(t) })
                    },
                    trailing = if (cat != null) ({ Box(Modifier.padding(end = Space.md).size(8.dp).clip(CircleShape).background(hex(cat.color))) }) else null,
                )
            }
            if (list.size > shown) GhostButton("Show ${minOf(20, list.size - shown)} more", { shown += 20 })
        }
        if (groups.all { it.second.isEmpty() }) Text("No open tasks. Add one above.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
    }
}

/* =====================================================================
   Event detail
   ===================================================================== */

/** The events behind a block that says "+2": all that share its time. */
@Composable
internal fun SameTimeSheet(list: List<CalEvent>, onClose: () -> Unit, onOpen: (CalEvent) -> Unit) = CalSheet("${list.size} at the same time", onClose) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) { for (ev in list.sortedBy { it.start }) AgendaRow(ev, onOpen) }
}

private val DAY_LONG = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

@Composable
private fun DetailLine(icon: androidx.compose.ui.graphics.vector.ImageVector?, text: String, bold: Boolean = false, dot: Color? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        if (dot != null) Box(Modifier.padding(top = 5.dp, start = 3.dp, end = 3.dp).size(8.dp).clip(CircleShape).background(dot))
        else if (icon != null) Icon(icon, null, Modifier.padding(top = 1.dp).size(18.dp), tint = Lc.muted)
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.weight(1f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EventDetail(ev: CalEvent, refDate: String, onClose: () -> Unit, onEdit: (Task) -> Unit, onDone: () -> Unit, onHabit: (Int) -> Unit, onGo: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val hb = if (ev.kind == "habit") state.habits.find { it.id == ev.refId } else null
    if (hb != null) { HabitDetail(ev, hb, refDate, onClose, onGo, onHabit); return }
    val t = if (ev.kind == "task") state.tasks.find { it.id == ev.refId } else null
    val cat = state.categories.find { it.id == ev.categoryId }
    val canDone = t != null && t.status == "active" && t.dueDate == ev.date && !ev.done
    var moving by remember { mutableStateOf(false) }
    if (moving && t != null) { com.lifora.app.ui.tasks.MoveOneDate(t, ev.date, onClose); return }
    CalSheet(ev.title, onClose, footer = {
        if (t != null) GhostButton("Delete", {
            app.scope.launch {
                val ok = app.ask(if (t.recurrence != null) "Delete this repeating task?" else "Delete this task?", if (t.recurrence != null) "All its future dates are deleted too." else null, ok = "Delete", danger = true)
                if (ok) {
                    app.deleteTask(t.id)
                    onClose()
                }
            }
        }, danger = true)
        Spacer(Modifier.weight(1f))
        if (t != null) GhostButton("Edit", { onEdit(t) })
        if (t == null) GhostButton("Open", onGo)
        if (canDone) PrimaryButton("Done", onDone, icon = Icons.Outlined.Check)
    }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val whenText = "${Dates.nice(ev.date, true)} · ${CalLayout.wdName(ev.date)}" + if (CalendarRules.isTimed(ev)) " · ${CalendarRules.labelTime(ev.start!!)} – ${CalendarRules.labelTime(ev.end!!)}" else " · All day"
            DetailLine(Icons.Outlined.Schedule, whenText, bold = true)
            if (ev.recurring) {
                val r = t?.recurrence
                DetailLine(Icons.Outlined.Repeat, "Repeats" + if (r != null) " every ${if (r.every > 1) "${r.every} " else ""}${r.unit}${if (r.every > 1) "s" else ""}${if (r.weekdays != null) " on weekdays" else ""}" else "")
            }
            if (cat != null) DetailLine(null, cat.name, dot = hex(cat.color))
            if (ev.detail != null) DetailLine(Icons.Outlined.Info, ev.detail)
            if (!t?.notes.isNullOrEmpty()) Text(t!!.notes!!, style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ev.done) com.lifora.app.ui.components.Pill("Done", color = Lc.ok, background = Lc.okBg) else StatusPill(ev.status)
                if (t != null && !canDone && !ev.done && !t.dueDate.isNullOrEmpty() && t.dueDate < ev.date) Text("Finish the ${Dates.nice(t.dueDate)} one first.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
            if (t != null && !ev.done && OneDate.can(t, ev.date)) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                SecondaryButton("Move this date", { moving = true })
                SecondaryButton("Skip this date", { app.skipTask(t.id, ev.date); onClose() })
            }
        }
    }
}

/** A timed habit on the calendar: check it in for that day, or open it in Track. */
@Composable
private fun HabitDetail(ev: CalEvent, hb: com.lifora.app.model.Habit, refDate: String, onClose: () -> Unit, onGo: () -> Unit, onHabit: (Int) -> Unit) {
    val target = maxOf(1, hb.target)
    val c = Habits.countOn(hb, ev.date)
    val done = c >= target
    val days = if (!hb.days.isNullOrEmpty() && hb.days.size < 7) hb.days.joinToString(", ") { DAY_LONG[it].take(3) } else "Every day"
    val future = ev.date > refDate
    CalSheet(hb.name, onClose, footer = {
        Spacer(Modifier.weight(1f))
        GhostButton("Open in Habits", onGo)
        if (!future && target > 1 && c > 0) GhostButton("Undo one", { onHabit(-1) })
        if (!future) {
            if (target > 1) PrimaryButton("Add one", { onHabit(1) }, enabled = !done, icon = Icons.Outlined.Add)
            else if (done) GhostButton("Undo", { onHabit(1); onClose() })
            else PrimaryButton("Done", { onHabit(1); onClose() }, icon = Icons.Outlined.Check)
        }
    }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DetailLine(Icons.Outlined.Schedule, "${Dates.nice(ev.date, true)} · ${CalLayout.wdName(ev.date)} · ${CalendarRules.labelTime(ev.start!!)} – ${CalendarRules.labelTime(ev.end!!)}", bold = true)
            DetailLine(Icons.Outlined.Repeat, listOfNotNull("Habit", days, Habits.stackText(hb, appState().habits)).joinToString(" · "))
            if (!hb.note.isNullOrEmpty()) DetailLine(Icons.Outlined.Description, hb.note)
            if (target > 1) DetailLine(Icons.Outlined.Flag, "$c of $target${if (ev.date == refDate) " today" else ""}")
            if (done) com.lifora.app.ui.components.Pill("Done", color = Lc.ok, background = Lc.okBg) else StatusPill(ev.status)
            if (future) Text("You can check this in on the day.", style = MaterialTheme.typography.bodySmall, color = Lc.faint)
        }
    }
}
