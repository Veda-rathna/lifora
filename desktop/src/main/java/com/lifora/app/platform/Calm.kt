package com.lifora.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinBase
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

/* What the always-on timer (ui/shell/FocusCalm.kt) asks of the device. The Android and iPhone apps have files with the same names. */

/** While [on], the screen does not switch itself off. Linux has no one way for it, there the desktop's own setting counts. */
@Composable
fun KeepAwake(on: Boolean) = LaunchedEffect(on) {
    if (!on) return@LaunchedEffect
    // each call starts the system's own count again, so nothing has to be taken back
    if (IS_WINDOWS) while (true) { runCatching { Kernel32.INSTANCE.SetThreadExecutionState(WinBase.ES_DISPLAY_REQUIRED or WinBase.ES_SYSTEM_REQUIRED) }; delay(30_000) }
    // the Mac's own tool; it also ends by itself when Lifora does
    if (IS_MAC) {
        val p = runCatching { ProcessBuilder("/usr/bin/caffeinate", "-d", "-w", "${ProcessHandle.current().pid()}").start() }.getOrNull()
        try { awaitCancellation() } finally { p?.destroy() }
    }
}

/** A window keeps its buttons. */
@Composable
fun HideBars(@Suppress("UNUSED_PARAMETER") on: Boolean) = Unit
