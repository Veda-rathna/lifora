package com.lifora.app.ui.money.more

import androidx.compose.foundation.layout.Spacer
import com.lifora.app.ui.money.groupCategoryDonut
import com.lifora.app.ui.money.Dot
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.money.paidDonut
import com.lifora.app.ui.components.tight
import com.lifora.app.domain.money
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoveDown
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.StatItem
import com.lifora.app.ui.components.StatPanel
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.lifora.app.domain.QuickExpense
import com.lifora.app.domain.Transfer
import com.lifora.app.domain.Foreigns
import com.lifora.app.domain.MoneyStyle
import com.lifora.app.ui.add.MoneyField
import com.lifora.app.ui.add.priced
import com.lifora.app.model.ExpenseGroup
import com.lifora.app.model.GroupExpense
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.PersonEntry
import com.lifora.app.model.PersonEntryKind
import com.lifora.app.model.State
import com.lifora.app.ui.components.GhostButton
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
    val cur = state.settings.money
    val group = state.groups.firstOrNull { it.id == groupId }
    if (group == null) { LaunchedEffect(Unit) { onBack() }; return }
    val scope = rememberCoroutineScope()
    val ids = group.members.map { it.id }
    val idsKey = ids.joinToString(",")
    var text by remember { mutableStateOf("") }
    var paid by remember { mutableStateOf(lastPaid(app.session.rates, state, group)) }
    var category by remember { mutableStateOf<String?>(null) }
    var form by remember { mutableStateOf<FormTarget?>(null) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(group.expenses.size) { text = ""; paid = lastPaid(app.session.rates, state, group); category = null }
    val net = Ledger.groupBalances(group)
    val transfers = Ledger.settleUp(net)
    val total = Ledger.groupTotal(group)
    val mine = Ledger.myGroupShare(group)
    val sum = Ledger.memberSummary(group)
    val myNet = net[Ledger.ME] ?: 0.0
    // "Dinner 1800" in the first box still works
    val parsed = if (paid.typed == 0.0) Ledger.parseQuickExpense(text, paid.foreign?.let { MoneyStyle.of(it.code) } ?: cur) else if (paid.amount > 0 && text.isNotBlank()) QuickExpense(text.trim(), paid.typed) else null
    // "Dinner 1800" in the currency that is picked
    fun worth(p: QuickExpense) = if (paid.typed != 0.0) paid else priced(app.session.rates, cur.code, paid.foreign?.code, p.amount, Dates.today())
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
        val p = parsed ?: return
        val w = worth(p)
        // no rate at all: the full form asks for the amount
        if (w.amount <= 0) { form = FormTarget.New; return }
        val x = GroupExpense(Ids.uid(), Dates.today(), p.title, w.amount, Ledger.ME, "expense", categoryId = category, foreign = w.foreign)
        app.update { st -> st.copy(groups = st.groups.map { if (it.id == group.id) it.copy(expenses = it.expenses + x) else it }) }
        app.toast("${p.title} ${Foreigns.text(w.foreign, w.amount) ?: fmtMoney(w.amount, cur)} added") {
            app.update { st -> st.copy(groups = st.groups.map { if (it.id == group.id) it.copy(expenses = it.expenses.filter { v -> v.id != x.id }) else it }) }
        }
        text = ""; paid = priced(app.session.rates, cur.code, w.foreign?.code, 0.0, Dates.today()); category = null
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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            GlassIconButton(Icons.Outlined.ArrowBack, "All groups", onBack)
            Column(Modifier.weight(1f)) {
                Text(group.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (group.archived == true) Text("Finished", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
            MoreMenu("More for ${group.name}", listOf(
                MoreItem("Edit group", Icons.Outlined.Edit, { editing = true }),
                MoreItem("Record a payment", Icons.Outlined.Payments, { form = FormTarget.Payment }, hidden = group.archived == true || solo),
                MoreItem("Move your part to Owed", Icons.Outlined.MoveDown, {
                    scope.launch {
                        val body = "Your part (${mineT.joinToString(", ") { "${memberName(group, it.from)} to ${memberName(group, it.to)} ${fmtMoney(it.amount, cur)}" }}) moves to the Owed list, and is marked settled here."
                        if (!app.ask("Move to Owed?", body, ok = "Move")) return@launch
                        app.update { st -> moveToOwed(st, group, transfers) }
                        app.toast("${transfers.count { it.from == Ledger.ME || it.to == Ledger.ME }} moved to Owed")
                    }
                }, hidden = solo || mineT.isEmpty()),
            ))
        }

        if (solo) {
            val big = group.expenses.fold(null as GroupExpense?) { a, b -> if (a == null || b.amount > a.amount) b else a }
            if (count > 0) StatPanel(listOf(
                StatItem("Spent", fmtMoney(total, cur), "$count expense${if (count == 1) "" else "s"}"),
                StatItem("Biggest", fmtMoney(group.expenses.maxOfOrNull { it.amount }?.coerceAtLeast(0.0) ?: 0.0, cur), big?.title),
                StatItem("Per day", fmtMoney(if (daysSpan > 0) jsRound(total / daysSpan) else 0.0, cur), "over $daysSpan day${if (daysSpan == 1) "" else "s"}"),
            ))
        } else if (group.expenses.isNotEmpty()) {
            StatPanel(listOf(
                StatItem("Group spent", fmtMoney(total, cur), "${group.members.size} people"),
                StatItem("Your share", fmtMoney(mine, cur), "You paid ${fmtMoney(sum.paid[Ledger.ME] ?: 0.0, cur)}"),
                StatItem(if (myNet > 0) "You get back" else if (myNet < 0) "You owe" else "Your balance", fmtMoney(Math.abs(myNet), cur),
                    if (myNet == 0.0) "All square" else if (myNet > 0) "from the others" else "to the others", if (myNet > 0) Lc.ok else if (myNet < 0) Lc.bad else Color.Unspecified),
            ))
        }

        if (group.archived != true) MoreCard {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                val what: @Composable (Modifier) -> Unit = { m ->
                    LTextField(text, { text = it }, m, placeholder = "e.g. Dinner", description = "What it was for", keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                }
                if (tight()) { what(Modifier); MoneyField(paid, { paid = it }, Dates.today(), onDone = { quickAdd() }) }
                else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) { what(Modifier.weight(1.3f)); MoneyField(paid, { paid = it }, Dates.today(), Modifier.weight(1f), onDone = { quickAdd() }) }
                if (state.categories.isNotEmpty()) SelectField(listOf("" to usualCategory(state, group)) + state.categories.map { it.id to it.name }, category ?: "", { category = it.ifEmpty { null } }, sheetTitle = "Category")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Row(
                        Modifier.weight(1f).heightIn(min = Space.tap).clickable(role = Role.Button, onClickLabel = "More options") { form = FormTarget.New },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (solo) "More options" else "Paid by You \u00B7 split by everyone", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = Lc.muted)
                    }
                    PrimaryButton("Add", { quickAdd() }, enabled = parsed != null)
                }
            }
        }

        val settleCard: @Composable (Modifier) -> Unit = { mod ->
            MoreCard(mod) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    SubTitle("Settle up")
                    if (transfers.isEmpty()) Text(if (group.expenses.isNotEmpty()) "Everyone is square." else "Add expenses to see who owes whom.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    else for (t in transfers) {
                        val who: @Composable (Modifier) -> Unit = { m ->
                            Text(buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(memberName(group, t.from)) }
                                append(if (t.from == Ledger.ME) " pay " else " pays ")
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(memberName(group, t.to)) }
                            }, m, style = MaterialTheme.typography.bodyMedium)
                        }
                        // large words: who pays whom has the line for itself, or the names would be broken
                        if (tight()) who(Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            if (!tight()) who(Modifier.weight(1f))
                            Text(fmtMoney(t.amount, cur), if (tight()) Modifier.weight(1f) else Modifier, style = MaterialTheme.typography.titleSmall)
                            GhostButton("Paid", { record(t) })
                        }
                    }
                    var each by rememberSaveable { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Space.tap).clickable(role = Role.Button, onClickLabel = if (each) "Hide" else "Show") { each = !each },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SubTitle("Each person", Modifier.weight(1f))
                        Icon(if (each) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = Lc.muted)
                    }
                    if (each) Row(Modifier.fillMaxWidth()) {
                        for ((i, h) in listOf("Person", "Paid", "Share", "Balance").withIndex()) Text(h, Modifier.weight(if (i == 0) 1.1f else 1f), style = MaterialTheme.typography.labelSmall, color = Lc.muted, textAlign = if (i == 0) null else androidx.compose.ui.text.style.TextAlign.End)
                    }
                    if (each) for (m in group.members) {
                        val b = net[m.id] ?: 0.0
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                            Text(memberName(group, m.id), Modifier.weight(1.1f), style = MaterialTheme.typography.bodyMedium)
                            Text(fmtMoney(sum.paid[m.id] ?: 0.0, cur), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            Text(fmtMoney(sum.share[m.id] ?: 0.0, cur), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            Text((if (b > 0) "+" else if (b < 0) MINUS else "") + fmtMoney(Math.abs(b), cur), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = if (b > 0) Lc.ok else if (b < 0) Lc.bad else Lc.muted, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        }
                    }
                }
            }
        }
        val categories = state.categories.associateBy { it.id }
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
                            val cat = if (x.kind == "settle") null else categories[group.categoryOf(x)]
                            val split = if (x.kind == "settle") x.title else if (solo) null else
                                "${memberName(group, x.paidBy)} paid \u00B7 ${if (!x.shares.isNullOrEmpty()) "exact split" else if (n == ids.size) "everyone" else "$n of ${ids.size}"}" +
                                    (s[Ledger.ME]?.takeIf { it != 0.0 }?.let { " \u00B7 your part ${fmtMoney(it, cur)}" } ?: "")
                            val sub = listOfNotNull(Foreigns.meta(x.foreign, x.amount), cat?.name, split).joinToString(" \u00B7 ")
                            Row(Modifier.fillMaxWidth().heightIn(min = Space.tap).clickable(role = Role.Button) { form = FormTarget.Edit(x) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                                if (categories.isNotEmpty()) { if (x.kind == "settle") Spacer(Modifier.size(8.dp)) else Dot(cat?.color ?: "#888888") }
                                Column(Modifier.weight(1f)) {
                                    Text(if (x.kind == "settle") "${memberName(group, x.paidBy)} paid ${memberName(group, x.to ?: "")}" else x.title, style = MaterialTheme.typography.bodyLarge)
                                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                                }
                                Text(fmtMoney(x.amount, cur), style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            }
        }
        val paid = if (solo) null else paidDonut(group, state)
        val byCategory = groupCategoryDonut(group, state)
        if (solo) { byCategory?.second?.invoke(); expensesCard(Modifier.fillMaxWidth()) }
        else if (MoreWide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.md)) { settleCard(Modifier); byCategory?.second?.invoke(); paid?.second?.invoke() }
            expensesCard(Modifier.weight(1f))
        } else { settleCard(Modifier.fillMaxWidth()); byCategory?.second?.invoke(); paid?.second?.invoke(); expensesCard(Modifier.fillMaxWidth()) }
    }
    when (val f = form) {
        null -> {}
        // the typed line goes along into the full form
        FormTarget.New -> GroupExpenseForm(group, null, parsed?.let { p -> worth(p).let { GroupExpense(Ids.uid(), Dates.today(), p.title, it.amount, Ledger.ME, "expense", among = ids, categoryId = category, foreign = it.foreign) } } ?: category?.let { GroupExpense(Ids.uid(), Dates.today(), text.trim(), 0.0, Ledger.ME, "expense", among = ids, categoryId = it) }) { form = null }
        is FormTarget.Edit -> GroupExpenseForm(group, f.x, null) { form = null }
        FormTarget.Payment -> GroupExpenseForm(group, null, GroupExpense(Ids.uid(), Dates.today(), "", 0.0, ids.firstOrNull { it != Ledger.ME } ?: Ledger.ME, "settle", to = Ledger.ME)) { form = null }
    }
    if (editing) GroupForm(group, onClose = { editing = false }, onSaved = { id -> if (id.isEmpty()) onBack() })
}
