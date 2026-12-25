package com.lifora.app.ui.shell

import com.lifora.app.ui.components.move
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.Focus
import com.lifora.app.model.Settings
import com.lifora.app.platform.BackHandler
import com.lifora.app.platform.TOUCH
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Where the small timer bar stands: 0..1 of the free room from the left and from the top, so it fits every size of screen. */
data class FloatSpot(val x: Float, val y: Float) {
    /** Moved by [dx], [dy] pixels in [roomX] by [roomY] pixels of free room; never past an edge. */
    fun moved(dx: Float, dy: Float, roomX: Int, roomY: Int) =
        FloatSpot((x + dx / roomX.coerceAtLeast(1)).coerceIn(0f, 1f), (y + dy / roomY.coerceAtLeast(1)).coerceIn(0f, 1f))
    override fun toString() = "$x,$y"
    /** Let go near its own place, it goes there. */
    fun settled() = if (y < .07f && x in .25f..0.75f) START else this

    companion object {
        /** Kept on this device. */
        const val KEY = "lifora.focus.bar"
        /** At the top in the middle, right under the camera. There the pages make room for it ([ISLAND]), so it covers no title and no button. */
        val START = FloatSpot(.5f, 0f)
        fun of(text: String?): FloatSpot {
            val n = text?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 2 && it.all { v -> v in 0f..1f } } ?: return START
            return FloatSpot(n[0], n[1])
        }
    }
}

/** The room the pages leave at the top while the timer stands there. */
val ISLAND = 50.dp

/** Where the timer stands on this phone, and whether it is open. */
@Stable
class FocusSpot(private val app: AppController) {
    var at by mutableStateOf(FloatSpot.of(app.prefs.get(FloatSpot.KEY)))
        private set
    var open by mutableStateOf(false)
    /** It is in its own place at the top. */
    val docked: Boolean get() = app.focusAway && at == FloatSpot.START
    fun move(to: FloatSpot) { at = to }
    fun leave() { at = at.settled(); app.prefs.set(FloatSpot.KEY, "$at") }
}

/**
 * The focus timer while another page is open, made like a Dynamic Island: a small pill at the top with a ring and the clock. A tap opens it into the card with its buttons,
 * a tap beside it closes it again. A finger moves it anywhere between the edges ([room] keeps the tab bar and the phone's own bars free) and it stays there.
 * [message]: a message stands at the bottom, so a pill down there makes room for it.
 */
@Composable
fun FocusFloat(app: AppController, spot: FocusSpot, room: PaddingValues, message: Boolean, look: @Composable () -> Modifier) {
    // pixels it can move, known once it is measured
    val free = remember { intArrayOf(1, 1) }
    val up by animateDpAsState(if (message && spot.at.y > .85f) 64.dp else 0.dp, move(tween(220)), label = "make room")
    LaunchedEffect(app.focusAway, app.tab) { spot.open = false }
    BackHandler(spot.open && app.focusAway) { spot.open = false }
    if (spot.open && app.focusAway) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { spot.open = false } })
    AnimatedVisibility(app.focusAway, Modifier.fillMaxSize().padding(room), enter = fadeIn(tween(200)) + scaleIn(move(tween(200)), .9f), exit = fadeOut(tween(150)) + scaleOut(move(tween(150)), .9f)) {
        Box(Modifier.layout { bar, c ->
            val p = bar.measure(c.copy(minWidth = 0, minHeight = 0))
            free[0] = c.maxWidth - p.width; free[1] = c.maxHeight - p.height
            layout(c.maxWidth, c.maxHeight) { p.place((spot.at.x * free[0]).roundToInt(), ((spot.at.y * free[1]) - up.toPx()).roundToInt().coerceAtLeast(0)) }
        }.pointerInput(Unit) {
            detectDragGestures(onDragEnd = spot::leave, onDragCancel = spot::leave) { change, by -> change.consume(); spot.move(spot.at.moved(by.x, by.y, free[0], free[1])) }
        }.then(look())) {
            val f = app.focus
            FocusIsland(spot.open, f.face(), FocusDo(f::press, f::end, { app.open(Place.FOCUS) }, { spot.open = false }), "Close", Modifier.widthIn(max = 340.dp).height(FOCUS_CARD)) { spot.open = true }
        }
    }
}

/**
 * The pill that grows into the card and shrinks back, the same on every device. What is around it, such as the glass, grows with it. Where a small window holds it, the
 * window must be as large as the card before [open] turns true, and may be small again at [onSmall]; [grows] keeps the pill in its place meanwhile.
 * [still]: at once, for a window that cannot be see-through.
 */
@Composable
fun FocusIsland(open: Boolean, face: FocusFace, does: FocusDo, close: String, card: Modifier, pill: Modifier = Modifier, still: Boolean = false, onSmall: () -> Unit = {}, onOpen: () -> Unit) {
    val at = updateTransition(open, "island")
    val small by rememberUpdatedState(onSmall)
    LaunchedEffect(at.currentState, at.targetState) { if (!at.currentState && !at.targetState) small() }
    at.AnimatedContent(
        transitionSpec = {
            if (still) (EnterTransition.None togetherWith ExitTransition.None).using(null)
            else (fadeIn(tween(200, 50)) + scaleIn(move(tween(300)), .85f) togetherWith fadeOut(tween(110)) + scaleOut(move(tween(300)), .85f)) using SizeTransform(clip = false) { _, _ -> move(spring(.9f, 320f)) }
        },
        contentAlignment = Alignment.Center,
    ) { if (it) FocusCard(face, does, card, close) else FocusPill(face, pill, onOpen) }
}

/** For the island in a window as large as the card: the pill, [small] pixels wide, stands at [from], and all of it slides to the window's corner as it grows. */
fun Modifier.grows(from: () -> IntOffset, small: () -> Int): Modifier = layout { it, c ->
    val p = it.measure(c.copy(minWidth = 0, minHeight = 0))
    val left = 1f - ((p.width - small()).toFloat() / (c.maxWidth - small()).coerceAtLeast(1)).coerceIn(0f, 1f)
    layout(c.maxWidth, c.maxHeight) {
        p.place((from().x * left).roundToInt().coerceIn(0, c.maxWidth - p.width), (from().y * left).roundToInt().coerceIn(0, c.maxHeight - p.height))
    }
}

/** The height of the opened timer. */
val FOCUS_CARD = 140.dp

/** What the pill and the card say. */
@Immutable
data class FocusFace(
    val active: Boolean, val running: Boolean,
    /** A focus period, not a break. */
    val focus: Boolean,
    /** The task it is for, or "Focus". */
    val name: String,
    /** When it ends ("until 2:35 PM"), or "Paused"; null in Flowtime, which has no end. */
    val state: String?,
    val clock: String, val spoken: String,
    /** 0..1 of the period that has passed; Flowtime goes round once an hour. */
    val part: Float,
) {
    /** What ending the period now does. */
    val endLabel: String get() = if (focus) "End and save" else "Skip break"

    companion object {
        fun of(t: Focus.Timer, settings: Settings, task: String?, now: Long = System.currentTimeMillis()): FocusFace {
            val focus = t.mode == Focus.FOCUS
            val length = Focus.lengthMs(t, settings); val left = if (t.active) Focus.remaining(t, now) else length
            val clock = Focus.fmtClock(if (t.countsUp) (length - left) / 1000 * 1000 else left)
            val until = t.endsAt?.takeIf { !t.countsUp }?.let { "until " + DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()).format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }
            return FocusFace(
                t.active, t.running, focus, task?.takeIf { focus } ?: if (focus) "Focus" else if (t.mode == Focus.SHORT) "Short break" else "Long break",
                if (t.running) until else "Paused", clock, "$clock ${if (t.countsUp) "so far" else "left"}",
                if (t.countsUp) (length - left) % 3_600_000L / 3_600_000f else ((length - left).toFloat() / length.coerceAtLeast(1L)).coerceIn(0f, 1f),
            )
        }
    }
}

/** What the card's buttons do: pause or go on, end, open the Focus page, the cross, and [shrink] back into the pill where the cross takes the timer away instead. */
class FocusDo(val press: () -> Unit, val end: () -> Unit, val open: () -> Unit, val close: () -> Unit, val shrink: (() -> Unit)? = null)

/** A timer that has just ended keeps its last words while it fades away. */
private class LastFace { var face: FocusFace? = null }

@Composable
private fun kept(now: FocusFace): FocusFace { val last = remember { LastFace() }; if (now.active || last.face == null) last.face = now; return last.face!! }

/** The small pill: a ring that fills up and the clock. */
@Composable
fun FocusPill(now: FocusFace, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val f = kept(now); val c = Lc; val tone = f.tone(c)
    val words = "${if (!f.running) "Paused" else if (f.focus) "Focus" else "Break"}, ${f.spoken}"
    Row(
        modifier.clip(Corners.Pill).clickable(role = Role.Button, onClickLabel = "Open the timer", onClick = onOpen).height(TOUCH).widthIn(min = 132.dp).padding(start = 9.dp, end = 16.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Focus timer: $words" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 3.dp.toPx(); val arc = Size(size.width - w, size.height - w)
                drawArc(c.line2, 0f, 360f, false, Offset(w / 2, w / 2), arc, style = Stroke(w))
                if (f.part > 0f) drawArc(tone, -90f, 360f * f.part, false, Offset(w / 2, w / 2), arc, style = Stroke(w, cap = StrokeCap.Round))
            }
            Icon(if (f.running) Icons.Outlined.Timer else Icons.Filled.Pause, null, Modifier.size(15.dp), tint = tone)
        }
        Text(f.clock, Modifier.padding(start = 14.dp).clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = if (f.running) c.ink else c.muted, maxLines = 1, softWrap = false)
    }
}

/**
 * The timer as a card, the opened pill: what the time is for and when it ends, the clock, the buttons, and a bar that
 * fills up. A click beside the buttons opens the Focus page. [close] is the name of the cross.
 */
@Composable
fun FocusCard(now: FocusFace, does: FocusDo, modifier: Modifier, close: String) {
    val f = kept(now); val c = Lc
    Column(
        modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Open the Focus page", role = Role.Button, onClick = does.open)
            .semantics { contentDescription = "Focus timer: ${f.name}, ${f.spoken}" }
            .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(f.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (f.state != null) Text(f.state, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, softWrap = false)
            does.shrink?.let { PillButton(Icons.Outlined.CloseFullscreen, "Make the timer small", 32.dp, onClick = it) }
            PillButton(Icons.Outlined.Close, close, 32.dp, onClick = does.close)
        }
        Row(Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(f.clock, Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge.copy(fontSize = if (f.clock.length > 5) 36.sp else 44.sp, lineHeight = 50.sp, letterSpacing = (-1).sp, fontFeatureSettings = "tnum"), color = if (f.running) c.ink else c.muted, maxLines = 1, softWrap = false)
            PillButton(Icons.Filled.Stop, f.endLabel, 44.dp, Modifier.background(c.wash(.1f)), onClick = does.end)
            Spacer(Modifier.width(10.dp))
            FocusToggle(f, does.press)
        }
        Canvas(Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp).height(6.dp)) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(c.line2, cornerRadius = r)
            if (f.part > 0f) drawRoundRect(f.tone(c), size = Size((size.width * f.part).coerceAtLeast(size.height), size.height), cornerRadius = r)
        }
    }
}

/** The colour of the running period: the main colour, a break in green. */
private fun FocusFace.tone(c: LiforaColors): Color = if (focus) c.accent else c.ok

/** Pause or go on: the one filled button. */
@Composable
private fun FocusToggle(f: FocusFace, press: () -> Unit) =
    Box(Modifier.size(52.dp).clip(Corners.Pill).background(f.tone(Lc)).clickable(role = Role.Button, onClick = press).semantics { contentDescription = if (f.running) "Pause focus timer" else "Resume focus timer" }, contentAlignment = Alignment.Center) {
        Icon(if (f.running) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, Modifier.size(28.dp), tint = if (f.focus) Lc.onAccent else Lc.bg)
    }

/** A round quiet button beside it. */
@Composable
private fun PillButton(icon: ImageVector, label: String, size: Dp = TOUCH, look: Modifier = Modifier, onClick: () -> Unit) =
    Box(Modifier.size(size).clip(Corners.Pill).then(look).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint = Lc.muted)
    }
