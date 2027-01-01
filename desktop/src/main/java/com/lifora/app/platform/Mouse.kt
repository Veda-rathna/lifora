package com.lifora.app.platform

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaColors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/*
 * What a mouse adds. The phone app has a file with the same names, where these do nothing (app/.../platform/Mouse.kt).
 */

/** Tells where the right mouse button was pressed, inside this element. The innermost element that listens gets the click. */
fun Modifier.onRightClick(on: ((Offset) -> Unit)?): Modifier = if (on == null) this else composed {
    val now = rememberUpdatedState(on)
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                val p = e.changes.first()
                if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed && !p.isConsumed) { p.consume(); now.value(p.position) }
            }
        }
    }
}

/** The mouse pointer over an edge that can be dragged up and down. */
fun Modifier.resizeCursor(): Modifier = pointerHoverIcon(UP_DOWN)
private val UP_DOWN = PointerIcon(java.awt.Cursor(java.awt.Cursor.N_RESIZE_CURSOR))

/** No mouse pointer over this element. */
fun Modifier.hiddenMouse(): Modifier = NO_MOUSE?.let { pointerHoverIcon(it) } ?: this
/** An empty picture; null where there is no screen to make a pointer for. */
private val NO_MOUSE by lazy { runCatching { PointerIcon(java.awt.Toolkit.getDefaultToolkit().createCustomCursor(java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB), java.awt.Point(), "none")) }.getOrNull() }

/**
 * Turns of the wheel over this element, down counting as more: whole notches, and [fine] while Shift is held. The page does not scroll then. While the page is
 * already gliding and this only passes under the mouse, the page goes on.
 */
fun Modifier.onWheel(enabled: Boolean, on: (steps: Int, fine: Boolean) -> Unit): Modifier = if (!enabled) this else composed {
    val now = rememberUpdatedState(on)
    val over = remember { booleanArrayOf(false) }
    fun hover(v: Boolean) { if (v != over[0]) { over[0] = v; Wheel.takers += if (v) 1 else -1 } }
    DisposableEffect(Unit) { onDispose { hover(false) } }
    pointerInput(Unit) {
        awaitPointerEventScope {
            var part = 0f
            while (true) {
                val e = awaitPointerEvent()
                when (e.type) {
                    PointerEventType.Enter, PointerEventType.Move -> hover(true)
                    PointerEventType.Exit -> hover(false)
                    PointerEventType.Scroll -> if (!Wheel.gliding && e.changes.none { it.isConsumed }) {
                        val d = e.changes.first().scrollDelta
                        // with Shift held the system calls the wheel sideways
                        val turn = if (d.y != 0f) d.y else d.x
                        if (turn * part < 0) part = 0f
                        part += turn
                        val steps = (part + .001f * kotlin.math.sign(part)).toInt()
                        if (steps != 0) { part -= steps; now.value(steps, e.keyboardModifiers.isShiftPressed) }
                        e.changes.forEach { it.consume() }
                    }
                }
            }
        }
    }
}

/**
 * Sideways movement over this element, right counting as more: [onNotch] gets the notches of a wheel turned with Alt or Shift held (or pushed to the side),
 * [onPan] the way two fingers went on a touchpad. A gesture that starts up or down stays with the page until it ends, and the other way round, so a
 * slightly slanted swipe never does both.
 */
fun Modifier.onSideWheel(enabled: Boolean, onNotch: (Int) -> Unit, onPan: (Dp) -> Unit): Modifier = if (!enabled) this else composed {
    val notch = rememberUpdatedState(onNotch)
    val pan = rememberUpdatedState(onPan)
    val over = remember { booleanArrayOf(false) }
    fun hover(v: Boolean) { if (v != over[0]) { over[0] = v; Wheel.sides += if (v) 1 else -1 } }
    DisposableEffect(Unit) { onDispose { hover(false) } }
    pointerInput(Unit) {
        awaitPointerEventScope {
            val gesture = SideGesture()
            while (true) {
                // before the page under it gets the event
                val e = awaitPointerEvent(PointerEventPass.Initial)
                when (e.type) {
                    PointerEventType.Enter, PointerEventType.Move -> hover(true)
                    PointerEventType.Exit -> hover(false)
                    PointerEventType.Scroll -> {
                        val c = e.changes.first()
                        val d = c.scrollDelta
                        when (val m = gesture.next(c.uptimeMillis, d.x, d.y, e.keyboardModifiers.isAltPressed)) {
                            is SideGesture.Move.Notch -> notch.value(m.steps)
                            is SideGesture.Move.Pan -> pan.value(PAN * m.by)
                            SideGesture.Move.Hold -> Unit
                            null -> continue
                        }
                        e.changes.forEach { it.consume() }
                    }
                }
            }
        }
    }
}

/** How far one unit of a touchpad goes: a Mac counts ten points as one, the others a notch of a wheel. */
private val PAN = if (IS_MAC) 10.dp else 100.dp

/** Tells sideways gestures from those of the page, event by event. */
internal class SideGesture {
    sealed interface Move {
        data class Notch(val steps: Int) : Move
        data class Pan(val by: Float) : Move
        /** Belongs to a sideways gesture, but goes nowhere. */
        data object Hold : Move
    }
    private var last = Long.MIN_VALUE / 2
    /** null while it cannot be told yet */
    private var side: Boolean? = null
    private var x = 0f
    private var y = 0f

    /** What an event at [time] (ms) means; null leaves it to the page. */
    fun next(time: Long, dx: Float, dy: Float, alt: Boolean): Move? {
        val fresh = time - last > 160
        last = time
        val turn = if (dx != 0f) dx else if (alt) dy else 0f
        // a wheel sends whole notches, a touchpad small parts; a whole one in the middle of a swipe is part of it
        if (turn != 0f && (alt || dy == 0f) && abs(turn - turn.roundToInt()) < .001f && (fresh || side == null)) { side = null; return Move.Notch(turn.roundToInt()) }
        if (alt) { side = true; return Move.Pan(turn) }
        if (fresh) { side = null; x = 0f; y = 0f }
        if (side == null) {
            x += dx; y += dy
            if (abs(x) + abs(y) < .02f) return if (dy == 0f) Move.Hold else null
            side = abs(x) > abs(y)
        }
        return if (side == true) { if (dx != 0f) Move.Pan(dx) else Move.Hold } else if (dx != 0f && dy == 0f) Move.Hold else null
    }
}

/** Keys that work on the whole page while nothing on it is being typed in: Space, and up and down as 1 and -1. */
fun Modifier.pageKeys(onSpace: () -> Unit, onStep: (steps: Int, fine: Boolean) -> Unit): Modifier = composed {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    onKeyEvent { e ->
        if (e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) return@onKeyEvent false
        val step = when (e.key) { Key.DirectionUp -> 1; Key.DirectionDown -> -1; Key.Spacebar -> 0; else -> return@onKeyEvent false }
        if (e.type == KeyEventType.KeyDown) { if (step == 0) onSpace() else onStep(step, e.isShiftPressed) }
        true
    }.focusRequester(focus).focusable()
}

/** The light under the mouse: soft, with round corners, and a little wider than a row of text, so it never cuts through a card as a hard box. */
private class SoftLight(private val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, color)
    override fun hashCode() = color.hashCode()
    override fun equals(other: Any?) = other is SoftLight && other.color == color
    private class Node(private val source: InteractionSource, private val color: Color) : Modifier.Node(), DrawModifierNode {
        private val light = Animatable(0f)
        override fun onAttach() {
            coroutineScope.launch {
                val on = mutableListOf<Interaction>()
                source.interactions.collect { i ->
                    when (i) {
                        is HoverInteraction.Enter, is FocusInteraction.Focus, is PressInteraction.Press -> on += i
                        is HoverInteraction.Exit -> on -= i.enter
                        is FocusInteraction.Unfocus -> on -= i.focus
                        is PressInteraction.Release -> on -= i.press
                        is PressInteraction.Cancel -> on -= i.press
                    }
                    val to = if (on.any { it is PressInteraction }) .11f else if (on.any { it is FocusInteraction }) .10f else if (on.isNotEmpty()) .055f else 0f
                    launch { light.animateTo(to, tween(if (to > light.value) 110 else 180)) }
                }
            }
        }
        override fun ContentDrawScope.draw() {
            drawContent()
            if (light.value <= 0f) return
            // what has a shape of its own cuts this off at its edge
            val side = 8.dp.toPx()
            val r = minOf(24.dp.toPx(), size.height / 2)
            drawRoundRect(color.copy(alpha = light.value), Offset(-side, 0f), Size(size.width + 2 * side, size.height), CornerRadius(r))
        }
    }
}

/** Gives everything that can be clicked the light of a computer app. */
@Composable
fun ClickLook(content: @Composable () -> Unit) = CompositionLocalProvider(LocalIndication provides SoftLight(Lc.base), content = content)

private fun bar(c: LiforaColors) = ScrollbarStyle(minimalHeight = 32.dp, thickness = 8.dp, shape = RoundedCornerShape(4.dp), hoverDurationMillis = 200, unhoverColor = c.wash(.18f), hoverColor = c.wash(.45f))

/**
 * The scroll bar of the page or box this stands in, at its right edge. The mouse wheel also works in the empty space beside a column that is narrower
 * than the window. The bar shows while the page moves and while the mouse is on it, and fades away after that.
 */
@Composable
fun BoxScope.ScrollBar(state: ScrollableState) {
    Box(Modifier.matchParentSize().zIndex(-1f).scrollable(state, Orientation.Vertical, reverseDirection = true))
    val adapter = when (state) {
        is LazyListState -> rememberScrollbarAdapter(state)
        is LazyGridState -> rememberScrollbarAdapter(state)
        is ScrollState -> rememberScrollbarAdapter(state)
        else -> return
    }
    val mouse = remember { MutableInteractionSource() }
    val over by mouse.collectIsHoveredAsState()
    val held by mouse.collectIsDraggedAsState()
    var moved by remember { mutableStateOf(false) }
    // also when a page opens: a short look at how much more there is
    LaunchedEffect(adapter) { snapshotFlow { adapter.scrollOffset }.collectLatest { moved = true; delay(BAR_STAYS); moved = false } }
    val shown = over || held || moved
    val light = animateFloatAsState(if (shown) 1f else 0f, tween(if (shown) 120 else 450), label = "scroll bar")
    // in a box of the parent's size, so the bar never makes a short form tall
    Box(Modifier.matchParentSize().zIndex(1f)) {
        // the mouse finds it up to the very edge of the window, also while it cannot be seen
        VerticalScrollbar(adapter, Modifier.align(Alignment.CenterEnd).fillMaxHeight().graphicsLayer { alpha = light.value }.hoverable(mouse).padding(top = 4.dp, bottom = 4.dp, end = 3.dp), style = bar(Lc), interactionSource = mouse)
    }
}
/** How long the bar stays after the last movement, in milliseconds. */
private const val BAR_STAYS = 900L

/** The most a page's column takes: no limit of its own, [pageEdge] keeps every page of the window to the same two lines. */
fun pageWidth(@Suppress("UNUSED_PARAMETER") phone: Dp): Dp = Dp.Infinity

/** Wider than this a page does not get: on a very wide screen a row's ends would lose each other. */
private const val PAGE_MOST = 1640

/**
 * The room left and right of a page's content. A page fills the window; only on a very wide one it stays in the middle. It is part of the page's own
 * padding, so the scroll bar stands at the edge of the window and the mouse wheel works everywhere.
 */
@Composable
@ReadOnlyComposable
fun pageEdge(): Dp {
    val w = LocalScreen.current.screenWidthDp
    return maxOf(if (w < 760) 20 else 28, (w - PAGE_MOST) / 2).dp
}
