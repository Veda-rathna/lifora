package com.lifora.app.notify

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.data.Session
import com.lifora.app.data.StateStore
import com.lifora.app.domain.Dates
import com.lifora.app.model.ItemRef
import com.lifora.app.model.Settings
import com.lifora.app.model.Task
import com.lifora.app.session
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

/** The buttons as Android presses them, on the data of the signed-in person, with no page of Lifora open. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class ReminderButtonsTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val saved = Dates.clock
    private val today = LocalDate.now().toString()
    private lateinit var store: StateStore
    private val shown: List<Notification> get() = shadowOf(ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).allNotifications
    private val title get() = shown.single().extras.getString(Notification.EXTRA_TITLE)
    private val task get() = store.state.value.tasks.single()

    private fun press(word: String) {
        shown.single().actions.single { it.title == word }.actionIntent.send()
        // Robolectric only writes down what is sent to a receiver without a filter, so it is handed over here; that Android knows it is looked up
        val sent = shadowOf(ctx).broadcastIntents.last()
        ctx.packageManager.getReceiverInfo(sent.component!!, 0)
        ReminderActionReceiver().onReceive(ctx, sent)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** A due task whose reminder is on the screen, and no other: on the 1st of a month the month review would come too. */
    @Before fun remind() {
        Dates.clock = { LocalDate.now() }
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ctx.session.startOnPhone()
        store = (ctx.session.auth.value as Session.Auth.SignedIn).store
        store.update { it.copy(tasks = listOf(Task(id = "t", title = "Pay rent", dueDate = today, reminders = listOf(0), createdAt = today)), settings = Settings(briefMorning = "", briefEvening = "", quietFrom = "", monthReport = false)) }
        val midnight = Reminders.momentOf(LocalDate.now(), 0, Reminders.zoneOf(store.state.value))
        val r = Reminders.compute(store.seen.value, midnight, emptySet(), days = 1).single()
        ReminderReceiver().onReceive(ctx, ReminderReceiver.intent(ctx, r))
        assertEquals("Pay rent", title)
    }
    @After fun restore() { Dates.clock = saved }

    @Test fun eraseTakesItAway() {
        store.update { it.copy(notifications = com.lifora.app.domain.Engine.generateNotifications(it, today)) }
        assertEquals(1, store.state.value.notifications.size)
        ctx.session.erase()
        assertTrue(shown.isEmpty()); assertTrue(store.state.value.notifications.isEmpty())
    }

    @Test fun eraseOnAnotherDeviceTakesItAwayToo() {
        NotifyRuntime.stop(); NotifyRuntime.start(ctx, ctx.session)
        try {
            Notifier.show(ctx, Notifier.CH_UPDATE, Notifier.UPDATED, "Lifora was updated", "", "/")
            Thread.sleep(300)
            assertEquals(2, shown.size)
            // what arrives from Google Drive reaches the phone as new data, not through "Erase all data"
            store.replace(com.lifora.app.domain.StateRules.emptyState())
            val end = System.currentTimeMillis() + 5_000
            while (shown.size > 1 && System.currentTimeMillis() < end) Thread.sleep(20)
            assertEquals("Lifora was updated", title)
        } finally { NotifyRuntime.stop() }
    }

    /** As it happens in the app: the data changes, and a moment later what is on the screen follows. */
    @Test fun aDeletedTaskTakesItsReminderAlongAndNothingElse() {
        NotifyRuntime.stop(); NotifyRuntime.start(ctx, ctx.session, debounceMs = 50)
        try {
            val other = Task(id = "u", title = "Call home", dueDate = today, createdAt = today)
            store.update { it.copy(tasks = it.tasks + other) }
            Notifier.showTest(ctx)
            Notifier.show(ctx, Notifier.CH_REMINDERS, "start:u", "Call home", "", "/", item = ItemRef("task", "u"))
            Thread.sleep(500)
            assertEquals(3, shown.size)
            store.update { s -> s.copy(tasks = s.tasks.filter { it.id != "t" }) }
            val end = System.currentTimeMillis() + 5_000
            while (shown.size > 2 && System.currentTimeMillis() < end) Thread.sleep(20)
            assertEquals(setOf("Lifora", "Call home"), shown.map { it.extras.getString(Notification.EXTRA_TITLE) }.toSet())
        } finally { NotifyRuntime.stop() }
    }

    @Test fun aDoneTaskKeepsItsMessageWithUndo() {
        press("Done")
        NotifyRuntime.rescheduleNow(ctx)
        assertEquals("Pay rent done", title)
    }

    @Test fun doneTicksTheTaskAndUndoBringsItBack() {
        press("Done")
        assertEquals("done", task.status)
        assertEquals("Pay rent done", title)
        press("Undo")
        assertEquals("active", task.status)
        assertTrue(shown.isEmpty())
    }

    @Test fun doneOnSomethingAlreadyDoneSaysSoAndChangesNothing() {
        store.update { s -> s.copy(tasks = s.tasks.map { it.copy(status = "done") }) }
        val before = store.state.value
        press("Done")
        assertEquals(before, store.state.value)
        assertTrue(shown.single().extras.getString(Notification.EXTRA_TEXT)!!.startsWith("This has changed or is already done"))
    }

    @Test fun snoozeTakesItAwayAndSetsAnAlarmInAnHour() {
        val now = System.currentTimeMillis()
        press("Snooze 1 hour")
        assertTrue(shown.isEmpty())
        assertEquals("active", task.status)
        val at = ReminderLog(ctx).snoozed.single().atMs
        assertTrue(at - now in 3_590_000L..3_660_000L)
        assertTrue(shadowOf(ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms.any { it.triggerAtMs == at })
    }
}
