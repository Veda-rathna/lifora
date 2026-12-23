package com.lifora.app

import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.LaunchRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Intent to what-to-open: shortcuts, links and the "lifora.open" extra. */
@RunWith(RobolectricTestRunner::class)
class LaunchIntentTest {
    private fun view(url: String) = Intent(Intent.ACTION_VIEW, Uri.parse(url))

    @Test fun `launcher shortcuts`() {
        assertEquals(LaunchRequest(action = "expense"), view("lifora://open?action=expense&source=shortcut").toLaunchRequest())
        assertEquals(LaunchRequest(action = "task"), view("lifora://open?action=task&source=shortcut").toLaunchRequest())
        assertEquals(LaunchRequest(action = "quick", voice = true), view("lifora://open?action=quick&voice=1&source=shortcut").toLaunchRequest())
        assertEquals(LaunchRequest(view = "today"), view("lifora://open?view=today&source=shortcut").toLaunchRequest())
        assertEquals(LaunchRequest(tab = "track", focus = "timer"), view("lifora://open?tab=track&focus=timer").toLaunchRequest())
        assertEquals(LaunchRequest(tab = "calendar"), view("lifora://open?tab=calendar").toLaunchRequest())
    }

    @Test fun `every shortcut in shortcuts xml is understood`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val xml = ctx.resources.getXml(ctx.resources.getIdentifier("shortcuts", "xml", ctx.packageName))
        var n = 0
        while (xml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (xml.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && xml.name == "intent") {
                val data = xml.getAttributeValue("http://schemas.android.com/apk/res/android", "data")
                assertEquals(data, false, view(data).toLaunchRequest() == null)
                n++
            }
        }
        assertEquals(6, n)
    }

    @Test fun `the website's links are not the app's`() {
        assertNull(view("https://remember-life-app.vercel.app/?action=expense").toLaunchRequest())
        assertNull(view("https://example.com/?action=expense").toLaunchRequest())
    }

    @Test fun `the lifora_open extra from notifications`() {
        assertEquals(LaunchRequest(tab = "tasks", focus = "abc"), Intent().putExtra(EXTRA_OPEN, "tab=tasks&focus=abc").toLaunchRequest())
        assertEquals(LaunchRequest(tab = "tasks", focus = "abc"), Intent(Intent.ACTION_MAIN).putExtra("lifora.open", "/?tab=tasks&focus=abc").toLaunchRequest())
        assertNull(Intent(Intent.ACTION_MAIN).toLaunchRequest())
        assertNull(Intent().putExtra(EXTRA_OPEN, "garbage").toLaunchRequest())
    }

    @Test fun `reopening from recent apps does not open the old link again`() {
        val old = Intent(Intent.ACTION_MAIN).putExtra(EXTRA_OPEN, "/?view=today").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertNull(old.toLaunchRequest())
        assertNull(view("lifora://open?action=expense").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY).toLaunchRequest())
    }

    @Test fun `a link waits in the inbox, survives a restart and is used once`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ctx.getSharedPreferences("lifora.launch", 0).edit().clear().commit()
        val inbox = LaunchInbox(ctx)
        inbox.postIntent(view("lifora://open?action=task"))
        assertEquals(LaunchRequest(action = "task"), inbox.pending.value)
        assertEquals(LaunchRequest(action = "task"), LaunchInbox(ctx).pending.value) // parked while signed out, replayed after
        inbox.clearPending()
        assertNull(inbox.pending.value); assertNull(LaunchInbox(ctx).pending.value)

    }
}
