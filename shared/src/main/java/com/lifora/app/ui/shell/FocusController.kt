package com.lifora.app.ui.shell

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lifora.app.domain.Focus
import com.lifora.app.model.Settings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The global focus timer (src/focusTimer.tsx `FocusProvider`), held by [AppController] so it keeps running while the
 * person moves between tabs. Its state is kept per user on this device (`remember.focus.<userId>`, like the web)
 * and finished sessions go to `focusSessions` (newest first, at most 3000).
 */
@Stable
class FocusController(private val app: AppController, private val prefs: UiPrefs) {
    private val key = FocusStore.key(app.user.id)
    private val settings: Settings get() = app.state.settings

    /** Called when a period finishes by itself: (title, body). The reminders package can hook a system notification here. */
    var onNotify: ((String, String) -> Unit)? = null

    var timer by mutableStateOf(load())
        private set

    /** Wall clock in ms, refreshed every second while the timer runs. */
    var now by mutableLongStateOf(System.currentTimeMillis())
        private set

    /** Before the start this is the full length, also when the length was just changed on another device. */
    val left: Long get() = if (active) Focus.remaining(timer, now) else length

    val length: Long get() = Focus.lengthMs(timer, settings)

    /** Running, or paused part-way through a period. */
    val active: Boolean get() = timer.active

    /** 0..1 of the current period that has passed; Flowtime goes round once an hour. */
    val progress: Float get() = if (timer.countsUp) (length - left) % 3_600_000L / 3_600_000f else (1f - left.toFloat() / length.coerceAtLeast(1L)).coerceIn(0f, 1f)

    /** The big number: time left, or time so far in Flowtime. */
    val clock: String get() = if (timer.countsUp) Focus.fmtClock((length - left) / 1000 * 1000) else Focus.fmtClock(left)

    /** [clock] for TalkBack. */
    val spoken: String get() = "$clock ${if (timer.countsUp) "so far" else "left"}"

    /** What the small pill and the card show. */
    fun face(): FocusFace = FocusFace.of(timer, settings, app.seen.tasks.find { it.id == timer.taskId }?.title, now)

    /** Pause or go on. */
    fun press() { if (timer.running) pause() else start() }

    /** Lengths the person saved, in minutes, shortest first. The person's other devices get them too ([SharedChoices]). */
    var saved by mutableStateOf(readSaved())
        private set
    private fun readSaved() = prefs.get("$key.saved")?.split(",")?.mapNotNull { it.toIntOrNull() }.orEmpty()
    fun loadSaved() { saved = readSaved() }

    fun saveLength(min: Int) = keep((saved + min).distinct().sorted())
    fun forgetLength(min: Int) = keep(saved - min)
    private fun keep(l: List<Int>) { saved = l; prefs.set("$key.saved", l.joinToString(",").ifEmpty { null }) }

    private var job: Job? = null

    // only the app itself ends a period; the box a widget opens must not end it a second time
    init { if (timer.running && app.inApp) ensureTicking() }

    private fun load(): Focus.Timer = FocusStore.load(prefs, app.user.id, app.state.settings)

    private fun set(t: Focus.Timer) { timer = t; FocusStore.save(prefs, app.user.id, t) }

    private fun ensureTicking() {
        if (job?.isActive == true) return
        job = app.scope.launch {
            while (isActive && timer.running) {
                tick()
                delay(1000)
            }
        }
    }

    private fun tick() {
        val n = System.currentTimeMillis()
        now = n
        if (timer.running && Focus.remaining(timer, n) <= 0) finish(timer, true, alone = true)
    }

    /** [alone]: the time ran out, so a notification may be due; otherwise the person pressed a button. */
    private fun finish(t: Focus.Timer, completed: Boolean, alone: Boolean = false) {
        val task = app.state.tasks.find { it.id == t.taskId }
        val adv = Focus.advance(t, settings, System.currentTimeMillis(), completed, task)
        adv.session?.let { s -> app.update { st -> st.copy(focusSessions = (listOf(s) + st.focusSessions).take(3000)) } }
        set(adv.timer)
        if (completed) {
            val msg = Focus.doneText(t, adv)
            app.toast(msg)
            if (alone) onNotify?.invoke(if (t.mode == Focus.FOCUS) "Focus session done" else "Break over", msg)
        } else adv.session?.let { app.toast("Saved ${Focus.fmtDuration(it.minutes)} of focus") }
    }

    fun start(taskId: String? = null) {
        val t = if (active) timer else Focus.fresh(timer, settings)
        set(Focus.start(if (taskId != null) t.copy(taskId = taskId) else t))
        now = System.currentTimeMillis()
        ensureTicking()
    }

    fun pause() = set(Focus.pause(timer))

    /** Stops and saves what has run so far (toast "Saved <duration> of focus"). */
    fun stop() = finish(Focus.pause(timer), timer.countsUp && Focus.ranSoFar(timer) >= 60_000)

    fun skip() = finish(Focus.pause(timer), timer.mode != Focus.FOCUS)

    /** Ends the period from the small bar or a notification: what ran is saved, a break is skipped. */
    fun end() = if (timer.mode == Focus.FOCUS) stop() else skip()

    fun reset() = set(Focus.fresh(timer.copy(round = 0, breakMin = null), settings, Focus.FOCUS))

    /** "Erase all data": the timer is kept beside the data, so it ends here, and nothing of it is saved. */
    fun forget() = set(Focus.newTimer(settings))

    /** Timer, Pomodoro or Flowtime. Not while a session is under way. */
    fun setKind(kind: String) { if (!active && kind != timer.kind) set(Focus.withKind(timer, kind, settings)) }

    fun setArea(id: String?) = set(timer.copy(areaId = id))

    fun setTask(id: String?) = set(timer.copy(taskId = id))

    /** Sets the length of the current period in whole minutes and starts the period over. Timer keeps its own length on this device. */
    fun setLength(min: Int) {
        val m = min.coerceIn(1, Focus.MAX_MIN)
        when {
            timer.kind == Focus.TIMER -> set(timer.copy(timerMin = m))
            timer.kind == Focus.FLOW -> set(timer.copy(breakMin = m))
            else -> setSetting(timer.mode, m)
        }
        set(Focus.fresh(timer, settings))
    }

    /** Writes the Pomodoro length of [mode]; a period under way keeps the length it started with. */
    fun setSetting(mode: String, m: Int) {
        app.update { st ->
            st.copy(settings = when (mode) {
                Focus.FOCUS -> st.settings.copy(focusMin = m)
                Focus.SHORT -> st.settings.copy(shortBreakMin = m)
                else -> st.settings.copy(longBreakMin = m)
            })
        }
    }
}
