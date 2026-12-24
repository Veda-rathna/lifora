package com.lifora.app.notify

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.data.Session
import com.lifora.app.domain.Focus
import com.lifora.app.model.Settings
import com.lifora.app.model.Task
import com.lifora.app.session
import com.lifora.app.ui.shell.FocusNotice
import com.lifora.app.ui.shell.FocusStore
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.widget.FocusRemote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The running focus timer as a notification: what it says, and its buttons while the app is closed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FocusLiveTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val nm get() = ctx.getSystemService(NotificationManager::class.java)
    private val shown: Notification? get() = nm.activeNotifications.find { it.tag == FocusLive.TAG }?.notification
    private val settings = Settings()
    private val min = 60_000L
    private val fresh = Focus.newTimer(settings)

    @Before fun allow() { shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS); FocusRemote.live = null }

    @Test fun whatItSays() {
        val t = Focus.start(fresh, 0)
        assertEquals(FocusNotice("Focus", "Slab check", 0, 25 * min, false, null), FocusNotice.of(t, settings, "Slab check", 5 * min))
        val p = Focus.pause(t, 5 * min)
        assertEquals(FocusNotice("Focus paused", null, 2 * min, 27 * min, false, "20:00", .2f), FocusNotice.of(p, settings, null, 7 * min))
        // going on after a break of two minutes: the ring stays where it was
        assertEquals(2 * min, FocusNotice.of(Focus.start(p, 7 * min), settings, null, 7 * min)!!.start)
        val flow = Focus.start(Focus.withKind(fresh, Focus.FLOW, settings), 0)
        assertEquals(FocusNotice("Focus", null, 0, Focus.FLOW_MAX_MS, true, null), FocusNotice.of(flow, settings, null, 9 * min))
        assertEquals("09:00", FocusNotice.of(Focus.pause(flow, 9 * min), settings, null, 9 * min)!!.paused)
        assertNull("not in use", FocusNotice.of(fresh, settings, null)); assertNull("over", FocusNotice.of(t, settings, null, 25 * min))
    }

    @Test fun aLiveUpdateThatCountsByItself() {
        val now = System.currentTimeMillis()
        val t = Focus.start(fresh, now)
        FocusLive.sync(ctx, t, settings, Task(id = "a", title = "Slab check", createdAt = "2026-12-01"), now)
        val n = shown!!
        // what Android asks of a Live Update: ongoing, a title, no colour, no layout of its own, a channel that is not hidden
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0); assertEquals("Focus", n.extras.getString(Notification.EXTRA_TITLE)); assertEquals("Slab check", n.extras.getString(Notification.EXTRA_TEXT))
        assertFalse(n.extras.getBoolean(Notification.EXTRA_COLORIZED)); assertNull(n.contentView); assertTrue(nm.getNotificationChannel(n.channelId).importance > NotificationManager.IMPORTANCE_MIN)
        assertTrue(NotificationCompat.isRequestPromotedOngoing(n))
        assertEquals(now + 25 * min, n.`when`); assertTrue(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)); assertEquals(25 * min, n.timeoutAfter)
        assertEquals(listOf("Pause", "Stop and save"), n.actions.map { it.title.toString() })
        assertEquals(FocusAlarm.URL, shadowOf(n.contentIntent).savedIntent.getStringExtra(Notifier.EXTRA_OPEN))
        FocusLive.sync(ctx, Focus.pause(t, now + min), settings, null, now + min)
        assertEquals("24:00 left", shown!!.extras.getString(Notification.EXTRA_TEXT)); assertEquals("24:00", shown!!.shortCriticalText)
        assertFalse(shown!!.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        FocusLive.sync(ctx, fresh, settings, null)
        assertNull(shown)
    }

    @Test fun nothingWithoutThePermission() {
        shadowOf(ctx).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        FocusLive.sync(ctx, Focus.start(fresh), settings, null)
        assertNull(shown)
    }

    @Test fun itsButtonsWorkWhileTheAppIsClosed() {
        ctx.session.startOnPhone()
        val a = ctx.session.auth.value as Session.Auth.SignedIn
        val prefs = UiPrefs(ctx)
        fun timer() = FocusStore.load(prefs, a.user.id, a.store.state.value.settings)
        fun press(action: String) = FocusReceiver().onReceive(ctx, Intent(ctx, FocusReceiver::class.java).setAction(action))
        FocusStore.save(prefs, a.user.id, Focus.start(fresh, System.currentTimeMillis() - 10 * min))
        press(FocusLive.TOGGLE)
        assertFalse(timer().running); assertEquals("Resume", shown!!.actions[0].title); assertNull(FocusAlarm.armedKey)
        press(FocusLive.TOGGLE)
        assertTrue(timer().running); assertEquals("Pause", shown!!.actions[0].title); assertEquals(FocusAlarm.keyOf(timer().endsAt!!), FocusAlarm.armedKey)
        press(FocusLive.END)
        assertFalse(timer().active); assertNull(shown); assertNull(FocusAlarm.armedKey)
        assertEquals(10, a.store.state.value.focusSessions.first().minutes)
    }
}
