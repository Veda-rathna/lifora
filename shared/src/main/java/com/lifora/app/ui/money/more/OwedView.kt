package com.lifora.app.ui.money.more

import com.lifora.app.ui.money.owedToYouDonut
import com.lifora.app.ui.money.youOweDonut
import com.lifora.app.ui.components.MoveWall
import com.lifora.app.ui.money.OwedRoom
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.ui.components.pageColumns
import com.lifora.app.ui.components.CardRows
import com.lifora.app.domain.money
import com.lifora.app.domain.MoneyStyle
import androidx.compose.material.icons.outlined.Edit
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.SelectField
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Ledger
import com.lifora.app.domain.SocialLink
import com.lifora.app.ui.together.PersonField
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.PersonEntry
import com.lifora.app.model.PersonEntryKind
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.LChip
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.FoldHeader
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.TSheet
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

internal val ENTRY_LABEL = mapOf(PersonEntryKind.LENT to "I gave them", PersonEntryKind.REPAID to "They paid me back", PersonEntryKind.BORROWED to "They gave me", PersonEntryKind.PAID to "I paid them back")
private val ENTRY_LINE = mapOf(PersonEntryKind.LENT to "You gave", PersonEntryKind.REPAID to "Paid you back", PersonEntryKind.BORROWED to "You borrowed", PersonEntryKind.PAID to "You paid back")
private val KINDS = listOf(PersonEntryKind.LENT, PersonEntryKind.REPAID, PersonEntryKind.BORROWED, PersonEntryKind.PAID)

/** "Ravi owes you 3,000" / "You owe Ravi 500" / "All settled". */
internal fun balanceText(name: String, b: Double, cur: MoneyStyle): String =
    if (b > 0) "$name owes you ${fmtMoney(b, cur)}" else if (b < 0) "You owe $name ${fmtMoney(-b, cur)}" else "All settled"

private fun today() = Dates.today()

/** The Owed sub-tab: who owes you and who you owe (inventory 5.13). Draws only the content, no page header. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwedView(openId: String?, setOpenId: (String?) -> Unit) {
    val state = appState()
    val cur = state.settings.money
    val people = state.people
    var showSettled by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    OnAddRequest(MoneyMoreAdd.owedTick) { adding = true }
    val totals = Ledger.peopleTotals(people)
    data class Row(val p: MoneyPerson, val b: Double, val last: String?)
    val rows = remember(people) {
        people.map { Row(it, Ledger.personBalance(it), Ledger.sortedEntries(it.entries).firstOrNull()?.date) }
            .sortedWith(compareByDescending<Row> { Math.abs(it.b) > 0 }.thenByDescending { it.b })
    }
    val active = rows.filter { it.b != 0.0 }
    val settled = rows.filter { it.b == 0.0 }
    val ref = today()
    MoreColumn {
        if (people.isEmpty()) TipEmpty("money-owed", { adding = true })
        else {
            val stats = listOfNotNull(
                if (totals.owedToMe != 0.0) StatItem("People owe you", fmtMoney(totals.owedToMe, cur), peopleText(active.count { it.b > 0 }), Lc.ok) else null,
                if (totals.iOwe != 0.0) StatItem("You owe", fmtMoney(totals.iOwe, cur), peopleText(active.count { it.b < 0 }), Lc.bad) else null,
            )
            if (stats.isNotEmpty()) StatPanel(stats)
            MoveWall("owed", active.map { (p, b, last) ->
                p.id to {
                    val late = b > 0 && !p.dueDate.isNullOrEmpty() && p.dueDate < ref
                    val time = when {
                        late -> "Was due ${Dates.nice(p.dueDate)}"
                        !p.dueDate.isNullOrEmpty() -> "By ${Dates.nice(p.dueDate)}"
                        last != null -> "Last ${Dates.nice(last)}"
                        else -> null
                    }
                    ListRow(p.name, meta = listOfNotNull(time, if (b > 0) "Owes you" else "You owe").joinToString(" \u00B7 "), metaColor = if (late) Lc.bad else Lc.muted,
                        onClick = { setOpenId(p.id) }, leading = { Avatar(p.name) }, amount = fmtMoney(Math.abs(b), cur), amountColor = if (b > 0) Lc.ok else Lc.bad)
                }
            }, pageColumns(), gap = Space.sm, lines = true)
            if (active.isEmpty()) Text("Everyone is settled up.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            if (settled.isNotEmpty()) FoldHeader("Settled", settled.size, showSettled) { showSettled = !showSettled }
            if (showSettled) CardRows(settled, pageColumns(), { it.p.id }) { (p, _, last) ->
                ListRow(p.name, meta = (if (last != null) "Last ${Dates.nice(last)} \u00B7 " else "") + "Settled", onClick = { setOpenId(p.id) }, leading = { Avatar(p.name) })
            }
            if (hasRoom(pageColumns())) OwedRoom(state, pageColumns()) { setOpenId(it) }
            else for ((_, chart) in listOfNotNull(owedToYouDonut(state), youOweDonut(state))) chart()
        }
    }
    if (adding) PersonForm(onClose = { adding = false })
    val open = people.firstOrNull { it.id == openId }
    if (open != null) PersonDetail(open.id, onClose = { setOpenId(null) })
}

/** Add money to a person: a new person, or a new entry for someone already in the list. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PersonForm(onClose: () -> Unit, onSaved: ((String) -> Unit)? = null) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.money
    var name by remember { mutableStateOf("") }
    var owesMe by remember { mutableStateOf(true) }
    var amount by remember { mutableStateOf<Double?>(null) }
    var date by remember { mutableStateOf(today()) }
    var due by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    var social by remember { mutableStateOf<SocialLink.Person?>(null) }
    val people = state.people
    val match = social?.let { s -> people.firstOrNull { it.person == s.id } } ?: people.firstOrNull { it.name.trim().lowercase() == name.trim().lowercase() }
    val ok = name.isNotBlank() && amount != null && amount!! > 0
    val save = save@{
        if (!ok) return@save
        val amt = amount!!
        val entry = PersonEntry(Ids.uid(), date, if (owesMe) PersonEntryKind.LENT else PersonEntryKind.BORROWED, amt, note.trim().ifEmpty { null })
        var id = match?.id
        app.update { st ->
            val p = match?.let { m -> st.people.firstOrNull { it.id == m.id } }
            if (p != null) st.copy(people = st.people.map { if (it.id == p.id) it.copy(entries = it.entries + entry, dueDate = due ?: it.dueDate, person = it.person ?: social?.id) else it })
            else { id = Ids.uid(); st.copy(people = listOf(MoneyPerson(id!!, name.trim(), dueDate = due, entries = listOf(entry), createdAt = today(), person = social?.id)) + st.people) }
        }
        val more = if (match != null) " more" else ""
        app.toast(if (owesMe) "${name.trim()} owes you ${fmtMoney(amt, cur)}$more" else "You owe ${name.trim()} ${fmtMoney(amt, cur)}$more")
        onClose()
        id?.let { onSaved?.invoke(it) }
    }
    AddSheet("Add money owed", onClose, save, saveEnabled = ok, missing = if (name.isBlank()) "Add a person" else "Add an amount") {
        Segmented(listOf(true to "They owe me", false to "I owe them"), owesMe, { owesMe = it })
        LTextField(name, { name = it }, label = "Person", placeholder = "e.g. Ravi",
            hint = if (match != null) "Already in your list (${balanceText(match.name, Ledger.personBalance(match), cur)}). This adds to it." else null)
        if (people.isNotEmpty() && name.isEmpty()) ChipRow { for (p in people.take(8)) LChip(p.name, false, { name = p.name }) }
        // who is tied already needs no second answer
        if (match?.person == null || social != null) PersonField(social?.id, name) { p -> social = p; if (p != null && name.isBlank()) name = p.name }
        AmountField(amount, { amount = it }, label = "Amount", currency = cur)
        DateField(date, { v -> if (v != null) date = v }, label = if (owesMe) "Given on" else "Taken on", max = today())
        DateField(due, { due = it }, label = "Pay back by (optional)", optional = true)
        LTextField(note, { note = it }, label = "Note (optional)", placeholder = "e.g. Hospital bill, hand loan")
    }
}

/** One money movement with a person: add or edit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EntryForm(person: MoneyPerson, entry: PersonEntry?, startKind: String?, onClose: () -> Unit) {
    val app = LocalApp.current
    val cur = appState().settings.money
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(entry?.kind ?: startKind ?: PersonEntryKind.LENT) }
    var amount by remember { mutableStateOf(entry?.amount) }
    var date by remember { mutableStateOf(entry?.date ?: today()) }
    var note by remember { mutableStateOf(entry?.note ?: "") }
    val others = person.entries.filter { it.id != entry?.id }
    val after = Ledger.personBalance(person.copy(entries = others + (amount?.takeIf { it > 0 }?.let { listOf(PersonEntry("preview", date, kind, it)) } ?: emptyList())))
    val ok = amount != null && amount!! > 0
    val save = save@{
        if (!ok) return@save
        val out = (entry ?: PersonEntry(Ids.uid(), date, kind, amount!!)).copy(kind = kind, amount = amount!!, date = date, note = note.trim().ifEmpty { null })
        app.update { st ->
            st.copy(people = st.people.map { p ->
                if (p.id != person.id) p
                else if (p.entries.any { it.id == out.id }) p.copy(entries = p.entries.map { if (it.id == out.id) out else it })
                else p.copy(entries = p.entries + out)
            })
        }
        app.toast(if (entry != null) "Saved" else "${ENTRY_LINE[kind]} ${fmtMoney(amount, cur)}")
        onClose()
    }
    AddSheet(if (entry != null) "Edit entry" else person.name, onClose, save, saveEnabled = ok, missing = "Add an amount",
        deleteLabel = if (entry != null) "Delete" else null,
        onDelete = if (entry != null) ({
            scope.launch {
                if (!app.ask("Delete this entry?", ok = "Delete", danger = true)) return@launch
                app.delete("Entry deleted") { st -> st.copy(people = st.people.map { p -> if (p.id == person.id) p.copy(entries = p.entries.filter { it.id != entry.id }) else p }) }
                onClose()
            }
        }) else null) {
        SelectField(KINDS.map { it to ENTRY_LABEL.getValue(it) }, kind, { kind = it }, label = "Type")
        AmountField(amount, { amount = it }, label = "Amount", currency = cur)
        DateField(date, { v -> if (v != null) date = v }, label = "Date", max = today())
        LTextField(note, { note = it }, label = "Note (optional)", placeholder = "e.g. GPay")
        ResultLine("After this: ${balanceText(person.name, after, cur)}", after)
    }
}

@Composable
internal fun PersonEdit(person: MoneyPerson, onClose: () -> Unit, onDeleted: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(person.name) }
    var due by remember { mutableStateOf(person.dueDate) }
    var note by remember { mutableStateOf(person.note ?: "") }
    var social by remember { mutableStateOf(person.person) }
    AddSheet("Edit person", onClose, {
        app.update { st -> st.copy(people = st.people.map { if (it.id == person.id) it.copy(name = name.trim(), dueDate = due?.ifEmpty { null }, note = note.trim().ifEmpty { null }, person = if (social != person.person) social else it.person) else it }) }
        app.toast("Saved"); onClose()
    }, saveEnabled = name.isNotBlank(), missing = "Add a name", deleteLabel = "Delete", onDelete = {
        scope.launch {
            if (!app.ask("Delete ${person.name}?", "All their entries are deleted too.", ok = "Delete", danger = true)) return@launch
            app.delete("${person.name} deleted") { st -> st.copy(people = st.people.filter { it.id != person.id }) }
            onDeleted()
        }
    }) {
        LTextField(name, { name = it }, label = "Name")
        PersonField(social, name) { social = it?.id }
        DateField(due, { due = it }, label = "Pay back by (optional)", optional = true)
        LTextField(note, { note = it }, label = "Note (optional)", placeholder = "e.g. Cousin, office friend")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PersonDetail(personId: String, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.money
    val person = state.people.firstOrNull { it.id == personId } ?: return
    var entry by remember { mutableStateOf<Pair<PersonEntry?, String?>?>(null) }
    var editing by remember { mutableStateOf(false) }
    val b = Ledger.personBalance(person)
    val list = Ledger.sortedEntries(person.entries)
    val ref = today()
    val late = b > 0 && !person.dueDate.isNullOrEmpty() && person.dueDate < ref
    val settle = {
        val e = PersonEntry(Ids.uid(), today(), Ledger.settleKind(b), Math.abs(b), "Settled in full")
        app.update { st -> st.copy(people = st.people.map { if (it.id == person.id) it.copy(entries = it.entries + e) else it }) }
        app.toast("Settled with ${person.name}") {
            app.update { st -> st.copy(people = st.people.map { if (it.id == person.id) it.copy(entries = it.entries.filter { x -> x.id != e.id }) else it }) }
        }
    }
    val heroColor = if (b > 0) Lc.ok else if (b < 0) Lc.bad else Lc.ink
    TSheet(person.name, onClose, footer = {
        if (b != 0.0) PrimaryButton(if (b > 0) "Paid back in full" else "I paid it all back", settle)
        MoreMenu("More ways to record", listOf(
            MoreItem("Got some back", Icons.Outlined.ArrowDownward, { entry = null to PersonEntryKind.REPAID }, hidden = !(b > 0)),
            MoreItem("Paid some back", Icons.Outlined.ArrowUpward, { entry = null to PersonEntryKind.PAID }, hidden = !(b < 0)),
            MoreItem("Gave more", Icons.Outlined.Add, { entry = null to PersonEntryKind.LENT }),
            MoreItem("Borrowed", Icons.Outlined.Remove, { entry = null to PersonEntryKind.BORROWED }),
            MoreItem("Edit person", Icons.Outlined.Edit, { editing = true }),
        ))
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (b > 0) "Owes you" else if (b < 0) "You owe" else "Balance", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            Text(fmtMoney(Math.abs(b), cur), style = MaterialTheme.typography.headlineMedium, color = heroColor)
            if (!person.dueDate.isNullOrEmpty() && b != 0.0)
                Text("${if (late) "Was due" else "Pay back by"} ${Dates.nice(person.dueDate, true)} (${Dates.relative(person.dueDate, ref)})", style = MaterialTheme.typography.bodyMedium, color = if (late) Lc.warn else Lc.muted)
            if (!person.note.isNullOrEmpty()) Text(person.note, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        SubTitle("History")
        if (list.isEmpty()) Text("No entries yet.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        else Column {
            for (e in list) {
                val came = e.kind == PersonEntryKind.REPAID || e.kind == PersonEntryKind.BORROWED
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Space.tap).clickable(role = Role.Button) { entry = e to null }.padding(vertical = Space.sm),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(ENTRY_LINE.getValue(e.kind) + if (!e.note.isNullOrEmpty()) " \u00B7 ${e.note}" else "", style = MaterialTheme.typography.bodyLarge)
                        Text(Dates.nice(e.date, true), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    }
                    Text((if (came) "+" else MINUS) + fmtMoney(e.amount, cur), style = MaterialTheme.typography.titleSmall, color = if (came) Lc.ok else Lc.ink)
                }
            }
        }
    }
    entry?.let { (e, k) -> EntryForm(person, e, k) { entry = null } }
    if (editing) PersonEdit(person, onClose = { editing = false }, onDeleted = { editing = false; onClose() })
}
