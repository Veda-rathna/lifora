package com.lifora.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.CalendarRules.CalEvent
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Habits
import com.lifora.app.domain.Ids
import com.lifora.app.model.Priority
import com.lifora.app.model.Task
import com.lifora.app.ui.Tips
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.WIDE_DP
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/* =====================================================================
   Sheet frame: bottom sheet on phones, centred dialog from 600dp, inline for screenshots
   ===================================================================== */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalSheet(title: String, onDismiss: () -> Unit, footer: @Composable FlowRowScope.() -> Unit, tall: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val cfg = LocalConfiguration.current
    val wide = cfg.screenWidthDp >= WIDE_DP
    if (LocalCalInline.current) {
        Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter) {
            Surface((if (wide) Modifier.widthIn(max = 560.dp) else Modifier).fillMaxWidth(), color = Lc.panel, contentColor = Lc.ink, shape = MaterialTheme.shapes.extraLarge) {
                CalSheetBody(title, onDismiss, footer, fill = !wide && tall, content = content)
            }
        }
    } else if (wide) {
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Surface(
                Modifier.widthIn(max = 560.dp).fillMaxWidth(0.92f).heightIn(max = (cfg.screenHeightDp * 0.9f).dp).imePadding(),
                shape = RoundedCornerShape(24.dp), color = Lc.panel, contentColor = Lc.ink,
            ) { CalSheetBody(title, onDismiss, footer, fill = false, content = content) }
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Lc.panel, contentColor = Lc.ink,
            dragHandle = null, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        ) { CalSheetBody(title, onDismiss, footer, fill = tall, content = content) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CalSheetBody(title: String, onDismiss: () -> Unit, footer: @Composable FlowRowScope.() -> Unit, fill: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column((if (fill) Modifier.fillMaxHeight(0.88f) else Modifier).fillMaxWidth().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.xs).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(vertical = Space.sm).semantics { heading() })
            IconButton(onClick = onDismiss, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Close, contentDescription = "Close") }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
        Column(Modifier.weight(1f, fill = fill).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg, vertical = Space.md), verticalArrangement = Arrangement.spacedBy(Space.md), content = content)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
        FlowRow(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.lg, vertical = Space.sm),
            horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically,
            content = footer,
        )
    }
}

/* =====================================================================
   New event sheet: quick add with a live preview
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
internal fun NewEventSheet(initialText: String = "", onClose: () -> Unit, onMore: (Task) -> Unit, onFullForm: () -> Unit, onMenu: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var text by remember { mutableStateOf(initialText) }
    val q = if (text.isBlank()) null else CalendarRules.parseQuickAdd(text.trim(), Dates.today(), state.categories)
    val focus = remember { FocusRequester() }
    val inline = LocalCalInline.current
    LaunchedEffect(Unit) { if (!inline) runCatching { focus.requestFocus() } }
    fun add() {
        val qq = q ?: return
        if (qq.title.isEmpty()) return
        val t = taskFromQuick(qq, state.settings.taskReminders)
        app.update { st -> st.copy(tasks = listOf(t) + st.tasks) }
        val tm = t.dueTime?.let { ", " + CalLayout.timeLabel(it) } ?: ""
        app.toast("Added ${t.title}${t.dueDate?.let { " on ${Dates.nice(it)}" } ?: ""}$tm") { app.update { st -> st.copy(tasks = st.tasks.filter { it.id != t.id }) } }
        onClose()
    }
    CalSheet("New event", onClose, footer = {
        GhostButton("Full form", onFullForm)
        GhostButton("Expense, bill or asset", onMenu)
    }) {
        CalField(text, { text = it }, "Quick add: Gym tomorrow 7pm 1h", "Quick add an event", Modifier.fillMaxWidth(), leading = Icons.Outlined.Add, focus = focus, onDone = ::add)
        if (q != null) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                QaChip(q.title.ifEmpty { "Untitled" }, strong = true)
                QaChip(q.date?.let { Dates.nice(it, true) } ?: "No date")
                if (q.time != null) QaChip(CalLayout.timeLabel(q.time) + (q.durationMin?.let { " · $it min" } ?: ""))
                q.recurrence?.let { r -> QaChip(if (r.weekdays != null) "weekdays" else "every ${if (r.every > 1) "${r.every} " else ""}${r.unit}${if (r.every > 1) "s" else ""}", icon = true) }
                q.category?.let { id -> state.categories.find { it.id == id }?.let { QaChip(it.name, dot = hex(it.color)) } }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                GhostButton("More options", {
                    onMore(presetTask(state.settings.taskReminders, q.title, q.date, q.time, q.durationMin, q.recurrence, q.category, q.priority ?: Priority.MEDIUM))
                })
                PrimaryButton("Add", ::add, enabled = q.title.isNotEmpty())
            }
        } else Text("Try “Team call fri 10-11am”, “Pay rent 5 jan !”, “Walk every day 6:30am 30 min #health”.", style = MaterialTheme.typography.bodySmall, color = Lc.faint)
    }
}

@Composable
private fun QaChip(text: String, strong: Boolean = false, icon: Boolean = false, dot: Color? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, if (strong) Lc.ink else Lc.line2, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon) RepeatMark(12)
        if (dot != null) Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Text(text, style = TextStyle(fontSize = 13.sp, lineHeight = 17.sp), color = if (strong) Lc.ink else Lc.muted)
    }
}

/* =====================================================================
   Calendar filters and the task panel (the "Tasks & calendars" sheet)
   ===================================================================== */

private val FILTER_KINDS = listOf("task" to "Tasks", "habit" to "Habits", "subscription" to "Subscriptions", "income" to "Income", "maintenance" to "Servicing", "warranty" to "Warranties")

@Composable
internal fun CalFilters(hidden: List<String>, setHidden: (List<String>) -> Unit, showDone: Boolean, setShowDone: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val state = appState()
    val usedCats = state.categories.filter { c -> state.tasks.any { it.categoryId == c.id } || state.subscriptions.any { it.categoryId == c.id } }
    val usedAreas = Areas.visibleAreas(state).filter { a -> state.tasks.any { it.areaId == a.id } || state.habits.any { it.areaId == a.id } }
    fun toggle(k: String) = setHidden(if (k in hidden) hidden - k else hidden + k)
    val items = buildList {
        for ((k, l) in FILTER_KINDS) add(Triple("kind:$k", l, CalendarRules.KIND_COLOR.getValue(k)))
        for (c in usedCats) add(Triple("cat:${c.id}", c.name, c.color))
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val cols = if (maxWidth >= 300.dp) 2 else 1
        Column(Modifier.fillMaxWidth()) {
            FilterGrid(items, cols, hidden, ::toggle)
            if (usedAreas.isNotEmpty()) {
                Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(1.dp).background(Lc.line))
                Text("Areas", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                FilterGrid(usedAreas.map { Triple("area:${it.id}", it.name, it.color) }, cols, hidden, ::toggle)
            }
            Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(1.dp).background(Lc.line))
            FilterItem("Show completed", null, showDone, { setShowDone(!showDone) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun FilterGrid(items: List<Triple<String, String, String>>, cols: Int, hidden: List<String>, toggle: (String) -> Unit) {
    for (row in items.chunked(cols)) Row(Modifier.fillMaxWidth()) {
        for ((k, label, color) in row) FilterItem(label, hex(color), k !in hidden, { toggle(k) }, Modifier.weight(1f))
        for (i in row.size until cols) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun FilterItem(label: String, swatch: Color?, on: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Checkbox, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(on, null, Modifier.padding(horizontal = 6.dp), colors = CheckboxDefaults.colors(checkedColor = Lc.accent, checkmarkColor = Lc.onAccent, uncheckedColor = Lc.muted))
        if (swatch != null) Box(Modifier.padding(end = 8.dp).size(10.dp).clip(CircleShape).background(swatch))
        Text(label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

@Composable
internal fun TasksAndCalendarsSheet(
    hidden: List<String>, setHidden: (List<String>) -> Unit, showDone: Boolean, setShowDone: (Boolean) -> Unit, filtersOpen: Boolean, onClose: () -> Unit, onOpenTask: (Task) -> Unit,
) {
    var open by remember { mutableStateOf(filtersOpen) }
    CalSheet("Tasks & calendars", onClose, footer = { GhostButton("Close", onClose) }, tall = true) {
        TaskPanel(onOpenTask)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { open = !open }.semantics { contentDescription = "Calendars, ${if (open) "expanded" else "collapsed"}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Calendars", style = MaterialTheme.typography.labelLarge, color = Lc.muted, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, null, tint = Lc.muted)
        }
        if (open) CalFilters(hidden, setHidden, showDone, setShowDone)
    }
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
        app.toast(if (t.dueDate != null) "Added for ${Dates.nice(t.dueDate)}" else "Added. Drag it onto the calendar to plan it.")
        text = ""
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tasks", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading(); contentDescription = "Tasks. Drag a task onto the calendar to plan it" })
        CalField(text, { text = it }, "Add a task", "Add a task", Modifier.fillMaxWidth(), onDone = ::add, trailing = {
            IconTap(Icons.Outlined.Add, "Add task", ::add, enabled = text.isNotBlank())
        })
        for ((g, list) in groups) if (list.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(g, style = MaterialTheme.typography.labelSmall, color = if (g == "Overdue") Lc.bad else Lc.muted, modifier = Modifier.weight(1f).semantics { heading() })
                Text("${list.size}", style = MaterialTheme.typography.labelSmall, color = if (g == "Overdue") Lc.bad else Lc.muted)
            }
            for (t in list.take(8)) {
                val color = hex(state.categories.find { it.id == t.categoryId }?.color ?: CalendarRules.KIND_COLOR.getValue("task"))
                val sub = listOf(
                    if (!t.dueDate.isNullOrEmpty() && g != "Today") Dates.nice(t.dueDate) else "",
                    t.dueTime?.takeIf { it.isNotEmpty() }?.let { CalLayout.timeLabel(it) } ?: "",
                    if (t.recurrence != null) "repeats" else "",
                ).filter { it.isNotEmpty() }.joinToString(" · ").replaceFirstChar { it.uppercase() }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lc.panel2).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(3.dp).height(32.dp).clip(CircleShape).background(color))
                    Checkbox(false, {
                        app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == t.id) Engine.completeTask(it, ref) else it }) }
                        app.toast("${t.title} done")
                    }, Modifier.semantics { contentDescription = "Mark ${t.title} done" }, colors = CheckboxDefaults.colors(uncheckedColor = Lc.muted, checkedColor = Lc.accent))
                    Column(Modifier.weight(1f).clickable(role = Role.Button) { onOpenTask(t) }.heightIn(min = 44.dp).padding(end = 12.dp), verticalArrangement = Arrangement.Center) {
                        Text(t.title, style = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (sub.isNotEmpty()) Text(sub, style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp), color = Lc.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (groups.all { it.second.isEmpty() }) Text("No open tasks. Add one above.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
    }
}

/* =====================================================================
   Event detail
   ===================================================================== */

private val DAY_LONG = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

@Composable
private fun DetailLine(icon: androidx.compose.ui.graphics.vector.ImageVector?, color: Color, text: String, bold: Boolean = false, dot: Color? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        if (dot != null) Box(Modifier.padding(top = 5.dp, start = 3.dp, end = 3.dp).size(12.dp).clip(CircleShape).background(dot))
        else if (icon != null) Icon(icon, null, Modifier.padding(top = 1.dp).size(18.dp), tint = color)
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.weight(1f))
    }
}

@Composable
internal fun EventDetail(ev: CalEvent, refDate: String, onClose: () -> Unit, onEdit: (Task) -> Unit, onDone: () -> Unit, onHabit: (Int) -> Unit, onGo: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val hb = if (ev.kind == "habit") state.habits.find { it.id == ev.refId } else null
    if (hb != null) { HabitDetail(ev, hb, refDate, onClose, onGo, onHabit); return }
    val t = if (ev.kind == "task") state.tasks.find { it.id == ev.refId } else null
    val cat = state.categories.find { it.id == ev.categoryId }
    val canDone = t != null && t.status == "active" && t.dueDate == ev.date && !ev.done
    val c = hex(ev.color)
    CalSheet(ev.title, onClose, footer = {
        if (t != null) GhostButton("Delete", {
            app.scope.launch {
                val ok = app.ask(if (t.recurrence != null) "Delete this repeating task?" else "Delete this task?", if (t.recurrence != null) "All its future dates are deleted too." else null, ok = "Delete", danger = true)
                if (ok) {
                    app.update { st -> st.copy(tasks = Blocking.dropBlocker(st.tasks.filter { it.id != t.id }, t.id)) }
                    app.toast("Deleted") { app.update { st -> st.copy(tasks = listOf(t) + st.tasks) } }
                    onClose()
                }
            }
        }, danger = true)
        Spacer(Modifier.weight(1f))
        if (t != null) GhostButton("Edit", { onEdit(t) })
        if (t == null) GhostButton("Open", onGo)
        if (canDone) PrimaryButton("Done", onDone, icon = Icons.Outlined.Check)
    }) {
        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(c))
            Column(Modifier.padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val whenText = "${Dates.nice(ev.date, true)} · ${CalLayout.wdName(ev.date)}" + if (CalendarRules.isTimed(ev)) " · ${CalendarRules.labelTime(ev.start!!)} – ${CalendarRules.labelTime(ev.end!!)}" else " · All day"
                DetailLine(Icons.Outlined.Schedule, c, whenText, bold = true)
                if (ev.recurring) {
                    val r = t?.recurrence
                    DetailLine(Icons.Outlined.Repeat, c, "Repeats" + if (r != null) " every ${if (r.every > 1) "${r.every} " else ""}${r.unit}${if (r.every > 1) "s" else ""}${if (r.weekdays != null) " on weekdays" else ""}" else "")
                }
                if (cat != null) DetailLine(null, c, cat.name, dot = hex(cat.color))
                if (ev.detail != null) DetailLine(Icons.Outlined.FiberManualRecord, c, ev.detail)
                if (!t?.notes.isNullOrEmpty()) Text(t!!.notes!!, style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ev.done) com.lifora.app.ui.components.Pill("Done", color = Lc.ok, background = Lc.okBg) else StatusPill(ev.status)
                    if (t != null && !canDone && !ev.done && !t.dueDate.isNullOrEmpty() && t.dueDate < ev.date) Text("Finish the ${Dates.nice(t.dueDate)} one first.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
                if (ev.kind == "task" && !ev.done) Text("Tip: drag a block to move it, or drag its bottom edge to change the length.${if (ev.recurring) " Moving a repeating task moves the whole series." else ""}", style = MaterialTheme.typography.bodySmall, color = Lc.faint)
                if (ev.date < refDate && ev.kind == "task" && !ev.done) Text("This is in the past and still open.", style = MaterialTheme.typography.bodySmall, color = Lc.faint)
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
    val col = hex(ev.color)
    CalSheet(hb.name, onClose, footer = {
        Spacer(Modifier.weight(1f))
        GhostButton("Open in Track", onGo)
        if (!future && target > 1 && c > 0) GhostButton("Undo one", { onHabit(-1) })
        if (!future) {
            if (target > 1) PrimaryButton("Add one", { onHabit(1) }, enabled = !done, icon = Icons.Outlined.Add)
            else if (done) GhostButton("Undo", { onHabit(1); onClose() })
            else PrimaryButton("Done", { onHabit(1); onClose() }, icon = Icons.Outlined.Check)
        }
    }) {
        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(col))
            Column(Modifier.padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DetailLine(Icons.Outlined.Schedule, col, "${Dates.nice(ev.date, true)} · ${CalLayout.wdName(ev.date)} · ${CalendarRules.labelTime(ev.start!!)} – ${CalendarRules.labelTime(ev.end!!)}", bold = true)
                DetailLine(Icons.Outlined.Repeat, col, "Habit · $days")
                if (target > 1) DetailLine(Icons.Outlined.FiberManualRecord, col, "$c of $target${if (ev.date == refDate) " today" else ""}")
                if (done) com.lifora.app.ui.components.Pill("Done", color = Lc.ok, background = Lc.okBg) else StatusPill(ev.status)
                if (!done) Text("Tip: drag the block to change its time, or its bottom edge to change the length. It changes every day the habit is planned.", style = MaterialTheme.typography.bodySmall, color = Lc.faint)
                if (future) Text("You can check this in on the day.", style = MaterialTheme.typography.bodySmall, color = Lc.faint)
            }
        }
    }
}
