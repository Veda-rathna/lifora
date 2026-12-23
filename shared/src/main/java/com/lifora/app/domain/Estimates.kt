package com.lifora.app.domain

import com.lifora.app.model.State

/** Estimate vs actual time, ported from src/lib/estimates.ts. */
object Estimates {
    private fun r1(n: Double): Double = JsCompat.round(n * 10).toDouble() / 10

    data class AreaRatio(val areaId: String, val ratio: Double, val count: Int)
    data class EstimateStats(val count: Int, val estimateMin: Int, val actualMin: Int, val ratio: Double, val byArea: List<AreaRatio>)

    /** Focus minutes logged on a task since its last completion (or since `sinceIso` when given). */
    fun focusMinutesFor(st: State, taskId: String, sinceIso: String? = null): Int {
        var since = sinceIso
        if (since.isNullOrEmpty()) since = st.tasks.find { it.id == taskId }?.history?.firstOrNull()?.doneDate
        val from = since?.take(10)
        return st.focusSessions.filter { it.taskId == taskId && (from.isNullOrEmpty() || it.start.take(10) > from) }.sumOf { it.minutes }
    }

    private class Acc(var e: Int = 0, var a: Int = 0, var n: Int = 0)

    /** Completions done in [from, to] (YYYY-MM-DD) that have both an estimate and an actual time. */
    fun estimateStats(st: State, from: String, to: String): EstimateStats {
        var count = 0; var est = 0; var act = 0
        val areas = LinkedHashMap<String, Acc>()
        for (t in st.tasks) for (c in t.history) {
            val ce = c.estimateMin ?: 0; val ca = c.actualMin ?: 0
            if (ce == 0 || ca == 0 || c.skipped == true || c.doneDate < from || c.doneDate > to) continue
            count++; est += ce; act += ca
            val a = areas.getOrPut(t.areaId ?: "") { Acc() }
            a.e += ce; a.a += ca; a.n++
        }
        val byArea = areas.entries.filter { it.key.isNotEmpty() }
            .map { (k, v) -> AreaRatio(k, r1(v.a.toDouble() / v.e), v.n) }
            .sortedByDescending { it.count }
        return EstimateStats(count, est, act, if (est != 0) r1(act.toDouble() / est) else 0.0, byArea)
    }

    /** Overall stats across all time. */
    fun estimateStatsAll(st: State): EstimateStats = estimateStats(st, "0000-01-01", "9999-12-31")

    /** How much to stretch task lengths: ratio clamped to [1, 2] with at least 5 samples and the setting on, else 1. */
    fun padFactor(st: State): Double {
        if (st.settings.estimatePad != true) return 1.0
        val s = estimateStatsAll(st)
        return if (s.count >= 5) minOf(2.0, maxOf(1.0, s.ratio)) else 1.0
    }

    /** Settings line, or null while there is too little data. */
    fun ratioLine(st: State): String? {
        val s = estimateStatsAll(st)
        return if (s.count >= 5) "You take about ${JsCompat.num(s.ratio)}x your estimate, from ${s.count} tasks" else null
    }
}
