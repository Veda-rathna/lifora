package com.lifora.app.shots

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.Dates
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.notify.NotifyTexts
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.components.ExplainDialog
import com.lifora.app.ui.settings.NotifySettings
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.voice.MicTexts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

private val DEVICES = Device.entries.toList()

@Composable
private fun Host(state: State, content: @Composable () -> Unit) {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val app = remember { AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
    CompositionLocalProvider(LocalApp provides app, LocalInlineSheets provides true) { content() }
}

/** The Settings > Notifications card, as the Settings page will draw it (heading, card, section body). */
@Composable
private fun SettingsPage() {
    Column(Modifier.fillMaxSize().background(Lc.bg).verticalScroll(rememberScrollState()).padding(Space.pageX), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.sm)) {
        Text("Notifications", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
        NotifySettings()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class NotifyShots {
    private val state = State(settings = Settings(timezone = "Asia/Kolkata", briefMorning = "07:30", briefEvening = "20:30", leadMin = 15, bufferDays = 2))
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    /** Alerts not yet on: the first thing a person sees ("Turn on"). */
    @Test fun settingsOff() { for (d in DEVICES) Harness.shoot(d, "notify_settings_off") { Host(state) { SettingsPage() } } }

    /** Alerts on: "Send test" and "Turn off". */
    @Test fun settingsOn() {
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        for (d in DEVICES) Harness.shoot(d, "notify_settings_on") { Host(state) { SettingsPage() } }
    }

    @Test fun settingsBriefOff() {
        val s = State(settings = Settings(timezone = "Asia/Kolkata", briefMorning = "", briefEvening = ""))
        for (d in DEVICES) Harness.shoot(d, "notify_settings_brief_off") { Host(s) { SettingsPage() } }
    }

    @Test fun quietHours() {
        for (d in DEVICES) Harness.shoot(d, "notify_settings_quiet") {
            Host(state) { Column(Modifier.fillMaxSize().background(Lc.bg).verticalScroll(rememberScrollState()).padding(Space.pageX)) { com.lifora.app.ui.settings.QuietHoursSection() } }
        }
    }

    /** The app's own explanation before Android's permission box. */
    @Test fun explainNotifications() {
        for (d in DEVICES) Harness.shoot(d, "notify_permission_explain") {
            Host(state) { Box(Modifier.fillMaxSize().background(Lc.bg)) { SettingsPage(); ExplainDialog(NotifyTexts.EXPLAIN_TITLE, NotifyTexts.EXPLAIN_BODY, "Continue", "Not now", {}, {}) } }
        }
    }

    @Test fun explainBlocked() {
        for (d in DEVICES) Harness.shoot(d, "notify_permission_how") {
            Host(state) { Box(Modifier.fillMaxSize().background(Lc.bg)) { SettingsPage(); ExplainDialog(NotifyTexts.HOW_TITLE, NotifyTexts.HOW_BODY, "Open settings", "Not now", {}, {}) } }
        }
    }

    @Test fun explainMic() {
        for (d in DEVICES) Harness.shoot(d, "voice_mic_explain") {
            Host(state) { Box(Modifier.fillMaxSize().background(Lc.bg)) { ExplainDialog(MicTexts.EXPLAIN_TITLE, MicTexts.EXPLAIN_BODY, "Continue", "Not now", {}, {}) } }
        }
    }

    @Test fun expenseFormWithMic() {
        for (d in DEVICES) Harness.shoot(d, "voice_expense_form") { Host(state) { com.lifora.app.ui.add.ExpenseForm(null, {}) } }
    }

    @Test fun voiceSheet() {
        val s = com.lifora.app.domain.Sample.sampleState()
        for (d in DEVICES) Harness.shoot(d, "voice_sheet_heard") { Host(s) { Box(Modifier.fillMaxSize().background(Lc.bg)) { com.lifora.app.ui.sheets.VoiceSheet(true, {}, "petrol 500 and milk 60 and lent Kumar two thousand and withdrew 5000", listen = false) } } }
        for (d in DEVICES) Harness.shoot(d, "voice_sheet_empty") { Host(s) { Box(Modifier.fillMaxSize().background(Lc.bg)) { com.lifora.app.ui.sheets.VoiceSheet(true, {}, listen = false) } } }
    }

    @Test fun quickAddWithMic() {
        for (d in DEVICES) Harness.shoot(d, "voice_quick_add") { Host(state) { Column(Modifier.fillMaxSize().background(Lc.bg).padding(Space.pageX)) { com.lifora.app.ui.sheets.QuickAddPanel(initialText = "Petrol 500") } } }
    }
}
