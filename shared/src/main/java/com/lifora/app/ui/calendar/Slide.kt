package com.lifora.app.ui.calendar

import com.lifora.app.ui.components.move
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.CalendarRules.CalEvent
import com.lifora.app.platform.onSideWheel
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One screenful of the calendar (a day, a week, a month...) and where it stands: [rel] pages to the right of the current one. */
internal class CalPage(val key: String, val cursor: String, val rel: Float, val days: List<String>, val byDay: Map<String, List<CalEvent>>)

/**
 * The calendar's movement to the side. [pos] says how far the view has moved from the page of the cursor, in pages. Half way to a neighbour that one becomes
 * the current page ([onStep]) and [pos] is counted from there, so the cursor is always the page that is mostly seen and there is no end in either direction.
 */
@Stable
internal class Slide(private val scope: CoroutineScope, private val onStep: (Int) -> Unit, private val onLand: (String) -> Unit) {
    /** A page further away that comes in as if it were the next one. */
    class Far(val cursor: String, val gap: Float)

    var pos by mutableFloatStateOf(0f)
        private set
    var far by mutableStateOf<Far?>(null)
        private set
    /** The neighbour that is partly seen: -1, 1, or 0 when none is. */
    val side by derivedStateOf { sign(pos).toInt() }
    /** True once more is seen of the far page than of the old one. */
    val arriving by derivedStateOf { far?.let { pos / it.gap > .5f } ?: false }

    /** where the movement ends, in pages from the cursor's */
    private var aim = 0f
    /** on its way to [aim] by itself, and not led by a hand */
    private var gliding = false
    private var panning = false
    private var speed = 0f
    private var job: Job? = null
    private var dragged = 0f

    private fun by(delta: Float) {
        pos += delta
        if (far == null) while (abs(pos) > .5f) { val d = sign(pos).toInt(); onStep(d); pos -= d; if (gliding) aim -= d }
    }

    private fun run(to: Float, stiffness: Float) {
        job?.cancel()
        aim = to; gliding = true; panning = false
        job = scope.launch {
            val from = pos
            var done = 0f
            animate(from, to, speed, move(spring(Spring.DampingRatioNoBouncy, stiffness, .0005f))) { v, s -> by(v - from - done); done = v - from; speed = s }
            rest()
        }
    }

    private fun rest() {
        val to = far
        far = null; pos = 0f; aim = 0f; speed = 0f; dragged = 0f; gliding = false; panning = false
        if (to != null) onLand(to.cursor)
    }

    /** Ends any movement where it was going. */
    fun stop() { job?.cancel(); job = null; if (far == null && aim != 0f) repeat(abs(aim).roundToInt()) { onStep(sign(aim).toInt()) }; rest() }

    /** One page on, or more when asked again on the way. */
    fun step(dir: Int) {
        if (far != null) stop()
        run((aim + dir).roundToInt().coerceIn(-MOST, MOST).toFloat(), STEP)
    }

    /** To the page of [cursor], however far, in one calm movement. [gap] is less than a page when the two overlap. */
    fun travel(cursor: String, gap: Float) {
        if (far != null) stop()
        far = Far(cursor, gap)
        run(gap, TRAVEL)
    }

    /** The finger takes hold of the page, also of one that is moving. */
    fun grab() { if (far != null) stop(); job?.cancel(); aim = 0f; speed = 0f; dragged = 0f; gliding = false; panning = false }
    fun drag(pages: Float) { dragged += pages; by(pages) }
    /** Let go at [v] pages a second: on in the direction of a flick, or to the page that a slow drag went to. */
    fun release(v: Float, flick: Float) {
        speed = v
        run(if (abs(v) > flick) (if (v > 0) ceil(pos) else floor(pos)) else lean(.25f), STEP)
    }

    /** Two fingers on a touchpad: there is no letting go, so the page settles when nothing more comes. */
    fun pan(pages: Float) {
        if (!panning) { grab(); panning = true }
        if (dragged * pages < 0) dragged = 0f
        drag(pages)
        job?.cancel()
        job = scope.launch { delay(PAUSE); run(lean(.12f), STEP) }
    }

    /** The neighbour the page was moved towards when at least [part] of it is seen, else back. */
    private fun lean(part: Float) = if (abs(pos) > part && pos * dragged > 0) sign(pos) else 0f

    private companion object { const val STEP = 190f; const val TRAVEL = 90f; const val MOST = 6; const val PAUSE = 110L }
}

@Composable
internal fun rememberSlide(onStep: (Int) -> Unit, onLand: (String) -> Unit): Slide {
    val scope = rememberCoroutineScope()
    val step = rememberUpdatedState(onStep)
    val land = rememberUpdatedState(onLand)
    return remember { Slide(scope, { step.value(it) }, { land.value(it) }) }
}

/** A finger to the side, two fingers on a touchpad and the wheel with Alt move the calendar. */
@Composable
internal fun Modifier.slides(slide: Slide, enabled: Boolean): Modifier {
    val density = LocalDensity.current
    val width = remember { floatArrayOf(1f) }
    return onSizeChanged { width[0] = it.width.coerceAtLeast(1).toFloat() }
        .onSideWheel(enabled, onNotch = slide::step, onPan = { slide.pan(with(density) { it.toPx() } / width[0]) })
        .draggable(
            rememberDraggableState { slide.drag(-it / width[0]) }, Orientation.Horizontal, enabled,
            onDragStarted = { slide.grab() }, onDragStopped = { v -> slide.release(-v / width[0], with(density) { 300.dp.toPx() } / width[0]) },
        )
}

/** Pages side by side that move as a whole. [edge] is the empty room left and right, over which they may be seen. */
@Composable
internal fun SlidePages(slide: Slide, pages: List<CalPage>, edge: Dp, content: @Composable (CalPage) -> Unit) {
    Box(Modifier.fillMaxSize().drawWithContent { val e = edge.toPx(); clipRect(left = -e, right = size.width + e) { this@drawWithContent.drawContent() } }) {
        for (p in pages) key(p.key) {
            Box(Modifier.fillMaxSize().graphicsLayer { translationX = (p.rel - slide.pos) * (size.width + edge.toPx()) }) { content(p) }
        }
    }
}

/** The same without a gap, for the columns of the hours: one page ends where the next begins. */
@Composable
internal fun SlideColumns(slide: Slide, pages: List<CalPage>, modifier: Modifier = Modifier, content: @Composable (CalPage) -> Unit) {
    Box(modifier.clipToBounds()) {
        for (p in pages) key(p.key) { Box(Modifier.graphicsLayer { translationX = (p.rel - slide.pos) * size.width }) { content(p) } }
    }
}

/**
 * A row whose height follows its content: between two pages it is between their heights. [label] stands still at the left, [gutter] wide. A page [has]
 * something here or takes no room.
 */
@Composable
internal fun SlideRow(slide: Slide, pages: List<CalPage>, gutter: Dp, has: (CalPage) -> Boolean, modifier: Modifier = Modifier, label: @Composable () -> Unit, content: @Composable (CalPage) -> Unit) {
    val columns = @Composable {
        Layout({ for (p in pages) key(p.key) { Box { if (has(p)) content(p) } } }, Modifier.clipToBounds()) { all, limits ->
            val w = limits.maxWidth
            val placed = all.map { it.measure(Constraints(minWidth = w, maxWidth = w)) }
            // how much of each page is seen
            val parts = pages.map { (1f - abs(it.rel - slide.pos)).coerceIn(0f, 1f) }
            val h = (pages.indices.sumOf { (parts[it] * placed[it].height).toDouble() } / parts.sum().coerceAtLeast(.001f)).roundToInt()
            layout(w, h) { pages.forEachIndexed { i, p -> placed[i].placeWithLayer(0, 0) { translationX = (p.rel - slide.pos) * w } } }
        }
    }
    Layout({ Box { label() }; Box { columns() } }, modifier.clipToBounds()) { all, limits ->
        val g = gutter.roundToPx()
        val body = all[1].measure(Constraints(maxWidth = (limits.maxWidth - g).coerceAtLeast(0)))
        val name = all[0].measure(Constraints.fixed(g, body.height))
        layout(limits.maxWidth, body.height) { name.place(0, 0); body.place(g, 0) }
    }
}
