package com.lifora.app.domain

import com.lifora.app.model.State
import com.lifora.app.model.TaskStatus

/** A2: workload meter. Compares planned minutes with free working minutes over the next few days. Ported from src/lib/workload.ts. */
object Workload {
    class DayLoad(val date: String, var plannedMin: Int = 0, var freeMin: Int = 0) {
        override fun equals(other: Any?) = other is DayLoad && other.date == date && other.plannedMin == plannedMin && other.freeMin == freeMin
        override fun hashCode() = date.hashCode() * 31 + plannedMin * 7 + freeMin
        override fun toString() = "DayLoad($date, planned=$plannedMin, free=$freeMin)"
    }

    /** The result type (named Workload in the web app; renamed here because the object has that name). */
    data class WorkloadResult(val plannedMin: Int, val freeMin: Int, val overBy: Int, val perDay: List<DayLoad>)

    fun workload(st: State, ref: String, days: Int = 7, nowMin: Int? = null): WorkloadResult {
        val s = st.settings
        val last = Dates.addDays(ref, days - 1)
        val ws = ScheduleRules.toMin(s.workStart ?: "09:00")
        val we = ScheduleRules.toMin(s.workEnd ?: "21:00")
        val dflt = s.defaultDurationMin ?: ScheduleRules.DEFAULT_DURATION
        val pad = Estimates.padFactor(st)
        val paused = ScheduleRules.pausedPlanIds(st)
        val parked = st.tasks.filter { TaskFlow.isParked(it, st.tasks) }.map { it.id }.toSet()
        val blocks = ScheduleRules.stateBlocks(st, ref, last).filter { it.taskId !in parked }
        val perDay = List(maxOf(0, days)) { i -> DayLoad(Dates.addDays(ref, i)) }
        val byDate = HashMap<String, DayLoad>().also { m -> perDay.forEach { m[it.date] = it } }

        for (b in blocks) {
            val d = byDate[b.date]
            if (d != null && !b.taskId.startsWith(DayTypes.BUSY_BLOCK)) d.plannedMin += b.end - b.start
        }
        for (t in st.tasks) {
            if (t.status != TaskStatus.ACTIVE || !t.dueTime.isNullOrEmpty() || (t.amount != null && t.amount != 0.0) || t.source == "google" ||
                (!t.planId.isNullOrEmpty() && t.planId in paused) || t.id in parked) continue
            val mins = JsCompat.round((t.durationMin ?: dflt) * pad).toInt()
            if (t.recurrence != null && !t.dueDate.isNullOrEmpty()) {
                for (date in ScheduleRules.occurrences(t, ref, last)) byDate[date]?.let { it.plannedMin += mins }
            } else if (!t.dueDate.isNullOrEmpty() && t.dueDate <= last) {
                byDate[if (t.dueDate < ref) ref else t.dueDate]?.let { it.plannedMin += mins }
            }
        }

        for (d in perDay) {
            val (ws, we) = DayTypes.hours(st, d.date, ws, we, s.workDays) ?: continue
            val from = if (d.date == ref && nowMin != null) maxOf(ws, nowMin) else ws
            if (from >= we) continue
            val busy = blocks.filter { it.date == d.date }.map { intArrayOf(maxOf(from, it.start), minOf(we, it.end)) }
                .filter { it[1] > it[0] }.sortedBy { it[0] }
            var used = 0
            var end = -1
            for (p in busy) {
                val from2 = maxOf(p[0], end)
                if (p[1] > from2) used += p[1] - from2
                end = maxOf(end, p[1])
            }
            d.freeMin = we - from - used
        }
        val plannedMin = perDay.sumOf { it.plannedMin }
        val freeMin = perDay.sumOf { it.freeMin }
        return WorkloadResult(plannedMin, freeMin, maxOf(0, plannedMin - freeMin), perDay)
    }

    /** "18 h" style hours, one decimal only when needed. */
    fun hoursText(min: Int): String {
        val h = if (min < 600) JsCompat.round(min / 6.0).toDouble() / 10 else JsCompat.round(min / 60.0).toDouble()
        return "${jsNumToString(h)} h"
    }
}
