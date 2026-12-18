package com.lifora.app.ui.money.more

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ledger
import com.lifora.app.domain.MonthPnl
import com.lifora.app.model.Trade
import com.lifora.app.ui.Tips
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.Pill
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.tipIcon
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private const val TRADING_TEXT = "Keep a journal of your trades in stocks, F&O or crypto. Add the buy, then close it when you sell, to see your profit and win rate."
private val MONTHS_SHORT = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val MONTHS_LONG = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

private enum class TradeFilter { OPEN, CLOSED, ALL }

/** The Trading sub-tab: open and closed trades, booked and on-paper profit, win rate (inventory 5.15). Draws only the content. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TradingView() {
    val state = appState()
    val cur = state.settings.currency
    val trades = state.trades
    val s = remember(trades) { Ledger.tradeStats(trades) }
    var filterName by rememberSaveable { mutableStateOf<String?>(null) }
    val filter = filterName?.let { TradeFilter.valueOf(it) } ?: if (trades.any { Ledger.isOpen(it) }) TradeFilter.OPEN else TradeFilter.ALL
    var adding by rememberSaveable { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Trade?>(null) }
    var closing by remember { mutableStateOf<Trade?>(null) }
    var pricing by remember { mutableStateOf<Trade?>(null) }
    OnAddRequest(MoneyMoreAdd.tradeTick) { adding = true }
    val list = trades.filter { if (filter == TradeFilter.ALL) true else if (filter == TradeFilter.OPEN) Ledger.isOpen(it) else !Ledger.isOpen(it) }
        .sortedByDescending { if (Ledger.isOpen(it)) it.entryDate else it.exitDate ?: it.entryDate }
    MoreColumn {
        if (trades.isEmpty()) {
            val tip = Tips.TIPS.getValue("money-trading")
            EmptyState(tip.title, TRADING_TEXT, tip.example, tip.actionLabel, { adding = true }, tipIcon(tip.icon))
        } else {
            StatRow(if (MoreWide) 4 else 2) {
                MoreStat("Booked profit", signed(s.realized, cur), Modifier.weight(1f), sub = "${s.closedCount} closed trade${if (s.closedCount == 1) "" else "s"}", valueColor = if (s.realized < 0) Lc.bad else Lc.ink)
                MoreStat("On paper", signed(s.unrealized, cur), Modifier.weight(1f), valueColor = tone(s.unrealized).takeIf { s.unrealized != 0.0 } ?: Lc.ink,
                    sub = "${s.openCount} open \u00B7 ${fmtMoney(s.openInvested, cur)} invested" + (if (s.unpriced > 0) " \u00B7 ${s.unpriced} without a price" else ""))
                MoreStat("Win rate", if (s.closedCount > 0) "${Math.round(s.winRate * 100)}%" else "\u2014", Modifier.weight(1f), sub = "${s.wins} won, ${s.losses} lost")
                MoreStat("Charges paid", fmtMoney(s.fees, cur), Modifier.weight(1f))
            }
            Seg(listOf(TradeFilter.OPEN to "Open (${s.openCount})", TradeFilter.CLOSED to "Closed (${s.closedCount})", TradeFilter.ALL to "All"), filter, { filterName = it.name })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { SecondaryButton("New trade", { adding = true }, icon = Icons.Outlined.Add) }
            if (list.isEmpty()) Text(if (filter == TradeFilter.OPEN) "No open trades." else "No closed trades yet.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            else Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) { for (t in list) TradeRow(t, cur, showOpenTag = filter == TradeFilter.ALL, onEdit = { edit = t }, onPrice = { pricing = t }, onClose = { closing = t }) }
            if (s.closedCount > 0) {
                val insights: @Composable (Modifier) -> Unit = { m -> MoreCard(m) { HowYouTrade(s, cur) } }
                val bars: @Composable (Modifier) -> Unit = { m ->
                    MoreCard(m) {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                            SubTitle("Booked profit by month")
                            MonthBars(s.byMonth, cur)
                        }
                    }
                }
                if (MoreWide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) { bars(Modifier.weight(1f)); insights(Modifier.weight(1f)) }
                else { bars(Modifier.fillMaxWidth()); insights(Modifier.fillMaxWidth()) }
            }
            Hint("Prices are what you type in; Lifora does not fetch live prices. Profit is after the charges you enter.")
        }
    }
    if (adding) TradeForm(null) { adding = false }
    edit?.let { TradeForm(it) { edit = null } }
    closing?.let { CloseForm(it) { closing = null } }
    pricing?.let { PriceForm(it) { pricing = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TradeRow(t: Trade, cur: String, showOpenTag: Boolean, onEdit: () -> Unit, onPrice: () -> Unit, onClose: () -> Unit) {
    val open = Ledger.isOpen(t)
    val pnl = Ledger.tradePnl(t)
    MoreCard(onClick = onEdit) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(t.symbol, style = MaterialTheme.typography.titleSmall)
                    Text(if (t.side == "long") "Buy" else "Sell", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    if (open && showOpenTag) Pill("Open")
                }
                Text("${qtyText(t.qty)} at ${fmtMoney(t.entryPrice, cur)}" + (if (open) (if (t.lastPrice != null && t.lastPrice != 0.0) " \u00B7 now ${fmtMoney(t.lastPrice, cur)}" else "") else " \u00B7 out ${fmtMoney(t.exitPrice, cur)}"), style = MaterialTheme.typography.bodySmall)
                Text("${MARKET_LABEL[t.market] ?: t.market} \u00B7 ${Dates.nice(if (open) t.entryDate else t.exitDate)}" + (if (!t.strategy.isNullOrEmpty()) " \u00B7 ${t.strategy}" else ""), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (pnl == null) fmtMoney(Ledger.invested(t), cur) else signed(pnl, cur), style = MaterialTheme.typography.titleSmall, color = if (pnl == null) Lc.ink else tone(pnl))
                Text(if (pnl == null) "invested" else pctText(Ledger.tradeReturn(t)), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        }
        if (open) Row(Modifier.fillMaxWidth().padding(top = Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            SecondaryButton("Price", onPrice, Modifier.weight(1f))
            PrimaryButton("Close", onClose, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MiniLine(label: @Composable () -> Unit, value: String, color: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Box(Modifier.weight(1f)) { label() }
        Text(value, style = MaterialTheme.typography.titleSmall, color = color)
    }
}

@Composable
private fun HowYouTrade(s: com.lifora.app.domain.TradeStats, cur: String) {
    Column {
        SubTitle("How you trade")
        MiniLine({ Text("Average win", style = MaterialTheme.typography.bodyMedium) }, signed(s.avgWin, cur), Lc.ok)
        MiniLine({ Text("Average loss", style = MaterialTheme.typography.bodyMedium) }, if (s.losses > 0) signed(s.avgLoss, cur) else "\u2014", if (s.losses > 0) Lc.bad else Lc.muted)
        MiniLine({ Text("Best trade", style = MaterialTheme.typography.bodyMedium) }, signed(s.best, cur), tone(s.best))
        MiniLine({ Text("Worst trade", style = MaterialTheme.typography.bodyMedium) }, signed(s.worst, cur), tone(s.worst))
        MiniLine({
            Text(androidx.compose.ui.text.buildAnnotatedString {
                append("Profit factor ")
                withStyleMuted { append("(won \u00F7 lost)") }
            }, style = MaterialTheme.typography.bodyMedium)
        }, if (s.profitFactor == Double.POSITIVE_INFINITY) "No losses" else "%.2f".format(java.util.Locale.ROOT, s.profitFactor), Lc.ink)
        if (s.bySymbol.size > 1) {
            SubTitle("By symbol")
            for (r in s.bySymbol.take(3) + s.bySymbol.drop(3).takeLast(2)) {
                MiniLine({
                    Column {
                        Text(r.symbol, style = MaterialTheme.typography.bodyMedium)
                        Text("${r.trades} trade${if (r.trades == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    }
                }, signed(r.pnl, cur), tone(r.pnl))
            }
        }
    }
}

private inline fun androidx.compose.ui.text.AnnotatedString.Builder.withStyleMuted(block: androidx.compose.ui.text.AnnotatedString.Builder.() -> Unit) {
    val st = androidx.compose.ui.text.SpanStyle(fontSize = 12.sp)
    pushStyle(st); block(); pop()
}

/** Profit or loss per month: bars up from zero for profit, down for loss. */
@Composable
private fun MonthBars(data: List<MonthPnl>, cur: String) {
    val rows = data.takeLast(12)
    val max = maxOf(1.0, rows.maxOfOrNull { Math.abs(it.pnl) } ?: 1.0)
    val anyLoss = rows.any { it.pnl < 0 }
    fun label(m: String) = MONTHS_SHORT[m.substring(5, 7).toInt() - 1]
    val up = Lc.ok; val down = Lc.bad; val axis = Lc.line2
    val desc = "Profit by month: " + rows.joinToString(", ") { "${label(it.month)} ${signed(it.pnl, cur)}" }
    Column(Modifier.fillMaxWidth().semantics { contentDescription = desc }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(if (MoreWide) 180.dp else 140.dp)) {
            val n = rows.size.coerceAtLeast(1)
            val slot = size.width / n
            val gap = slot * 0.3f
            val bw = (slot - gap).coerceAtMost(48.dp.toPx())
            val zero = if (anyLoss) size.height / 2f else size.height
            val room = if (anyLoss) size.height / 2f else size.height
            drawRect(axis, Offset(0f, zero - 0.5f), Size(size.width, 1f))
            rows.forEachIndexed { i, r ->
                val x = i * slot + (slot - bw) / 2f
                val h = (Math.abs(r.pnl) / max * room).toFloat().let { if (r.pnl != 0.0) it.coerceAtLeast(2.dp.toPx()) else 0f }
                if (r.pnl > 0) drawRect(up, Offset(x, zero - h), Size(bw, h))
                else if (r.pnl < 0) drawRect(down, Offset(x, zero), Size(bw, h))
            }
        }
        val step = if (MoreWide) 1 else Math.ceil(rows.size / 6.0).toInt().coerceAtLeast(1)
        Row(Modifier.fillMaxWidth()) {
            rows.forEachIndexed { i, r ->
                Text(if (i % step == 0 || i == rows.size - 1 && step == 1) label(r.month) else "", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Lc.muted, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
            }
        }
    }
}
