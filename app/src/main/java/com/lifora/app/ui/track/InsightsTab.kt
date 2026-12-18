package com.lifora.app.ui.track

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.Balance
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Insights
import com.lifora.app.domain.JsCompat
import com.lifora.app.domain.JsNumber
import com.lifora.app.model.State
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.tasks.rememberFileSaver
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val KINDS = listOf("week" to "Week", "month" to "Month", "year" to "Year")

internal fun hoursText(min: Int): String =
    if (min >= 600) "${JsCompat.round(min / 60.0)} h" else if (min >= 60) "${JsNumber.toString(JsCompat.round(min / 6.0) / 10.0)} h" else "$min min"

private fun pc(x: Double) = "${JsCompat.round(x * 100)}%"

/** "+3 vs before", "Same as before"; blank when there is nothing to compare. */
private fun deltaText(n: Double?, unit: String = ""): String = when {
    n == null -> ""
    n == 0.0 -> "Same as before"
    else -> "${if (n > 0) "+" else "-"}${JsNumber.toString(Math.abs(n))}$unit vs before"
}

/** Insights sub-tab (Insights.tsx): a week, month or year with the change from the period before. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InsightsView(state: State, app: AppController, onBalance: () -> Unit) {
    val ref = Dates.today()
    var kind by rememberSaveable { mutableStateOf("week") }
    var offset by rememberSaveable { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    val save = rememberFileSaver("application/pdf")
    val range = Insights.periodRange(kind, ref, offset)
    val prev = Insights.prevRange(kind, ref, offset)
    val cur = remember(state, range.from, range.to, ref) { Insights.insights(state, range.from, range.to, ref) }
    val before = remember(state, prev.from, prev.to, ref) { Insights.insights(state, prev.from, prev.to, ref) }
    val d = Insights.compare(cur, before)
    val bal = remember(state, ref) { Balance.areaBalance(state, ref).filter { it.score != null }.sortedBy { it.score } }
    val t = cur.tasks
    val quiet = t.done == 0 && cur.focusMin == 0 && cur.habits.planned == 0 && cur.routines.planned == 0 && t.postponed == 0
    val est = cur.estimates
    val hasTrend = cur.trend.any { it.done > 0 || it.habitRate > 0 }
    val cmp = before.tasks.done > 0 || before.focusMin > 0 || before.habits.planned > 0

    fun download() {
        if (kind == "week" || busy) return
        busy = true
        val key = range.from.take(if (kind == "month") 7 else 4)
        app.scope.launch {
            try {
                val bytes = withContext(Dispatchers.Default) { InsightsPdf.build(state, kind, key, ref) }
                save("lifora-review-$key.pdf", bytes)
            } catch (e: Exception) { app.toast("Could not make the PDF. Try again.") }
            busy = false
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
            PillTabs(KINDS, kind, { kind = it; offset = 0 })
            Row(Modifier.weight(1f).widthMin(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton({ offset-- }) { Icon(Icons.Outlined.ChevronLeft, "Previous $kind") }
                Text(range.label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall)
                IconButton({ offset++ }, enabled = offset < 0) { Icon(Icons.Outlined.ChevronRight, "Next $kind") }
            }
        }
        if (kind != "week") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            SecondaryButton(if (busy) "Making PDF" else "Download PDF", { download() }, enabled = !busy, icon = Icons.Outlined.Download)
        }

        StatGrid(
            listOf(
                { StatCell("Tasks done", "${t.done}", deltaText(if (cmp) d.done.toDouble() else null)) },
                { StatCell("On time", if (t.done > 0) pc(t.onTime.toDouble() / t.done) else "No data", deltaText(if (cmp && t.done > 0 && before.tasks.done > 0) d.onTimePct.toDouble() else null, " pts")) },
                { StatCell("Postponed", "${t.postponed}", deltaText(if (cmp) d.postponed.toDouble() else null)) },
                { StatCell("Habit consistency", if (cur.habits.planned > 0) pc(cur.habits.rate) else "No data", deltaText(if (cmp && cur.habits.planned > 0 && before.habits.planned > 0) d.habitPct.toDouble() else null, " pts")) },
                { StatCell("Goals reached", "${cur.goals.reached}", deltaText(if (cmp) d.goalsReached.toDouble() else null)) },
                { StatCell("Focus time", hoursText(cur.focusMin), deltaText(if (cmp && (cur.focusMin != 0 || before.focusMin != 0)) JsCompat.round(d.focusMin / 6.0) / 10.0 else null, " h")) },
            ),
            narrow = 2, wide = 3, wideAt = 700,
        )
        if (quiet) Text("Nothing recorded for this period yet.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)

        InsCard("Time by area") {
            if (cur.timeByArea.isEmpty()) Muted("No focus time or timed tasks in this period.")
            else {
                val maxArea = maxOf(1, cur.timeByArea.maxOf { it.minutes })
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (r in cur.timeByArea) BarRow(r.name, hoursText(r.minutes), r.minutes.toFloat() / maxArea, parseHexColor(r.color))
                }
            }
        }
        InsCard("Trend") {
            if (!hasTrend) Muted("Nothing to chart in this period.")
            else {
                TrendChart(cur.trend)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendLine(Lc.accent, 2.dp, "Tasks done")
                    LegendLine(Lc.faint, 1.5.dp, "Habit rate")
                }
            }
        }
        InsCard("Routines") {
            if (cur.routines.planned == 0 && cur.habits.planned == 0) Muted("No repeating tasks or habits in this period.")
            else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((name, v) in listOf("Repeating tasks" to cur.routines, "Habits" to cur.habits)) if (v.planned > 0) BarRow(name, "${pc(v.rate)} (${v.done} of ${v.planned})", v.rate.toFloat(), Lc.accent)
            }
        }
        InsCard("Estimates") {
            if (est.count >= 5) Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    append("You take about "); pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)); append("${JsNumber.toString(est.ratio)}x"); pop()
                    append(" your estimate (from ${est.count} tasks).")
                }, style = MaterialTheme.typography.bodyMedium,
            ) else Muted("Not enough timed tasks yet to compare estimates (${est.count} so far, 5 needed).")
        }
        InsCard("Most postponed") {
            if (cur.mostPostponed.isEmpty()) Muted("Nothing was postponed in this period.")
            else Column {
                for (m in cur.mostPostponed) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Text(m.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${m.count}x", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                    GhostButton("Open", { if (state.tasks.any { it.id == m.taskId }) editId = m.taskId })
                }
            }
        }
        InsCard("Life balance") {
            if (bal.isEmpty()) Muted("No life areas with anything planned yet.")
            else Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                for (b in bal) Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Dot(parseHexColor(b.color))
                        Text(b.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.width(80.dp)) { ProgressBar((b.score ?: 0) / 100f, parseHexColor(b.color)) }
                    Text("${b.score}", Modifier.width(30.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
            GhostButton("Open Balance", onBalance)
        }
    }
    state.tasks.find { it.id == editId }?.let { TaskForm(it, { editId = null }) }
}

private fun Modifier.widthMin() = this.then(Modifier.width(androidx.compose.ui.unit.Dp.Unspecified.let { 240.dp }))

@Composable
private fun InsCard(title: String, content: @Composable () -> Unit) {
    LCard(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 10.dp))
        content()
    }
}

@Composable
private fun Muted(t: String) = Text(t, style = MaterialTheme.typography.bodyMedium, color = Lc.muted)

@Composable
private fun BarRow(name: String, value: String, frac: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        }
        ProgressBar(frac, color)
    }
}

@Composable
private fun LegendLine(color: Color, h: androidx.compose.ui.unit.Dp, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.width(14.dp).height(h).background(color))
        Text(text, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
    }
}

/** Tasks done (line with dots, own scale) and habit rate (thin line, 0 to 100%) over the period. */
@Composable
private fun TrendChart(points: List<Insights.TrendPoint>) {
    val measurer = rememberTextMeasurer()
    val axis = TextStyle(color = Lc.muted, fontSize = 12.sp)
    val accent = Lc.accent
    val faint = Lc.faint
    val grid = Lc.line
    val maxDone = maxOf(1, points.maxOf { it.done })
    Canvas(Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = "Tasks done and habit rate over the period" }) {
        val h = size.height; val w = size.width
        val l = 26.dp.toPx(); val r = 10.dp.toPx(); val b = 22.dp.toPx(); val tp = 10.dp.toPx()
        fun x(i: Int) = if (points.size == 1) l + (w - l - r) / 2 else l + i * (w - l - r - 8.dp.toPx()) / (points.size - 1) + 4.dp.toPx()
        fun yD(v: Float) = tp + (1 - v / maxDone) * (h - tp - b)
        fun yH(v: Float) = tp + (1 - v) * (h - tp - b)
        drawLine(grid, Offset(l, yD(0f)), Offset(w - r, yD(0f)), 1.dp.toPx())
        drawLine(grid, Offset(l, yD(maxDone.toFloat())), Offset(w - r, yD(maxDone.toFloat())), 1.dp.toPx())
        fun label(s: String, cx: Float, cy: Float, right: Boolean) {
            val m = measurer.measure(s, axis)
            drawText(m, topLeft = Offset(if (right) cx - m.size.width else cx - m.size.width / 2f, cy - m.size.height / 2f))
        }
        label("$maxDone", l - 6.dp.toPx(), yD(maxDone.toFloat()), true)
        label("0", l - 6.dp.toPx(), yD(0f), true)
        fun line(f: (Insights.TrendPoint) -> Float): Path = Path().also { p -> points.forEachIndexed { i, pt -> if (i == 0) p.moveTo(x(i), f(pt)) else p.lineTo(x(i), f(pt)) } }
        drawPath(line { yH(it.habitRate.toFloat()) }, faint.copy(alpha = .8f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(line { yD(it.done.toFloat()) }, accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        points.forEachIndexed { i, p -> drawCircle(accent, 3.dp.toPx(), Offset(x(i), yD(p.done.toFloat()))) }
        val step = Math.ceil(points.size / maxOf(2.0, Math.floor((w - l) / 56.dp.toPx().toDouble()))).toInt().coerceAtLeast(1)
        points.forEachIndexed { i, p -> if (i % step == 0) label(p.label, x(i), h - 8.dp.toPx(), false) }
    }
}
