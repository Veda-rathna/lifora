package com.lifora.app.shots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Templates
import com.lifora.app.domain.Sample
import com.lifora.app.domain.StateRules
import com.lifora.app.model.AppNotification
import com.lifora.app.model.ItemRef
import com.lifora.app.model.State
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.guide.GuideSheet
import com.lifora.app.ui.notifications.NotificationsScreen
import com.lifora.app.ui.settings.ExcelModal
import com.lifora.app.ui.settings.PdfModal
import com.lifora.app.ui.settings.AreaSettings
import com.lifora.app.ui.settings.SettingsScreen
import com.lifora.app.ui.tasks.TemplateForm
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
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

private val DEVICES = Device.entries.toList()

@Composable
private fun Host(state: State, content: @Composable () -> Unit) {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val app = remember { AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
    CompositionLocalProvider(LocalApp provides app, LocalInlineSheets provides true) { content() }
}

/** The app's question dialog drawn in place (a real dialog is its own window and is not captured). */
@Composable
private fun AskReplica(title: String, body: String, ok: String, danger: Boolean = true) {
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0x99000000)), contentAlignment = Alignment.Center) {
        com.lifora.app.ui.components.GlassPanel(Modifier.padding(Space.xl).widthIn(max = 420.dp)) { com.lifora.app.ui.components.AskBody(title, body, ok, if (ok != "OK") "Cancel" else null, danger, {}, {}) }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SettingsShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private val empty get() = StateRules.emptyState()
    private val data: State by lazy {
        val s = Sample.sampleState()
        s.copy(
            settings = s.settings.copy(lastBackup = "2026-11-20", estimatePad = true, timezone = "Asia/Kolkata", hiddenStarters = listOf("trip-packing")),
            lifeAreas = s.lifeAreas.mapIndexed { i, a -> if (i == 3) a.copy(hidden = true) else a },
        )
    }
    private val notes: State by lazy {
        val t = Dates.today()
        val task = data.tasks.first().id
        fun n(id: String, title: String, body: String, kind: String, ref: String, day: String, read: Boolean) =
            AppNotification(id, "k-$id", ItemRef(kind, ref), title, body, "${day}T07:30:00.000Z", read)
        data.copy(notifications = listOf(
            n("a", "Morning brief", "3 due today, 1 overdue. Rent is due in 2 days.", "task", task, t, false),
            n("b", "Bike insurance expires in 7 days", "Renew it before 25 Dec.", "renewal", "x", Dates.addDays(t, -1), false),
            n("c", "Netflix renews tomorrow", "649 will be charged on 19 Dec.", "subscription", "y", Dates.addDays(t, -2), false),
            n("d", "Download a backup", "It has been 28 days since your last backup.", "backup", "backup:2026-12", Dates.addDays(t, -6), true),
            n("e", "Pay electricity bill", "Due 10 Dec", "task", task, Dates.addDays(t, -8), true),
        ))
    }

    private fun shoot(name: String, state: State, devices: List<Device> = DEVICES, content: @Composable () -> Unit) { for (d in devices) Harness.shoot(d, name) { Host(state, content) } }

    @Test fun settingsHome() = shoot("settings_home", data) { SettingsScreen(null) }
    @Test fun settingsNotifications() = shoot("settings_notifications", data) { SettingsScreen("notifications") }
    @Test fun settingsNews() = shoot("settings_news", data) { SettingsScreen("about:What's new") }
    @Test fun settingsGuide() = shoot("settings_guide", data) { SettingsScreen("guide") }
    @Test fun settingsPlanning() = shoot("settings_planning", data) { SettingsScreen("planning") }
    @Test fun settingsAreas() = shoot("settings_areas", data) { SettingsScreen("areas") }
    @Test fun settingsCategories() = shoot("settings_categories", data) { SettingsScreen("categories") }
    @Test fun settingsTemplates() = shoot("settings_templates", data) { SettingsScreen("templates") }
    @Test fun settingsGeneral() = shoot("settings_general", data) { SettingsScreen("general") }
    @Test fun settingsCurrency() = shoot("settings_currency", data) { SettingsScreen("currency") }
    @Test fun settingsCurrencyOwn() = shoot("settings_currency_own", data.copy(settings = data.settings.copy(currency = "SEK", moneySign = "code", moneyDecimals = "always")), listOf(Device.GALAXY_360, Device.SMALL_320)) { SettingsScreen("currency") }
    @Test fun currencyList() = shoot("settings_currency_list", data) { page { com.lifora.app.ui.settings.CurrencyList("INR", {}) } }
    @Test fun currencySearch() = shoot("settings_currency_search", data, listOf(Device.GALAXY_360)) { page { com.lifora.app.ui.settings.CurrencyList("INR", {}, "dollar") } }
    @Test fun settingsBackup() = shoot("settings_backup", data) { SettingsScreen("backup:2026-12") }

    @Test fun pdfModal() = shoot("settings_pdf_modal", data) { SettingsScreen(null); PdfModal({}) }
    @Test fun pdfModalTasks() = shoot("settings_pdf_modal_tasks", data, listOf(Device.GALAXY_360)) { SettingsScreen(null); PdfModal({}, "tasks") }
    @Test fun excelModal() = shoot("settings_excel_modal", data) { SettingsScreen(null); ExcelModal({}) }
    @Test fun excelModalCustom() = shoot("settings_excel_modal_custom", data, listOf(Device.GALAXY_360, Device.SMALL_320)) { SettingsScreen(null); ExcelModal({}, "custom") }
    @Test fun restoreConfirm() = shoot("settings_restore_confirm", data) {
        SettingsScreen("backup")
        AskReplica("Restore this backup?", "All current data in your account is replaced with the data in the file.", "Replace my data")
    }
    @Test fun restoreError() = shoot("settings_restore_error", data, listOf(Device.GALAXY_360)) {
        SettingsScreen("backup")
        AskReplica("This file cannot be restored", "This file is not a Lifora backup.", "OK", danger = false)
    }
    @Test fun eraseConfirm() = shoot("settings_erase_confirm", data, listOf(Device.GALAXY_360)) {
        SettingsScreen("backup")
        AskReplica("Erase all data?", "Everything in your account is erased, on every device. This cannot be undone. Download a backup first if you may need it.", "Erase everything")
    }

    private val page: @Composable (@Composable () -> Unit) -> Unit = { c -> Box(Modifier.fillMaxSize().statusBarsPadding().padding(Space.lg)) { Column(Modifier.widthIn(max = 760.dp)) { c() } } }
    @Test fun templateEditor() = shoot("settings_template_editor", data) { TemplateForm(Templates.STARTER_TEMPLATES[0], {}) }
    @Test fun templateNew() = shoot("settings_template_new", data) { TemplateForm(null, {}) }
    @Test fun areaEditor() = shoot("settings_area_editor", data) { page { AreaSettings() } }

    @Test fun notificationsEmpty() = shoot("notifications_empty", empty) { NotificationsScreen(null) }
    @Test fun notificationsData() = shoot("notifications_data", notes) { NotificationsScreen(null) }

    private fun guide(step: Int, s: State = empty) = s.copy(settings = s.settings.copy(guideStep = step, guideDone = false))
    @Test fun guide0() = shoot("guide_0", guide(0)) { Box(Modifier.fillMaxSize()) { SettingsScreen(null); GuideSheet({}) } }
    /** The currency that was picked for the person's country, with the longest text. */
    @Test fun guide0Currency() {
        val phone = ApplicationProvider.getApplicationContext<android.content.Context>().getSystemService(android.content.Context.TELEPHONY_SERVICE) as android.telephony.TelephonyManager
        org.robolectric.Shadows.shadowOf(phone).setSimCountryIso("in")
        shoot("guide_0_currency", guide(0), listOf(Device.GALAXY_360, Device.SMALL_320)) { GuideSheet({}) }
    }
    @Test fun guide0Data() = shoot("guide_0_data", guide(0, data), listOf(Device.GALAXY_360)) { Box(Modifier.fillMaxSize()) { GuideSheet({}) } }
    @Test fun guide1() = shoot("guide_1", guide(1).let { it.copy(settings = it.settings.copy(areas = listOf("tasks", "money"))) }) { GuideSheet({}) }
    @Test fun guide2() = shoot("guide_2", guide(2)) { GuideSheet({}) }
    @Test fun guide3() = shoot("guide_3", guide(3)) { GuideSheet({}) }
}
