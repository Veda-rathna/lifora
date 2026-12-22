package com.lifora.app.ui.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
import com.lifora.app.ui.components.liquidGlass
import com.lifora.app.ui.components.swell
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Wording of the mic (src/MicButton.tsx, src/voice.tsx), with the Android differences in the permission box. */
object MicTexts {
    const val EXPLAIN_TITLE = "Use the microphone?"
    const val EXPLAIN_BODY = "Your phone will ask to use the microphone. Lifora turns your words into text; the phone's speech service (usually Google) does this."
    const val NO_SUPPORT = "Use the mic key on your keyboard to speak"
    const val QUIET = "Didn't catch that, try again"
    const val OTHER = "Voice entry did not work. You can type instead."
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
    private val onFallback: (() -> Unit)?,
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
        listening = true
        session = SpeechSession(
            context, lang(), onText,
            onEnd = { listening = false; session = null },
            onProblem = {
                when (it) {
                    Problem.QUIET -> hint = MicTexts.QUIET
                    Problem.DENIED -> blocked = true
                    Problem.OTHER -> hint = MicTexts.OTHER
                }
            },
        ).also { it.start() }
    }

    internal fun dispose() { session?.stop(); session = null }
}

/** Tests and screenshots set this to skip the real network check. */
internal var onlineOverride: Boolean? = null

/** True while the phone is online (the web hides the mic offline: speech needs the network). Assumed online when unknown. */
@Composable
fun rememberOnline(): Boolean {
    onlineOverride?.let { return it }
    val ctx = LocalContext.current
    var online by remember { mutableStateOf(isOnline(ctx)) }
    DisposableEffect(ctx) {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online = true }
            override fun onLost(network: Network) { online = isOnline(ctx) }
        }
        runCatching { cm?.registerDefaultNetworkCallback(cb) }
        onDispose { runCatching { cm?.unregisterNetworkCallback(cb) } }
    }
    return online
}

private fun isOnline(ctx: Context): Boolean {
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/** [onText] gets all the words heard so far (they change while the person speaks). [autoStart] starts once when shown. */
@Composable
fun rememberMic(onText: (String) -> Unit, onFallback: (() -> Unit)? = null, autoStart: Boolean = false): MicState {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val text = rememberUpdatedState(onText)
    val fallback = rememberUpdatedState(onFallback)
    val lang = rememberUpdatedState(app.state.settings.voiceLang ?: "en-IN")
    val holder = remember { arrayOfNulls<MicState>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { holder[0]?.permissionResult(it) }
    val mic = remember {
        MicState(ctx, app.prefs, { lang.value }, { text.value(it) }, { fallback.value?.invoke() }, { launcher.launch(Manifest.permission.RECORD_AUDIO) }).also { holder[0] = it }
    }
    DisposableEffect(mic) { onDispose { mic.dispose() } }
    if (autoStart) LaunchedEffect(Unit) { mic.start() }
    return mic
}

/** The round glass mic button (48 dp, as tall as a field). Hidden while offline. Also draws the boxes the mic needs. */
@Composable
fun MicButton(mic: MicState, modifier: Modifier = Modifier, label: String = "Speak") {
    if (mic.explaining) ExplainDialog(MicTexts.EXPLAIN_TITLE, MicTexts.EXPLAIN_BODY, "Continue", "Not now", mic::explainedContinue, mic::explainedCancel)
    if (mic.blocked) ExplainDialog(MicTexts.BLOCKED_TITLE, MicTexts.BLOCKED_BODY, "Open settings", "Not now", mic::openAppSettings, mic::closeBlocked)
    if (!rememberOnline()) return
    val on = mic.listening
    val c = Lc
    val press = remember { MutableInteractionSource() }
    Box(
        modifier.size(Space.tap).clickable(role = Role.Button, interactionSource = press, indication = null, onClick = mic::toggle)
            .semantics { selected = on; contentDescription = if (on) "Stop listening" else label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.swell(press, .09f).size(Space.tap).then(if (on) Modifier.clip(CircleShape).background(c.accent) else Modifier.liquidGlass()), contentAlignment = Alignment.Center) {
            Icon(if (on) Icons.Outlined.Stop else Icons.Outlined.Mic, null, Modifier.size(20.dp), tint = if (on) c.onAccent else c.ink)
        }
    }
}

/** "Listening" while the mic is on (the button itself stops it), or the hint after a problem. Draw it under the field. */
@Composable
fun MicStatus(mic: MicState, modifier: Modifier = Modifier) {
    if (!rememberOnline()) return
    val text = if (mic.listening) "Listening\u2026 tap the mic to stop" else mic.hint
    if (text.isNotEmpty()) Text(text, modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
}
