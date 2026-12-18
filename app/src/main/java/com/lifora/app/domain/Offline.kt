package com.lifora.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * Small pure helpers for working offline, ported from src/lib/offline.ts: counting unsaved edits,
 * saying when we last synced, and the offline / sign-out wording. (The service worker part,
 * shouldAdoptSw, is kept for parity.)
 */
object Offline {
    /** Edits made since the last successful save: one more per edit, back to 0 once everything is saved. */
    fun bumpPending(n: Int): Int = n + 1
    fun pendingAfterPush(n: Int, stillDirty: Boolean): Int = if (stillDirty) n else 0

    fun plural(n: Int, one: String, many: String = "${one}s"): String = "$n ${if (n == 1) one else many}"

    /** Text of the bar under the header while offline. */
    fun offlineText(pending: Int): String =
        if (pending > 0) "Offline. ${plural(pending, "change")} saved on this phone, they will sync when you're back online."
        else "Offline. You can keep working; changes sync when you're back online."

    /** Shorter wording for narrow phone screens. */
    fun offlineShort(pending: Int): String =
        if (pending > 0) "Offline. ${plural(pending, "change")} saved, will sync later." else "Offline. Changes sync when you are back."

    /** What the bar under the header shows (App.tsx `bar`): nothing, the offline text, or "All changes saved" for 3 seconds after coming back. */
    enum class Bar { NONE, OFFLINE, SAVED }

    /** Next bar state: offline wins; after being offline it turns to SAVED once everything is saved again. */
    fun nextBar(bar: Bar, offline: Boolean, saved: Boolean): Bar = when {
        offline -> Bar.OFFLINE
        bar != Bar.OFFLINE -> bar
        saved -> Bar.SAVED
        else -> bar
    }

    const val SAVED_TEXT = "All changes saved"

    /** Date.parse for the ISO shapes the app stores; null when it does not parse (NaN). */
    private fun parseMillis(s: String): Long? {
        val str = s.trim()
        try { return Instant.parse(str).toEpochMilli() } catch (_: Exception) {}
        try { return OffsetDateTime.parse(str).toInstant().toEpochMilli() } catch (_: Exception) {}
        try { return LocalDateTime.parse(str).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() } catch (_: Exception) {}
        try { return LocalDate.parse(str).atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli() } catch (_: Exception) {}
        return null
    }

    /** "just now", "2 minutes ago", "3 hours ago", "5 days ago". */
    fun agoText(iso: String?, now: Long = System.currentTimeMillis()): String {
        if (iso.isNullOrEmpty()) return "not yet"
        val t = parseMillis(iso) ?: return "not yet"
        val m = Math.floorDiv(now - t, 60_000L).toInt()
        if (m < 1) return "just now"
        if (m < 60) return "${plural(m, "minute")} ago"
        val h = m / 60
        if (h < 24) return "${plural(h, "hour")} ago"
        return "${plural(h / 24, "day")} ago"
    }

    /** Warning shown before signing out when some edits have not reached the server. */
    fun lostChangesBody(pending: Int): String =
        if (pending > 0) "${plural(pending, "change")} ${if (pending == 1) "has" else "have"} not reached the server yet. Maybe there is no internet. If you sign out now, ${if (pending == 1) "it is" else "they are"} lost."
        else "Some changes have not reached the server yet. Maybe there is no internet. If you sign out now, they are lost."

    /** A copy of the data the service worker pushed while the app was closed. */
    data class SwEntry<T>(val data: T, val rev: Int, val dirty: Boolean, val syncedBySw: Boolean? = null)
    data class LocalRev(val rev: Int, val dirty: Boolean)

    /**
     * Adopt the service worker's push only when this device still has unsaved edits at an older
     * revision, the worker saved them all, and the stored copy is the very same data.
     */
    fun <T> shouldAdoptSw(local: LocalRev, entry: SwEntry<T>?, sameData: Boolean): Boolean =
        entry != null && entry.syncedBySw == true && !entry.dirty && local.dirty && entry.rev > local.rev && sameData
}
