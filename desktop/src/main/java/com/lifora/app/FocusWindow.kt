package com.lifora.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.awt.SwingWindow
import com.lifora.app.domain.Focus
import com.lifora.app.platform.MouseMove
import com.lifora.app.platform.Zoom
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.FocusController
import com.lifora.app.ui.shell.FocusToggle
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.PillButton
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.endLabel
import com.lifora.app.ui.shell.tone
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
internal val FOCUS_BAR_HEIGHT = 140.dp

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

/** What stands in the window: what the time is for and when it ends, the time, the buttons, and a bar that fills up. A click beside the buttons calls [onOpen]. */
@Composable
internal fun FocusWidget(app: AppController, clear: Boolean, onMove: () -> Unit, onMoved: () -> Unit, onHide: () -> Unit, f: FocusController = app.focus, onOpen: () -> Unit) {
    val t = f.timer; val c = Lc
    // without a see-through window its corners cannot be round
    val shape = if (clear) Corners.Window else androidx.compose.ui.graphics.RectangleShape
    val task = if (t.mode == Focus.FOCUS) app.state.tasks.find { it.id == t.taskId }?.title else null
    val name = task ?: when (t.mode) { Focus.FOCUS -> "Focus"; Focus.SHORT -> "Short break"; else -> "Long break" }
    val state = if (!t.running) "Paused" else f.until?.let { "until $it" }
    Column(
        Modifier.fillMaxSize().glass(c, shape, c.glassBar)
            .pointerInput(Unit) { detectDragGestures(onDragStart = { onMove() }, onDragEnd = onMoved, onDragCancel = onMoved) { change, _ -> change.consume() } }
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Open the Focus page", role = Role.Button, onClick = onOpen)
            .semantics { contentDescription = "Focus timer: $name, ${f.spoken}" }
            .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (state != null) Text(state, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, softWrap = false)
            PillButton(Icons.Outlined.Close, "Hide the timer window", 32.dp, onClick = onHide)
        }
        Row(Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(f.clock, Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge.copy(fontSize = if (f.clock.length > 5) 36.sp else 44.sp, lineHeight = 50.sp, letterSpacing = (-1).sp, fontFeatureSettings = "tnum"), color = if (t.running) c.ink else c.muted, maxLines = 1, softWrap = false)
            PillButton(Icons.Filled.Stop, f.endLabel, 44.dp, Modifier.background(c.wash(.1f)), onClick = f::end)
            Spacer(Modifier.width(10.dp))
            FocusToggle(f, 52.dp)
        }
        Canvas(Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp).height(6.dp)) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(c.line2, cornerRadius = r)
            if (f.progress > 0f) drawRoundRect(f.tone(c), size = Size((size.width * f.progress).coerceAtLeast(size.height), size.height), cornerRadius = r)
        }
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

    /** [saved] while all of the window is on one of the [screens], pushed back in from an edge; else low on the right of the [main] one, above the task bar. */
    fun fit(saved: Point?, width: Int, height: Int, screens: List<Rectangle>, main: Rectangle): Point {
        val on = saved?.let { p -> screens.find { it.contains(p.x + width / 2, p.y + height / 2) } }
            ?: return Point(main.x + main.width - width - GAP, main.y + main.height - height - GAP)
        return Point(saved.x.coerceIn(on.x, maxOf(on.x, on.x + on.width - width)), saved.y.coerceIn(on.y, maxOf(on.y, on.y + on.height - height)))
    }
}
