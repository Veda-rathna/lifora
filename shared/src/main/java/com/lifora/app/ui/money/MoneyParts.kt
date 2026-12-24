package com.lifora.app.ui.money

import com.lifora.app.ui.components.EndOrBelow
import com.lifora.app.ui.components.tight
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.WallTile
import com.lifora.app.ui.components.MoveWall
import com.lifora.app.ui.components.pageColumns
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.screen
import com.lifora.app.domain.money
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.lifora.app.model.State
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** The calm bar colour the web uses on Money pages: the accent mixed 55% into the panel. */
@Composable
internal fun barTone(): Color = lerp(Lc.panel2, Lc.accent, 0.55f)

internal fun fm(n: Double, state: State): String = fmtMoney(n, state.settings.money)

/** Minus sign the web uses in front of money that goes out (U+2212). */
internal const val MINUS = "\u2212"

@Composable
internal fun screenWidthDp(): Int = screen().screenWidthDp

/** A card title (the web's .sub-title). Pass a smaller [gap] over rows that bring their own height, so every card looks equally spaced. */
@Composable
internal fun SubTitle(text: String, modifier: Modifier = Modifier, gap: Dp = Space.md) {
    CardTitle(text, modifier.padding(bottom = gap))
}

/** Cards that can be moved ([MoveWall]): side by side from 820dp, stacked below it (web .two-col). On a computer each card moves up under the one above it. */
@Composable
internal fun TwoCol(place: String, tiles: List<WallTile>) =
    if (IS_COMPUTER) MoveWall(place, tiles, pageColumns()) else MoveWall(place, tiles, if (screenWidthDp() >= 820) 2 else 1, lines = true)

/** Width of the widest of [texts], so a column of dates or amounts lines up at any text size. */
@Composable
internal fun columnWidth(texts: List<String>, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(texts, style, density) { with(density) { ((texts.maxOfOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width } ?: 0) + 1).toDp() } }
}

/** One line of a dated list: date, name, amount. [dateWidth] comes from [columnWidth]. */
@Composable
internal fun DatedLine(date: String, dateWidth: Dp, name: String, amount: String, bold: Boolean = false) {
    if (tight()) Column(Modifier.fillMaxWidth()) {
        Text(name, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(date, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            Text(amount, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.SemiBold else null, maxLines = 1)
        }
    } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Text(date, Modifier.width(dateWidth).alignByBaseline(), style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1, softWrap = false)
        Text(name, Modifier.weight(1f).alignByBaseline(), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(amount, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.SemiBold else null, maxLines = 1)
    }
}

/** How a line of name, bar and amount shares its room: a computer has room for a longer bar. */
internal val BAR_NAME = if (IS_COMPUTER) 1f else 1.5f
internal val BAR = if (IS_COMPUTER) 1.6f else 0.8f

/** label, bar, value (web .bar-row). [valueWidth] comes from [columnWidth], so all bars of a card start and end in line. */
@Composable
internal fun BarRow(label: String, pct: Double, value: String, valueWidth: Dp, top: Boolean = false) = NameBar(
    label, { Text(value, it.width(valueWidth), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, maxLines = 1, softWrap = false) },
) { ProgressBar(pct.toFloat(), color = if (top) Lc.accent else barTone(), modifier = it, height = 6.dp) }

/** A name, its [bar] and its [value] in one line; when it is [tight] the bar goes under the other two. Every row of bars is made of this. */
@Composable
internal fun NameBar(name: String, value: @Composable (Modifier) -> Unit, bar: @Composable (Modifier) -> Unit) {
    if (tight()) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        EndOrBelow(Modifier.fillMaxWidth(), { Text(name, style = MaterialTheme.typography.bodyMedium) }) { value(Modifier) }
        bar(Modifier)
    } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(name, Modifier.weight(BAR_NAME), style = MaterialTheme.typography.bodyMedium, color = Lc.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        bar(Modifier.weight(BAR))
        value(Modifier)
    }
}

/** A coloured dot for a category colour. */
@Composable
internal fun Dot(hex: String?, size: Int = 8) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(parseHexColor(hex)))
}

/** The trailing check of a row ("Mark Rent paid"). [on]: it was ticked a moment ago. */
@Composable
internal fun RowCheck(description: String, on: Boolean, onCheck: () -> Unit) =
    GlassCheck(on, (if (IS_COMPUTER) Modifier.size(36.dp) else Modifier).semantics { contentDescription = description }, onChange = { onCheck() })

/** The width of [RowCheck], for rows without one, so the amounts stay in one column. */
@Composable
internal fun CheckGap() = Spacer(Modifier.width(36.dp))

/** Budget and goal card: name and percent (then [actions]), a bar, "x of y" and one status line. */
@Composable
internal fun ProgressCard(
    name: String, pct: Double, barColor: Color, value: String, of: String, status: String, statusColor: Color,
    onClick: () -> Unit, actions: @Composable RowScope.() -> Unit = {},
) {
    LCard(Modifier.fillMaxWidth(), onClick = onClick) {
        val side: @Composable RowScope.() -> Unit = {
            Text("${Math.round(pct * 100)}%", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            actions()
        }
        if (tight()) EndOrBelow(Modifier.fillMaxWidth(), { Text(name, style = MaterialTheme.typography.titleSmall) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm), content = side)
        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            side()
        }
        ProgressBar(pct.toFloat(), barColor, Modifier.padding(vertical = Space.sm), height = 6.dp, description = "${Math.round(pct * 100)}%")
        Text(
            buildAnnotatedString {
                append(value)
                withStyle(SpanStyle(color = Lc.muted)) { append(" of $of") }
            }, style = MaterialTheme.typography.bodyMedium,
        )
        Text(status, style = MaterialTheme.typography.bodySmall, color = statusColor)
    }
}
