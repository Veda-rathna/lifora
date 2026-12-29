package com.lifora.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.theme.Lc

/*
 * What an iPhone can do for the glass of Glass.kt (phone/): everything. The Android app has a file with the same names.
 */

const val CAN_BLUR = true
internal const val CAN_BEND = true
/** How something small is drawn half see-through. By way of a picture: on an iPhone words do not become see-through line by line, they stay as they are. */
internal val FADE = CompositingStrategy.Auto

/** How many pop-ups are open. The page under them is blurred by the app itself ([blurredByPopups]): it is drawn apart from them. */
private var open by mutableIntStateOf(0)

/** Only the page is blurred, so a pop-up that opens over another one is solid: the text below would shine through it. */
@Composable
internal fun windowBlur(): Boolean = remember { open == 0 } && !Lc.flat

/** Call inside a pop-up: blurs the page behind it, until it is [leaving]. The blur comes and goes by itself, whatever part of the pop-up is [shown]. */
@Composable
fun BlurBehind(@Suppress("UNUSED_PARAMETER") radius: Dp = 22.dp, @Suppress("UNUSED_PARAMETER") shown: Float = 1f, leaving: Boolean = false) {
    if (!leaving) DisposableEffect(Unit) { open++; onDispose { open-- } }
}

/** For the page all pop-ups stand over. */
@Composable
internal fun Modifier.blurredByPopups(): Modifier {
    val r by animateDpAsState(if (open > 0 && !Lc.flat) 22.dp else 0.dp, label = "behind")
    return if (r > 0.dp) blur(r) else this
}
