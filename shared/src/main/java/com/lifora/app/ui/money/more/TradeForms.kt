package com.lifora.app.ui.money.more

import com.lifora.app.domain.APP
import com.lifora.app.domain.MoneyStyle
import com.lifora.app.domain.money
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Ledger
import com.lifora.app.model.Trade
import com.lifora.app.model.TradeMarket
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

internal val MARKET_LABEL = mapOf("stocks" to "Stocks", "fno" to "F&O", "crypto" to "Crypto", "forex" to "Forex", "commodity" to "Commodity", "mf" to "Mutual fund", "other" to "Other")

/** 1500 -> "1,500", 0.5 -> "0.5" (Indian grouping, up to 8 decimals like the web's Intl format). */
internal fun qtyText(n: Double): String {
    val bd = BigDecimal(n.toString()).setScale(8, RoundingMode.HALF_EVEN).stripTrailingZeros()
    val plain = bd.abs().toPlainString()
    val whole = plain.substringBefore('.')
    val frac = if ('.' in plain) "." + plain.substringAfter('.') else ""
    val grouped = if (whole.length > 3) whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3) else whole
    return (if (bd.signum() < 0) "-" else "") + grouped + frac
}

private fun today() = Dates.today()

@Composable
internal fun TradeForm(trade: Trade?, onClose: () -> Unit) {
    val app = LocalApp.current
    val cur = appState().settings.money
    val scope = rememberCoroutineScope()
    var t by remember { mutableStateOf(trade ?: Trade(Ids.uid(), "", "stocks", "long", 0.0, 0.0, today(), createdAt = today())) }
    var closed by remember { mutableStateOf(trade != null && !Ledger.isOpen(trade)) }
    val ok = t.symbol.isNotBlank() && t.qty > 0 && t.entryPrice > 0 && (!closed || ((t.exitPrice ?: 0.0) > 0 && !t.exitDate.isNullOrEmpty() && t.exitDate!! >= t.entryDate))
    val preview = if (closed && ok) Ledger.tradePnl(t) else null
    val long = t.side == "long"
    AddSheet(if (trade != null) "Edit trade" else "New trade", onClose, onSave = {
        if (!ok) return@AddSheet
        val base = t.copy(symbol = t.symbol.trim().uppercase(), strategy = t.strategy?.trim()?.ifEmpty { null }, notes = t.notes?.trim()?.ifEmpty { null })
        val out = if (closed) base.copy(lastPrice = null) else base.copy(exitPrice = null, exitDate = null)
        app.update { st -> if (st.trades.any { it.id == out.id }) st.copy(trades = st.trades.map { if (it.id == out.id) out else it }) else st.copy(trades = listOf(out) + st.trades) }
        app.toast(if (trade != null) "Trade saved" else "${out.symbol} added"); onClose()
    }, saveEnabled = ok,
        missing = if (t.symbol.isBlank()) "Add a symbol or name" else if (t.qty <= 0) "Add a quantity" else if (t.entryPrice <= 0) (if (long) "Add a buy price" else "Add a sell price")
        else if ((t.exitPrice ?: 0.0) <= 0) (if (long) "Add a sell price" else "Add a buy back price") else if (t.exitDate.isNullOrEmpty()) "Pick the closing date" else "Pick a later closing date",
        deleteLabel = if (trade != null) "Delete" else null, onDelete = if (trade != null) ({
        scope.launch {
            if (!app.ask("Delete this ${trade.symbol} trade?", ok = "Delete", danger = true)) return@launch
            app.delete("Trade deleted") { st -> st.copy(trades = st.trades.filter { it.id != trade.id }) }
            onClose()
        }
    }) else null) {
        LTextField(t.symbol, { t = t.copy(symbol = it) }, label = "Symbol or name", placeholder = "e.g. RELIANCE",
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
        Field("Direction") { Segmented(listOf("long" to "Buy (long)", "short" to "Sell (short)"), t.side, { t = t.copy(side = it) }) }
        SelectField(TradeMarket.ALL.map { it to MARKET_LABEL.getValue(it) }, t.market, { t = t.copy(market = it) }, label = "Market")
        AmountField(if (t.qty == 0.0) null else t.qty, { t = t.copy(qty = it ?: 0.0) }, label = "Quantity", currency = MoneyStyle.NONE, placeholder = "e.g. 10")
        AmountField(if (t.entryPrice == 0.0) null else t.entryPrice, { t = t.copy(entryPrice = it ?: 0.0) }, label = if (long) "Buy price" else "Sell price", currency = cur)
        DateField(t.entryDate, { v -> if (v != null) t = t.copy(entryDate = v) }, label = "Date", max = today())
        AmountField(t.fees, { t = t.copy(fees = it) }, label = "Charges (optional)", hint = "Brokerage, taxes, fees", currency = cur)
        ToggleRow("Already closed", closed, { c ->
            closed = c
            if (c && t.exitDate.isNullOrEmpty()) t = t.copy(exitDate = today())
        })
        if (closed) {
            AmountField(t.exitPrice, { t = t.copy(exitPrice = it) }, label = if (long) "Sell price" else "Buy back price", currency = cur)
            DateField(t.exitDate, { v -> if (v != null) t = t.copy(exitDate = v) }, label = "Closed on", min = t.entryDate, max = today())
        } else AmountField(t.lastPrice, { t = t.copy(lastPrice = it) }, label = "Price now (optional)", hint = "To see your profit so far. Update it any time.", currency = cur)
        if (preview != null) ResultLine("Profit after charges: ${signed(preview, cur)}", preview)
        LTextField(t.strategy ?: "", { t = t.copy(strategy = it) }, label = "Setup (optional)", placeholder = "e.g. Breakout, swing")
        LTextField(t.notes ?: "", { t = t.copy(notes = it) }, label = "Notes (optional)", placeholder = "Why you took it, what you learnt")
    }
}

@Composable
internal fun CloseForm(trade: Trade, onClose: () -> Unit) {
    val app = LocalApp.current
    val cur = appState().settings.money
    var qty by remember { mutableStateOf<Double?>(trade.qty) }
    var price by remember { mutableStateOf(trade.lastPrice) }
    var date by remember { mutableStateOf(if (today() < trade.entryDate) trade.entryDate else today()) }
    var fees by remember { mutableStateOf<Double?>(null) }
    val q = qty
    val p = price
    val ok = q != null && q > 0 && q <= trade.qty && p != null && p > 0
    val res = if (ok) Ledger.closeTrade(trade, q!!, p!!, date, fees ?: 0.0, "preview") else null
    val pnl = res?.let { Ledger.tradePnl(it.closed) }
    val long = trade.side == "long"
    AddSheet("Close ${trade.symbol}", onClose, onSave = {
        if (!ok) return@AddSheet
        val r = Ledger.closeTrade(trade, q!!, p!!, date, fees ?: 0.0, Ids.uid())
        app.update { st ->
            val i = st.trades.indexOfFirst { it.id == trade.id }
            if (i < 0) st else {
                val list = st.trades.toMutableList()
                if (r.open != null) { list[i] = r.open; list.add(i, r.closed) } else list[i] = r.closed
                st.copy(trades = list)
            }
        }
        app.toast("${trade.symbol} closed: ${signed(Ledger.tradePnl(r.closed) ?: 0.0, cur)}"); onClose()
    }, saveEnabled = ok, saveLabel = "Close trade",
        missing = if (q == null || q <= 0) "Add a quantity" else if (q > trade.qty) "Lower the quantity" else if (long) "Add a sell price" else "Add a buy back price") {
        AmountField(qty, { qty = it }, label = "Quantity (of ${qtyText(trade.qty)})", currency = MoneyStyle.NONE)
        AmountField(price, { price = it }, label = if (long) "Sell price" else "Buy back price", currency = cur)
        DateField(date, { v -> if (v != null) date = v }, label = "Date", min = trade.entryDate, max = today())
        AmountField(fees, { fees = it }, label = "Exit charges (optional)", currency = cur)
        if (q != null && q > trade.qty) Hint("You hold ${qtyText(trade.qty)}.", bad = true)
        if (res?.open != null) Hint("Closes part of the trade: ${qtyText(res.open.qty)} stays open.")
        if (pnl != null) ResultLine("Profit after charges: ${signed(pnl, cur)} (${pctText(Ledger.tradeReturn(res!!.closed))})", pnl)
    }
}

@Composable
internal fun PriceForm(trade: Trade, onClose: () -> Unit) {
    val app = LocalApp.current
    val cur = appState().settings.money
    var price by remember { mutableStateOf(trade.lastPrice) }
    val pnl = price?.takeIf { it != 0.0 }?.let { Ledger.tradePnl(trade.copy(lastPrice = it)) }
    AddSheet("${trade.symbol} price now", onClose, onSave = {
        val p = price ?: return@AddSheet
        if (p == 0.0) return@AddSheet
        app.update { st -> st.copy(trades = st.trades.map { if (it.id == trade.id) it.copy(lastPrice = p) else it }) }
        app.toast("Price updated"); onClose()
    }, saveEnabled = price != null && price != 0.0, missing = "Add the price now") {
        AmountField(price, { price = it }, label = "Price now", hint = "$APP does not fetch live prices", currency = cur)
        if (pnl != null) ResultLine("So far: ${signed(pnl, cur)} (${pctText(Ledger.tradeReturn(trade.copy(lastPrice = price)))})", pnl)
    }
}
