package com.lifora.app.ui.track

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Balance
import com.lifora.app.domain.Dates
import com.lifora.app.domain.JsCompat
import com.lifora.app.model.State
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private fun ago(n: Int) = if (n == 0) "today" else if (n == 1) "yesterday" else "$n days ago"

/** Balance sub-tab (Balance.tsx): one row per life area with its 30-day score. */
internal fun LazyListScope.balanceItems(state: State, app: AppController) {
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
    item("bal-intro") { Text("How much attention each part of your life got in the last 30 days.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
    item("bal-how") { HowItWorks() }
    items(active.size, key = { "b-" + active[it].id }) { BalanceRow(active[it]) { app.go(Tab.TASKS, "area:" + active[it].id) } }
    if (idle.isNotEmpty()) item("bal-idle") { IdleList(idle, app) }
}

@Composable
private fun HowItWorks() {
    var how by rememberSaveable { mutableStateOf(false) }
    Column {
        GhostButton("How the score works", { how = !how })
        if (how) Text(
            "Half of the score comes from tasks finished on time, a quarter from habits you kept, and a quarter from progress on goals. It looks at the last 30 days and only counts what you have set up for that area.",
            style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.padding(horizontal = Space.sm),
        )
    }
}

@Composable
private fun IdleList(idle: List<Balance.AreaBalance>, app: AppController) {
    var show by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).border(BorderStroke(1.dp, Lc.line2), RoundedCornerShape(14.dp))
                .clickable(role = Role.Button) { show = !show }.semantics { stateDescription = if (show) "Open" else "Closed" }.padding(horizontal = Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${idle.size} area${if (idle.size == 1) "" else "s"} with nothing yet", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            Icon(if (show) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, null, tint = Lc.muted)
        }
        if (show) for (r in idle) BalanceRow(r) { app.go(Tab.TASKS, "area:" + r.id) }
    }
}

@Composable
private fun BalanceRow(r: Balance.AreaBalance, onClick: () -> Unit) {
    val col = parseHexColor(r.color)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, Lc.line, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.md, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Dot(col)
            Text(r.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (r.neglected) Text(
                "Neglected", style = MaterialTheme.typography.labelSmall, color = Lc.warn,
                modifier = Modifier.border(1.dp, Lc.warn, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
            )
            if (r.score == null) Text("Nothing planned", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            else Text("${r.score}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
        Box(
            Modifier.padding(top = 8.dp, bottom = 6.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(Lc.line2.copy(alpha = .5f))
                .semantics { contentDescription = if (r.score == null) "No score" else "Score ${r.score} of 100" },
        ) { if ((r.score ?: 0) > 0) Box(Modifier.fillMaxHeight().fillMaxWidth(r.score!! / 100f).background(col)) }
        Text(if (r.daysSince == null) "No activity yet" else "Last activity ${ago(r.daysSince)}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
    }
}
