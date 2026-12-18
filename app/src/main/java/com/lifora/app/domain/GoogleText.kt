package com.lifora.app.domain

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The sentences of the Google Calendar settings (src/pages/SettingsMore.tsx), kept apart so they can be tested. */
object GoogleText {
    private fun plural(n: Int, one: String, many: String = "${one}s") = "$n ${if (n == 1) one else many}"

    /** "18 Dec, 3:45 PM" in the phone's zone; the input as it came when it is not a date. */
    fun whenText(iso: String, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
        val i = runCatching { Instant.parse(iso) }.getOrNull() ?: runCatching { OffsetDateTime.parse(iso).toInstant() }.getOrNull() ?: return iso
        return DateTimeFormatter.ofPattern("d MMM, h:mm a", locale).withZone(zone).format(i)
    }

    /** Status sentence of the connected row. */
    fun statusLine(mode: String, lastError: String?, lastSync: String?, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String = when {
        !lastError.isNullOrEmpty() -> lastError
        mode == "review" -> "Waiting for you to check what will sync."
        mode == "paused" -> "Paused. Nothing is synced until you start it again."
        !lastSync.isNullOrEmpty() -> "Last synced ${whenText(lastSync, zone, locale)}."
        else -> "Not synced yet."
    }

    fun calendarLine(calendar: String?) = "Timed tasks go to a \u201C${calendar ?: "Lifora"}\u201D calendar in Google."

    fun lastLine(at: String, pushed: Int, removed: Int, pulled: Int, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()) =
        "Last sync with changes, ${whenText(at, zone, locale)}: $pushed sent, $removed removed in Google, $pulled changed in Lifora."

    fun syncToast(paused: String?, pulled: Int, pushed: Int, removed: Int) = paused ?: "Synced: $pulled from Google, $pushed sent, $removed removed"
    fun startToast(paused: String?, pushed: Int, pulled: Int) = paused ?: "Sync started: $pushed sent to Google, $pulled copied into Lifora"
    fun undoToast(google: Int, local: Int) = "Undone: ${plural(google, "change")} in Google, ${plural(local, "task")} in Lifora. Sync is paused."
    fun removeToast(removed: Int, tasks: Int) = "Removed ${plural(removed, "event")} from Google${if (tasks > 0) " and ${plural(tasks, "copied task")} from Lifora" else ""}. Sync is stopped."

    /** "3 new events, 2 changes, 1 removal, 1 event moved out of your main calendar" (the bold part is [first]). */
    fun toGoogleFirst(create: Int) = plural(create, "new event")
    fun toGoogleRest(update: Int, remove: Int, move: Int) =
        (if (update > 0) ", ${plural(update, "change")}" else "") + (if (remove > 0) ", ${plural(remove, "removal")}" else "") +
            (if (move > 0) ", ${plural(move, "event")} moved out of your main calendar" else "")
    fun fromGoogleFirst(add: Int) = plural(add, "event")
    fun fromGoogleRest(update: Int) = if (update > 0) ", ${plural(update, "update")}" else ""

    fun more(titles: List<String>, shown: Int = 8): String? = if (titles.size > shown) "and ${titles.size - shown} more" else null
    fun removeCopied(n: Int) = "Also remove the ${plural(n, "event")} copied from Google into Lifora"

    const val CONNECT_TITLE = "Connect Google Calendar"
    const val CONNECT_BODY = "You are taken to Google's own sign-in page. Pick your account and allow Lifora to use its own calendar. Then Google sends you back here.\n\nNothing is synced until you check the list and start it yourself."
}
