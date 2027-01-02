package com.lifora.app.tile

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.data.Session
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Launch
import com.lifora.app.domain.LaunchRequest
import com.lifora.app.model.Settings
import com.lifora.app.session
import com.lifora.app.toLaunchRequest
import com.lifora.app.ui.shell.FocusStore
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.widget.FocusRemote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneOffset

/** The buttons for the phone's Quick Settings. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class TilesTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Before fun closed() { FocusRemote.live = null }

    private fun signedIn(): Session.Auth.SignedIn { ctx.session.startOnPhone(); return ctx.session.auth.value as Session.Auth.SignedIn }
    private fun opened() = generateSequence { shadowOf(ctx).nextStartedActivity }.map { "${it.component!!.className.substringAfterLast('.')} ${it.data!!.encodedQuery}" }.toList()

    @Test fun `every button is one the phone can list, and only the phone may use it`() {
        val listed = ctx.packageManager.queryIntentServices(Intent(TileService.ACTION_QS_TILE).setPackage(ctx.packageName), PackageManager.GET_META_DATA).map { it.serviceInfo }
        // the one for an expense is declared by the app Money alone
        assertEquals((TileKind.entries - TileKind.EXPENSE).map { it.service.name }.toSet(), listed.map { it.name }.toSet())
        for (s in listed) {
            val k = TileKind.entries.first { it.service.name == s.name }
            assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", s.permission)
            assertEquals(k.label to k.icon, s.labelRes to s.icon)
        }
    }

    @Config(sdk = [28]) // Robolectric's panel only knows how Android before 14 opens things
    @Test fun `a tap opens the form over the other app, or the page`() {
        signedIn()
        for (k in TileKind.entries - TileKind.FOCUS) {
            val tile = Robolectric.buildService(k.service).create().get()
            tile.onStartListening()
            assertEquals(Tile.STATE_INACTIVE, tile.qsTile.state)
            tile.onClick()
            assertEquals(listOf((if (k == TileKind.TODAY) "MainActivity " else "WidgetAddActivity ") + k.link), opened())
            assertFalse(k.name, Launch.fromQuery(k.link)!!.isEmpty)
        }
    }

    @Test fun `the timer starts and pauses without opening anything`() {
        val a = signedIn()
        fun timer() = FocusStore.load(UiPrefs(ctx), a.user.id, Settings())
        val tile = Robolectric.buildService(FocusTile::class.java).create().get()
        tile.onStartListening()
        assertEquals(Tile.STATE_INACTIVE, tile.qsTile.state)
        tile.onClick()
        assertTrue(timer().running)
        assertEquals(Tile.STATE_ACTIVE, tile.qsTile.state)
        // paused in the notification while the panel is open
        FocusRemote.toggle(ctx)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1100))
        assertFalse(timer().running)
        assertEquals(Tile.STATE_INACTIVE, tile.qsTile.state)
        tile.onStopListening()
        assertEquals(emptyList<String>(), opened())
    }

    @Config(sdk = [28]) // Robolectric's panel only knows how Android before 14 opens things
    @Test fun `with no data on the phone yet the timer's button opens Lifora`() {
        val tile = Robolectric.buildService(FocusTile::class.java).create().get()
        tile.onStartListening(); tile.onClick(); tile.onStopListening()
        assertEquals(listOf("MainActivity tab=track&focus=timer"), opened())
    }

    @Test fun `what the timer's button says`() {
        val s = Settings()
        val now = 1_800_000_000_000L // 8:00 AM
        fun says(t: Focus.Timer) = FocusTile.line(t, s, now, ZoneOffset.UTC)
        val new = Focus.newTimer(s)
        val on = Focus.start(new, now)
        assertEquals("Start 25 min", says(new))
        assertEquals("Until 8:25 AM", says(on).replace("am", "AM"))
        assertEquals("Paused", says(Focus.pause(on, now)))
        assertEquals("Break until 8:25 AM", says(on.copy(mode = Focus.SHORT)).replace("am", "AM"))
        assertEquals("Start break", says(new.copy(mode = Focus.SHORT)))
        assertEquals("Running", says(on.copy(kind = Focus.FLOW)))
    }

    @Test fun `touching and holding a button opens its page`() {
        fun held(c: Class<*>?) = Intent(TileService.ACTION_QS_TILE_PREFERENCES).apply { c?.let { putExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName(ctx, it)) } }.toLaunchRequest()
        assertEquals(LaunchRequest(tab = "track", focus = "timer"), held(FocusTile::class.java))
        assertEquals(LaunchRequest(tab = "money"), held(ExpenseTile::class.java))
        assertNull(held(null))
        assertEquals("com.lifora.app.MainActivity", ctx.packageManager.queryIntentActivities(Intent(TileService.ACTION_QS_TILE_PREFERENCES).setPackage(ctx.packageName).addCategory(Intent.CATEGORY_DEFAULT), 0).single().activityInfo.name)
    }
}
