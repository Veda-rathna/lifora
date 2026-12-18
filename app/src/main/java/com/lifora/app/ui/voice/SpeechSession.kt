package com.lifora.app.ui.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.lifora.app.domain.Voice

/** What went wrong, as the web's `Problem` ('denied' | 'quiet' | 'other'). */
enum class Problem { DENIED, QUIET, OTHER }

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
    Voice.ErrorKind.OTHER -> Problem.OTHER
    Voice.ErrorKind.IGNORE -> null
}

/**
 * One listening turn (src/voice.tsx `listen`): words stream to [onText] while the person speaks (interim results); it
 * stops by itself 2 s after speech, 6 s if nothing is heard at the start and 20 s at most ([Voice.checkStop]).
 * [onEnd] is called exactly once. Must be used on the main thread.
 */
class SpeechSession(
    private val context: Context,
    private val lang: String,
    private val onText: (String) -> Unit,
    private val onEnd: () -> Unit,
    private val onProblem: (Problem) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null
    private var clock = Voice.startClock(now())
    private val parts = mutableListOf<List<String>>()
    private var ended = false
    private var stopping = false

    private val tick = object : Runnable {
        override fun run() {
            if (ended) return
            if (Voice.checkStop(clock, now()) != null) stop() else handler.postDelayed(this, 250)
        }
    }

    fun start() {
        val r = try { SpeechRecognizer.createSpeechRecognizer(context) } catch (_: Exception) { null }
        if (r == null) { onProblem(Problem.OTHER); finish(); return }
        rec = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) { heard(partialResults, final = false) }
            override fun onResults(results: Bundle?) { heard(results, final = true); finish() }
            override fun onError(error: Int) {
                // after a stop on purpose, "no match" just means nothing more was heard
                problemOf(error)?.let { if (!(stopping && it == Problem.QUIET && parts.isNotEmpty())) onProblem(it) }
                finish()
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, Voice.SILENCE_MS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, Voice.SILENCE_MS)
        try { r.startListening(i) } catch (_: Exception) { onProblem(Problem.OTHER); finish(); return }
        clock = Voice.startClock(now())
        handler.postDelayed(tick, 250)
    }

    private fun heard(b: Bundle?, final: Boolean) {
        val list = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        if (list.isEmpty() && !final) return
        val text = Voice.joinTranscript(parts + listOf(list))
        clock = Voice.heard(clock, now(), text)
        if (final && list.isNotEmpty()) parts += listOf(list)
        if (text.isNotEmpty()) onText(text)
    }

    /** Stops listening; what was heard so far still arrives. */
    fun stop() {
        if (ended) return
        stopping = true
        try { rec?.stopListening() } catch (_: Exception) { finish() }
        // a recogniser that never answers must not keep the button stuck
        handler.postDelayed({ finish() }, 1500)
    }

    private fun finish() {
        if (ended) return
        ended = true
        handler.removeCallbacksAndMessages(null)
        try { rec?.destroy() } catch (_: Exception) { /* ignore */ }
        rec = null
        onEnd()
    }
}
