package com.lifora.app.notify

import com.lifora.app.domain.APP
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lifora.app.MainActivity
import com.lifora.app.R
import com.lifora.app.model.ItemRef
import com.lifora.app.model.State

/** Notification channels and the one place notifications are built. */
object Notifier {
    const val CH_REMINDERS = "reminders"
    const val CH_BRIEF = "brief"
    const val CH_FOCUS = "focus"
    const val CH_FOCUS_LIVE = "focus.live"
    const val CH_UPDATE = "update"

    /** Intent extra holding the web-style link (`/?tab=tasks&focus=ID`) a tapped notification opens. */
    const val EXTRA_OPEN = "lifora.open"

    /** What a shown reminder is about, so it can go together with it ([dropGone]). */
    private const val EXTRA_KIND = "lifora.item.kind"
    private const val EXTRA_ID = "lifora.item.id"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Timed tasks, bills, renewals and service that are coming up"
        })
        nm.createNotificationChannel(NotificationChannel(CH_BRIEF, "Morning brief and evening nudge", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Your day at a glance, what is still left, and the monthly review"
        })
        nm.createNotificationChannel(NotificationChannel(CH_FOCUS, "Focus timer", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When a focus period or a break ends"
        })
        nm.createNotificationChannel(NotificationChannel(CH_FOCUS_LIVE, "Running focus timer", NotificationManager.IMPORTANCE_LOW).apply {
            description = "The time while the focus timer runs, without a sound"
            setShowBadge(false)
        })
    }

    /** Lifora was closed to be replaced by its new version: one tap brings it back ([com.lifora.app.platform.Updater]). */
    fun updated(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        // made only now: most people should not see a channel they never need. High, so it comes up over the screen Lifora has just left
        nm.createNotificationChannel(NotificationChannel(CH_UPDATE, "Updates of $APP", NotificationManager.IMPORTANCE_HIGH).apply { description = "When a new version was installed"; setSound(null, null) })
        show(context, CH_UPDATE, UPDATED, "$APP was updated", "Version ${com.lifora.app.platform.APP_VERSION} is ready. Tap to open it.", "/")
    }
    const val UPDATED = "updated"

    fun channelFor(kind: Reminders.Kind): String = when (kind) {
        Reminders.Kind.BRIEF, Reminders.Kind.EVENING, Reminders.Kind.MONTH -> CH_BRIEF
        else -> CH_REMINDERS
    }

    /** True when the system lets Lifora show notifications (permission on Android 13+, and not switched off in system settings). */
    fun allowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** The intent that opens the app on [url] (the same links the web app's notifications use). */
    fun openIntent(context: Context, url: String): Intent =
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(EXTRA_OPEN, url)

    /** [silent]: takes the place of the one with the same [tag] without a sound; [forMs]: goes away by itself after that time; [item]: goes when that is deleted. */
    fun show(context: Context, channel: String, tag: String, title: String, body: String, url: String, buttons: List<NotificationCompat.Action> = emptyList(), silent: Boolean = false, forMs: Long = 0, item: ItemRef? = null) {
        if (!allowed(context)) return
        createChannels(context)
        val pi = PendingIntent.getActivity(
            context, (tag + url).hashCode(), openIntent(context, url).setAction("lifora.OPEN.$tag"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body.lineSequence().firstOrNull() ?: body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(if (channel == CH_BRIEF) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setSilent(silent)
            .apply { buttons.forEach(::addAction); if (forMs > 0) setTimeoutAfter(forMs)
                if (item != null) addExtras(Bundle().apply { putString(EXTRA_KIND, item.kind); putString(EXTRA_ID, item.id) }) }
            .build()
        try { NotificationManagerCompat.from(context).notify(tag, 1, n) } catch (_: SecurityException) { /* permission taken away meanwhile */ }
    }

    fun hide(context: Context, tag: String) = NotificationManagerCompat.from(context).cancel(tag, 1)

    /** Takes away everything Lifora shows, except the news of an update and the running timer, which [FocusLive] looks after. */
    fun clear(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        for (n in nm.activeNotifications) if (n.tag != UPDATED && n.tag != FocusLive.TAG) nm.cancel(n.tag, n.id)
    }

    /** Takes away the reminders on the screen whose task, bill or other item is not in [st] any more. */
    fun dropGone(context: Context, st: State) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        for (n in nm.activeNotifications) {
            val x = n.notification.extras
            val item = ItemRef(x.getString(EXTRA_KIND) ?: continue, x.getString(EXTRA_ID) ?: continue)
            if (ReminderActions.gone(st, item)) nm.cancel(n.tag, n.id)
        }
    }

    /** "Send test" in Settings: the test is shown on this phone, like every reminder. */
    fun showTest(context: Context) =
        show(context, CH_REMINDERS, "test", "$APP", "Notifications are working on this device.", "/?tab=notifications")
}
