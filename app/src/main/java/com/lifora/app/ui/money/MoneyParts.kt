package com.lifora.app.ui.money

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.model.State
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** The calm bar colour the web uses on Money pages: the accent mixed 55% into the panel. */
@Composable
internal fun barTone(): Color = lerp(Lc.panel2, Lc.accent, 0.55f)

internal fun fm(n: Double, state: State): String = fmtMoney(n, state.settings.currency)

/** Minus sign the web uses in front of money that goes out (U+2212). */
internal const val MINUS = "\u2212"

internal val CardTitleStyle @Composable get() = MaterialTheme.typography.titleSmall

@Composable
internal fun screenWidthDp(): Int = LocalConfiguration.current.screenWidthDp

/** A card title (the web's .sub-title). */
@Composable
internal fun SubTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(bottom = Space.sm), style = MaterialTheme.typography.titleSmall)
}

/** A small muted line (the web's .muted / .cap). */
@Composable
internal fun Cap(text: String, modifier: Modifier = Modifier, bad: Boolean = false) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = if (bad) Lc.bad else Lc.muted)
}

internal data class Stat(val label: String, val value: String, val cap: String? = null, val bad: Boolean = false, val capBad: Boolean = false)

/** The one stat card: figures in a grid separated by thin lines (web .stat-card). 2 across on phones, all across from 768dp. */
@Composable
internal fun StatPanel(items: List<Stat>, threeAcross: Boolean = false, modifier: Modifier = Modifier) {
    val w = screenWidthDp()
    val cols = if (w >= 768) items.size.coerceIn(1, 4) else if (threeAcross && w >= 600) 3 else 2
    LCard(modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        items.chunked(cols).forEachIndexed { r, row ->
            if (r > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                row.forEachIndexed { c, s ->
                    if (c > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Lc.line))
                    StatCell(s, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StatCell(s: Stat, modifier: Modifier) {
    val small = screenWidthDp() < 360
    Column(modifier.padding(horizontal = Space.lg, vertical = Space.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(s.label, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        Text(
            s.value, style = MaterialTheme.typography.titleLarge.copy(fontSize = if (small) 18.sp else 22.sp, lineHeight = if (small) 24.sp else 28.sp),
            color = if (s.bad) Lc.bad else Lc.ink, fontWeight = FontWeight.SemiBold,
        )
        if (s.cap != null) Text(s.cap, style = MaterialTheme.typography.bodySmall, color = if (s.capBad) Lc.bad else Lc.muted)
    }
}

/** Separate stat cards in a grid (web .cards): 2 across on phones, 4 from 768dp. */
@Composable
internal fun CardGrid(cells: List<@Composable () -> Unit>, modifier: Modifier = Modifier) {
    val w = screenWidthDp()
    val cols = if (w >= 768) cells.size.coerceIn(1, 4) else 2
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        for (row in cells.chunked(cols)) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            for (c in row) Box(Modifier.weight(1f).fillMaxHeight()) { c() }
            repeat(cols - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

/** One stat card of a [CardGrid]. */
@Composable
internal fun StatTile(label: String, value: String, bad: Boolean = false, content: (@Composable () -> Unit)? = null) {
    val small = screenWidthDp() < 360
    LCard(Modifier.fillMaxWidth().fillMaxHeight(), padding = PaddingValues(horizontal = Space.lg, vertical = Space.md)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        if (content != null) content()
        else Text(
            value, style = MaterialTheme.typography.titleLarge.copy(fontSize = if (small) 18.sp else 22.sp, lineHeight = if (small) 24.sp else 28.sp),
            color = if (bad) Lc.bad else Lc.ink, fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Cards side by side from 820dp, stacked below it (web .two-col). */
@Composable
internal fun TwoCol(items: List<@Composable () -> Unit>, modifier: Modifier = Modifier) {
    if (screenWidthDp() >= 820) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            for (pair in items.chunked(2)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.Top) {
                for (it in pair) Box(Modifier.weight(1f)) { it() }
                if (pair.size == 1) Box(Modifier.weight(1f)) {}
            }
        }
    } else Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) { for (it in items) it() }
}

/** label, bar, value (web .bar-row). */
@Composable
internal fun BarRow(label: String, pct: Double, value: String, top: Boolean = false, leading: (@Composable () -> Unit)? = null, tail: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(Modifier.weight(0.9f).widthIn(max = 150.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            leading?.invoke()
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Lc.ink)
        }
        ProgressBar(pct.toFloat(), color = if (top) Lc.accent else barTone(), modifier = Modifier.weight(1f), height = 6.dp)
        Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
        tail?.invoke()
    }
}

/** A coloured dot for a category colour. */
@Composable
internal fun Dot(hex: String?, size: Int = 8) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(parseHexColor(hex)))
}

/** "<dot> Category · text" under a row title; the dot and name are left out for an unknown category. */
@Composable
internal fun MetaLine(state: State, categoryId: String?, text: String, modifier: Modifier = Modifier, color: Color = Lc.muted) {
    val c = state.categories.find { it.id == categoryId }
    // one calm line: the row's own facts first, the category last (it is the part that may be cut)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (c != null) Dot(c.color)
        Text(
            text + (if (c != null) (if (text.isNotEmpty()) " \u00B7 " else "") + c.name else ""),
            style = MaterialTheme.typography.bodySmall, color = color, modifier = Modifier.weight(1f, fill = false),
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/** Title with a muted tail ("Netflix  499 / month"). */
internal fun titleWithTail(title: String, tail: String, tailColor: Color): AnnotatedString = buildAnnotatedString {
    append(title)
    if (tail.isNotEmpty()) { append("  "); withStyle(SpanStyle(color = tailColor, fontWeight = FontWeight.Normal)) { append(tail.replace(' ', '\u00A0')) } /* "₹399 / month" never splits */ }
}

/**
 * One list row (web .row): icon, title with meta lines under it, then [trailing]. Tapping the text part runs [onClick].
 * [accent] draws the thin coloured bar on the left edge (red for overdue).
 */
@Composable
internal fun MRow(
    icon: ImageVector, title: AnnotatedString, onClick: (() -> Unit)?, modifier: Modifier = Modifier, accent: Color? = null, showIcon: Boolean = true,
    meta: @Composable () -> Unit = {}, trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Lc.panel).drawBehind {
            if (accent != null) drawRoundRect(accent, Offset(0f, 10.dp.toPx()), Size(3.dp.toPx(), size.height - 20.dp.toPx()), CornerRadius(1.5.dp.toPx()))
        }.padding(start = Space.md, end = Space.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        if (showIcon) Box(Modifier.size(40.dp).border(1.dp, Lc.line, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = Lc.muted)
        }
        Column(
            Modifier.weight(1f).heightIn(min = Space.row).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(vertical = Space.sm), verticalArrangement = Arrangement.Center,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 3, overflow = TextOverflow.Ellipsis)
            meta()
        }
        trailing()
    }
}

/** A small outlined or filled pill button for row actions ("Paid", "Received", "Add money"); 48dp touch area. */
@Composable
internal fun RowButton(text: String, onClick: () -> Unit, primary: Boolean = true, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    OutlinedButton(
        onClick, modifier.heightIn(min = Space.tap), shape = CircleShape, contentPadding = PaddingValues(horizontal = 16.dp),
        colors = if (primary) ButtonDefaults.outlinedButtonColors(containerColor = Lc.accent, contentColor = Lc.onAccent) else ButtonDefaults.outlinedButtonColors(contentColor = Lc.ink),
        border = if (primary) null else BorderStroke(1.dp, Lc.line2),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(16.dp)); Box(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Date and amount lines for histories ("18 Dec 2026 - Rs 500"). */
@Composable
internal fun HistoryLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.padding(vertical = 2.dp))
}
