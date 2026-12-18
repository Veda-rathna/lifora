package com.lifora.app.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.data.GooglePreview
import com.lifora.app.data.GoogleStatus
import com.lifora.app.domain.Offline
import com.lifora.app.domain.Sample
import com.lifora.app.model.State
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.login.LoginScreen
import com.lifora.app.ui.settings.GoogleSettings
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.OfflineBarStrip
import com.lifora.app.ui.theme.Lc
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

private val DEVICES = listOf(Device.GALAXY_360, Device.SMALL_320)

@Composable
private fun WithApp(state: State, google: GoogleStatus?, content: @Composable () -> Unit) {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val app = remember {
        AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), ctx)
            .also { it.google.setStatus(google) }
    }
    CompositionLocalProvider(LocalApp provides app) { content() }
}

/** The Settings section as the Settings page draws it: a title and a card around the section body. */
@Composable
private fun Section(state: State, google: GoogleStatus?) = WithApp(state, google) {
    Column(Modifier.fillMaxSize().background(Lc.bg).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Google Calendar", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
        LCard { GoogleSettings() }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class GoogleShots {
    @Before fun pin() { com.lifora.app.domain.Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { com.lifora.app.domain.Dates.clock = { LocalDate.now() } }

    private fun shoot(name: String, content: @Composable () -> Unit) { for (d in DEVICES) Harness.shoot(d, name, content) }

    private val connected = GoogleStatus(
        configured = true, connected = true, email = "asha.menon@gmail.com", lastSync = "2026-12-18T09:42:00Z", mode = "on", calendar = "Lifora", hasCalendar = true,
        last = GoogleStatus.Last(id = null, at = "2026-12-18T09:42:00Z", summary = com.lifora.app.data.Summary(pulled = 3, pushed = 5, removed = 1), undone = false),
    )

    @Test fun notConnected() = shoot("google_not_connected") { Section(State(), GoogleStatus(configured = true)) }
    @Test fun checking() = shoot("google_checking") { Section(State(), null) }
    @Test fun notAvailable() = shoot("google_not_available") { Section(State(), GoogleStatus(configured = false)) }
    @Test fun connectedWithData() = shoot("google_connected") { Section(Sample.sampleState(), connected) }
    @Test fun connectedReview() = shoot("google_connected_review") { Section(Sample.sampleState(), connected.copy(mode = "review", lastSync = null, last = null)) }
    @Test fun connectedNeedsReconnect() = shoot("google_connected_reconnect") { Section(Sample.sampleState(), connected.copy(mode = "paused", needsReconnect = true, lastError = "Google sign-in has expired. Connect Google Calendar again.")) }

    @Test fun preview() = shoot("google_preview") {
        WithApp(State(), connected) {
            com.lifora.app.ui.settings.GooglePreviewDialog({}, {}, GooglePreview(
                GooglePreview.ToGoogle(create = 12, update = 2, remove = 1, move = 0, titles = (1..10).map { "Task number $it" }),
                GooglePreview.FromGoogle(add = 4, update = 1, titles = listOf("Dentist 4pm", "Team sync", "Flight to Kochi", "Parents evening")), "Lifora", false))
        }
    }
    @Test fun remove() = shoot("google_remove") {
        WithApp(Sample.sampleState().let { s -> s.copy(tasks = s.tasks.mapIndexed { i, t -> if (i < 3) t.copy(source = "google") else t }) }, connected) {
            com.lifora.app.ui.settings.GoogleRemoveDialog({}, {})
        }
    }

    @Test fun loginWithGoogle() = shoot("login_google") { LoginScreen(Harness.session(), showGoogle = true) }
    @Test fun login() = shoot("login") { LoginScreen(Harness.session(), showGoogle = false) }

    @Test fun offlineBar() = shoot("offline_bar") {
        Column(Modifier.fillMaxSize().background(Lc.bg)) {
            OfflineBarStrip(Offline.Bar.OFFLINE, 3); OfflineBarStrip(Offline.Bar.OFFLINE, 0); OfflineBarStrip(Offline.Bar.SAVED, 0)
        }
    }
}
