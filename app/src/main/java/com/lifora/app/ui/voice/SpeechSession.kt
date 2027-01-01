package com.lifora.app.ui.voice

import com.lifora.app.domain.APP
import com.lifora.app.platform.DEVICE
import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.lifora.app.domain.Voice

/** Maps an android.speech.SpeechRecognizer.ERROR_* code to the web's recogniser error names (see [Voice.errorKind]). */
fun recognizerErrorName(code: Int): String = when (code) {
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "not-allowed"
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no-speech"
    SpeechRecognizer.ERROR_CLIENT -> "aborted"
    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "network"
    SpeechRecognizer.ERROR_AUDIO -> "audio-capture"
    else -> "service-error"
}

fun problemOf(code: Int): Problem? = when (Voice.errorKind(recognizerErrorName(code))) {
    Voice.ErrorKind.DENIED -> Problem.DENIED
    Voice.ErrorKind.QUIET -> Problem.QUIET
    Voice.ErrorKind.OTHER -> if (code == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || code == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) Problem.LANGUAGE else Problem.OTHER
    Voice.ErrorKind.IGNORE -> null
}

/**
 * One listening turn: words stream to [onText] while the person speaks (interim results).
 *
 * Android's recogniser ends by itself at the first short pause, whatever it is asked. When the words so far are not [SpeechHelp.enough]
 * ("Petrol..." without an amount) this starts it again and joins the pieces, so a pause to think does not cut the sentence off. It ends after a
 * pause of [Voice.SILENCE_MS], when nothing is said at the start, or after [Voice.MAX_MS].
 * Google's own speech service is used when the phone has it (some phones are set to a weaker one); if it does not start, the phone's choice is.
 * [onEnd] is called exactly once. Must be used on the main thread.
 */
class SpeechSession(
    private val context: Context,
    private val lang: String,
    private val onText: (String) -> Unit,
    private val onEnd: () -> Unit,
    private val onProblem: (Problem) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
    private val help: SpeechHelp = SpeechHelp(),
    /** how loud it is, 0 to 1, for the picture around the mic */
    private val onLevel: (Float) -> Unit = {},
) {
    private val handler = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null
    /** what the recogniser talks to; tests do too */
    internal var listener: RecognitionListener? = null
        private set
    private var turn = 0
    private var clock = Voice.startClock(now())
    /** the finished pieces */
    private var done = ""
    /** the piece being said */
    private var live = ""
    private var ended = false
    private var stopping = false
    private val services: MutableList<ComponentName?> = (listOfNotNull(google(context)) + null).toMutableList()
    private var retries = 0

    private val tick = object : Runnable {
        override fun run() {
            if (ended || stopping) return
            if (Voice.checkStop(clock, now()) != null) stop() else handler.postDelayed(this, 250)
        }
    }

    private fun joined() = "$done $live".trim()

    fun start() {
        clock = Voice.startClock(now())
        listen()
        if (!ended) handler.postDelayed(tick, 250)
    }

    /** Starts the recogniser, also for the next piece of the same sentence. */
    private fun listen() {
        val my = ++turn
        try { rec?.destroy() } catch (_: Exception) { /* ignore */ }
        val r = try {
            services.first()?.let { SpeechRecognizer.createSpeechRecognizer(context, it) } ?: SpeechRecognizer.createSpeechRecognizer(context)
        } catch (_: Exception) { null }
        if (r == null) { if (!nextService()) { onProblem(Problem.OTHER); finish() }; return }
        rec = r
        val l = object : RecognitionListener {
            private val old get() = my != turn || ended
            override fun onReadyForSpeech(params: Bundle?) { if (!old && !clock.heard) clock = clock.copy(lastHeard = now()) }
            override fun onBeginningOfSpeech() { if (!old) clock = Voice.speaking(clock, now(), true) }
            override fun onRmsChanged(rmsdB: Float) { if (!old) onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f)) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { if (!old) clock = Voice.speaking(clock, now(), false) }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                if (old) return
                val t = Voice.joinTranscript(listOf(guesses(partialResults)))
                if (t.isEmpty()) return // some phones send empty ones in between
                live = t
                clock = Voice.heard(clock, now(), t)
                onText(joined())
            }
            override fun onResults(results: Bundle?) {
                if (old) return
                val l = guesses(results).filter { it.isNotBlank() }
                // an empty result after words were shown: the words count
                commit(if (l.isEmpty()) live else help.best(l, done))
                goOn()
            }
            override fun onError(error: Int) {
                if (old) return
                val p = problemOf(error)
                if (live.isNotEmpty()) { commit(live); if (p == Problem.QUIET || p == Problem.OTHER || p == null) { goOn(canRestart = p != Problem.OTHER); return } }
                if (stopping || (done.isNotEmpty() && p != Problem.DENIED)) { if (done.isEmpty() && p == Problem.QUIET) onProblem(p); finish(); return }
                if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && retries++ < 2) { handler.postDelayed({ if (!ended && !stopping && my == turn) listen() }, 300); return }
                // the service itself cannot listen: try the other one before giving up
                if (p != Problem.QUIET && nextService()) return
                onProblem(p ?: Problem.OTHER)
                finish()
            }
        }
        listener = l
        r.setRecognitionListener(l)
        try { r.startListening(intent()) } catch (_: Exception) { if (!nextService()) { onProblem(Problem.OTHER); finish() } }
    }

    private fun nextService(): Boolean {
        if (services.size < 2) return false
        services.removeAt(0)
        listen()
        return true
    }

    private fun intent(): Intent {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, Voice.SILENCE_MS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, Voice.SILENCE_MS)
        if (Build.VERSION.SDK_INT >= 33) help.hints().takeIf { it.isNotEmpty() }?.let { i.putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(it)) }
        return i
    }

    private fun guesses(b: Bundle?): List<String> = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()

    private fun commit(t: String) {
        live = ""
        if (t.isBlank()) return
        done = Voice.joinTranscript(listOf(listOf(done), listOf(t)))
        clock = Voice.heard(clock, now(), t).copy(speaking = false)
        onText(done)
    }

    /** A piece has ended: listen for the rest, or stop here. */
    private fun goOn(canRestart: Boolean = true) {
        clock = clock.copy(speaking = false)
        if (stopping || !canRestart || done.isEmpty() || help.enough(done) || Voice.checkStop(clock, now()) == Voice.StopReason.TIMEOUT) finish() else listen()
    }

    /** Stops listening; what was heard so far still arrives. */
    fun stop() {
        if (ended || stopping) return
        stopping = true
        try { rec?.stopListening() } catch (_: Exception) { finish() }
        // the last words can take a moment on a slow connection; a recogniser that never answers must not keep the button stuck
        handler.postDelayed({ if (live.isNotEmpty()) commit(live); finish() }, 2500)
    }

    /** Stops at once and says nothing more: the page is closing. */
    fun cancel() { stopping = true; finish() }

    private fun finish() {
        if (ended) return
        ended = true
        handler.removeCallbacksAndMessages(null)
        try { rec?.destroy() } catch (_: Exception) { /* ignore */ }
        rec = null
        onLevel(0f)
        onEnd()
    }

    companion object {
        private const val GOOGLE = "com.google.android.googlequicksearchbox"

        /** Google's speech service, the one behind voice search, or null when the phone does not have it. */
        fun google(context: Context): ComponentName? = try {
            context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE).setPackage(GOOGLE), 0)
                .firstOrNull()?.serviceInfo?.let { ComponentName(it.packageName, it.name) }
        } catch (_: Exception) { null }
    }
}

/** False when the phone has no speech service at all. */
internal fun canListen(context: Context): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

/** Asks for the microphone; [onResult] says whether it may be used, at once when that is known already. */
@Composable
internal fun rememberMicPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult(it) }
    return { if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) onResult(true) else launcher.launch(Manifest.permission.RECORD_AUDIO) }
}

/** The phone's page with this app's permissions. */
internal fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** The parts of the mic's texts that name Android's own things. */
internal val MIC_EXPLAIN get() = "Your $DEVICE will ask to use the microphone. $APP turns your words into text; the $DEVICE's speech service (usually Google) does this."
internal val MIC_LANGUAGE get() = "Your $DEVICE cannot listen in this language yet. Add it in the Google app under Settings, Voice, or pick the other one."
