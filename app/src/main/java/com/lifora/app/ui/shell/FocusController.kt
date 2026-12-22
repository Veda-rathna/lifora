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

    /** Lengths the person saved, in minutes, shortest first. Kept on this device. */
    var saved by mutableStateOf(prefs.get("$key.saved")?.split(",")?.mapNotNull { it.toIntOrNull() }.orEmpty())
        private set

    fun saveLength(min: Int) = keep((saved + min).distinct().sorted())
    fun forgetLength(min: Int) = keep(saved - min)
    private fun keep(l: List<Int>) { saved = l; prefs.set("$key.saved", l.joinToString(",").ifEmpty { null }) }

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
                kind = o.optString("kind", Focus.POMODORO), timerMin = o.optInt("timerMin").takeIf { it > 0 }, breakMin = o.optInt("breakMin").takeIf { it > 0 },
                areaId = o.optString("areaId").ifEmpty { null },
            )
        } catch (_: Exception) { Focus.newTimer(app.state.settings) }
    }

    private fun set(t: Focus.Timer) {
        timer = t
        val o = JSONObject().put("mode", t.mode).put("running", t.running).put("leftMs", t.leftMs).put("ranMs", t.ranMs).put("round", t.round).put("kind", t.kind)
        t.endsAt?.let { o.put("endsAt", it) }
        t.startedAt?.let { o.put("startedAt", it) }
        t.taskId?.let { o.put("taskId", it) }
        t.timerMin?.let { o.put("timerMin", it) }
        t.breakMin?.let { o.put("breakMin", it) }
        t.areaId?.let { o.put("areaId", it) }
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

    fun reset() = set(Focus.fresh(timer.copy(round = 0, breakMin = null), settings, Focus.FOCUS))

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
