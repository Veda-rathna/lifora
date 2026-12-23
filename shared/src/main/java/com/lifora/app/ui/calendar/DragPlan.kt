package com.lifora.app.ui.calendar

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.resizeCursor
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.theme.Inter
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.glassRim
import kotlin.math.abs

/** The time being picked on the grid, minutes from midnight. */
internal data class Plan(val date: String, val start: Int, val end: Int) {
    val length get() = end - start
    val times get() = "${CalendarRules.labelTime(start)} – ${CalendarRules.labelTime(end)}"
}

/**
 * Picks a time for a new task by dragging over the empty hours of a day. A mouse drags at once; a finger holds first, so a plain swipe still scrolls.
 * The picked time stays on the grid: its two edges change the length, its middle moves it, until it is added or left.
 */
@Stable
internal class Planner(private val scroll: ScrollState) {
    enum class Part { TOP, BOTTOM, ALL }

    var plan by mutableStateOf<Plan?>(null)
        private set
    var dragging by mutableStateOf(false)
        private set
    /** -1 or 1 while the pointer is held at the upper or lower end of the visible hours: they move along. */
    var edge by mutableIntStateOf(0)
        private set

    // the grid as it is drawn now
    var from = 0
    var to = 24 * 60
    var pxPerMin = 1f
    var viewport = 0f
    var edgeZone = 0f

    private var part = Part.BOTTOM
    private var anchor = 0
    /** how far (minutes) the pointer is from the edge it holds */
    private var grab = 0f
    private var length = 0
    private var moved = false
    /** the pointer, measured from the top of the visible hours */
    private var pointerY = 0f

    private fun minute(y: Float) = from + y / pxPerMin
    fun y(minute: Int) = (minute - from) * pxPerMin

    /** A new time from [y] pixels down the day; half an hour is shown until the pointer moves. */
    fun begin(date: String, y: Float) {
        anchor = CalLayout.clamp(CalLayout.snap(minute(y).toDouble()), from, to)
        part = Part.BOTTOM; grab = 0f
        val r = CalLayout.dragRange(anchor, anchor + 30f, from, to)
        plan = Plan(date, r.first, r.last)
        hold(y)
    }

    /** Takes hold of an edge, or of the whole, of the time that is there. */
    fun take(p: Part, y: Float) {
        val now = plan ?: return
        part = p
        anchor = if (p == Part.TOP) now.end else now.start
        length = now.length
        grab = (if (p == Part.BOTTOM) now.end else now.start) - minute(y)
        hold(y)
    }

    private fun hold(y: Float) { pointerY = y - scroll.value; moved = false; edge = 0; dragging = true }

    fun drag(y: Float) {
        moved = true
        pointerY = y - scroll.value
        edge = if (pointerY < edgeZone && scroll.value > 0) -1 else if (pointerY > viewport - edgeZone && scroll.value < scroll.maxValue) 1 else 0
        follow()
    }

    private fun follow() {
        val now = plan ?: return
        val at = minute(pointerY + scroll.value) + grab
        val r = if (part == Part.ALL) CalLayout.moveRange(at, length, from, to) else CalLayout.dragRange(anchor, at, from, to)
        plan = now.copy(start = r.first, end = r.last)
    }

    /** Held without moving: an hour from there, as a tap gives. */
    fun release(fresh: Boolean) {
        if (fresh && !moved) plan = plan?.let { p -> CalLayout.moveRange(p.start.toFloat(), 60, from, to).let { p.copy(start = it.first, end = it.last) } }
        dragging = false; edge = 0
    }

    fun clear() { plan = null; dragging = false; edge = 0 }

    /** Which part of the picked time is at [y] of [date]; the edges reach [reach] pixels outside it. */
    fun partAt(date: String, y: Float, reach: Float): Part? {
        val p = plan?.takeIf { it.date == date } ?: return null
        val top = y(p.start); val bottom = y(p.end)
        val inside = minOf(reach, (bottom - top) / 4)
        return when {
            y < top - reach || y > bottom + reach -> null
            y < top + inside -> Part.TOP
            y > bottom - inside -> Part.BOTTOM
            else -> Part.ALL
        }
    }

    suspend fun rollAlong(pxPerSecond: Float) {
        var last = 0L
        while (edge != 0) withFrameNanos { it }.let { t ->
            if (last != 0L) scroll.scrollBy(edge * pxPerSecond * (t - last).coerceAtMost(50_000_000) / 1e9f)
            last = t
            follow()
            if (edge < 0 && scroll.value == 0 || edge > 0 && scroll.value == scroll.maxValue) edge = 0
        }
    }

    /** Brings the picked time into view above the [covered] pixels at the bottom. */
    suspend fun show(covered: Float, gap: Float) {
        val p = plan ?: return
        val low = y(p.end) + gap - (viewport - covered)
        if (low > scroll.value) scroll.animateScrollTo(minOf(low, maxOf(0f, y(p.start) - gap)).toInt())
    }
}

@Composable
internal fun rememberPlanner(scroll: ScrollState, days: List<String>): Planner {
    val planner = remember(scroll) { Planner(scroll) }
    LaunchedEffect(days) { planner.clear() }
    return planner
}

/** All presses on one day's column: a tap, a new drag, and changing the time that is picked. Blocks of events keep their own taps. */
internal suspend fun PointerInputScope.planGestures(date: String, planner: Planner, onTap: (y: Float) -> Unit, onAdd: () -> Unit, tick: (began: Boolean) -> Unit) {
    suspend fun AwaitPointerEventScope.dragOn(id: PointerId, fresh: Boolean) {
        try {
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: break
                if (!c.pressed) { c.consume(); break }
                if (c.position != c.previousPosition) {
                    val before = planner.plan
                    planner.drag(c.position.y)
                    if (planner.plan != before) tick(false)
                }
                c.consume()
            }
        } finally { planner.release(fresh) }
    }
    awaitEachGesture {
        val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val mouse = first.type == PointerType.Mouse
        if (mouse && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
        val y = first.position.y
        val slop = if (mouse) 4.dp.toPx() else viewConfiguration.touchSlop

        // on the picked time: its edges and its middle, before the events under it get the press
        val part = planner.partAt(date, y, (if (mouse) 8.dp else 22.dp).toPx())
        if (part != null) {
            first.consume()
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: return@awaitEachGesture
                c.consume()
                if (!c.pressed) { if (part == Planner.Part.ALL) onAdd(); return@awaitEachGesture }
                if (abs(c.position.y - y) > slop) break
            }
            planner.take(part, y)
            dragOn(first.id, false)
            return@awaitEachGesture
        }

        // the same press once more, after the events had their chance
        val down = awaitPointerEvent(PointerEventPass.Main).changes.firstOrNull { it.id == first.id } ?: return@awaitEachGesture
        if (down.isConsumed) return@awaitEachGesture
        down.consume()
        fun tapped() { if (planner.plan != null) planner.clear() else onTap(y) }
        if (mouse) {
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: return@awaitEachGesture
                c.consume()
                if (!c.pressed) { tapped(); return@awaitEachGesture }
                if ((c.position - first.position).getDistance() > slop) break
            }
        } else {
            try {
                val up = withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() } ?: return@awaitEachGesture
                up.consume(); tapped()
                return@awaitEachGesture
            } catch (_: PointerEventTimeoutCancellationException) { }
        }
        planner.begin(date, y)
        tick(true)
        dragOn(first.id, true)
    }
}

/** The picked time on its day, with a handle on each edge. */
@Composable
internal fun PlanBlock(plan: Plan, planner: Planner, ppm: Float, tight: Boolean, modifier: Modifier = Modifier) {
    val h = (plan.length * ppm).dp
    val shape = RoundedCornerShape(8.dp)
    val small = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 15.sp)
    Box(modifier.offset(y = ((plan.start - planner.from) * ppm).dp).padding(horizontal = 2.dp).fillMaxWidth().height(h).semantics { contentDescription = "New task, ${plan.times}" }) {
        Box(Modifier.fillMaxSize().clip(shape).background(lerp(Lc.panel2, Lc.ink, .2f)).border(1.5.dp, Lc.ink, shape).padding(horizontal = if (tight) 6.dp else 8.dp, vertical = if (h < 34.dp) 0.dp else 5.dp),
            contentAlignment = if (h < 34.dp) Alignment.CenterStart else Alignment.TopStart) {
            if (h < 34.dp) Text(if (tight) CalLayout.lengthLabel(plan.length) else "${plan.times} · ${CalLayout.lengthLabel(plan.length)}", style = small, color = Lc.ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            else Column {
                Text("New task", style = small.copy(fontWeight = FontWeight.SemiBold), color = Lc.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (tight) CalLayout.lengthLabel(plan.length) else "${plan.times} · ${CalLayout.lengthLabel(plan.length)}", style = small, color = Lc.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        for (at in listOf(Alignment.TopCenter, Alignment.BottomCenter)) {
            val y: Dp = if (at == Alignment.TopCenter) (-8).dp else 8.dp
            Box(Modifier.align(at).offset(y = y).fillMaxWidth().height(16.dp).resizeCursor(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(28.dp, 8.dp).clip(CircleShape).background(Lc.panel).padding(1.5.dp).clip(CircleShape).background(Lc.ink))
            }
        }
    }
}

/** What was picked, in words, with the way on. It floats over the lower end of the hours. */
@Composable
internal fun PlanBar(plan: Plan, onClose: () -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(26.dp)
    val focus = remember { FocusRequester() }
    // on a computer Enter goes on
    if (IS_COMPUTER) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier.padding(Space.sm).widthIn(max = 420.dp).fillMaxWidth().clip(shape).background(Lc.panel2).border(.8.dp, glassRim(Lc), shape).padding(start = 18.dp, end = Space.sm, top = Space.sm, bottom = Space.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Column(Modifier.weight(1f)) {
            Text(plan.times, style = MaterialTheme.typography.titleSmall, color = Lc.ink, maxLines = 2)
            Text("${Dates.nice(plan.date)} · ${CalLayout.lengthLabel(plan.length)}", style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 2)
        }
        GlassIconButton(Icons.Outlined.Close, "Leave this time", onClose)
        PrimaryButton("Add task", onAdd, Modifier.focusRequester(focus))
    }
}

/** The room [PlanBar] takes at the bottom of the hours. */
internal val PLAN_BAR = 84.dp
