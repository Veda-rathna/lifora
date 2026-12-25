package com.lifora.app.notify

import android.content.Context
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.Focus
import com.lifora.app.model.Settings
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl

/** The timer's pill over other apps: only for those who want it, with Android's permission, and only while Lifora is not in front. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FocusOverTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val settings = Settings()
    private val running = Focus.start(Focus.fresh(Focus.newTimer(settings), settings))
    private val app = ProcessLifecycleOwner.get().lifecycle as LifecycleRegistry

    private fun pills(): Int {
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val wm = ctx.getSystemService(WindowManager::class.java)
        return (org.robolectric.shadow.api.Shadow.extract<ShadowWindowManagerImpl>(wm)).views.size
    }

    /** A test before this one may have left the app in front, and the app itself, where nobody is signed in, takes the pill away from the background. */
    @Before fun away() {
        NotifyRuntime.stop()
        if (app.currentState.isAtLeast(Lifecycle.State.STARTED)) app.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    }
    @After fun gone() { FocusOver.set(ctx, false); FocusOver.sync(ctx, null, null, null) }

    @Test fun onlyWhenWantedAllowedAndLiforaIsNotInFront() {
        ShadowSettings.setCanDrawOverlays(true)
        assertFalse("off at first", FocusOver.wanted(ctx))
        FocusOver.sync(ctx, running, settings, "Slab check"); assertEquals("not wanted", 0, pills())
        FocusOver.set(ctx, true); assertEquals("over other apps", 1, pills())
        FocusOver.sync(ctx, Focus.pause(running), settings, null); assertEquals("still one", 1, pills())
        app.handleLifecycleEvent(Lifecycle.Event.ON_START); assertEquals("Lifora is in front", 0, pills())
        app.handleLifecycleEvent(Lifecycle.Event.ON_STOP); assertEquals("left again", 1, pills())
        FocusOver.sync(ctx, Focus.fresh(running, settings), settings, null); assertEquals("ended", 0, pills())
        ShadowSettings.setCanDrawOverlays(false)
        FocusOver.sync(ctx, running, settings, null); assertEquals("Android does not allow it", 0, pills())
    }

    @Test fun offeredOnce() {
        val prefs = com.lifora.app.ui.shell.UiPrefs(ctx); prefs.set("lifora.focus.over.asked", null)
        assertEquals("not asked yet", true, FocusOver.unasked(ctx))
        FocusOver.answered(ctx); assertFalse("said not now", FocusOver.unasked(ctx)); assertFalse(FocusOver.wanted(ctx))
        prefs.set("lifora.focus.over.asked", null); FocusOver.set(ctx, false); assertFalse("answered in Settings", FocusOver.unasked(ctx))
    }
}
