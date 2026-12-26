package com.lifora.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Shares
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * How a sum splits: a ring with the sum in the middle and a list of its parts, each with its amount and percentage. The list says everything the ring
 * shows, so nothing hangs on a colour. A tap on a slice (or the mouse over it) puts its amount in the middle and quiets the others.
 * [label] is the word for the whole ("Spent"). The ring stands beside the list, and above it when it is [tight].
 */
@Composable
fun Donut(split: Shares.Split, label: String, money: (Double) -> String, modifier: Modifier = Modifier) {
    var picked by remember(split) { mutableStateOf<Int?>(null) }
    val own = Lc.slices
    val colors = split.parts.mapIndexed { i, p -> if (p.color != null) parseHexColor(p.color) else own[i % own.size] } + if (split.rest.isEmpty()) emptyList() else listOf(Lc.muted)
    val ring: @Composable (Dp) -> Unit = { Ring(split, colors, label, money, picked, it) { n -> picked = n } }
    if (tight()) Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) {
        ring(148.dp)
        Parts(split, colors, money, picked, Modifier.fillMaxWidth())
    } else BoxWithConstraints(modifier.fillMaxWidth()) {
        val size = (maxWidth * .38f).coerceIn(112.dp, 156.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (maxWidth < 360.dp) Space.lg else Space.xl)) {
            ring(size)
            Parts(split, colors, money, picked, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Ring(split: Shares.Split, colors: List<Color>, label: String, money: (Double) -> String, picked: Int?, size: Dp, onPick: (Int?) -> Unit) {
    val stroke = size * .13f
    val total = split.amounts.sum()
    val track = Lc.panel3
    fun at(p: Offset, side: Float): Int? {
        val x = p.x - side / 2; val y = p.y - side / 2
        // a little more than the ring itself, so a finger finds it
        if (hypot(x, y) !in side * .27f..side * .56f) return null
        val turn = ((atan2(y, x) / (2 * PI) + 1.25) % 1.0) * total
        var sum = 0.0
        return split.amounts.indexOfFirst { sum += it; turn < sum }.takeIf { it >= 0 }
    }
    Box(
        Modifier.size(size).semantics(mergeDescendants = true) { contentDescription = "$label ${money(split.total)}, ${split.amounts.size} parts" }
            .pointerInput(split) {
                awaitPointerEventScope {
                    var down: Offset? = null
                    var before: Int? = null
                    while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull() ?: continue
                        val side = this.size.width.toFloat()
                        val mouse = c.type == PointerType.Mouse
                        when (e.type) {
                            PointerEventType.Press -> down = c.position
                            // only a tap: the finger stayed, and nobody else (a scroll, a tile that is moved) took it. It is not taken from them either
                            PointerEventType.Release -> {
                                val from = down; down = null
                                if (!mouse && !c.isConsumed && from != null && (c.position - from).getDistance() < viewConfiguration.touchSlop) {
                                    val hit = at(c.position, side)
                                    before = if (hit == before) null else hit
                                    onPick(before)
                                }
                            }
                            PointerEventType.Move, PointerEventType.Enter -> if (mouse) onPick(at(c.position, side))
                            PointerEventType.Exit -> if (mouse) onPick(null)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val d = this.size.minDimension - s
            val box = Size(d, d)
            val from = Offset(s / 2, s / 2)
            if (total <= 0) { drawArc(track, 0f, 360f, false, from, box, style = Stroke(s)); return@Canvas }
            // the gap between two slices, in degrees; a very small slice stays a thin line
            val gap = if (split.amounts.size < 2) 0f else (2.dp.toPx() / (PI.toFloat() * d) * 360f)
            var turn = -90f
            split.amounts.forEachIndexed { i, n ->
                val sweep = (n / total * 360).toFloat()
                val seen = (sweep - gap).coerceAtLeast(minOf(1f, sweep))
                drawArc(colors[i].let { if (picked == null || picked == i) it else it.copy(alpha = .3f) }, turn + (sweep - seen) / 2, seen, false, from, box, style = Stroke(s))
                turn += sweep
            }
        }
        FixedWords {
            Column(Modifier.padding(horizontal = stroke + 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val n = picked?.takeIf { it in split.amounts.indices }
                val style = MaterialTheme.typography.titleSmall
                Text(if (n == null) label else Shares.percentText(split.percents[n], split.amounts[n]), style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1)
                Text(
                    money(if (n == null) split.total else split.amounts[n]), style = style, textAlign = TextAlign.Center, maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * .5f, maxFontSize = style.fontSize),
                )
            }
        }
    }
}

/** The list beside the ring; in a wide card its parts stand in two columns. */
@Composable
private fun Parts(split: Shares.Split, colors: List<Color>, money: (Double) -> String, picked: Int?, modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(modifier) {
        val words = maxWidth / LocalDensity.current.fontScale
        val under = words < 250.dp
        val gap = if (under) Space.sm else 10.dp
        val rows = buildList<@Composable () -> Unit> {
            split.parts.forEachIndexed { i, p -> add { Part(p.name, colors[i], money(p.amount), Shares.percentText(split.percents[i], p.amount), under, quiet = picked != null && picked != i) } }
            if (split.rest.isNotEmpty()) add {
                val i = split.parts.size
                Box(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (open) "Hide" else "Show") { open = !open }.heightIn(min = if (IS_COMPUTER) 24.dp else Space.tap), contentAlignment = Alignment.CenterStart) {
                    Part(if (split.rest.size == 1) "1 other" else "${split.rest.size} others", colors[i], money(split.restAmount), Shares.percentText(split.percents[i], split.restAmount), under, quiet = picked != null && picked != i, open = open)
                }
            }
        }
        val more = if (open) split.rest.map<Shares.Share, @Composable () -> Unit> { p -> { Part(p.name, null, money(p.amount), Shares.percentText((p.amount / split.total * 100 + .5).toInt(), p.amount), under, quiet = false) } } else emptyList()
        val two = words >= 560.dp && rows.size > 3
        Column(verticalArrangement = Arrangement.spacedBy(gap)) { Lines(rows, two); Lines(more, two) }
    }
}

/** [rows] below each other, or [two] beside each other. */
@Composable
private fun Lines(rows: List<@Composable () -> Unit>, two: Boolean) {
    if (!two) rows.forEach { it() }
    else for (pair in rows.chunked(2)) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xxl)) {
        Box(Modifier.weight(1f)) { pair[0]() }
        Box(Modifier.weight(1f)) { pair.getOrNull(1)?.invoke() }
    }
}

/** One part: its dot, name, amount and percentage; with little room the numbers go [under] the name. [open]: the arrow of the line that unfolds. */
@Composable
private fun Part(name: String, color: Color?, amount: String, percent: String, under: Boolean, quiet: Boolean, open: Boolean? = null) {
    val ink = if (quiet) Lc.muted else Lc.ink
    val arrow: @Composable () -> Unit = { if (open != null) Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.size(18.dp), tint = Lc.muted) }
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color ?: Color.Transparent))
        if (under) Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyMedium, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("$amount \u00B7 $percent", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        } else {
            // the arrow stands at the name, so the amounts stay below each other
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                arrow()
            }
            Text(amount, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = ink, maxLines = 1, softWrap = false)
        }
        if (under) arrow() else Text(percent, Modifier.width(40.dp * LocalDensity.current.fontScale), style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = TextAlign.End, maxLines = 1, softWrap = false)
    }
}
