package com.lifora.app.domain

import com.lifora.app.model.Habit
import com.lifora.app.model.State
import com.lifora.app.model.TaskStatus
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlin.math.max

/** `today(new Date(iso))` of the web code: the local calendar day of an ISO timestamp. */
internal object LocalDay {
    private val ZONE_RE = Regex("(Z|[+-]\\d{2}(:?\\d{2})?)$", RegexOption.IGNORE_CASE)

    fun of(iso: String): String {
        return try {
            when {
                'T' !in iso -> Dates.of(Instant.parse(iso.take(10) + "T00:00:00Z").atZone(ZoneId.systemDefault()).toLocalDate()) // date only: UTC midnight, as JS
                ZONE_RE.containsMatchIn(iso.substringAfter('T')) ->
                    Dates.of(OffsetDateTime.parse(iso.replace(Regex("([+-]\\d{2})$"), "$1:00")).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate())
                else -> Dates.of(LocalDateTime.parse(iso).toLocalDate())
            }
        } catch (_: Exception) {
            iso.take(10)
        }
    }
}

/** Weekly review: done vs planned, time per category, habits, money, and what was missed. Ported from src/lib/review.ts. */
object Review {
    data class CatTime(val id: String, val name: String, val color: String, val focusMin: Int, val taskMin: Int)
    data class Missed(val taskId: String, val title: String, val date: String)
    data class HabitCounts(val planned: Int, val done: Int)
    data class ReviewData(
        val from: String,
        val to: String,
        val planned: Int,
        val done: Int,
        val onTime: Int,
        val skipped: Int,
        val rate: Double,
        val missed: List<Missed>,
        val byCategory: List<CatTime>,
        val focusMin: Int,
        val sessions: Int,
        val habits: HabitCounts,
        val spent: Double,
        val prevSpent: Double,
        val prevRate: Double,
    )

    private class Counts(val planned: Int, val done: Int, val onTime: Int, val skipped: Int, val missed: List<Missed>)

    /** Counts for one Monday-Sunday week. */
    private fun counts(st: State, from: String, to: String, ref: String): Counts {
        var planned = 0
        var done = 0
        var onTime = 0
        var skipped = 0
        val missed = mutableListOf<Missed>()
        val paused = ScheduleRules.pausedPlanIds(st)
        for (t in st.tasks) {
            for (h in t.history) {
                if (h.dueDate >= from && h.dueDate <= to) { planned++; if (h.skipped == true) skipped++ }
                if (h.skipped != true && h.doneDate >= from && h.doneDate <= to) { done++; if (h.doneDate <= h.dueDate) onTime++ }
            }
            if (t.status != TaskStatus.ACTIVE || (!t.planId.isNullOrEmpty() && t.planId in paused)) continue
            val occ = ScheduleRules.occurrences(t, from, to)
            planned += occ.size
            // still pending and its day has passed: missed (shown once per task)
            val dd = t.dueDate
            if (!dd.isNullOrEmpty() && dd < ref && dd <= to) missed += Missed(t.id, t.title, dd)
        }
        return Counts(planned, done, onTime, skipped, missed)
    }

    fun weekReview(st: State, from: String, ref: String = Dates.today()): ReviewData {
        val to = Dates.addDays(from, 6)
        val c = counts(st, from, to, ref)
        val prev = counts(st, Dates.addDays(from, -7), Dates.addDays(from, -1), ref)
        val cats = st.categories.associateBy { it.id }
        class Slot(val id: String, val name: String, val color: String, var focusMin: Int = 0, var taskMin: Int = 0)
        val by = LinkedHashMap<String, Slot>()
        fun slot(id: String?): Slot {
            val k = if (!id.isNullOrEmpty() && cats[id] != null) id else "other"
            return by.getOrPut(k) { val cat = cats[k]; Slot(k, cat?.name ?: "Other", cat?.color ?: "#7f7f7f") }
        }
        var focusMin = 0
        var sessions = 0
        val taskCat = st.tasks.associate { it.id to it.categoryId }
        for (s in st.focusSessions) {
            val d = LocalDay.of(s.start)
            if (d < from || d > to) continue
            focusMin += s.minutes
            sessions++
            slot(s.categoryId ?: (if (!s.taskId.isNullOrEmpty()) taskCat[s.taskId] else null)).focusMin += s.minutes
        }
        val dflt = st.settings.defaultDurationMin ?: 60
        for (t in st.tasks) {
            if (t.dueTime.isNullOrEmpty()) continue
            for (h in t.history) if (h.skipped != true && h.doneDate >= from && h.doneDate <= to) slot(t.categoryId).taskMin += t.durationMin ?: dflt
        }
        fun sum(xs: List<Double>): Double = xs.fold(0.0) { n, e -> n + e }
        val hr = habitRate(st.habits, from, to, ref)
        return ReviewData(
            from, to, c.planned, c.done, c.onTime, c.skipped,
            if (c.planned != 0) minOf(1.0, c.done.toDouble() / c.planned) else 0.0,
            c.missed,
            by.values.filter { it.focusMin + it.taskMin > 0 }
                .sortedByDescending { it.focusMin + it.taskMin }
                .map { CatTime(it.id, it.name, it.color, it.focusMin, it.taskMin) },
            focusMin, sessions,
            HabitCounts(hr.planned, hr.done),
            sum(Finance.spentIn(st, Range(from, to)).map { it.amount }),
            sum(Finance.spentIn(st, Range(Dates.addDays(from, -7), Dates.addDays(from, -1))).map { it.amount }),
            if (prev.planned != 0) minOf(1.0, prev.done.toDouble() / prev.planned) else 0.0,
        )
    }

    // TODO(merge): use Habits
    private fun plannedOn(h: Habit, d: String): Boolean = h.days.isNullOrEmpty() || h.days.contains(Dates.weekday(d))

    // TODO(merge): use Habits
    private fun countOn(h: Habit, d: String): Int = h.log[d] ?: 0

    // TODO(merge): use Habits
    private fun doneOn(h: Habit, d: String): Boolean = countOn(h, d) >= max(1, h.target)

    private data class HabitRateResult(val planned: Int, val done: Int)

    /** Planned vs done check-ins between two dates (inclusive), for reviews. */
    // TODO(merge): use Habits
    private fun habitRate(habits: List<Habit>, from: String, to: String, ref: String = Dates.today()): HabitRateResult {
        var planned = 0
        var done = 0
        for (h in habits) {
            if (h.archived == true) continue
            var d = from
            while (d <= to && d <= ref) {
                if (!(d < h.createdAt || !plannedOn(h, d))) {
                    planned++
                    if (doneOn(h, d)) done++
                }
                d = Dates.addDays(d, 1)
            }
        }
        return HabitRateResult(planned, done)
    }
}
