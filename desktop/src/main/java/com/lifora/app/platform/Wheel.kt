package com.lifora.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.channels.Channel
import java.awt.AWTEvent
import java.awt.Component
import java.awt.EventQueue
import java.awt.Point
import java.awt.Toolkit
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import kotlin.math.abs
import kotlin.math.exp

/**
 * The way still to go after turns of the wheel, as a spring that never swings over: it starts softly, runs evenly while the wheel keeps turning, and
 * slows down before it stops. Counted in notches of the wheel.
 */
internal class Glide {
    var left = 0.0; private set
    private var speed = 0.0
    val active get() = left != 0.0

    fun add(notches: Double) {
        // turned back: stop at once instead of finishing the old way first
        if (notches * left < 0) { left = 0.0; speed = 0.0 }
        left += notches
    }

    /** How far to move in the next [seconds]. */
    fun step(seconds: Double): Double {
        val c = speed - PULL * left
        val e = exp(-PULL * seconds)
        val rest = -(-left + c * seconds) * e
        val move = left - rest
        speed = (speed - PULL * c * seconds) * e
        if (abs(rest) < .004) { val all = left; stop(); return all }
        left = rest
        return move
    }

    fun stop() { left = 0.0; speed = 0.0 }

    /** A larger number arrives sooner; at 17 most of a notch is done after a fifth of a second. */
    private companion object { const val PULL = 17.0 }
}

/**
 * Makes the mouse wheel smooth in the whole window. Compose moves a page by a whole notch in a tenth of a second, which looks like a jump. Here a notch is
 * taken out of the window's events and given back in small parts, one for each picture on the screen, so every page, list and box scrolls the same way
 * without knowing of it. A touchpad sends small parts itself, and a Mac smooths every wheel: both stay as they are.
 */
object Wheel {
    /** How many elements under the mouse use the wheel for themselves ([onWheel]). They get whole notches. */
    internal var takers = 0
    /** How many elements under the mouse move sideways ([onSideWheel]). With Alt or Shift held they get whole notches and glide themselves. */
    internal var sides = 0
    /** True while a part of a glide is on its way: it belongs to the page, also when something with [onWheel] came under the mouse meanwhile. */
    internal var gliding = false
        private set

    /** The mouse button for "back" as Java numbers it: Linux counts its wheel as two buttons before it. */
    private val BACK = if (IS_WINDOWS || IS_MAC) 4 else 6
    private const val LINUX_PART = .4
    private val glide = Glide()
    private val work = Channel<Unit>(Channel.CONFLATED)
    private var last: MouseWheelEvent? = null
    private var at: Point? = null
    private var zoomed = 0.0

    private class Queue(val window: Component, val onZoom: (Int) -> Unit) : EventQueue() {
        public override fun pop() = super.pop()
        fun send(e: AWTEvent) = super.dispatchEvent(e)
        override fun dispatchEvent(e: AWTEvent) {
            if (e !is MouseWheelEvent) {
                if (e is MouseEvent && inside(e.component)) {
                    at = e.point.takeIf { e.component === last?.component }
                    // the button for "back" at the side of a mouse does what Esc does
                    if (e.id == MouseEvent.MOUSE_PRESSED && e.button == BACK) return escape(e.component)
                    // Linux has no sideways wheel: a touchpad presses buttons 4 and 5, one for each bit of the way
                    if (BACK == 6 && (e.button == 4 || e.button == 5)) {
                        if (e.id == MouseEvent.MOUSE_PRESSED) super.dispatchEvent(wheel(e.component, e.point, e.modifiersEx and MouseEvent.ALT_DOWN_MASK.inv() or MouseEvent.SHIFT_DOWN_MASK, if (e.button == 4) -LINUX_PART else LINUX_PART))
                        return
                    }
                }
                return super.dispatchEvent(e)
            }
            if (!inside(e.component)) return super.dispatchEvent(e)
            if (if (IS_MAC) e.isMetaDown else e.isControlDown) {
                zoomed += e.preciseWheelRotation
                while (abs(zoomed) >= 1) { val up = zoomed < 0; zoomed += if (up) 1 else -1; onZoom(if (up) 1 else -1) }
                return
            }
            if (sides > 0 && (e.isAltDown || e.isShiftDown)) { glide.stop(); return super.dispatchEvent(e) }
            val whole = abs(e.preciseWheelRotation - e.wheelRotation) < .001 && e.wheelRotation != 0
            if (IS_MAC || !whole || e.scrollType != MouseWheelEvent.WHEEL_UNIT_SCROLL || takers > 0 && !glide.active) return super.dispatchEvent(e)
            if (last?.isShiftDown != e.isShiftDown) glide.stop()
            last = e; at = e.point
            glide.add(e.preciseWheelRotation)
            work.trySend(Unit)
        }
        private fun inside(c: Component?) = c != null && (c === window || javax.swing.SwingUtilities.isDescendingFrom(c, window))
        private fun escape(c: Component) {
            val t = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner ?: c
            for (id in listOf(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) super.dispatchEvent(KeyEvent(t, id, System.currentTimeMillis(), 0, KeyEvent.VK_ESCAPE, 27.toChar()))
        }
    }
    private var queue: Queue? = null

    /** Stands once in the window's content. [onZoom] gets 1 or -1 when the wheel turns while Ctrl is held. */
    @Composable
    fun Smooth(window: Component, onZoom: (Int) -> Unit) {
        DisposableEffect(window) {
            val q = Queue(window, onZoom)
            queue = q
            Toolkit.getDefaultToolkit().systemEventQueue.push(q)
            onDispose { queue = null; glide.stop(); q.pop() }
        }
        LaunchedEffect(window) {
            for (go in work) {
                // the first picture: as if one had been shown just before
                var before = withFrameNanos { it } - 8_000_000
                while (glide.active) {
                    val now = withFrameNanos { it }
                    // after a hitch the page goes on from where it was instead of making up for it
                    val part = glide.step(((now - before) / 1e9).coerceIn(.0, .034))
                    before = now
                    EventQueue.invokeLater { send(part) }
                }
            }
        }
    }

    /** Scrolls what is in the middle of the window, for keys such as Page Down. */
    fun scroll(notches: Double) {
        val w = queue?.window ?: return
        val c = last?.component ?: javax.swing.SwingUtilities.getDeepestComponentAt(w, w.width / 2, w.height / 2) ?: w
        last = wheel(c, Point(c.width / 2, c.height / 2), 0, 1.0); at = null
        glide.stop(); glide.add(notches)
        work.trySend(Unit)
    }

    private fun wheel(c: Component, p: Point, modifiers: Int, part: Double, amount: Int = 3) =
        MouseWheelEvent(c, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), modifiers, p.x, p.y, 0, 0, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, amount, 0, part)

    private fun send(part: Double) {
        val e = last ?: return
        gliding = true
        try { queue?.send(wheel(e.component, at ?: e.point, e.modifiersEx, part, e.scrollAmount)) } finally { gliding = false }
    }
}
