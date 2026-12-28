package com.lifora.app.ui.money.more

import com.lifora.app.ui.components.FoldHeader
import com.lifora.app.ui.money.ownedDonut
import androidx.compose.ui.graphics.Color
import com.lifora.app.domain.NetWorth
import com.lifora.app.ui.components.tight
import com.lifora.app.ui.money.accountsDonut
import com.lifora.app.ui.components.MoveWall
import com.lifora.app.ui.money.AccountsRoom
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.wideButton
import com.lifora.app.ui.components.pageColumns
import com.lifora.app.ui.components.CardRows
import com.lifora.app.platform.BackHandler
import com.lifora.app.domain.money
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.RequestQuote
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Accounts
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Foreigns
import com.lifora.app.domain.code
import com.lifora.app.domain.style
import com.lifora.app.model.Account
import com.lifora.app.model.Arrived
import com.lifora.app.model.State
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.Transfer
import com.lifora.app.ui.Tips
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.add.ExpenseForm
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.add.ReceivedForm
import com.lifora.app.ui.add.replaceOrAddFirst
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

internal fun accountIcon(kind: String): ImageVector = when (kind) {
    "cash" -> Icons.Outlined.Payments
    "bank" -> Icons.Outlined.AccountBalance
    "card" -> Icons.Outlined.CreditCard
    "loan" -> Icons.Outlined.RequestQuote
    "other" -> Icons.Outlined.AccountBalanceWallet
    else -> Icons.Outlined.Lock
}

/** " · about ₹1,20,000" for an account in another currency, else nothing. */
private fun inMain(a: Account, balance: Double, state: State): String =
    if (a.code(state) == state.settings.currency) "" else Accounts.inMain(state, a, balance)?.let { " \u00B7 about ${state.settings.money.format(it)}" } ?: " \u00B7 no rate yet, not in the total"

/** The page Accounts: the net worth, what is in hand, every account with its balance now, or one account opened with what moved it. Draws only the content. */
@Composable
fun AccountsView(openId: String?, setOpenId: (String?) -> Unit) {
    val state = appState()
    val cur = state.settings.money
    val moved = remember(state) { Accounts.moved(state) }
    val live = Accounts.live(state)
    val nw = remember(state) { NetWorth.netWorth(state, Dates.today()) }
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    var transfer by rememberSaveable { mutableStateOf(false) }
    var archived by rememberSaveable { mutableStateOf(false) }
    val open = state.accounts.firstOrNull { it.id == openId }
    BackHandler(enabled = open != null) { setOpenId(null) }
    if (open != null) AccountDetail(open, Accounts.balance(open, moved), onBack = { setOpenId(null) })
    else MoreColumn {
        val others = otherWorth(nw)
        if (nw.rows.isNotEmpty()) NetWorthCard(nw)
        if (live.isEmpty()) {
            val tip = Tips.TIPS.getValue("money-accounts")
            EmptyState(tip.title, tip.text, tip.example, "Add wallet cash", { adding = "cash" }, Icons.Outlined.AccountBalanceWallet)
            SecondaryButton("Add a bank account", { adding = "bank" }, Modifier.wideButton(), icon = Icons.Outlined.AccountBalance)
            if (others.isNotEmpty()) CardGroups("account-groups", others)
        } else {
            val mine = Accounts.receivable(state)
            val stale = nw.rows.filter { it.stale == true }.map { it.key }.toSet()
            fun sum(l: List<Account>) = fmtMoney(l.sumOf { Accounts.worth(state, it, moved) ?: 0.0 }, cur)
            MoreCard { Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("In hand", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                Text(sum(mine), style = MaterialTheme.typography.headlineMedium)
                val cash = mine.filter { it.kind == "cash" }
                val rest = mine - cash.toSet()
                if (cash.isNotEmpty() && rest.isNotEmpty()) Text("Cash ${sum(cash)} \u00B7 Bank ${sum(rest)}", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            } }
            if (live.size > 1) SecondaryButton("Transfer between accounts", { transfer = true }, Modifier.wideButton(), icon = Icons.Outlined.SwapHoriz)
            CardGroups("account-groups", listOf(
                "Cash and bank" to mine,
                "Cards and loans" to live.filter { it.liability },
                "Deposits and gold" to live.filter { !it.liability && it !in mine },
            ).filter { it.second.isNotEmpty() }.map { (name, list) -> name to @Composable {
                MoveWall("accounts", list.map { a -> a.id to { ListRow(
                    a.name, meta = if (a.id in stale) "Update due" else if (a.liability) "${KIND_LABEL[a.kind]} \u00B7 you owe" else KIND_LABEL[a.kind] + inMain(a, Accounts.balance(a, moved), state), metaColor = if (a.id in stale) Lc.warn else Color.Unspecified, amount = a.style(state).format(Accounts.balance(a, moved)),
                    leading = { Icon(accountIcon(a.kind), null, Modifier.size(22.dp), tint = Lc.muted) }, onClick = { setOpenId(a.id) },
                ) } }, 1, gap = Space.sm)
            } } + others)
            if (hasRoom(pageColumns())) AccountsRoom(state, pageColumns()) { setOpenId(it) } else accountsDonut(state)?.second?.invoke()
        }
        ownedDonut(nw, state)?.second?.invoke()
        val away = state.accounts.filter { it.archived == true }
        if (away.isNotEmpty()) {
            FoldHeader("Archived", away.size, archived) { archived = !archived }
            if (archived) CardRows(away, pageColumns(), { it.id }) { a -> ListRow(
                a.name, meta = KIND_LABEL[a.kind], amount = a.style(state).format(Accounts.balance(a, moved)),
                leading = { Icon(accountIcon(a.kind), null, Modifier.size(22.dp), tint = Lc.muted) }, onClick = { setOpenId(a.id) },
            ) }
        }
    }
    adding?.let { AccountForm(null, kind = it) { adding = null } }
    if (transfer) TransferForm(null, { transfer = false })
}

private const val PAGE = 40

@Composable
private fun AccountDetail(a: Account, balance: Double, onBack: () -> Unit) {
    val state = appState()
    val cur = a.style(state)
    val rows = remember(state, a.id) { Accounts.entries(state, a.id) }
    var shown by remember(a.id) { mutableIntStateOf(PAGE) }
    var edit by remember { mutableStateOf(false) }
    var set by remember { mutableStateOf(false) }
    var move by remember { mutableStateOf(false) }
    var expense by remember { mutableStateOf<ManualExpense?>(null) }
    var got by remember { mutableStateOf<ReceivedMoney?>(null) }
    var transfer by remember { mutableStateOf<Transfer?>(null) }
    MoreColumn {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "All accounts", onBack)
            Text(a.name, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!tight()) GhostButton("Edit account", { edit = true })
        }
        if (tight()) GhostButton("Edit account", { edit = true })
        MoreCard {
            Text(if (a.liability) "You owe" else "Balance", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            Text(fmtMoney(balance, cur), style = MaterialTheme.typography.headlineMedium, color = if (balance < 0) Lc.bad else Lc.ink)
            inMain(a, balance, state).removePrefix(" \u00B7 ").let { if (it.isNotEmpty()) Text(it.replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
            Text("Counted from ${fmtMoney(a.balance, cur)} on ${Dates.nice(a.asOf, true)}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            SecondaryButton("Set balance", { set = true }, if (IS_COMPUTER) Modifier else Modifier.weight(1f))
            if (Accounts.live(state).size > 1) SecondaryButton("Transfer", { move = true }, if (IS_COMPUTER) Modifier else Modifier.weight(1f))
        }
        SubTitle("Activity")
        if (rows.isEmpty()) Hint("Nothing yet. Choose ${a.name} when you add an expense or income, and it shows here.")
        val (since, before) = rows.take(shown).partition { !Accounts.beforeBalance(a, it.date) }
        val columns = pageColumns()
        @Composable fun list(l: List<Accounts.Entry>) = CardRows(l, columns, { it.kind + it.id }) { e ->
            ListRow(
                e.title, meta = "${Dates.nice(e.date, true)} \u00B7 ${MOVE_LABEL[e.kind]}", amount = signed(e.delta, cur), amountColor = if (e.delta > 0) Lc.ok else Lc.ink,
                onClick = when (e.kind) {
                    "expense" -> ({ expense = state.manualExpenses.find { it.id == e.id } })
                    "received" -> ({ got = state.received.find { it.id == e.id } })
                    "transfer" -> ({ transfer = state.transfers.find { it.id == e.id } })
                    else -> null
                },
            )
        }
        list(since)
        if (before.isNotEmpty()) { Hint("Before ${Dates.nice(a.asOf, true)}, already in the balance you set"); list(before) }
        if (rows.size > shown) SecondaryButton("Show more", { shown += PAGE }, Modifier.wideButton())
    }
    if (edit) AccountForm(a) { edit = false }
    if (set) UpdateModal(a) { set = false }
    if (move) TransferForm(null, { move = false }, from = a.id)
    expense?.let { ExpenseForm(it, { expense = null }) }
    got?.let { ReceivedForm(it, { got = null }) }
    transfer?.let { TransferForm(it, { transfer = null }) }
}

private val MOVE_LABEL = mapOf("expense" to "Expense", "income" to "Income", "received" to "Received", "subscription" to "Subscription", "task" to "Bill", "transfer" to "Transfer")

/** "Transfer" / "Edit transfer": money between two of your own accounts (ATM cash, a card bill). [from] starts chosen. */
@Composable
internal fun TransferForm(item: Transfer?, onClose: () -> Unit, from: String? = null) {
    val app = LocalApp.current
    val state = appState()
    val live = Accounts.live(state)
    if (item == null && live.size < 2) {
        // one account or none: say what is missing and offer it
        var adding by remember { mutableStateOf(false) }
        if (adding) AccountForm(null, onClose = onClose)
        else AddSheet("Transfer", onClose, onSave = { adding = true }, saveLabel = "Add account") {
            Note("A transfer needs two accounts, for example your bank and your wallet cash.")
        }
        return
    }
    var t by remember {
        mutableStateOf(item ?: run {
            val a = (from?.let { f -> live.find { it.id == f } } ?: live.firstOrNull { it.kind == "bank" } ?: live.first()).id
            Transfer(Ids.uid(), Dates.today(), 0.0, a, (live.firstOrNull { it.kind == "cash" && it.id != a } ?: live.first { it.id != a }).id, createdAt = Dates.today())
        })
    }
    val names = (live + state.accounts.filter { it.id == item?.from || it.id == item?.to }).distinctBy { it.id }.map { it.id to it.name }
    // two currencies: what leaves one account and what reaches the other are two amounts
    val a = state.accounts.find { it.id == t.from }; val b = state.accounts.find { it.id == t.to }
    val two = a != null && b != null && a.code(state) != b.code(state)
    val book = app.session.rates
    val last by book.last.collectAsState()
    var typed by remember { mutableStateOf(item?.arrived?.takeIf { it.of == item.amount }?.amount) }
    if (two) LaunchedEffect(t.date) { book.on(t.date) }
    val guess = if (!two || t.amount <= 0) null else (book.have(t.date) ?: last)?.rate(a!!.code(state), b!!.code(state))?.let { Foreigns.turn(t.amount, it, b.code(state)) }
    val arrived = typed ?: guess
    AddSheet(
        if (item != null) "Edit transfer" else "Transfer", onClose, saveEnabled = t.amount > 0 && t.from != t.to && (!two || (arrived ?: 0.0) > 0),
        missing = if (t.amount <= 0) "Add an amount" else if (two) "Add what arrived" else "Pick two different accounts",
        onSave = {
            val out = t.copy(note = t.note?.trim()?.ifEmpty { null }, arrived = if (two) Arrived(arrived!!, t.amount) else null)
            app.update { st -> st.copy(transfers = st.transfers.replaceOrAddFirst({ it.id == out.id }, out)) }
            app.toast(if (item != null) "Transfer saved" else "Transfer added"); onClose()
        },
        deleteLabel = if (item != null) "Delete" else null,
        onDelete = {
            app.delete("Transfer deleted") { st -> st.copy(transfers = st.transfers.filter { it.id != t.id }) }
            onClose()
        },
    ) {
        AmountField(if (t.amount == 0.0) null else t.amount, { t = t.copy(amount = it ?: 0.0); typed = null }, label = if (two) "Amount sent" else "Amount", currency = a?.style(state) ?: state.settings.money)
        // choosing the other side's account swaps the two
        Grid2(
            { SelectField(names, t.from, { v -> typed = null; t = if (v == t.to) t.copy(from = v, to = t.from) else t.copy(from = v) }, label = "From") },
            { SelectField(names, t.to, { v -> typed = null; t = if (v == t.from) t.copy(to = v, from = t.to) else t.copy(to = v) }, label = "To") },
        )
        if (two) AmountField(arrived, { typed = it ?: 0.0 }, label = "Amount received", hint = if (typed == null && guess != null) "Worked out with the rate. Change it to what really arrived." else null, currency = b!!.style(state))
        Grid2(
            { DateField(t.date, { v -> if (v != null) t = t.copy(date = v) }, label = "Date", max = Dates.today()) },
            { LTextField(t.note ?: "", { t = t.copy(note = it) }, label = "Note", placeholder = "e.g. ATM, card bill") },
        )
        val set = live.filter { (it.id == t.from || it.id == t.to) && Accounts.beforeBalance(it, t.date) }
        if (set.isNotEmpty()) Note("Dated before the balance you set for ${set.joinToString(" and ") { it.name }}, so that balance stays as it is.")
    }
}
