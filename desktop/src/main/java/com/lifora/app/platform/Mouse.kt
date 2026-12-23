package com.lifora.app.platform

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/*
 * What a mouse adds. The phone app has a file with the same names, where these do nothing (app/.../platform/Mouse.kt).
 */

/** Tells where the right mouse button was pressed, inside this element. The innermost element that listens gets the click. */
fun Modifier.onRightClick(on: ((Offset) -> Unit)?): Modifier = if (on == null) this else composed {
    val now = rememberUpdatedState(on)
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                val p = e.changes.first()
                if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed && !p.isConsumed) { p.consume(); now.value(p.position) }
            }
        }
    }
}

private val BAR = ScrollbarStyle(minimalHeight = 32.dp, thickness = 8.dp, shape = RoundedCornerShape(4.dp), hoverDurationMillis = 200, unhoverColor = Color(0x2EFFFFFF), hoverColor = Color(0x73FFFFFF))

/**
 * The scroll bar of the page or box this stands in, at its right edge. The mouse wheel also works in the empty space beside a column that is narrower
 * than the window.
 */
@Composable
fun BoxScope.ScrollBar(state: ScrollableState) {
    Box(Modifier.matchParentSize().zIndex(-1f).scrollable(state, Orientation.Vertical, reverseDirection = true))
    val adapter = when (state) {
        is LazyListState -> rememberScrollbarAdapter(state)
        is LazyGridState -> rememberScrollbarAdapter(state)
        is ScrollState -> rememberScrollbarAdapter(state)
        else -> return
    }
    // in a box of the parent's size, so the bar never makes a short form tall
    Box(Modifier.matchParentSize().zIndex(1f)) { VerticalScrollbar(adapter, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp, horizontal = 3.dp), style = BAR) }
}

/** The most a page's column takes: no limit of its own, [pageEdge] keeps every page of the window to the same two lines. */
fun pageWidth(@Suppress("UNUSED_PARAMETER") phone: Dp): Dp = Dp.Infinity

/** Wider than this a page does not get: on a very wide screen a row's ends would lose each other. */
private const val PAGE_MOST = 1640

/**
 * The room left and right of a page's content. A page fills the window; only on a very wide one it stays in the middle. It is part of the page's own
 * padding, so the scroll bar stands at the edge of the window and the mouse wheel works everywhere.
 */
@Composable
@ReadOnlyComposable
fun pageEdge(): Dp {
    val w = LocalScreen.current.screenWidthDp
    return maxOf(if (w < 760) 20 else 28, (w - PAGE_MOST) / 2).dp
}
