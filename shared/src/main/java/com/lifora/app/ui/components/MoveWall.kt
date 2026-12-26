package com.lifora.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toOffset
import com.lifora.app.domain.Arrange
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A tile of a [MoveWall]: its name, by which its place is remembered, and what it shows. */
typealias WallTile = Pair<String, @Composable () -> Unit>

/**
 * Tiles in [columns] that can be put in another order: with the mouse by dragging, with a finger by holding first, so a swipe still scrolls. The others make room, the page
 * scrolls along at its edges, and the order is remembered for this [place] (`AppController.tiles`).
 *
 * Without [lines] each tile stands where the wall is lowest, so tiles of different heights leave no holes. [bare]: the tiles have no card of their own, they get one while they move.
 * [most] shows only the first ones. What inside a tile takes the finger itself (the handle of the focus ring) keeps it. A wall may stand in a tile of another one.
 */
@Composable
fun MoveWall(
    place: String, tiles: List<WallTile>, columns: Int, modifier: Modifier = Modifier, gap: Dp = Space.md, across: Dp = gap,
    lines: Boolean = false, bare: Boolean = false, most: Int = Int.MAX_VALUE, scrolls: Boolean = true,
) {
    val app = LocalApp.current
    val touch = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val m = remember(place) { Mover(scope) }
    val order = Arrange.order(m.order ?: app.tiles[place], tiles.map { it.first }).take(most)
    val shown = order.toSet()
    // the tiles keep their usual order here and only stand elsewhere, so none of them starts anew when it moves
    val drawn = tiles.filter { it.first in shown }
    SideEffect {
        m.names = order
        m.keep = { app.tiles[place] = Arrange.merged(app.tiles[place], it) }
        m.tick = { touch.performHapticFeedback(if (it) HapticFeedbackType.LongPress else HapticFeedbackType.SegmentFrequentTick) }
        m.scrolls = scrolls
    }
    Layout(
        { for ((name, show) in drawn) key(name) { WallBox(m, name, bare, drawn.size > 1, show) } },
        modifier.fillMaxWidth().nestedScroll(NoScroll, m.page).onGloballyPositioned { m.coords = it; m.follow() }.pointerInput(m) { moveGestures(m) },
    ) { boxes, room ->
        val a = across.roundToPx()
        val d = gap.roundToPx()
        val n = if (lines) columns.coerceAtLeast(1) else columns.coerceIn(1, boxes.size.coerceAtLeast(1))
        val w = ((room.maxWidth - a * (n - 1)) / n).coerceAtLeast(0)
        val put = drawn.indices.associate { drawn[it].first to boxes[it].measure(Constraints.fixedWidth(w)) }
        fun spots(o: List<String>) = Arrange.spots(o.map { put.getValue(it).height }, w, n, a, d, lines)
        val (at, needs) = spots(order)
        // while a tile is in the hand the wall never gets shorter: the page would move under the finger, and the tiles jump back and forth
        val height = m.tall(needs)
        m.oneColumn = n == 1
        m.slack = 6.dp.toPx()
        m.spotOf = { o, name -> spots(o).first[o.indexOf(name)] }
        layout(room.maxWidth, height) {
            m.drawn.clear()
            order.forEachIndexed { i, name ->
                val p = put.getValue(name)
                val to = m.spot(name, IntOffset(at[i].x, at[i].y))
                m.drawn[name] = IntRect(to, IntSize(p.width, p.height))
                p.place(to, if (name == m.top) 1f else 0f)
            }
        }
    }
}

private object NoScroll : NestedScrollConnection

/** The touch that a wall inside another wall has taken. */
private var taken: Pair<Long, Long>? = null

/** What moves in one wall. */
private class Mover(private val scope: CoroutineScope) {
    var names: List<String> = emptyList()
    var keep: (List<String>) -> Unit = {}
    var tick: (start: Boolean) -> Unit = {}
    var scrolls = true
    val page = NestedScrollDispatcher()
    var coords: LayoutCoordinates? = null

    // from the last layout
    val drawn = HashMap<String, IntRect>()
    var spotOf: (List<String>, String) -> Arrange.Spot = { _, _ -> Arrange.Spot(0, 0) }
    var oneColumn = true
    var slack = 0f

    /** the tile in the hand, and the one drawn above the others until it has landed */
    var held by mutableStateOf<String?>(null)
    var top by mutableStateOf<String?>(null)
    /** the order while a tile is in the hand */
    var order by mutableStateOf<List<String>?>(null)

    private var at by mutableStateOf(Offset.Zero)
    private var grab = Offset.Zero
    /** in the window, because the page may scroll under a finger that rests */
    private var finger = Offset.Zero
    private var began = Offset.Zero
    /** -1 at the top of the wall, 1 at its bottom: the page need not go further */
    private var end = 0
    /** the tallest the wall was since the tile was taken */
    private var most = 0
    /** the order before the tile was taken */
    private var before: List<String> = emptyList()

    /** where the tiles came from, and how far they are on their way */
    private var from: Map<String, IntOffset> = emptyMap()
    private var way by mutableFloatStateOf(1f)
    private var glide: Job? = null
    private var roll: Job? = null

    fun spot(name: String, to: IntOffset): IntOffset = if (name == held) at.round() else from[name]?.takeIf { way < 1f }?.let { lerp(it, to, way) } ?: to

    fun tall(needs: Int): Int { most = if (held == null) needs else maxOf(most, needs); return most }

    fun tileAt(p: Offset): String? = if (names.size < 2) null else drawn.entries.firstOrNull { it.value.contains(p.round()) }?.key

    fun take(name: String, p: Offset) {
        val c = coords ?: return
        val r = drawn[name] ?: return
        grab = p - r.topLeft.toOffset()
        began = c.findRootCoordinates().localPositionOf(c, p)
        finger = began
        at = r.topLeft.toOffset()
        before = names
        order = names
        held = name
        top = name
        tick(true)
    }

    fun drag(p: Offset) {
        val c = coords?.takeIf { it.isAttached } ?: return
        finger = c.findRootCoordinates().localPositionOf(c, p)
        follow()
        rollPage()
    }

    /** Puts the tile under the finger, and the others where they leave room for it. */
    fun follow() {
        val name = held ?: return
        val c = coords?.takeIf { it.isAttached } ?: return
        val now = order ?: return
        val p = c.localPositionOf(c.findRootCoordinates(), finger) - grab
        val r = drawn[name] ?: return
        // it stays in its wall, or what stands below the wall would cover it
        at = Offset(if (oneColumn) 0f else p.x.coerceIn(-slack, maxOf(0, c.size.width - r.width) + slack), p.y.coerceIn(-slack, maxOf(0, c.size.height - r.height) + slack))
        end = if (p.y < at.y) -1 else if (p.y > at.y) 1 else 0
        // a tile that is gone, or one that came, is in the names first
        if (now.toSet() != names.toSet() || names.any { it !in drawn }) { order = names; return }
        // the place comes from the finger alone, not from the edges of the wall: they move with the order, and would call for the next one
        val next = Arrange.nearest(now, name, at.x, p.y, 3 * slack) { spotOf(it, name) }
        if (next != now) { order = next; go(); tick(false) }
    }

    fun drop() {
        if (held == null) return
        val now = order
        roll?.cancel()
        go()
        held = null
        if (now != null && now != before) keep(now)
        order = null
    }

    private fun go() {
        from = drawn.mapValues { it.value.topLeft }
        way = 0f
        glide?.cancel()
        glide = scope.launch {
            animate(0f, 1f, animationSpec = move(tween(260, easing = FastOutSlowInEasing))) { v, _ -> way = v }
            if (held == null) top = null
        }
    }

    /** How fast the page goes, from -1 to 1: a tile near the top or the bottom of the window takes the page along, unless that is where it was picked up. */
    private fun pull(): Float {
        val h = coords?.takeIf { it.isAttached }?.findRootCoordinates()?.size?.height?.toFloat() ?: return 0f
        val zone = h * .16f
        val moved = finger.y - began.y
        return if (moved < -zone / 4 && finger.y < zone && end >= 0) -(1 - finger.y / zone).coerceIn(0f, 1f) else if (moved > zone / 4 && finger.y > h - zone && end <= 0) (1 - (h - finger.y) / zone).coerceIn(0f, 1f) else 0f
    }

    private fun rollPage() {
        if (!scrolls || roll?.isActive == true || pull() == 0f) return
        roll = scope.launch {
            var last = withFrameNanos { it }
            while (held != null) {
                val v = pull()
                if (v == 0f) break
                val t = withFrameNanos { it }
                val h = coords?.takeIf { it.isAttached }?.findRootCoordinates()?.size?.height ?: break
                val by = -v * h * 1.3f * ((t - last) / 1e9f).coerceAtMost(.05f)
                last = t
                // the page around the wall takes this like the rest of a swipe; it moves the wall, and that calls follow()
                if (by != 0f && page.dispatchPostScroll(Offset.Zero, Offset(0f, by), NestedScrollSource.UserInput).y == 0f) break
            }
        }
    }
}

private suspend fun PointerInputScope.moveGestures(m: Mover) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    if (currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture
    val name = m.tileAt(down.position) ?: return@awaitEachGesture
    val id = down.id.value to down.uptimeMillis
    if (taken == id) return@awaitEachGesture
    taken = id
    val start: PointerInputChange = if (down.type == PointerType.Mouse) {
        var c: PointerInputChange
        do {
            c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (!c.pressed || c.isConsumed) return@awaitEachGesture
        } while ((c.position - down.position).getDistance() < 6.dp.toPx())
        c.consume()
        c
    } else awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
    m.take(name, down.position)
    try {
        m.drag(start.position)
        while (true) {
            // before the tile's own buttons see it: letting go must not press them
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type == PointerEventType.Scroll) continue
            val c = e.changes.firstOrNull { it.id == down.id } ?: break
            if (c.pressed) m.drag(c.position)
            e.changes.forEach { it.consume() }
            if (!c.pressed) break
        }
    } finally { m.drop() }
}

/** A tile, lifted a little while it is in the hand. */
@Composable
private fun WallBox(m: Mover, name: String, bare: Boolean, moves: Boolean, show: @Composable () -> Unit) {
    val lift by animateFloatAsState(if (m.held == name) 1f else 0f, tween(180), label = "lift")
    val hover = remember { MutableInteractionSource() }
    val c = Lc
    Box(
        Modifier.graphicsLayer { scaleX = 1 + .02f * lift; scaleY = scaleX }
            // cards let a little of what is behind them through; one that floats over others must not
            .drawBehind {
                if (lift == 0f) return@drawBehind
                val out = if (bare) 10.dp.toPx() else 0f
                val where = Offset(-out, -out / 2)
                val size = Size(size.width + 2 * out, size.height + out)
                val round = CornerRadius(minOf(24.dp.toPx(), size.height / 2))
                for (i in 1..12) (i * 1.3f.dp.toPx()).let { s -> drawRoundRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = .016f * lift), where - Offset(s, s / 2), Size(size.width + 2 * s, size.height + 2 * s), CornerRadius(round.x + s)) }
                drawRoundRect(if (bare) c.panel else c.bg, where, size, round, alpha = lift)
                drawRoundRect(c.line2, where, size, round, style = Stroke(2.dp.toPx()), alpha = lift)
            }
            .then(if (IS_COMPUTER && moves) Modifier.hoverable(hover) else Modifier),
    ) {
        show()
        if (IS_COMPUTER && moves) Grip(hover, bare)
    }
}

/** The short line at the top of a tile under the mouse: it can be moved. */
@Composable
private fun BoxScope.Grip(hover: MutableInteractionSource, bare: Boolean) {
    val over by hover.collectIsHoveredAsState()
    val seen by animateFloatAsState(if (over) 1f else 0f, tween(160), label = "grip")
    val c = Lc.faint
    Box(Modifier.matchParentSize().drawBehind {
        if (seen == 0f) return@drawBehind
        val w = 26.dp.toPx(); val h = 3.dp.toPx()
        drawRoundRect(c, Offset((size.width - w) / 2, if (bare) 0f else 4.dp.toPx()), Size(w, h), CornerRadius(h / 2), alpha = .8f * seen)
    })
}
