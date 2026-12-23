package com.lifora.app.domain

import com.lifora.app.model.FocusSession
import com.lifora.app.model.Settings
import com.lifora.app.model.Task
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * Focus timer: pure state so it survives reloads and tab switches. Ported from src/lib/focus.ts, which only knows
 * [POMODORO]; [TIMER] and [FLOW] are the app's own and live on this phone (sessions they save are ordinary ones).
 */
object Focus {
    const val FOCUS = "focus"
    const val SHORT = "short"
    const val LONG = "long"

    /** One session of a chosen length, no breaks. */
    const val TIMER = "timer"
    /** Rounds of focus with a break after each (the web's timer). */
    const val POMODORO = "pomodoro"
    /** Counts up until you finish, then a break that fits the time worked. */
    const val FLOW = "flow"

    /** The longest length the clock face can set: 11 h 59 min. */
    const val MAX_MIN = 11 * 60 + 59
    /** A forgotten Flowtime session ends by itself after this long. */
    const val FLOW_MAX_MS = 6 * 3_600_000L
    /** Once around the ring, in minutes. */
    const val RING_MIN = 120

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
        /** [TIMER], [POMODORO] or [FLOW] */
        val kind: String = POMODORO,
        /** length of a [TIMER] session; the Pomodoro length until one is chosen */
        val timerMin: Int? = null,
        /** the break earned by a [FLOW] session */
        val breakMin: Int? = null,
        /** life area for a session without a task */
        val areaId: String? = null,
    ) {
        val countsUp: Boolean get() = kind == FLOW && mode == FOCUS
        /** Running, or paused part-way through a period. */
        val active: Boolean get() = running || startedAt != null
    }

    data class Advanced(val timer: Timer, val session: FocusSession? = null)

    const val ROUNDS = 4

    private fun now(): Long = System.currentTimeMillis()

    fun lengthMs(mode: String, s: Settings): Long =
        (if (mode == FOCUS) s.focusMin ?: 25 else if (mode == SHORT) s.shortBreakMin ?: 5 else s.longBreakMin ?: 15) * 60_000L

    /** Length of the period [t] is in. */
    fun lengthMs(t: Timer, s: Settings): Long = when {
        t.countsUp -> FLOW_MAX_MS
        t.mode == FOCUS && t.kind == TIMER && t.timerMin != null -> t.timerMin * 60_000L
        t.mode != FOCUS && t.kind == FLOW && t.breakMin != null -> t.breakMin * 60_000L
        else -> lengthMs(t.mode, s)
    }

    /** The same timer back at the start of a [mode] period, with the full length ahead. */
    fun fresh(t: Timer, s: Settings, mode: String = t.mode): Timer {
        val n = t.copy(mode = mode, running = false, endsAt = null, ranMs = 0, startedAt = null)
        return n.copy(leftMs = lengthMs(n, s))
    }

    /** Switches between [TIMER], [POMODORO] and [FLOW]; rounds start over. */
    fun withKind(t: Timer, kind: String, s: Settings): Timer = fresh(t.copy(kind = kind, round = 0, breakMin = null), s, FOCUS)

    /** The break after a Flowtime session: a fifth of the time worked, 3 to 30 minutes. */
    fun flowBreak(workedMin: Int): Int = JsCompat.round(workedMin / 5.0).toInt().coerceIn(3, 30)

    /** Minutes from [nowMin] to the next [endMin] (both minutes of the day). The same minute means a day later. */
    fun minutesUntil(nowMin: Int, endMin: Int): Int = ((endMin - nowMin + 1440) % 1440).let { if (it == 0) 1440 else it }

    /**
     * The length after dragging the ring's handle to [turn] (0..1 clockwise from the top), coming from [from] minutes.
     * It stops at both ends instead of jumping over the top.
     */
    fun ringMinutes(from: Int, turn: Float): Int {
        val m = Math.round(turn * RING_MIN)
        val at = from.coerceAtMost(RING_MIN)
        return when {
            at > RING_MIN * 3 / 4 && m < RING_MIN / 4 -> RING_MIN
            at < RING_MIN / 4 && m > RING_MIN * 3 / 4 -> 1
            else -> m.coerceIn(1, RING_MIN)
        }
    }

    /**
     * The length after [steps] turns of the mouse wheel or presses of an arrow key, coming from [from] minutes: to the next full five minutes, by single
     * minutes when [fine] or below ten. It ends at both ends of the ring.
     */
    fun wheelMinutes(from: Int, steps: Int, fine: Boolean): Int {
        var m = from
        repeat(kotlin.math.abs(steps)) {
            m = if (steps > 0) { if (fine || m < 10) m + 1 else m / 5 * 5 + 5 } else { if (fine || m <= 10) m - 1 else (m - 1) / 5 * 5 }
        }
        return m.coerceIn(1, maxOf(from, RING_MIN))
    }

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
                areaId = task?.areaId?.takeIf { it.isNotEmpty() } ?: t.areaId,
                start = JsCompat.iso(Instant.ofEpochMilli(t.startedAt ?: now)), minutes = minutes, completed = completed,
            )
        }
        if (t.kind == TIMER) return Advanced(fresh(t, s, FOCUS), session)
        if (t.kind == FLOW) {
            // under a minute there is nothing to rest from
            val rest = if (t.mode == FOCUS && completed && session != null) flowBreak(session.minutes) else null
            return Advanced(fresh(t.copy(breakMin = rest), s, if (rest != null) SHORT else FOCUS), session)
        }
        val round = if (t.mode == FOCUS && completed) t.round + 1 else t.round
        val mode = if (t.mode != FOCUS) FOCUS else if (!completed) FOCUS else if (round % ROUNDS == 0) LONG else SHORT
        return Advanced(
            fresh(t.copy(round = if (mode == FOCUS && t.mode == LONG) 0 else round), s, mode),
            session,
        )
    }

    /** What to say when [t] ended and became [next]. */
    fun doneText(t: Timer, next: Advanced): String {
        if (t.mode != FOCUS) return "Break over. Ready to focus?"
        val done = "Focus done${next.session?.let { ": ${fmtDuration(it.minutes)}" } ?: ""}."
        return if (next.timer.mode == FOCUS) done else "$done Time for a ${if (next.timer.mode == LONG) "long " else ""}break."
    }

    /** "24:59", and "1:30:00" from one hour. */
    fun fmtClock(ms: Long): String {
        val s = Math.ceil(ms / 1000.0).toLong()
        if (s >= 3600) return "${s / 3600}:${(s / 60 % 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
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
