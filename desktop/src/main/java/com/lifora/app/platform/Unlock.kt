package com.lifora.app.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassDialog
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.shell.DeviceUnlock
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the lock is opened with, for texts. */
val UNLOCK_WAYS: String get() = SystemUnlock.name?.let { "$it or a PIN" } ?: "a PIN"

/** The computer's own way first, where it has one; otherwise, or when that is closed, Lifora's PIN. [Unlocker.newPin] sets or changes it. */
internal class Unlocker(private val prefs: UiPrefs) : DeviceUnlock {
    /** The question for the PIN that is open: its title and who waits for the answer. */
    var asking by mutableStateOf<Pair<String, CompletableDeferred<Boolean>>?>(null)
    var setting by mutableStateOf<CompletableDeferred<Boolean>?>(null)
    var hasPin by mutableStateOf(Pin.isSet(prefs))
    override val ready: Boolean get() = hasPin || SystemUnlock.name != null
    /** Whoever has just set the PIN need not type it a third time. */
    private var fresh = false
    override suspend fun prepare(): Boolean = hasPin || newPin().also { fresh = it }
    override suspend fun ask(why: String): Boolean {
        if (fresh) { fresh = false; return true }
        if (SystemUnlock.name != null && SystemUnlock.ask(why)) return true
        if (!hasPin) return false
        val d = CompletableDeferred<Boolean>(); asking = why to d
        return try { d.await() } finally { asking = null }
    }
    suspend fun newPin(): Boolean {
        val d = CompletableDeferred<Boolean>(); setting = d
        return try { d.await() } finally { setting = null; hasPin = Pin.isSet(prefs) }
    }
}

@Composable
fun rememberUnlock(): DeviceUnlock {
    val ctx = platformContext
    val prefs = remember(ctx) { UiPrefs(ctx) }
    val u = remember(prefs) { Unlocker(prefs) }
    LaunchedEffect(Unit) { SystemUnlock.look() }
    u.asking?.let { (why, d) ->
        PinDialog(why, { d.complete(false) }) { PinEntry(prefs, "Continue", onCancel = { d.complete(false) }) { d.complete(true) } }
    }
    u.setting?.let { d -> PinDialog("Set a PIN", { d.complete(false) }) { NewPin(prefs, { d.complete(false) }) { d.complete(true) } } }
    return u
}

@Composable
private fun PinDialog(title: String, onClose: () -> Unit, content: @Composable () -> Unit) = GlassDialog(onClose, Modifier.padding(Space.lg).widthIn(max = 360.dp)) {
    Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) { CardTitle(title); content() }
}

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, error: String? = null, done: () -> Unit) = LTextField(
    value, { onChange(it.filter(Char::isDigit).take(Pin.MAX)) }, modifier, label = label, error = error, visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { done() }),
)

/** The field for the PIN with its button. After too many wrong tries it counts down until the next one. */
@Composable
internal fun PinEntry(prefs: UiPrefs, ok: String, wide: Boolean = false, onCancel: (() -> Unit)? = null, onRight: () -> Unit) {
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var wait by remember { mutableIntStateOf(Pin.wait(prefs)) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(wait > 0) { while (wait > 0) { delay(1000); wait = Pin.wait(prefs) } }
    fun go() {
        if (busy || wait > 0 || pin.length < Pin.MIN) return
        busy = true
        scope.launch {
            // slow on purpose, so not on the thread that draws
            val right = withContext(Dispatchers.Default) { Pin.check(prefs, pin) }
            busy = false; pin = ""; wrong = !right; wait = Pin.wait(prefs)
            if (right) onRight() else runCatching { focus.requestFocus() }
        }
    }
    PinField(pin, { pin = it; wrong = false }, "PIN", Modifier.focusRequester(focus), error = if (wait > 0) "Too many wrong tries. Try again in ${if (wait < 60) "$wait seconds" else "${(wait + 59) / 60} minutes"}." else if (wrong) "That is not the PIN." else null, done = ::go)
    Buttons {
        if (onCancel != null) GhostButton("Cancel", onCancel)
        PrimaryButton(ok, ::go, if (wide) Modifier.fillMaxWidth() else Modifier, enabled = !busy && wait == 0 && pin.length >= Pin.MIN)
    }
}

@Composable
private fun NewPin(prefs: UiPrefs, onCancel: () -> Unit, onSet: () -> Unit) {
    val focus = remember { FocusRequester() }
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var differ by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun save() { if (a.length < Pin.MIN) return; if (a != b) { differ = true; return }; Pin.set(prefs, a); onSet() }
    Text("${Pin.MIN} to ${Pin.MAX} digits, for Lifora on this computer only.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    PinField(a, { a = it; differ = false }, "New PIN", Modifier.focusRequester(focus)) { save() }
    PinField(b, { b = it; differ = false }, "The same PIN again", error = if (differ) "The two are not the same." else null) { save() }
    Buttons { GhostButton("Cancel", onCancel); PrimaryButton("Save PIN", ::save, enabled = a.length >= Pin.MIN && b.isNotEmpty()) }
}

@Composable
private fun Buttons(content: @Composable () -> Unit) = FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End), verticalArrangement = Arrangement.spacedBy(Space.xs)) { content() }

/** Escape does nothing on the lock page of a computer. */
fun leaveApp(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext) = Unit
