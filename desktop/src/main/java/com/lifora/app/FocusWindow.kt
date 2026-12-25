package com.lifora.app

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.awt.SwingWindow
import com.lifora.app.domain.Focus
import com.lifora.app.platform.MouseMove
import com.lifora.app.platform.Zoom
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.FocusController
import com.lifora.app.ui.shell.FOCUS_CARD
import com.lifora.app.ui.shell.FocusDo
import com.lifora.app.ui.shell.FocusIsland
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.grows
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.glass
import java.awt.Dimension
import java.awt.GraphicsDevice
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Rectangle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The size of the opened window, as large as the app is drawn. */
internal val FOCUS_BAR_WIDTH = 320.dp
internal val FOCUS_BAR_HEIGHT = FOCUS_CARD
/** The size of the pill; an hour and more needs room for "1:24:59". */
internal val FOCUS_PILL_HEIGHT = 48.dp
internal fun pillWidth(clock: String) = if (clock.length > 5) 160.dp else 136.dp

/**
 * The focus timer in a small window of its own that stays above every other program. It is there while the timer is in use and its page is not in front of the
 * person: another page is open ([AppController.focusAway]), another program is in front (not [front]), or Lifora is minimised or closed to the tray. It is a pill
 * like on the phone, and a click opens it into the card. The mouse moves both, and it is back where it was left. The cross hides it until the Focus page was seen again or the
 * timer ended.
 */
@Composable
fun FocusWindow(app: AppController?, prefs: UiPrefs, front: Boolean) {
    app ?: return
    val away = app.focusAway || !front && app.focus.active
    var hidden by remember(app) { mutableStateOf(false) }
    LaunchedEffect(away) { if (!away) hidden = false }
    if (!away || hidden) return
    var open by remember { mutableStateOf(false) }
    // The card has a window of its own, over the pill's. One window that is made larger shows its old picture in the wrong place for a moment, so the card's window
    // opens with the same pill in the same place, grows it, and goes when it has shrunk again; the pill's own window is away meanwhile.
    var wide by remember { mutableStateOf(false) }
    var pill by remember { mutableStateOf(true) }
    // where the pill stands on the screen, and in the card's window
    var spot by remember { mutableStateOf<Point?>(null) }
    var within by remember { mutableStateOf(Point()) }
    val scale = Zoom.system * Zoom.percent / 100f
    val width = pillWidth(app.focus.clock)
    fun size(card: Boolean) = Dimension(((if (card) FOCUS_BAR_WIDTH else width).value * scale).roundToInt(), ((if (card) FOCUS_BAR_HEIGHT else FOCUS_PILL_HEIGHT).value * scale).roundToInt())
    fun place() = spot ?: size(false).let { FocusWindowPlace.fit(FocusWindowPlace.load(prefs), it.width, it.height, screens(), main()) }.also { spot = it }
    val clear = remember { runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT) }.getOrDefault(false) }

    TimerWindow(pill, clear, scale, { w ->
        val to = size(false)
        // while it is seen the mouse may be moving it, so only a new size counts
        if (w.size != to || !pill) w.bounds = Rectangle(place(), to)
    }) { w, _ ->
        FocusWidget(app, clear, false, {
            val at = place(); val card = FocusWindowPlace.grown(Rectangle(at, size(false)), size(true), screens())
            within = Point(at.x - card.x, at.y - card.y); wide = true
        }, { IntOffset.Zero }, {}, { MouseMove.start(w) }, { spot = w.location; FocusWindowPlace.save(prefs, w.location) }, {}) {}
    }
    if (wide) TimerWindow(true, clear, scale, { w ->
        val to = size(true)
        if (w.size != to) w.bounds = FocusWindowPlace.grown(Rectangle(place(), size(false)), to, screens())
    }) { w, dots ->
        LaunchedEffect(Unit) {
            // it has drawn the pill
            if (clear) repeat(3) { withFrameNanos {} }
            open = true; pill = false
        }
        // small again: first the pill's own window comes back, then this one goes
        val scope = rememberCoroutineScope()
        FocusWidget(app, clear, open, { open = it }, { IntOffset((within.x * dots).roundToInt(), (within.y * dots).roundToInt()) }, {
            if (!pill) scope.launch { pill = true; if (clear) delay(OVERLAP_MS); if (open) pill = false else wide = false }
        }, { MouseMove.start(w) }, {
            val at = FocusWindowPlace.grown(w.bounds, size(false), screens()).location
            within = Point(at.x - w.x, at.y - w.y); spot = at; FocusWindowPlace.save(prefs, at)
        }, { hidden = true }) { app.open(Place.FOCUS); showWindow() }
    }
}

/** How long both windows show the pill, so it is never away. */
private const val OVERLAP_MS = 120L

/** A small window above every program. [fit] gives it its size and place; [content] gets the window and how many dots of the screen one of its units has. */
@Composable
private fun TimerWindow(visible: Boolean, clear: Boolean, scale: Float, fit: (ComposeWindow) -> Unit, content: @Composable (ComposeWindow, Float) -> Unit) = SwingWindow(
    visible = visible,
    create = {
        ComposeWindow().apply {
            title = "Focus timer"
            // no place in the task bar of Windows, and the keyboard stays with the program the person works in
            type = java.awt.Window.Type.UTILITY
            isUndecorated = true; isTransparent = clear; isResizable = false; isAlwaysOnTop = true; focusableWindowState = false
        }
    },
    dispose = { it.dispose() },
    update = fit,
) {
    val real = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(real.density * scale, real.fontScale)) { LiforaTheme(clear) { content(window, real.density) } }
}

/** What stands in the window: the pill, or the card when it is [open]. [from] and [onSmall]: see [FocusIsland]. */
@Composable
internal fun FocusWidget(app: AppController, clear: Boolean, open: Boolean, setOpen: (Boolean) -> Unit, from: () -> IntOffset, onSmall: () -> Unit, onMove: () -> Unit, onMoved: () -> Unit, onHide: () -> Unit, f: FocusController = app.focus, onPage: () -> Unit) {
    // without a see-through window its corners cannot be round
    val shape = if (!clear) androidx.compose.ui.graphics.RectangleShape else Corners.Window
    val move = Modifier.pointerInput(Unit) { detectDragGestures(onDragStart = { onMove() }, onDragEnd = onMoved, onDragCancel = onMoved) { change, _ -> change.consume() } }
    val face = f.face(); val small = pillWidth(face.clock); val px = with(LocalDensity.current) { small.roundToPx() }
    Box(Modifier.grows(from) { px }.glass(Lc, shape, Lc.glassBar).then(move)) {
        FocusIsland(
            open, face, FocusDo(f::press, f::end, onPage, onHide, { setOpen(false) }), "Hide the timer window",
            Modifier.size(FOCUS_BAR_WIDTH, FOCUS_BAR_HEIGHT), Modifier.size(small, FOCUS_PILL_HEIGHT), still = !clear, onSmall = onSmall,
        ) { setOpen(true) }
    }
}

private fun screens(): List<Rectangle> = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds } }.getOrDefault(emptyList())
private fun main(): Rectangle = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrDefault(Rectangle(0, 0, 1240, 820))

/** Where the small window stands, kept on this computer. */
internal object FocusWindowPlace {
    private const val KEY = "desktop.focus"
    private const val GAP = 20
    fun load(prefs: UiPrefs): Point? = prefs.get(KEY)?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 }?.let { Point(it[0], it[1]) }
    fun save(prefs: UiPrefs, at: Point) = prefs.set(KEY, "${at.x},${at.y}")

    /** [from] made as large as [to]: it keeps the edges that are nearest to the edges of its screen, so it grows into the free room, and all of it stays on that screen. */
    fun grown(from: Rectangle, to: Dimension, screens: List<Rectangle>): Rectangle {
        val on = screens.find { it.contains(from.centerX, from.centerY) } ?: return Rectangle(from.location, to)
        val x = if (from.centerX > on.centerX) from.x + from.width - to.width else from.x
        val y = if (from.centerY > on.centerY) from.y + from.height - to.height else from.y
        return Rectangle(x.coerceIn(on.x, maxOf(on.x, on.x + on.width - to.width)), y.coerceIn(on.y, maxOf(on.y, on.y + on.height - to.height)), to.width, to.height)
    }

    /** [saved] while all of the window is on one of the [screens], pushed back in from an edge; else low on the right of the [main] one, above the task bar. */
    fun fit(saved: Point?, width: Int, height: Int, screens: List<Rectangle>, main: Rectangle): Point {
        val on = saved?.let { p -> screens.find { it.contains(p.x + width / 2, p.y + height / 2) } }
            ?: return Point(main.x + main.width - width - GAP, main.y + main.height - height - GAP)
        return Point(saved.x.coerceIn(on.x, maxOf(on.x, on.x + on.width - width)), saved.y.coerceIn(on.y, maxOf(on.y, on.y + on.height - height)))
    }
}
