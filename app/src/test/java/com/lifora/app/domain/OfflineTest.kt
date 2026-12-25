package com.lifora.app.domain

import com.lifora.app.platform.DEVICE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class OfflineTest {
    @Test fun countsEditsAndResetsAfterAPush() {
        assertEquals(2, Offline.bumpPending(Offline.bumpPending(0)))
        assertEquals(0, Offline.pendingAfterPush(5, false))
        assertEquals(5, Offline.pendingAfterPush(5, true))
    }

    @Test fun offlineTextsMentionTheCountOnlyWhenThereIsOne() {
        assertEquals("Offline. You can keep working; changes sync when you're back online.", Offline.offlineText(0))
        assertEquals("Offline. 1 change saved on this $DEVICE, they will sync when you're back online.", Offline.offlineText(1))
        assertTrue(Offline.offlineText(3).contains("3 changes"))
        assertTrue(Offline.offlineShort(2).contains("2 changes"))
        assertEquals("Offline. Changes will sync later.", Offline.offlineShort(0))
        assertTrue(Offline.lostChangesBody(3).startsWith("3 changes have not reached Google Drive yet"))
        assertTrue(Offline.lostChangesBody(1).startsWith("1 change has not"))
        assertTrue(Offline.lostChangesBody(0).startsWith("Some changes"))
        assertTrue(Offline.lostChangesBody(1).endsWith("If you sign out now, it is lost."))
        assertTrue(Offline.lostChangesBody(2).endsWith("If you sign out now, they are lost."))
    }

    @Test fun saysHowLongAgo() {
        val now = Instant.parse("2026-01-01T12:00:00Z").toEpochMilli()
        assertEquals("not yet", Offline.agoText(null, now))
        assertEquals("not yet", Offline.agoText("garbage", now))
        assertEquals("just now", Offline.agoText("2026-01-01T11:59:40Z", now))
        assertEquals("2 minutes ago", Offline.agoText("2026-01-01T11:58:00Z", now))
        assertEquals("1 minute ago", Offline.agoText("2026-01-01T11:59:00Z", now))
        assertEquals("3 hours ago", Offline.agoText("2026-01-01T09:00:00Z", now))
        assertEquals("3 days ago", Offline.agoText("2025-12-29T12:00:00Z", now))
        assertEquals("2 minutes ago", Offline.agoText("2026-01-01T11:58:00.000Z", now))
    }
}
