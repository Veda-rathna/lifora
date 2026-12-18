package com.lifora.app.ui.money.more

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Luggage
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
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Ledger
import com.lifora.app.model.ExpenseGroup
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private const val GROUPS_TEXT = "Going on a trip or sharing a flat? Make a group, add your friends and type each expense as it happens. Lifora works out who owes whom. A \"Just me\" group keeps your own spending for one thing together."

/** The Groups sub-tab: the list of trips and shared homes, or one group opened (inventory 5.14). Draws only the content. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupsView() {
    val state = appState()
    val cur = state.settings.currency
    val groups = state.groups
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    OnAddRequest(MoneyMoreAdd.groupTick) { adding = true }
    val open = groups.firstOrNull { it.id == openId }
    BackHandler(enabled = open != null) { openId = null }
    if (open != null) {
        GroupDetail(open.id, onBack = { openId = null })
    } else {
        val live = groups.filter { it.archived != true }
        val done = groups.filter { it.archived == true }
        MoreColumn {
            if (groups.isEmpty()) {
                val tip = com.lifora.app.ui.Tips.TIPS.getValue("money-groups")
                EmptyState(tip.title, GROUPS_TEXT, tip.example, tip.actionLabel, { adding = true }, Icons.Outlined.Luggage)
            } else {
                Text("Split costs for trips and shared homes. Settle up when you are back.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                if (live.isNotEmpty()) GroupGrid(live, cur, { openId = it }, extra = { AddTile("New group", Icons.Outlined.Add, { adding = true }) })
                else Text("No open groups.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                if (done.isNotEmpty()) LinkText("${if (showDone) "Hide" else "Show"} finished (${done.size})", { showDone = !showDone })
                if (showDone) GroupGrid(done, cur, { openId = it })
            }
        }
    }
    if (adding) GroupForm(null, onClose = { adding = false }, onSaved = { id -> if (id.isNotEmpty()) openId = id })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupGrid(groups: List<ExpenseGroup>, cur: String, onOpen: (String) -> Unit, extra: (@Composable () -> Unit)? = null) {
    val cols = if (MoreWide) 2 else 1
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalArrangement = Arrangement.spacedBy(Space.md), maxItemsInEachRow = cols) {
        for (g in groups) GroupCard(g, cur, { onOpen(g.id) }, Modifier.weight(1f))
        if (extra != null) androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { extra() }
        val n = groups.size + (if (extra != null) 1 else 0)
        if (cols == 2 && n % 2 == 1) Spacer(Modifier.weight(1f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupCard(g: ExpenseGroup, cur: String, onClick: () -> Unit, modifier: Modifier) {
    val b = Ledger.groupBalances(g)[Ledger.ME] ?: 0.0
    MoreCard(modifier, onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Icon(Icons.Outlined.Luggage, null, Modifier.size(20.dp), tint = Lc.muted)
            Text(g.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        }
        Text(if (g.members.size == 1) "Just you" else g.members.joinToString(", ") { if (it.id == Ledger.ME) "You" else it.name }, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Spent ${fmtMoney(Ledger.groupTotal(g), cur)}", style = MaterialTheme.typography.bodySmall)
            if (g.members.size == 1) Text("${g.expenses.size} expense${if (g.expenses.size == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            else Text(if (b > 0) "You get back ${fmtMoney(b, cur)}" else if (b < 0) "You owe ${fmtMoney(-b, cur)}" else "All square", style = MaterialTheme.typography.bodySmall, color = if (b > 0) Lc.ok else if (b < 0) Lc.bad else Lc.muted)
        }
    }
}



