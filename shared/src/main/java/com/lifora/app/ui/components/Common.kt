package com.lifora.app.ui.components

import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import com.lifora.app.ui.theme.pressRow
import androidx.compose.ui.semantics.heading
import com.lifora.app.ui.theme.cardFace
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.BackHandler
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.screen
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.glass

/** A calm, plain panel for content. Never glass: glass is only for controls. */
@Composable
fun LCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: PaddingValues = PaddingValues(Space.lg), content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(Corners.Box)
            .cardFace(Lc, Corners.Box)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Title of a section of a page, with an optional count and actions on the right. With or without a button, folding or not ([FoldHeader]), it is equally high and nearer to what it names than to what is above it. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, count: Int? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val line = modifier.fillMaxWidth().padding(top = HEAD_GAP).heightIn(min = Space.tap)
    val name: @Composable (Modifier) -> Unit = { m ->
        Row(m, verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f, fill = false).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            if (count != null) Text("  $count", style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1)
        }
    }
    if (tight()) EndOrBelow(line, { name(Modifier) }) { Row(verticalAlignment = Alignment.CenterVertically, content = actions) }
    else Row(line, verticalAlignment = Alignment.CenterVertically) { name(Modifier.weight(1f).padding(end = Space.sm)); actions() }
}

/** What a section keeps above its title, beside the gap of the list it stands in. */
private val HEAD_GAP = Space.md

/** The title of a group inside a section ("Habits" under Today, "Cash and bank" in Accounts): smaller than [SectionHeader]. */
@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier) = CardTitle(text, modifier.padding(top = Space.sm))

/** Brings the item called [key] to the top, wherever it stands in the list. Does nothing when there is none. */
suspend fun LazyListState.scrollToKey(key: Any) {
    withFrameNanos { } // a list that has just been opened or changed is laid out first
    scrollToItem(0)
    while (true) {
        val seen = layoutInfo.visibleItemsInfo
        seen.firstOrNull { it.key == key }?.let { scrollToItem(it.index); return }
        if (seen.isEmpty() || !canScrollForward) { if (seen.isNotEmpty()) scrollToItem(0); return }
        scrollToItem(maxOf(seen.last().index, seen.first().index + 1))
    }
}

/** A [SectionHeader] that folds what is under it: the whole line opens and closes it, and a closed one still says how many there are. [inCard]: the smaller one inside a card. */
@Composable
fun FoldHeader(title: String, count: Int, open: Boolean, modifier: Modifier = Modifier, inCard: Boolean = false, onToggle: () -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(top = if (inCard) 0.dp else HEAD_GAP).heightIn(min = Space.tap)
            .pressRow(Modifier.clickable(role = Role.Button, onClickLabel = if (open) "Close" else "Open", onClick = onToggle).semantics(mergeDescendants = true) { heading(); stateDescription = if (open) "Open" else "Closed" }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f, fill = false), style = if (inCard) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium)
        Text("  $count", style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1)
        Icon(if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, null, Modifier.padding(start = Space.xs).size(20.dp), tint = Lc.muted)
    }
}

/** A small number card (Money overview, Bills...). */
@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null, valueColor: Color = Color.Unspecified) {
    LCard(modifier, padding = PaddingValues(horizontal = Space.lg, vertical = Space.md)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 2)
        Text(value, style = MaterialTheme.typography.titleLarge, color = if (valueColor == Color.Unspecified) Lc.ink else valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 2)
    }
}

/** Empty list: what goes here, an example, and the page's add action (tips.ts + Empty in ui.tsx). */
@Composable
fun EmptyState(title: String, body: String? = null, example: String? = null, actionLabel: String? = null, onAction: (() -> Unit)? = null, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    LCard(modifier.fillMaxWidth(), padding = PaddingValues(Space.xl)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            if (icon != null) Icon(icon, null, tint = Lc.muted, modifier = Modifier.size(28.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = Lc.muted, textAlign = TextAlign.Center)
            if (example != null) ExampleRow(example)
            if (actionLabel != null && onAction != null) { Spacer(Modifier.size(Space.xs)); PrimaryButton(actionLabel, onAction) }
        }
    }
}

/** What a row of this page could say, paler than a real one and not to be pressed. */
@Composable
private fun ExampleRow(text: String) {
    Row(
        Modifier.padding(top = Space.xs).widthIn(max = 420.dp).fillMaxWidth().clip(Corners.Box).background(Lc.field).semantics(mergeDescendants = true) {}.padding(horizontal = Space.md, vertical = Space.sm + 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(Modifier.size(18.dp).border(1.5.dp, Lc.line2, CircleShape))
        Column(Modifier.weight(1f)) {
            Text("For example", style = MaterialTheme.typography.labelSmall, color = Lc.quiet)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Lc.quiet)
        }
    }
}

/**
 * The web's .btn: a 48dp pill, Inter 15 medium, 18dp side padding. Primary is solid white; the others are glass.
 * The whole pill is the touch target, with a ripple clipped to its shape.
 */
@Composable
private fun LButton(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, icon: ImageVector?, primary: Boolean, fg: Color, quiet: Boolean = false) {
    val c = Lc
    val press = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    // on a phone 48dp to touch, 44dp to see: neighbours never merge
    Box(
        modifier.heightIn(min = Space.tap).clickable(enabled = enabled, role = Role.Button, interactionSource = press, indication = null, onClick = onClick).padding(vertical = 2.dp),
        contentAlignment = Alignment.Center, propagateMinConstraints = true,
    ) {
        Row(
            Modifier.swell(press).heightIn(min = Space.tap - 4.dp).widthIn(min = 68.dp).graphicsLayer { alpha = if (enabled) 1f else .42f }
                .then(if (primary) Modifier.clip(CircleShape).background(c.accent) else Modifier.glass(c, CircleShape, if (quiet) c.field else c.glass))
                .indication(press, androidx.compose.material3.ripple())
                .padding(horizontal = 18.dp, vertical = (Space.tap - 28.dp) / 2),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            val col = if (primary) c.onAccent else fg
            if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = col); Spacer(Modifier.width(8.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge, color = col, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) =
    LButton(text, onClick, modifier, enabled, icon, primary = true, fg = Lc.onAccent)

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, danger: Boolean = false) =
    LButton(text, onClick, modifier, enabled, icon, primary = false, fg = if (danger) Lc.bad else Lc.ink)

/** The quiet button (Cancel, row actions): thinner glass than [SecondaryButton], same size and shape. */
@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false) =
    LButton(text, onClick, modifier, enabled, null, primary = false, fg = if (danger) Lc.bad else Lc.ink, quiet = true)

/** A round glass icon button, a little smaller than its touch area (the web's .icon-btn in the header). */
@Composable
fun GlassIconButton(icon: ImageVector, description: String?, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, badge: (@Composable () -> Unit)? = null) {
    val c = Lc
    val press = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(modifier.size(Space.tap).clickable(role = Role.Button, onClick = onClick, interactionSource = press, indication = null)
        .semantics { if (description != null) this.contentDescription = description }, contentAlignment = Alignment.Center) {
        Box(Modifier.swell(press, .09f).size(Space.tap - 6.dp).then(if (primary) Modifier.clip(CircleShape).background(c.accent) else Modifier.liquidGlass()), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = if (primary) c.onAccent else c.ink)
        }
        if (badge != null) Box(Modifier.align(Alignment.TopEnd)) { badge() }
    }
}

/** A small rounded label (status, kind, tag). */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, background: Color = Color.Unspecified) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, maxLines = 1,
        color = if (color == Color.Unspecified) Lc.muted else color,
        modifier = modifier.clip(CircleShape).background(if (background == Color.Unspecified) Lc.panel2 else background).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/**
 * Section tabs (the web app's SubNav). Scrolls sideways when they do not fit; labels are never cut.
 * The phone's back button returns to the section the page opened on before leaving the page.
 */
@Composable
fun <T> SubNav(items: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier, counts: Map<T, Int> = emptyMap()) {
    val start = androidx.compose.runtime.saveable.rememberSaveable { mutableListOf<Any?>(value) }
    BackHandler(enabled = value != start[0] && items.any { it.first == start[0] }) {
        @Suppress("UNCHECKED_CAST") onChange(start[0] as T)
    }
    GlassTabs(items, value, onChange, modifier, counts)
}

/** A ticked row: it waits until its tick has been seen, then shrinks, fades and closes the gap it leaves. */
@Composable
private fun Modifier.leave(leaving: Boolean): Modifier {
    val out by androidx.compose.animation.core.animateFloatAsState(
        if (leaving) 1f else 0f,
        if (leaving) androidx.compose.animation.core.tween(280, delayMillis = 320) else androidx.compose.animation.core.tween(180), label = "leave",
    )
    return if (out == 0f) this else this.layout { m, c ->
        val p = m.measure(c)
        layout(p.width, (p.height * (1f - out)).toInt()) { p.placeWithLayer(0, 0) { alpha = (1f - out * 1.4f).coerceIn(0f, 1f); scaleX = 1f - .08f * out; scaleY = 1f - .08f * out } }
    }
}

/** A name that is struck out when it is [done]: the line runs through it from left to right, line by line. */
@Composable
fun StrikeText(text: String, done: Boolean, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge, maxLines: Int = Int.MAX_VALUE, color: Color = Lc.ink) {
    val p = androidx.compose.animation.core.animateFloatAsState(if (done) 1f else 0f, androidx.compose.animation.core.tween(if (done) 260 else 140), label = "strike")
    val ink = androidx.compose.animation.animateColorAsState(if (done) Lc.muted else color, label = "strikeInk")
    var lines by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    Text(
        text, modifier.semantics { if (done) stateDescription = "Done" }.drawWithContent {
            drawContent()
            val l = lines ?: return@drawWithContent
            if (p.value <= 0f) return@drawWithContent
            var left = p.value * (0 until l.lineCount).sumOf { (l.getLineRight(it) - l.getLineLeft(it)).toDouble() }.toFloat()
            for (i in 0 until l.lineCount) {
                val from = l.getLineLeft(i)
                val w = minOf(left, l.getLineRight(i) - from)
                if (w <= 0f) break
                val y = l.getLineBaseline(i) - style.fontSize.toPx() * .3f
                drawLine(ink.value, androidx.compose.ui.geometry.Offset(from, y), androidx.compose.ui.geometry.Offset(from + w, y), 1.5.dp.toPx())
                left -= w
            }
        },
        style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, color = ink.value, onTextLayout = { lines = it },
    )
}

/**
 * The one list row of the app: optional leading, title, ONE meta line, then an [amount] and/or one trailing control.
 * 56dp minimum height. [below] adds a line under the text (a bar, seven day dots). [accent] marks a row found by a link.
 * [quiet]: it cannot be done yet, so its name is grey. Never fade a whole row, its small words would be too faint to read.
 */
@Composable
fun ListRow(title: String, modifier: Modifier = Modifier, meta: String? = null, metaColor: Color = Color.Unspecified, onClick: (() -> Unit)? = null,
            leading: (@Composable () -> Unit)? = null, trailing: (@Composable RowScope.() -> Unit)? = null, accent: Color? = null,
            metaLines: Int = 1, amount: String? = null, amountColor: Color = Color.Unspecified, done: Boolean = false, leaving: Boolean = false, gapBelow: androidx.compose.ui.unit.Dp = 0.dp, quiet: Boolean = false, below: (@Composable ColumnScope.() -> Unit)? = null) {
    @Suppress("NAME_SHADOWING") val done = done || leaving
    val menu = remember { RowMenu() }
    CompositionLocalProvider(LocalRowMenu provides menu) { Column(
        modifier.leave(leaving).padding(bottom = gapBelow).fillMaxWidth().clip(Corners.Box).cardFace(Lc, Corners.Box, if (accent != null) Lc.panel3 else Lc.card)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).rowMenu(menu),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Space.row + 4.dp).padding(start = if (leading != null) Space.md else Space.lg, end = if (trailing != null) Space.xs else Space.lg, top = if (IS_COMPUTER) 6.dp else Space.sm, bottom = if (IS_COMPUTER) 6.dp else Space.sm),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            leading?.invoke()
            val figure: @Composable () -> Unit = { if (amount != null) Text(amount, style = MaterialTheme.typography.titleSmall, color = if (amountColor == Color.Unspecified) Lc.ink else amountColor, maxLines = 1, softWrap = false) }
            // large words: everything stays whole, the amount and a wide control go under the name
            val tight = tight()
            val words: @Composable (Modifier) -> Unit = { m -> Column(m, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                StrikeText(title, done, maxLines = if (tight) 6 else 2, color = if (quiet) Lc.muted else Lc.ink)
                if (meta != null) Text(meta, style = MaterialTheme.typography.bodySmall, color = if (metaColor == Color.Unspecified) Lc.muted else metaColor, maxLines = if (tight) 4 else metaLines, overflow = TextOverflow.Ellipsis)
                if (tight) figure()
            } }
            if (tight && trailing != null) EndOrBelow(Modifier.weight(1f), { words(Modifier) }) { trailing() }
            else {
                words(Modifier.weight(1f))
                if (!tight) figure()
                if (trailing != null) Row(verticalAlignment = Alignment.CenterVertically) { trailing() }
            }
        }
        if (below != null) Column(Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.lg, bottom = Space.md), content = below)
    } }
}

/** How many cards stand beside each other on a page: two in a usual window on a computer, three in a wide one. */
@Composable
fun pageColumns(): Int = if (!IS_COMPUTER) 1 else screen().screenWidthDp.let { if (it >= 1280) 3 else if (it >= 780) 2 else 1 }

/** One line of [columns] cards; a short line keeps its cards as wide as the others. */
@Composable
fun <T> Columns(items: List<T>, columns: Int, card: @Composable (T) -> Unit) {
    if (columns == 1) return card(items[0])
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        for (i in 0 until columns) Box(Modifier.weight(1f)) { items.getOrNull(i)?.let { card(it) } }
    }
}

/** The rows of [list] in lines of [columns]; each row keeps its own state when the others move. */
fun <T : Any> androidx.compose.foundation.lazy.LazyListScope.cardRows(list: List<T>, columns: Int, key: (T) -> Any, card: @Composable (T) -> Unit) {
    val lines = list.chunked(columns.coerceAtLeast(1))
    items(lines.size, key = { key(lines[it][0]) }, contentType = { "row" }) { n -> Columns(lines[n], columns) { androidx.compose.runtime.key(key(it)) { card(it) } } }
}

/** [cardRows] for a page that is not a list itself. */
@Composable
fun <T : Any> CardRows(list: List<T>, columns: Int, key: (T) -> Any, card: @Composable (T) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        for (line in list.chunked(columns.coerceAtLeast(1))) Columns(line, columns) { androidx.compose.runtime.key(key(it)) { card(it) } }
    }
}

/** A button across the page on a phone; on a computer as wide as its words. */
fun Modifier.wideButton(): Modifier = if (IS_COMPUTER) this else fillMaxWidth()

/** One number of a [StatPanel]. */
data class StatItem(val label: String, val value: String, val sub: String? = null, val color: Color = Color.Unspecified)

/** Up to four numbers in one calm panel: two columns, four from 600dp. A lone last number takes the whole row. */
@Composable
fun StatPanel(items: List<StatItem>, modifier: Modifier = Modifier) {
    val line = Lc.line
    Column(modifier.fillMaxWidth().clip(Corners.Box).cardFace(Lc, Corners.Box)) {
        val rows = items.chunked(if (isWide()) 4 else if (veryTight()) 1 else 2)
        for ((r, row) in rows.withIndex()) {
            if (r > 0) Box(Modifier.fillMaxWidth().padding(horizontal = Space.lg).height(1.dp).background(line))
            Row(Modifier.fillMaxWidth()) {
                for (it in row) Column(Modifier.weight(1f).padding(horizontal = Space.lg, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(it.label, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    // a long amount ("KWD 74,000.000") gets smaller, it is never cut
                    val big = MaterialTheme.typography.titleLarge
                    Text(
                        it.value, style = big, color = if (it.color == Color.Unspecified) Lc.ink else it.color, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = big.fontSize * .5f, maxFontSize = big.fontSize),
                    )
                    if (it.sub != null) Text(it.sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
