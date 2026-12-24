package com.lifora.app.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Focus
import com.lifora.app.platform.TOUCH
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaColors
import kotlin.math.roundToInt

/** Where the small timer bar stands: 0..1 of the free room from the left and from the top, so it fits every size of screen. */
data class FloatSpot(val x: Float, val y: Float) {
    /** Moved by [dx], [dy] pixels in [roomX] by [roomY] pixels of free room; never past an edge. */
    fun moved(dx: Float, dy: Float, roomX: Int, roomY: Int) =
        FloatSpot((x + dx / roomX.coerceAtLeast(1)).coerceIn(0f, 1f), (y + dy / roomY.coerceAtLeast(1)).coerceIn(0f, 1f))
    override fun toString() = "$x,$y"

    companion object {
        /** Kept on this device. */
        const val KEY = "lifora.focus.bar"
        /** Low on the right: over no title and no button of a page. */
        val START = FloatSpot(1f, 1f)
        fun of(text: String?): FloatSpot {
            val n = text?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 2 && it.all { v -> v in 0f..1f } } ?: return START
            return FloatSpot(n[0], n[1])
        }
    }
}

/**
 * The focus timer while another page is open: a small bar over the page. A finger moves it anywhere between the edges ([room] keeps the tab bar and the phone's own
 * bars free) and it stays there. [message]: a message stands at the bottom, so a bar down there makes room for it.
 */
@Composable
fun FocusFloat(app: AppController, room: PaddingValues, message: Boolean, modifier: Modifier = Modifier, look: @Composable () -> Modifier) {
    var spot by remember { mutableStateOf(FloatSpot.of(app.prefs.get(FloatSpot.KEY))) }
    // pixels the bar can move, known once it is measured
    val free = remember { intArrayOf(1, 1) }
    val up by animateDpAsState(if (message && spot.y > .85f) 64.dp else 0.dp, tween(220), label = "make room")
    AnimatedVisibility(app.focusAway, modifier.fillMaxSize().padding(room), enter = fadeIn(tween(200)) + scaleIn(tween(200), .9f), exit = fadeOut(tween(150)) + scaleOut(tween(150), .9f)) {
        Box(Modifier.layout { bar, c ->
            val p = bar.measure(c.copy(minWidth = 0, minHeight = 0))
            free[0] = c.maxWidth - p.width; free[1] = c.maxHeight - p.height
            layout(c.maxWidth, c.maxHeight) { p.place((spot.x * free[0]).roundToInt(), ((spot.y * free[1]) - up.toPx()).roundToInt().coerceAtLeast(0)) }
        }.pointerInput(Unit) {
            detectDragGestures(onDragEnd = { app.prefs.set(FloatSpot.KEY, "$spot") }, onDragCancel = { app.prefs.set(FloatSpot.KEY, "$spot") }) { change, by ->
                change.consume(); spot = spot.moved(by.x, by.y, free[0], free[1])
            }
        }) { FocusPill(app.focus, look()) { app.open(Place.FOCUS) } }
    }
}

/** What the bar says when the timer has just ended and it fades away: the same as a moment ago. */
private class LastWords { var clock = ""; var label = ""; var part = 0f }

/** The bar itself: pause or go on, the time, and while paused a button to end. A tap on the time calls [onOpen]. */
@Composable
fun FocusPill(f: FocusController, look: Modifier, onOpen: () -> Unit) {
    val t = f.timer
    val c = Lc
    val last = remember { LastWords() }
    if (f.active) { last.clock = f.clock; last.part = f.progress; last.label = if (!t.running) "Paused" else if (t.mode == Focus.FOCUS) "Focus" else "Break" }
    Row(look.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 3.5.dp.toPx(); val arc = Size(size.width - w, size.height - w)
                drawArc(c.line2, 0f, 360f, false, Offset(w / 2, w / 2), arc, style = Stroke(w))
                if (last.part > 0f) drawArc(f.tone(c), -90f, 360f * last.part, false, Offset(w / 2, w / 2), arc, style = Stroke(w, cap = StrokeCap.Round))
            }
            FocusToggle(f, 38.dp, 52.dp)
        }
        val words = "${last.label}, ${f.spoken}"
        Column(Modifier.clip(Corners.Pill).clickable(role = Role.Button, onClickLabel = "Open the Focus page", onClick = onOpen).heightIn(min = TOUCH).padding(start = 10.dp, end = 16.dp).semantics(mergeDescendants = true) { contentDescription = "Focus timer: $words" }, verticalArrangement = Arrangement.Center) {
            Text(last.clock, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"), color = c.ink, maxLines = 1, softWrap = false)
            Text(last.label, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelSmall, color = c.muted, maxLines = 1, softWrap = false)
        }
        if (f.active && !t.running) PillButton(Icons.Filled.Stop, f.endLabel, onClick = f::end)
    }
}

/** The colour of the running period: the main colour, a break in green. */
fun FocusController.tone(c: LiforaColors): Color = if (timer.mode == Focus.FOCUS) c.accent else c.ok

/** What ending the period now does. */
val FocusController.endLabel: String get() = if (timer.mode == Focus.FOCUS) "End and save" else "Skip break"

/** Pause or go on: the one filled button of the timer, wherever it is shown. A finger may be a little beside it, up to [reach]. */
@Composable
fun FocusToggle(f: FocusController, size: Dp, reach: Dp = size) {
    val on = f.timer.running; val c = Lc
    Box(Modifier.size(reach).clip(Corners.Pill).clickable(role = Role.Button) { if (on) f.pause() else f.start() }.semantics { contentDescription = if (on) "Pause focus timer" else "Resume focus timer" }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).background(f.tone(c), Corners.Pill), contentAlignment = Alignment.Center) {
            Icon(if (on) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, Modifier.size(size * .55f), tint = c.onAccent)
        }
    }
}

/** A round quiet button beside it. */
@Composable
fun PillButton(icon: ImageVector, label: String, size: Dp = TOUCH, look: Modifier = Modifier, onClick: () -> Unit) =
    Box(Modifier.size(size).clip(Corners.Pill).then(look).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint = Lc.muted)
    }
