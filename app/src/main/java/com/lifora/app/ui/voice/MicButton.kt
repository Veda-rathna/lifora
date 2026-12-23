package com.lifora.app.ui.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lifora.app.ui.components.ExplainDialog
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.liquidGlass
import com.lifora.app.ui.components.swell
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.theme.Lc

/** Wording of the mic (src/MicButton.tsx, src/voice.tsx), with the Android differences in the permission box. */
object MicTexts {
    const val EXPLAIN_TITLE = "Use the microphone?"
    const val EXPLAIN_BODY = "Your phone will ask to use the microphone. Lifora turns your words into text; the phone's speech service (usually Google) does this."
    const val NO_SUPPORT = "Use the mic key on your keyboard to speak"
    const val QUIET = "Didn't catch that, try again"
    const val OTHER = "Could not listen. Check your connection and try again, or type it."
    const val LANGUAGE = "Your phone cannot listen in this language yet. Add it in the Google app under Settings, Voice, or pick the other one."
    const val BLOCKED_TITLE = "Microphone is blocked"
    const val BLOCKED_BODY = "To use your voice, allow the microphone for Lifora: open the app's settings on your phone, set Microphone to Allow, then try again."
    /** Same name the web keeps in localStorage ("mic explained once"). */
    const val EXPLAINED_KEY = "remember.micExplained"
}

/**
 * Holds one mic: listening or not, the hint under it and the boxes it shows. Use with [MicButton] and [MicStatus].
 * Tapping starts: (1) no speech service on the phone -> hint and [onFallback]; (2) first time ever -> the explanation box;
 * (3) microphone permission (system box); (4) listening in the language of `settings.voiceLang` (en-IN by default).
 */
@Stable
class MicState internal constructor(
    private val context: Context,
    private val prefs: com.lifora.app.ui.shell.UiPrefs?,
    private val lang: () -> String,
    private val onText: (String) -> Unit,
    private val onStart: () -> Unit,
    private val onFallback: (() -> Unit)?,
    private val help: SpeechHelp,
    private val requestPermission: () -> Unit,
) {
    var listening by mutableStateOf(false)
        private set
    var hint by mutableStateOf("")
        private set
    var explaining by mutableStateOf(false)
        private set
    var blocked by mutableStateOf(false)
        private set
    /** how loud the voice is, 0 to 1 */
    var level by mutableStateOf(0f)
        private set
    private var session: SpeechSession? = null

    fun supported(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun toggle() { if (listening) session?.stop() else start() }

    fun start() {
        hint = ""
        if (!supported()) { hint = MicTexts.NO_SUPPORT; onFallback?.invoke(); return }
        if (prefs?.get(MicTexts.EXPLAINED_KEY) == null) { explaining = true; return }
        ensurePermission()
    }

    internal fun explainedContinue() { explaining = false; prefs?.set(MicTexts.EXPLAINED_KEY, "1"); ensurePermission() }
    internal fun explainedCancel() { explaining = false }
    internal fun closeBlocked() { blocked = false }

    internal fun openAppSettings() {
        blocked = false
        runCatching {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun ensurePermission() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen() else requestPermission()
    }

    internal fun permissionResult(granted: Boolean) { if (granted) listen() else blocked = true }

    private fun listen() {
        if (listening) return
        onStart()
        listening = true
        session = SpeechSession(
            context, lang(), onText,
            onEnd = { listening = false; session = null },
            onProblem = {
                when (it) {
                    Problem.QUIET -> hint = MicTexts.QUIET
                    Problem.DENIED -> blocked = true
                    Problem.LANGUAGE -> hint = MicTexts.LANGUAGE
                    Problem.OTHER -> hint = MicTexts.OTHER
                }
            },
            help = help, onLevel = { level = it },
        ).also { it.start() }
    }

    /** Stops at once; nothing more is heard. */
    fun cancel() { session?.cancel(); session = null }
}

/**
 * [onText] gets all the words heard so far (they change while the person speaks), [onStart] runs just before listening begins. [help] makes the
 * phone listen for the right words. [autoStart] starts once when shown.
 */
@Composable
fun rememberMic(onText: (String) -> Unit, onStart: () -> Unit = {}, onFallback: (() -> Unit)? = null, help: SpeechHelp = SpeechHelp(), autoStart: Boolean = false): MicState {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val text = rememberUpdatedState(onText)
    val begin = rememberUpdatedState(onStart)
    val fallback = rememberUpdatedState(onFallback)
    val holder = remember { arrayOfNulls<MicState>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { holder[0]?.permissionResult(it) }
    val mic = remember {
        MicState(ctx, app.prefs, { app.state.settings.voiceLang ?: "en-IN" }, { text.value(it) }, { begin.value() }, { fallback.value?.invoke() }, help, { launcher.launch(Manifest.permission.RECORD_AUDIO) }).also { holder[0] = it }
    }
    DisposableEffect(mic) { onDispose { mic.cancel() } }
    if (autoStart) LaunchedEffect(Unit) { mic.start() }
    return mic
}

/** The mic of the voice sheet: 56 dp, white while it listens, with a ring that grows with the voice. Also draws the boxes the mic needs. */
@Composable
fun MicButton(mic: MicState, modifier: Modifier = Modifier) {
    if (mic.explaining) ExplainDialog(MicTexts.EXPLAIN_TITLE, MicTexts.EXPLAIN_BODY, "Continue", "Not now", mic::explainedContinue, mic::explainedCancel)
    if (mic.blocked) ExplainDialog(MicTexts.BLOCKED_TITLE, MicTexts.BLOCKED_BODY, "Open settings", "Not now", mic::openAppSettings, mic::closeBlocked)
    val on = mic.listening
    val c = Lc
    val press = remember { MutableInteractionSource() }
    val level by androidx.compose.animation.core.animateFloatAsState(if (on) mic.level else 0f, label = "voice")
    Box(
        modifier.size(72.dp).drawBehind { if (on) drawCircle(c.accent.copy(alpha = .14f), radius = 29.dp.toPx() + 7.dp.toPx() * level) }
            .clickable(role = Role.Button, interactionSource = press, indication = null, onClick = mic::toggle)
            .semantics { selected = on; contentDescription = if (on) "Stop listening" else "Speak" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.swell(press, .06f).size(56.dp).then(if (on) Modifier.clip(CircleShape).background(c.accent) else Modifier.liquidGlass()), contentAlignment = Alignment.Center) {
            Icon(if (on) Icons.Outlined.Stop else Icons.Outlined.Mic, null, Modifier.size(24.dp), tint = if (on) c.onAccent else c.ink)
        }
    }
}

/** What the mic is doing, or the hint after a problem. Draw it by the button. */
@Composable
fun MicStatus(mic: MicState, idle: String, modifier: Modifier = Modifier) {
    Text(if (mic.listening) "Listening\u2026" else mic.hint.ifEmpty { idle }, modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
}

/** The round mic beside a field or in a header: opens the voice sheet, already listening. [money]: only money entries are expected. */
@Composable
fun VoiceButton(money: Boolean = false, modifier: Modifier = Modifier, onOpen: () -> Unit = {}) {
    val app = LocalApp.current
    GlassIconButton(Icons.Outlined.Mic, if (money) "Add money by voice" else "Add by voice", { onOpen(); app.modal = ShellModal.Voice(money) }, modifier)
}
