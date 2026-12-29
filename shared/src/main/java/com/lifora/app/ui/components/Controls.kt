package com.lifora.app.ui.components

import com.lifora.app.platform.BackHandler
import com.lifora.app.platform.screen
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.glass
import com.lifora.app.platform.IS_COMPUTER
import androidx.compose.foundation.layout.width
import com.lifora.app.ui.theme.Corners

/**
 * The switch: the knob swells while it crosses, like the reference. Draws only; the row around it takes the tap and says
 * On or Off to TalkBack.
 */
@Composable
fun GlassSwitch(checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Lc
    val at by animateFloatAsState(if (checked) 1f else 0f, move(spring(dampingRatio = .7f, stiffness = 480f)), label = "switch")
    val mid = 1f - kotlin.math.abs(at.coerceIn(0f, 1f) * 2f - 1f)
    Box(
        modifier.size(width = 50.dp, height = 28.dp).alpha(if (enabled) 1f else .4f).glass(c, CircleShape, lerp(c.pill, c.accent, at.coerceIn(0f, 1f))),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset(x = 3.dp + 22.dp * at.coerceIn(-.05f, 1.05f)).size(22.dp)
                .graphicsLayer { scaleX = 1f + .28f * mid; scaleY = 1f + .12f * mid }
                .shadow(3.dp, CircleShape).background(lerp(c.muted, c.onAccent, at.coerceIn(0f, 1f)), CircleShape),
        )
    }
}

/** The round tick used in every list and form. Draws only unless [onChange] is given: then it is a 48dp target that takes 36dp of width, so list rows keep their indent. */
@Composable
fun GlassCheck(checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onChange: ((Boolean) -> Unit)? = null) {
    val c = Lc
    val on by animateFloatAsState(if (checked) 1f else 0f, move(spring(dampingRatio = .55f, stiffness = 520f)), label = "check")
    // a ring runs out from the tick the moment it is set
    val ring = remember { androidx.compose.animation.core.Animatable(1f) }
    var was by remember { androidx.compose.runtime.mutableStateOf(checked) }
    LaunchedEffect(checked) { if (checked && !was) { was = true; ring.snapTo(0f); ring.animateTo(1f, move(androidx.compose.animation.core.tween(420))) } else was = checked }
    val touch = androidx.compose.ui.platform.LocalHapticFeedback.current
    val cap: @Composable (Modifier) -> Unit = { m ->
        Box(m.size(24.dp).drawBehind {
            val r = ring.value
            if (r < 1f) drawCircle(c.accent.copy(alpha = .7f * (1f - r)), size.minDimension / 2 * (1f + .75f * r), style = Stroke(2.dp.toPx() * (1f - .5f * r)))
        }.alpha(if (enabled) 1f else .4f).glass(c, CircleShape, lerp(c.field, c.accent, on.coerceIn(0f, 1f))).border(1.2.dp, c.line2, CircleShape), contentAlignment = Alignment.Center) {
            if (on > .01f) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp).graphicsLayer { scaleX = on; scaleY = on }, tint = c.onAccent)
        }
    }
    if (onChange == null) cap(modifier)
    else Box(
        modifier.layout { m, _ ->
            val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(48.dp.roundToPx(), 48.dp.roundToPx()))
            val w = 36.dp.roundToPx()
            layout(w, p.height) { p.place((w - p.width) / 2, 0) }
        }.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Checkbox) { if (!checked) touch.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm); onChange(!checked) }
            .semantics { toggleableState = if (checked) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off },
        contentAlignment = Alignment.Center,
    ) { cap(Modifier) }
}

/**
 * One glass track with a pill that travels to the chosen tab. Scrolls sideways when the labels do not fit; the ends fade so
 * it is clear there is more. In a page header it bends the page behind it. [stretch] shares the full width out (see [tabWidths]),
 * so a short label like "15" gets as wide a pill as its neighbours.
 */
@Composable
fun <T> GlassTabs(
    items: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier, counts: Map<T, Int> = emptyMap(),
    stretch: Boolean = false, radio: Boolean = false, description: (T) -> String? = { null },
) {
    val c = Lc
    val scroll = rememberScrollState()
    val spots = remember { mutableStateMapOf<Any?, TabSpot>() }
    val spot = spots[value]
    LaunchedEffect(value, spot, scroll.viewportSize) {
        val p = spot ?: return@LaunchedEffect
        val vp = scroll.viewportSize
        if (vp <= 0) return@LaunchedEffect
        // keep a bit of the next tab in sight
        val peek = p.width / 2
        val target = when {
            p.x - peek < scroll.value -> p.x - peek
            p.x + p.width + peek > scroll.value + vp -> p.x + p.width + peek - vp
            else -> return@LaunchedEffect
        }
        scroll.scrollTo(target.coerceIn(0, scroll.maxValue))
    }
    Box(modifier.height(TRACK).liquidGlass(Corners.Pill)) {
        Box(
            Modifier.padding((TRACK - PILL) / 2).clip(Corners.Pill).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                val f = 28.dp.toPx()
                if (scroll.value > 0) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, f), blendMode = BlendMode.DstIn)
                if (scroll.value < scroll.maxValue) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - f, size.width), blendMode = BlendMode.DstIn)
            }.then(if (stretch) Modifier.fillMaxWidth() else Modifier).horizontalScroll(scroll),
        ) {
            GlassTravel(value, { spots[value] }, PILL) {
                TabRow({ if (stretch) scroll.viewportSize else 0 }) {
                    for ((v, label) in items) {
                        val on = v == value
                        Row(
                            Modifier.onPlaced { spots[v] = TabSpot(it.positionInParent().x.toInt(), it.size.width) }.height(PILL)
                                .clickable(role = if (radio) Role.RadioButton else Role.Tab, interactionSource = remember { MutableInteractionSource() }, indication = null) { onChange(v) }
                                .semantics { role = if (radio) Role.RadioButton else Role.Tab; selected = on; description(v)?.let { contentDescription = it } },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                        ) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) c.ink else c.quiet, maxLines = 1, softWrap = false)
                            val n = counts[v]
                            if (n != null && n > 0) CountMark(n, on)
                        }
                    }
                }
            }
        }
    }
}

/** A mouse needs less height than a finger. */
private val TRACK = if (IS_COMPUTER) 36.dp else 48.dp
private val PILL = if (IS_COMPUTER) 30.dp else 40.dp

/** The narrowest pill: clearly wider than its 40dp height, so it never looks cut off. */
private val TabMin = 52.dp

/**
 * Widths of tabs whose labels are [labels] wide in a track of [track] pixels. All the same when the longest label allows it;
 * otherwise long ones get what they need and the rest share what is left equally. The row scrolls only when even the
 * smallest sizes do not fit.
 */
internal fun tabWidths(labels: List<Int>, track: Int, min: Int, padMin: Int, padMax: Int): List<Int> {
    if (labels.isEmpty()) return labels
    fun need(pad: Int, least: Int) = labels.map { maxOf(it + 2 * pad, least) }
    var need = need(padMax, min)
    if (track <= 0) return need
    // too wide: first less room beside the words, then a little narrower short ones
    var pad = padMax
    while (need.sum() > track && pad > padMin) need = need(--pad, min)
    var least = min
    while (need.sum() > track && least > min * 5 / 6) need = need(padMin, --least)
    if (need.sum() >= track) return need
    // raise the short ones to one common width until the track is full
    var level = 0
    var wide = emptySet<Int>()
    while (true) {
        val rest = need.indices - wide
        level = (track - wide.sumOf { need[it] }) / rest.size
        val more = rest.filter { need[it] > level }
        if (more.isEmpty()) break
        wide = wide + more
    }
    val out = need.mapIndexed { i, w -> if (i in wide) w else level }.toMutableList()
    var spare = track - out.sum()
    for (i in out.indices) if (spare > 0 && i !in wide) { out[i]++; spare-- }
    return out
}

/** Lays tabs side by side with [tabWidths]; [track] is read while measuring. */
@Composable
private fun TabRow(track: () -> Int, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content) { tabs, _ ->
        val h = PILL.roundToPx()
        val w = tabWidths(tabs.map { it.maxIntrinsicWidth(h) }, track(), TabMin.roundToPx(), 8.dp.roundToPx(), 14.dp.roundToPx())
        val placed = tabs.mapIndexed { i, t -> t.measure(androidx.compose.ui.unit.Constraints.fixed(w[i], h)) }
        layout(w.sum(), h) { var x = 0; for (p in placed) { p.place(x, 0); x += p.width } }
    }
}

private const val MORE_TAB = "__more"

/** Measures one tab of [GlassTabs] (same text and padding). */
@Composable
private fun TabLabel(label: String, count: Int?) {
    Row(Modifier.padding(horizontal = 12.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
        if (count != null && count > 0) CountMark(count, false)
    }
}

/** How many there are under a tab or a heading: a small round mark after its name, like the one on the bell but quiet, because the name is what matters. */
@Composable
internal fun CountMark(n: Int, on: Boolean = false) = CountMark(if (n > 99) "99+" else "$n", on)

@Composable
internal fun CountMark(count: String, on: Boolean = false) {
    val c = Lc
    // in the row's own middle and with room of its own, so it reads as a mark and not as part of the name
    Box(Modifier.padding(start = 6.dp).heightIn(min = 18.dp).widthIn(min = 18.dp).background(c.wash(if (on) .16f else .1f), CircleShape).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
        Text(count, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = if (on) c.ink else c.muted, maxLines = 1, softWrap = false)
    }
}

/**
 * Section tabs that never cut a label: as many as fit, then "More", which opens a list of all of them. The phone's back
 * button returns to the section the page opened on before leaving the page. With [icons], More shows only what has no tab, as tiles.
 * [all]: the last tab is "All" and shows every section, under this title; for a page that would otherwise have a "More" right above the one in the bar.
 * [tight]: rather stand closer together than put the last ones under More.
 */
@Composable
fun <T> OverflowTabs(
    items: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier, counts: Map<T, Int> = emptyMap(),
    tabletCap: Int = 5, wideCap: Int = 7, icons: Map<T, androidx.compose.ui.graphics.vector.ImageVector> = emptyMap(), tight: Boolean = false, all: String? = null,
) {
    val moreName = if (all != null) "All" else "More"
    val moreTitle = all ?: "More sections"
    val start = androidx.compose.runtime.saveable.rememberSaveable { mutableListOf<Any?>(value) }
    BackHandler(enabled = value != start[0] && items.any { it.first == start[0] }) { @Suppress("UNCHECKED_CAST") onChange(start[0] as T) }
    val w = screen().screenWidthDp
    if (IS_COMPUTER) return PageTabs(items, value, onChange, modifier, counts)
    val cap = if (w >= 1200) wideCap else if (w >= 600) tabletCap else items.size
    var more by remember { androidx.compose.runtime.mutableStateOf(false) }
    var behind by remember { androidx.compose.runtime.mutableStateOf(emptyList<Pair<T, String>>()) }
    androidx.compose.ui.layout.SubcomposeLayout(modifier.fillMaxWidth()) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gap = 0
        val widths = items.map { (v, label) -> subcompose("m-$label") { TabLabel(label, counts[v]) }.first().measure(loose).width }
        val moreW = subcompose("mm") { TabLabel(moreName, null) }.first().measure(loose).width
        val avail = constraints.maxWidth - 8.dp.roundToPx()
        val count = items.size
        val activeIdx = items.indexOfFirst { it.first == value }
        fun fits(n: Int, withMore: Boolean): Boolean {
            val ws = widths.take(n).toMutableList()
            if (activeIdx >= n && n > 0) ws[n - 1] = widths[activeIdx]
            if (withMore) ws += moreW
            return ws.sum() + gap * (ws.size - 1) <= avail
        }
        // TabLabel leaves 12dp beside a label; TabRow can do with 8dp
        val closer = widths.sumOf { maxOf(it - 8.dp.roundToPx(), (TabMin * 5 / 6).roundToPx()) }
        var n = if (cap >= count && (fits(count, false) || tight && closer <= avail)) count else {
            var k = minOf(cap, count - 1)
            while (k > 1 && !fits(k, true)) k--
            maxOf(1, k)
        }
        n = minOf(n, count)
        val shown = items.take(n).toMutableList()
        if (activeIdx >= n) shown[n - 1] = items[activeIdx]
        val hidden = items.filter { it !in shown }
        val placeables = subcompose("row") {
            GlassTabs<Any?>(shown.map { it.first as Any? to it.second } + (if (hidden.isNotEmpty()) listOf(MORE_TAB to moreName) else emptyList()), value,
                { @Suppress("UNCHECKED_CAST") if (it == MORE_TAB) { behind = if (all != null) items else hidden; more = true } else onChange(it as T) }, Modifier.fillMaxWidth(), counts = counts.mapKeys { it.key as Any? }, stretch = true,
                description = { if (it == MORE_TAB) moreTitle else null })
        }.map { it.measure(constraints.copy(minHeight = 0)) }
        val h = placeables.maxOfOrNull { it.height } ?: 0
        layout(constraints.maxWidth, h) { placeables.forEach { it.placeRelative(0, 0) } }
    }
    if (more && icons.isNotEmpty()) TileSheet("more-tabs", all ?: "More", behind.map { (v, label) -> Tile(label, icons.getValue(v)) { more = false; onChange(v) } }, { more = false })
    else if (more) {
        val at = items.indexOfFirst { it.first == value }
        OptionSheet(moreTitle, items.mapIndexed { i, (v, label) -> "$i" to (if ((counts[v] ?: 0) > 0) "$label  ${counts[v]}" else label) }, "$at", { more = false }) { more = false; onChange(items[it.toInt()].first) }
    }
}

/** Two or three choices side by side in one glass track. When the labels do not fit (large text) it becomes a [SelectField]. On a computer it is as wide as it needs to be. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.ui.layout.SubcomposeLayout(modifier.fillMaxWidth()) { cs ->
        val loose = cs.copy(minWidth = 0, minHeight = 0)
        val need = options.sumOf { (_, l) -> subcompose("m-$l") { TabLabel(l, null) }.first().measure(loose).width }
        val body = subcompose("body") {
            if (need <= cs.maxWidth - 8.dp.roundToPx()) GlassTabs(options, value, onChange, if (IS_COMPUTER) Modifier.width((need.toDp() + 24.dp * options.size).coerceAtMost(cs.maxWidth.toDp())) else Modifier.fillMaxWidth(), stretch = true, radio = true)
            else SelectField(options.mapIndexed { i, o -> "$i" to o.second }, "${options.indexOfFirst { it.first == value }}", { onChange(options[it.toInt()].first) })
        }.map { it.measure(loose) }
        layout(cs.maxWidth, body.maxOf { it.height }) { body.forEach { it.place(0, 0) } }
    }
}
