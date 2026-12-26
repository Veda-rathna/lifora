package com.lifora.app.notify

import com.lifora.app.core.LiforaJson
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.prefs
import kotlinx.serialization.builtins.ListSerializer

/**
 * What this phone remembers about reminders: which ones were already shown (the server's push_log, kept 45 days),
 * whether the person turned alerts on or off here, and whether the system permission box was already shown.
 */
class ReminderLog(context: PlatformContext) {
    private val fired = context.prefs("lifora.notify.fired")
    private val prefs = context.prefs("lifora.notify")

    /** Keys shown within the last 45 days. */
    fun firedKeys(now: Long = System.currentTimeMillis()): Set<String> =
        fired.all.entries.filter { (it.value as? Long ?: 0L) > now - KEEP_MS }.map { it.key }.toSet()

    fun wasFired(key: String): Boolean = fired.contains(key)

    fun markFired(keys: Collection<String>, now: Long = System.currentTimeMillis()) {
        val e = fired.edit()
        for (k in keys) e.putLong(k, now)
        for ((k, v) in fired.all) if ((v as? Long ?: 0L) < now - KEEP_MS) e.remove(k)
        e.apply()
    }

    /** Claims a key: true only for the first caller (two paths, e.g. an alarm and the open app, must not both notify). */
    @Synchronized
    fun claim(key: String, now: Long = System.currentTimeMillis()): Boolean {
        if (fired.contains(key)) return false
        fired.edit().putLong(key, now).commit()
        return true
    }

    /** The person's switch for this device (web: push subscribed or not). On until they turn it off. */
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(v) { prefs.edit().putBoolean("enabled", v).apply() }

    /** The system permission box was shown at least once (after that a "no" may be final). */
    var asked: Boolean
        get() = prefs.getBoolean("asked", false)
        set(v) { prefs.edit().putBoolean("asked", v).apply() }

    /** Keys of the alarms currently set, so stale ones can be cancelled. */
    var scheduled: Set<String>
        get() = prefs.getStringSet("scheduled", emptySet()) ?: emptySet()
        set(v) { prefs.edit().putStringSet("scheduled", v.toSet()).apply() }

    /** Reminders to show once more on this device ([ReminderActions.snooze]). */
    var snoozed: List<Reminders.Reminder>
        get() = prefs.getString("snoozed", null)?.let { runCatching { LiforaJson.decodeFromString(ListSerializer(Reminders.Reminder.serializer()), it) }.getOrNull() }.orEmpty()
        set(v) { prefs.edit().putString("snoozed", LiforaJson.encodeToString(ListSerializer(Reminders.Reminder.serializer()), v)).apply() }

    companion object {
        const val KEEP_MS = 45L * 24 * 60 * 60 * 1000
    }
}
