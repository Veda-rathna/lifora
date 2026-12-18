package com.lifora.app.ui.money.more

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.NetWorth
import com.lifora.app.model.Account
import com.lifora.app.model.Asset
import com.lifora.app.ui.Tips
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.rememberFileSaver
import com.lifora.app.ui.tasks.tipIcon
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private const val NW_TEXT = "Add your bank balance, cash and loans. Lifora adds your savings, trades and assets, and tracks the total each month."
private val MON = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private fun monName(id: String) = MON[id.substring(5, 7).toInt() - 1]

/** The Net worth sub-tab: total, month-by-month line, accounts, loans, the rest of Lifora, assets (inventory 5.16). Draws only the content. */
@Composable
fun NetWorthView() {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.currency
    val ref = Dates.today()
    val nw = remember(state) { NetWorth.netWorth(state, ref) }
    val series = remember(state) { NetWorth.monthlySeries(state, ref, 24) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Account?>(null) }
    var upd by remember { mutableStateOf<Account?>(null) }
    var value by remember { mutableStateOf<Asset?>(null) }
    var older by rememberSaveable { mutableStateOf(false) }
    val save = rememberFileSaver("application/pdf")
    OnAddRequest(MoneyMoreAdd.accountTick) { adding = true }
    fun f(n: Double) = fmtMoney(n, cur)
    val prev = if (series.size >= 2) series[series.size - 2] else null
    val diff = if (prev != null) jsRound(nw.total - prev.total) else 0.0
    val dep = state.settings.netWorthDepreciation != false
    val accountRows = nw.rows.filter { it.ref?.type == "account" && it.kind == "own" }
    val loanRows = nw.rows.filter { it.ref?.type == "account" && it.kind == "owe" }
    val assetRows = nw.rows.filter { it.ref?.type == "asset" }
    fun other(k: String) = nw.rows.firstOrNull { it.key == k }

    MoreColumn {
        if (nw.rows.isEmpty() && !older) {
            val tip = Tips.TIPS.getValue("money-networth")
            EmptyState(tip.title, NW_TEXT, tip.example, tip.actionLabel, { adding = true }, tipIcon(tip.icon))
        } else {
            MoreCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Net worth", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    Text(f(nw.total), style = MaterialTheme.typography.headlineMedium)
                    Text("Owned ${f(nw.assets)} \u00B7 Owed ${f(nw.liabilities)}", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    if (prev != null) Text((if (diff >= 0) "+" else MINUS) + f(Math.abs(diff)) + " since ${monName(prev.month)}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    if (series.size >= 2) NwChart(series, cur)
                    else Text("Your history starts this month. Lifora saves your net worth at the start of each month.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    LinkText("Add an older figure", { older = true })
                    SecondaryButton("Download PDF", {
                        try { save("lifora-networth-$ref.pdf", buildNetWorthPdf(state, ref)); app.update { it.copy(settings = it.settings.copy(lastExport = ref)) }; app.toast("PDF made") }
                        catch (e: Exception) { app.toast("Could not make the PDF") }
                    })
                }
            }

            SubTitle("Accounts")
            if (accountRows.isNotEmpty()) NwList { accountRows.forEachIndexed { i, r -> state.accounts.firstOrNull { it.id == r.key }?.let { AccountRow(it, r.stale == true, cur, { edit = it }, { upd = it }) } } }
            else Hint("No accounts yet.")

            if (loanRows.isNotEmpty()) {
                SubTitle("Loans and cards")
                NwList { loanRows.forEach { r -> state.accounts.firstOrNull { it.id == r.key }?.let { AccountRow(it, r.stale == true, cur, { edit = it }, { upd = it }) } } }
            }

            if (other("savings") != null || other("trading") != null || other("owedToYou") != null || other("youOwe") != null) {
                SubTitle("From the rest of Lifora")
                NwList {
                    other("savings")?.let { PlainRow(it.label, "Savings goals not kept in an account", f(it.amount)) }
                    other("trading")?.let { PlainRow(it.label, "Open trades at the last price", f(it.amount)) }
                    other("owedToYou")?.let { PlainRow(it.label, null, f(it.amount)) }
                    other("youOwe")?.let { PlainRow(it.label, null, f(it.amount)) }
                }
            }

            if (assetRows.isNotEmpty()) {
                SubTitle("Assets")
                NwList {
                    assetRows.forEach { r ->
                        val a = state.assets.firstOrNull { it.id == r.key } ?: return@forEach
                        val sub = if (NetWorth.isEstimated(a, dep)) "Estimated" else if (a.currentValue != null) "Value as of ${Dates.nice(a.valueAsOf ?: ref, true)}" else "Price paid"
                        NwRow(a.name, sub, f(r.amount), { value = a })
                    }
                }
            }
        }
    }
    if (adding) AccountForm(null) { adding = false }
    edit?.let { AccountForm(it) { edit = null } }
    upd?.let { UpdateModal(it) { upd = null } }
    value?.let { AssetValueModal(it) { value = null } }
    if (older) OlderFigure { older = false }
}

/** Rows draw a rule above themselves except the first one of a list. */
private val LocalFirstRow = androidx.compose.runtime.compositionLocalOf { androidx.compose.runtime.mutableStateOf(true) }

@Composable
private fun NwList(content: @Composable () -> Unit) {
    val first = remember { androidx.compose.runtime.mutableStateOf(true) }
    first.value = true
    MoreCard { Column(Modifier.fillMaxWidth()) { CompositionLocalProvider(LocalFirstRow provides first) { content() } } }
}

@Composable
private fun NwRow(name: String, sub: String?, amount: String, onClick: (() -> Unit)?, trailing: (@Composable () -> Unit)? = null, stale: Boolean = false) {
    val first = LocalFirstRow.current
    if (first.value) first.value = false else HorizontalDivider(color = Lc.line)
    // narrow card or large text: the name gets the full width and the amount and button go on the line below
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = trailing != null && maxWidth / androidx.compose.ui.platform.LocalDensity.current.fontScale < 300.dp
        val text: @Composable (Modifier) -> Unit = { m ->
            Column(
                m.then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = 44.dp).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        }
        if (stack) Column(Modifier.fillMaxWidth()) {
            text(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(amount, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                if (stale) Text("Update?", style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1)
                Spacer(Modifier.weight(1f))
                trailing?.invoke()
            }
        } else Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            text(Modifier.weight(1f))
            if (stale) Text("Update?", style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1)
            Text(amount, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            trailing?.invoke()
        }
    }
}

@Composable
private fun PlainRow(name: String, sub: String?, amount: String) = NwRow(name, sub, amount, null)

@Composable
private fun AccountRow(a: Account, stale: Boolean, cur: String, onEdit: () -> Unit, onUpdate: () -> Unit) {
    NwRow(a.name, "${KIND_LABEL[a.kind] ?: a.kind} \u00B7 as of ${Dates.nice(a.asOf, true)}", fmtMoney(a.balance, cur), onEdit, stale = stale, trailing = {
        com.lifora.app.ui.components.GhostButton("Update", onUpdate)
    })
}

/** The month-by-month line: 24 months at most, "Now" on the last point (the web's `Chart`). */
@Composable
private fun NwChart(points: List<NetWorth.SeriesPoint>, cur: String) {
    val measurer = rememberTextMeasurer()
    val line = Lc.accent; val grid = Lc.line; val muted = Lc.muted; val ink = Lc.ink; val bg = Lc.panel
    val last = points.size - 1
    val desc = "Net worth by month, from ${fmtMoney(points[0].total, cur)} in ${points[0].month} to ${fmtMoney(points[last].total, cur)} now"
    val every = Math.ceil(points.size / 8.0).toInt()
    val chartH = if (MoreWide) 180.dp else 140.dp
    val lblStyle = TextStyle(fontSize = 12.sp)
    Canvas(Modifier.fillMaxWidth().height(chartH).padding(top = 8.dp).semantics { contentDescription = desc }) {
        val l = 8.dp.toPx(); val r = 28.dp.toPx(); val t = 14.dp.toPx(); val b = 26.dp.toPx()
        var lo = points.minOf { it.total }; var hi = points.maxOf { it.total }
        if (hi == lo) { hi += 1; lo -= 1 }
        val pad = (hi - lo) * 0.1; lo -= pad; hi += pad
        val x = { i: Int -> l + i * (size.width - l - r) / last }
        val y = { v: Double -> (t + ((hi - v) / (hi - lo)) * (size.height - t - b)).toFloat() }
        for (k in 0..3) { val gy = t + k * (size.height - t - b) / 3; drawLine(grid, Offset(l, gy), Offset(size.width - r, gy), 1f) }
        val path = Path()
        points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(i), y(p.total)) else path.lineTo(x(i), y(p.total)) }
        drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        points.forEachIndexed { i, p ->
            val c = Offset(x(i), y(p.total))
            if (i == last) { drawCircle(bg, 5.dp.toPx(), c); drawCircle(line, 4.dp.toPx(), c) } else drawCircle(line, 2.dp.toPx(), c)
        }
        points.forEachIndexed { i, p ->
            val show = i == last || ((last - i) % every == 0 && last - i >= every)
            if (!show) return@forEachIndexed
            val label = if (i == last) "Now" else if (p.month.endsWith("-01")) "${monName(p.month)} ${p.month.substring(2, 4)}" else monName(p.month)
            val m = measurer.measure(label, lblStyle.copy(color = if (i == last) ink else muted))
            val cx = Math.min(x(i), size.width - 14.dp.toPx())
            drawText(m, topLeft = Offset((cx - m.size.width / 2f).coerceIn(0f, size.width - m.size.width), size.height - b + 6.dp.toPx()))
        }
    }
}
