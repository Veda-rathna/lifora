package com.lifora.app.ui.components

import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.pressRow

/**
 * The cards a wide window shows under a page's own list, where a phone and a small window have no room: what comes next and what happened.
 * They are never drawn on a phone.
 */
fun hasRoom(columns: Int): Boolean = IS_COMPUTER && columns > 1

/** The wall of such cards, under the page's list. */
@Composable
fun RoomWall(columns: Int, cards: List<@Composable () -> Unit>) {
    if (cards.isNotEmpty()) CardWall(cards, columns, Modifier.padding(top = Space.xs))
}

/** A titled card, with one short fact on the right of the title. */
@Composable
fun RoomCard(title: String, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    LCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = Space.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1)
        }
        content()
    }
}

/** A card with bars. [note] stands at the title until the mouse is over a bar; then the bar's own words from [tips] do. */
@Composable
fun BarsCard(title: String, note: String, values: List<Double>, labels: List<String>, tips: List<String>, height: Dp = 130.dp) {
    var over by remember { mutableStateOf<Int?>(null) }
    RoomCard(title, over?.let { tips.getOrNull(it) } ?: note) {
        Box(Modifier.fillMaxWidth().pointerInput(values.size) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    val x = e.changes.firstOrNull()?.position?.x ?: continue
                    over = if (e.type == PointerEventType.Exit || values.isEmpty()) null else (x / size.width * values.size).toInt().coerceIn(values.indices)
                }
            }
        }) { BarChart(values.map { it.toFloat() }, labels = labels, color = lerp(Lc.panel2, Lc.accent, 0.55f), height = height, description = "$title: " + tips.joinToString()) }
    }
}

/** One line of a [RoomCard]: a name with a small line under it, and an amount. */
@Composable
fun RoomLine(title: String, sub: String?, amount: String?, amountColor: Color = Color.Unspecified, subColor: Color = Color.Unspecified, trailing: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.pressRow(Modifier.clickable(role = Role.Button, onClick = onClick)) else Modifier).heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = if (subColor == Color.Unspecified) Lc.muted else subColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (amount != null) Text(amount, style = MaterialTheme.typography.titleSmall, color = if (amountColor == Color.Unspecified) Lc.ink else amountColor, maxLines = 1, softWrap = false)
        trailing?.invoke()
    }
}

/** "Dec" of "2026-12". */
fun monthName(key: String): String = Dates.short("$key-01").substringAfter(' ')
