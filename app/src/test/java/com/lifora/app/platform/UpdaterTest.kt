package com.lifora.app.platform

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.data.Download
import com.lifora.app.data.NewVersion
import com.lifora.app.data.ReleaseFile
import com.lifora.app.data.Releases
import com.lifora.app.data.UpdateStopped
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.shots.Harness
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.Updates
import com.lifora.app.ui.theme.LiforaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Updating Lifora on Android: the button, the permission, the hand-over to Android and its answers. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class UpdaterTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val app = ctx as Application
    private val apk = File(ctx.cacheDir, "update/Lifora-9.9.9.apk").apply { parentFile!!.mkdirs(); writeText("the new Lifora") }
    private val v = NewVersion("9.9.9", "https://example.com", ReleaseFile(apk.name, "https://example.com/x", apk.length(), Download.sha256(apk)))

    @Before fun there() { Dates.clock = { LocalDate.of(2026, 12, 18) }; Updater.shown = true; Updates.asks = false; Updates.found = v; Updates.step = Updates.Step.READY; Updates.asking = false }
    @After fun gone() { Dates.clock = { LocalDate.now() }; Updater.shown = null; Updates.asks = true; Updates.found = null; Updates.step = Updates.Step.READY; Updates.asking = false; UiPrefs(ctx).set(Updates.WENT, null) }

    private fun answer(status: Int, question: Intent? = null) = UpdateReceiver().onReceive(ctx, Intent().putExtra(PackageInstaller.EXTRA_STATUS, status).apply { if (question != null) putExtra(Intent.EXTRA_INTENT, question) })

    @Test fun `the button asks for the permission once`() {
        shadowOf(ctx.packageManager).setCanRequestPackageInstalls(false)
        rule.setContent { LiforaTheme { com.lifora.app.ui.shell.AppShell(Harness.session(), Harness.user, Harness.store(Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) })) } }
        rule.onNode(hasContentDescription("Update to Lifora 9.9.9", substring = true) and hasClickAction()).performClick()
        rule.onNodeWithText("Continue").performClick(); rule.waitForIdle()
        val page = generateSequence { shadowOf(app).nextStartedActivity }.first { it.action == Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES }
        assertEquals("package:${ctx.packageName}", page.dataString)
        assertEquals("goes on with it afterwards, also when Android ended Lifora", "9.9.9", UiPrefs(ctx).get("update.wanted"))
    }

    @Test fun `the switch offers test versions, and takes them away again`() {
        val prefs = UiPrefs(ctx)
        val server = MockWebServer()
        val file = """"size":10,"digest":"sha256:${"a".repeat(64)}","browser_download_url":"https://example.com/x""""
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = when (request.path) {
                "/git/matching-refs/tags/test-" -> MockResponse().setBody("""[{"ref":"refs/tags/test-99.0.0"}]""")
                "/releases/tags/test-99.0.0" -> MockResponse().setBody("""{"html_url":"p","prerelease":true,"assets":[{"name":"Lifora-99.0.0-test.apk",$file}]}""")
                else -> MockResponse().setBody("[]")
            }
        }
        fun until(what: () -> Boolean) { for (i in 0..500) { shadowOf(android.os.Looper.getMainLooper()).idle(); if (what()) return; Thread.sleep(10) }; throw AssertionError("never happened") }
        try {
            Updates.releases = { Releases(server.url("/").toString().trimEnd('/')) }; Updates.asks = true; Updates.found = null
            assertTrue("off at first", !Updates.tests(prefs))
            Updates.setTests(prefs, true); until { Updates.found != null }
            assertTrue(Updates.found!!.test); assertEquals("99.0.0", Updates.found!!.version)
            shadowOf(ctx.packageManager).setCanRequestPackageInstalls(true)
            Updates.press(ctx); assertTrue("says what it is before anything is installed", Updates.asking); assertEquals(Updates.Step.READY, Updates.step)
            assertTrue("backup" in Updates.ask(ctx, Updates.found!!).body); assertEquals("Update", Updates.ask(ctx, Updates.found!!).ok)
            shadowOf(ctx.packageManager).setCanRequestPackageInstalls(false)
            Updates.ask(ctx, Updates.found!!).let { assertTrue("one box for both", "backup" in it.body && "Allow from this source" in it.body); assertEquals("Continue", it.ok) }
            Updates.setTests(prefs, false); assertNull(Updates.found); assertTrue(!Updates.asking)
            until { Updates.newest }; assertNull(Updates.found)
        } finally { Updates.asks = false; Updates.setTests(prefs, false); Updates.releases = { Releases(Updater.feed) }; server.shutdown() }
    }

    @Test fun `hands Android the file and hears its answer`() = runBlocking {
        shadowOf(ctx.packageManager).setCanRequestPackageInstalls(true)
        assertTrue(Updater.canInstall(ctx, v))
        for ((status, message) in listOf(PackageInstaller.STATUS_FAILURE_ABORTED to null, PackageInstaller.STATUS_FAILURE_STORAGE to "There is not enough free space for the update.")) {
            var ready = false
            val installer = ctx.packageManager.packageInstaller
            val before = installer.mySessions.map { it.sessionId }
            val going = CoroutineScope(Dispatchers.IO).async { runCatching { Updater.install(ctx, v, {}) { ready = true } } }
            fun taken() = ready && installer.mySessions.any { it.appPackageName == ctx.packageName && it.sessionId !in before }
            for (i in 0..1000) { if (taken()) break; Thread.sleep(20) }
            assertTrue("Android has the file", taken())
            answer(status)
            val e = going.await().exceptionOrNull()
            assertTrue("$e", e is UpdateStopped); assertEquals(message, e!!.message)
        }
    }

    @Test fun `Android's own question is shown when it has one`() {
        while (shadowOf(app).nextStartedActivity != null) Unit
        answer(PackageInstaller.STATUS_PENDING_USER_ACTION, Intent("the.question"))
        assertEquals("the.question", shadowOf(app).nextStartedActivity.action)
    }

    @Test fun `the new version says that it is there`() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        Updater.replaced(ctx); assertNull("a new version installed by hand says nothing", shadowOf(nm).getNotification("updated", 1))
        UiPrefs(ctx).set(Updates.WENT, APP_VERSION)
        Updater.replaced(ctx); assertNotNull(shadowOf(nm).getNotification("updated", 1))
        Updater.clean(ctx); assertNull(shadowOf(nm).getNotification("updated", 1))
    }
}
