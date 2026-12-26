package com.lifora.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.data.Edition
import com.lifora.app.data.ReleaseNotes
import com.lifora.app.data.VersionNews
import com.lifora.app.data.Versions
import com.lifora.app.domain.Sample
import com.lifora.app.model.State
import com.lifora.app.platform.APP_VERSION
import com.lifora.app.shots.Harness
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.WhatsNew
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The release notes: every version has some, and they come up once after an update. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class WhatsNewTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val prefs = UiPrefs(ApplicationProvider.getApplicationContext<Context>())
    private val used = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }

    @Before fun on() { Harness.user; WhatsNew.shows = true }
    @After fun off() { WhatsNew.shows = false; WhatsNew.open = emptyList() }

    private fun start(state: State = used) {
        rule.setContent { LiforaTheme { AppShell(Harness.session(), Harness.user, Harness.store(state)) } }
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(2000); rule.waitForIdle()
    }
    private fun shown() = rule.onAllNodesWithText("What's new in Lifora").fetchSemanticsNodes().isNotEmpty()

    @Test fun `every app has notes for the version it has now`() {
        fun number(file: String, before: String) = Regex(Regex.escape(before) + "\"([0-9.]+)\"").find(File("../$file").readText())!!.groupValues[1]
        val now = mapOf(
            Edition.ANDROID to number("app/build.gradle.kts", "versionName = "), Edition.COMPUTER to number("desktop/build.gradle.kts", "val appVersion = "),
            Edition.IPHONE to number("ios/xcode/project.yml", "MARKETING_VERSION: "),
        )
        for ((app, version) in now) {
            val all = ReleaseNotes.of(app)
            assertEquals("$app: write what is new in data/ReleaseNotes.kt", version, all.first().version)
            all.zipWithNext { a, b -> assertTrue("$app ${a.version} stands above ${b.version}", Versions.newer(a.version, b.version)) }
            for (n in all) assertTrue("$app ${n.version} says nothing", n.things.isNotEmpty())
        }
    }

    @Test fun `all versions since the last one`() {
        val all = listOf("3.3.0", "3.2.0", "3.1.0", "3.0.0").map { VersionNews(it, "2026-12-26", emptyList()) }
        fun since(seen: String?, now: String) = ReleaseNotes.since(seen, now, all).map { it.version }
        assertEquals(listOf("3.2.0", "3.1.0"), since("3.0.0", "3.2.0"))
        assertEquals("nobody knows from where", listOf("3.2.0"), since(null, "3.2.0"))
        assertEquals(emptyList<String>(), since("3.2.0", "3.2.0"))
        assertEquals("an older one was installed again", emptyList<String>(), since("3.3.0", "3.2.0"))
    }

    @Test fun `comes up after an update until it is closed`() {
        prefs.set(WhatsNew.SEEN, "3.0.0")
        start()
        assertTrue(shown())
        assertEquals("not read yet", "3.0.0", prefs.get(WhatsNew.SEEN))
        rule.onNodeWithText("Got it").performClick(); rule.waitForIdle()
        assertTrue(!shown())
        assertEquals(APP_VERSION, prefs.get(WhatsNew.SEEN))
        assertEquals(emptyList<VersionNews>(), WhatsNew.due(prefs))
    }

    @Test fun `comes up for somebody from before there were notes, and leads to Settings`() {
        start()
        rule.onNodeWithText("All versions").performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        assertTrue(!shown())
        rule.onNode(hasText("Show older versions") and hasClickAction()).assertExists()
    }

    @Test fun `says nothing when Lifora is new here`() {
        start(State())
        assertTrue(!shown())
        assertEquals(APP_VERSION, prefs.get(WhatsNew.SEEN))
    }

    @Test fun `says nothing twice`() {
        prefs.set(WhatsNew.SEEN, APP_VERSION)
        start()
        assertTrue(!shown())
    }
}
