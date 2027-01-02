package com.lifora.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.MainActivity
import com.lifora.app.R
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Sample
import com.lifora.app.widget.WidgetReceiver.Companion.putAct
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Widgets handed to Android itself, on an old and a new version (lists travel differently before Android 12). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class WidgetPlacedTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test fun `every widget can be placed, signed in and signed out`() {
        val mgr = AppWidgetManager.getInstance(ctx)
        val st = Sample.sampleState()
        val input = WidgetInput(st, Focus.newTimer(st.settings))
        for (k in WidgetKind.entries) for (i in listOf(input, null)) {
            if (k == WidgetKind.SHORTCUTS && i != null) continue // buttons only, no title
            val id = shadowOf(mgr).createWidget(k.provider, R.layout.w_loading)
            WidgetViews.update(ctx, mgr, k, id, i, WidgetOptions(look = "clear", text = "large"))
            val text = shadowOf(mgr).getViewFor(id).findViewById<TextView>(R.id.w_title)?.text.toString()
            if (i == null) assertEquals(k.name, "Open Lifora to start", text) else assertNotEquals(k.name, "Open Lifora to sign in", text)
        }
    }

    @Test fun `saving the options keeps them and answers OK, closing does not`() {
        val mgr = AppWidgetManager.getInstance(ctx)
        val id = shadowOf(mgr).createWidget(TodayWidget::class.java, R.layout.w_loading)
        // Robolectric knows a widget's provider only when it is told
        val info = android.appwidget.AppWidgetProviderInfo().apply { provider = android.content.ComponentName(ctx, TodayWidget::class.java) }
        shadowOf(mgr).addBoundWidget(id, info)
        val page = Robolectric.buildActivity(WidgetOptionsActivity::class.java, WidgetOptionsActivity.open(ctx, id)).setup().get()
        assertFalse(page.isFinishing); assertEquals(android.app.Activity.RESULT_CANCELED, shadowOf(page).resultCode)
        page.save(id, WidgetOptions(tasks = "inbox"))
        assertEquals(android.app.Activity.RESULT_OK, shadowOf(page).resultCode); assertTrue(page.isFinishing)
        assertEquals(id, shadowOf(page).resultIntent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
        assertEquals("inbox", WidgetOptionStore.load(ctx, id).tasks)
        val stray = Robolectric.buildActivity(WidgetOptionsActivity::class.java, WidgetOptionsActivity.open(ctx, 999)).create().get()
        assertTrue("a number that is no widget of ours", stray.isFinishing)
    }

    @Test fun `every widget is declared for the picker`() {
        val placed = AppWidgetManager.getInstance(ctx)
        val declared = ctx.packageManager.queryBroadcastReceivers(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(ctx.packageName), 0).map { it.activityInfo.name }.toSet()
        assertNotNull(placed); assertEquals(WidgetKind.here.map { it.provider.name }.toSet(), declared)
        assertTrue("those of money are in the app Money", WidgetKind.MONEY !in WidgetKind.here && WidgetKind.MONEY in com.lifora.app.inMoney { WidgetKind.here })
    }

    @Test fun `a tap on a row opens the app, a tap on its tick does not`() {
        val open = Robolectric.buildActivity(WidgetClickActivity::class.java, Intent().putExtra(WidgetClickActivity.LINK, "tab=money&focus=bills")).create().get()
        val started = shadowOf(open).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component!!.className); assertEquals("lifora://open?tab=money&focus=bills", started.dataString); assertTrue(open.isFinishing)

        val act = Act(Act.TASK, "t1", "2026-12-18")
        val tick = Robolectric.buildActivity(WidgetClickActivity::class.java, Intent().putAct(act)).create().get()
        assertNull(shadowOf(tick).nextStartedActivity); assertTrue(tick.isFinishing)
        val sent = shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).broadcastIntents.last { it.action == WidgetReceiver.TICK }
        assertEquals(act, WidgetReceiver.read(sent))
    }
}
