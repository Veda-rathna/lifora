package com.lifora.app.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Focus
import com.lifora.app.domain.InputsParse
import com.lifora.app.platform.BackHandler
import com.lifora.app.platform.HideBars
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.KeepAwake
import com.lifora.app.platform.hiddenMouse
import com.lifora.app.platform.uses24Hours
import com.lifora.app.ui.components.kept
import com.lifora.app.ui.components.move
import com.lifora.app.ui.components.pageEnter
import com.lifora.app.ui.components.pageExit
import com.lifora.app.ui.theme.Inter
import com.lifora.app.ui.theme.LiforaColors
import com.lifora.app.ui.theme.LocalLiforaColors
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.calmColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/** How many boxes stand over the page. Every pop-up of the app calls [OverPage]. */
object Boxes { var open by mutableIntStateOf(0) }

/** Call inside a pop-up: while it is there the page under it is not alone on the screen. */
@Composable
fun OverPage() = DisposableEffect(Unit) { Boxes.open++; onDispose { Boxes.open-- } }

/** The always-on timer: whether the person wants it by itself, and whether it is there now. Kept on this device. */
@Stable
class CalmTimer(private val prefs: UiPrefs) {
    /** It comes by itself after [CALM_AFTER] seconds without a touch. The button on the Focus page opens it either way. */
    var auto by mutableStateOf(prefs.get(KEY) != "0")
        private set
    fun allow(on: Boolean) { auto = on; prefs.set(KEY, if (on) null else "0") }

    var shown by mutableStateOf(false)
        private set
    fun show() { shown = true }
    fun leave() { touches++; shown = false }

    /** Goes up with every touch, movement of the mouse and key. Not a state: nothing is drawn anew for it. */
    internal var touches = 0

    /** A key was pressed. True when it only took the timer away, so it must do nothing else. */
    fun key(): Boolean { touches++; return shown.also { shown = false } }

    private companion object { const val KEY = "lifora.focus.calm" }
}

/** Seconds without a touch until the timer has the screen for itself. */
const val CALM_AFTER = 20

/**
 * On everything the shell draws: notices each touch, each key and each real movement of the mouse, and takes nothing from the page. Only the key that takes the timer
 * away goes no further, on a computer; the keys of a phone are those for its volume.
 */
fun Modifier.noticesTouch(calm: CalmTimer): Modifier = onPreviewKeyEvent { IS_COMPUTER && it.type == KeyEventType.KeyDown && calm.key() }.pointerInput(calm) {
    awaitPointerEventScope {
        var at = Offset.Unspecified
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val p = e.changes.first().position
            // a page that changes under a mouse that stands still sends movements too
            if (p != at || e.type == PointerEventType.Press || e.type == PointerEventType.Scroll) calm.touches++
            at = p
        }
    }
}

/** On what lies under the always-on timer: a screen reader does not read it meanwhile. */
fun Modifier.underCalm(calm: CalmTimer): Modifier = if (calm.shown) clearAndSetSemantics { } else this

/**
 * The timer alone on a black screen, like an Always On Display: while it runs, its page is open and nobody touches anything. The shell draws it over everything.
 * A tap, a key or the mouse takes it away, and the same touch does nothing else. A phone's screen stays on meanwhile.
 */
@Composable
fun FocusCalm(app: AppController) {
    val calm = app.calm; val f = app.focus
    val cycle = LocalLifecycleOwner.current.lifecycle
    val life by cycle.currentStateAsState()
    val can = f.timer.running && app.tab == Tab.TRACK && app.showing == Place.FOCUS && life.isAtLeast(Lifecycle.State.STARTED) &&
        Boxes.open == 0 && app.add == null && app.modal == null && app.asking == null && !AppLock.locked
    val shown = calm.shown && can
    // somebody who moves through the page with a screen reader touches nothing for a long time
    val reader = LocalAccessibilityManager.current
    // coming back to Lifora is like a touch: the page is there first. Nothing is drawn anew while it is away, so [can] may not notice that it was.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { calm.leave() }
    LaunchedEffect(can, calm.shown) { if (!can) calm.leave() }
    LaunchedEffect(can, shown, calm.auto, reader) {
        if (!can || shown || !calm.auto) return@LaunchedEffect
        val wait = reader?.calculateRecommendedTimeoutMillis(CALM_AFTER * 1000L, containsControls = true) ?: (CALM_AFTER * 1000L)
        var quiet = 0L; var seen = calm.touches
        while (quiet < wait) {
            delay(1000)
            if (calm.touches != seen || !cycle.currentState.isAtLeast(Lifecycle.State.STARTED)) { seen = calm.touches; quiet = 0 } else quiet += 1000
        }
        calm.show()
    }
    // a phone would switch its screen off before the timer comes; a computer's screen is only kept on while the timer is what it shows
    KeepAwake(if (IS_COMPUTER) shown && LocalWindowInfo.current.isWindowFocused else can && (calm.auto || shown))
    HideBars(shown)
    BackHandler(shown) { calm.leave() }
    AnimatedVisibility(shown, Modifier.fillMaxSize(), enter = pageEnter, exit = pageExit) {
        // black in every look: it is dark in the room, and a screen with its own light then uses almost no power
        CompositionLocalProvider(LocalLiforaColors provides calmColors()) {
            Box(Modifier.fillMaxSize().background(LocalLiforaColors.current.bg).then(if (shown) Modifier.hiddenMouse().takesTouch(calm) else Modifier)) { CalmFace(app, shown) }
        }
    }
}

/** Any touch, or the mouse once it has really moved, takes the timer away and goes no further. */
private fun Modifier.takesTouch(calm: CalmTimer): Modifier = pointerInput(calm) {
    awaitPointerEventScope {
        var from = Offset.Unspecified; var since = 0L
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val c = e.changes.first()
            e.changes.forEach { it.consume() }
            when (e.type) {
                PointerEventType.Release, PointerEventType.Scroll -> { calm.leave(); return@awaitPointerEventScope }
                PointerEventType.Enter, PointerEventType.Move -> if (!c.pressed) {
                    // the hand that pressed the button still leaves the mouse
                    if (from == Offset.Unspecified) { from = c.position; since = c.uptimeMillis }
                    if (c.uptimeMillis - since < SETTLE_MS) from = c.position
                    else if ((c.position - from).getDistance() > 12.dp.toPx()) { calm.leave(); return@awaitPointerEventScope }
                }
            }
        }
    }
}
private const val SETTLE_MS = 1200L

/** Where the picture stands, a little elsewhere every minute, so nothing burns into the screen. */
private val DRIFT = listOf(0 to 0, 8 to -6, 12 to 4, 4 to 12, -6 to 8, -12 to 0, -8 to -10, 2 to -12)
internal fun drift(ms: Long): Pair<Int, Int> = DRIFT[(ms / 60_000 % DRIFT.size).toInt()]

/** The time as this device writes it, "14:05" or "2:05 PM". */
private fun wallClock(ms: Long, h24: Boolean): String =
    DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())).let { if (h24) it else InputsParse.formatTime(it) }

@Composable
private fun CalmFace(app: AppController, shown: Boolean) {
    val f = app.focus; val t = f.timer; val c = LocalLiforaColors.current; val h24 = uses24Hours()
    // while it fades away it keeps its last words: the next period may have begun
    val now = kept(shown, f.now)
    val face = kept(shown, f.face())
    val under = kept(shown, if (t.countsUp) "Counting up" else t.endsAt?.let { "Ends at ${wallClock(it, h24)}" }.orEmpty())
    val today = Focus.focusToday(app.state.focusSessions, Dates.today())
    val about = kept(shown, listOfNotNull(
        "Round ${t.round % Focus.ROUNDS + 1} of ${Focus.ROUNDS}".takeIf { t.kind == Focus.POMODORO && t.mode == Focus.FOCUS },
        "${Focus.fmtDuration(today)} today".takeIf { today > 0 },
    ).joinToString(" \u00b7 "))
    val (dx, dy) = drift(now)
    val x by animateFloatAsState(dx.toFloat(), move(tween(2400)), label = "drift x")
    val y by animateFloatAsState(dy.toFloat(), move(tween(2400)), label = "drift y")

    var hint by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(5000); hint = false }

    Box(Modifier.fillMaxSize().clearAndSetSemantics {
        heading(); role = Role.Button
        contentDescription = "${face.name}, ${face.spoken}. ${under}. The time is ${wallClock(now, h24)}."
        onClick("Back to the Focus page") { app.calm.leave(); true }
    }) {
        BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { translationX = x * density; translationY = y * density }.padding(horizontal = 28.dp, vertical = 52.dp), contentAlignment = Alignment.Center) {
            if (maxWidth > maxHeight && maxHeight < 420.dp) Row(horizontalArrangement = Arrangement.spacedBy(Space.xxl), verticalAlignment = Alignment.CenterVertically) {
                Dial(face, under, minOf(this@BoxWithConstraints.maxHeight, this@BoxWithConstraints.maxWidth * .5f), c)
                Column(Modifier.weight(1f, fill = false).widthIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(Space.xl)) { Wall(now, h24, c, Alignment.Start); What(face.name, about, c, TextAlign.Start) }
            } else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xxl)) {
                Wall(now, h24, c, Alignment.CenterHorizontally)
                // the words take what they need, the dial has the rest
                BoxWithConstraints(Modifier.weight(1f, fill = false), contentAlignment = Alignment.Center) { Dial(face, under, minOf(maxWidth, maxHeight, 420.dp), c) }
                What(face.name, about, c, TextAlign.Center)
            }
        }
        AnimatedVisibility(hint, Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), enter = pageEnter, exit = pageExit) {
            Text(if (IS_COMPUTER) "Move the mouse to go back" else "Tap to go back", style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
    }
}

/** What time and day it is. */
@Composable
private fun Wall(now: Long, h24: Boolean, c: LiforaColors, side: Alignment.Horizontal) = Column(horizontalAlignment = side) {
    Text(wallClock(now, h24), style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), color = c.ink.copy(alpha = .86f))
    Text(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()).format(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())), style = MaterialTheme.typography.bodyMedium, color = c.muted)
}

/** What it is for, and how the day goes. */
@Composable
private fun What(name: String, about: String, c: LiforaColors, side: TextAlign) = Column(horizontalAlignment = if (side == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
    Text(name, Modifier.widthIn(max = 480.dp), style = MaterialTheme.typography.titleMedium, color = c.ink.copy(alpha = .86f), textAlign = side, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (about.isNotEmpty()) Text(about, style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = side)
}

/** The ring of the Focus page, thin, with the clock in it. All of it is drawn to fit [box], whatever the size of the words. */
@Composable
private fun Dial(face: FocusFace, under: String, box: Dp, c: LiforaColors) = Box(Modifier.size(box), contentAlignment = Alignment.Center) {
    val tone = if (face.focus) c.accent else c.ok
    Canvas(Modifier.fillMaxSize()) {
        val w = 4.dp.toPx(); val arc = Size(size.width - w, size.height - w); val at = Offset(w / 2, w / 2)
        drawArc(c.wash(.1f), 0f, 360f, false, at, arc, style = Stroke(w))
        if (face.part > 0f) drawArc(tone.copy(alpha = .86f), -90f, 360f * face.part, false, at, arc, style = Stroke(w, cap = StrokeCap.Round))
    }
    val d = LocalDensity.current
    fun part(p: Float) = with(d) { (box * p).toSp() }
    val big = if (face.clock.length > 5) .19f else .27f
    Text(face.clock, style = MaterialTheme.typography.displaySmall.copy(fontFamily = Inter, fontSize = part(big), lineHeight = part(big * 1.2f), fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), color = c.ink, maxLines = 1, softWrap = false)
    Text(under, Modifier.offset(y = box * .21f), style = MaterialTheme.typography.bodyMedium.copy(fontSize = part(.055f), lineHeight = part(.075f)), color = c.muted, maxLines = 1, softWrap = false)
}
