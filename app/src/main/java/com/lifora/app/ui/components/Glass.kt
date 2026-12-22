package com.lifora.app.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaColors
import com.lifora.app.ui.theme.glass
import com.lifora.app.ui.theme.glassRim

/*
 * Liquid glass for Lifora, after https://liquidglass.onemorethink.dev: content sits on calm, plain panels and only the
 * CONTROLS are glass. Three strengths:
 *  - Modifier.liquidGlass: the real thing. It blurs and bends the page moving behind it (header buttons, section tabs,
 *    the tab bar). Needs something behind it, given by LocalGlassBackdrop. Android 13+ bends, 12 blurs, older phones
 *    get the painted look.
 *  - Modifier.glass (Theme.kt): painted glass for controls that sit inside the page (buttons, fields, chips). Cheap
 *    enough for long lists.
 *  - GlassSheet / GlassDialog: pop-ups. The page behind is blurred by the phone itself (Android 12+).
 */

/** What the glass above it bends: the page's own scrolling content. Null inside the page itself. */
val LocalGlassBackdrop = compositionLocalOf<Backdrop?> { null }

/** Height the floating tab bar covers at the bottom; pages keep this much free under their last row. */
val LocalBottomBar = compositionLocalOf { 0.dp }

val CAN_BLUR = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
/**
 * Bending and the lit rim are small shader programs (Android 13+). The phone is asked once whether it can compile one;
 * if not, the glass is blurred with a plain rim instead of crashing the app.
 */
private val CAN_BEND: Boolean by lazy {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runCatching {
        RuntimeShader("uniform shader content; layout(color) uniform half4 tint; half4 main(float2 p) { return content.eval(p) * tint; }")
    }.isSuccess
}
private val RIM get() = if (CAN_BEND) Highlight.Default else Highlight.Plain

/** The page colour with two very soft lights near the top, so clear glass has something to catch. */
fun Modifier.ambient(c: LiforaColors): Modifier = drawBehind {
    drawRect(c.bg)
    drawRect(Brush.radialGradient(listOf(c.glowA, Color.Transparent), center = Offset(size.width * .08f, 0f), radius = size.minDimension * .95f))
    drawRect(Brush.radialGradient(listOf(c.glowB, Color.Transparent), center = Offset(size.width * .98f, size.minDimension * .18f), radius = size.minDimension * .8f))
}

/** False where the shell already lights the whole window (side rail beside the page), so there is no seam between the two. */
val LocalOwnLight = compositionLocalOf { true }

/** The background every page draws. */
@Composable
fun Modifier.pageLight(): Modifier = if (LocalOwnLight.current) ambient(Lc) else this

/** Clear glass over [LocalGlassBackdrop]. Falls back to painted glass where there is nothing to bend or no blur. */
@Composable
fun Modifier.liquidGlass(shape: CornerBasedShape = CircleShape, tint: Color = Lc.glassClear, blur: Dp = 5.dp, bend: Dp = 16.dp): Modifier {
    val backdrop = LocalGlassBackdrop.current
    val c = Lc
    if (backdrop == null || !CAN_BLUR) return this.glass(c, shape, if (backdrop == null) c.glass else c.glassBar)
    return this.drawBackdrop(
        backdrop = backdrop, shape = { shape },
        effects = {
            vibrancy()
            blur(blur.toPx())
            if (CAN_BEND) lens(minOf(bend.toPx(), size.minDimension / 2.2f), minOf(bend.toPx() * 1.8f, size.minDimension))
        },
        highlight = { RIM.copy(alpha = .75f) },
        shadow = { Shadow(radius = 16.dp, color = Color.Black.copy(alpha = .28f)) },
        onDrawSurface = { drawRect(tint) },
    ).border(.8.dp, glassRim(c), shape)
}

/** The press of the reference buttons: under the finger the glass swells a little and springs back. */
@Composable
fun Modifier.swell(source: InteractionSource, by: Float = .05f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 1f + by else 1f, spring(dampingRatio = .42f, stiffness = 520f), label = "swell")
    return graphicsLayer { scaleX = s; scaleY = s }
}

/** A plain box for a value that must not trigger redraws. */
private class Holder<T>(var value: T)

/** Where a tab sits inside its track, in pixels. */
data class TabSpot(val x: Int, val width: Int)

/**
 * The travelling pill of the reference tabs. [content] draws the labels. At rest the pill is a flat light shape under the
 * chosen label; while it moves it swells into a clear lens that bends the labels it passes, then settles again.
 */
@Composable
fun GlassTravel(at: Any?, spot: () -> TabSpot?, height: Dp, modifier: Modifier = Modifier, pill: Color = Lc.pill, content: @Composable BoxScope.() -> Unit) {
    val c = Lc
    // [spot] may move by itself (a tab that widens to show its name): the pill then sticks to it. Only a new [at] travels.
    val go = remember { Animatable(1f) }
    val from = remember { mutableStateOf<TabSpot?>(null) }
    val shown = remember { mutableStateOf(at) }
    val now = rememberUpdatedState(at)
    val lastDrawn = remember { Holder<TabSpot?>(null) }
    // read while drawing, so the pill follows its tab in the same frame and nothing recomposes on the way
    val place: () -> TabSpot? = {
        spot()?.let { live ->
            val start = from.value ?: live
            if (shown.value != now.value) return@let lastDrawn.value ?: live
            val t = go.value
            TabSpot(lerp(start.x.toFloat(), live.x.toFloat(), t).toInt(), lerp(start.width.toFloat(), live.width.toFloat(), t).toInt().coerceAtLeast(0))
        }
    }
    LaunchedEffect(at) {
        if (shown.value == at) return@LaunchedEffect
        // where the pill is right now: still the old tab, or on its way there
        from.value = lastDrawn.value; go.snapTo(0f); shown.value = at
        go.animateTo(1f, spring(dampingRatio = .76f, stiffness = 380f))
    }
    val lensOn by animateFloatAsState(if (go.isRunning) 1f else 0f, spring(dampingRatio = .7f, stiffness = 500f), label = "lens")
    val labels = rememberLayerBackdrop(onDraw = remember(c) { { drawRect(c.glassBar); drawContent() } })
    val lens = CAN_BEND && lensOn > .01f
    Box(modifier) {
        Box((if (lens) Modifier.layerBackdrop(labels) else Modifier).drawBehind {
            val p = place() ?: return@drawBehind
            lastDrawn.value = p
            val h = height.toPx()
            val top = Offset(p.x.toFloat(), (size.height - h) / 2)
            val r = CornerRadius(h / 2)
            drawRoundRect(pill, top, Size(p.width.toFloat(), h), r)
            val line = .8.dp.toPx()
            translate(top.x, top.y) { drawRoundRect(glassRim(c), Offset(line / 2, line / 2), Size(p.width - line, h - line), r, style = Stroke(line)) }
        }) { content() }
        if (lens) Box(
            Modifier.align(Alignment.CenterStart).layout { m, _ ->
                val p = place() ?: TabSpot(0, 0)
                val o = m.measure(Constraints.fixed(p.width, height.roundToPx()))
                layout(0, height.roundToPx()) { o.place(p.x, 0) }
            }.graphicsLayer { alpha = lensOn.coerceIn(0f, 1f); scaleX = lerp(1f, 1.1f, lensOn); scaleY = lerp(1f, 1.16f, lensOn) }
                .drawBackdrop(labels, { CircleShape }, effects = { lens(12.dp.toPx(), 24.dp.toPx(), chromaticAberration = true) }, highlight = { RIM }, shadow = { Shadow(radius = 12.dp) }),
        )
    }
}


/**
 * A page with a floating glass [header]. The content scrolls underneath, so the header's buttons and tabs bend it.
 * [content] must add the given padding (top: under the header, bottom: clear of the tab bar) to its scrolling content.
 */
@Composable
fun GlassPage(modifier: Modifier = Modifier, header: @Composable ColumnScope.() -> Unit, content: @Composable BoxScope.(PaddingValues) -> Unit) {
    val c = Lc
    val page = rememberLayerBackdrop(onDraw = remember(c) { { drawRect(c.bg); drawContent() } })
    val bottom = LocalBottomBar.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    SubcomposeLayout(modifier.fillMaxSize()) { cs ->
        val loose = cs.copy(minWidth = 0, minHeight = 0)
        val head = subcompose("header") {
            CompositionLocalProvider(LocalGlassBackdrop provides page) {
                Column(Modifier.fillMaxWidth().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally, content = header)
            }
        }.map { it.measure(loose) }
        val top = (head.maxOfOrNull { it.height } ?: 0)
        // nothing shows behind the title; from there down to the end of the header the rows come through, for the glass tabs to bend
        val titleEnd = statusTop.roundToPx() + 54.dp.toPx()
        val end = top + 8.dp.toPx()
        val body = subcompose("body") {
            Box(Modifier.fillMaxSize().layerBackdrop(page).pageLight()) {
                // rows fade out as they slide under the header, so its title stays easy to read
                Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(0f to Color.Transparent, (titleEnd / end).coerceIn(0f, .98f) to Color.Transparent, 1f to Color.Black, startY = 0f, endY = end), blendMode = BlendMode.DstIn)
                }) { content(PaddingValues(top = top.toDp(), bottom = bottom)) }
            }
        }.map { it.measure(cs) }
        layout(cs.maxWidth, cs.maxHeight) {
            body.forEach { it.place(0, 0) }
            head.forEach { it.place(0, 0) }
        }
    }
}

// ---------- pop-ups ----------

/** True when the phone can blur what is behind a window (Android 12+, and not switched off by battery saver). */
@Composable
private fun windowBlur(): Boolean {
    val ctx = LocalView.current.context
    return remember { CAN_BLUR && (ctx.getSystemService(android.content.Context.WINDOW_SERVICE) as? WindowManager)?.isCrossWindowBlurEnabled == true }
}

/** Call inside a pop-up: blurs the page behind its window. */
@Composable
fun BlurBehind(radius: Dp = 22.dp) {
    if (!windowBlur()) return
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    val px = with(LocalDensity.current) { radius.roundToPx() }
    SideEffect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = px }
        }
    }
}

/** The colour of a pop-up: see-through where the phone blurs behind it, otherwise solid so text stays readable. */
@Composable
fun popupColor(): Color = if (windowBlur()) Lc.sheetClear else Lc.sheet

/** Light from above on a pop-up: a bright rim that fades downwards. */
fun Modifier.popupGlass(c: LiforaColors, shape: Shape): Modifier =
    drawBehind { drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .06f), Color.Transparent), endY = minOf(size.height, 160.dp.toPx()))) }
        .border(1.dp, Brush.verticalGradient(listOf(c.rimHi, c.rimLo, Color.Transparent)), shape)

/** The app's bottom sheet: glass over a blurred page. Same use as Material's ModalBottomSheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(
    onDismissRequest: () -> Unit, sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    dragHandle: (@Composable () -> Unit)? = { BottomSheetDefaults.DragHandle(color = Lc.line2) }, fullHeight: Boolean = false, content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest, sheetState = sheetState, containerColor = popupColor(), contentColor = Lc.ink, shape = shape,
        scrimColor = Color.Black.copy(alpha = .45f), dragHandle = null, contentWindowInsets = { if (fullHeight) WindowInsets(0, 0, 0, 0) else BottomSheetDefaults.windowInsets },
    ) {
        BlurBehind()
        Column(Modifier.fillMaxWidth().popupGlass(Lc, shape)) {
            if (dragHandle != null) Box(Modifier.align(Alignment.CenterHorizontally)) { dragHandle() }
            content()
        }
    }
}

/** The app's centred pop-up: glass over a blurred page. [modifier] sizes the panel. */
@Composable
fun GlassDialog(onDismissRequest: () -> Unit, modifier: Modifier = Modifier, properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false), content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        BlurBehind()
        GlassPanel(modifier, content = content)
    }
}

/** The panel of a pop-up, also used when a screenshot draws one inside the page. */
@Composable
fun GlassPanel(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(28.dp), content: @Composable () -> Unit) {
    Surface(modifier, shape = shape, color = popupColor(), contentColor = Lc.ink) { Box(Modifier.popupGlass(Lc, shape)) { content() } }
}

/** The dark layer a screenshot draws behind an inline pop-up. */
val ScrimColor = Color.Black.copy(alpha = .45f)
