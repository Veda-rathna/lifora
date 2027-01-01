package com.lifora.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import platform.UIKit.UIApplication

/* What the always-on timer (ui/shell/FocusCalm.kt) asks of the device. The Android and computer apps have files with the same names. */

/** While [on], the screen does not switch itself off. */
@Composable
fun KeepAwake(on: Boolean) = DisposableEffect(on) {
    UIApplication.sharedApplication.idleTimerDisabled = on
    onDispose { UIApplication.sharedApplication.idleTimerDisabled = false }
}

/** The iPhone's clock and battery stay: they are small, and only a page of Swift could take them away. */
@Composable
fun HideBars(@Suppress("UNUSED_PARAMETER") on: Boolean) = Unit
