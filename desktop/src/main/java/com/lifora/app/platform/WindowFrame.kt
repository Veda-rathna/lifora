package com.lifora.app.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class FrameButton { MINIMISE, MAXIMISE, CLOSE }

/**
 * Lifora has no title bar of its own above the app: the app's background runs to the top edge of the window. The top [height] of the window still does
 * what a title bar does. How that is done differs:
 * - Windows: the system's bar is taken away from inside ([WindowsFrame]); moving, snapping, double-click and the buttons stay the system's own.
 * - Linux: a window without decoration, moved by the window manager itself ([LinuxFrame]), with buttons drawn by the app.
 * - Mac: the system lets a window's content run under its three round buttons.
 */
class WindowFrame(val kind: Kind) {
    enum class Kind {
        /** The system's own title bar stands above the app, or there is no window at all (tests). */
        SYSTEM, WINDOWS, LINUX, MAC
    }
    var maximised by mutableStateOf(false)
    /** The button under the mouse, on Windows, where the system tells it. */
    var over by mutableStateOf<FrameButton?>(null)
    var pressed by mutableStateOf<FrameButton?>(null)
    /** How many pixels beside the three buttons belong to the app ("Update"): there Windows gives it the mouse. */
    @Volatile var extra = 0
    var onMinimise: () -> Unit = {}
    var onMaximise: () -> Unit = {}
    var onClose: () -> Unit = {}
    /** Starts moving the window with the mouse; the system goes on from there. False when it cannot. */
    var onMove: () -> Boolean = { false }

    /** How much of the top belongs to the window: pages start below it. */
    val height: Dp get() = when (kind) { Kind.SYSTEM -> 0.dp; Kind.MAC -> 28.dp; else -> HEIGHT }

    /** The same as seen by the app, which may be drawn larger or smaller ([Zoom]). */
    val room: Dp get() = height / Zoom.percent * 100

    companion object {
        val HEIGHT = 34.dp
        /** Width of one of the three buttons on Windows, as in every Windows program. */
        val BUTTON = 46.dp
        val ofSystem: Kind get() = if (IS_WINDOWS) Kind.WINDOWS else if (IS_MAC) Kind.MAC else Kind.LINUX
    }
}

val LocalFrame = staticCompositionLocalOf { WindowFrame(WindowFrame.Kind.SYSTEM) }
