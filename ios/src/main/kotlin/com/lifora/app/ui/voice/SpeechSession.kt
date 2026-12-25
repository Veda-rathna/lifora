@file:OptIn(ExperimentalForeignApi::class)

package com.lifora.app.ui.voice

import com.lifora.app.platform.DEVICE
import androidx.compose.runtime.Composable
import com.lifora.app.domain.Voice
import com.lifora.app.notify.PhoneNotes.main
import com.lifora.app.platform.PlatformContext
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryRecord
import platform.AVFAudio.AVAudioSessionModeMeasurement
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
import platform.Foundation.NSLocale
import platform.Foundation.localeIdentifier
import platform.Speech.SFSpeechAudioBufferRecognitionRequest
import platform.Speech.SFSpeechRecognitionResult
import platform.Speech.SFSpeechRecognitionTask
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.Speech.SFTranscription

/**
 * One listening turn: words stream to [onText] while the person speaks. Apple's recogniser turns them into text and does not end by itself, so this ends it
 * after a pause ([Voice.checkStop]). A pause inside an entry ("Petrol..." without an amount) gets a little longer. [onEnd] is called exactly once.
 * Must be used on the main thread.
 */
class SpeechSession(
    @Suppress("UNUSED_PARAMETER") context: PlatformContext,
    private val lang: String,
    private val onText: (String) -> Unit,
    private val onEnd: () -> Unit,
    private val onProblem: (Problem) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
    private val help: SpeechHelp = SpeechHelp(),
    /** how loud it is, 0 to 1, for the picture around the mic */
    private val onLevel: (Float) -> Unit = {},
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val engine = AVAudioEngine()
    private var request: SFSpeechAudioBufferRecognitionRequest? = null
    private var task: SFSpeechRecognitionTask? = null
    private var tick: Job? = null
    private var clock = Voice.startClock(now())
    private var said = ""
    private var ended = false
    private var stopping = false

    fun start() {
        val rec = recognizer(lang) ?: return fail(Problem.LANGUAGE)
        if (!rec.available) return fail(Problem.OTHER)
        val audio = AVAudioSession.sharedInstance()
        if (!audio.setCategory(AVAudioSessionCategoryRecord, AVAudioSessionModeMeasurement, 0u, null) || !audio.setActive(true, null)) return fail(Problem.OTHER)
        val q = SFSpeechAudioBufferRecognitionRequest()
        q.shouldReportPartialResults = true
        q.contextualStrings = help.hints().take(100)
        request = q
        val mic = engine.inputNode
        val format = mic.outputFormatForBus(0u)
        // a phone call, or another app that holds the microphone: starting then would end the app
        if (format.sampleRate <= 0.0 || format.channelCount == 0u) return fail(Problem.OTHER)
        mic.installTapOnBus(0u, 2048u, format) { buffer, _ ->
            if (buffer != null) { q.appendAudioPCMBuffer(buffer); val l = loud(buffer); main { if (!ended) onLevel(l) } }
        }
        engine.prepare()
        if (!engine.startAndReturnError(null)) return fail(Problem.OTHER)
        clock = Voice.startClock(now())
        task = rec.recognitionTaskWithRequest(q) { result, error -> main { heard(result, error != null) } }
        tick = scope.launch {
            while (!ended && !stopping) {
                delay(250)
                val t = now()
                if (Voice.checkStop(clock, t) == null) continue
                if (said.isNotEmpty() && !help.enough(said) && t - clock.lastHeard < Voice.SPEAKING_MS && t - clock.startedAt < Voice.MAX_MS) continue
                stop()
            }
        }
    }

    private fun heard(result: SFSpeechRecognitionResult?, failed: Boolean) {
        if (ended) return
        if (result != null) {
            val final = result.isFinal()
            val all = result.transcriptions.mapNotNull { (it as? SFTranscription)?.formattedString }
            val t = if (final) help.best(all.filter { it.isNotBlank() }, "") else result.bestTranscription.formattedString
            if (t.isNotBlank() && t != said) { said = t; clock = Voice.heard(clock, now(), t); onText(t) }
            if (final) return finish()
        }
        if (failed) { if (said.isEmpty()) onProblem(if (stopping || now() - clock.startedAt > 2000) Problem.QUIET else Problem.OTHER); finish() }
    }

    private fun fail(p: Problem) { onProblem(p); finish() }

    /** Stops listening; what was heard so far still arrives. */
    fun stop() {
        if (ended || stopping) return
        stopping = true
        engine.stop(); request?.endAudio()
        // the last words can take a moment on a slow connection; a recogniser that never answers must not keep the button stuck
        scope.launch { delay(2500); if (!ended) { if (said.isEmpty()) onProblem(Problem.QUIET); finish() } }
    }

    /** Stops at once and says nothing more: the page is closing. */
    fun cancel() { stopping = true; finish() }

    private fun finish() {
        if (ended) return
        ended = true
        tick?.cancel()
        if (request != null) { engine.inputNode.removeTapOnBus(0u); engine.stop() }
        task?.cancel(); task = null; request = null
        // music that played before may go on
        AVAudioSession.sharedInstance().setActive(false, AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, null)
        onLevel(0f)
        onEnd()
    }

    private companion object {
        fun loud(b: AVAudioPCMBuffer): Float {
            val x = b.floatChannelData?.get(0) ?: return 0f
            val n = b.frameLength.toInt()
            if (n == 0) return 0f
            var sum = 0f
            for (i in 0 until n) sum += x[i] * x[i]
            return (kotlin.math.sqrt(sum / n) * 8f).coerceIn(0f, 1f)
        }
    }
}

/** Apple's recogniser for "en-IN" or "ta-IN"; null when Apple does not know the language. */
private fun recognizer(lang: String): SFSpeechRecognizer? {
    val known = SFSpeechRecognizer.supportedLocales().mapNotNull { (it as? NSLocale)?.localeIdentifier?.replace('_', '-') }
    return if (known.any { it.startsWith(lang) }) SFSpeechRecognizer(NSLocale(lang)) else null
}

/** An iPhone always can; whether it knows the language is said when listening starts. */
internal fun canListen(@Suppress("UNUSED_PARAMETER") context: PlatformContext): Boolean = true

/** Asks for speech and then the microphone, each once; [onResult] says whether both may be used. */
@Composable
internal fun rememberMicPermission(onResult: (Boolean) -> Unit): () -> Unit = {
    SFSpeechRecognizer.requestAuthorization { s ->
        main { if (s != SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized) onResult(false) else AVAudioSession.sharedInstance().requestRecordPermission { ok -> main { onResult(ok) } } }
    }
}

/** Lifora's page in the iPhone's Settings. */
internal fun openAppSettings(@Suppress("UNUSED_PARAMETER") context: PlatformContext) = com.lifora.app.platform.openSettings()

/** The parts of the mic's texts that name the iPhone's own things. */
internal val MIC_EXPLAIN get() = "Your $DEVICE will ask to use speech recognition and the microphone. Lifora turns your words into text; Apple's speech service does this."
internal const val MIC_LANGUAGE = "iPhones cannot listen in this language yet. Pick the other one, or use the mic key on a keyboard for it."
