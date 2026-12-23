package com.lifora.app.ui.track

import com.lifora.app.ui.components.monthName
import com.lifora.app.ui.components.BarChart
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.ui.components.cardRows
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Balance
import com.lifora.app.domain.Dates
import com.lifora.app.domain.JsCompat
import com.lifora.app.model.State
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.Pill
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.tasks.TSheet
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private fun ago(n: Int) = if (n == 0) "today" else if (n == 1) "yesterday" else "$n days ago"

/** Balance sub-tab (Balance.tsx): one row per life area with its 30-day score. */
internal fun LazyListScope.balanceItems(columns: Int, state: State, app: AppController) {
    val ref = Dates.today()
    val rows = Balance.areaBalance(state, ref).sortedWith { a, b ->
        val n = (if (b.neglected) 1 else 0) - (if (a.neglected) 1 else 0)
        if (n != 0) n else {
            val s = (a.score ?: -1) - (b.score ?: -1)
            if (s != 0) s else JsCompat.localeCompare(a.name, b.name)
        }
    }
    val idle = rows.filter { it.score == null && it.daysSince == null }
    val active = rows.filter { it !in idle }
    if (active.isEmpty()) {
        item("bal-empty") {
            EmptyState("Nothing to score yet", "Add tasks, habits or goals to a life area to see its score.", actionLabel = "Add task", onAction = { app.add = AddKind.TASK }, icon = Icons.Outlined.DonutLarge)
        }
        return
    }
    item("bal-how") { HowItWorks() }
    cardRows(active, columns, { "b-" + it.id }) { a -> BalanceRow(a, if (hasRoom(columns)) state else null) { app.go(Tab.TASKS, "area:" + a.id) } }
    if (idle.isNotEmpty()) item("bal-idle") { IdleList(idle, app) }
}

@Composable
private fun HowItWorks() {
    var how by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Last 30 days", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        GlassIconButton(Icons.Outlined.Info, "How the score works", { how = true })
    }
    if (how) TSheet("How the score works", { how = false }) {
        Text("How much attention each part of your life got in the last 30 days.", style = MaterialTheme.typography.bodyMedium)
        Text(
            "Half of the score comes from tasks finished on time, a quarter from habits you kept, and a quarter from progress on goals. It looks at the last 30 days and only counts what you have set up for that area.",
            style = MaterialTheme.typography.bodyMedium, color = Lc.muted,
        )
    }
}

@Composable
private fun IdleList(idle: List<Balance.AreaBalance>, app: AppController) {
    var show by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        ListRow(
            "${idle.size} area${if (idle.size == 1) "" else "s"} with nothing yet", Modifier.semantics { stateDescription = if (show) "Open" else "Closed" }, onClick = { show = !show },
            trailing = { Icon(if (show) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, null, Modifier.padding(end = Space.md), tint = Lc.muted) },
        )
        if (show) for (r in idle) BalanceRow(r) { app.go(Tab.TASKS, "area:" + r.id) }
    }
}

@Composable
private fun BalanceRow(r: Balance.AreaBalance, open: State? = null, onClick: () -> Unit) {
    val col = parseHexColor(r.color)
    ListRow(
        r.name, meta = if (r.daysSince == null) "No activity yet" else "Last activity ${ago(r.daysSince)}", onClick = onClick,
        leading = { Box(Modifier.padding(start = Space.xs)) { Dot(col, 8.dp) } },
        amount = r.score?.toString(),
        trailing = if (r.neglected || r.score == null) ({
            if (r.neglected) Pill("Neglected", color = Lc.warn, background = Lc.warnBg)
            if (r.score == null) Text("Nothing planned", Modifier.padding(start = Space.sm), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            Spacer(Modifier.width(Space.md))
        }) else null,
        below = {
            ProgressBar((r.score ?: 0) / 100f, col, description = if (r.score == null) "No score" else "Score ${r.score} of 100")
            if (open != null) ScoreParts(r, open, col)
        },
    )
}

/** In a wide window: what the score is made of, and the area's last six months. */
@Composable
private fun ScoreParts(r: Balance.AreaBalance, state: State, color: androidx.compose.ui.graphics.Color) {
    val p = r.parts
    val parts = listOfNotNull(
        if (p.tasks.due > 0) "Tasks on time" to "${p.tasks.onTime} of ${p.tasks.due}" else null,
        if (p.habits.planned > 0) "Habits kept" to "${p.habits.done} of ${p.habits.planned}" else null,
        if (p.goals.count > 0) "Goals reached" to "${Math.round(p.goals.avgPct * 100)}%" else null,
    )
    val months = androidx.compose.runtime.remember(state, r.id) { Balance.balanceHistory(state).find { it.id == r.id }?.points.orEmpty() }
    Row(Modifier.fillMaxWidth().padding(top = Space.md), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((name, value) in parts) Row(Modifier.fillMaxWidth()) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1)
                Text(value, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
        }
        if (months.count { it.score != null } > 1) BarChart(
            months.map { (it.score ?: 0).toFloat() }, Modifier.weight(1f), months.map { monthName(it.month) }, color = color.copy(alpha = .8f), height = 44.dp,
            description = "Score by month: " + months.joinToString { "${monthName(it.month)} ${it.score ?: "none"}" },
        )
    }
}
