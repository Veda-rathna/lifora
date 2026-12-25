package com.lifora.app.ui.components

import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.lifora.app.platform.BackHandler
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc

/** Between two labels: half of it belongs to each, so every point of the row is a tab. */
private val GAP = 26.dp
private val HIGH = 40.dp
private const val MORE = "More"

/**
 * The sections of a page on a computer: plain words on one line that starts exactly under the page's title, with a line under the open one. A phone
 * shows them as a glass track ([OverflowTabs]). What does not fit in a small window is in a menu at the end. Going back returns to the section the page
 * opened on.
 */
@Composable
internal fun <T> PageTabs(items: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier, counts: Map<T, Int> = emptyMap()) {
    val c = Lc
    val start = rememberSaveable { mutableListOf<Any?>(value) }
    BackHandler(enabled = value != start[0] && items.any { it.first == start[0] }) { @Suppress("UNCHECKED_CAST") onChange(start[0] as T) }
    val style = MaterialTheme.typography.labelLarge
    val small = MaterialTheme.typography.labelSmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var open by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val widths = remember(items, counts, density, style) {
            with(density) { items.map { (v, l) -> measurer.measure(l, style).size.width.toDp() + ((counts[v] ?: 0).takeIf { it > 0 }?.let { measurer.measure("$it", small).size.width.toDp() + 6.dp } ?: 0.dp) } }
        }
        val more = remember(density, style) { with(density) { measurer.measure(MORE, style).size.width.toDp() } } + 20.dp
        val at = items.indexOfFirst { it.first == value }.coerceAtLeast(0)
        fun row(n: Int): List<Int> = if (at < n) (0 until n).toList() else (0 until n - 1) + at
        fun wide(shown: List<Int>) = shown.fold(0.dp) { a, i -> a + widths[i] + GAP } - GAP
        var n = items.size
        if (wide(row(n)) > maxWidth) { n--; while (n > 1 && wide(row(n)) + GAP + more > maxWidth) n-- }
        val shown = row(n)
        val hidden = items.indices - shown.toSet()
        if (hidden.isEmpty() && open) androidx.compose.runtime.SideEffect { open = false }

        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(c.line))
        val spring = move(spring<androidx.compose.ui.unit.Dp>(dampingRatio = .9f, stiffness = 520f))
        val x = animateDpAsState(shown.takeWhile { it != at }.fold(0.dp) { a, i -> a + widths[i] + GAP }, spring, label = "tab place")
        val w = animateDpAsState(widths[at], spring, label = "tab width")
        // each tab reaches half a gap to both sides; the first word still stands on the page's left line
        Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).offset(x = -GAP / 2)) {
            for (i in shown) {
                val (v, label) = items[i]
                Tab(label, widths[i] + GAP, i == at, count = counts[v] ?: 0) { onChange(v) }
            }
            if (hidden.isNotEmpty()) Box {
                Tab(MORE, more + GAP, false, menu = true) { open = true }
                DropdownMenu(open, { open = false }, containerColor = c.sheet, shape = Corners.Box, border = androidx.compose.foundation.BorderStroke(1.dp, c.line2)) {
                    for (i in hidden) DropdownMenuItem({ Text(items[i].second, style = MaterialTheme.typography.bodyMedium) }, { open = false; onChange(items[i].first) }, Modifier.height(36.dp).padding(horizontal = 6.dp).clip(Corners.Pill),
                        trailingIcon = (counts[items[i].first] ?: 0).takeIf { it > 0 }?.let { n -> { Text("$n", style = small, color = c.quiet) } })
                }
            }
        }
        // read only while drawing, so the page is not put together again for each step of the way
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp).drawBehind { drawRoundRect(c.ink, Offset(x.value.toPx(), 0f), Size(w.value.toPx(), size.height), CornerRadius(1.dp.toPx())) })
    }
}

@Composable
private fun Tab(label: String, width: androidx.compose.ui.unit.Dp, on: Boolean, count: Int = 0, menu: Boolean = false, onClick: () -> Unit) {
    val c = Lc
    val mouse = remember { MutableInteractionSource() }
    val over by mouse.collectIsHoveredAsState()
    val ink by animateColorAsState(if (on || over) c.ink else c.muted, label = "tab")
    Box(
        Modifier.width(width).height(HIGH).hoverable(mouse).padding(start = 3.dp, end = 3.dp, bottom = 6.dp).clip(Corners.Pill)
            .background(if (over && !on) c.pill.copy(alpha = c.pill.alpha * .45f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = on; if (menu) contentDescription = "More sections" },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (menu) 2.dp else 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, softWrap = false)
            if (count > 0) Text("$count", style = MaterialTheme.typography.labelSmall, color = c.quiet, maxLines = 1, softWrap = false)
            if (menu) Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(18.dp), tint = ink)
        }
    }
}
