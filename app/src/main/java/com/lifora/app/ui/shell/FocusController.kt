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
import org.json.JSONObject

/**
 * The global focus timer (src/focusTimer.tsx `FocusProvider`), held by [AppController] so it keeps running while the
 * person moves between tabs. Its state is kept per user on this device (`remember.focus.<userId>`, like the web)
 * and finished sessions go to `focusSessions` (newest first, at most 3000).
 */
@Stable
class FocusController(private val app: AppController, private val prefs: UiPrefs) {
    private val key = "remember.focus.${app.user.id}"
    private val settings: Settings get() = app.state.settings

    /** Called when a period finishes by itself: (title, body). The reminders package can hook a system notification here. */
    var onNotify: ((String, String) -> Unit)? = null

    var timer by mutableStateOf(load())
        private set

    /** Wall clock in ms, refreshed every second while the timer runs. */
    var now by mutableLongStateOf(System.currentTimeMillis())
        private set

    val left: Long get() = Focus.remaining(timer, now)

    /** Running, or paused part-way through a period. */
    val active: Boolean get() = timer.running || timer.leftMs < Focus.lengthMs(timer.mode, settings)

    /** 0..1 of the current period that has passed. */
    val progress: Float get() = (1f - left.toFloat() / Focus.lengthMs(timer.mode, settings).coerceAtLeast(1L)).coerceIn(0f, 1f)

    private var job: Job? = null

    init { if (timer.running) ensureTicking() }

    private fun load(): Focus.Timer {
        val raw = prefs.get(key) ?: return Focus.newTimer(app.state.settings)
        return try {
            val o = JSONObject(raw)
            Focus.Timer(
                mode = o.getString("mode"), running = o.getBoolean("running"),
                endsAt = if (o.has("endsAt") && !o.isNull("endsAt")) o.getLong("endsAt") else null,
                leftMs = o.getLong("leftMs"), ranMs = o.getLong("ranMs"),
                startedAt = if (o.has("startedAt") && !o.isNull("startedAt")) o.getLong("startedAt") else null,
                round = o.getInt("round"), taskId = if (o.has("taskId") && !o.isNull("taskId")) o.getString("taskId") else null,
            )
        } catch (_: Exception) { Focus.newTimer(app.state.settings) }
    }

    private fun set(t: Focus.Timer) {
        timer = t
        val o = JSONObject().put("mode", t.mode).put("running", t.running).put("leftMs", t.leftMs).put("ranMs", t.ranMs).put("round", t.round)
        t.endsAt?.let { o.put("endsAt", it) }
        t.startedAt?.let { o.put("startedAt", it) }
        t.taskId?.let { o.put("taskId", it) }
        prefs.set(key, o.toString())
    }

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
        if (timer.running && Focus.remaining(timer, n) <= 0) finish(timer, true)
    }

    private fun finish(t: Focus.Timer, completed: Boolean) {
        val task = app.state.tasks.find { it.id == t.taskId }
        val adv = Focus.advance(t, settings, System.currentTimeMillis(), completed, task)
        adv.session?.let { s -> app.update { st -> st.copy(focusSessions = (listOf(s) + st.focusSessions).take(3000)) } }
        set(adv.timer)
        if (completed) {
            val msg = if (t.mode == Focus.FOCUS) "Focus done${adv.session?.let { ": ${Focus.fmtDuration(it.minutes)}" } ?: ""}. Time for a ${if (adv.timer.mode == Focus.LONG) "long " else ""}break." else "Break over. Ready to focus?"
            app.toast(msg)
            onNotify?.invoke(if (t.mode == Focus.FOCUS) "Focus session done" else "Break over", msg)
        } else adv.session?.let { app.toast("Saved ${Focus.fmtDuration(it.minutes)} of focus") }
    }

    fun start(taskId: String? = null) {
        set(Focus.start(if (taskId != null) timer.copy(taskId = taskId) else timer))
        now = System.currentTimeMillis()
        ensureTicking()
    }

    fun pause() = set(Focus.pause(timer))

    /** Stops and saves what has run so far (toast "Saved <duration> of focus"). */
    fun stop() = finish(Focus.pause(timer), false)

    fun skip() = finish(Focus.pause(timer), timer.mode != Focus.FOCUS)

    fun reset() = set(Focus.newTimer(settings, timer.taskId))

    fun setTask(id: String?) = set(timer.copy(taskId = id))

    /** Sets the length of the current period in minutes (1..240), writes the matching setting and resets the period. */
    fun setLength(min: Int) {
        val m = min.coerceIn(1, 240)
        app.update { st ->
            st.copy(settings = when (timer.mode) {
                Focus.FOCUS -> st.settings.copy(focusMin = m)
                Focus.SHORT -> st.settings.copy(shortBreakMin = m)
                else -> st.settings.copy(longBreakMin = m)
            })
        }
        set(Focus.pause(timer).copy(running = false, endsAt = null, leftMs = m * 60_000L, ranMs = 0, startedAt = null))
    }
}
