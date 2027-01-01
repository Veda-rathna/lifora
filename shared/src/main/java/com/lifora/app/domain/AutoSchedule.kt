package com.lifora.app.domain

import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import java.time.LocalDateTime
import java.time.LocalTime

/** Auto-schedule: places tasks that have no time into free slots, most important first. Ported from src/lib/autoschedule.ts. */
object AutoSchedule {
    data class AutoOptions(
        val from: String,
        val days: Int,
        val workStart: String,
        val workEnd: String,
        /** working weekdays (0 = Sunday); missing = every day */
        val workDays: List<Int>? = null,
        val gapMin: Int,
        /** minutes since midnight now; slots today start after this */
        val nowMin: Int? = null,
    )

    data class Proposal(val taskId: String, val title: String, val date: String, val time: String, val durationMin: Int, val late: Boolean, val reason: String)
    data class Unplaced(val taskId: String, val title: String, val why: String)
    data class AutoResult(val placed: List<Proposal>, val unplaced: List<Unplaced>)

    private val RANK = mapOf("urgent" to 0, "high" to 1, "medium" to 2, "low" to 3)

    fun defaultAutoOptions(st: State, now: LocalDateTime = LocalDateTime.of(Dates.clock(), LocalTime.now())): AutoOptions {
        val s = st.settings
        return AutoOptions(
            from = Dates.of(now.toLocalDate()), days = 7, workStart = s.workStart ?: "09:00", workEnd = s.workEnd ?: "21:00",
            workDays = s.workDays, gapMin = s.gapMin ?: 10, nowMin = now.hour * 60 + now.minute,
        )
    }

    /** Tasks that auto-schedule would pick by default: active, no time yet, due within the window or overdue or undated. */
    fun autoCandidates(st: State, o: AutoOptions): List<Task> {
        val paused = ScheduleRules.pausedPlanIds(st)
        val last = Dates.addDays(o.from, o.days - 1)
        return st.tasks.filter { t ->
            t.status == TaskStatus.ACTIVE && t.dueTime.isNullOrEmpty() && t.recurrence == null && (t.amount == null || t.amount == 0.0) && t.source != "google" &&
                !(!t.planId.isNullOrEmpty() && t.planId in paused) && !TaskFlow.isParked(t, st.tasks) && (t.dueDate.isNullOrEmpty() || t.dueDate <= last)
        }
    }

    private class Slot(val date: String, val start: Int)

    fun autoSchedule(st: State, o: AutoOptions, taskIds: List<String>? = null): AutoResult {
        val pool = if (taskIds != null) st.tasks.filter { it.id in taskIds && it.status == TaskStatus.ACTIVE } else autoCandidates(st, o)
        val dflt = st.settings.defaultDurationMin ?: ScheduleRules.DEFAULT_DURATION
        val pad = Estimates.padFactor(st)
        val last = Dates.addDays(o.from, o.days - 1)
        val score = HashMap<String, Int>().also { m -> pool.forEach { m[it.id] = Critical.scoreTask(it, st, o.from).score } }
        val order = pool.sortedWith { a, b ->
            val c1 = score[b.id]!! - score[a.id]!!
            if (c1 != 0) return@sortedWith c1
            val c2 = (RANK[a.priority] ?: 0) - (RANK[b.priority] ?: 0)
            if (c2 != 0) return@sortedWith c2
            val c3 = JsCompat.localeCompare(ScheduleRules.effectiveDue(a) ?: "9999", ScheduleRules.effectiveDue(b) ?: "9999")
            if (c3 != 0) return@sortedWith c3
            val c4 = (b.durationMin ?: dflt) - (a.durationMin ?: dflt)
            if (c4 != 0) return@sortedWith c4
            JsCompat.localeCompare(a.title, b.title)
        }
        val ids = pool.map { it.id }.toSet()
        val busy = ArrayList<Block>(ScheduleRules.stateBlocks(st, o.from, last, ids))
        val ws = ScheduleRules.toMin(o.workStart)
        val we = ScheduleRules.toMin(o.workEnd)
        val hours = (0 until o.days).map { DayTypes.hours(st, Dates.addDays(o.from, it), ws, we, o.workDays) }
        val longest = hours.maxOfOrNull { h -> if (h == null) 0 else h.second - h.first } ?: 0
        val placed = ArrayList<Proposal>()
        val unplaced = ArrayList<Unplaced>()
        for (t in order) {
            val dur = maxOf(5, Math.ceil(((t.durationMin ?: dflt) * pad) / 5).toInt() * 5)
            if (dur > maxOf(longest, we - ws)) { unplaced.add(Unplaced(t.id, t.title, "Longer than your working hours")); continue }
            val due = ScheduleRules.effectiveDue(t)?.take(10)
            var slot: Slot? = null
            var i = 0
            while (i < o.days && slot == null) {
                val date = Dates.addDays(o.from, i)
                val (ws, we) = hours[i] ?: run { i++; null } ?: continue
                var m = ws
                if (i == 0 && o.nowMin != null) m = maxOf(ws, Math.ceil((o.nowMin + 15) / 15.0).toInt() * 15)
                val day = busy.filter { it.date == date }
                while (m + dur <= we) {
                    val s = m
                    val e = m + dur
                    if (!day.any { b -> s < b.end + o.gapMin && b.start < e + o.gapMin }) { slot = Slot(date, s); break }
                    m += 15
                }
                i++
            }
            if (slot == null) { unplaced.add(Unplaced(t.id, t.title, "No free slot in the next ${o.days} days")); continue }
            busy.add(Block(t.id, t.title, slot.date, slot.start, slot.start + dur))
            val late = !due.isNullOrEmpty() && slot.date > due
            val reason = listOf(
                t.priority.take(1).uppercase() + t.priority.drop(1),
                if (!due.isNullOrEmpty()) (if (due < o.from) "overdue" else "due $due") else "no due date",
                "$dur min",
            ).joinToString(" \u00B7 ")
            placed.add(Proposal(t.id, t.title, slot.date, ScheduleRules.fromMin(slot.start), dur, late, reason))
        }
        val sorted = placed.sortedWith { a, b -> if (a.date != b.date) a.date.compareTo(b.date) else a.time.compareTo(b.time) }
        return AutoResult(sorted, unplaced)
    }

    /** Writes accepted proposals into the tasks. A later due date is kept as the deadline. */
    fun applyProposals(tasks: List<Task>, ps: List<Proposal>): List<Task> {
        val by = HashMap<String, Proposal>().also { m -> ps.forEach { m[it.taskId] = it } }
        return tasks.map { t ->
            val p = by[t.id] ?: return@map t
            val deadline = t.deadline ?: if (!t.dueDate.isNullOrEmpty() && t.dueDate > p.date) t.dueDate else null
            t.copy(dueDate = p.date, dueTime = p.time, durationMin = t.durationMin ?: p.durationMin, deadline = deadline)
        }
    }
}
