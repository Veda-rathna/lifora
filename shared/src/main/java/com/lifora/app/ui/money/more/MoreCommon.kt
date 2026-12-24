package com.lifora.app.ui.money.more

import com.lifora.app.ui.components.WallTile
import com.lifora.app.ui.components.MoveWall
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.pageColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.MoneyStyle
import com.lifora.app.domain.money
import com.lifora.app.platform.pageWidth
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/**
 * Lets the Money tab's header "+" open the add form of the sub-tab on show, like the web's `adding` flag.
 * Call e.g. `MoneyMoreAdd.owed()`; the matching view (OwedView, GroupsView, TradingView, NetWorthView) opens its form.
 */
object MoneyMoreAdd {
    internal val owedTick: MutableIntState = mutableIntStateOf(0)
    internal val groupTick: MutableIntState = mutableIntStateOf(0)
    internal val tradeTick: MutableIntState = mutableIntStateOf(0)
    internal val accountTick: MutableIntState = mutableIntStateOf(0)
    fun owed() { owedTick.intValue++ }
    fun group() { groupTick.intValue++ }
    fun trade() { tradeTick.intValue++ }
    fun account() { accountTick.intValue++ }
}

/** Runs [action] each time [tick] changes after this view was shown. */
@Composable
internal fun OnAddRequest(tick: MutableIntState, action: () -> Unit) {
    val start = remember { tick.intValue }
    LaunchedEffect(tick.intValue) { if (tick.intValue != start) action() }
}

/** Width of the content area, so views can pick one or two columns (the web's 600px breakpoint). */
internal val LocalMoreWidth = compositionLocalOf { 360.dp }
internal val MoreWide: Boolean @Composable get() = LocalMoreWidth.current >= 600.dp
internal val MoreMaxWidth = pageWidth(760.dp)

/**
 * The frame of every sub-tab: a column of content with the spacing of the web page. Given a fixed height it scrolls
 * itself; inside a LazyColumn item (unbounded height) it just lays out, so the Money page can host it either way.
 */
@Composable
internal fun MoreColumn(content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val w = if (maxWidth > MoreMaxWidth) MoreMaxWidth else maxWidth
        CompositionLocalProvider(LocalMoreWidth provides w) {
            val col = Modifier.widthIn(max = MoreMaxWidth).fillMaxWidth()
            if (constraints.hasBoundedHeight) {
                Column(col.fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(Space.md), content = content)
            } else {
                Column(col, verticalArrangement = Arrangement.spacedBy(Space.md), content = content)
            }
        }
    }
}

/** Named groups of rows that can be moved: one below the other, and beside each other where a computer's window has the room. */
@Composable
internal fun CardGroups(place: String, groups: List<WallTile>) = MoveWall(place, groups.map { (name, rows) -> name to {
    Column(if (IS_COMPUTER) Modifier.fillMaxWidth().padding(bottom = Space.sm) else Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (IS_COMPUTER) Space.sm else Space.md)) {
        SubTitle(name)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) { rows() }
    }
} }, pageColumns(), bare = true)

// ---------- number words ----------

internal const val MINUS = "\u2212"

/** "+₹1,200" / "−₹300" / "₹0" (the web's `signed`). */
internal fun signed(n: Double, cur: MoneyStyle): String = (if (n > 0) "+" else if (n < 0) MINUS else "") + fmtMoney(Math.abs(n), cur)

/** "+12.5%" / "−3.0%"; empty when there is nothing to show (the web's `pctText`). */
internal fun pctText(r: Double?): String =
    if (r == null || !r.isFinite()) "" else (if (r > 0) "+" else if (r < 0) MINUS else "") + "%.1f%%".format(java.util.Locale.ROOT, Math.abs(r * 100))

internal fun peopleText(n: Int) = "$n ${if (n == 1) "person" else "people"}"

internal fun jsRound(n: Double): Double = Math.floor(n + 0.5)

@Composable internal fun upColor(): Color = Lc.ok
@Composable internal fun downColor(): Color = Lc.bad

/** Green for gains, red for losses, muted for nothing or unknown. */
@Composable internal fun tone(n: Double?): Color = if (n == null || n == 0.0) Lc.muted else if (n > 0) Lc.ok else Lc.bad

// ---------- small building blocks ----------

/** A heading inside a card or page (the web's `.sub-title`). */
@Composable
internal fun SubTitle(text: String, modifier: Modifier = Modifier, count: String? = null) {
    Row(modifier.fillMaxWidth().padding(top = Space.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        if (count != null) Text("  $count", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
    }
}

@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier, bad: Boolean = false) {
    Text(text, modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = if (bad) Lc.warn else Lc.muted)
}

/** The round letter in front of a person's name. */
@Composable
internal fun Avatar(name: String) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(Lc.panel3), contentAlignment = Alignment.Center) {
        Text((name.trim().firstOrNull() ?: '?').uppercaseChar().toString(), style = MaterialTheme.typography.titleSmall, color = Lc.ink)
    }
}

/** Several-of-many choice (who shares an expense): each pill toggles. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) { content() }
}

/** A coloured line under a form: "After this: ..." (green, red or muted by [n]). */
@Composable
internal fun ResultLine(text: String, n: Double) {
    Text(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = tone(n))
}

/** Card with the web's list-row look: tappable main part, optional trailing parts. */
@Composable
internal fun MoreCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    LCard(modifier.fillMaxWidth(), onClick = onClick, padding = PaddingValues(horizontal = Space.lg, vertical = Space.md), content = content)
}

/** The width left for `cols` columns inside [LocalMoreWidth] is shared by the caller; this is the gap. */
internal val ColGap: Dp = 12.dp
