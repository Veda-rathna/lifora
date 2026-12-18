package com.lifora.app.ui.money.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Ledger
import com.lifora.app.domain.Transfer
import com.lifora.app.model.ExpenseGroup
import com.lifora.app.model.GroupExpense
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.PersonEntry
import com.lifora.app.model.PersonEntryKind
import com.lifora.app.model.State
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LChip
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/**
 * Turns what is left between you and the others into entries on the Owed list and settles it in the group
 * (MoneyPeople.tsx `moveToOwed`). New people go to the front of the list, like the web.
 */
internal fun moveToOwed(st: State, g: ExpenseGroup, transfers: List<Transfer>, ref: String = Dates.today()): State {
    if (st.groups.none { it.id == g.id }) return st
    var people = st.people
    val rows = mutableListOf<GroupExpense>()
    for (t in transfers) {
        if (t.from != Ledger.ME && t.to != Ledger.ME) continue
        val other = if (t.from == Ledger.ME) t.to else t.from
        val name = memberName(g, other)
        var p = people.firstOrNull { it.name.trim().lowercase() == name.trim().lowercase() }
        if (p == null) { p = MoneyPerson(Ids.uid(), name, createdAt = ref); people = listOf(p) + people }
        val pid = p.id
        val e = PersonEntry(Ids.uid(), ref, if (t.to == Ledger.ME) PersonEntryKind.LENT else PersonEntryKind.BORROWED, t.amount, g.name, g.id)
        people = people.map { if (it.id == pid) it.copy(entries = it.entries + e) else it }
        rows += GroupExpense(Ids.uid(), ref, "Moved to Owed", t.amount, t.from, "settle", to = t.to)
    }
    return st.copy(people = people, groups = st.groups.map { if (it.id == g.id) it.copy(expenses = it.expenses + rows) else it })
}

private sealed interface FormTarget {
    data object New : FormTarget
    data class Edit(val x: GroupExpense) : FormTarget
    data object Payment : FormTarget
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupDetail(groupId: String, onBack: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.currency
    val group = state.groups.firstOrNull { it.id == groupId }
    if (group == null) { LaunchedEffect(Unit) { onBack() }; return }
    val scope = rememberCoroutineScope()
    val ids = group.members.map { it.id }
    val idsKey = ids.joinToString(",")
    var text by remember { mutableStateOf("") }
    var paidBy by remember { mutableStateOf(Ledger.ME) }
    var among by remember { mutableStateOf(ids) }
    var bad by remember { mutableStateOf(false) }
    var form by remember { mutableStateOf<FormTarget?>(null) }
    var editing by remember { mutableStateOf(false) }
    // keep the split list in step when people are added or removed
    LaunchedEffect(idsKey) {
        among = among.filter { it in ids } + ids.filter { it !in among }
        if (paidBy !in ids) paidBy = Ledger.ME
    }

    val net = Ledger.groupBalances(group)
    val transfers = Ledger.settleUp(net)
    val total = Ledger.groupTotal(group)
    val mine = Ledger.myGroupShare(group)
    val sum = Ledger.memberSummary(group)
    val myNet = net[Ledger.ME] ?: 0.0
    val parsed = Ledger.parseQuickExpense(text)
    val all = among.size == ids.size
    val list = group.expenses.withIndex().sortedWith { a, b -> if (a.value.date == b.value.date) b.index - a.index else if (a.value.date < b.value.date) 1 else -1 }.map { it.value }
    val days = list.fold(mutableListOf<Pair<String, MutableList<GroupExpense>>>()) { acc, x ->
        val last = acc.lastOrNull()
        if (last != null && last.first == x.date) last.second.add(x) else acc.add(x.date to mutableListOf(x))
        acc
    }
    val solo = group.members.size == 1
    val count = group.expenses.count { it.kind == "expense" }
    val daysSpan = if (list.isNotEmpty()) Dates.diffDays(list.last().date, list.first().date) + 1 else 0
    val mineT = transfers.filter { it.from == Ledger.ME || it.to == Ledger.ME }

    fun quickAdd() {
        val p = Ledger.parseQuickExpense(text)
        if (p == null || among.isEmpty()) { bad = true; return }
        val x = GroupExpense(Ids.uid(), Dates.today(), p.title, p.amount, paidBy, "expense", among = if (all) null else among.toList())
        app.update { st -> st.copy(groups = st.groups.map { if (it.id == group.id) it.copy(expenses = it.expenses + x) else it }) }
        app.toast("${p.title} ${fmtMoney(p.amount, cur)} added") {
            app.update { st -> st.copy(groups = st.groups.map { if (it.id == group.id) it.copy(expenses = it.expenses.filter { v -> v.id != x.id }) else it }) }
        }
        text = ""; bad = false
    }
    fun record(t: Transfer) {
        val x = GroupExpense(Ids.uid(), Dates.today(), "Settled", t.amount, t.from, "settle", to = t.to)
        app.update { st -> st.copy(groups = st.groups.map { if (it.id == group.id) it.copy(expenses = it.expenses + x) else it }) }
        app.toast("${memberName(group, t.from)} paid ${memberName(group, t.to)} ${fmtMoney(t.amount, cur)}") {
            app.update { st -> st.copy(groups = st.groups.map { if (it.id == group.id) it.copy(expenses = it.expenses.filter { v -> v.id != x.id }) else it }) }
        }
    }

    MoreColumn {
        // header
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.heightIn(min = Space.tap).clickable(role = Role.Button, onClickLabel = "All groups") { onBack() }.padding(end = Space.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.ArrowBack, null, Modifier.size(18.dp))
                Text("Groups", style = MaterialTheme.typography.labelLarge)
            }
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            GhostButton("Edit group", { editing = true })
        }
        Text(buildAnnotatedString {
            append(group.name)
            if (group.archived == true) withStyle(SpanStyle(color = Lc.muted, fontWeight = FontWeight.Normal, fontSize = MaterialTheme.typography.bodySmall.fontSize)) { append(" \u00B7 finished") }
        }, style = MaterialTheme.typography.titleLarge)

        if (solo) {
            val big = group.expenses.fold(null as GroupExpense?) { a, b -> if (a == null || b.amount > a.amount) b else a }
            StatRow(if (MoreWide) 3 else 2) {
                MoreStat("Spent", fmtMoney(total, cur), Modifier.weight(1f), sub = "$count expense${if (count == 1) "" else "s"}")
                MoreStat("Biggest", fmtMoney(group.expenses.maxOfOrNull { it.amount }?.coerceAtLeast(0.0) ?: 0.0, cur), Modifier.weight(1f), sub = if (count > 0) big?.title else "Nothing yet")
                MoreStat("Per day", fmtMoney(if (daysSpan > 0) jsRound(total / daysSpan) else 0.0, cur), Modifier.weight(1f), sub = "over $daysSpan day${if (daysSpan == 1) "" else "s"}")
            }
        } else {
            StatRow(if (MoreWide) 3 else 2) {
                MoreStat("Group spent", fmtMoney(total, cur), Modifier.weight(1f), sub = "${group.members.size} people")
                MoreStat("Your share", fmtMoney(mine, cur), Modifier.weight(1f), sub = "You paid ${fmtMoney(sum.paid[Ledger.ME] ?: 0.0, cur)}")
                MoreStat(if (myNet > 0) "You get back" else if (myNet < 0) "You owe" else "Your balance", fmtMoney(Math.abs(myNet), cur), Modifier.weight(1f),
                    sub = if (myNet == 0.0) "All square" else if (myNet > 0) "from the others" else "to the others", tint = if (myNet > 0) Lc.okBg else if (myNet < 0) Lc.badBg else null)
            }
        }

        if (group.archived != true) MoreCard {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    LTextField(text, { text = it; bad = false }, Modifier.weight(1f), placeholder = "e.g. Dinner 1800", description = "What and how much", error = null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { quickAdd() }))
                    PrimaryButton("Add", { quickAdd() }, enabled = parsed != null && among.isNotEmpty())
                }
                if (!solo) {
                    Text("Paid by", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    ChipRow { for (m in group.members) LChip(memberName(group, m.id), paidBy == m.id, { paidBy = m.id }) }
                    Text("Split", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    ChipRow {
                        LChip("Everyone", all, { among = if (all) emptyList() else ids })
                        for (m in group.members) {
                            val on = !all && m.id in among
                            LChip(memberName(group, m.id), on, { among = if (all) listOf(m.id) else if (m.id in among) among.filter { it != m.id } else among + m.id })
                        }
                    }
                }
                val hint = buildAnnotatedString {
                    if (parsed != null && solo) {
                        append("Adds "); withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(parsed.title) }; append(" ${fmtMoney(parsed.amount, cur)} for today.")
                    } else if (parsed != null) {
                        append("Adds "); withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(parsed.title) }
                        append(" ${fmtMoney(parsed.amount, cur)}, paid by ${if (memberName(group, paidBy).lowercase() == "you") "you" else memberName(group, paidBy)}, ")
                        append(if (among.isNotEmpty()) "${fmtMoney(parsed.amount / among.size, cur)} each for ${if (all) "everyone" else among.joinToString(", ") { memberName(group, it) }}" else "pick who shares it")
                        append(".")
                    } else if (bad) append("Type what it was and the amount, e.g. Petrol 2500.")
                    else append("Type what it was and how much. Amounts like 2.5k work.")
                }
                Text(hint, style = MaterialTheme.typography.bodySmall, color = if (bad && parsed == null) Lc.warn else Lc.muted)
                LinkText("More options", { form = FormTarget.New })
            }
        }

        val settleCard: @Composable (Modifier) -> Unit = { mod ->
            MoreCard(mod) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    SubTitle("Settle up")
                    if (transfers.isEmpty()) Text(if (group.expenses.isNotEmpty()) "Everyone is square." else "Add expenses to see who owes whom.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    else for (t in transfers) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Text(buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(memberName(group, t.from)) }
                            append(if (t.from == Ledger.ME) " pay " else " pays ")
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(memberName(group, t.to)) }
                        }, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(fmtMoney(t.amount, cur), style = MaterialTheme.typography.titleSmall)
                        GhostButton("Paid", { record(t) })
                    }
                    if (mineT.isNotEmpty()) FlowRow(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
                        Text("Not paying now? ", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                        LinkText("Move your part to Owed", {
                            scope.launch {
                                val body = "Your part (${mineT.joinToString(", ") { "${memberName(group, it.from)} to ${memberName(group, it.to)} ${fmtMoney(it.amount, cur)}" }}) moves to the Owed list, and is marked settled here."
                                if (!app.ask("Move to Owed?", body, ok = "Move")) return@launch
                                app.update { st -> moveToOwed(st, group, transfers) }
                                app.toast("${transfers.count { it.from == Ledger.ME || it.to == Ledger.ME }} moved to Owed")
                            }
                        })
                    }
                    SubTitle("Each person")
                    Row(Modifier.fillMaxWidth()) {
                        for ((i, h) in listOf("Person", "Paid", "Share", "Balance").withIndex()) Text(h, Modifier.weight(if (i == 0) 1.1f else 1f), style = MaterialTheme.typography.labelSmall, color = Lc.muted, textAlign = if (i == 0) null else androidx.compose.ui.text.style.TextAlign.End)
                    }
                    for (m in group.members) {
                        val b = net[m.id] ?: 0.0
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                            Text(memberName(group, m.id), Modifier.weight(1.1f), style = MaterialTheme.typography.bodySmall)
                            Text(fmtMoney(sum.paid[m.id] ?: 0.0, cur), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            Text(fmtMoney(sum.share[m.id] ?: 0.0, cur), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            Text((if (b > 0) "+" else if (b < 0) MINUS else "") + fmtMoney(Math.abs(b), cur), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = if (b > 0) Lc.ok else if (b < 0) Lc.bad else Lc.muted, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        }
                    }
                    Hint("+ gets money back, $MINUS still has to pay.")
                }
            }
        }
        val expensesCard: @Composable (Modifier) -> Unit = { mod ->
            MoreCard(mod) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    SubTitle("Expenses", count = "$count")
                    if (days.isEmpty()) Text("Nothing added yet. Type the first one above, like \"Train tickets 3200\".", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    else for ((date, items) in days) {
                        Text(Dates.nice(date, true), style = MaterialTheme.typography.labelMedium, color = Lc.muted, modifier = Modifier.padding(top = Space.xs))
                        for (x in items) {
                            val s = Ledger.expenseShares(x, ids)
                            val n = s.size
                            val sub = if (x.kind == "settle") x.title else if (solo) "" else
                                "${memberName(group, x.paidBy)} paid \u00B7 ${if (!x.shares.isNullOrEmpty()) "exact split" else if (n == ids.size) "everyone" else "$n of ${ids.size}"}" +
                                    (s[Ledger.ME]?.takeIf { it != 0.0 }?.let { " \u00B7 your part ${fmtMoney(it, cur)}" } ?: "")
                            Row(Modifier.fillMaxWidth().heightIn(min = Space.tap).clickable(role = Role.Button) { form = FormTarget.Edit(x) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (x.kind == "settle") "${memberName(group, x.paidBy)} paid ${memberName(group, x.to ?: "")}" else x.title, style = MaterialTheme.typography.bodyLarge)
                                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                                }
                                Text(fmtMoney(x.amount, cur), style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                    if (group.archived != true && !solo) GhostButton("Record a payment", { form = FormTarget.Payment })
                }
            }
        }
        if (solo) expensesCard(Modifier.fillMaxWidth())
        else if (MoreWide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.Top) {
            settleCard(Modifier.weight(1f)); expensesCard(Modifier.weight(1f))
        } else { settleCard(Modifier.fillMaxWidth()); expensesCard(Modifier.fillMaxWidth()) }
    }
    when (val f = form) {
        null -> {}
        FormTarget.New -> GroupExpenseForm(group, null, null) { form = null }
        is FormTarget.Edit -> GroupExpenseForm(group, f.x, null) { form = null }
        FormTarget.Payment -> GroupExpenseForm(group, null, GroupExpense(Ids.uid(), Dates.today(), "", 0.0, ids.firstOrNull { it != Ledger.ME } ?: Ledger.ME, "settle", to = Ledger.ME)) { form = null }
    }
    if (editing) GroupForm(group, onClose = { editing = false }, onSaved = { id -> if (id.isEmpty()) onBack() })
}
