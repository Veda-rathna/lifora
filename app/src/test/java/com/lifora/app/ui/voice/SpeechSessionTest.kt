package com.lifora.app.ui.voice

import android.app.Application
import android.content.ComponentName
import android.content.IntentFilter
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.time.Duration

/** What the app does with a recogniser that stops at every pause, sends empty results, or does not work at all. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpeechSessionTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private var text = ""
    private var ends = 0
    private val problems = mutableListOf<Problem>()
    private val help = SpeechHelp(hints = { listOf("petrol") }, enough = { it.any(Char::isDigit) }, best = { l, _ -> l.firstOrNull { it.any(Char::isDigit) } ?: l.first() })

    private fun session() = SpeechSession(app, "en-IN", { text = it }, { ends++ }, { problems += it }, { android.os.SystemClock.uptimeMillis() }, help).also { it.start(); idle() }
    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private val rec get() = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
    private fun words(vararg w: String) = Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(*w)) }
    private fun partial(vararg w: String) { shadowOf(rec).triggerOnPartialResults(words(*w)); idle() }
    private fun result(vararg w: String) { shadowOf(rec).triggerOnResults(words(*w)); idle() }
    private fun error(e: Int) { shadowOf(rec).triggerOnError(e); idle() }

    @Test fun aPauseBeforeTheAmountDoesNotEndIt() {
        session()
        val first = rec
        partial("petrol"); result("petrol")
        assertEquals(0, ends)
        assertTrue("listens again", rec !== first)
        partial("500"); assertEquals("petrol 500", text)
        result("500 rupees")
        assertEquals("petrol 500 rupees", text)
        assertEquals(1, ends)
        assertTrue(problems.isEmpty())
    }

    @Test fun silenceAfterThePauseKeepsTheWords() {
        session()
        result("petrol")
        error(SpeechRecognizer.ERROR_NO_MATCH)
        assertEquals("petrol", text); assertEquals(1, ends); assertTrue(problems.isEmpty())
    }

    @Test fun wordsShownAreNotLostWhenTheResultIsEmptyOrFails() {
        session(); partial("milk 60"); result("")
        assertEquals("milk 60", text); assertEquals(1, ends)
        session(); partial("tea 20"); partial(""); error(SpeechRecognizer.ERROR_NETWORK)
        assertEquals("tea 20", text); assertEquals(2, ends); assertTrue(problems.isEmpty())
    }

    @Test fun takesTheGuessThatFits() {
        session()
        result("petal pipe", "petrol 500")
        assertEquals("petrol 500", text)
        val i = shadowOf(rec).lastRecognizerIntent
        assertEquals(5, i.getIntExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 0))
        assertEquals(listOf("petrol"), i.getStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS))
    }

    @Test fun doesNotCutOffSomeoneStillSpeaking() {
        val s = session()
        partial("petrol 500")
        s.listener!!.onBeginningOfSpeech()
        idle(4000)
        assertEquals("the words are late, the person is not done", 0, ends)
        partial("petrol 500 and milk"); s.listener!!.onEndOfSpeech()
        idle(6000) // the pause, then the wait for the last words
        assertEquals(1, ends); assertEquals("petrol 500 and milk", text)
    }

    @Test fun quietEndsWithAHint() {
        session(); error(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        assertEquals(listOf(Problem.QUIET), problems); assertEquals(1, ends)
    }

    @Test fun usesGooglesServiceAndFallsBackToThePhones() {
        val google = ComponentName("com.google.android.googlequicksearchbox", "com.google.android.voicesearch.serviceapi.GoogleRecognitionService")
        val pm = shadowOf(app.packageManager)
        pm.addServiceIfNotPresent(google); pm.addIntentFilterForService(google, IntentFilter(RecognitionService.SERVICE_INTERFACE))
        assertEquals(google, SpeechSession.google(app))
        session()
        val first = rec
        error(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        assertTrue(rec !== first); assertEquals(0, ends); assertTrue(problems.isEmpty())
        result("tea 20"); assertEquals("tea 20", text)
        assertEquals(1, ends)
    }

    @Test fun saysWhenTheLanguageIsMissing() {
        session(); error(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
        assertEquals(listOf(Problem.LANGUAGE), problems)
    }

    @Test fun nothingArrivesAfterCancel() {
        val s = session(); val r = rec
        s.cancel()
        shadowOf(r).triggerOnResults(words("petrol 500")); idle(5000)
        assertEquals("", text); assertEquals(1, ends); assertFalse(problems.isNotEmpty())
    }
}
