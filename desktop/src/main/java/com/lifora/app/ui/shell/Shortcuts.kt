package com.lifora.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.BackStack
import com.lifora.app.ui.components.GlassForm
import com.lifora.app.ui.theme.Lc
import kotlinx.coroutines.launch

/** A shortcut of the whole window: its keys as shown to the person, what it does, and when it matches. */
class Shortcut(val keys: String, val what: String, val key: Key, val ctrl: Boolean = false, val alt: Boolean = false, val shift: Boolean = false, val run: (AppController, BackStack) -> Unit)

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
    Shortcut("Ctrl+,", "Settings", Key.Comma, ctrl = true) { a, _ -> a.open(Place.SETTINGS) },
    Shortcut("F5", "Sync now", Key.F5) { a, _ -> a.scope.launch { a.session.sync() } },
    Shortcut("Alt+Left", "Back", Key.DirectionLeft, alt = true) { a, b -> if (!b.back()) a.back() },
    Shortcut("Esc", "Back, or close a box", Key.Escape) { a, b -> if (!b.back()) a.back() },
)

/** Runs the shortcut [e] means; false when it means none, so typing goes on as usual. Boxes that are open get the keys first. */
fun handleShortcut(e: KeyEvent, app: AppController, back: BackStack): Boolean {
    if (e.type != KeyEventType.KeyDown || app.add != null || app.modal != null || app.asking != null) return false
    val s = SHORTCUTS.firstOrNull { it.key == e.key && it.ctrl == e.isCtrlPressed && it.alt == e.isAltPressed && it.shift == e.isShiftPressed } ?: return false
    s.run(app, back)
    return true
}

@Composable
fun ShortcutsDialog(onClose: () -> Unit) = GlassForm("Keyboard shortcuts", onClose, maxWidth = 440) {
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (s in SHORTCUTS.distinctBy { it.what }) Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(s.what, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            KeyHint(s.keys)
        }
    }
}

@Composable
fun KeyHint(keys: String) = Text(keys, Modifier.background(Lc.field, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = Lc.muted, maxLines = 1)
