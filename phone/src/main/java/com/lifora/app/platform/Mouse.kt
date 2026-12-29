package com.lifora.app.platform

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp

/*
 * What a mouse adds; a phone has none of it. The computer app has a file with the same names (desktop/.../platform/Mouse.kt).
 */

/** Tells where the right mouse button was pressed, inside this element. */
fun Modifier.onRightClick(@Suppress("UNUSED_PARAMETER") on: ((Offset) -> Unit)?): Modifier = this

/** The mouse pointer over an edge that can be dragged up and down. */
fun Modifier.resizeCursor(): Modifier = this

/** No mouse pointer over this element. */
fun Modifier.hiddenMouse(): Modifier = this

/** Turns of the wheel over this element. */
fun Modifier.onWheel(@Suppress("UNUSED_PARAMETER") enabled: Boolean, @Suppress("UNUSED_PARAMETER") on: (steps: Int, fine: Boolean) -> Unit): Modifier = this

/** Sideways turns of the wheel and sideways swipes on a touchpad over this element. */
fun Modifier.onSideWheel(@Suppress("UNUSED_PARAMETER") enabled: Boolean, @Suppress("UNUSED_PARAMETER") onNotch: (Int) -> Unit, @Suppress("UNUSED_PARAMETER") onPan: (Dp) -> Unit): Modifier = this

/** Keys that work on the whole page. */
fun Modifier.pageKeys(@Suppress("UNUSED_PARAMETER") onSpace: () -> Unit, @Suppress("UNUSED_PARAMETER") onStep: (steps: Int, fine: Boolean) -> Unit): Modifier = this

/** How things that can be tapped show it: as Android does. */
@Composable
fun ClickLook(content: @Composable () -> Unit) = content()

/** The scroll bar of the page or box this stands in. */
@Suppress("UnusedReceiverParameter", "UNUSED_PARAMETER")
@Composable
fun BoxScope.ScrollBar(state: ScrollableState) = Unit

/** The most a page's column takes: [phone] on phones and tablets. */
fun pageWidth(phone: Dp): Dp = phone

/** The room left and right of a page's content. */
@Composable
@ReadOnlyComposable
fun pageEdge(): Dp = 16.dp
