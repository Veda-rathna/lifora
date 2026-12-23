package com.lifora.app.notify

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.lifora.app.data.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Sync with Google Drive while the app is closed. Android starts these jobs only when there is a connection, or as soon as it returns:
 * one soon after an edit, in case the app itself could not save it, and one every hour for changes made on another phone.
 * While the app is open ShellHooks does the same, faster.
 */
object AutoSync {
    const val HOURLY = "lifora.sync.hourly"
    const val SAVE = "lifora.widgets.save"
    /** Up to 3.0.0 the hourly sync ran only while a widget was placed. */
    private const val OLD_HOURLY = "lifora.widgets.refresh"
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(ctx: Context, session: Session, scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)) {
        runCatching { WorkManager.getInstance(ctx).cancelUniqueWork(OLD_HOURLY) }
        scope.launch {
            session.auth.map { it is Session.Auth.SignedIn && it.user.email.isNotEmpty() }.distinctUntilChanged().collect { hourly(ctx, it) }
        }
        scope.launch {
            session.auth.flatMapLatest { a -> if (a is Session.Auth.SignedIn) a.store.pending.map { it > 0 } else flowOf(false) }
                .distinctUntilChanged().collect { waiting -> if (waiting) saveLater(ctx) }
        }
    }

    private fun hourly(ctx: Context, on: Boolean) {
        runCatching {
            val wm = WorkManager.getInstance(ctx)
            if (on) wm.enqueueUniquePeriodicWork(HOURLY, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<RefreshWorker>(1, TimeUnit.HOURS).setConstraints(online).build())
            else wm.cancelUniqueWork(HOURLY)
        }
    }

    /** The app normally saves an edit itself within seconds; this is for when it is offline or gets closed first. */
    private fun saveLater(ctx: Context) {
        runCatching {
            WorkManager.getInstance(ctx).enqueueUniqueWork(SAVE, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(online).setInitialDelay(1, TimeUnit.MINUTES).build())
        }
    }

    /** Saves as soon as there is a connection, without the app being open. */
    fun saveWhenOnline(ctx: Context) {
        runCatching { WorkManager.getInstance(ctx).enqueueUniqueWork(SAVE, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(online).build()) }
    }
}
