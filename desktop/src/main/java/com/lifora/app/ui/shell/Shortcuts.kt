package com.lifora.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.BackStack
import com.lifora.app.platform.IS_MAC
import com.lifora.app.platform.Wheel
import com.lifora.app.platform.Zoom
import com.lifora.app.ui.components.GlassForm
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import kotlinx.coroutines.launch

/** How this system writes a shortcut: "Ctrl+N", and on a Mac "\u2318N". */
fun keyText(keys: String): String = if (!IS_MAC) keys else if (keys == "Alt+Left") "\u2318[" else keys.replace("Ctrl+", "\u2318")

/** A shortcut of the whole window: its keys as shown to the person, what it does, and when it matches. */
class Shortcut(keys: String, val what: String, val key: Key, val ctrl: Boolean = false, val alt: Boolean = false, val shift: Boolean = false, val run: (AppController, BackStack) -> Unit) { val keys = keyText(keys) }

/** The pages in the order of the side bar, for Ctrl+1 to Ctrl+9 and Ctrl+0. */
val SHORTCUT_PAGES: List<Pair<String, (AppController) -> Unit>> =
    Tab.PHONE_MAIN.map { t -> t.label to { a: AppController -> a.go(t) } } + Place.TILES.map { p -> p.label to { a: AppController -> a.open(p) } }
private val DIGITS = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine, Key.Zero)

val SHORTCUTS: List<Shortcut> = listOf(
    Shortcut("Ctrl+N", "Add something", Key.N, ctrl = true) { a, _ -> a.add = AddKind.MENU },
    Shortcut("Ctrl+T", "New task", Key.T, ctrl = true) { a, _ -> a.add = AddKind.TASK },
    Shortcut("Ctrl+E", "New expense", Key.E, ctrl = true) { a, _ -> a.add = AddKind.EXPENSE },
    Shortcut("Ctrl+K", "Search everything", Key.K, ctrl = true) { a, _ -> a.modal = ShellModal.Search },
    Shortcut("Ctrl+F", "Search everything", Key.F, ctrl = true) { a, _ -> a.modal = ShellModal.Search },
    Shortcut("Ctrl+D", "Today at a glance", Key.D, ctrl = true) { a, _ -> a.modal = ShellModal.Today },
) + SHORTCUT_PAGES.mapIndexed { i, (name, go) -> Shortcut("Ctrl+${(i + 1) % 10}", name, DIGITS[i], ctrl = true) { a, _ -> go(a) } } + listOf(
    Shortcut("Ctrl+B", "Open or close the menu", Key.B, ctrl = true) { a, _ -> SideMenu.toggle(a.prefs) },
    Shortcut("Ctrl+,", "Settings", Key.Comma, ctrl = true) { a, _ -> a.open(Place.SETTINGS) },
    Shortcut("Ctrl++", "Everything larger", Key.Equals, ctrl = true) { a, _ -> Zoom.step(a.prefs, 1) },
    Shortcut("Ctrl+-", "Everything smaller", Key.Minus, ctrl = true) { a, _ -> Zoom.step(a.prefs, -1) },
    Shortcut("Ctrl+Space", "Start or pause the focus timer", Key.Spacebar, ctrl = true) { a, _ -> a.focus.let { if (it.timer.running) it.pause() else it.start() } },
    Shortcut("F5", "Sync now", Key.F5) { a, _ -> a.scope.launch { a.session.sync() } },
    if (IS_MAC) Shortcut("Alt+Left", "Back", Key.LeftBracket, ctrl = true) { a, b -> if (!b.back()) a.back() } else Shortcut("Alt+Left", "Back", Key.DirectionLeft, alt = true) { a, b -> if (!b.back()) a.back() },
    Shortcut("Esc", "Back, or close a box", Key.Escape) { a, b -> if (!b.back()) a.back() },
)

/** Runs the shortcut [e] means; false when it means none, so typing goes on as usual. Boxes that are open get the keys first. */
fun handleShortcut(e: KeyEvent, app: AppController, back: BackStack): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    if (scrollKey(e)) return true
    if (app.add != null || app.modal != null || app.asking != null) return false
    // a Mac has its own key for this; "+" needs Shift on most keyboards
    val ctrl = if (IS_MAC) e.isMetaPressed else e.isCtrlPressed
    val key = when (e.key) { Key.Plus, Key.NumPadAdd -> Key.Equals; Key.NumPadSubtract -> Key.Minus; else -> e.key }
    // on a French keyboard the digits need Shift, and the key is not called by its digit: go by what it types
    val digit = e.awtEventOrNull?.keyChar?.takeIf { it in '0'..'9' }?.let { DIGITS[(it - '0' + 9) % 10] }
    val s = SHORTCUTS.firstOrNull { it.key == (digit ?: key) && it.ctrl == ctrl && it.alt == e.isAltPressed && (it.shift == e.isShiftPressed || key == Key.Equals || digit != null) } ?: return false
    s.run(app, back)
    return true
}

/** Page Up, Page Down, Home and End move the page or the box in front, when nothing that is being typed in needs them. */
private fun scrollKey(e: KeyEvent): Boolean {
    if (e.isCtrlPressed || e.isAltPressed || e.isShiftPressed || e.isMetaPressed) return false
    Wheel.scroll(when (e.key) { Key.PageDown -> 9.0; Key.PageUp -> -9.0; Key.MoveEnd -> 400.0; Key.MoveHome -> -400.0; else -> return false })
    return true
}

/** What the mouse does, told below the keys. */
private val MOUSE = listOf("Everything larger or smaller" to "Ctrl+Wheel", "Calendar: earlier or later" to "Alt+Wheel", "Focus length, over the dial" to "Wheel", "Focus length by one minute" to "Shift+Wheel")
/** Keys of the Focus page and of every long page. */
private val PAGE_KEYS = listOf("Focus page: start or pause" to "Space", "Focus page: longer or shorter" to "Up / Down", "Scroll the page" to "PgUp / PgDn", "Top or end of the page" to "Home / End")

@Composable
fun ShortcutsDialog(onClose: () -> Unit) = GlassForm("Keyboard shortcuts", onClose, maxWidth = 440) {
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (s in SHORTCUTS.distinctBy { it.what }) Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(s.what, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            KeyHint(s.keys)
        }
        for ((what, keys) in PAGE_KEYS + MOUSE) Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(what, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            KeyHint(keyText(keys))
        }
    }
}

@Composable
fun KeyHint(keys: String) = Text(keys, Modifier.background(Lc.field, Corners.Pill).padding(horizontal = 7.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = Lc.muted, maxLines = 1)
