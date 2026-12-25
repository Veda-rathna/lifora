package com.lifora.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.screen
import com.lifora.app.ui.theme.Accent
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.Hsv
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LocalLiforaColors
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.lookColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private val HUES = (0..12).map { Color.hsv(it * 30f % 360f, 1f, 1f) }

/** All colours in a circle, starting at the right with red. */
fun rainbow(): Brush = Brush.sweepGradient(HUES)

/** The colour at [p] on a wheel of [w] x [h]: which one from the direction, how strong from the way to the edge. The very middle is white. */
internal fun wheelAt(p: Offset, w: Int, h: Int, now: Hsv): Hsv {
    val far = hypot(p.x - w / 2f, p.y - h / 2f) / (min(w, h) / 2f)
    if (far < .05f) return now.copy(strength = 0f)
    // [turnAt] starts at the top, the wheel at the right
    return now.copy(hue = (turnAt(p, w, h) * 360f + 270f) % 360f, strength = far.coerceAtMost(1f))
}

/** Any colour, picked on a wheel and made lighter or darker below it. The box wears the colour at once, so its own button shows how it will look. */
@Composable
fun ColourDialog(title: String, start: Color, onClose: () -> Unit, onRemove: (() -> Unit)? = null, onPick: (Color) -> Unit) {
    GlassDialog(onClose) { ColourPanel(title, start, onClose, onRemove, onPick) }
}

/** The inside of [ColourDialog]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColourPanel(title: String, start: Color, onClose: () -> Unit, onRemove: (() -> Unit)? = null, onPick: (Color) -> Unit) {
    // from white or grey the slider would only make greys: a new colour begins with a clear blue
    val first = remember { Hsv.of(start).let { if (it.strength < .1f && onRemove == null) Hsv(212f, .62f, 1f) else it } }
    var hue by rememberSaveable { mutableFloatStateOf(first.hue) }
    var strength by rememberSaveable { mutableFloatStateOf(first.strength) }
    var bright by rememberSaveable { mutableFloatStateOf(first.light) }
    val now = Hsv(hue, strength, bright)
    val page = Lc
    val worn = remember(now, page.light) { lookColors(Appearance.look, page.light, Accent.of(now.color)) }
    val changed = worn.accent != Accent.of(now.color).dark
    val cfg = screen()
    val low = cfg.screenHeightDp < 640
    val beside = cfg.screenHeightDp < 560 && cfg.screenHeightDp < cfg.screenWidthDp
    val wheel: @Composable () -> Unit = { Wheel(now, if (low) 184 else 232) { hue = it.hue; strength = it.strength } }
    val rest: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            Text("Brightness", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            Brightness(now) { bright = it }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).background(worn.accent, CircleShape).border(1.dp, Lc.line2, CircleShape))
            Column {
                Text(now.words(), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (!changed) (if (Appearance.look.plain) "Colours the whole app." else "Used for buttons, ticks and bars.") else if (page.light) "Shown a little darker, so you can see it well." else "Shown a little lighter, so you can see it well.",
                    style = MaterialTheme.typography.bodySmall, color = Lc.muted, minLines = 2,
                )
            }
        }
    }
    CompositionLocalProvider(LocalLiforaColors provides worn) {
        Column(
            Modifier.widthIn(max = if (beside) 520.dp else 340.dp).verticalScroll(rememberScrollState()).padding(Space.lg),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth().semantics { heading() })
            if (beside) Row(horizontalArrangement = Arrangement.spacedBy(Space.xl), verticalAlignment = Alignment.CenterVertically) {
                wheel()
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.md)) { rest() }
            } else { wheel(); rest() }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End)) {
                if (onRemove != null) GhostButton("Remove", { onRemove(); onClose() }, danger = true)
                GhostButton("Cancel", onClose)
                PrimaryButton("Save", { onPick(now.color); onClose() })
            }
        }
    }
}

@Composable
private fun Wheel(value: Hsv, size: Int, onChange: (Hsv) -> Unit) {
    val c = Lc
    val now by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    var focused by remember { mutableStateOf(false) }
    fun turn(by: Float) = change(now.copy(hue = (now.hue + by + 360f) % 360f))
    fun stronger(by: Float) = change(now.copy(strength = (now.strength + by).coerceIn(0f, 1f)))
    Canvas(
        // the room round the wheel is for the ring of the chosen colour, which may stand on its edge
        Modifier.size(size.dp).semantics {
            contentDescription = "Colour wheel"
            stateDescription = value.words()
            progressBarRangeInfo = ProgressBarRangeInfo(value.hue, 0f..360f, 35)
            setProgress { change(now.copy(hue = it.coerceIn(0f, 359f))); true }
            customActions = listOf(CustomAccessibilityAction("Stronger") { stronger(.1f); true }, CustomAccessibilityAction("Paler") { stronger(-.1f); true })
        }.onFocusChanged { focused = it.isFocused }.onKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown) when (e.key) {
                Key.DirectionRight -> { turn(5f); true }
                Key.DirectionLeft -> { turn(-5f); true }
                Key.DirectionUp -> { stronger(.05f); true }
                Key.DirectionDown -> { stronger(-.05f); true }
                else -> false
            } else false
        }.focusable().pointerInput(Unit) {
            awaitEachGesture {
                fun take(p: Offset) = change(wheelAt(p, this.size.width, this.size.height, now))
                val down = awaitFirstDown(); down.consume(); take(down.position)
                while (true) {
                    val e = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    e.consume()
                    if (!e.pressed) break
                    take(e.position)
                }
            }
        },
    ) {
        val r = this.size.minDimension / 2
        val edge = r - 10.dp.toPx()
        drawCircle(rainbow(), edge)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), center, edge), edge)
        if (value.light < 1f) drawCircle(Color.Black.copy(alpha = 1f - value.light), edge)
        if (focused) drawCircle(c.ink, r - 2.dp.toPx(), style = Stroke(2.dp.toPx()))
        val a = value.hue * PI.toFloat() / 180f
        val at = Offset(center.x + cos(a) * value.strength * edge, center.y + sin(a) * value.strength * edge)
        ring(value.color, at, 12.dp.toPx())
    }
}

/** The mark on the chosen colour: seen on every colour, because its white ring has a dark edge. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.ring(color: Color, at: Offset, r: Float) {
    drawCircle(Color.Black.copy(alpha = .35f), r + 1.dp.toPx(), at)
    drawCircle(Color.White, r, at)
    drawCircle(color, r - 3.dp.toPx(), at)
}

/** From dark to the full colour. Never quite black: every black looks the same. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Brightness(value: Hsv, onChange: (Float) -> Unit) = Slider(
    value.light.coerceIn(DARKEST, 1f), onChange, Modifier.fillMaxWidth().semantics { contentDescription = "Brightness" }, valueRange = DARKEST..1f,
    thumb = { Canvas(Modifier.size(26.dp).shadow(2.dp, CircleShape)) { ring(value.color, center, 12.dp.toPx()) } },
    track = { Box(Modifier.fillMaxWidth().height(14.dp).background(Brush.horizontalGradient(listOf(value.copy(light = DARKEST).color, value.copy(light = 1f).color)), CircleShape).border(1.dp, Lc.line2, CircleShape)) },
)

private const val DARKEST = .15f
