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
import com.lifora.app.data.SyncStatus
import com.lifora.app.session
import com.lifora.app.widget.Widgets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Every hour and after edits (AutoSync), every ~6 hours without a connection (and after the phone starts, or its clock or time zone changes): brings the data in step with
 * Google Drive when it can (this also sends edits that were waiting) and sets the reminder alarms again.
 */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val session = applicationContext.session
        var again = false
        val scheduler = ReminderScheduler(applicationContext)
        when (val auth = session.auth.value) {
            is Session.Auth.SignedIn -> {
                // StateStore is used from the main thread only (like every edit on screen): running it here on the
                // worker's thread would race the person's edits and could drop one
                if (inputData.getBoolean(KEY_SYNC, true)) {
                    val done = try { withContext(Dispatchers.Main) { session.sync() } } catch (e: CancellationException) { throw e } catch (e: Exception) { false }
                    // trying again cannot help while Google waits for the person to sign in
                    again = (!done || auth.store.status.value.failed) && auth.store.status.value != SyncStatus.SIGN_IN && runAttemptCount < TRIES
                }
                scheduler.reschedule(auth.store.seen.value)
            }
            Session.Auth.SignedOut -> scheduler.cancelAll()
        }
        Widgets.refresh(applicationContext)
        // tried again after 30 s, 1 min, 2 min and so on; after that the hourly sync takes over
        return if (again) Result.retry() else Result.success()
    }

    private val SyncStatus.failed get() = this == SyncStatus.OFFLINE || this == SyncStatus.ERROR

    companion object {
        private const val TRIES = 5
        const val KEY_SYNC = "sync"

        /** Sets the alarms again without waiting for the network (after boot, clock or time zone changes). */
        fun rescheduleSoon(context: Context) {
            runCatching {
                WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<RefreshWorker>().setInputData(workDataOf(KEY_SYNC to false)).build())
            }
        }
    }
}

/** The phone started, the app was updated, or the clock or time zone changed: all alarms may be gone or wrong. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) com.lifora.app.platform.Updater.replaced(context)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> RefreshWorker.rescheduleSoon(context)
        }
    }
}
