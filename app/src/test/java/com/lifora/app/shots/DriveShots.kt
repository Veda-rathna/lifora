package com.lifora.app.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.lifora.app.data.SyncStatus
import com.lifora.app.domain.Offline
import com.lifora.app.domain.Sample
import com.lifora.app.ui.login.LoginScreen
import com.lifora.app.ui.shell.SyncPill
import com.lifora.app.ui.theme.Lc
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Google Drive: the first screen, the card in Settings in each state, and the notes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class DriveShots {
    @Before fun pin() { com.lifora.app.domain.Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { com.lifora.app.domain.Dates.clock = { LocalDate.now() }; com.lifora.app.ui.theme.Appearance.load(com.lifora.app.ui.shell.UiPrefs(null)) }

    private fun settings(name: String, shown: SyncStatus) {
        for (d in Device.entries) {
            Harness.online()
            val phone = shown == SyncStatus.PHONE
            val st = Harness.store(Sample.sampleState(), phoneOnly = phone)
            if (!phone) Harness.showAsSynced(st, shown)
            Harness.shootApp(d, name, st.state.value, "settings", st, if (phone) Harness.user.copy(email = "") else Harness.user)
        }
    }

    @Test fun phoneOnly() = settings("drive_phone_only", SyncStatus.PHONE)
    @Test fun saved() = settings("drive_saved", SyncStatus.SAVED)
    @Test fun signInAgain() = settings("drive_sign_in_again", SyncStatus.SIGN_IN)
    @Test fun trouble() = settings("drive_trouble", SyncStatus.ERROR)

    @Test fun afterUpdate() { for (d in Device.entries) {
        Harness.online()
        val session = Harness.session().apply { justMoved = true }
        val st = Harness.store(Sample.sampleState(), phoneOnly = true)
        Harness.shoot(d, "after_update") { com.lifora.app.ui.shell.AppShell(session, Harness.user.copy(email = ""), st) }
    } }

    @org.junit.Before fun atOnce() { com.lifora.app.ui.components.risen = true }
    @org.junit.After fun again() { com.lifora.app.ui.components.risen = false }

    /** A new installation starts flat. */
    private fun flat() = com.lifora.app.ui.theme.Appearance.set(com.lifora.app.ui.shell.UiPrefs(null), com.lifora.app.ui.theme.Look.FLAT)
    @Test fun first() { flat(); for (d in Device.entries) Harness.shoot(d, "first_screen") { LoginScreen(Harness.session()) } }
    @Test fun firstLook() { flat(); for (d in Device.entries) { val st = Harness.store(com.lifora.app.domain.StateRules.emptyState()); for (s in com.lifora.app.ui.login.SetupStep.entries) Harness.shoot(d, "first_${s.name.lowercase()}") { com.lifora.app.ui.login.SetupPages(st, s) } } }
    @Test fun firstProblem() {
        val e = com.lifora.app.data.PlayGoogleAccess.explain(10, null).message
        for (d in Device.entries) Harness.shoot(d, "first_screen_problem") { LoginScreen(Harness.session(), e) }
    }

    @Test fun offlineBar() { for (d in Device.entries) Harness.shoot(d, "offline_bar") {
        Column(Modifier.fillMaxSize().background(Lc.bg)) { SyncPill(Offline.Bar.OFFLINE, 3); SyncPill(Offline.Bar.OFFLINE, 0); SyncPill(Offline.Bar.SAVING, 1); SyncPill(Offline.Bar.SAVED, 0) }
    } }
}
