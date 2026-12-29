package com.lifora.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.lifora.app.platform.FULL_DIALOG
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.SameSize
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
 * What the phone can do (CAN_BLUR, CAN_BEND, windowBlur, BlurBehind) is in each app's own GlassDevice.kt.
 */

/** What the glass above it bends: the page's own scrolling content. Null inside the page itself. */
val LocalGlassBackdrop = compositionLocalOf<Backdrop?> { null }

private val RIM get() = if (CAN_BEND) Highlight.Default else Highlight.Plain

/** Clear glass over [LocalGlassBackdrop]. Falls back to painted glass where there is nothing to bend or no blur. */
@Composable
fun Modifier.liquidGlass(shape: CornerBasedShape = CircleShape, tint: Color = Lc.glassClear, blur: Dp = 10.dp, bend: Dp = 8.dp): Modifier {
    val backdrop = LocalGlassBackdrop.current
    val c = Lc
    if (backdrop == null || !CAN_BLUR || c.flat) return this.glass(c, shape, if (backdrop == null) c.glass else c.glassBar)
    return this.drawBackdrop(
        backdrop = backdrop, shape = { shape },
        effects = {
            vibrancy()
            blur(blur.toPx())
            if (CAN_BEND) lens(minOf(bend.toPx(), size.minDimension / 2.2f), minOf(bend.toPx() * 1.2f, size.minDimension))
        },
        highlight = { RIM.copy(alpha = .75f) },
        shadow = { Shadow(radius = 16.dp, color = Color.Black.copy(alpha = .28f)) },
        onDrawSurface = { drawRect(tint) },
    ).border(.8.dp, glassRim(c), shape)
}

/**
 * A [GlassPage] with sections: the content fades when [section] changes ([PageFade], read its rules), the header stays. Never put a PageFade inside
 * the content instead: the layer that fades the rows under the header then draws nothing for one frame, a flash.
 */
@Composable
fun <T> GlassPage(section: T, modifier: Modifier = Modifier, header: @Composable ColumnScope.() -> Unit, content: @Composable BoxScope.(T, PaddingValues) -> Unit) {
    val c = Lc
    val page = rememberLayerBackdrop(onDraw = remember(c) { { drawRect(c.bg); drawContent() } })
    val bottom = LocalBottomBar.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + LocalTopRoom.current
    SubcomposeLayout(modifier.fillMaxSize()) { cs ->
        val loose = cs.copy(minWidth = 0, minHeight = 0)
        val head = subcompose("header") {
            CompositionLocalProvider(LocalGlassBackdrop provides page) {
                Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = LocalTopRoom.current), horizontalAlignment = Alignment.CenterHorizontally, content = header)
            }
        }.map { it.measure(loose) }
        val top = (head.maxOfOrNull { it.height } ?: 0)
        // nothing shows behind the title and only a hint behind the tabs, so a bright row or chart never fights with their labels
        val titleEnd = statusTop.roundToPx() + 54.dp.toPx()
        val end = top + 8.dp.toPx() // where the content starts at rest, so nothing there is dimmed
        val body = subcompose("body") {
            Box(Modifier.fillMaxSize().layerBackdrop(page).pageLight()) {
                PageFade(section) { at ->
                    // rows fade out as they slide under the header, so its title stays easy to read
                    Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(0f to Color.Transparent, (titleEnd / end).coerceIn(0f, .9f) to Color.Transparent, ((top - 6.dp.toPx()) / end).coerceIn(.91f, .98f) to Color.Black.copy(alpha = .4f), 1f to Color.Black, startY = 0f, endY = end), blendMode = BlendMode.DstIn)
                    }) { content(at, PaddingValues(top = top.toDp(), bottom = bottom)) }
                }
            }
        }.map { it.measure(cs) }
        layout(cs.maxWidth, cs.maxHeight) {
            body.forEach { it.place(0, 0) }
            head.forEach { it.place(0, 0) }
        }
    }
}

// ---------- pop-ups ----------

/** The colour of a pop-up: see-through where the phone blurs behind it, otherwise solid so text stays readable. */
@Composable
fun popupColor(): Color = if (windowBlur()) Lc.sheetClear else Lc.sheet

/** Keeps an upward scroll or flick that a list did not use away from the sheet: the sheet only follows a finger going down. */
private val StayPut = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = if (available.y < 0) Offset(0f, available.y) else Offset.Zero
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = if (available.y < 0) Velocity(0f, available.y) else Velocity.Zero
}

/** While [stays] the sheet does not go when it is pushed down or tapped beside: [ask] is called instead, and decides. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun stayingSheet(stays: () -> Boolean, ask: () -> Unit): SheetState {
    val held by rememberUpdatedState(stays)
    val asks by rememberUpdatedState(ask)
    return rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { to -> (to != SheetValue.Hidden || !held()).also { if (!it) asks() } })
}

/**
 * The app's bottom sheet: glass over a blurred page. Same use as Material's ModalBottomSheet, which bounces when a sheet is
 * nearly as tall as the screen: its gap for the status bar depends on where it stands, and where it stands on its height.
 * So this one always ends under the status bar, has no such gap, and does not take flicks from the list inside it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(
    onDismissRequest: () -> Unit, stays: () -> Boolean = { false }, sheetState: SheetState = stayingSheet(stays, onDismissRequest),
    dragHandle: (@Composable () -> Unit)? = { BottomSheetDefaults.DragHandle(color = Lc.line2) }, fullHeight: Boolean = false, content: @Composable ColumnScope.() -> Unit,
) {
    val shape = Corners.Sheet
    ModalBottomSheet(
        onDismissRequest = onDismissRequest, sheetState = sheetState, containerColor = popupColor(), contentColor = Lc.ink, shape = shape,
        scrimColor = Color.Black.copy(alpha = .45f), dragHandle = null, contentWindowInsets = { if (fullHeight) WindowInsets(0, 0, 0, 0) else BottomSheetDefaults.windowInsets.only(WindowInsetsSides.Bottom) },
    ) {
        BlurBehind()
        com.lifora.app.ui.shell.OverPage()
        val statusBar = WindowInsets.statusBars
        val roof = Modifier.layout { m, c ->
            val p = m.measure(c.copy(minHeight = 0, maxHeight = (c.maxHeight - statusBar.getTop(this) - 12.dp.roundToPx()).coerceAtLeast(0)))
            layout(p.width, p.height) { p.place(0, 0) }
        }
        // a drag on the title counts as a scroll of nothing, so it passes StayPut too
        val still = rememberScrollableState { 0f }
        Column(roof.fillMaxWidth().nestedScroll(StayPut).scrollable(still, Orientation.Vertical).popupGlass(Lc, shape)) {
            SameSize {
                if (dragHandle != null) Box(Modifier.align(Alignment.CenterHorizontally)) { dragHandle() }
                content()
            }
        }
    }
}

/** The app's centred pop-up: glass over a blurred page. [modifier] sizes the panel. */
@Composable
fun GlassDialog(onDismissRequest: () -> Unit, modifier: Modifier = Modifier, properties: DialogProperties = FULL_DIALOG, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        BlurBehind()
        com.lifora.app.ui.shell.OverPage()
        SameSize { GlassPanel(modifier, content = content) }
    }
}

