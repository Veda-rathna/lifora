package com.lifora.app.ui.components

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.hypot
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaColors
import com.lifora.app.ui.theme.glass
import com.lifora.app.ui.theme.glassRim

/*
 * The parts of the glass look that are the same on every device. What needs the device itself (blur, sheets, dialogs, the page with a
 * floating header) is in Glass.kt, once for the phone and once for the computer.
 */

/** Height the floating tab bar covers at the bottom; pages keep this much free under their last row. */
val LocalBottomBar = compositionLocalOf { 0.dp }

/** Room at the top of a page for the focus timer that stands there (phones only). */
val LocalTopRoom = compositionLocalOf { 0.dp }

/**
 * The page colour with two soft lights, so clear glass has something to catch. On a light page both stand near the top. On a dark one they stand in opposite corners and
 * reach the middle, so the gradient is seen on the whole page. [window]: the size of what the lights belong to, for a part at its top left that covers only some of it.
 */
fun Modifier.ambient(c: LiforaColors, window: Size? = null): Modifier = drawBehind {
    drawRect(c.bg)
    val all = window ?: size
    fun light(color: Color, at: Offset, reach: Float) = drawRect(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center = at, radius = reach.coerceAtLeast(1f)))
    if (c.light) {
        light(c.glowA, Offset(all.width * .08f, 0f), all.minDimension * .95f)
        light(c.glowB, Offset(all.width * .98f, all.minDimension * .18f), all.minDimension * .8f)
    } else {
        // together no longer than from one corner to the other: where they meet the page is never lighter than in the middle of one of them (LooksTest measures there)
        val across = hypot(all.width, all.height)
        light(c.glowA, Offset(all.width * .08f, 0f), across * .62f)
        light(c.glowB, Offset(all.width * .98f, all.height * .92f), across * .5f)
    }
}

/** False where the shell already lights the whole window (side rail beside the page), so there is no seam between the two. */
val LocalOwnLight = compositionLocalOf { true }

/** The background every page draws. */
@Composable
fun Modifier.pageLight(): Modifier = if (LocalOwnLight.current) ambient(Lc) else this

/** The press of the reference buttons: under the finger the glass swells a little and springs back. */
@Composable
fun Modifier.swell(source: InteractionSource, by: Float = .05f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 1f + by else 1f, move(spring(dampingRatio = .42f, stiffness = 520f)), label = "swell")
    return graphicsLayer { scaleX = s; scaleY = s }
}

/** A plain box for a value that must not trigger redraws. */
private class Holder<T>(var value: T)

/** Where a tab sits inside its track, in pixels. */
data class TabSpot(val x: Int, val width: Int)

/** The chosen tab's pill, the same everywhere: a clear light shape with the glass rim. Draws at [x], centred in height. */
fun DrawScope.glassPill(c: LiforaColors, x: Float, width: Float, height: Float) {
    if (width <= 0f) return
    val r = CornerRadius(height / 2)
    val line = .8.dp.toPx()
    translate(x, (size.height - height) / 2) {
        drawRoundRect(c.pill, Offset.Zero, Size(width, height), r)
        drawRoundRect(glassRim(c), Offset(line / 2, line / 2), Size(width - line, height - line), r, style = Stroke(line))
    }
}

/** The travelling pill of the reference tabs: it glides from the old tab to the chosen one. [content] draws the labels. */
@Composable
fun GlassTravel(at: Any?, spot: () -> TabSpot?, height: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = Lc
    val go = remember { Animatable(1f) }
    val from = remember { mutableStateOf<TabSpot?>(null) }
    val shown = remember { mutableStateOf(at) }
    val now = rememberUpdatedState(at)
    val lastDrawn = remember { Holder<TabSpot?>(null) }
    LaunchedEffect(at) {
        if (shown.value == at) return@LaunchedEffect
        // where the pill is right now: still the old tab, or on its way there
        from.value = lastDrawn.value; go.snapTo(0f); shown.value = at
        go.animateTo(1f, move(spring(dampingRatio = .86f, stiffness = 420f)))
    }
    Box(modifier.drawBehind {
        // read while drawing, so the pill follows its tab in the same frame. A tab that has only just come up from "More"
        // has no place yet: the pill waits where it was instead of blinking
        val live = spot()
        val p = if (live == null || shown.value != now.value) lastDrawn.value ?: live else {
            val start = from.value ?: live
            TabSpot(lerp(start.x.toFloat(), live.x.toFloat(), go.value).toInt(), lerp(start.width.toFloat(), live.width.toFloat(), go.value).toInt().coerceAtLeast(0))
        }
        if (p != null) { lastDrawn.value = p; glassPill(c, p.x.toFloat(), p.width.toFloat(), height.toPx()) }
    }, content = content)
}

/**
 * A page with a floating glass [header]. The content scrolls underneath, so the header's buttons and tabs bend it.
 * [content] must add the given padding (top: under the header, bottom: clear of the tab bar) to its scrolling content.
 */
@Composable
fun GlassPage(modifier: Modifier = Modifier, header: @Composable ColumnScope.() -> Unit, content: @Composable BoxScope.(PaddingValues) -> Unit) =
    GlassPage(null, modifier, header) { _, pad -> content(pad) }

/** Light from above on a pop-up: a bright rim that fades downwards. */
fun Modifier.popupGlass(c: LiforaColors, shape: Shape): Modifier =
    drawBehind { drawRect(Brush.verticalGradient(listOf(c.gloss.copy(alpha = c.gloss.alpha * .86f), c.gloss.copy(alpha = 0f)), endY = minOf(size.height, 160.dp.toPx()))) }
        .border(1.dp, Brush.verticalGradient(listOf(c.rimHi, c.rimLo, Color.Transparent)), shape)

/** The panel of a pop-up, also used when a screenshot draws one inside the page. */
@Composable
fun GlassPanel(modifier: Modifier = Modifier, shape: Shape = Corners.Window, content: @Composable () -> Unit) {
    Surface(modifier, shape = shape, color = popupColor(), contentColor = Lc.ink) { Box(Modifier.popupGlass(Lc, shape)) { content() } }
}

/** The dark layer a screenshot draws behind an inline pop-up. */
val ScrimColor = Color.Black.copy(alpha = .45f)
