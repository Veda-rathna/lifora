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

/** Intent to what-to-open: shortcuts, links, the website's links, the "lifora.open" extra and the Google returns. */
@RunWith(RobolectricTestRunner::class)
class LaunchIntentTest {
    private fun view(url: String) = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    private val host = "remember-life-app.vercel.app"

    @Test fun `launcher shortcuts`() {
        assertEquals(LaunchRequest(action = "expense"), view("lifora://open?action=expense&source=shortcut").toLaunchRequest(host))
        assertEquals(LaunchRequest(action = "task"), view("lifora://open?action=task&source=shortcut").toLaunchRequest(host))
        assertEquals(LaunchRequest(action = "quick", voice = true), view("lifora://open?action=quick&voice=1&source=shortcut").toLaunchRequest(host))
        assertEquals(LaunchRequest(view = "today"), view("lifora://open?view=today&source=shortcut").toLaunchRequest(host))
        assertEquals(LaunchRequest(tab = "track", focus = "timer"), view("lifora://open?tab=track&focus=timer").toLaunchRequest(host))
        assertEquals(LaunchRequest(tab = "calendar"), view("lifora://open?tab=calendar").toLaunchRequest(host))
    }

    @Test fun `every shortcut in shortcuts xml is understood`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val xml = ctx.resources.getXml(ctx.resources.getIdentifier("shortcuts", "xml", ctx.packageName))
        var n = 0
        while (xml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (xml.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && xml.name == "intent") {
                val data = xml.getAttributeValue("http://schemas.android.com/apk/res/android", "data")
                assertEquals(data, false, view(data).toLaunchRequest(host) == null)
                n++
            }
        }
        assertEquals(6, n)
    }

    @Test fun `the website's own links`() {
        assertEquals(LaunchRequest(action = "expense"), view("https://$host/?action=expense&source=shortcut").toLaunchRequest(host))
        assertEquals(LaunchRequest(tab = "settings", google = "connected"), view("https://$host/?tab=settings&google=connected").toLaunchRequest(host))
        assertNull(view("https://example.com/?action=expense").toLaunchRequest(host))
        assertNull(view("https://$host/").toLaunchRequest(host))
    }

    @Test fun `the lifora_open extra from notifications`() {
        assertEquals(LaunchRequest(tab = "tasks", focus = "abc"), Intent().putExtra(EXTRA_OPEN, "tab=tasks&focus=abc").toLaunchRequest(host))
        assertEquals(LaunchRequest(tab = "tasks", focus = "abc"), Intent(Intent.ACTION_MAIN).putExtra("lifora.open", "/?tab=tasks&focus=abc").toLaunchRequest(host))
        assertNull(Intent(Intent.ACTION_MAIN).toLaunchRequest(host))
        assertNull(Intent().putExtra(EXTRA_OPEN, "garbage").toLaunchRequest(host))
    }

    @Test fun `reopening from recent apps does not open the old link again`() {
        val old = Intent(Intent.ACTION_MAIN).putExtra(EXTRA_OPEN, "/?view=today").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertNull(old.toLaunchRequest(host))
        assertNull(view("lifora://open?action=expense").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY).toLaunchRequest(host))
    }

    @Test fun `google returns`() {
        assertEquals(LaunchRequest(tab = "settings", google = "cancelled"), view("lifora://google?result=cancelled").toLaunchRequest(host))
        assertEquals("c1", view("lifora://auth?code=c1").toLaunchRequest(host)!!.signInCode)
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

        inbox.postIntent(view("lifora://auth?code=zzz"))
        assertEquals("zzz", inbox.signIn.value!!.signInCode); assertNull(inbox.pending.value)
    }
}
