package com.lifora.app.domain

/** Voice entry timing as a small pure state machine, ported from src/lib/voice.ts (text parsing and timing only). */
object Voice {
    const val SILENCE_MS = 2000L
    /** Before the first word the person gets longer to start talking. */
    const val START_MS = 6000L
    const val MAX_MS = 20000L

    data class VoiceClock(val startedAt: Long, val lastHeard: Long, val heard: Boolean)
    enum class StopReason { SILENCE, TIMEOUT }
    enum class ErrorKind { DENIED, QUIET, OTHER, IGNORE }

    fun startClock(now: Long) = VoiceClock(startedAt = now, lastHeard = now, heard = false)

    /** Call whenever the recogniser returns words (interim or final). */
    fun heard(c: VoiceClock, now: Long, text: String): VoiceClock =
        if (text.trim().isNotEmpty()) c.copy(lastHeard = now, heard = true) else c

    /** Why listening should stop now, if it should. */
    fun checkStop(c: VoiceClock, now: Long): StopReason? {
        if (now - c.startedAt >= MAX_MS) return StopReason.TIMEOUT
        if (now - c.lastHeard >= (if (c.heard) SILENCE_MS else START_MS)) return StopReason.SILENCE
        return null
    }

    private val SPACES = Regex("[\\s\\u00A0\\uFEFF\\p{Z}]+")

    /** All the pieces the recogniser has returned so far (each: its best alternative first), as one line of text. */
    fun joinTranscript(parts: List<List<String>>): String =
        parts.joinToString(" ") { it.firstOrNull() ?: "" }.replace(SPACES, " ").trim()

    /** What to tell the person for a recogniser error code. */
    fun errorKind(code: String): ErrorKind = when (code) {
        "not-allowed", "service-not-allowed" -> ErrorKind.DENIED
        "no-speech" -> ErrorKind.QUIET
        "aborted" -> ErrorKind.IGNORE
        else -> ErrorKind.OTHER
    }
}
