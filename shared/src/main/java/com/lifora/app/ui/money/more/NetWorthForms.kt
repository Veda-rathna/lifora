package com.lifora.app.ui.money.more

import com.lifora.app.domain.APP
import com.lifora.app.domain.money
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lifora.app.domain.Accounts
import com.lifora.app.domain.Currencies
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Foreigns
import com.lifora.app.domain.code
import com.lifora.app.domain.style
import com.lifora.app.ui.settings.CurrencySheet
import androidx.compose.runtime.LaunchedEffect
import com.lifora.app.domain.Ids
import com.lifora.app.domain.NetWorth
import com.lifora.app.model.Account
import com.lifora.app.model.AccountKind
import com.lifora.app.model.Asset
import com.lifora.app.model.NetWorthSnap
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LocalFormEnter
import com.lifora.app.ui.components.MissingLine
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.TSheet
import kotlinx.coroutines.launch

internal val KIND_LABEL = mapOf("bank" to "Bank account", "cash" to "Cash or wallet", "fd" to "Fixed deposit", "ppf" to "PPF / EPF", "gold" to "Gold", "loan" to "Loan", "card" to "Credit card", "other" to "Other")
internal val FULL_MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccountForm(account: Account?, kind: String = "bank", onClose: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val state = appState()
    var choosing by remember { mutableStateOf(false) }
    // what the balance is now, not the figure typed in long ago
    val shown = remember { account?.let { Accounts.balance(state, it) } ?: 0.0 }
    var a by remember { mutableStateOf(account?.copy(balance = shown) ?: Account(Ids.uid(), if (kind == "cash") "Wallet cash" else "", kind, 0.0, Dates.today(), false, createdAt = Dates.today())) }
    val ok = a.name.trim().isNotEmpty()
    val free = remember { account == null || Accounts.entries(state, account.id, "9999-12-31").isEmpty() }
    val book = app.session.rates
    if (choosing) {
        LaunchedEffect(Unit) { book.on(Dates.today()) }
        CurrencySheet(a.code(state), { choosing = false }, listOf(state.settings.currency) + Foreigns.known(state)) { c -> a = a.copy(currency = c.takeIf { it != state.settings.currency }); choosing = false }
    }
    TSheet(if (account != null) "Edit account" else "New account", onClose, footer = {
        if (!ok) MissingLine("Add a name")
        if (account != null) {
            GhostButton("Delete", {
                scope.launch {
                    if (!app.ask("Delete this account?", "What you spent and earned is kept, and so are past months in the chart.", ok = "Delete", danger = true)) return@launch
                    app.delete("Account deleted") { st -> st.copy(accounts = st.accounts.filter { it.id != a.id }, savingsGoals = st.savingsGoals.map { if (it.accountId == a.id) it.copy(accountId = null) else it }) }
                    onClose()
                }
            }, danger = true)
            val away = account.archived == true
            GhostButton(if (away) "Bring back" else "Archive", {
                fun set(v: Boolean) = app.update { st -> st.copy(accounts = st.accounts.map { if (it.id == a.id) it.copy(archived = if (v) true else null) else it }) }
                set(!away)
                app.toast(if (away) "${account.name} is back" else "${account.name} archived. Find it at the end of Accounts.") { set(away) }
                onClose()
            })
        }
        Spacer(Modifier.weight(1f))
        GhostButton("Cancel", LocalFormEnter.current?.leave ?: onClose)
        PrimaryButton("Save", {
            val named = a.copy(name = a.name.trim())
            // a new figure, date or side starts the count again; a new name alone leaves the balance as it is
            val same = account != null && a.balance == shown && a.asOf == account.asOf && a.liability == account.liability && a.currency == account.currency
            // its currency is fixed once something is linked to it: those amounts are in it
            val out = if (same) named.copy(balance = account!!.balance) else Accounts.withBalance(app.state, named, a.balance, if (account != null && a.asOf == account.asOf) Dates.today() else a.asOf)
            app.update { st -> if (st.accounts.any { it.id == out.id }) st.copy(accounts = st.accounts.map { if (it.id == out.id) out else it }) else st.copy(accounts = st.accounts + out) }
            app.toast("Account saved"); onClose()
        }, enabled = ok)
    }) {
        LTextField(a.name, { a = a.copy(name = it) }, label = "Name", placeholder = "e.g. HDFC savings, wallet cash")
        SelectField(AccountKind.ALL.map { it to KIND_LABEL.getValue(it) }, a.kind, { k ->
            a = a.copy(kind = k, name = if (k == "cash" && a.name.isBlank()) "Wallet cash" else a.name, liability = if (account != null) a.liability else (k == "loan" || k == "card"))
        }, label = "Kind")
        AmountField(if (a.balance == 0.0) null else a.balance, { a = a.copy(balance = it ?: 0.0) }, label = if (a.liability) "Amount owed" else "Balance", currency = a.style(state), onSign = if (free) ({ choosing = true }) else null,
            hint = if (a.code(state) != state.settings.currency) "Kept in ${Currencies.of(a.code(state)).name}. Your totals count it at the latest rate." else null)
        DateField(a.asOf, { v -> if (v != null) a = a.copy(asOf = v) }, label = "As of", max = Dates.today())
        ToggleRow("This is money I owe", a.liability, { a = a.copy(liability = it) })
    }
}

@Composable
internal fun UpdateModal(account: Account, onClose: () -> Unit) {
    val app = LocalApp.current
    val cur = account.style(appState())
    var bal by remember { mutableStateOf<Double?>(Accounts.balance(app.state, account)) }
    var date by remember { mutableStateOf(Dates.today()) }
    AddSheet("Update ${account.name}", onClose, onSave = {
        app.update { st -> st.copy(accounts = st.accounts.map { if (it.id == account.id) Accounts.withBalance(st, it, bal ?: 0.0, date) else it }) }
        app.toast("Balance updated"); onClose()
    }, saveEnabled = bal != null, missing = if (account.liability) "Add the amount owed" else "Add the balance") {
        AmountField(bal, { bal = it }, label = if (account.liability) "Amount owed" else "Balance", currency = cur)
        DateField(date, { v -> if (v != null) date = v }, label = "As of", max = Dates.today())
    }
}

@Composable
internal fun AssetValueModal(asset: Asset, onClose: () -> Unit) {
    val app = LocalApp.current
    val cur = appState().settings.money
    var v by remember { mutableStateOf(asset.currentValue) }
    AddSheet("Value of ${asset.name}", onClose, onSave = {
        app.update { st -> st.copy(assets = st.assets.map { if (it.id == asset.id) it.copy(currentValue = v, valueAsOf = if (v == null) null else Dates.today()) else it }) }
        app.toast("Value saved"); onClose()
    }) {
        AmountField(v, { v = it }, label = "Current value", hint = "Leave empty to estimate from the price you paid", currency = cur)
    }
}

@Composable
internal fun OlderFigure(onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.money
    val scope = rememberCoroutineScope()
    val now = Dates.today()
    val last = NetWorth.prevMonth(now)
    var m by remember { mutableStateOf(last.substring(5, 7).toInt()) }
    var y by remember { mutableStateOf(last.substring(0, 4).toInt()) }
    var amt by remember { mutableStateOf<Double?>(null) }
    val year = now.substring(0, 4).toInt()
    val id = "$y-${m.toString().padStart(2, '0')}"
    val future = id >= now.take(7)
    AddSheet("Add an older figure", onClose, onSave = {
        val v = amt ?: return@AddSheet
        scope.launch {
            val have = state.netWorthSnaps.firstOrNull { it.id == id }
            if (have != null && have.manual != true && !app.ask("Replace ${FULL_MONTHS[m - 1]} $y?", "$APP saved a figure for that month on its own.", ok = "Replace")) return@launch
            val snap = NetWorthSnap(id, "$id-01", v, Math.max(0.0, v), Math.max(0.0, -v), emptyMap(), true)
            app.update { st -> if (st.netWorthSnaps.any { it.id == id }) st.copy(netWorthSnaps = st.netWorthSnaps.map { if (it.id == id) snap else it }) else st.copy(netWorthSnaps = st.netWorthSnaps + snap) }
            app.toast("Figure saved"); onClose()
        }
    }, saveEnabled = amt != null && !future, missing = if (amt == null) "Add the net worth" else "Pick an earlier month") {
        Note("What you owned minus what you owed at the end of that month, as best you remember.")
        SelectField(FULL_MONTHS.mapIndexed { i, n -> (i + 1).toString() to n }, m.toString(), { m = it.toInt() }, label = "Month")
        SelectField((0 until 10).map { (year - it).toString().let { s -> s to s } }, y.toString(), { y = it.toInt() }, label = "Year")
        AmountField(amt, { amt = it }, label = "Net worth", currency = cur)
        if (future) Note("Pick a month before this one.")
    }
}
