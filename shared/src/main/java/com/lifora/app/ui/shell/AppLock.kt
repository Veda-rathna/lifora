package com.lifora.app.ui.shell

import com.lifora.app.domain.APP
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lifora.app.data.Session
import com.lifora.app.platform.FULL_DIALOG
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.leaveApp
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.components.ambient
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaLogo
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.flow.first

/**
 * The lock of the whole app, kept for this device only. It covers the pages; it does not encrypt the data.
 * A phone calls [left] and [back] when Lifora goes behind other apps and returns. A computer, where a window stays open all day, calls [used] and [look]
 * instead and [left] when its window is closed or minimised. Where the hidden things are shown is [hiddenAt].
 */
object AppLock {
    var on by mutableStateOf(false)
        private set
    /** Minutes without Lifora before it locks; 0 = at once. */
    var after by mutableIntStateOf(0)
        private set
    var locked by mutableStateOf(false)
        private set
    /** The page that shows the hidden tasks or habits now. Closes when the person leaves the page or the app. */
    var hiddenAt by mutableStateOf<HiddenAt?>(null)
    val hiddenOpen: Boolean get() = hiddenAt != null
    /** Goes up each time the lock page should ask by itself, so that saying no is not followed by the same question again. */
    var asks by mutableIntStateOf(0)
        private set

    /** When Lifora was left or last used; 0 = it is in front. */
    private var since = 0L
    private var errand = false
    /** Lifora was left for an errand. */
    private var trip = false

    private const val ON = "lock.on"
    private const val AFTER = "lock.after"
    /** A trip to pick a file or an account may take this long without a lock. */
    private const val ERRAND_MIN = 5

    /** At the start of the app: closed, it is always locked. */
    fun load(prefs: UiPrefs) {
        on = prefs.get(ON) == "1"; after = prefs.get(AFTER)?.toIntOrNull() ?: 0
        hiddenAt = null; errand = false; trip = false; since = 0L; locked = false
        if (on) lock()
    }

    fun set(prefs: UiPrefs, on: Boolean) { this.on = on; prefs.set(ON, if (on) "1" else null) }
    fun setAfter(prefs: UiPrefs, min: Int) { after = min; prefs.set(AFTER, "$min") }
    /** Signed out: the next person starts without a lock. */
    fun clear(prefs: UiPrefs) { set(prefs, false); prefs.set(AFTER, null); load(prefs) }

    fun lock() { locked = true; hiddenAt = null; asks++ }
    fun open() { locked = false; since = 0L; errand = false }

    /** Lifora itself opens a page of the phone (files, Google, the fingerprint): coming back from it is not coming back to Lifora. */
    fun errand() { errand = true }
    /** The question was answered, perhaps without leaving at all. */
    fun errandOver() { errand = false }

    fun left(now: Long = System.currentTimeMillis()) {
        since = now; trip = errand; errand = false
        if (trip) return
        hiddenAt = null
        if (on && (after == 0 || locked)) lock()
    }

    fun back(now: Long = System.currentTimeMillis()) {
        val was = since; val min = if (trip) maxOf(after, ERRAND_MIN) else after
        since = 0L; trip = false
        if (was != 0L) check(now, was, min)
    }

    /** A key or the mouse was used in the window. */
    fun used(now: Long = System.currentTimeMillis()) { if (!locked) { look(now); if (!locked) since = now } }

    /** Locks once nothing was done for long enough. */
    fun look(now: Long = System.currentTimeMillis()) { if (after > 0 && since != 0L) check(now, since, after) }

    // a clock that was set back must not keep it open
    private fun check(now: Long, was: Long, min: Int) { if (on && !locked && (now < was || now - was >= min * 60_000L)) lock() }

    /** Goes on once Lifora is open: a link, a notification or a shortcut waits for it. */
    suspend fun awaitOpen() { snapshotFlow { locked }.first { !it } }
}

/** The three pages that can show hidden things: Tasks its tasks, Habits its habits, Settings all of them. */
enum class HiddenAt(val what: String) { TASKS("Hidden tasks"), HABITS("Hidden habits"), SETTINGS("Hidden tasks and habits") }

/** What asks this device's owner to show who they are; made by rememberUnlock of each app. */
interface DeviceUnlock {
    /** There is something to ask with: a screen lock on a phone, a PIN or the system's own way on a computer. */
    val ready: Boolean
    /** Helps to set that up when it is missing. True when it is there. */
    suspend fun prepare(): Boolean
    /** [why] is the title of the question. */
    suspend fun ask(why: String): Boolean
}

/**
 * The app behind its lock. A phone draws nothing of it before the first unlock; a computer starts it under the cover, because reminders and saving go on
 * while nobody is there. Later the cover goes over it, also over what is open there, and everything is as it was afterwards.
 */
@Composable
fun LockGate(session: Session, content: @Composable () -> Unit) {
    var started by remember { mutableStateOf(IS_COMPUTER || !AppLock.locked) }
    if (!AppLock.locked) started = true
    if (!started) return LockPage(session)
    val leave = platformContext.let { ctx -> { leaveApp(ctx) } }
    Box(Modifier.fillMaxSize()) {
        content()
        if (AppLock.locked) {
            // pop-ups are windows of their own, so the page is one as well; this lies under it for the moment until it is there
            Box(Modifier.fillMaxSize().background(Lc.bg).clickable(remember { MutableInteractionSource() }, null) {})
            Dialog(leave, FULL_DIALOG) { com.lifora.app.ui.theme.SameSize { LockPage(session) } }
        }
    }
}

/** Says that Lifora is locked; [LockKeys] of each app opens it. */
@Composable
internal fun LockPage(session: Session) {
    Box(Modifier.fillMaxSize().background(Lc.bg).ambient(Lc)) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon(LiforaLogo, null, Modifier.size(56.dp), tint = Lc.ink)
            Text("$APP is locked", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = Space.md, bottom = Space.xl).semantics { heading() })
            Column(Modifier.widthIn(max = 320.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) { LockKeys(session) }
        }
        LockBar()
    }
}
