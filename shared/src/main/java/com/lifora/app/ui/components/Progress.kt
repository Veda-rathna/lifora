package com.lifora.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.theme.Lc

/** Thin rounded bar (web Progress). [value] 0..1 (clamped). */
@Composable
fun ProgressBar(value: Float, color: Color = Lc.accent, modifier: Modifier = Modifier, height: Dp = 8.dp, description: String? = null) {
    val v = value.coerceIn(0f, 1f)
    Box(
        modifier.fillMaxWidth().height(height).clip(CircleShape).background(Lc.panel3)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f); if (description != null) contentDescription = description },
    ) { if (v > 0f) Box(Modifier.fillMaxHeight().widthIn(min = height).fillMaxWidth(v).clip(CircleShape).background(color)) }
}

/** Ring (savings rate, budgets). [value] 0..1; [label] shows in the middle and is read by TalkBack. */
@Composable
fun RingProgress(value: Float, label: String, modifier: Modifier = Modifier, size: Dp = 84.dp, stroke: Dp = 9.dp, color: Color = Lc.accent, description: String? = null) {
    val v = value.coerceIn(0f, 1f)
    Box(modifier.size(size).semantics(mergeDescendants = true) { progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f); contentDescription = description ?: label }, contentAlignment = Alignment.Center) {
        val track = Lc.panel3
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val d = this.size.minDimension - s
            val tl = Offset(s / 2, s / 2)
            drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(s))
            if (v > 0f) drawArc(color, -90f, 360f * v, false, tl, Size(d, d), style = Stroke(s, cap = StrokeCap.Round))
        }
        // large words get smaller to stay inside the ring
        val small = MaterialTheme.typography.labelMedium
        Text(
            label, style = small, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.padding(horizontal = stroke + 2.dp),
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = small.fontSize * .4f, maxFontSize = small.fontSize),
        )
    }
}

/** Tone colour for a savings rate like the web: >= 20% ok, >= 0 warn, below 0 bad. */
@Composable
fun rateColor(rate: Float): Color = if (rate >= 0.2f) Lc.ok else if (rate >= 0f) Lc.warn else Lc.bad

/** A small line without axes. */
@Composable
fun Sparkline(values: List<Float>, modifier: Modifier = Modifier, color: Color = Lc.accent, height: Dp = 40.dp, description: String? = null) {
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description ?: "Trend chart" }) {
        if (values.size < 2) return@Canvas
        val lo = values.min(); val hi = values.max(); val span = (hi - lo).takeIf { it > 0f } ?: 1f
        val pad = 3.dp.toPx()
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = pad + (size.width - 2 * pad) * i / (values.size - 1)
            val y = size.height - pad - (size.height - 2 * pad) * ((v - lo) / span)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * Vertical bars from [values] (>= 0). With [labels] they show under the bars; when there are many
 * (a month of days) only the first, middle and last are shown, like the web's "Spending by day".
 * [second] draws a second bar per column (Cash flow: income [values] and spending [second]).
 */
@Composable
fun BarChart(
    values: List<Float>, modifier: Modifier = Modifier, labels: List<String> = emptyList(), second: List<Float>? = null,
    color: Color = Lc.ok, secondColor: Color = Lc.bad, height: Dp = 120.dp, description: String = "Bar chart",
) {
    val line = Lc.line; val line2 = Lc.line2
    val maxV = maxOf(values.maxOrNull() ?: 0f, second?.maxOrNull() ?: 0f, 1f)
    FixedWords { Column(modifier.fillMaxWidth().semantics { contentDescription = description }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            // in a wide card a few bars stay bars, not blocks
            val gap = (slot * (if (n > 12) 0.2f else 0.3f)).coerceAtLeast(if (IS_COMPUTER) maxOf(1f, slot - 44.dp.toPx()) else 1f)
            val bw = slot - gap
            val mini = 2.dp.toPx()
            drawRect(line, Offset(0f, size.height - 1f), Size(size.width, 1f))
            values.forEachIndexed { i, v ->
                val x0 = i * slot + gap / 2
                if (second == null) {
                    val h = if (v > 0f) (v / maxV * size.height).coerceAtLeast(mini) else 1.dp.toPx()
                    drawRoundRect(if (v > 0f) color else line2, Offset(x0, size.height - h), Size(bw, h), CornerRadius(minOf(3.dp.toPx(), bw / 2)))
                } else {
                    val w = bw / 2 - 1f
                    val h1 = (v / maxV * size.height).let { if (v > 0f) it.coerceAtLeast(mini) else 0f }
                    val v2 = second.getOrElse(i) { 0f }
                    val h2 = (v2 / maxV * size.height).let { if (v2 > 0f) it.coerceAtLeast(mini) else 0f }
                    drawRoundRect(color, Offset(x0, size.height - h1), Size(w, h1), CornerRadius(minOf(3.dp.toPx(), w / 2)))
                    drawRoundRect(secondColor, Offset(x0 + w + 2f, size.height - h2), Size(w, h2), CornerRadius(minOf(3.dp.toPx(), w / 2)))
                }
            }
        }
        if (labels.isNotEmpty()) {
            if (labels.size <= (if (IS_COMPUTER) 14 else 8)) Row(Modifier.fillMaxWidth()) { for (l in labels) Text(l, maxLines = if (IS_COMPUTER) 1 else Int.MAX_VALUE, style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
            else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(labels.first(), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                Text(labels[(labels.size - 1) / 2], style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                Text(labels.last(), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        }
    } }
}

/** The legend of a chart: its dots stand in one line and go on in a second when the words are large. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun Legend(modifier: Modifier = Modifier, dots: @Composable () -> Unit) =
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(com.lifora.app.ui.theme.Space.lg), verticalArrangement = Arrangement.spacedBy(2.dp)) { dots() }

/** A legend dot with a word (Income / Spending under Cash flow). */
@Composable
fun LegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(text, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
    }
}

/** One day in the habit heatmap. [level] 0..4 (see web habits.ts heatmap). */
data class HeatCell(val date: String, val level: Int, val ratio: Float = 0f, val planned: Boolean = true, val future: Boolean = false, val today: Boolean = false)

/** How much was done on a day, 0 to 4, as more or less of [tint]: the main colour, or one habit's own. */
@Composable
internal fun heatColor(level: Int, tint: Color = Lc.accent): Color = when (level) { 0 -> Lc.panel3; 1 -> tint.copy(alpha = .28f); 2 -> tint.copy(alpha = .5f); 3 -> tint.copy(alpha = .75f); else -> tint }

/**
 * Habit heatmap: [columns] are weeks (Monday first, 7 cells each, null leaves a gap). Day letters M . W . F . S on the left,
 * a month name above the week in which the month begins. Cell size follows the available width, shared by [fit] columns.
 */
@Composable
fun HeatmapGrid(columns: List<List<HeatCell?>>, modifier: Modifier = Modifier, description: String = "Habit heatmap", tint: Color = Lc.accent, fit: Int = columns.size) = FixedWords(1.1f) {
    BoxWithConstraints(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        val dayCol = 16.dp
        val gap = 3.dp
        val n = fit.coerceAtLeast(1)
        val cell = ((maxWidth - dayCol - gap * n) / n).coerceIn(8.dp, 26.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Column(Modifier.width(dayCol).padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
                for (l in listOf("M", "", "W", "", "F", "", "S")) Box(Modifier.height(cell), contentAlignment = Alignment.CenterStart) { Text(l, style = MaterialTheme.typography.labelSmall, color = Lc.faint, maxLines = 1, softWrap = false, modifier = Modifier.wrapContentHeight(unbounded = true)) }
            }
            columns.forEach { col ->
                Column(Modifier.width(cell), verticalArrangement = Arrangement.spacedBy(gap)) {
                    val first = col.firstOrNull { it?.date?.endsWith("-01") == true }
                    Box(Modifier.height(15.dp)) { if (first != null) Text(Dates.nice(first.date).split(' ').getOrElse(1) { "" }, style = MaterialTheme.typography.labelSmall, color = Lc.faint, maxLines = 1, softWrap = false, modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true)) }
                    for (c in col) {
                        if (c == null) { Spacer(Modifier.size(cell)); continue }
                        val base = heatColor(c.level, tint)
                        Box(
                            Modifier.size(cell).clip(RoundedCornerShape(3.dp)).background(if (c.future) Lc.panel2.copy(alpha = .5f) else if (!c.planned) Lc.panel2 else base)
                                .then(if (c.today) Modifier.border(1.5.dp, Lc.ink, RoundedCornerShape(3.dp)) else if (c.future && c.planned) Modifier.border(1.dp, heatColor(2, tint), RoundedCornerShape(3.dp)) else Modifier)
                                .clearAndSetSemantics { },
                        )
                    }
                }
            }
        }
    }
}
