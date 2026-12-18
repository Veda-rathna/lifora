package com.lifora.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

/** Setting and cancelling alarms. Exact times only when the system allows it; otherwise "inexact but still in Doze". */
internal object Alarms {
    fun manager(context: Context): AlarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Exact alarms need no permission before Android 12; from there only when the person allowed "Alarms and reminders". */
    fun canBeExact(am: AlarmManager): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()

    fun set(am: AlarmManager, atMs: Long, pi: PendingIntent) {
        if (canBeExact(am)) {
            try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi); return } catch (_: SecurityException) { /* permission taken away meanwhile */ }
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
    }

    /** One identity per key: same action, data and receiver, so setting again replaces and cancel finds it. */
    fun intent(context: Context, receiver: Class<*>, action: String, key: String): Intent =
        Intent(context, receiver).setAction(action).setData(Uri.parse("lifora://alarm/${Uri.encode(key)}"))

    fun pending(context: Context, intent: Intent, key: String, create: Boolean): PendingIntent? =
        PendingIntent.getBroadcast(
            context, key.hashCode(), intent,
            (if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE) or PendingIntent.FLAG_IMMUTABLE,
        )
}
