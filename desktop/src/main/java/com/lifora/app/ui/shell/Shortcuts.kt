package com.lifora.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.BackStack
import com.lifora.app.platform.IS_MAC
import com.lifora.app.platform.Wheel
import com.lifora.app.platform.Zoom
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.GlassForm
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/** How this system writes a shortcut: "Ctrl+N", and on a Mac "\u2318N". */
fun keyText(keys: String): String = if (!IS_MAC) keys else if (keys == "Alt+Left") "\u2318[" else keys.replace("Ctrl+", "\u2318")

/** The headings of "Keyboard shortcuts". */
enum class KeyGroup(val title: String) { ADD("Add and find"), PAGES("Open a page"), WINDOW("Window"), FOCUS("Focus timer"), MOUSE("With the mouse") }

/** A shortcut of the whole window: its keys as shown to the person, what it does, and when it matches. */
class Shortcut(keys: String, val what: String, val key: Key, val group: KeyGroup, val ctrl: Boolean = false, val alt: Boolean = false, val shift: Boolean = false, val run: (AppController, BackStack) -> Unit) { val keys = keyText(keys) }

/** The pages in the order of the side bar, for Ctrl+1 to Ctrl+9 and Ctrl+0. */
val SHORTCUT_PAGES: List<Pair<String, (AppController) -> Unit>> =
    Tab.PHONE_MAIN.map { t -> t.label to { a: AppController -> a.go(t) } } + Place.TILES.map { p -> p.label to { a: AppController -> a.open(p) } }
private val DIGITS = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine, Key.Zero)

val SHORTCUTS: List<Shortcut> = listOf(
    Shortcut("Ctrl+N", "Add something", Key.N, KeyGroup.ADD, ctrl = true) { a, _ -> a.add = AddKind.MENU },
    Shortcut("Ctrl+T", "New task", Key.T, KeyGroup.ADD, ctrl = true) { a, _ -> a.add = AddKind.TASK },
    Shortcut("Ctrl+E", "New expense", Key.E, KeyGroup.ADD, ctrl = true) { a, _ -> a.add = AddKind.EXPENSE },
    Shortcut("Ctrl+K", "Search everything", Key.K, KeyGroup.ADD, ctrl = true) { a, _ -> a.modal = ShellModal.Search },
    Shortcut("Ctrl+F", "Search everything", Key.F, KeyGroup.ADD, ctrl = true) { a, _ -> a.modal = ShellModal.Search },
    Shortcut("Ctrl+D", "Today at a glance", Key.D, KeyGroup.ADD, ctrl = true) { a, _ -> a.modal = ShellModal.Today },
) + SHORTCUT_PAGES.mapIndexed { i, (name, go) -> Shortcut("Ctrl+${(i + 1) % 10}", name, DIGITS[i], KeyGroup.PAGES, ctrl = true) { a, _ -> go(a) } } + listOf(
    Shortcut("Ctrl+B", "Open or close the menu", Key.B, KeyGroup.WINDOW, ctrl = true) { a, _ -> SideMenu.toggle(a.prefs) },
    Shortcut("Ctrl+,", "Settings", Key.Comma, KeyGroup.PAGES, ctrl = true) { a, _ -> a.open(Place.SETTINGS) },
    Shortcut("Ctrl++", "Everything larger", Key.Equals, KeyGroup.WINDOW, ctrl = true) { a, _ -> Zoom.step(a.prefs, 1) },
    Shortcut("Ctrl+-", "Everything smaller", Key.Minus, KeyGroup.WINDOW, ctrl = true) { a, _ -> Zoom.step(a.prefs, -1) },
    Shortcut("Ctrl+Space", "Start or pause anywhere", Key.Spacebar, KeyGroup.FOCUS, ctrl = true) { a, _ -> a.focus.let { if (it.timer.running) it.pause() else it.start() } },
    Shortcut("F5", "Sync now", Key.F5, KeyGroup.WINDOW) { a, _ -> a.scope.launch { a.session.sync() } },
    if (IS_MAC) Shortcut("Alt+Left", "Back", Key.LeftBracket, KeyGroup.WINDOW, ctrl = true) { a, b -> if (!b.back()) a.back() } else Shortcut("Alt+Left", "Back", Key.DirectionLeft, KeyGroup.WINDOW, alt = true) { a, b -> if (!b.back()) a.back() },
    Shortcut("Esc", "Back, or close a box", Key.Escape, KeyGroup.WINDOW) { a, b -> if (!b.back()) a.back() },
)

/** Runs the shortcut [e] means; false when it means none, so typing goes on as usual. Boxes that are open get the keys first. */
fun handleShortcut(e: KeyEvent, app: AppController, back: BackStack): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    if (app.calm.key()) return true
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

/** Keys and wheel turns that are answered elsewhere: by the Focus page, by every long page, by what the mouse is over. */
private val MORE_KEYS = listOf(
    Triple(KeyGroup.WINDOW, "Scroll the page", "PgUp / PgDn"), Triple(KeyGroup.WINDOW, "Top or end of the page", "Home / End"),
    Triple(KeyGroup.FOCUS, "Start or pause on its page", "Space"), Triple(KeyGroup.FOCUS, "Longer or shorter", "Up / Down"),
    Triple(KeyGroup.FOCUS, "Longer or shorter, on the dial", "Wheel"), Triple(KeyGroup.FOCUS, "One minute, on the dial", "Shift+Wheel"),
    Triple(KeyGroup.MOUSE, "Larger or smaller", "Ctrl+Wheel"), Triple(KeyGroup.MOUSE, "Calendar: earlier or later", "Alt+Wheel"),
)

/** What "Keyboard shortcuts" lists under [group]: what it does, and its keys. */
internal fun keysOf(group: KeyGroup): List<Pair<String, String>> =
    SHORTCUTS.filter { it.group == group }.distinctBy { it.what }.map { it.what to it.keys } + MORE_KEYS.filter { it.first == group }.map { it.second to keyText(it.third) }

/** The single keys of "Ctrl+N", "Ctrl++" or a Mac's "\u2318N", in the order they are pressed. */
internal fun singleKeys(keys: String): List<String> {
    if (keys.length > 1 && keys[0] == '\u2318') return listOf("\u2318", keys.drop(1))
    val plus = keys.indexOf('+')
    return if (plus in 1 until keys.lastIndex) listOf(keys.take(plus), keys.drop(plus + 1)) else listOf(keys)
}

/** The groups side by side: about equally high in three columns and in two, all under each other in a narrow window or with large words. */
private fun keyColumns(room: Float): List<List<KeyGroup>> = when {
    room >= 840 -> listOf(listOf(KeyGroup.ADD, KeyGroup.FOCUS), listOf(KeyGroup.PAGES), listOf(KeyGroup.WINDOW, KeyGroup.MOUSE))
    room >= 560 -> listOf(listOf(KeyGroup.ADD, KeyGroup.PAGES), listOf(KeyGroup.WINDOW, KeyGroup.FOCUS, KeyGroup.MOUSE))
    else -> listOf(KeyGroup.entries)
}

@Composable
fun ShortcutsDialog(onClose: () -> Unit) = GlassForm("Keyboard shortcuts", onClose, maxWidth = 1080) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = keyColumns(maxWidth.value / LocalDensity.current.fontScale)
        Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
            for (column in columns) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xl)) { for (group in column) KeyList(group) }
        }
    }
}
/** Wide enough that the keys of one column are not read with the words of the next. */
private val KEY_GAP = 40.dp

@Composable
private fun KeyList(group: KeyGroup) = Column {
    CardTitle(group.title, Modifier.padding(bottom = Space.sm))
    for ((what, keys) in keysOf(group)) Row(Modifier.fillMaxWidth().heightIn(min = 34.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) {
        Text(what, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        KeyHint(keys)
    }
}

/** Each key by itself, as it is on the keyboard; "or" stands between two that do different things. */
@Composable
private fun KeyHint(keys: String) = Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
    for ((i, one) in keys.split(" / ").withIndex()) {
        if (i > 0) Text("or", style = MaterialTheme.typography.labelMedium, color = Lc.muted)
        for (k in singleKeys(one)) Box(Modifier.background(Lc.field, Corners.Pill).widthIn(min = 26.dp).padding(horizontal = Space.sm, vertical = 3.dp), Alignment.Center) {
            Text(k, style = MaterialTheme.typography.labelMedium, color = Lc.ink, maxLines = 1)
        }
    }
}
