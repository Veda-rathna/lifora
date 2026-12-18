package com.lifora.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.util.Locale

class GoogleTextTest {
    private val utc = ZoneId.of("UTC")
    private val en = Locale.US

    @Test fun `status sentences`() {
        assertEquals("Token expired", GoogleText.statusLine("on", "Token expired", "2026-12-18T10:00:00Z", utc, en))
        assertEquals("Waiting for you to check what will sync.", GoogleText.statusLine("review", null, null, utc, en))
        assertEquals("Paused. Nothing is synced until you start it again.", GoogleText.statusLine("paused", null, "2026-12-18T10:00:00Z", utc, en))
        assertEquals("Last synced 18 Dec, 3:45 PM.", GoogleText.statusLine("on", null, "2026-12-18T15:45:00.000Z", utc, en))
        assertEquals("Not synced yet.", GoogleText.statusLine("on", null, null, utc, en))
        assertEquals("Timed tasks go to a \u201CLifora\u201D calendar in Google.", GoogleText.calendarLine(null))
    }

    @Test fun `toasts`() {
        assertEquals("Synced: 1 from Google, 2 sent, 0 removed", GoogleText.syncToast(null, 1, 2, 0))
        assertEquals("Paused.", GoogleText.syncToast("Paused.", 1, 2, 0))
        assertEquals("Sync started: 3 sent to Google, 4 copied into Lifora", GoogleText.startToast(null, 3, 4))
        assertEquals("Undone: 1 change in Google, 2 tasks in Lifora. Sync is paused.", GoogleText.undoToast(1, 2))
        assertEquals("Removed 1 event from Google. Sync is stopped.", GoogleText.removeToast(1, 0))
        assertEquals("Removed 5 events from Google and 2 copied tasks from Lifora. Sync is stopped.", GoogleText.removeToast(5, 2))
        assertEquals("Last sync with changes, 18 Dec, 3:45 PM: 2 sent, 3 removed in Google, 1 changed in Lifora.", GoogleText.lastLine("2026-12-18T15:45:00Z", 2, 3, 1, utc, en))
    }

    @Test fun `preview lines`() {
        assertEquals("1 new event", GoogleText.toGoogleFirst(1))
        assertEquals(", 2 changes, 1 removal, 3 events moved out of your main calendar", GoogleText.toGoogleRest(2, 1, 3))
        assertEquals("", GoogleText.toGoogleRest(0, 0, 0))
        assertEquals(", 1 update", GoogleText.fromGoogleRest(1))
        assertEquals("and 2 more", GoogleText.more((1..10).map { "t$it" }))
        assertEquals(null, GoogleText.more(listOf("a")))
        assertEquals("Also remove the 1 event copied from Google into Lifora", GoogleText.removeCopied(1))
    }
}
