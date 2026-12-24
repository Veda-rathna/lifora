package com.lifora.app.ui.shell

import com.lifora.app.data.StateStore
import com.lifora.app.domain.Focus
import com.lifora.app.model.Settings
import org.json.JSONObject

/** The focus timer as kept on this phone (`remember.focus.<userId>`, like the web). The app and the Focus widget both read and write it here. */
object FocusStore {
    fun key(userId: String) = "remember.focus.$userId"

    fun load(prefs: UiPrefs, userId: String, settings: Settings): Focus.Timer {
        val raw = prefs.get(key(userId)) ?: return Focus.newTimer(settings)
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
        } catch (_: Exception) { Focus.newTimer(settings) }
    }

    fun save(prefs: UiPrefs, userId: String, t: Focus.Timer) {
        val o = JSONObject().put("mode", t.mode).put("running", t.running).put("leftMs", t.leftMs).put("ranMs", t.ranMs).put("round", t.round).put("kind", t.kind)
        t.endsAt?.let { o.put("endsAt", it) }
        t.startedAt?.let { o.put("startedAt", it) }
        t.taskId?.let { o.put("taskId", it) }
        t.timerMin?.let { o.put("timerMin", it) }
        t.breakMin?.let { o.put("breakMin", it) }
        t.areaId?.let { o.put("areaId", it) }
        prefs.set(key(userId), o.toString())
    }
}

/**
 * The focus timer from outside the app's pages: the Focus widget, the notification, the Dynamic Island, the end alarm. While the app is open its own timer
 * ([live]) does the work, and these return null; otherwise the timer kept on the phone is changed, and returned so its alarm and notice can follow. Main thread only.
 */
object FocusHand {
    /** The running app's timer, set while its pages exist. */
    var live: FocusController? = null

    /** Start or pause. */
    fun toggle(prefs: UiPrefs, userId: String, store: StateStore): Focus.Timer? {
        live?.let { if (it.timer.running) it.pause() else it.start(); return null }
        val s = store.state.value.settings
        val t = FocusStore.load(prefs, userId, s)
        if (t.running && Focus.remaining(t) <= 0) return ended(prefs, userId, store)
        return keep(prefs, userId, if (t.running) Focus.pause(t) else Focus.start(if (t.active) t else Focus.fresh(t, s)))
    }

    /** Ends the period early: what ran is saved, a break is skipped (as [FocusController.end]). */
    fun end(prefs: UiPrefs, userId: String, store: StateStore): Focus.Timer? {
        live?.let { it.end(); return null }
        val t = FocusStore.load(prefs, userId, store.state.value.settings)
        if (!t.active) return t
        val done = if (t.mode != Focus.FOCUS) true else t.countsUp && Focus.ranSoFar(t) >= 60_000
        return advance(prefs, userId, store, Focus.pause(t), System.currentTimeMillis(), done)
    }

    /** The time ran out while the app was closed: the session is saved and the timer moves on, as the open app would do. */
    fun ended(prefs: UiPrefs, userId: String, store: StateStore): Focus.Timer? {
        if (live != null) return null
        val t = FocusStore.load(prefs, userId, store.state.value.settings)
        // the alarm may come a moment early
        if (!t.running || Focus.remaining(t) > 1000) return t
        return advance(prefs, userId, store, t, t.endsAt ?: System.currentTimeMillis(), true)
    }

    private fun advance(prefs: UiPrefs, userId: String, store: StateStore, t: Focus.Timer, at: Long, completed: Boolean): Focus.Timer {
        val st = store.state.value
        val adv = Focus.advance(t, st.settings, at, completed, st.tasks.find { it.id == t.taskId })
        adv.session?.let { s -> store.update { x -> x.copy(focusSessions = (listOf(s) + x.focusSessions).take(3000)) } }
        return keep(prefs, userId, adv.timer)
    }

    private fun keep(prefs: UiPrefs, userId: String, t: Focus.Timer): Focus.Timer { FocusStore.save(prefs, userId, t); return t }
}

/** What a notice outside the app says about the timer: Android's notification and the iPhone's Dynamic Island. */
data class FocusNotice(
    val title: String,
    /** What it is for, or null. */
    val detail: String?,
    /** The ring is empty at [start] and full at [end] (epoch ms). When [countsUp], time is counted from [start]. */
    val start: Long, val end: Long, val countsUp: Boolean,
    /** The clock where it stands, while paused. */
    val paused: String?,
    /** How much of the ring was full then, 0..1. */
    val part: Float = 0f,
) {
    companion object {
        /** Null when the timer is not in use. */
        fun of(t: Focus.Timer, settings: Settings, task: String?, now: Long = System.currentTimeMillis()): FocusNotice? {
            if (!t.active) return null
            val length = Focus.lengthMs(t, settings)
            val left = Focus.remaining(t, now)
            if (t.running && left <= 0) return null
            val name = if (t.mode == Focus.FOCUS) "Focus" else if (t.mode == Focus.SHORT) "Short break" else "Long break"
            val end = (if (t.running) t.endsAt else null) ?: (now + left)
            return FocusNotice(
                if (t.running) name else "$name paused", task.takeIf { t.mode == Focus.FOCUS }, minOf(end - length, now), end, t.countsUp,
                if (t.running) null else Focus.fmtClock(if (t.countsUp) (length - left) / 1000 * 1000 else left),
                if (t.running) 0f else ((length - left).toFloat() / length.coerceAtLeast(1)).coerceIn(0f, 1f),
            )
        }
    }
}
