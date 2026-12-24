package com.lifora.app.ui.track

import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.pageColumns
import com.lifora.app.platform.screen
import com.lifora.app.domain.money
import com.lifora.app.domain.MoneyStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Focus
import com.lifora.app.domain.JsCompat
import com.lifora.app.domain.Review
import com.lifora.app.domain.Stuck
import com.lifora.app.domain.TaskFlow
import com.lifora.app.model.State
import com.lifora.app.model.WeekReview
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.components.StatItem
import com.lifora.app.ui.components.StatPanel
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.home.StuckSection
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.finishTask
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.tasks.TSheet
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlin.math.max

/** Week review sub-tab (Track.tsx ReviewView). [from] is the Monday shown. */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.reviewItems(state: State, app: AppController, from: String, setFrom: (String) -> Unit, setPicking: (Pair<String, String>?) -> Unit) {
    val ref = Dates.today()
    val r = Review.weekReview(state, from, ref)
    val cur = state.settings.money
    val note = state.reviews.find { it.id == from }?.notes ?: ""
    val delta = JsCompat.round((r.rate - r.prevRate) * 100).toInt()
    val nothingYet = r.planned == 0 && r.sessions == 0 && r.spent == 0.0 && r.habits.planned == 0

    fun move(id: String, date: String) = app.moveMissed(id, date)
    fun someday(id: String) {
        val was = app.state.tasks.find { it.id == id }?.someday
        fun set(v: Boolean?) = app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) it.copy(someday = v) else it }) }
        set(true)
        app.toast("Moved to Someday") { set(was) }
    }
    fun done(id: String) { app.finishTask(id) }

    // nothing anywhere yet: only the empty state
    if (state.tasks.isEmpty() && state.habits.isEmpty() && state.focusSessions.isEmpty() && state.reviews.isEmpty() && state.manualExpenses.isEmpty()) {
        item("rv-empty") { TipEmpty("track-review", { app.add = AddKind.TASK }) }
        return
    }
    item("rv-nav") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            IconButton({ setFrom(Dates.addDays(from, -7)) }) { Icon(Icons.Outlined.ChevronLeft, "Previous week") }
            Text(weekRangeLabel(from, Dates.addDays(from, 6)), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
            IconButton({ setFrom(Dates.addDays(from, 7)) }, enabled = from < CalendarRules.weekStart(ref), modifier = Modifier.alpha(if (from < CalendarRules.weekStart(ref)) 1f else 0f)) { Icon(Icons.Outlined.ChevronRight, "Next week") }
        }
    }
    if (nothingYet) item("rv-none") { Text("Nothing recorded this week.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
    else item("rv-stats") {
        StatPanel(listOf(
            StatItem("Done of planned", "${JsCompat.round(r.rate * 100)}%", if (r.prevRate != 0.0 || delta != 0) "${if (delta >= 0) "+" else ""}$delta vs last week" else "${r.done} of ${r.planned}",
                if (delta < 0 && (r.prevRate != 0.0 || delta != 0)) Lc.bad else Color.Unspecified),
            StatItem("Done", "${r.done} / ${r.planned}", "${r.onTime} on time${if (r.skipped > 0) " \u00b7 ${r.skipped} skipped" else ""}"),
            StatItem("Focus time", Focus.fmtDuration(r.focusMin), "${r.sessions} session${if (r.sessions == 1) "" else "s"}"),
            StatItem("Habits", "${if (r.habits.planned > 0) JsCompat.round(r.habits.done.toDouble() / r.habits.planned * 100) else 0}%", "${r.habits.done} of ${r.habits.planned} check-ins"),
        ))
    }

    val showTime = r.byCategory.isNotEmpty() || r.spent != 0.0 || r.prevSpent != 0.0
    if (showTime || r.missed.isNotEmpty()) item("rv-cols") {
        val two = (if (IS_COMPUTER) pageColumns() > 1 else screen().screenWidthDp >= 820) && showTime && r.missed.isNotEmpty()
        val time: @Composable () -> Unit = { if (showTime) TimeCard(r, cur) }
        val missed: @Composable () -> Unit = {
            if (r.missed.isNotEmpty()) MissedList(r, ref, ::move, ::someday, ::done, { id, title -> setPicking(id to title) }, app)
        }
        if (two) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) { Box(Modifier.weight(1f)) { time() }; Box(Modifier.weight(1f)) { missed() } }
        else Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) { time(); missed() }
    }
    if (Stuck.stuckTasks(state, ref).isNotEmpty()) item("rv-stuck") { StuckSection() }
    item("rv-notes") { WeekNotes(app, from, note) }
}

/** The notes of the week that starts on [from]: a saved [note] is text with Edit, otherwise a box with Save. What is not saved yet stays in [AppController.noteDrafts]. */
@Composable
private fun WeekNotes(app: AppController, from: String, note: String) {
    val draft = app.noteDrafts[from]
    val editing = draft != null || note.isBlank()
    fun put(text: String) = app.update { st -> st.copy(reviews = st.reviews.filter { it.id != from } + (if (text.isNotEmpty()) listOf(WeekReview(from, text)) else emptyList())) }
    fun save() {
        val text = draft.orEmpty().trim()
        put(text)
        app.noteDrafts.remove(from)
        if (text.isEmpty()) app.toast("Notes removed") { put(note) } else app.toast("Notes saved")
    }
    LCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Notes for this week", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (!editing) GhostButton("Edit", { app.noteDrafts[from] = note })
        }
        if (!editing) Text(note, Modifier.padding(top = Space.sm), style = MaterialTheme.typography.bodyLarge)
        else {
            Box(Modifier.padding(top = Space.sm)) {
                LTextField(
                    draft ?: note, { app.noteDrafts[from] = it },
                    singleLine = false, minLines = 3, placeholder = "What went well? What will you change next week?", description = "Notes for this week",
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End)) {
                if (draft != null) GhostButton("Cancel", { app.noteDrafts.remove(from) })
                PrimaryButton("Save", ::save, enabled = draft != null && draft.trim() != note.trim())
            }
        }
    }
}

/** Moves a missed task to [date]. */
private fun AppController.moveMissed(id: String, date: String) {
    val t = state.tasks.find { it.id == id } ?: return
    val n = TaskFlow.moveTask(t, date, "review")
    update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) n else it }) }
    offerAfterPush(n)
}

/** "Pick date" of a missed task ([task]: its id and title). */
@Composable
internal fun PickNewDate(app: AppController, task: Pair<String, String>, onClose: () -> Unit) = TSheet("Move to a new date", onClose) {
    Text(task.second, style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    DateField(null, { v -> if (v != null) { app.moveMissed(task.first, v); app.toast("Moved to ${Dates.nice(v)}"); onClose() } }, label = "Move ${task.second} to", min = Dates.today())
}

@Composable
private fun TimeCard(r: Review.ReviewData, cur: MoneyStyle) {
    val maxCat = max(1, r.byCategory.maxOfOrNull { it.focusMin + it.taskMin } ?: 1)
    LCard(Modifier.fillMaxWidth()) {
        Text("Time by category", style = MaterialTheme.typography.titleSmall)
        if (r.byCategory.isEmpty()) Text("Finish timed tasks or use the focus timer to see your time here.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted, modifier = Modifier.padding(top = Space.xs))
        else Column(Modifier.padding(top = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            for (c in r.byCategory) {
                val col = com.lifora.app.ui.components.parseHexColor(c.color)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Dot(col)
                        Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(Focus.fmtDuration(c.focusMin + c.taskMin), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    }
                    Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Lc.panel3)) {
                        if (c.focusMin > 0) Box(Modifier.weight(c.focusMin.toFloat() / maxCat).height(8.dp).background(col))
                        if (c.taskMin > 0) Box(Modifier.weight(c.taskMin.toFloat() / maxCat).height(8.dp).background(col.copy(alpha = .4f)))
                        val rest = 1f - (c.focusMin + c.taskMin).toFloat() / maxCat
                        if (rest > 0.001f) Box(Modifier.weight(rest))
                    }
                }
            }
        }
        Box(Modifier.padding(top = Space.md).fillMaxWidth().height(1.dp).background(Lc.line))
        FlowRow(Modifier.padding(top = Space.md), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = Alignment.Bottom) {
            Text("Spent this week", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            Text(fmtMoney(r.spent, cur), style = MaterialTheme.typography.titleSmall)
            if (r.prevSpent != 0.0) Text(
                "${if (r.spent <= r.prevSpent) "" else "+"}${JsCompat.round((r.spent - r.prevSpent) / r.prevSpent * 100)}% vs last week",
                style = MaterialTheme.typography.bodySmall, color = Lc.muted,
            )
        }
    }
}

@Composable
private fun MissedList(
    r: Review.ReviewData, ref: String, move: (String, String) -> Unit, someday: (String) -> Unit, done: (String) -> Unit,
    pick: (String, String) -> Unit, app: AppController,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        SectionHeader("Missed", count = r.missed.size) { GhostButton("Auto-plan all", { app.modal = ShellModal.AutoPlan(r.missed.map { it.taskId }, 7) }) }
        for (m in r.missed) ListRow(
            m.title, leaving = m.taskId in app.finishing, meta = "was due ${Dates.nice(m.date)}", metaColor = Lc.bad,
            trailing = {
                GhostButton("Today", { move(m.taskId, ref); app.toast("Moved to today") })
                MoreMenu("More actions for ${m.title}", listOf(
                    MoreItem("Tomorrow", Icons.Outlined.Event, { move(m.taskId, Dates.addDays(ref, 1)); app.toast("Moved to tomorrow") }),
                    MoreItem("Pick date", Icons.Outlined.CalendarToday, { pick(m.taskId, m.title) }),
                    MoreItem("Someday", Icons.Outlined.Schedule, { someday(m.taskId) }),
                    MoreItem("Done", Icons.Outlined.Check, { done(m.taskId) }),
                ))
            },
        )
    }
}
