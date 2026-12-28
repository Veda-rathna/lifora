package com.lifora.app.ui.add

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lifora.app.data.RateBook
import com.lifora.app.domain.Accounts
import com.lifora.app.domain.Currencies
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Foreigns
import com.lifora.app.domain.MoneyStyle
import com.lifora.app.domain.code
import com.lifora.app.domain.money
import com.lifora.app.model.Foreign
import com.lifora.app.model.State
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.EndOrBelow
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.settings.CurrencySheet
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Space

/** An amount in a form: [amount] in the main currency, as it is saved, and [foreign] when another one was picked. */
internal class Paid(val amount: Double, foreign: Foreign? = null) {
    val foreign: Foreign? = foreign?.takeIf { it.holds(amount) }
    /** The number in the box. */
    val typed: Double get() = foreign?.amount ?: amount
}

/** [n] of [code], paid on [day]; null = the main currency. At the rate of that day, else at the last one known, else 0 until the person enters it. */
internal fun priced(book: RateBook, main: String, code: String?, n: Double, day: String): Paid {
    if (code == null || code == main) return Paid(n)
    val right = book.have(minOf(day.take(10), Dates.today()))
    val v = (right ?: book.last.value)?.rate(code, main)?.let { Foreigns.turn(n, it, main) } ?: 0.0
    return Paid(v, Foreign(code, n, v, main, about = if (right == null && v > 0) true else null))
}

/** The account that goes with a new currency: one kept in it, else the one there was when it is in the main currency, else the usual one. */
internal fun accountFor(st: State, id: String?, code: String?, into: Boolean = false): String? {
    if (st.accounts.isEmpty()) return id
    fun usual(c: String?) = if (into) Accounts.defaultInto(st, c) else Accounts.defaultFrom(st, c)
    val now = st.accounts.find { it.id == id }
    if (code != null && now?.code(st) != code) usual(code)?.let { return it }
    return if (now == null || now.code(st) == st.settings.currency || now.code(st) == code) id else usual(null)
}

/** What [p] becomes when it is paid with the account [id]: an account in another currency moves only by amounts in its own. Null = nothing changes. */
internal fun paidWith(book: RateBook, st: State, id: String?, p: Paid, day: String): Paid? {
    val code = st.accounts.find { it.id == id }?.code(st) ?: return null
    return if (code == st.settings.currency || code == p.foreign?.code) null else priced(book, st.settings.currency, code, p.typed, day)
}

/**
 * An amount that can be in any currency. It looks like every other amount until the sign in it is pressed; then the line under it says what that is in the main currency, and that
 * can be corrected, because banks add their own charge. [day]: when it was paid. [coming]: it is still to be paid, once or again and again, so it follows the rate.
 * [onCode] is told when another currency was picked (null = the main one), after [onChange].
 */
@Composable
internal fun MoneyField(
    paid: Paid, onChange: (Paid) -> Unit, day: String, modifier: Modifier = Modifier, label: String? = null, placeholder: String = "0", coming: Boolean = false,
    onDone: (() -> Unit)? = null, onCode: (String?) -> Unit = {},
) {
    val app = LocalApp.current
    val state = appState()
    val main = state.settings.money
    val book = app.session.rates
    val last by book.last.collectAsState()
    val f = paid.foreign
    var choosing by remember { mutableStateOf(false) }
    var correcting by remember { mutableStateOf(false) }
    val on = if (coming) Dates.today() else day
    var pricedFor by remember { mutableStateOf(on) }
    val now by rememberUpdatedState(paid)
    val tell by rememberUpdatedState(onChange)
    // the rate of the day comes a moment later than the number that is typed
    if (f != null) LaunchedEffect(f.code, on, last) {
        book.on(on)
        val g = now.foreign ?: return@LaunchedEffect
        if (g.own != true && (g.about == true || g.value == 0.0 || on != pricedFor)) priced(book, main.code, g.code, g.amount, on).let { if (it.amount != now.amount || it.foreign != g) tell(it) }
        pricedFor = on
    }
    if (choosing) {
        LaunchedEffect(Unit) { book.on(Dates.today()) }
        CurrencySheet(f?.code ?: main.code, { choosing = false }, listOf(main.code) + Foreigns.known(state)) { c ->
            choosing = false; correcting = false
            if (c != (f?.code ?: main.code)) { onChange(priced(book, main.code, c, paid.typed, on)); onCode(c.takeIf { it != main.code }) }
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        AmountField(
            paid.typed.takeIf { it != 0.0 }, { n -> onChange(priced(book, main.code, f?.code, n ?: 0.0, on)) }, label = label, placeholder = placeholder,
            currency = if (f == null) main else MoneyStyle.of(f.code), onDone = onDone, onSign = { choosing = true },
        )
        if (f != null && f.amount > 0) {
            val unknown = f.value == 0.0 || f.own == true && last?.rate(f.code, main.code) == null
            if (correcting || unknown) AmountField(
                paid.amount.takeIf { it != 0.0 }, { n -> (n ?: 0.0).let { onChange(Paid(it, f.copy(value = it, about = null, own = true))) } }, label = "Amount in ${Currencies.of(main.code).name}", currency = main,
                hint = if (unknown) "There is no rate for ${Currencies.of(f.code).name} here yet" else "What your bank took, with its charge",
            ) else {
                val worth = main.format(f.value)
                val words = when {
                    coming -> "About $worth now. Each payment counts with the rate of its day."
                    f.own == true -> "$worth, as you entered it"
                    f.about == true -> "About $worth, from the last rate. The rate of the day follows with the internet."
                    on >= Dates.today() -> "About $worth at today's rate"
                    else -> "About $worth at the rate of ${Dates.nice(on)}"
                }
                if (coming) Note(words) else EndOrBelow(Modifier.fillMaxWidth(), { Note(words) }) { GhostButton("Correct", { correcting = true }) }
            }
        }
    }
}
