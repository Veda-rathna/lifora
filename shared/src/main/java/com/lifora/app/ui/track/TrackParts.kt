package com.lifora.app.ui.track

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Dates
import com.lifora.app.model.State
import com.lifora.app.platform.pageWidth
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.theme.Lc

/** The web's `.page.narrow`: Track pages stay in a readable column on tablets. */
internal val TrackMaxWidth = pageWidth(720.dp)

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
