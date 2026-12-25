package com.lifora.app.ui.components

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
