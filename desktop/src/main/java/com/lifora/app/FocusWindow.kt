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
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.glass
import java.awt.GraphicsDevice
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Rectangle
import kotlin.math.roundToInt

/** The size of the window, as large as the app is drawn. */
internal val FOCUS_BAR_WIDTH = 320.dp
internal val FOCUS_BAR_HEIGHT = FOCUS_CARD

/**
 * The focus timer in a small window of its own that stays above every other program. It is there while the timer is in use and its page is not in front of the
 * person: another page is open ([AppController.focusAway]), another program is in front (not [front]), or Lifora is minimised or closed to the tray. The mouse moves it, and it opens
 * where it was left. Closing it hides it until the Focus page was seen again or the timer ended.
 */
@Composable
fun FocusWindow(app: AppController?, prefs: UiPrefs, front: Boolean) {
    app ?: return
    val away = app.focusAway || !front && app.focus.active
    var hidden by remember(app) { mutableStateOf(false) }
    LaunchedEffect(away) { if (!away) hidden = false }
    if (!away || hidden) return
    val scale = Zoom.system * Zoom.percent / 100f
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
            val width = (FOCUS_BAR_WIDTH.value * scale).roundToInt(); val height = (FOCUS_BAR_HEIGHT.value * scale).roundToInt()
            if (w.width != width || w.height != height) {
                w.setSize(width, height)
                w.location = FocusWindowPlace.fit(FocusWindowPlace.load(prefs), width, height, screens(), main())
            }
        },
    ) {
        val real = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(real.density * scale, real.fontScale)) {
            LiforaTheme(clear) {
                FocusWidget(app, clear, onMove = { MouseMove.start(window) }, onMoved = { FocusWindowPlace.save(prefs, window.location) }, onHide = { hidden = true }) { app.open(Place.FOCUS); showWindow() }
            }
        }
    }
}

/** What stands in the window. */
@Composable
internal fun FocusWidget(app: AppController, clear: Boolean, onMove: () -> Unit, onMoved: () -> Unit, onHide: () -> Unit, f: FocusController = app.focus, onOpen: () -> Unit) {
    // without a see-through window its corners cannot be round
    val shape = if (clear) Corners.Window else androidx.compose.ui.graphics.RectangleShape
    val move = Modifier.pointerInput(Unit) { detectDragGestures(onDragStart = { onMove() }, onDragEnd = onMoved, onDragCancel = onMoved) { change, _ -> change.consume() } }
    FocusCard(f.face(), FocusDo(f::press, f::end, onOpen, onHide), Modifier.fillMaxSize().glass(Lc, shape, Lc.glassBar).then(move), "Hide the timer window")
}

private fun screens(): List<Rectangle> = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds } }.getOrDefault(emptyList())
private fun main(): Rectangle = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrDefault(Rectangle(0, 0, 1240, 820))

/** Where the small window stands, kept on this computer. */
internal object FocusWindowPlace {
    private const val KEY = "desktop.focus"
    private const val GAP = 20
    fun load(prefs: UiPrefs): Point? = prefs.get(KEY)?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 }?.let { Point(it[0], it[1]) }
    fun save(prefs: UiPrefs, at: Point) = prefs.set(KEY, "${at.x},${at.y}")

    /** [saved] while all of the window is on one of the [screens], pushed back in from an edge; else low on the right of the [main] one, above the task bar. */
    fun fit(saved: Point?, width: Int, height: Int, screens: List<Rectangle>, main: Rectangle): Point {
        val on = saved?.let { p -> screens.find { it.contains(p.x + width / 2, p.y + height / 2) } }
            ?: return Point(main.x + main.width - width - GAP, main.y + main.height - height - GAP)
        return Point(saved.x.coerceIn(on.x, maxOf(on.x, on.x + on.width - width)), saved.y.coerceIn(on.y, maxOf(on.y, on.y + on.height - height)))
    }
}
