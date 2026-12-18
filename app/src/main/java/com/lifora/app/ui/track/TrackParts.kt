package com.lifora.app.ui.track

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Dates
import com.lifora.app.model.State
import com.lifora.app.ui.Tips
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** The web's `.page.narrow`: Track pages stay in a readable column on tablets. */
internal val TrackMaxWidth = 720.dp

/** The seven habit and goal colours of the web forms (Track.tsx / Goals.tsx COLORS). */
internal val TRACK_COLORS = listOf("#6fd6ff", "#6be3b0", "#ffc15e", "#ff8fa3", "#b69cff", "#8fbcff", "#f2a0c0")

internal val DAY_NAMES_SHORT = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
internal val DAY_LETTERS = listOf("S", "M", "T", "W", "T", "F", "S")

/** A small coloured dot (area, goal, category). */
@Composable
internal fun Dot(color: Color, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

/** The web's `.cap`: a 13dp muted line. */
@Composable
internal fun Cap(text: String, modifier: Modifier = Modifier, color: Color = Lc.muted, textAlign: TextAlign? = null) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = color, textAlign = textAlign)
}

/**
 * The web's `.stat-card`: one panel split into cells by thin lines. [narrow] columns on phones, [wide] from [wideAt] dp.
 * Each cell is a column the caller fills (label, number, caption).
 */
@Composable
internal fun StatGrid(cells: List<@Composable ColumnScope.() -> Unit>, narrow: Int = 2, wide: Int = 4, wideAt: Int = 768) {
    val cols = if (LocalConfiguration.current.screenWidthDp >= wideAt) wide else narrow
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Lc.panel)) {
        cells.chunked(cols).forEachIndexed { r, row ->
            if (r > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                for (i in 0 until cols) {
                    if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Lc.line))
                    Column(Modifier.weight(1f).padding(horizontal = Space.lg, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.getOrNull(i)?.invoke(this)
                    }
                }
            }
        }
    }
}

/** Label, big number and caption: one cell of a [StatGrid]. */
@Composable
internal fun ColumnScope.StatCell(label: String, value: String, caption: String? = null, captionColor: Color = Lc.muted, small: String? = null) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp), maxLines = 1)
        if (small != null) Text(small, style = MaterialTheme.typography.bodyMedium, color = Lc.muted, modifier = Modifier.padding(start = 2.dp, bottom = 2.dp))
    }
    if (caption != null) Text(caption, style = MaterialTheme.typography.bodySmall, color = captionColor)
}

/** A tip shown inside a card (the web's `Empty compact`): title, text, example and the tip's button. */
@Composable
internal fun CompactTip(key: String, onAction: (() -> Unit)? = null) {
    val tip = Tips.TIPS.getValue(key)
    Column(Modifier.fillMaxWidth().padding(vertical = Space.sm), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(tip.title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Text(tip.text, style = MaterialTheme.typography.bodyMedium, color = Lc.muted, textAlign = TextAlign.Center)
        if (tip.example != null) Text("For example: ${tip.example}", style = MaterialTheme.typography.bodySmall, color = Lc.faint, textAlign = TextAlign.Center)
        if (tip.actionLabel != null && onAction != null) PrimaryButton(tip.actionLabel, onAction)
    }
}

/** A row of 2-4 pills, one selected (the web's `.tabs` for Week | Month | Year). No back-button handling, unlike SubNav. */
@Composable
internal fun <T> PillTabs(items: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        for ((v, label) in items) {
            val on = v == value
            Box(
                Modifier.clip(CircleShape).background(if (on) Lc.panel3 else Color.Transparent)
                    .clickable(role = Role.Tab) { onChange(v) }.semantics { selected = on }
                    .heightIn(min = 40.dp).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Lc.ink else Lc.muted, maxLines = 1) }
        }
    }
}

/** "No area" plus the visible areas (and the current one when hidden): the web's AreaSelect. */
@Composable
internal fun AreaSelectField(state: State, value: String?, onChange: (String?) -> Unit, modifier: Modifier = Modifier) {
    val cur = Areas.areaById(state, value)
    SelectField(
        listOf("" to "No area") + (if (cur?.hidden == true) listOf(cur.id to cur.name) else emptyList()) + Areas.visibleAreas(state).map { it.id to it.name },
        value ?: "", { onChange(it.ifEmpty { null }) }, modifier, label = "Area", placeholder = "No area",
    )
}

private val MONTHS_LONG = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private val MON = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** pages/rangeLabel.ts for a week: "14\u201320 Dec", "28 Dec \u2013 3 Jan" (year only when it is not this year). */
internal fun weekRangeLabel(from: String, to: String): String {
    val (fy, fm, fd) = Dates.parse(from)
    val (ty, tm, td) = Dates.parse(to)
    val thisYear = Dates.clock().year
    if (fd == 1 && fy == ty && fm == tm && td >= 28) return "${MONTHS_LONG[fm - 1]} $fy"
    if (fy == ty && fm == tm) return "$fd\u2013$td ${MON[fm - 1]}${if (fy != thisYear) " $fy" else ""}"
    if (fy == ty && fy == thisYear) return "${Dates.nice(from)} \u2013 ${Dates.nice(to)}"
    return "${Dates.nice(from, true)} \u2013 ${Dates.nice(to, true)}"
}
