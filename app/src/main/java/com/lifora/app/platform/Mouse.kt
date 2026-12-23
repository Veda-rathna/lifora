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
