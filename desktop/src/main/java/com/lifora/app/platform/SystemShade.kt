package com.lifora.app.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.jetbrains.skiko.SystemTheme
import org.jetbrains.skiko.currentSystemTheme
import java.util.concurrent.TimeUnit

/** Whether the computer is set to dark, for the choice "Automatic". Asked at the start and each time the window comes to the front. A system that does not say counts as dark. */
object SystemShade {
    var dark by mutableStateOf(true)
        private set

    fun ask() { dark = read() }

    private fun read(): Boolean = when (runCatching { currentSystemTheme }.getOrDefault(SystemTheme.UNKNOWN)) {
        SystemTheme.DARK -> true
        SystemTheme.LIGHT -> false
        SystemTheme.UNKNOWN -> if (IS_WINDOWS || IS_MAC) true else !linuxIsLight()
    }

    /** GNOME, and the desktops that share its settings. */
    private fun linuxIsLight(): Boolean = runCatching {
        val p = ProcessBuilder("gsettings", "get", "org.gnome.desktop.interface", "color-scheme").redirectErrorStream(true).start()
        if (!p.waitFor(1, TimeUnit.SECONDS)) { p.destroy(); return false }
        isLight(p.inputStream.bufferedReader().readText())
    }.getOrDefault(false)

    /** GNOME's usual setting, "default", is its light one. */
    internal fun isLight(answer: String): Boolean = answer.trim().trim('\'') in setOf("default", "prefer-light")
}
