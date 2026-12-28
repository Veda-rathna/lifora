package com.lifora.app.ui.money.more

import com.lifora.app.model.State
import androidx.compose.material.icons.outlined.Add
import com.lifora.app.domain.money
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Ledger
import com.lifora.app.model.ExpenseGroup
import com.lifora.app.model.GroupExpense
import com.lifora.app.model.GroupMember
import com.lifora.app.domain.Foreigns
import com.lifora.app.domain.MoneyStyle
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.add.MoneyField
import com.lifora.app.ui.add.Paid
import com.lifora.app.ui.add.priced
import com.lifora.app.ui.add.CategoryField
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.LChip
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

internal fun memberName(g: ExpenseGroup, id: String): String = if (id == Ledger.ME) "You" else g.members.firstOrNull { it.id == id }?.name ?: "Someone"

private val SPLIT_RE = Regex("[,\\n]")

/** What an expense without a category of its own counts as. */
internal fun usualCategory(state: State, g: ExpenseGroup): String = state.categories.find { it.id == g.categoryId }?.let { "Usual: ${it.name}" } ?: "No category"

/** New or edit group: name, people, category, whether the share counts as spending. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupForm(group: ExpenseGroup?, onClose: () -> Unit, onSaved: (String) -> Unit = {}) {
    val app = LocalApp.current
    val state = appState()
    val scope = rememberCoroutineScope()
    var g by remember { mutableStateOf(group ?: ExpenseGroup(Ids.uid(), "", listOf(GroupMember(Ledger.ME, "You")), emptyList(), true, createdAt = Dates.today())) }
    var who by remember { mutableStateOf("") }
    var solo by remember { mutableStateOf(group != null && group.members.size == 1) }
    val othersInUse = group != null && group.members.any { it.id != Ledger.ME && Ledger.memberInUse(group, it.id) }
    fun addMember(raw: String) {
        val names = raw.split(SPLIT_RE).map { it.trim() }.filter { it.isNotEmpty() }
        if (names.isEmpty()) return
        val have = g.members.map { it.name.lowercase() }.toMutableSet()
        val add = mutableListOf<GroupMember>()
        for (n in names) {
            val k = n.lowercase()
            if (k !in have && k != "you" && k != "me") { have += k; add += GroupMember(Ids.uid(), n) }
        }
        g = g.copy(members = g.members + add)
        who = ""
    }
    val suggestions = state.people.map { it.name }.filter { n -> g.members.none { it.name.lowercase() == n.lowercase() } }.take(8)
    val ok = g.name.isNotBlank() && (solo || g.members.size >= 2 || who.isNotBlank())
    AddSheet(if (group != null) "Edit group" else "New group", onClose, saveLabel = if (group != null) "Save" else "Create group", saveEnabled = ok, missing = if (g.name.isBlank()) "Add a group name" else "Add a friend", onSave = {
        val extra = if (!solo && who.isNotBlank()) who.split(SPLIT_RE).map { it.trim() }.filter { n -> n.isNotEmpty() && g.members.none { it.name.lowercase() == n.lowercase() } } else emptyList()
        val out = g.copy(name = g.name.trim(), members = if (solo) g.members.filter { it.id == Ledger.ME } else g.members + extra.map { GroupMember(Ids.uid(), it) })
        app.update { st ->
            if (st.groups.any { it.id == out.id }) st.copy(groups = st.groups.map { if (it.id == out.id) com.lifora.app.ui.add.formEdit(group, out, it) else it }) else st.copy(groups = listOf(out) + st.groups)
        }
        app.toast(if (group != null) "Group saved" else "${out.name} created")
        onClose(); onSaved(out.id)
    }, deleteLabel = if (group != null) "Delete" else null, onDelete = if (group != null) ({
        scope.launch {
            if (!app.ask("Delete ${group.name}?", "All its expenses are deleted too.", ok = "Delete", danger = true)) return@launch
            app.delete("Group deleted") { st -> st.copy(groups = st.groups.filter { it.id != group.id }) }
            onClose(); onSaved("")
        }
    }) else null) {
        Segmented(listOf(false to "With others", true to "Just me"), solo, { if (!(it && othersInUse)) solo = it })
        if (othersInUse) Hint("Others already have expenses in this group")
        LTextField(g.name, { g = g.copy(name = it) }, label = "Group name", placeholder = if (solo) "e.g. Wedding shopping, house repair, Goa trip" else "e.g. Ooty trip, flat expenses")
        if (solo) Hint("A solo group keeps your own spending for one thing together, like a trip or a project. You can add people later.")
        else {
            Field("People") {
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        for (m in g.members) {
                            val locked = m.id == Ledger.ME || (group != null && Ledger.memberInUse(group, m.id))
                            Row(Modifier.clip(CircleShape).background(Lc.panel2).border(1.dp, Lc.line2, CircleShape).padding(start = 14.dp, end = if (locked) 14.dp else 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (m.id == Ledger.ME) "You" else m.name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 9.dp))
                                if (!locked) IconButton({ g = g.copy(members = g.members.filter { it.id != m.id }) }, Modifier.size(40.dp)) { Icon(Icons.Outlined.Close, "Remove ${m.name}", Modifier.size(16.dp), tint = Lc.muted) }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LTextField(who, { t -> if (t.contains(',') || t.contains('\n')) addMember(t) else who = t }, Modifier.weight(1f), placeholder = if (g.members.size < 2) "Add a friend" else "Add more", description = "Add a person",
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { addMember(who) }))
                        IconButton({ addMember(who) }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Add, "Add this person") }
                    }
                }
            }
            if (suggestions.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                for (n in suggestions) LChip("+ $n", false, { addMember(n) })
            }
        }
        CategoryField(state, g.categoryId, { g = g.copy(categoryId = it) }, label = "Usual category")
        Hint("Each expense can have its own. This one is for those without.")
        ToggleRow("Count as my spending", g.countMyShare, { g = g.copy(countMyShare = it) })
        if (group != null) ToggleRow("Finished (moves it to the finished list)", g.archived == true, { g = g.copy(archived = if (it) true else null) })
    }
}

/** An empty amount in the currency of the group's last expense: on a trip the next one is in the same. */
internal fun lastPaid(book: com.lifora.app.data.RateBook, st: State, g: ExpenseGroup): Paid =
    priced(book, st.settings.currency, g.expenses.withIndex().maxWithOrNull(compareBy({ it.value.date }, { it.index }))?.value?.takeIf { it.kind == "expense" }?.let { x -> x.foreign?.takeIf { it.holds(x.amount) }?.code }, 0.0, Dates.today())

/** Full form for one group expense or payment, with exact amounts per person. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupExpenseForm(group: ExpenseGroup, expense: GroupExpense?, start: GroupExpense?, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val main = state.settings.money
    val scope = rememberCoroutineScope()
    val ids = group.members.map { it.id }
    var x by remember { mutableStateOf(expense ?: (start ?: GroupExpense(Ids.uid(), Dates.today(), "", 0.0, Ledger.ME, "expense", among = ids)).let { if (it.amount == 0.0 && it.foreign == null) it.copy(foreign = lastPaid(app.session.rates, state, group).foreign) else it }) }
    var exact by remember { mutableStateOf(!expense?.shares.isNullOrEmpty()) }
    val among = if (!x.among.isNullOrEmpty()) x.among!! else ids
    // the parts are typed in the currency of the expense; what they are in the main one is worked out when it is saved
    val paid = Paid(x.amount, x.foreign)
    val cur = paid.foreign?.let { MoneyStyle.of(it.code) } ?: main
    val shares = (if (paid.foreign == null) x.shares else x.parts ?: x.shares?.let { Foreigns.split(it, paid.typed, cur.code) }) ?: emptyMap()
    fun parts(p: Map<String, Double>?) { x = if (paid.foreign == null) x.copy(shares = p, parts = null) else x.copy(parts = p, shares = p) }
    val assigned = cur.round(shares.values.sum())
    val left = cur.round(paid.typed - assigned)
    val settle = x.kind == "settle"
    val ok = x.amount > 0 && (if (settle) !x.to.isNullOrEmpty() && x.to != x.paidBy else if (exact) Math.abs(left) < 0.0005 && assigned > 0 else among.isNotEmpty())
    val each = if (!exact && among.isNotEmpty()) Ledger.expenseShares(x.copy(amount = paid.typed, shares = null, among = among), ids) else emptyMap()
    val title = if (expense != null) (if (settle) "Edit payment" else "Edit expense") else if (settle) "Record a payment" else "Add to ${group.name}"
    AddSheet(title, onClose, onSave = {
        if (!ok) return@AddSheet
        val out = if (settle) GroupExpense(x.id, x.date, x.title.trim().ifEmpty { "Payment" }, x.amount, x.paidBy, "settle", to = x.to, foreign = paid.foreign)
        else GroupExpense(x.id, x.date, x.title.trim().ifEmpty { "Expense" }, x.amount, x.paidBy, "expense",
            among = if (exact) null else if (among.size == ids.size) null else among,
            shares = if (!exact) null else shares.filterValues { it > 0 }.let { if (paid.foreign == null) it else Foreigns.split(it, x.amount, main.code) }, categoryId = x.categoryId,
            foreign = paid.foreign, parts = if (exact && paid.foreign != null) shares.filterValues { it > 0 } else null)
        app.update { st ->
            st.copy(groups = st.groups.map { gg ->
                if (gg.id != group.id) gg
                else if (gg.expenses.any { it.id == out.id }) gg.copy(expenses = gg.expenses.map { if (it.id == out.id) out else it })
                else gg.copy(expenses = gg.expenses + out)
            })
        }
        app.toast(if (expense != null) "Saved" else if (settle) "Payment recorded" else "Expense added"); onClose()
    }, saveEnabled = ok, missing = if (x.amount <= 0) "Add an amount" else if (settle) "Choose who was paid" else if (exact) "Make the parts add up" else "Choose who to split with",
        deleteLabel = if (expense != null) "Delete" else null, onDelete = if (expense != null) ({
        scope.launch {
            if (!app.ask(if (settle) "Delete this payment?" else "Delete this expense?", ok = "Delete", danger = true)) return@launch
            app.delete(if (settle) "Payment deleted" else "Expense deleted") { st -> st.copy(groups = st.groups.map { gg -> if (gg.id == group.id) gg.copy(expenses = gg.expenses.filter { it.id != expense.id }) else gg }) }
            onClose()
        }
    }) else null) {
        if (expense == null && ids.size > 1) Segmented(listOf(false to "Expense", true to "Payment between people"), settle, { s ->
            x = if (s) x.copy(kind = "settle", to = ids.firstOrNull { it != x.paidBy }) else x.copy(kind = "expense", to = null)
        })
        if (!settle) LTextField(x.title, { x = x.copy(title = it) }, label = "What", placeholder = "e.g. Dinner, petrol, room")
        MoneyField(paid, { x = x.copy(amount = it.amount, foreign = it.foreign) }, x.date, label = "Amount") { x = x.copy(parts = shares.ifEmpty { null }.takeIf { _ -> it != null }, shares = shares.ifEmpty { null }) }
        if (!settle && state.categories.isNotEmpty()) CategoryField(state, x.categoryId, { x = x.copy(categoryId = it) }, emptyLabel = usualCategory(state, group))
        DateField(x.date, { v -> if (v != null) x = x.copy(date = v) }, label = "Date", max = Dates.today())
        if (ids.size > 1) {
            val people = group.members.map { it.id to memberName(group, it.id) }
            SelectField(people, x.paidBy, { p -> x = x.copy(paidBy = p, to = if (settle && x.to == p) ids.firstOrNull { it != p } else x.to) }, label = if (settle) "Paid by" else "Who paid")
            if (settle) {
                SelectField(people.filter { it.first != x.paidBy }, x.to ?: "", { x = x.copy(to = it) }, label = "Paid to")
            } else {
                Segmented(listOf(false to "Split equally", true to "Exact amounts"), exact, { e ->
                    exact = e
                    parts(if (e) each else null)
                })
                if (exact) Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    for (m in group.members) AmountField(shares[m.id]?.takeIf { it != 0.0 }, { v -> parts(shares + (m.id to (v ?: 0.0))) }, label = "${memberName(group, m.id)}'s part", currency = cur)
                    Hint(
                        if (paid.typed == 0.0) "Enter the total amount first." else if (Math.abs(left) < 0.0005) "Parts add up to the total."
                        else if (left > 0) "${fmtMoney(left, cur)} still to share out" else "${fmtMoney(-left, cur)} more than the total",
                        bad = paid.typed != 0.0 && Math.abs(left) >= 0.0005,
                    )
                } else Field("Split between") {
                    ChipRow { for (m in group.members) {
                        val on = m.id in among
                        LChip(memberName(group, m.id) + (each[m.id]?.takeIf { it != 0.0 }?.let { " ${fmtMoney(it, cur)}" } ?: ""), on, {
                            x = x.copy(among = if (on) among.filter { it != m.id } else among + m.id)
                        })
                    } }
                }
            }
        }
    }
}
