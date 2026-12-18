package com.lifora.app.notify

import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenLinksTest {
    @Test fun readsTabAndFocus() {
        val t = OpenLinks.parse("/?tab=tasks&focus=abc123")
        assertEquals("tasks", t.tab); assertEquals("abc123", t.focus); assertNull(t.action)
        assertEquals(Tab.TASKS, OpenLinks.tabOf(t.tab, t.focus))
    }

    @Test fun decodesFocusIds() = assertEquals("a b/c", OpenLinks.parse("/?tab=tasks&focus=a%20b%2Fc").focus)

    @Test fun timerLinkOfTheFocusNotification() {
        val t = OpenLinks.parse(FocusAlarm.URL)
        assertEquals(Tab.TRACK, OpenLinks.tabOf(t.tab, t.focus)); assertEquals("timer", t.focus)
    }

    @Test fun oldMoreTabBecomesNotificationsOrSettings() {
        assertEquals(Tab.NOTIFICATIONS, OpenLinks.tabOf("more", null))
        assertEquals(Tab.SETTINGS, OpenLinks.tabOf("more", "settings"))
        assertNull(OpenLinks.tabOf("nonsense", null)); assertNull(OpenLinks.tabOf(null, null))
    }

    @Test fun actionsAndVoice() {
        val t = OpenLinks.parse("/?action=quick&voice=1")
        assertEquals(AddKind.MENU, OpenLinks.addKind(t.action)); assertTrue(t.voice)
        assertFalse(OpenLinks.parse("/?action=quick").voice)
        assertEquals(AddKind.EXPENSE, OpenLinks.addKind("expense")); assertEquals(AddKind.SUB, OpenLinks.addKind("sub"))
        assertNull(OpenLinks.addKind("bogus"))
    }

    @Test fun viewToday() = assertEquals("today", OpenLinks.parse("/?view=today").view)

    @Test fun everyLinkTheRemindersMakeIsUnderstood() {
        for (u in listOf("/?tab=calendar", "/?tab=track&focus=h1", "/?view=today", "/?tab=home", "/?tab=notifications", "/?tab=track&focus=insights", "/?tab=money&focus=s1", "/?tab=assets&focus=a1", "/?tab=settings")) {
            val t = OpenLinks.parse(u)
            assertTrue(u, OpenLinks.tabOf(t.tab, t.focus) != null || t.view == "today")
        }
    }
}
