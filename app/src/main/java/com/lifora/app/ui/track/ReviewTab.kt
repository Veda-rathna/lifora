package com.lifora.app.ui.track

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Focus
import com.lifora.app.domain.JsCompat
import com.lifora.app.domain.Review
import com.lifora.app.domain.TaskFlow
import com.lifora.app.model.State
import com.lifora.app.model.WeekReview
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.home.StuckSection
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.tasks.TSheet
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlin.math.max

/** Week review sub-tab (Track.tsx ReviewView). [from] is the Monday shown. */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.reviewItems(state: State, app: AppController, from: String, setFrom: (String) -> Unit, picking: Pair<String, String>?, setPicking: (Pair<String, String>?) -> Unit) {
    val ref = Dates.today()
    val r = Review.weekReview(state, from, ref)
    val cur = state.settings.currency
    val note = state.reviews.find { it.id == from }?.notes ?: ""
    val delta = JsCompat.round((r.rate - r.prevRate) * 100).toInt()
    val nothingYet = r.planned == 0 && r.sessions == 0 && r.spent == 0.0 && r.habits.planned == 0

    fun move(id: String, date: String) {
        val t = app.state.tasks.find { it.id == id } ?: return
        val n = TaskFlow.moveTask(t, date, "review")
        app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) n else it }) }
        app.offerAfterPush(n)
    }
    fun someday(id: String) { app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) it.copy(someday = true) else it }) }; app.toast("Moved to Someday") }
    fun done(id: String) { app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) Engine.completeTask(it, ref) else it }) }; app.toast("Marked done") }

    item("rv-nav") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            IconButton({ setFrom(Dates.addDays(from, -7)) }) { Icon(Icons.Outlined.ChevronLeft, "Previous week") }
            Text(weekRangeLabel(from, Dates.addDays(from, 6)), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
            IconButton({ setFrom(Dates.addDays(from, 7)) }, enabled = from < CalendarRules.weekStart(ref), modifier = Modifier.alpha(if (from < CalendarRules.weekStart(ref)) 1f else 0f)) { Icon(Icons.Outlined.ChevronRight, "Next week") }
        }
    }
    if (nothingYet) item("rv-empty") { TipEmpty("track-review", { app.add = AddKind.TASK }) }
    item("rv-stats") {
        StatGrid(listOf(
            { StatCell("Done of planned", "${JsCompat.round(r.rate * 100)}%", if (r.prevRate != 0.0 || delta != 0) "${if (delta >= 0) "+" else ""}$delta vs last week" else "${r.done} of ${r.planned}", if (delta < 0 && (r.prevRate != 0.0 || delta != 0)) Lc.bad else Lc.muted) },
            { StatCell("Done", "${r.done}", "${r.onTime} on time${if (r.skipped > 0) " \u00b7 ${r.skipped} skipped" else ""}", small = " / ${r.planned}") },
            { StatCell("Focus time", Focus.fmtDuration(r.focusMin), "${r.sessions} session${if (r.sessions == 1) "" else "s"}") },
            { StatCell("Habits", "${if (r.habits.planned > 0) JsCompat.round(r.habits.done.toDouble() / r.habits.planned * 100) else 0}%", "${r.habits.done} of ${r.habits.planned} check-ins") },
        ))
    }

    item("rv-cols") {
        val two = LocalConfiguration.current.screenWidthDp >= 820
        val time: @Composable () -> Unit = { TimeCard(r, cur) }
        val missed: @Composable () -> Unit = {
            MissedCard(r, ref, ::move, ::someday, ::done, { id, title -> setPicking(id to title) }, app)
        }
        if (two) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) { Box(Modifier.weight(1f)) { time() }; Box(Modifier.weight(1f)) { missed() } }
        else Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) { time(); missed() }
    }
    item("rv-stuck") { StuckSection() }
    item("rv-notes") {
        LCard(Modifier.fillMaxWidth()) {
            Text("Notes for this week", style = MaterialTheme.typography.titleSmall)
            Box(Modifier.padding(top = Space.sm)) {
                LTextField(
                    note, { v -> app.update { st -> st.copy(reviews = st.reviews.filter { it.id != from } + (if (v.isNotEmpty()) listOf(WeekReview(from, v)) else emptyList())) } },
                    singleLine = false, minLines = 3, placeholder = "What went well? What will you change next week?", description = "Notes for this week",
                )
            }
        }
    }
    if (picking != null) item("rv-pick") {
        TSheet("Move to a new date", { setPicking(null) }) {
            Text(picking.second, style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            DateField(null, { v -> if (v != null) { move(picking.first, v); app.toast("Moved to ${Dates.nice(v)}"); setPicking(null) } }, label = "Move ${picking.second} to", min = ref)
        }
    }
}

@Composable
private fun TimeCard(r: Review.ReviewData, cur: String) {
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
            Text("Solid: focus timer. Faded: scheduled tasks you finished.", style = MaterialTheme.typography.bodySmall, color = Lc.faint)
        }
        Box(Modifier.padding(top = Space.md).fillMaxWidth().height(1.dp).background(Lc.line))
        FlowRow(Modifier.padding(top = Space.md), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = Alignment.Bottom) {
            Text("Spent this week", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            Text(fmtMoney(r.spent, cur), style = MaterialTheme.typography.titleSmall)
            if (r.prevSpent != 0.0) Text(
                "${if (r.spent <= r.prevSpent) "" else "+"}${JsCompat.round((r.spent - r.prevSpent) / r.prevSpent * 100)}% vs last week",
                style = MaterialTheme.typography.bodySmall, color = if (r.spent <= r.prevSpent) Lc.muted else Lc.bad,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MissedCard(
    r: Review.ReviewData, ref: String, move: (String, String) -> Unit, someday: (String) -> Unit, done: (String) -> Unit,
    pick: (String, String) -> Unit, app: AppController,
) {
    LCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Missed", style = MaterialTheme.typography.titleSmall)
            Text("  ${r.missed.size}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            Box(Modifier.weight(1f))
            if (r.missed.isNotEmpty()) GhostButton("Auto-plan all", { app.modal = ShellModal.AutoPlan(r.missed.map { it.taskId }, 7) })
        }
        if (r.missed.isEmpty()) Text("Nothing missed. Well done.", style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.padding(top = Space.xs))
        else Column(Modifier.padding(top = Space.xs)) {
            for (m in r.missed) {
                FlowRow(Modifier.fillMaxWidth().padding(vertical = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(0.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).widthIn(min = 160.dp)) {
                        Text(m.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("was due ${Dates.nice(m.date)}", style = MaterialTheme.typography.bodySmall, color = Lc.bad)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GhostButton("Tomorrow", { move(m.taskId, Dates.addDays(ref, 1)); app.toast("Moved to tomorrow") })
                        MoreMenu("More actions for ${m.title}", listOf(
                            MoreItem("Pick date", Icons.Outlined.CalendarToday, { pick(m.taskId, m.title) }),
                            MoreItem("Someday", Icons.Outlined.Schedule, { someday(m.taskId) }),
                            MoreItem("Done", Icons.Outlined.Check, { done(m.taskId) }),
                        ))
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
            }
        }
    }
}
