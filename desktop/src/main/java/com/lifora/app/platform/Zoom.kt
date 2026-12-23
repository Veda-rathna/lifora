package com.lifora.app.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.lifora.app.ui.shell.UiPrefs
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer

/**
 * How large everything is drawn. Windows and a Mac tell Java the scale of each screen, also when the window moves to another one. Linux tells it only whole
 * numbers, so what is missing (125 %, 150 %) is added here ([system]). On top of that the person can choose their own size ([percent]).
 */
object Zoom {
    val STEPS = listOf(80, 90, 100, 110, 125, 150)
    private const val KEY = "desktop.zoom"
    var percent by mutableIntStateOf(100)
        private set

    fun load(prefs: UiPrefs) { percent = prefs.get(KEY)?.toIntOrNull()?.takeIf { it in STEPS } ?: 100 }
    fun set(prefs: UiPrefs, to: Int) { percent = to; prefs.set(KEY, if (to == 100) null else "$to") }
    fun step(prefs: UiPrefs, by: Int) = set(prefs, STEPS[(STEPS.indexOf(percent) + by).coerceIn(STEPS.indices)])

    /** The part of a Linux desktop's scale that Java leaves out: 1.5 at 150 %, 1 at 100 and 200 %. */
    val system: Float by lazy {
        if (IS_WINDOWS || IS_MAC) return@lazy 1f
        val java = runCatching { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.defaultTransform.scaleX }.getOrDefault(1.0)
        missing(textDpi() ?: return@lazy 1f, java)
    }
    internal fun missing(dpi: Double, java: Double): Float = (dpi / 96 / java).toFloat().let { if (it in 1.05f..3f) it else 1f }

    /** What the desktop's settings write for every program: Xft.dpi, 96 at 100 %. */
    private fun textDpi(): Double? = runCatching {
        val x = Native.load("X11", X::class.java)
        val d = x.XOpenDisplay(null) ?: return null
        try { x.XResourceManagerString(d)?.lines()?.firstOrNull { it.startsWith("Xft.dpi:") }?.substringAfter(':')?.trim()?.toDoubleOrNull() } finally { x.XCloseDisplay(d) }
    }.getOrNull()

    @Suppress("FunctionName")
    private interface X : Library {
        fun XOpenDisplay(name: String?): Pointer?
        fun XResourceManagerString(d: Pointer): String?
        fun XCloseDisplay(d: Pointer): Int
    }
}
