package com.lifora.app.ui.settings

import com.lifora.app.domain.APP
import com.lifora.app.platform.platformContext
import com.lifora.app.platform.PlatformContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lifora.app.data.guessCurrency
import com.lifora.app.domain.Currencies
import com.lifora.app.domain.Currency
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Edition
import com.lifora.app.domain.Foreigns
import com.lifora.app.core.StateMerge
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassDialog
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.domain.MoneyStyle
import com.lifora.app.domain.NumberStyle
import com.lifora.app.domain.money
import com.lifora.app.model.Settings
import com.lifora.app.ui.components.GlassSheet
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Settings > Money and currency: which one, and how its amounts are written. Used for every amount in the app, the widgets, reminders and exports. */
@Composable
internal fun CurrencySettings() {
    val app = LocalApp.current
    val s = appState().settings
    val m = s.money
    val c = m.currency
    fun set(f: (Settings) -> Settings) = app.update { it.copy(settings = f(it.settings)) }
    var choosing by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<String?>(null) }
    picked?.let { ChangeCurrency(it) { picked = null } }
    if (choosing) CurrencySheet(c.code, { choosing = false }) { picked = it; choosing = false }

    SCard {
        SBlock {
            Text(m.format(SAMPLE), style = MaterialTheme.typography.headlineMedium, color = Lc.ink)
            Text("\u2212${m.format(2500.0)}  \u00b7  ${m.short(1_250_000.0)} on widgets", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        }
        ActionRow(c.name, { choosing = true }, desc = c.code.takeIf { it != c.name })
    }
    SNote("All totals are in this currency. To add an amount in another one, press the sign in front of the amount.")
    SNote("Rates come from central banks through frankfurter.dev. Your amounts are never sent.")

    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = Space.lg))
    SFold("How amounts look", if (m == MoneyStyle(c)) "The usual way for this currency" else "Your own way") {
        if (c.symbol != c.code) SRow("Show", controlWidth = CONTROL_W) {
            SettingChoice(listOf("symbol" to c.symbol, "code" to c.code), if (s.moneySign == "code") "code" else "symbol", { v -> set { it.copy(moneySign = v.takeIf { v == "code" }) } })
        }
        SRow("Place", desc = "Beside the number", controlWidth = CONTROL_W) {
            SettingChoice(listOf(false to "Before", true to "After"), m.after, { v -> set { it.copy(moneyPlace = if (v == c.after) null else if (v) "after" else "before") } })
        }
        SRow("Numbers", controlWidth = CONTROL_W) {
            SelectField(
                NumberStyle.entries.map { n -> n.id to m.copy(numbers = n, sign = "", decimals = MoneyStyle.WHEN_NEEDED).format(if (c.digits == 0) Math.floor(SAMPLE) else SAMPLE) }, m.numbers.id,
                { v -> set { it.copy(moneyNumbers = v.takeIf { v != c.numbers.id }) } }, sheetTitle = "Numbers",
            )
        }
        if (c.digits > 0) SRow("Decimals", controlWidth = CONTROL_W) {
            SelectField(
                listOf(MoneyStyle.WHEN_NEEDED to "Automatic", MoneyStyle.ALWAYS to "Always", MoneyStyle.NEVER to "Never"), m.decimals,
                { v -> set { it.copy(moneyDecimals = v.takeIf { v != MoneyStyle.WHEN_NEEDED }) } }, sheetTitle = "Decimals",
            )
        }
        if (m != MoneyStyle(c)) SBlock { BtnRow { SecondaryButton("Use the usual style", { set(::usual) }) } }
    }
    if (Edition.money) return // it has no things
    SHead("Net worth")
    SCard { SwitchRow("Estimate values of your things", s.netWorthDepreciation != false, { on -> set { it.copy(netWorthDepreciation = on) } }, desc = "Things you own count for less as they get older") }
}

private const val SAMPLE = 123456.5

private fun usual(s: Settings) = s.copy(moneySign = null, moneyPlace = null, moneyNumbers = null, moneyDecimals = null)

/** Another main currency was picked: when there are amounts already, this asks whether they are to be converted. */
@Composable
private fun ChangeCurrency(code: String, onClose: () -> Unit) {
    val app = LocalApp.current
    val was = app.state.settings.currency
    val plain = remember(code) { code == was || !Foreigns.hasAmounts(app.state) }
    var rate by remember(code) { mutableStateOf<Double?>(null) }
    var asked by remember(code) { mutableStateOf(false) }
    LaunchedEffect(code) {
        if (plain) { setCurrency(app, code); onClose(); return@LaunchedEffect }
        rate = app.session.rates.let { it.on(Dates.today(), again = true) ?: it.last.value }?.rate(was, code)
        asked = true
    }
    if (plain || !asked) return
    val r = rate
    val to = Currencies.of(code).name
    val body = if (r == null) "There is no exchange rate at the moment, so amounts cannot be converted. The numbers you entered would stay the same, with another sign."
        else "$APP can convert everything you entered at the latest rate, " + (if (r >= 1) "1 $was = ${MoneyStyle.of(code).format(Foreigns.turn(1.0, r, code))}" else "1 $code = ${MoneyStyle.of(was).format(Foreigns.turn(1.0, 1 / r, was))}") +
            ". What you really paid stays beside each entry, and accounts stay in their own currency."
    GlassDialog(onClose) { ChangeBody("Change to $to?", body, convert = if (r == null) null else ({
        val before = app.state
        app.update { Foreigns.settle(Foreigns.convert(it, code, r), Dates.today(), app.session.rates.last.value, app.session.rates::have) }
        val after = app.state
        app.toast("Converted to $to") { app.update { StateMerge.back(before, after, it) } }
        onClose()
    }), keep = { setCurrency(app, code); onClose() }, onClose) }
}

@Composable
internal fun ChangeBody(title: String, body: String, convert: (() -> Unit)?, keep: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.padding(Space.xl), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            val wide = Modifier.fillMaxWidth()
            if (convert != null) PrimaryButton("Convert amounts", convert, wide)
            GhostButton("Keep the numbers", keep, wide)
            GhostButton("Cancel", onClose, wide)
        }
    }
}

/** Changes the currency and keeps the numbers; how amounts look starts again from the usual way for the new one. */
private fun setCurrency(app: AppController, code: String) {
    val was = app.state.settings
    if (code == was.currency) return
    app.update { it.copy(settings = inCurrency(it.settings, code)) }
    app.toast("Amounts are now in ${Currencies.of(code).name}") {
        app.update { it.copy(settings = it.settings.copy(currency = was.currency, moneySign = was.moneySign, moneyPlace = was.moneyPlace, moneyNumbers = was.moneyNumbers, moneyDecimals = was.moneyDecimals)) }
    }
}

/** The currency as one box that opens the list (the quick guide). It was picked for the person's country (Session.fresh). */
@Composable
internal fun CurrencyField() {
    var picked by remember { mutableStateOf<String?>(null) }
    picked?.let { ChangeCurrency(it) { picked = null } }
    CurrencyBox(appState().settings.money.currency) { picked = it }
}

/** The settings with another currency; how amounts look starts again from the usual way for it. */
internal fun inCurrency(s: Settings, code: String) = if (code == s.currency) s else usual(s).copy(currency = code)

/** [CurrencyField] without the app around it, for the first start (ui/login/SetupPages.kt). */
@Composable
internal fun CurrencyBox(c: Currency, onPick: (String) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    if (choosing) CurrencySheet(c.code, { choosing = false }) { choosing = false; onPick(it) }
    val ctx = platformContext
    val here = remember { guessCurrency(ctx) }
    val name = if (c.symbol == c.name) c.name else "${c.name} (${c.symbol})"
    SCard { ActionRow("Currency", { choosing = true }, desc = if (c == here) "$name \u00b7 picked for your country, press to change" else "$name \u00b7 press to change") }
}

/** The chosen one, the one of the person's country, then the ones used most. */
internal fun suggested(ctx: PlatformContext, chosen: String): List<Currency> {
    return (listOf(Currencies.of(chosen)) + listOfNotNull(guessCurrency(ctx)) + listOf("INR", "USD", "EUR", "GBP", "AED").map(Currencies::of)).distinctBy { it.code }
}

/** Every currency, with a search by name, code, sign or country. [known] are offered first: the ones the person has used. */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
internal fun CurrencySheet(chosen: String, onClose: () -> Unit, known: List<String> = emptyList(), onPick: (String) -> Unit) = GlassSheet(onClose) { CurrencyList(chosen, onPick, known = known) }

@Composable
internal fun CurrencyList(chosen: String, onPick: (String) -> Unit, query: String = "", known: List<String> = emptyList()) {
    val ctx = platformContext
    var q by remember { mutableStateOf(query) }
    val first = remember(chosen, known) { (listOf(chosen) + known.take(5)).map(Currencies::of).plus(suggested(ctx, chosen)).distinctBy { it.code } }
    val found = remember(q) { Currencies.search(q) }
    val list = rememberLazyListState()
    LaunchedEffect(q) { list.scrollToItem(0) }
    Column(Modifier.fillMaxWidth().imePadding()) {
        Text("Currency", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = Space.lg, vertical = Space.sm).semantics { heading() })
        LTextField(q, { q = it }, Modifier.padding(horizontal = Space.lg).padding(bottom = Space.sm), placeholder = "Name, code or country", description = "Search currencies", pill = true)
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().navigationBarsPadding(), state = list) {
            if (q.isBlank()) {
                item { ListHead("Suggested") }
                items(first, key = { "first " + it.code }) { CurrencyRow(it, it.code == chosen, onPick) }
                item { ListHead("All currencies") }
            }
            items(found, key = { it.code }) { CurrencyRow(it, it.code == chosen, onPick) }
            if (found.isEmpty()) item { Text("No currency found", Modifier.padding(Space.lg), style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
        }
    }
}

@Composable
private fun ListHead(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.padding(start = Space.lg, end = Space.lg, top = Space.md, bottom = Space.xs).semantics { heading() })

@Composable
private fun CurrencyRow(c: Currency, on: Boolean, onPick: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Space.row).clickable(role = Role.RadioButton) { onPick(c.code) }.semantics { selected = on }.padding(horizontal = Space.lg, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.bodyLarge, color = Lc.ink)
            if (c.name != c.code) Text(c.code, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        if (c.symbol != c.code) Text(c.symbol, Modifier.widthIn(min = 28.dp), style = MaterialTheme.typography.bodyLarge, color = Lc.muted, textAlign = TextAlign.End)
        if (on) Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = Lc.ink)
    }
}
