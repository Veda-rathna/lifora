package com.lifora.app.domain

import com.lifora.app.domain.Voice.ErrorKind
import com.lifora.app.domain.Voice.MAX_MS
import com.lifora.app.domain.Voice.SILENCE_MS
import com.lifora.app.domain.Voice.START_MS
import com.lifora.app.domain.Voice.StopReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceTest {
    @Test fun keepsListeningWhileWordsKeepComing() {
        var c = Voice.startClock(0)
        c = Voice.heard(c, 1000, "pay")
        assertNull(Voice.checkStop(c, 2900))
        c = Voice.heard(c, 2900, "pay rent")
        assertNull(Voice.checkStop(c, 4800))
    }

    @Test fun stopsAfterAPauseOnceWordsWereHeard() {
        val c = Voice.heard(Voice.startClock(0), 1000, "pay rent")
        assertNull(Voice.checkStop(c, 1000 + SILENCE_MS - 1))
        assertEquals(StopReason.SILENCE, Voice.checkStop(c, 1000 + SILENCE_MS))
    }

    @Test fun waitsWhileSomeoneIsStillSpeaking() {
        val c = Voice.speaking(Voice.heard(Voice.startClock(0), 1000, "pay"), 1000, true)
        assertNull(Voice.checkStop(c, 1000 + SILENCE_MS + 500))
        assertEquals(StopReason.SILENCE, Voice.checkStop(c, 1000 + Voice.SPEAKING_MS))
        assertEquals(StopReason.SILENCE, Voice.checkStop(Voice.speaking(c, 3000, false), 3000 + SILENCE_MS))
    }

    @Test fun givesLongerToStartSpeaking() {
        val c = Voice.startClock(0)
        assertNull(Voice.checkStop(c, SILENCE_MS + 500))
        assertEquals(StopReason.SILENCE, Voice.checkStop(c, START_MS))
    }

    @Test fun stopsAtTheLimitEvenWhenStillTalking() {
        var c = Voice.startClock(0)
        var t = 1000L
        while (t < MAX_MS) { c = Voice.heard(c, t, "words"); t += 1000 }
        assertNull(Voice.checkStop(c, MAX_MS - 1))
        assertEquals(StopReason.TIMEOUT, Voice.checkStop(Voice.heard(c, MAX_MS, "more"), MAX_MS))
    }

    @Test fun blankResultsDoNotCountAsSpeech() {
        val c = Voice.heard(Voice.startClock(0), 1500, "   ")
        assertFalse(c.heard)
        assertEquals(0L, c.lastHeard)
    }

    @Test fun joinsResultsIntoOneLine() {
        assertEquals("pay rent 15k", Voice.joinTranscript(listOf(listOf("pay rent"), listOf(" 15k  "))))
        assertEquals("", Voice.joinTranscript(emptyList()))
        assertEquals("a b", Voice.joinTranscript(listOf(listOf("a"), emptyList(), listOf("b"))))
    }

    @Test fun sortsErrorCodes() {
        assertEquals(ErrorKind.DENIED, Voice.errorKind("not-allowed"))
        assertEquals(ErrorKind.DENIED, Voice.errorKind("service-not-allowed"))
        assertEquals(ErrorKind.QUIET, Voice.errorKind("no-speech"))
        assertEquals(ErrorKind.IGNORE, Voice.errorKind("aborted"))
        assertEquals(ErrorKind.OTHER, Voice.errorKind("network"))
    }
}
