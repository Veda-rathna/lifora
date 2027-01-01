package com.lifora.app.domain

import com.lifora.app.model.Anchor
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus

/**
 * One date of a repeating task, skipped or moved; all its other dates stay as they are. A skipped date stands in [Task.skips]. A moved one is skipped as well, and a task of its own,
 * which does not repeat, takes its place: so it can be late, be ticked and be reminded of like any other.
 */
object OneDate {
    /** Whether [date] of [t] can be skipped or moved. What repeats after it was done has only its next date; the later ones are a guess. */
    fun can(t: Task, date: String): Boolean {
        val r = t.recurrence ?: return false
        if (t.status != TaskStatus.ACTIVE || t.inbox == true || t.someday == true || t.dueDate.isNullOrEmpty()) return false
        if (date == t.dueDate) return true
        return r.anchor == Anchor.SCHEDULE && date > t.dueDate && date in ScheduleRules.occurrences(t, date, date, MOST)
    }

    /** [t] without [date]. */
    fun skip(t: Task, date: String, ref: String = Dates.today()): Task =
        if (date == t.dueDate) Engine.completeTask(t, ref) { it.copy(skipped = true) } else t.copy(skips = t.skips.orEmpty() + (date to 1))

    /** What [move] leaves: the repeating task, and the one on the new day (null when the task repeats after it was done: then it moves itself). */
    data class Moved(val series: Task, val single: Task?)

    /** The deadline of [date], which goes along only when the new day would be after it. */
    private fun deadline(t: Task, date: String, to: String): String? {
        val own = Engine.shiftStamp(t.deadline ?: return null, Dates.diffDays(t.dueDate!!, date))
        return if (own.take(10) < to) Engine.shiftStamp(own, Dates.diffDays(date, to)) else own
    }

    /** [date] of [t] on the day [to], at [time] (null = no time). */
    fun move(t: Task, date: String, to: String, time: String? = t.dueTime, ref: String = Dates.today()): Moved {
        val r = t.recurrence!!
        if (r.anchor != Anchor.SCHEDULE) return Moved(TaskFlow.moveTask(t, to).copy(dueTime = time, snoozedUntil = null, deadline = deadline(t, date, to)), null)
        val next = date == t.dueDate
        val fresh = t.steps?.map { it.copy(done = false) }
        val single = t.copy(
            id = Ids.uid(), dueDate = to, dueTime = time, recurrence = null, skips = null, history = emptyList(), pushes = null, snoozedUntil = null, createdAt = ref,
            // the switches of a plan would make it repeat again
            planId = null, planRepeat = null, planOrder = null,
            steps = if (next) t.steps else fresh, deadline = deadline(t, date, to),
        )
        // kept also when it is the next one: taking back the tick before it must not bring it again
        val out = t.copy(skips = t.skips.orEmpty() + (date to 1))
        if (!next) return Moved(out, single)
        // as after a tick: what was missed until today does not come again
        var on = ScheduleRules.stepRecurrence(date, r, out.skips)
        while (on < ref) on = ScheduleRules.stepRecurrence(on, r, out.skips)
        return Moved(out.copy(dueDate = on, steps = fresh, snoozedUntil = null, deadline = t.deadline?.let { Engine.shiftStamp(it, Dates.diffDays(date, on)) }), single)
    }

    /** [t] without [date], which does not count as skipped: the day is of a type that leaves it out (domain/DayTypes.kt). [show] takes it back. */
    fun hide(t: Task, date: String): Task {
        val out = t.copy(skips = t.skips.orEmpty() + (date to 1))
        if (date != t.dueDate) return out
        val on = ScheduleRules.stepRecurrence(date, t.recurrence!!, out.skips)
        return out.copy(dueDate = on, deadline = t.deadline?.let { Engine.shiftStamp(it, Dates.diffDays(date, on)) })
    }

    fun show(t: Task, date: String): Task {
        if (t.skips?.containsKey(date) != true) return t
        val out = back(t, date)
        val r = t.recurrence ?: return out
        val due = t.dueDate ?: return out
        // it was the next one, and nothing was ticked since
        if (due <= date || ScheduleRules.stepRecurrence(date, r, t.skips) != due || t.history.any { it.dueDate >= date }) return out
        return out.copy(dueDate = date, deadline = t.deadline?.let { Engine.shiftStamp(it, Dates.diffDays(due, date)) })
    }

    /** The dates still to come that were taken out of [t]. */
    fun left(t: Task): List<String> = if (t.recurrence == null) emptyList() else t.skips?.keys.orEmpty().filter { it > t.dueDate.orEmpty() }.sorted()
    /** [date] comes again. */
    fun back(t: Task, date: String): Task = t.copy(skips = (t.skips.orEmpty() - date).ifEmpty { null })

    /** Enough steps for a daily task three years ahead. */
    private const val MOST = 1200
}
