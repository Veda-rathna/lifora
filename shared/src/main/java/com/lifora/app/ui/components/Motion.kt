package com.lifora.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lifora.app.platform.fadingDialog
import com.lifora.app.platform.lessMotion

/** How long one page takes to fade into the next. The same everywhere: tabs, sections inside a page, and pages opened from a page. */
const val PAGE_FADE_MS = 400
val pageEnter = fadeIn(tween(PAGE_FADE_MS))
val pageExit = fadeOut(tween(PAGE_FADE_MS))

/** [spec] for something that slides, grows or bounces. With "Reduce Motion" on it is there at once; fades and colours do not need this. */
fun <T> move(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> = if (lessMotion()) snap() else spec

/** Brings line [i] into view. */
suspend fun LazyListState.goTo(i: Int) = if (lessMotion()) scrollToItem(i) else animateScrollToItem(i)

/**
 * Fades from one [page] to the next inside a screen, as the tabs do; nothing moves while [page] stays the same.
 * For a moment both are drawn, so [content] must draw the page it is given, never the screen's current one, must not share a
 * scroll state between two pages, and must take data that belongs to the current page through [kept].
 */
@Composable
fun <T> PageFade(page: T, modifier: Modifier = Modifier, content: @Composable BoxScope.(T) -> Unit) =
    AnimatedContent(page, modifier.fillMaxSize(), transitionSpec = { (pageEnter togetherWith pageExit).using(null) }, label = "page") { at ->
        Box(Modifier.fillMaxSize()) { content(at) }
    }

/** [value] while the page is the [current] one; after that what it was last, so a page that fades out does not change. */
@Composable
fun <V> kept(current: Boolean, value: V): V {
    val last = remember { arrayOf<Any?>(value) }
    if (current) last[0] = value
    @Suppress("UNCHECKED_CAST")
    return last[0] as V
}

/** A box over the page that is opened every day comes a little quicker than a page, and goes quicker still. */
const val BOX_IN_MS = 300
const val BOX_OUT_MS = 200

/**
 * A box over the page that comes in as [rise] does and fades out again. It is told that it is not [open] any more instead of being left out, so it can still be drawn while it goes;
 * then it takes no more taps or keys. [content] fills the window.
 */
@Composable
fun FadingDialog(open: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) {
    val t = remember { Animatable(0f) }
    var there by remember { mutableStateOf(open) }
    LaunchedEffect(open) {
        if (open) there = true
        t.animateTo(if (open) 1f else 0f, tween(if (open) BOX_IN_MS else BOX_OUT_MS, easing = FastOutSlowInEasing))
        if (!open) there = false
    }
    if (!open && !there) return
    val still = lessMotion()
    Dialog(onDismissRequest = { if (open) onClose() }, properties = fadingDialog(t.value)) {
        com.lifora.app.ui.shell.OverPage()
        BlurBehind(shown = t.value, leaving = !open)
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = t.value; if (!still) translationY = (1f - t.value) * 18.dp.toPx() }
                .onPreviewKeyEvent { !open }
                .then(if (open) Modifier else Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }),
        ) { content() }
    }
}

/** For pictures taken of the very first frame: what comes in with [rise] is there at once. */
internal var risen = false

/**
 * Comes in from a little below when it is first drawn, [i] places after the first one, or grows to its size with [pop]. For pages seen once, such as the first start: what is opened every day only fades.
 * All of it is over in about half a second and can be pressed meanwhile. With "Reduce Motion" on it only fades.
 */
@Composable
fun Modifier.rise(i: Int = 0, pop: Boolean = false): Modifier {
    val t = remember { Animatable(if (risen) 1f else 0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(300, i.coerceAtMost(9) * 35, FastOutSlowInEasing)) }
    val still = lessMotion()
    return graphicsLayer {
        val at = t.value
        alpha = at
        if (still) return@graphicsLayer
        if (pop) { val s = .8f + .2f * at; scaleX = s; scaleY = s } else translationY = (1f - at) * 18.dp.toPx()
    }
}
