package com.lifora.app.platform

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.lifora.app.ui.components.PAGE_FADE_MS

/* What the always-on timer (ui/shell/FocusCalm.kt) asks of the device. The iPhone and computer apps have files with the same names. */

/** While [on], the screen does not switch itself off. */
@Composable
fun KeepAwake(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) { view.keepScreenOn = on; onDispose { view.keepScreenOn = false } }
}

/** While [on], Android's own bars are away. They go once the page under them cannot be seen any more, because it then moves up. */
@Composable
fun HideBars(on: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    if (on) DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, view)
        val hide = Runnable { bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; bars.hide(WindowInsetsCompat.Type.systemBars()) }
        view.postDelayed(hide, PAGE_FADE_MS + 100L)
        onDispose { view.removeCallbacks(hide); bars.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
