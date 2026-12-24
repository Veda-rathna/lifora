package com.lifora.app.platform

import com.lifora.app.ui.shell.UiPrefs
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Lifora's own PIN on a computer, for the lock of the app. Only a salted, slow hash of it is kept. After [FREE] wrong tries each further one has to wait,
 * twice as long every time; the count is kept too, so starting Lifora anew does not help.
 */
object Pin {
    const val MIN = 4
    const val MAX = 12
    private const val KEY = "lock.pin"
    private const val WRONG = "lock.wrong"
    private const val FREE = 5
    private const val ROUNDS = 210_000

    fun isSet(prefs: UiPrefs) = prefs.get(KEY) != null

    fun set(prefs: UiPrefs, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.set(KEY, "$ROUNDS:${b64(salt)}:${b64(hash(pin, salt, ROUNDS))}"); prefs.set(WRONG, null)
    }

    fun clear(prefs: UiPrefs) { prefs.set(KEY, null); prefs.set(WRONG, null) }

    /** Seconds until the next try is allowed; 0 = now. */
    fun wait(prefs: UiPrefs, now: Long = System.currentTimeMillis()): Int {
        val (n, at) = wrong(prefs)
        if (n < FREE) return 0
        val pause = 30_000L shl (n - FREE).coerceAtMost(5)
        // a clock that was set back starts the wait again instead of making it endless
        return ((at + pause - now).coerceIn(0, pause) + 999).toInt() / 1000
    }

    fun check(prefs: UiPrefs, pin: String, now: Long = System.currentTimeMillis()): Boolean {
        if (wait(prefs, now) > 0) return false
        val (rounds, salt, want) = prefs.get(KEY)?.split(':')?.takeIf { it.size == 3 } ?: return false
        val ok = MessageDigest.isEqual(hash(pin, Base64.getDecoder().decode(salt), rounds.toInt()), Base64.getDecoder().decode(want))
        prefs.set(WRONG, if (ok) null else "${wrong(prefs).first + 1}:$now")
        return ok
    }

    private fun wrong(prefs: UiPrefs): Pair<Int, Long> = prefs.get(WRONG)?.split(':')?.let { l -> (l[0].toIntOrNull() ?: 0) to (l.getOrNull(1)?.toLongOrNull() ?: 0L) } ?: (0 to 0L)
    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun hash(pin: String, salt: ByteArray, rounds: Int) = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, rounds, 256)).encoded
}
