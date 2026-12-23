package com.lifora.app.ui.components

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import com.lifora.app.platform.IS_COMPUTER

/** On a computer the first field in here is ready for typing as soon as it shows. On a phone nothing happens: the keyboard only comes when a field is tapped. */
@Composable
fun Modifier.typeAtOnce(): Modifier {
    if (!IS_COMPUTER) return this
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
    return focusRequester(first).focusGroup()
}

/** What Enter does in a form on a computer: its main button. The footer sets [save], null while the button is off. */
class FormEnter {
    internal var save: (() -> Unit)? = null
    private var last = 0L
    internal fun press(): Boolean {
        val run = save ?: return false
        // a key held down saves once
        val now = System.currentTimeMillis()
        if (now - last > 600) { last = now; run() }
        return true
    }
}
val LocalFormEnter = compositionLocalOf<FormEnter?> { null }

/** Enter in a field of one line. A field of several lines and a button in focus use Enter themselves. */
fun Modifier.enterSaves(form: FormEnter): Modifier = if (!IS_COMPUTER) this else onKeyEvent { (it.key == Key.Enter || it.key == Key.NumPadEnter) && it.type == KeyEventType.KeyDown && form.press() }
