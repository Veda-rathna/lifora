package com.lifora.app.notify

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Focus
import com.lifora.app.domain.StateRules
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SchedulerTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val saved = Dates.clock
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun ms(date: String, h: Int, m: Int) = LocalDateTime.of(LocalDate.parse(date), java.time.LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()
    private val now = ms("2026-12-18", 6, 0)
    private val alarms get() = shadowOf(ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
    /** Alarms for today only (tomorrow also has overdue notices for what is still open). */
    private val todays get() = alarms.scheduledAlarms.filter { it.triggerAtMs < ms("2026-12-19", 0, 0) }
    private fun List<Reminders.Reminder>.today() = filter { it.atMs < ms("2026-12-19", 0, 0) }
    private val shownNotifications get() = shadowOf(ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).allNotifications

    private val quiet = Settings(timezone = "Asia/Kolkata", briefMorning = "", briefEvening = "")
    private fun state(vararg t: Task, settings: Settings = quiet): State = StateRules.emptyState().copy(tasks = t.toList(), settings = settings)
    private fun task(id: String, time: String) = Task(id = id, title = "Task $id", dueDate = "2026-12-18", dueTime = time, reminders = emptyList(), createdAt = "2026-12-01")
    private fun scheduler() = ReminderScheduler(ctx) { now }

    @Before fun setUp() {
        Dates.clock = { LocalDate.of(2026, 12, 18) }
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        ctx.getSharedPreferences("lifora.notify", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("lifora.notify.fired", Context.MODE_PRIVATE).edit().clear().commit()
        alarms.scheduledAlarms.forEach { }
    }
    @After fun tearDown() { Dates.clock = saved }

    @Test fun setsOneAlarmPerReminderAtItsTime() {
        scheduler().reschedule(state(task("a", "10:00"), task("b", "15:30")))
        val times = todays.map { it.triggerAtMs }.sorted()
        assertEquals(listOf(ms("2026-12-18", 9, 45), ms("2026-12-18", 15, 15)), times)
        assertTrue(alarms.scheduledAlarms.all { it.isAllowWhileIdle })
        assertEquals(4, alarms.scheduledAlarms.size) // two start alerts today, two overdue notices tomorrow
    }

    @Test fun changedDataReplacesAlarms() {
        val s = scheduler()
        s.reschedule(state(task("a", "10:00"), task("b", "15:30")))
        s.reschedule(state(task("b", "16:30")))
        assertEquals(listOf(ms("2026-12-18", 16, 15)), todays.map { it.triggerAtMs })
        assertEquals(2, alarms.scheduledAlarms.size)
    }

    @Test fun sameDataDoesNotDuplicate() {
        val s = scheduler()
        repeat(3) { s.reschedule(state(task("a", "10:00"))) }
        assertEquals(2, alarms.scheduledAlarms.size)
    }

    @Test fun signedOutOrTurnedOffRemovesEverything() {
        val s = scheduler()
        s.reschedule(state(task("a", "10:00")))
        s.reschedule(null)
        assertEquals(0, alarms.scheduledAlarms.size)
        s.reschedule(state(task("a", "10:00")))
        assertEquals(2, alarms.scheduledAlarms.size)
        ReminderLog(ctx).enabled = false
        s.reschedule(state(task("a", "10:00")))
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test fun nothingIsScheduledWithoutThePermission() {
        shadowOf(ctx).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        scheduler().reschedule(state(task("a", "10:00")))
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test fun inexactWhenExactAlarmsAreNotAllowed() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        scheduler().reschedule(state(task("a", "10:00")))
        assertEquals(2, alarms.scheduledAlarms.size)
    }

    @Test fun firedReminderIsNotScheduledAgain() {
        val s = scheduler()
        val r = s.reschedule(state(task("a", "10:00"))).today().single()
        ReminderLog(ctx).markFired(listOf(r.key))
        s.reschedule(state(task("a", "10:00")))
        assertEquals(0, todays.size)
    }

    @Test fun receiverShowsTheNotificationOnceAndOpensTheLink() {
        val r = scheduler().reschedule(state(task("a", "10:00"))).today().single()
        val intent = ReminderReceiver.intent(ctx, r)
        ReminderReceiver().onReceive(ctx, intent)
        ReminderReceiver().onReceive(ctx, intent) // a second delivery must not notify again
        val n = shownNotifications.single()
        assertEquals("Task a", n.extras.getString(android.app.Notification.EXTRA_TITLE))
        assertEquals("Starts at 10 AM", n.extras.getString(android.app.Notification.EXTRA_TEXT))
        assertEquals(Notifier.CH_REMINDERS, n.channelId)
        val open = shadowOf(n.contentIntent).savedIntent
        assertEquals("/?tab=calendar", open.getStringExtra(Notifier.EXTRA_OPEN))
        assertEquals("com.lifora.app.MainActivity", open.component?.className)
        assertTrue(ReminderLog(ctx).wasFired(r.key))
    }

    @Test fun briefUsesTheBriefChannelAndMarksCoveredReminders() {
        val st = state(task("a", "10:00").copy(dueTime = null, reminders = listOf(0)), settings = Settings(timezone = "Asia/Kolkata", briefMorning = "07:30", briefEvening = ""))
        val brief = scheduler().reschedule(st).today().single { it.kind == Reminders.Kind.BRIEF }
        ReminderReceiver().onReceive(ctx, ReminderReceiver.intent(ctx, brief))
        assertEquals(Notifier.CH_BRIEF, shownNotifications.single().channelId)
        assertTrue(brief.alsoMark.all { ReminderLog(ctx).wasFired(it) })
        // next recompute: nothing left for the day
        scheduler().reschedule(st)
        assertEquals(0, todays.size)
    }

    @Test fun nothingShownWhenAlertsAreOff() {
        val r = scheduler().reschedule(state(task("a", "10:00"))).today().single()
        ReminderLog(ctx).enabled = false
        ReminderReceiver().onReceive(ctx, ReminderReceiver.intent(ctx, r))
        assertEquals(0, shownNotifications.size)
    }

    @Test fun focusAlarmFiresAtTheEndAndNotifiesOnce() {
        val end = System.currentTimeMillis() + 25 * 60_000
        val timer = Focus.Timer(Focus.FOCUS, true, end, 25 * 60_000L, 0, end - 25 * 60_000L, 0, null)
        FocusAlarm.sync(ctx, timer, Settings(), null)
        val a = alarms.scheduledAlarms.single()
        assertEquals(end, a.triggerAtMs)
        val key = FocusAlarm.armedKey
        assertEquals(FocusAlarm.keyOf(end), key)
        // the alarm goes off in the background ...
        FocusReceiver().onReceive(ctx, Intent(FocusAlarm.ACTION).putExtra("key", key).putExtra("title", "Focus session done").putExtra("body", "x"))
        assertEquals(1, shownNotifications.size)
        assertEquals(Notifier.CH_FOCUS, shownNotifications.single().channelId)
        // ... and the open app finishing the same period afterwards shows nothing more
        FocusAlarm.notifyFinished(ctx, key, "Focus session done", "x")
        assertEquals(1, shownNotifications.size)
        assertEquals("/?tab=track&focus=timer", shadowOf(shownNotifications.single().contentIntent).savedIntent.getStringExtra(Notifier.EXTRA_OPEN))
    }

    @Test fun focusAlarmIsRemovedWhenPaused() {
        val end = System.currentTimeMillis() + 25 * 60_000
        val running = Focus.Timer(Focus.FOCUS, true, end, 25 * 60_000L, 0, end - 25 * 60_000L, 0, null)
        FocusAlarm.sync(ctx, running, Settings(), null)
        assertEquals(1, alarms.scheduledAlarms.size)
        FocusAlarm.sync(ctx, running.copy(running = false, endsAt = null, leftMs = 10 * 60_000L), Settings(), null)
        assertEquals(0, alarms.scheduledAlarms.size)
        assertEquals(null, FocusAlarm.armedKey)
    }

    @Test fun focusTextsMatchTheTimerToast() {
        val end = 1_000_000L
        val t = Focus.Timer(Focus.FOCUS, true, end, 25 * 60_000L, 0, end - 25 * 60_000L, 0, null)
        assertEquals("Focus session done" to "Focus done: 25 min. Time for a break.", FocusAlarm.finishedText(t, Settings(), null, end))
        assertEquals("Break over" to "Break over. Ready to focus?", FocusAlarm.finishedText(t.copy(mode = Focus.SHORT), Settings(), null, end))
        assertEquals("Focus done: 25 min. Time for a long break.", FocusAlarm.finishedText(t.copy(round = 3), Settings(), null, end).second)
    }

    @Test fun alertStateFollowsPermissionAndSwitch() {
        shadowOf(ctx).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(AlertState.OFF, alertState(ctx))
        ReminderLog(ctx).asked = true
        assertEquals(AlertState.DENIED, alertState(ctx))
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(AlertState.ON, alertState(ctx))
        ReminderLog(ctx).enabled = false
        assertEquals(AlertState.OFF, alertState(ctx))
    }

    @Test fun channelsExist() {
        Notifier.createChannels(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        for (id in listOf(Notifier.CH_REMINDERS, Notifier.CH_BRIEF, Notifier.CH_FOCUS)) assertNotNull(id, nm.getNotificationChannel(id))
        assertFalse(nm.getNotificationChannel(Notifier.CH_BRIEF).importance == NotificationManager.IMPORTANCE_HIGH)
    }

    @Test fun bootReceiverDoesNotCrash() {
        BootReceiver().onReceive(ctx, Intent(Intent.ACTION_BOOT_COMPLETED))
        BootReceiver().onReceive(ctx, Intent("something.else"))
    }

    /* ---------- the buttons ---------- */

    private fun words(n: android.app.Notification) = n.actions.orEmpty().map { it.title.toString() }

    @Test fun aReminderHasItsButtonsAndASummaryHasNone() {
        val st = state(task("a", "10:00"), settings = Settings(timezone = "Asia/Kolkata", briefMorning = "07:30", briefEvening = ""))
        val all = scheduler().reschedule(st).today()
        for (r in all) ReminderReceiver().onReceive(ctx, ReminderReceiver.intent(ctx, r))
        assertEquals(listOf(emptyList(), listOf("Done", "Snooze 10 min")), shownNotifications.map(::words).sortedBy { it.size })
    }

    @Test fun snoozeBringsTheReminderBackUntilItIsDone() {
        val st = state(task("a", "10:00"))
        val r = scheduler().reschedule(st).today().single()
        val log = ReminderLog(ctx)
        log.markFired(listOf(r.key), now)
        val pressed = ms("2026-12-18", 9, 52)
        fun later(s: State, at: Long = pressed) = ReminderScheduler(ctx) { at }.reschedule(s).today()
        ReminderActions.snooze(log, r, pressed, zone)
        val again = later(st).single()
        assertEquals(ms("2026-12-18", 10, 2), again.atMs)
        assertEquals("Started at 10 AM", again.body)
        // snoozed once more: only the new one is left
        ReminderActions.snooze(log, again, ms("2026-12-18", 10, 3), zone)
        assertEquals(ms("2026-12-18", 10, 13), later(st, ms("2026-12-18", 10, 3)).single().atMs)
        // done in Lifora meanwhile: it does not come again
        assertEquals(emptyList<Any>(), later(state(task("a", "10:00").copy(status = "done"))))
        assertEquals(emptyList<Any>(), log.snoozed)
    }
}
