package com.lifora.app.domain

import com.lifora.app.model.Push
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import java.time.Instant

/** Postpone history helpers, ported from src/lib/pushes.ts. */
object Pushes {
    private fun day(iso: String) = iso.take(10)

    /** Number of pushes made between two dates (YYYY-MM-DD, inclusive) across all tasks. */
    fun pushesIn(tasks: List<Task>, from: String, to: String): Int {
        var n = 0
        for (t in tasks) for (p in t.pushes ?: emptyList()) { val d = day(p.at); if (d >= from && d <= to) n++ }
        return n
    }

    data class Pushed(val task: Task, val count: Int)

    /** The n most pushed tasks (at least one push), most pushed first. */
    fun mostPushed(tasks: List<Task>, n: Int): List<Pushed> =
        tasks.map { Pushed(it, it.pushes?.size ?: 0) }
            .filter { it.count > 0 }
            .sortedWith { a, b -> if (a.count != b.count) b.count - a.count else JsCompat.localeCompare(a.task.title, b.task.title) }
            .take(n)

    /** shouldOffer with `now` as a 'YYYY-MM-DD...' string (as the web accepts). */
    fun shouldOffer(t: Task, now: String): Boolean = offer(t, day(now))

    /** shouldOffer with `now` as an instant; the day is the UTC day, like Date#toISOString. */
    fun shouldOffer(t: Task, now: Instant = Instant.now()): Boolean = offer(t, JsCompat.iso(now).take(10))

    /**
     * True when a push should trigger the "this keeps slipping" offer: 3 or more pushes, the newest
     * one is today, and (from the 4th on) the previous push was not also today, so once per day.
     */
    private fun offer(t: Task, today: String): Boolean {
        val ps = t.pushes ?: emptyList()
        if (ps.size < 3 || t.status != TaskStatus.ACTIVE) return false
        if (day(ps[ps.size - 1].at) != today) return false
        return ps.size == 3 || day(ps[ps.size - 2].at) != today
    }

    /** Text for one push, e.g. "Moved from 12 Dec to 15 Dec, snooze". */
    fun describePush(p: Push, nice: (String) -> String): String {
        val how = if (p.how == "tomorrow") "moved to tomorrow" else p.how ?: "edit"
        return "Moved${if (!p.from.isNullOrEmpty()) " from ${nice(p.from)}" else ""} to ${nice(p.to)}, $how"
    }

    /** Drag on the calendar: carry over the push when the date got later. */
    fun withDragPush(before: Task, after: Task, at: String = JsCompat.nowIso()): Task {
        val b = before.dueDate; val a = after.dueDate
        if (b.isNullOrEmpty() || a.isNullOrEmpty() || a <= b) return after
        return after.copy(pushes = (before.pushes ?: emptyList()) + Push(from = b, to = a, at = at, how = "drag"))
    }
}
