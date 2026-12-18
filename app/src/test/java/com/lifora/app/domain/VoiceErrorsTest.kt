package com.lifora.app.domain

import android.speech.SpeechRecognizer
import com.lifora.app.ui.voice.Problem
import com.lifora.app.ui.voice.problemOf
import com.lifora.app.ui.voice.recognizerErrorName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Android recogniser error codes end up in the same three messages as the web's (Voice.errorKind). */
class VoiceErrorsTest {
    @Test fun permissionIsDenied() = assertEquals(Problem.DENIED, problemOf(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
    @Test fun silenceIsQuiet() {
        assertEquals(Problem.QUIET, problemOf(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals(Problem.QUIET, problemOf(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
    }
    @Test fun ourOwnStopIsIgnored() = assertNull(problemOf(SpeechRecognizer.ERROR_CLIENT))
    @Test fun everythingElseIsOther() {
        for (c in listOf(SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
            assertEquals(Problem.OTHER, problemOf(c))
        assertEquals("not-allowed", recognizerErrorName(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
    }
}
