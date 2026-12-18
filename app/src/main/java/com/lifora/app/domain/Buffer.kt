package com.lifora.app.domain

import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus

/** Buffer between the date you aim to finish and the real deadline, ported from src/lib/buffer.ts. */
object Buffer {
    const val DEFAULT_BUFFER = 2

    fun bufferOf(days: Int? = null): Int = maxOf(0, minOf(30, days ?: DEFAULT_BUFFER))

    /** Aim date for a deadline: deadline minus buffer days, never before today. */
    fun aimDate(deadline: String, bufferDays: Int? = null, ref: String = Dates.today()): String {
        val d = Dates.addDays(deadline.take(10), -bufferOf(bufferDays))
        return if (d < ref) ref else d
    }

    /** 'ok' before the aim date or without a deadline; 'buffer' past the aim date but within the deadline; 'late' after it. */
    fun bufferState(t: Task, ref: String = Dates.today()): String {
        val deadline = t.deadline; val due = t.dueDate
        if (t.status != TaskStatus.ACTIVE || deadline.isNullOrEmpty() || due.isNullOrEmpty()) return "ok"
        val dl = deadline.take(10)
        if (Dates.diffDays(dl, ref) > 0) return "late"
        if (due < ref && dl >= ref && dl > due) return "buffer"
        return "ok"
    }
}
