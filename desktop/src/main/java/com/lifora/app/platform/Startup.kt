package com.lifora.app.platform

import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import java.io.File

/** Starting with the computer. Only an installed Lifora can: [program] is null when it runs from its source code. */
object Startup {
    /** Started by the system: only the tray icon shows, no window. */
    const val QUIET = "--quiet"
    private const val RUN = "Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    private val NAME = APP_NAME
    private val ID = if (TOGETHER_BUILD) "com.lifora.app.lab" else "com.lifora.app"
    // on a Mac not from the opened installer or a place macOS made up: both are gone at the next start
    val program: String? = System.getProperty("jpackage.app-path")?.takeUnless { IS_MAC && (it.startsWith("/Volumes/") || "/AppTranslocation/" in it) }
    private val entry get() = if (IS_MAC) File(System.getProperty("user.home"), "Library/LaunchAgents/$ID.plist") else File(System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() } ?: (System.getProperty("user.home") + "/.config"), if (TOGETHER_BUILD) "autostart/lifora-test.desktop" else "autostart/lifora.desktop")

    var on: Boolean
        get() = runCatching { if (IS_WINDOWS) Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RUN, NAME) else entry.exists() }.getOrDefault(false)
        set(v) {
            val p = program ?: return
            runCatching {
                if (IS_WINDOWS) { if (v) Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, RUN, NAME, "\"$p\" $QUIET") else Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, RUN, NAME) }
                else if (v && IS_MAC) { entry.parentFile.mkdirs(); entry.writeText(launchAgent(p)) }
                else if (v) { entry.parentFile.mkdirs(); entry.writeText("[Desktop Entry]\nType=Application\nName=$NAME\nExec=\"$p\" $QUIET\nX-GNOME-Autostart-enabled=true\n") }
                else entry.delete()
            }
        }

    /** What a Mac reads at sign-in. */
    internal fun launchAgent(program: String): String {
        val p = program.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>Label</key><string>$ID</string>
<key>ProgramArguments</key><array><string>$p</string><string>$QUIET</string></array>
<key>RunAtLoad</key><true/>
</dict></plist>
"""
    }
}
