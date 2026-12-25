package com.lifora.app.notify

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.lifora.app.domain.Focus
import com.lifora.app.ui.shell.FOCUS_CARD
import com.lifora.app.ui.shell.FocusCard
import com.lifora.app.ui.shell.FocusDo
import com.lifora.app.ui.shell.FocusFace
import com.lifora.app.ui.shell.FocusPill
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.glass
import com.lifora.app.widget.FocusRemote
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import com.lifora.app.model.Settings as LiforaSettings

/**
 * The timer's pill over other apps, at the top in the middle under the camera. Android wants "Display over other apps" for it, which the person gives on Android's own page:
 * Lifora offers it once, when a timer is started ([NotifyHooks]), and Settings > General has the switch. It is there while the timer is in use and Lifora is not in front. A tap opens the card, a tap elsewhere
 * closes it, a finger moves it. Android keeps an app that shows such a window awake, so no service is needed. Main thread only.
 */
object FocusOver {
    private const val ON = "lifora.focus.over"
    private const val ASKED = "lifora.focus.over.asked"
    private const val AT = "lifora.focus.over.at"

    private class Shown(val timer: Focus.Timer, val settings: LiforaSettings, val task: String?)

    private var shown by mutableStateOf<Shown?>(null)
    private var window: Window? = null
    private var front = false
    private var hidden = false
    private var watcher: DefaultLifecycleObserver? = null

    fun wanted(ctx: Context) = UiPrefs(ctx).get(ON) != null
    fun allowed(ctx: Context) = Settings.canDrawOverlays(ctx)
    fun set(ctx: Context, on: Boolean) { UiPrefs(ctx).set(ON, if (on) "1" else null); answered(ctx); refresh(ctx) }

    /** The person has not said yet whether they want it. */
    fun unasked(ctx: Context) = !wanted(ctx) && UiPrefs(ctx).get(ASKED) == null
    fun answered(ctx: Context) = UiPrefs(ctx).set(ASKED, "1")

    /** Android's page with the switch for Lifora. */
    fun askAndroid(ctx: Context) {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Once, at the start of the process: it goes when Lifora comes to the front and is back when Lifora is left. */
    fun start(ctx: Context) {
        val app = ProcessLifecycleOwner.get().lifecycle
        // one process of tests starts Lifora many times: the ones before must not answer for this one
        watcher?.let(app::removeObserver)
        front = false; hidden = false
        watcher = object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { front = true; hidden = false; refresh(ctx) }
            override fun onStop(owner: LifecycleOwner) { front = false; refresh(ctx) }
        }.also(app::addObserver)
    }

    /** Shows [t], null when the timer is not in use. Call whenever the timer changes. */
    fun sync(ctx: Context, t: Focus.Timer?, settings: LiforaSettings?, task: String?) {
        shown = if (t != null && settings != null && t.active) Shown(t, settings, task) else null
        refresh(ctx)
    }

    private fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        if (shown == null || front || hidden || !wanted(app) || !allowed(app)) { window?.close(); window = null } else if (window == null) window = Window.open(app)
    }

    private fun hide(ctx: Context) { hidden = true; refresh(ctx) }

    /** The window with what a page of Compose needs around it. */
    private class Window(private val ctx: Context) : SavedStateRegistryOwner {
        private val life = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = life
        override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
        private val wm = ctx.getSystemService(WindowManager::class.java)
        private var open by mutableStateOf(false)
        private val view = ComposeView(ctx)
        private val place = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // the keyboard and every touch beside it stay with the app in front
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; title = "Focus timer" }

        private fun begin() {
            saved.performRestore(null)
            val (x, y) = UiPrefs(ctx).get(AT)?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 } ?: listOf(0, (4 * ctx.resources.displayMetrics.density).roundToInt())
            place.x = x; place.y = y
            view.setViewTreeLifecycleOwner(this); view.setViewTreeSavedStateRegistryOwner(this)
            view.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) open = false; false }
            view.setContent { LiforaTheme(clear = true) { Content() } }
            wm.addView(view, place)
            life.currentState = Lifecycle.State.RESUMED
        }

        @androidx.compose.runtime.Composable
        private fun Content() {
            val s = shown ?: return
            var now by androidx.compose.runtime.remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(s) { while (true) { now = System.currentTimeMillis(); if (!s.timer.running) break; delay(1000) } }
            val face = FocusFace.of(s.timer, s.settings, s.task, now)
            Box(Modifier.pointerInput(Unit) { detectDragGestures(onDragEnd = ::keep, onDragCancel = ::keep) { change, by -> change.consume(); move(by.x, by.y) } }.glass(Lc, Corners.Window, Lc.glassBar)) {
                if (open) FocusCard(face, FocusDo({ FocusRemote.toggle(ctx) }, { FocusRemote.end(ctx) }, { open = false; ctx.startActivity(Notifier.openIntent(ctx, FocusAlarm.URL)) }, { hide(ctx) }, { open = false }), Modifier.width(320.dp).height(FOCUS_CARD), "Hide the timer")
                else FocusPill(face) { open = true }
            }
        }

        private fun move(dx: Float, dy: Float) {
            val m = ctx.resources.displayMetrics
            val side = ((m.widthPixels - view.width) / 2).coerceAtLeast(0)
            place.x = (place.x + dx.roundToInt()).coerceIn(-side, side)
            place.y = (place.y + dy.roundToInt()).coerceIn(0, (m.heightPixels - view.height).coerceAtLeast(0))
            runCatching { wm.updateViewLayout(view, place) }
        }

        private fun keep() = UiPrefs(ctx).set(AT, "${place.x},${place.y}")

        fun close() { life.currentState = Lifecycle.State.DESTROYED; runCatching { wm.removeViewImmediate(view) } }

        companion object {
            /** Null when Android refuses it, for example because the permission went a moment ago. */
            fun open(ctx: Context): Window? = Window(ctx).let { w -> runCatching { w.begin(); w }.getOrNull() }
        }
    }
}
