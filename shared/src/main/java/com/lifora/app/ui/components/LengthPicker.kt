package com.lifora.app.ui.components

import com.lifora.app.platform.onWheel
import com.lifora.app.platform.screen
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Focus
import com.lifora.app.domain.InputsParse
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** How far round a dial of [w] x [h] the point is: 0..1, clockwise from the top. */
internal fun turnAt(p: Offset, w: Int, h: Int): Float {
    val a = atan2(p.x - w / 2f, h / 2f - p.y) / (2 * PI).toFloat()
    return if (a < 0) a + 1f else a
}

/**
 * The value under the finger on a dial of [count] values. A tap close to a printed number (every [label]) means that number;
 * a drag takes every value on the way.
 */
internal fun dialValue(turn: Float, count: Int, label: Int, tap: Boolean): Int {
    val v = (turn * count).roundToInt() % count
    if (!tap || label == 1) return v
    val near = (v / label.toFloat()).roundToInt() * label
    return if (kotlin.math.abs(near - v) <= 1) near % count else v
}

/**
 * A length of time on the app's clock face: hours and minutes, any whole minute from [least] to [most]. [note] explains the
 * choice ("Ends at 12:20 PM"). [quick] are lengths to set with one tap. [hoursFirst] starts with the hours, like the time of day.
 * The dial has the hours 0 to 11; longer ones are reached with the plus button, which moves by an hour while the hours are chosen.
 */
@Composable
fun LengthDialog(
    title: String, value: Int, onClose: () -> Unit, note: ((Int) -> String?)? = null,
    least: Int = 0, most: Int = Focus.MAX_MIN, quick: List<Int> = emptyList(), hoursFirst: Boolean = false, onPick: (Int) -> Unit,
) {
    GlassDialog(onClose) { LengthPanel(title, value, onClose, note, least, most, quick, hoursFirst, onPick) }
}

/** The inside of [LengthDialog]. */
@Composable
fun LengthPanel(
    title: String, value: Int, onClose: () -> Unit, note: ((Int) -> String?)? = null,
    least: Int = 0, most: Int = Focus.MAX_MIN, quick: List<Int> = emptyList(), hoursFirst: Boolean = false, onPick: (Int) -> Unit,
) {
    var min by rememberSaveable { mutableIntStateOf(value.coerceIn(least, most)) }
    var hours by rememberSaveable { mutableStateOf(hoursFirst) }
    fun set(v: Int) { min = v.coerceIn(least, most) }
    // on a phone held sideways the numbers stand beside the dial, and what still does not fit scrolls
    val cfg = screen()
    // a short screen gets the smaller dial and no quick lengths, so OK is in sight without scrolling
    val low = cfg.screenHeightDp < 640
    val beside = cfg.screenHeightDp < 560 && cfg.screenHeightDp < cfg.screenWidthDp
    val numbers: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Tile("${min / 60}", "hours", hours) { hours = true }
            Text(":", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 10.dp))
            Tile((min % 60).toString().padStart(2, '0'), "minutes", !hours) { hours = false }
        }
    }
    val dial: @Composable () -> Unit = {
        if (hours) Dial(min / 60 % 12, 12, 1, "Hours", low, { h -> set(h * 60 + min % 60) }) { hours = false }
        else Dial(min % 60, 60, 5, "Minutes", low, { m -> set(min / 60 * 60 + m) }) {}
    }
    val steps: @Composable () -> Unit = {
        val by = if (hours) 60 else 1
        val low1 = least.coerceAtLeast(1)
        MinuteSteps(Focus.fmtDuration(min), { set(min - by) }, { set(min + by) }, min - by >= low1, min + by <= most, if (hours) "hour" else "minute")
        note?.invoke(min)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lc.muted) }
    }
    Column(
        Modifier.widthIn(max = if (beside) 520.dp else 340.dp).verticalScroll(rememberScrollState()).padding(Space.lg),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth().semantics { heading() })
        if (beside) Row(horizontalArrangement = Arrangement.spacedBy(Space.xl), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) { numbers(); steps() }
            dial()
        } else {
            numbers()
            dial()
            steps()
        }
        if (!low && quick.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            for (q in quick) LChip(InputsParse.shortDuration(q), q == min, { set(q) })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            GhostButton("Cancel", onClose)
            PrimaryButton("OK", { onPick(min); onClose() }, enabled = min > 0)
        }
    }
}

@Composable
private fun Tile(text: String, unit: String, on: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Box(
            Modifier.size(96.dp, 72.dp).clip(Corners.Box).background(if (on) Lc.pill else Lc.field)
                .clickable(role = Role.RadioButton, onClick = onClick).semantics(mergeDescendants = true) { selected = on; contentDescription = "$text $unit" },
            contentAlignment = Alignment.Center,
        ) { Text(text, style = MaterialTheme.typography.displaySmall, color = if (on) Lc.ink else Lc.muted) }
        Text(unit, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
    }
}

/** A round dial of [count] values with a number at every [label]. Looks like the clock face of [TimeDialog]. */
@Composable
private fun Dial(value: Int, count: Int, label: Int, name: String, small: Boolean, onChange: (Int) -> Unit, onDone: () -> Unit) {
    val c = Lc
    val texts = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyLarge
    val touch = LocalHapticFeedback.current
    val now by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    Canvas(
        Modifier.size(if (small) 200.dp else 244.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.field)
            .onWheel(true) { steps, fine -> change(((now + steps * (if (label == 1 || fine || now % label != 0 && count == 60) 1 else label)) % count + count) % count) }
            .semantics {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..(count - 1).toFloat(), count - 2)
                setProgress { change(it.roundToInt().coerceIn(0, count - 1)); true }
            }
            .pointerInput(count) {
                awaitEachGesture {
                    fun take(p: Offset, tap: Boolean) {
                        val v = dialValue(turnAt(p, size.width, size.height), count, label, tap)
                        if (v != now) { touch.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick); change(v) }
                    }
                    val down = awaitFirstDown(); down.consume()
                    take(down.position, tap = true)
                    var moved = false
                    while (true) {
                        val e = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!moved && (e.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                        if (moved && e.pressed) take(e.position, tap = false)
                        e.consume()
                        if (!e.pressed) { done(); break }
                    }
                }
            },
    ) {
        val r = size.minDimension / 2 - 28.dp.toPx()
        fun at(v: Int): Offset { val a = v * 2 * PI / count; return Offset(center.x + r * sin(a).toFloat(), center.y - r * cos(a).toFloat()) }
        val spot = at(value)
        drawLine(c.accent, center, spot, 2.dp.toPx())
        drawCircle(c.accent, 3.dp.toPx(), center)
        drawCircle(c.accent, 21.dp.toPx(), spot)
        if (value % label != 0) drawCircle(c.onAccent, 2.dp.toPx(), spot)
        for (v in 0 until count step label) {
            val on = v == value
            val p = at(v)
            // the bubble would cover half of a neighbouring number
            if (!on && hypot(p.x - spot.x, p.y - spot.y) < 32.dp.toPx()) continue
            val t = texts.measure(if (count == 60) v.toString().padStart(2, '0') else "$v", style)
            drawText(t, if (on) c.onAccent else c.ink, Offset(p.x - t.size.width / 2f, p.y - t.size.height / 2f))
        }
    }
}
