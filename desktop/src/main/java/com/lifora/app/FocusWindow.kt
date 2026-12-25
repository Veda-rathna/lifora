package com.lifora.app

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.awt.SwingWindow
import com.lifora.app.domain.Focus
import com.lifora.app.platform.MouseMove
import com.lifora.app.platform.Zoom
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.FocusController
import com.lifora.app.ui.shell.FOCUS_CARD
import com.lifora.app.ui.shell.FocusCard
import com.lifora.app.ui.shell.FocusDo
import com.lifora.app.ui.shell.FocusPill
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.glass
import java.awt.Dimension
import java.awt.GraphicsDevice
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Rectangle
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
    // where the pill stands; the opened card grows from there
    var spot by remember { mutableStateOf<Point?>(null) }
    val scale = Zoom.system * Zoom.percent / 100f
    val small = pillWidth(app.focus.clock)
    fun size(card: Boolean) = Dimension(((if (card) FOCUS_BAR_WIDTH else small).value * scale).roundToInt(), ((if (card) FOCUS_BAR_HEIGHT else FOCUS_PILL_HEIGHT).value * scale).roundToInt())
    val clear = remember { runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT) }.getOrDefault(false) }
    SwingWindow(
        visible = true,
        create = {
            ComposeWindow().apply {
                title = "Focus timer"
                // no place in the task bar of Windows, and the keyboard stays with the program the person works in
                type = java.awt.Window.Type.UTILITY
                isUndecorated = true; isTransparent = clear; isResizable = false; isAlwaysOnTop = true; focusableWindowState = false
            }
        },
        dispose = { it.dispose() },
        update = { w ->
            val to = size(open)
            if (w.size != to) {
                val pill = size(false)
                val at = spot ?: FocusWindowPlace.fit(FocusWindowPlace.load(prefs), pill.width, pill.height, screens(), main())
                if (spot == null) spot = at
                w.bounds = if (open) FocusWindowPlace.grown(Rectangle(at, pill), to, screens()) else Rectangle(at, to)
            }
        },
    ) {
        fun moved() {
            val at = if (open) FocusWindowPlace.grown(window.bounds, size(false), screens()).location else window.location
            spot = at; FocusWindowPlace.save(prefs, at)
        }
        val real = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(real.density * scale, real.fontScale)) {
            LiforaTheme(clear) {
                FocusWidget(app, clear, open, { open = it }, onMove = { MouseMove.start(window) }, onMoved = ::moved, onHide = { hidden = true; open = false }) { open = false; app.open(Place.FOCUS); showWindow() }
            }
        }
    }
}

/** What stands in the window: the pill, or the card when it is [open]. */
@Composable
internal fun FocusWidget(app: AppController, clear: Boolean, open: Boolean, setOpen: (Boolean) -> Unit, onMove: () -> Unit, onMoved: () -> Unit, onHide: () -> Unit, f: FocusController = app.focus, onPage: () -> Unit) {
    // without a see-through window its corners cannot be round
    val shape = if (!clear) androidx.compose.ui.graphics.RectangleShape else if (open) Corners.Window else Corners.Pill
    val move = Modifier.pointerInput(Unit) { detectDragGestures(onDragStart = { onMove() }, onDragEnd = onMoved, onDragCancel = onMoved) { change, _ -> change.consume() } }
    val all = Modifier.fillMaxSize().glass(Lc, shape, Lc.glassBar).then(move)
    if (open) FocusCard(f.face(), FocusDo(f::press, f::end, onPage, onHide, { setOpen(false) }), all, "Hide the timer window")
    else FocusPill(f.face(), all) { setOpen(true) }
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
