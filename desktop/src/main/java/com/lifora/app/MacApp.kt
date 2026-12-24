package com.lifora.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.SHORTCUT_PAGES
import com.lifora.app.ui.shell.ShellHandle
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.SideMenu
import com.lifora.app.ui.shell.keyText
import java.awt.Desktop
import java.awt.desktop.AppReopenedListener

/** What a Mac expects of every program: Quit and Settings in its own menu, and a click on the Dock that brings the window back. */
internal object MacApp {
    fun connect(onQuit: (end: () -> Unit) -> Unit, onOpen: () -> Unit, onSettings: () -> Unit) {
        val d = runCatching { Desktop.getDesktop() }.getOrNull() ?: return
        // Lifora ends by itself once the last change is safe
        runCatching { d.setQuitHandler { _, answer -> onQuit { answer.performQuit() } } }
        runCatching { d.setPreferencesHandler { onSettings() } }
        runCatching { d.addAppEventListener(AppReopenedListener { onOpen() }) }
    }
}

/**
 * The menus at the top of a Mac's screen. The shortcuts are written beside the names but answered by the window (ui/shell/Shortcuts.kt), so none of them
 * runs twice; only closing and minimising belong to the menus alone.
 */
@Composable
internal fun FrameWindowScope.MacMenu(handle: ShellHandle, onClose: () -> Unit, onMinimise: () -> Unit) = MenuBar {
    @Composable fun androidx.compose.ui.window.MenuScope.entry(name: String, keys: String?, run: (com.lifora.app.ui.shell.AppController) -> Unit) =
        Item(name + (keys?.let { "   " + keyText(it) } ?: ""), onClick = { handle.open?.let(run) })
    Menu("File") {
        entry("Add something", "Ctrl+N") { it.add = AddKind.MENU }
        entry("New task", "Ctrl+T") { it.add = AddKind.TASK }
        entry("New expense", "Ctrl+E") { it.add = AddKind.EXPENSE }
        Separator()
        Item("Close window", shortcut = KeyShortcut(Key.W, meta = true), onClick = onClose)
    }
    Menu("Go") {
        entry("Search", "Ctrl+K") { it.modal = ShellModal.Search }
        Separator()
        for ((i, page) in SHORTCUT_PAGES.withIndex()) entry(page.first, "Ctrl+${(i + 1) % 10}", page.second)
    }
    Menu("Window") { entry("Open or close the menu", "Ctrl+B") { SideMenu.toggle(it.prefs) }; Item("Minimise", shortcut = KeyShortcut(Key.M, meta = true), onClick = onMinimise) }
}
