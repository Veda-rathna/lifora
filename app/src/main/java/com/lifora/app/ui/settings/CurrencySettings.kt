package com.lifora.app.ui.settings

import android.content.Context
import android.telephony.TelephonyManager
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Currencies
import com.lifora.app.domain.Currency
import com.lifora.app.domain.MoneyStyle
import com.lifora.app.domain.NumberStyle
import com.lifora.app.domain.money
import com.lifora.app.model.Settings
import com.lifora.app.ui.components.GlassSheet
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Settings > Currency: which one, and how its amounts are written. Used for every amount in the app, the widgets, reminders and exports. */
@Composable
internal fun CurrencySettings() {
    val app = LocalApp.current
    val s = appState().settings
    val m = s.money
    val c = m.currency
    fun set(f: (Settings) -> Settings) = app.update { it.copy(settings = f(it.settings)) }
    var choosing by remember { mutableStateOf(false) }
    if (choosing) CurrencySheet(c.code, { choosing = false }) { setCurrency(app, it); choosing = false }

    SCard {
        SBlock {
            Text(m.format(SAMPLE), style = MaterialTheme.typography.headlineMedium, color = Lc.ink)
            Text("${m.format(-2500.0)}  \u00b7  ${m.short(1_250_000.0)} on widgets", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        }
        ActionRow(c.name, { choosing = true }, desc = if (c.name == c.code) "Tap to change" else "${c.code} \u00b7 tap to change")
    }
    SNote("Changing the currency does not convert amounts. The numbers you entered stay the same.")

    SHead("How amounts look")
    SCard {
        if (c.symbol != c.code) SRow("Show", controlWidth = CONTROL_W) {
            Segmented(listOf("symbol" to c.symbol, "code" to c.code), if (s.moneySign == "code") "code" else "symbol", { v -> set { it.copy(moneySign = v.takeIf { v == "code" }) } })
        }
        SRow("Place", desc = "Beside the number", controlWidth = CONTROL_W) {
            Segmented(listOf(false to "Before", true to "After"), m.after, { v -> set { it.copy(moneyPlace = if (v == c.after) null else if (v) "after" else "before") } })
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
}

private const val SAMPLE = 123456.5

private fun usual(s: Settings) = s.copy(moneySign = null, moneyPlace = null, moneyNumbers = null, moneyDecimals = null)

/** Changes the currency; how amounts look starts again from the usual way for the new one. */
private fun setCurrency(app: AppController, code: String) {
    val was = app.state.settings
    if (code == was.currency) return
    app.update { it.copy(settings = usual(it.settings).copy(currency = code)) }
    app.toast("Amounts are now in ${Currencies.of(code).name}") {
        app.update { it.copy(settings = it.settings.copy(currency = was.currency, moneySign = was.moneySign, moneyPlace = was.moneyPlace, moneyNumbers = was.moneyNumbers, moneyDecimals = was.moneyDecimals)) }
    }
}

/** The currency as one box that opens the list (the quick guide). */
@Composable
internal fun CurrencyField() {
    val app = LocalApp.current
    val c = appState().settings.money.currency
    var choosing by remember { mutableStateOf(false) }
    if (choosing) CurrencySheet(c.code, { choosing = false }) { setCurrency(app, it); choosing = false }
    SCard { ActionRow("Currency", { choosing = true }, desc = "${c.name} (${c.symbol})") }
}

/** The chosen one, the phone's own country, then the ones used most. */
internal fun suggested(ctx: Context, chosen: String): List<Currency> {
    val sim = runCatching { (ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager)?.simCountryIso }.getOrNull()
    val here = Currencies.ofCountry(sim) ?: Currencies.ofCountry(ctx.resources.configuration.locales[0]?.country)
    return (listOf(Currencies.of(chosen)) + listOfNotNull(here) + listOf("INR", "USD", "EUR", "GBP", "AED").map(Currencies::of)).distinctBy { it.code }
}

/** Every currency, with a search by name, code, sign or country. */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun CurrencySheet(chosen: String, onClose: () -> Unit, onPick: (String) -> Unit) = GlassSheet(onClose) { CurrencyList(chosen, onPick) }

@Composable
internal fun CurrencyList(chosen: String, onPick: (String) -> Unit, query: String = "") {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf(query) }
    val first = remember(chosen) { suggested(ctx, chosen) }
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
