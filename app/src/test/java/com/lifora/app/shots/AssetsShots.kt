package com.lifora.app.shots

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Sample
import com.lifora.app.domain.StateRules
import com.lifora.app.model.Renewal
import com.lifora.app.model.State
import com.lifora.app.ui.add.AssetForm
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.assets.AssetsScreen
import com.lifora.app.ui.assets.ReadingModal
import com.lifora.app.ui.assets.RecordServiceModal
import com.lifora.app.ui.assets.RenewDialog
import com.lifora.app.ui.assets.RenewalForm
import com.lifora.app.ui.assets.ScheduleForm
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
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

private val DEVICES = listOf(Device.GALAXY_360, Device.SMALL_320, Device.FONT_LARGE_360, Device.TABLET_800, Device.LAND_851)

@Composable
private fun Host(state: State, content: @Composable () -> Unit) {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val app = remember { AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
    CompositionLocalProvider(LocalApp provides app, LocalInlineSheets provides true) { content() }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AssetsShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private val empty get() = StateRules.emptyState()
    private val sample: State by lazy {
        val s = Sample.sampleState()
        val t = Dates.today()
        val bike = s.assets.first { it.name == "Splendor bike" }.id
        val extra = listOf(
            Renewal(id = "r-exp", title = "Swift PUC", kind = "puc", assetId = s.assets.first { it.name == "Swift car" }.id, provider = "Kumar Auto", expires = Dates.addDays(t, -9), cost = 120.0, reminders = listOf(7, 1), every = 6, unit = "month", createdAt = t),
            Renewal(id = "r-soon", title = "Splendor extended warranty", kind = "warranty", assetId = bike, expires = Dates.addDays(t, 12), reminders = listOf(30, 7, 1), createdAt = t),
            Renewal(id = "r-today", title = "Trade licence renewal for the shop on Cross Cut Road", kind = "document", provider = "City corporation office", expires = Dates.addDays(t, 40), cost = 3500.0, reminders = listOf(30, 7, 1), createdAt = t),
        )
        s.copy(renewals = extra + s.renewals)
    }
    private val bikeId by lazy { sample.assets.first { it.name == "Splendor bike" }.id }
    private val roId by lazy { sample.assets.first { it.name == "Kitchen RO purifier" }.id }

    private fun shoot(name: String, state: State, content: @Composable () -> Unit) { for (d in DEVICES) Harness.shoot(d, name) { Host(state, content) } }

    @Test fun assetsEmpty() = shoot("assets_assets_empty", empty) { AssetsScreen(null) }
    @Test fun assetsData() = shoot("assets_assets_data", sample) { AssetsScreen(null) }
    @Test fun renewalsEmpty() = shoot("assets_renewals_empty", empty) { AssetsScreen(null, initialTab = "renewals") }
    @Test fun renewalsData() = shoot("assets_renewals_data", sample) { AssetsScreen(null, initialTab = "renewals") }
    @Test fun renewalsFocus() = shoot("assets_renewals_focus", sample) { AssetsScreen("r-soon") }
    @Test fun detailBike() = shoot("assets_detail_bike", sample) { AssetsScreen(bikeId) }
    @Test fun detailNoMeter() = shoot("assets_detail_ro", sample) { AssetsScreen(roId) }
    @Test fun detailBare() {
        val a = com.lifora.app.model.Asset(id = "bare", name = "Old laptop", type = "electronics", createdAt = "2026-01-01")
        shoot("assets_detail_empty", empty.copy(assets = listOf(a))) { AssetsScreen("bare") }
    }
    @Test fun shell() { for (d in DEVICES) Harness.shootApp(d, "assets_app", sample, "assets") }

    @Test fun readingModal() = shoot("assets_reading", sample) { ReadingModal(sample.assets.first { it.id == bikeId }) {} }
    @Test fun scheduleNew() = shoot("assets_schedule_new", sample) { ScheduleForm(bikeId, null) {} }
    @Test fun scheduleNewNoMeter() = shoot("assets_schedule_new_nometer", sample) { ScheduleForm(roId, null) {} }
    @Test fun scheduleEdit() = shoot("assets_schedule_edit", sample) { ScheduleForm(bikeId, sample.schedules.first { it.assetId == bikeId }) {} }
    @Test fun recordService() = shoot("assets_record", sample) { RecordServiceModal(sample.schedules.first { it.assetId == bikeId }.id) {} }
    @Test fun renewalNew() = shoot("assets_renewal_new", sample) { RenewalForm(null, {}) }
    @Test fun renewalEdit() = shoot("assets_renewal_edit", sample) { RenewalForm(sample.renewals.first { it.id == "r-today" }, {}) }
    @Test fun renewDialog() = shoot("assets_renew", sample) { RenewDialog(sample.renewals.first { it.title == "Splendor bike insurance" }) {} }
    @Test fun assetNew() = shoot("assets_asset_new", sample) { AssetForm(null, {}) }
}
