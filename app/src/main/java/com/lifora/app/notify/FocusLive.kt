package com.lifora.app.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lifora.app.R
import com.lifora.app.domain.Focus
import com.lifora.app.model.Settings
import com.lifora.app.model.Task
import com.lifora.app.ui.shell.FocusNotice

/**
 * The focus timer outside Lifora: a quiet notification that stays while the timer is in use, with the time running in it and buttons to pause and to end.
 * Android 16 and newer show it as a "Live Update": also as a small chip with the time beside the clock and large on the lock screen, the nearest thing Android has
 * to a Dynamic Island. Android counts by itself, so nothing of Lifora has to run.
 */
object FocusLive {
    const val TAG = "focus-live"
    const val TOGGLE = "com.lifora.app.FOCUS_TOGGLE"
    const val END = "com.lifora.app.FOCUS_STOP"

    /** Shows [t], or takes the notification away when the timer is not in use. Call whenever the timer changes. */
    fun sync(ctx: Context, t: Focus.Timer, settings: Settings, task: Task?, now: Long = System.currentTimeMillis()) {
        FocusOver.sync(ctx, t, settings, task?.title)
        val n = FocusNotice.of(t, settings, task?.title, now)
        if (n == null || !Notifier.allowed(ctx)) return cancel(ctx)
        Notifier.createChannels(ctx)
        val open = PendingIntent.getActivity(ctx, TAG.hashCode(), Notifier.openIntent(ctx, FocusAlarm.URL).setAction("lifora.OPEN.$TAG"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(ctx, Notifier.CH_FOCUS_LIVE)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(n.title).setContentIntent(open)
            .setOngoing(true).setSilent(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_LOW).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setRequestPromotedOngoing(true)
            .addAction(0, if (t.running) "Pause" else "Resume", press(ctx, TOGGLE))
        if (n.paused == null) {
            b.setContentText(n.detail).setUsesChronometer(true).setShowWhen(true).setChronometerCountDown(!n.countsUp).setWhen(if (n.countsUp) n.start else n.end)
            // it goes at the end by itself, also when the phone lets the alarm wait: the clock would count on below zero
            b.setTimeoutAfter(n.end - now)
        } else b.setContentText(listOfNotNull("${n.paused} ${if (n.countsUp) "so far" else "left"}", n.detail).joinToString(" \u00b7 ")).setShowWhen(false).setShortCriticalText(n.paused)
        b.addAction(0, if (t.mode != Focus.FOCUS) "Skip break" else if (n.countsUp) "Finish" else "Stop and save", press(ctx, END))
        try { NotificationManagerCompat.from(ctx).notify(TAG, 1, b.build()) } catch (_: SecurityException) { /* permission taken away meanwhile */ }
    }

    /** Nobody is signed in any more. */
    fun hide(ctx: Context) { FocusOver.sync(ctx, null, null, null); cancel(ctx) }

    private fun cancel(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(TAG, 1)

    private fun press(ctx: Context, action: String) =
        PendingIntent.getBroadcast(ctx, action.hashCode(), Intent(ctx, FocusReceiver::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}
