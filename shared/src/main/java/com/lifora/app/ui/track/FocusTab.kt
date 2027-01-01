package com.lifora.app.ui.track

import androidx.compose.material.icons.outlined.Tune
import kotlinx.coroutines.launch
import com.lifora.app.ui.components.FixedWords
import com.lifora.app.ui.components.move
import com.lifora.app.ui.components.tight
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.WallTile
import com.lifora.app.ui.components.MoveWall
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.ui.components.Choice
import com.lifora.app.ui.components.ChoiceBox
import com.lifora.app.platform.pageKeys
import com.lifora.app.platform.onWheel
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Areas
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Focus
import com.lifora.app.domain.InputsParse
import com.lifora.app.domain.JsCompat
import com.lifora.app.domain.LocalDay
import com.lifora.app.model.State
import com.lifora.app.model.TaskStatus
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.screen
import com.lifora.app.platform.uses24Hours
import com.lifora.app.ui.components.BarChart
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassForm
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.GlassTabs
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.LengthDialog
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.OptionSheet
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.StatItem
import com.lifora.app.ui.components.StatPanel
import com.lifora.app.ui.components.TimeDialog
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.components.turnAt
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.FocusController
import com.lifora.app.ui.shell.finishTask
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.pressRow
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.glass
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

internal fun startTime(iso: String): String = try {
    DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()).format(java.time.OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()))
} catch (_: Exception) {
    try { DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()).format(Instant.parse(iso).atZone(ZoneId.systemDefault())) } catch (_: Exception) { "" }
}

/** The moment [ms] as the phone shows times ("12:23 PM" or "12:23"). */
private fun clockIn(ms: Long, h24: Boolean): String {
    val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
    return if (h24) hm else InputsParse.formatTime(hm)
}

/** Focus sub-tab, driven by the app's [FocusController]: the timer, what it is for, then what was done. */
internal fun LazyListScope.focusItems(columns: Int, state: State, app: AppController) {
    if (hasRoom(columns)) return item("focus-wall") {
        var all by rememberSaveable { mutableStateOf(false) }
        MoveWall("focus", buildList<WallTile> {
            add("timer" to { FocusCard(state, app) })
            add("on" to {
                Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    FocusingOn(state, app)
                    if (state.focusSessions.isNotEmpty()) FocusTotals(state)
                    if (app.focus.timer.kind == Focus.POMODORO) TimerLengths(state, app)
                }
            })
            if (state.focusSessions.isNotEmpty()) {
                add("latest" to { FocusLatestCard(state, app) { all = true } })
                add("days" to { FocusDaysCard(state) })
                add("most" to { FocusTopCard(state) })
            }
        }, columns)
        if (all) GlassForm("Focus history", { all = false }, messages = true) { FocusHistory(state, app) }
    }
    item("focus-wall") {
        var sheet by rememberSaveable { mutableStateOf("") }
        MoveWall("focus", buildList<WallTile> {
            add("timer" to { FocusCard(state, app) })
            add("on" to { FocusingOn(state, app, area = false) })
            add("options" to {
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    OpensRow("Timer options", if (app.focus.timer.kind == Focus.POMODORO) "Life area and Pomodoro lengths" else "Life area", Icons.Outlined.Tune) { sheet = "options" }
                    // nothing to count before the first session
                    if (state.focusSessions.isNotEmpty()) OpensRow(
                        "History and stats", "Today ${Focus.fmtDuration(Focus.focusToday(state.focusSessions, Dates.today()))}, this week ${Focus.fmtDuration(weekMinutes(state))}", Icons.Outlined.BarChart,
                    ) { sheet = "history" }
                }
            })
        }, 1, gap = Space.sm)
        if (sheet == "options") GlassForm("Timer options", { sheet = "" }) {
            LCard(Modifier.fillMaxWidth()) { LifeAreaRow(state, app) }
            if (app.focus.timer.kind == Focus.POMODORO) TimerLengths(state, app)
        }
        if (sheet == "history") GlassForm("History and stats", { sheet = "" }, messages = true) { FocusStats(state); FocusHistory(state, app) }
    }
}

/** A row that opens a page of its own. */
@Composable
private fun OpensRow(title: String, about: String, icon: ImageVector, onClick: () -> Unit) = ListRow(
    title, meta = about, metaLines = 2, onClick = onClick, leading = { Icon(icon, null, Modifier.size(20.dp), tint = Lc.muted) },
    trailing = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.padding(end = Space.sm), tint = Lc.muted) },
)

@Composable
private fun FocusTotals(state: State) = StatPanel(listOf(
    StatItem("Focused today", Focus.fmtDuration(Focus.focusToday(state.focusSessions, Dates.today()))),
    StatItem("This week", Focus.fmtDuration(weekMinutes(state))),
))

private fun weekMinutes(state: State): Int {
    val from = CalendarRules.weekStart(Dates.today())
    return state.focusSessions.filter { LocalDay.of(it.start) >= from }.sumOf { it.minutes }
}

private val KINDS = listOf(Focus.TIMER to "Timer", Focus.POMODORO to "Pomodoro", Focus.FLOW to "Count up")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusCard(state: State, app: AppController) {
    val f = app.focus
    val t = f.timer
    val mode = t.mode
    val small = screen().screenWidthDp < 360
    val tone = if (mode == Focus.FOCUS) Lc.accent else Lc.ok
    val length = (f.length / 60_000).toInt()
    // the length under the finger while the handle is dragged; written once on release
    var drag by remember { mutableStateOf<Int?>(null) }
    // the wheel and the arrow keys: shown at once, written when they rest
    var turns by remember { mutableStateOf(0) }
    val settable = !f.active && !t.countsUp
    val turn = { steps: Int, fine: Boolean -> if (settable) { drag = Focus.wheelMinutes(drag ?: length, steps, fine); turns++ } }
    val settle = { drag?.let { if (it != length) f.setLength(it) }; drag = null }
    LaunchedEffect(turns) { if (turns > 0) { delay(400); settle() } }
    val go = { settle(); if (t.running) f.pause() else f.start() }
    var picking by rememberSaveable { mutableStateOf(false) }
    var ending by rememberSaveable { mutableStateOf(false) }
    val h24 = uses24Hours()
    LCard(Modifier.fillMaxWidth().pageKeys(go, turn), padding = PaddingValues(horizontal = if (small) 12.dp else 18.dp, vertical = 18.dp)) {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (mode != Focus.FOCUS) Text(if (mode == Focus.SHORT) "Short break" else "Long break", style = MaterialTheme.typography.titleSmall, color = tone)
                Ring(f, drag, { drag = it }, { f.setLength(it); drag = null }, if (IS_COMPUTER && screen().screenHeightDp < 620) 176.dp else if (small) 196.dp else 232.dp, tone, h24, turn, { picking = true }) { ending = true }
                if (t.kind == Focus.POMODORO) Row(Modifier.semantics { contentDescription = "Round ${(t.round % Focus.ROUNDS) + 1} of ${Focus.ROUNDS}" }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0 until Focus.ROUNDS) Box(Modifier.size(22.dp, 4.dp).clip(CircleShape).background(if (i < t.round % Focus.ROUNDS) tone else Lc.muted.copy(alpha = .4f)))
                }
                if (!f.active) {
                    if (mode == Focus.FOCUS) FixedWords { GlassTabs(KINDS, t.kind, { settle(); f.setKind(it) }, Modifier.fillMaxWidth(), stretch = true, radio = true) }
                    if (t.countsUp) Text("Counts up until you finish, then offers a break to match.", style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = TextAlign.Center)
                    else Lengths(mode, length, drag != null, f) { picking = true }
                }
                val big = Modifier.fillMaxWidth().heightIn(min = if (IS_COMPUTER) 44.dp else 58.dp)
                if (t.running) PrimaryButton("Pause", go, big, icon = Icons.Outlined.Pause)
                else PrimaryButton(
                    if (f.active) "Resume" else if (t.countsUp) "Start session" else "Start ${if (mode == Focus.FOCUS) "session" else "break"} \u00b7 ${Focus.fmtDuration(drag ?: length)}",
                    go, big, icon = Icons.Outlined.PlayArrow,
                )
                if (f.active || mode != Focus.FOCUS) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    if (mode == Focus.FOCUS) SecondaryButton(if (t.countsUp) "Finish" else "Stop and save", { f.stop() }, icon = Icons.Outlined.Stop)
                    else SecondaryButton("Skip break", { f.skip() }, icon = Icons.Outlined.SkipNext)
                    if (f.active) SecondaryButton("Reset", { f.reset() })
                }
            }
            if (t.running) GlassIconButton(Icons.Outlined.Fullscreen, "Show only the timer", { app.calm.show() },
                // a click would give it the keyboard, and Space belongs to Pause
                Modifier.align(Alignment.TopEnd).focusProperties { canFocus = !IS_COMPUTER })
        }
    }
    if (picking) LengthDialog(if (mode == Focus.FOCUS) "Focus length" else "Break length", length, { picking = false }, { m -> if (m > 0) "Ends at ${clockIn(System.currentTimeMillis() + m * 60_000L, h24)}" else null }) { f.setLength(it) }
    if (ending) TimeDialog("End at", InputsParse.minToHm(nowMinutes() + length), h24, { ending = false }, fine = true) { hm ->
        val m = Focus.minutesUntil(nowMinutes(), InputsParse.hmToMin(hm))
        if (m <= Focus.MAX_MIN) f.setLength(m) else app.toast("Pick a time within the next 12 hours")
    }
}

private fun nowMinutes(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

/** The ring. Before the start its handle can be dragged to any minute up to two hours; afterwards it shows the time passed. */
@Composable
private fun Ring(f: FocusController, drag: Int?, onDrag: (Int) -> Unit, onSet: (Int) -> Unit, box: Dp, tone: Color, h24: Boolean, onTurn: (Int, Boolean) -> Unit, onClock: () -> Unit, onEndTime: () -> Unit) {
    val t = f.timer
    val c = Lc
    val touch = LocalHapticFeedback.current
    val settable = !f.active && !t.countsUp
    val length = (f.length / 60_000).toInt()
    val shown = drag ?: length
    val turnTo = if (settable) (shown.toFloat() / Focus.RING_MIN).coerceAtMost(1f) else f.progress
    // a phone's handle is under the finger; the steps of a wheel run into each other
    val turn = if (IS_COMPUTER) animateFloatAsState(turnTo, spring(stiffness = 1100f), label = "ring").value else turnTo
    val clock = if (settable) Focus.fmtClock(shown * 60_000L) else f.clock
    val label = if (t.mode == Focus.FOCUS) "Focus" else if (t.mode == Focus.SHORT) "Short break" else "Long break"
    val lengthNow by rememberUpdatedState(length)
    val dragTo by rememberUpdatedState(onDrag)
    val dropAt by rememberUpdatedState(onSet)
    // "Ends at" moves on while nothing runs
    var wall by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(t.running) { while (true) { wall = System.currentTimeMillis(); delay(1000L * (60 - LocalTime.now().second)) } }
    Box(
        Modifier.size(box).semantics {
            contentDescription = if (settable) "$label, ${Focus.fmtDuration(shown)}" else "$label, ${f.spoken}"
            if (settable) {
                progressBarRangeInfo = ProgressBarRangeInfo(shown.coerceAtMost(Focus.RING_MIN).toFloat(), 1f..Focus.RING_MIN.toFloat(), Focus.RING_MIN - 2)
                setProgress { dropAt(it.roundToInt().coerceIn(1, Focus.RING_MIN)); true }
            }
        }.onWheel(settable, onTurn).pointerInput(settable) {
            if (settable) awaitEachGesture {
                val down = awaitFirstDown()
                // only the handle takes the finger, so the page still scrolls from anywhere else on the ring
                val r = size.width / 2f - 7.dp.toPx()
                val a = 2 * PI * (lengthNow.toFloat() / Focus.RING_MIN).coerceAtMost(1f)
                val knob = Offset(size.width / 2f + r * sin(a).toFloat(), size.height / 2f - r * cos(a).toFloat())
                if ((down.position - knob).getDistance() > 30.dp.toPx()) return@awaitEachGesture
                down.consume()
                var at = lengthNow
                var moved = false
                while (true) {
                    val e = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!moved && (e.position - down.position).getDistance() > viewConfiguration.touchSlop / 2) moved = true
                    if (moved && e.pressed) {
                        val n = Focus.ringMinutes(at, turnAt(e.position, size.width, size.height))
                        if (n != at) { at = n; touch.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick); dragTo(n) }
                    }
                    e.consume()
                    if (!e.pressed) break
                }
                if (at != lengthNow) dropAt(at)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val st = 10.dp.toPx(); val pad = 7.dp.toPx(); val r = size.minDimension / 2 - pad
            val arc = Size(r * 2, r * 2)
            drawArc(c.line2, 0f, 360f, false, Offset(pad, pad), arc, style = Stroke(st))
            for (i in 0 until 24) {
                val a = i * PI / 12
                val long = i % 6 == 0
                val far = r - 15.dp.toPx(); val near = far - (if (long) 8.dp else 5.dp).toPx()
                val dir = Offset(sin(a).toFloat(), -cos(a).toFloat())
                drawLine(c.muted.copy(alpha = if (long) .7f else .4f), center + dir * near, center + dir * far, (if (long) 2.dp else 1.5.dp).toPx(), StrokeCap.Round)
            }
            if (turn > 0f) drawArc(tone, -90f, 360f * turn, false, Offset(pad, pad), arc, style = Stroke(st, cap = StrokeCap.Round))
            if (settable) {
                val a = 2 * PI * turn
                val knob = Offset(center.x + r * sin(a).toFloat(), center.y - r * cos(a).toFloat())
                if (drag != null) drawCircle(tone.copy(alpha = .22f), 20.dp.toPx(), knob)
                drawCircle(c.panel, 14.dp.toPx(), knob)
                drawCircle(tone, 12.dp.toPx(), knob)
                drawCircle(c.panel, 4.5.dp.toPx(), knob)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // drawn to fit the ring, so it does not grow with the text size
            val part by animateFloatAsState(if (clock.length > 5) .165f else .22f, tween(200), label = "clock")
            val size = with(LocalDensity.current) { (box * part).toSp() }
            val line = with(LocalDensity.current) { (box * .264f).toSp() }
            Text(clock, style = MaterialTheme.typography.displaySmall.copy(fontFamily = if (IS_COMPUTER) com.lifora.app.ui.theme.Inter else null, fontSize = size, lineHeight = line, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), maxLines = 1, softWrap = false,
                modifier = if (IS_COMPUTER && settable) Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = "Choose the length", onClick = onClock) else Modifier)
            val note = if (t.countsUp) (if (!f.active) "No end time" else if (t.running) "Counting up" else "Paused")
                else if (f.active && !t.running) "Paused"
                else "Ends at ${clockIn(if (t.running) t.endsAt ?: wall else wall + shown * 60_000L, h24)}"
            Box(
                Modifier.heightIn(min = 40.dp).then(if (settable) Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Choose the end time", onClick = onEndTime) else Modifier).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { FixedWords { Text(note, style = MaterialTheme.typography.bodyMedium, color = Lc.muted, textAlign = TextAlign.Center) } }
        }
    }
}

/**
 * Ready lengths, "Custom" (the clock face, any minute) and the lengths the person saved. [value] is the length that is set:
 * while the ring's handle is [dragging] nothing here follows the finger, or it would flicker at every ready length passed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Lengths(mode: String, value: Int, dragging: Boolean, f: FocusController, onCustom: () -> Unit) {
    val picks = if (mode == Focus.FOCUS) listOf(15, 25, 45, 60) else if (mode == Focus.SHORT) listOf(3, 5, 10) else listOf(10, 15, 20, 30)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        FixedWords {
            GlassTabs(
                picks.map { it to "$it" } + (0 to "Custom"), if (value in picks && !dragging) value else 0, { if (it == 0) onCustom() else f.setLength(it) },
                Modifier.fillMaxWidth(), stretch = true, radio = true, description = { if (it == 0) "Custom length" else "$it min" },
            )
        }
        val saved = if (mode == Focus.FOCUS) f.saved.filter { it !in picks } else emptyList()
        val canSave = mode == Focus.FOCUS && value !in picks
        // what the last chip said, so its words do not change while it fades away
        val isSaved = remember { booleanArrayOf(false) }
        if (canSave) isSaved[0] = value in saved
        AnimatedVisibility(saved.isNotEmpty() || canSave, enter = fadeIn(tween(220, 60)) + expandVertically(move(tween(260))), exit = fadeOut(tween(140)) + shrinkVertically(move(tween(240)))) {
            FlowRow(Modifier.fillMaxWidth().padding(top = Space.xs), horizontalArrangement = Arrangement.Center) {
                for (m in saved) Box(Modifier.padding(horizontal = 4.dp)) {
                    QuickChip(Focus.fmtDuration(m), Icons.Outlined.Bookmark, m == value && !dragging, "Saved timer, ${Focus.fmtDuration(m)}") { f.setLength(m) }
                }
                AnimatedVisibility(canSave, enter = fadeIn(tween(220, 60)) + expandHorizontally(move(tween(260))), exit = fadeOut(tween(140)) + shrinkHorizontally(move(tween(240)))) {
                    Crossfade(isSaved[0], Modifier.padding(horizontal = 4.dp), tween(180), label = "save") { kept ->
                        if (kept) QuickChip("Remove", Icons.Outlined.BookmarkRemove, false, "Remove saved timer, ${Focus.fmtDuration(value)}") { f.forgetLength(value) }
                        else QuickChip("Save timer", Icons.Outlined.BookmarkAdd, false, "Save ${Focus.fmtDuration(value)} timer") { f.saveLength(value) }
                    }
                }
            }
        }
    }
}

/** A small glass chip with an icon; a long name ends in dots. */
@Composable
private fun QuickChip(text: String, icon: ImageVector, on: Boolean, description: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = Space.tap).clickable(role = Role.Button, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description; selected = on },
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.heightIn(min = 38.dp).glass(Lc, CircleShape, if (on) Lc.pill else Lc.field).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, Modifier.size(16.dp), tint = if (on) Lc.ink else Lc.quiet)
            Text(text, Modifier.widthIn(max = 200.dp), style = MaterialTheme.typography.labelLarge, color = if (on) Lc.ink else Lc.quiet, maxLines = if (tight()) 3 else 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** What the session is for: a task or a free session, one tap for what is due, and with [area] the life area it counts for. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusingOn(state: State, app: AppController, area: Boolean = true) {
    val f = app.focus
    val ref = Dates.today()
    val tasks = state.tasks.filter { it.status == TaskStatus.ACTIVE }.sortedWith { a, b -> JsCompat.localeCompare(a.dueDate ?: "9999", b.dueDate ?: "9999") }.take(80)
    val task = state.tasks.find { it.id == f.timer.taskId }
    val byTask = Focus.minutesByTask(state.focusSessions)
    var pickTask by rememberSaveable { mutableStateOf(false) }
    LCard(Modifier.fillMaxWidth()) {
        Text("What are you focusing on?", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).pressRow(Modifier.clickable(role = Role.Button, onClickLabel = "Choose a task") { pickTask = true }),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Box(Modifier.size(44.dp).clip(Corners.Pill).background(Lc.panel3), contentAlignment = Alignment.Center) {
                Icon(if (task == null) Icons.Outlined.Timer else Icons.Outlined.TaskAlt, null, Modifier.size(22.dp), tint = Lc.ink)
            }
            Column(Modifier.weight(1f)) {
                Text(task?.title ?: "Free session", style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val spent = task?.let { byTask[it.id] } ?: 0
                Text(if (task == null) "No task" else if (spent > 0) "${Focus.fmtDuration(spent)} so far" else "No focus time yet", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
            Icon(Icons.Outlined.UnfoldMore, null, tint = Lc.muted)
        }
        // due today or late: the likely ones, without opening the list
        val quick = if (f.timer.running) emptyList() else tasks.filter { val d = it.dueDate; d != null && d <= ref && it.id != task?.id }.take(2)
        if (quick.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(if (tight()) Space.sm else 0.dp)) {
            for (q in quick) QuickChip(q.title, Icons.Outlined.Add, false, "Focus on ${q.title}") { f.setTask(q.id) }
        }
        if (task != null && f.timer.mode != Focus.FOCUS) SecondaryButton("Mark \u201c${task.title}\u201d done", {
            app.finishTask(task.id, now = true)
            f.setTask(null)
        }, icon = Icons.Outlined.Check)
        if (area) {
            Box(Modifier.padding(top = Space.sm).fillMaxWidth().height(1.dp).background(Lc.line))
            LifeAreaRow(state, app)
        }
    }
    val pick = { id: String -> f.setTask(id.ifEmpty { null }); pickTask = false }
    if (pickTask && IS_COMPUTER) ChoiceBox("What are you focusing on?", taskChoices(state, tasks, byTask, ref, uses24Hours()), f.timer.taskId ?: "", { pickTask = false }, pick)
    else if (pickTask) OptionSheet("What are you focusing on?", listOf("" to "Free session (no task)") + tasks.map { t -> t.id to (t.title + (byTask[t.id]?.takeIf { it > 0 }?.let { " (${Focus.fmtDuration(it)})" } ?: "")) }, f.timer.taskId ?: "", { pickTask = false }, onPick = pick)
}

/** The life area a session counts for: the one of its task, or one that is picked here. */
@Composable
private fun LifeAreaRow(state: State, app: AppController) {
    val f = app.focus
    var pickArea by rememberSaveable { mutableStateOf(false) }
    val task = state.tasks.find { it.id == f.timer.taskId }
    val own = Areas.areaById(state, task?.areaId)
    val area = own ?: Areas.areaById(state, f.timer.areaId)
    Row(
        Modifier.fillMaxWidth().heightIn(min = Space.tap).then(if (own == null) Modifier.clickable(role = Role.Button) { pickArea = true } else Modifier).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Icon(Icons.AutoMirrored.Outlined.Label, null, Modifier.size(20.dp), tint = Lc.muted)
        Text("Life area", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        if (area != null) Box(Modifier.size(8.dp).clip(CircleShape).background(parseHexColor(area.color)))
        Text(area?.name ?: "No area", style = MaterialTheme.typography.bodyMedium)
        if (own == null) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Lc.muted)
    }
    if (pickArea) OptionSheet("Life area", listOf("" to "No area") + Areas.visibleAreas(state).map { it.id to it.name }, f.timer.areaId ?: "", { pickArea = false }, Areas.visibleAreas(state).associate { it.id to parseHexColor(it.color) }) {
        f.setArea(it.ifEmpty { null }); pickArea = false
    }
}

/** The tasks to focus on, by when they are due, each with its day, its life area and the time it has had. */
@Composable
private fun taskChoices(state: State, tasks: List<com.lifora.app.model.Task>, spent: Map<String, Int>, today: String, h24: Boolean): List<Choice> =
    listOf(Choice("", "Free session", "No task, only the timer", icon = Icons.Outlined.Timer)) + tasks.sortedBy { (it.dueDate ?: "9999") + (it.dueTime ?: "99") }.map { t ->
        val due = t.dueDate
        val days = due?.let { Dates.diffDays(today, it) }
        val area = Areas.areaById(state, t.areaId)
        val time = t.dueTime?.takeIf { it.isNotEmpty() }?.let { if (h24) it else InputsParse.formatTime(it) }
        // the title above says "Today" already
        val day = if (days == null || days == 0 && (time != null || area != null)) null else if (days in -1..1) Dates.relative(due, today).replaceFirstChar { it.uppercase() } else Dates.nice(due)
        Choice(
            t.id, t.title, listOfNotNull(day, time, area?.name).joinToString(" \u00b7 ").ifEmpty { null }, spent[t.id]?.takeIf { it > 0 }?.let { Focus.fmtDuration(it) },
            Icons.Outlined.TaskAlt, area?.let { parseHexColor(it.color) },
            if (days == null) "No date" else if (days < 0) "Late" else if (days == 0) "Today" else if (days <= 7) "Next 7 days" else "Later", days != null && days < 0,
        )
    }

/** The last seven days, and what the time went to. */
@Composable
internal fun FocusStats(state: State) {
    val ref = Dates.today()
    val days = (6 downTo 0).map { Dates.addDays(ref, -it) }
    val byDay = state.focusSessions.groupBy { LocalDay.of(it.start) }
    val mins = days.map { d -> byDay[d].orEmpty().sumOf { it.minutes } }
    StatPanel(listOf(
        StatItem("Today", Focus.fmtDuration(mins.last())), StatItem("This week", Focus.fmtDuration(weekMinutes(state))),
        StatItem("Last 7 days", Focus.fmtDuration(mins.sum())), StatItem("A day on average", Focus.fmtDuration(Math.round(mins.sum() / 7.0).toInt())),
    ))
    BarChart(mins.map { it.toFloat() }, labels = days.map { Dates.toLocal(it).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()) }, color = Lc.accent,
        description = "Focus minutes, last 7 days: " + days.zip(mins).joinToString { (d, m) -> "${Dates.short(d)} $m" })
    val top = days.flatMap { byDay[it].orEmpty() }.groupBy { it.title }.map { (k, v) -> k to v.sumOf { it.minutes } }.sortedByDescending { it.second }.take(5)
    if (top.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        CardTitle("Most time in the last 7 days")
        for ((title, m) in top) Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = if (tight()) 3 else 1, overflow = TextOverflow.Ellipsis)
            Text(Focus.fmtDuration(m), style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        }
    }
}

/** Past sessions by day, newest first. A tap on one tells more, and deletes it if it is wrong. */
@Composable
internal fun FocusHistory(state: State, app: AppController) {
    var shown by rememberSaveable { mutableStateOf(30) }
    val all = newestFirst(state.focusSessions)
    if (all.isEmpty()) Text("No sessions yet", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    for ((day, list) in all.take(shown).groupBy { LocalDay.of(it.start) }) Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text((if (day == Dates.today()) "Today" else Dates.nice(day)), style = MaterialTheme.typography.titleSmall)
        for (x in list) ListRow(x.title, meta = startTime(x.start) + if (x.completed) "" else " \u00b7 stopped early", amount = Focus.fmtDuration(x.minutes), onClick = { openSession(app, x) })
    }
    if (all.size > shown) GhostButton("Show more", { shown += 30 }, Modifier.fillMaxWidth())
}

/** A past session: when it was and how long, with "Delete session" for a wrong one. */
internal fun openSession(app: AppController, x: com.lifora.app.model.FocusSession) {
    app.scope.launch {
        val text = "${Dates.nice(LocalDay.of(x.start), true)}, ${startTime(x.start)}. ${Focus.fmtDuration(x.minutes)}" + if (x.completed) "." else ", stopped early."
        if (app.ask(x.title, text, ok = "Delete session", cancel = "Close", danger = true)) deleteSession(app, x)
    }
}

/** Deletes a session, with Undo. */
internal fun deleteSession(app: AppController, x: com.lifora.app.model.FocusSession) {
    app.delete("Session deleted") { st -> st.copy(focusSessions = st.focusSessions.filter { it.id != x.id }) }
}

internal fun startKey(iso: String): String = try {
    java.time.OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).toLocalTime().toString()
} catch (_: Exception) { iso.drop(10) }

/** The Pomodoro lengths, each set on the clock face. */
@Composable
private fun TimerLengths(state: State, app: AppController) {
    val s = state.settings
    var pick by rememberSaveable { mutableStateOf("") }
    val rows = listOf(Triple(Focus.FOCUS, "Focus", s.focusMin ?: 25), Triple(Focus.SHORT, "Short break", s.shortBreakMin ?: 5), Triple(Focus.LONG, "Long break", s.longBreakMin ?: 15))
    LCard(Modifier.fillMaxWidth()) {
        CardTitle("Pomodoro lengths")
        for ((mode, name, min) in rows) Row(
            Modifier.fillMaxWidth().heightIn(min = Space.tap).clickable(role = Role.Button) { pick = mode }.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(Focus.fmtDuration(min), style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Lc.muted)
        }
        Text("A long break comes after every ${Focus.ROUNDS} focus sessions.", style = MaterialTheme.typography.bodySmall, color = Lc.faint)
    }
    rows.find { it.first == pick }?.let { (mode, name, min) -> LengthDialog("$name length", min, { pick = "" }) { app.focus.setSetting(mode, it) } }
}
