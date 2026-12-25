package com.lifora.app.notify

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker.Result
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.lifora.app.LiforaApplication
import com.lifora.app.data.FakeDrive
import com.lifora.app.data.GoogleAccess
import com.lifora.app.data.Session
import com.lifora.app.model.Task
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

/** Sync while the app is closed: which jobs are waiting, and what one of them does. */
@RunWith(RobolectricTestRunner::class)
class AutoSyncTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val drive = FakeDrive()
    private val google = object : GoogleAccess {
        override suspend fun begin(email: String?, calendar: Boolean) = GoogleAccess.Step.Token("t")
        override fun finish(answer: Intent?) = "t"
        override suspend fun token(email: String) = "t"
        override suspend fun calendarToken(email: String) = "t"
        override suspend fun forget(token: String) {}
    }
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private lateinit var session: Session

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx, Configuration.Builder().setExecutor(SynchronousExecutor()).build())
        session = Session(ctx, google, openDrive = { t, e -> drive.drive(t, e) })
        // the worker takes the session of the app
        LiforaApplication::class.java.getDeclaredField("session").apply { isAccessible = true }.set(ctx, session)
        AutoSync.start(ctx, session, scope)
    }
    @After fun tearDown() { scope.cancel(); drive.server.shutdown() }

    private fun <T> run(f: suspend () -> T): T {
        val d = CoroutineScope(Dispatchers.Default).async { f() }
        val end = System.currentTimeMillis() + 20_000
        while (!d.isCompleted) { check(System.currentTimeMillis() < end) { "stuck" }; ShadowLooper.idleMainLooper(); Thread.sleep(2) }
        @Suppress("OPT_IN_USAGE") return d.getCompleted()
    }
    private fun job(name: String) = WorkManager.getInstance(ctx).getWorkInfosForUniqueWork(name).get().firstOrNull { !it.state.isFinished }
    private fun work(tries: Int = 0) = run { TestListenableWorkerBuilder<RefreshWorker>(ctx).setRunAttemptCount(tries).build().doWork() }
    private val store get() = (session.auth.value as Session.Auth.SignedIn).store
    private fun edit() = store.update { it.copy(tasks = listOf(Task(id = "t", title = "Asha"))) }

    @Test fun onlyWithGoogleDrive() {
        session.startOnPhone(); edit()
        assertEquals(null, job(AutoSync.HOURLY)); assertEquals(null, job(AutoSync.SAVE))
        run { session.connect("t") }
        val j = job(AutoSync.HOURLY)!!
        assertEquals(NetworkType.CONNECTED, j.constraints.requiredNetworkType)
        run { session.signOut() }
        assertEquals(null, job(AutoSync.HOURLY))
    }

    @Test fun anEditMadeOfflineWaitsForTheConnection() {
        run { session.connect("t") }
        WorkManager.getInstance(ctx).cancelUniqueWork(AutoSync.SAVE)
        drive.offline = true
        edit()
        val j = job(AutoSync.SAVE)!!
        assertEquals(WorkInfo.State.ENQUEUED, j.state)
        assertEquals(NetworkType.CONNECTED, j.constraints.requiredNetworkType)

        assertEquals(Result.retry(), work())
        assertEquals("the hourly sync takes over", Result.success(), work(tries = 5))
        assertTrue(store.pending.value > 0)
        drive.offline = false
        assertEquals(Result.success(), work())
        assertEquals(0, store.pending.value)
        assertTrue(drive.newest().toString().contains("Asha"))
    }

    @Test fun aSignInThatRanOutIsNotRepeated() {
        run { session.connect("t") }
        drive.badTokens += "t"
        edit()
        assertEquals(Result.success(), work())
        assertTrue("the edit stays on the phone", store.pending.value > 0)
    }
}
