package com.lifora.app.domain

import com.lifora.app.model.FocusSession
import com.lifora.app.model.Settings
import com.lifora.app.model.Task
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId

/** Focus (Pomodoro) timer: pure state so it survives reloads and tab switches. Ported from src/lib/focus.ts. */
object Focus {
    const val FOCUS = "focus"
    const val SHORT = "short"
    const val LONG = "long"

    /** mode: 'focus' | 'short' | 'long'. Times are epoch milliseconds. */
    data class Timer(
        val mode: String,
        val running: Boolean,
        /** epoch ms when the current run ends (while running) */
        val endsAt: Long? = null,
        /** ms left (while paused) */
        val leftMs: Long,
        /** ms actually run in the current focus period */
        val ranMs: Long,
        /** epoch ms when the current focus period first started */
        val startedAt: Long? = null,
        /** focus periods finished in this cycle */
        val round: Int,
        val taskId: String? = null,
    )

    data class Advanced(val timer: Timer, val session: FocusSession? = null)

    const val ROUNDS = 4

    private fun now(): Long = System.currentTimeMillis()

    fun lengthMs(mode: String, s: Settings): Long =
        (if (mode == FOCUS) s.focusMin ?: 25 else if (mode == SHORT) s.shortBreakMin ?: 5 else s.longBreakMin ?: 15) * 60_000L

    fun newTimer(s: Settings, taskId: String? = null): Timer = Timer(FOCUS, false, null, lengthMs(FOCUS, s), 0, null, 0, taskId)

    fun remaining(t: Timer, now: Long = now()): Long = if (t.running && t.endsAt != null && t.endsAt != 0L) maxOf(0L, t.endsAt - now) else t.leftMs

    fun start(t: Timer, now: Long = now()): Timer {
        if (t.running) return t
        return t.copy(running = true, endsAt = now + t.leftMs, startedAt = t.startedAt ?: now)
    }

    fun pause(t: Timer, now: Long = now()): Timer {
        if (!t.running) return t
        val left = remaining(t, now)
        return t.copy(running = false, endsAt = null, leftMs = left, ranMs = t.ranMs + (t.leftMs - left))
    }

    /** Time run so far in this focus period, in ms. */
    fun ranSoFar(t: Timer, now: Long = now()): Long = t.ranMs + (if (t.running) t.leftMs - remaining(t, now) else 0L)

    /** Moves to the next period. Returns the session to log when a focus period ends (finished or stopped). */
    fun advance(t: Timer, s: Settings, now: Long = now(), completed: Boolean = true, task: Task? = null): Advanced {
        var session: FocusSession? = null
        if (t.mode == FOCUS) {
            // the time actually run, so pauses and early stops are not counted
            val minutes = JsCompat.round(ranSoFar(t, now) / 60_000.0).toInt()
            if (minutes >= 1) session = FocusSession(
                id = Ids.uid(), taskId = task?.id, title = task?.title ?: "Focus", categoryId = task?.categoryId,
                areaId = task?.areaId?.takeIf { it.isNotEmpty() },
                start = JsCompat.iso(Instant.ofEpochMilli(t.startedAt ?: now)), minutes = minutes, completed = completed,
            )
        }
        val round = if (t.mode == FOCUS && completed) t.round + 1 else t.round
        val mode = if (t.mode != FOCUS) FOCUS else if (!completed) FOCUS else if (round % ROUNDS == 0) LONG else SHORT
        return Advanced(
            Timer(mode, false, null, lengthMs(mode, s), 0, null, if (mode == FOCUS && t.mode == LONG) 0 else round, t.taskId),
            session,
        )
    }

    fun fmtClock(ms: Long): String {
        val s = Math.ceil(ms / 1000.0).toLong()
        return "${(s / 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
    }

    fun fmtDuration(min: Int): String =
        if (min < 60) "$min min" else "${min / 60} h${if (min % 60 != 0) " ${min % 60} min" else ""}"

    fun minutesByTask(sessions: List<FocusSession>): Map<String, Int> {
        val m = LinkedHashMap<String, Int>()
        for (s in sessions) if (!s.taskId.isNullOrEmpty()) m[s.taskId] = (m[s.taskId] ?: 0) + s.minutes
        return m
    }

    /** Local calendar date of an ISO instant (JS: today(new Date(iso))), or null when it cannot be read. */
    private fun localDate(iso: String): String? = try {
        Dates.of(OffsetDateTime.parse(iso).toInstant().atZone(ZoneId.systemDefault()).toLocalDate())
    } catch (e: Exception) {
        try { Dates.of(java.time.LocalDateTime.parse(iso).toLocalDate()) } catch (e2: Exception) { null }
    }

    fun focusToday(sessions: List<FocusSession>, ref: String = Dates.today()): Int =
        sessions.filter { localDate(it.start) == ref }.sumOf { it.minutes }
}
