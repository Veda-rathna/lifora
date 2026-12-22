package com.lifora.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.lifora.app.data.Session
import com.lifora.app.session
import com.lifora.app.widget.Widgets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Every ~6 hours (and after the phone starts, or its clock or time zone changes): loads the latest data from the
 * server when it can (this also sends edits that were waiting) and sets the reminder alarms again.
 */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val session = applicationContext.session
        val auth = withTimeoutOrNull(15_000) { session.auth.first { it !is Session.Auth.Checking } } ?: session.auth.value
        val scheduler = ReminderScheduler(applicationContext)
        when (auth) {
            is Session.Auth.SignedIn -> {
                // StateStore is used from the main thread only (like every edit on screen): running it here on the
                // worker's thread would race the person's edits and could drop one
                if (inputData.getBoolean(KEY_SERVER, true)) runCatching { withContext(Dispatchers.Main) { auth.store.load() } }
                scheduler.reschedule(auth.store.state.value)
            }
            Session.Auth.SignedOut -> scheduler.cancelAll()
            else -> {}
        }
        Widgets.refresh(applicationContext)
        return Result.success()
    }

    companion object {
        const val KEY_SERVER = "server"

        /** Sets the alarms again without waiting for the network (after boot, clock or time zone changes). */
        fun rescheduleSoon(context: Context) {
            runCatching {
                WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<RefreshWorker>().setInputData(workDataOf(KEY_SERVER to false)).build())
            }
        }
    }
}

/** The phone started, the app was updated, or the clock or time zone changed: all alarms may be gone or wrong. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> RefreshWorker.rescheduleSoon(context)
        }
    }
}
