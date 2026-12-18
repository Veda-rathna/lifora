package com.lifora.app.domain

import com.lifora.app.model.Completion
import com.lifora.app.model.FocusSession
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** features.test.ts: 'weekly review'. */
class ReviewTest {
    private val saved = Dates.clock
    private val REF = "2026-12-14" // Monday
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 14) } }
    @After fun restore() { Dates.clock = saved }

    private var n = 0
    private fun task(title: String = "x", status: String = "active", categoryId: String? = null, dueDate: String? = null, dueTime: String? = null,
                     durationMin: Int? = null, history: List<Completion> = emptyList()) =
        Task(id = "t${n++}", title = title, status = status, categoryId = categoryId, dueDate = dueDate, dueTime = dueTime, durationMin = durationMin, history = history, createdAt = "2026-12-01")

    @Test fun countsDoneVsPlannedMissedItemsAndTimePerCategory() {
        val at = LocalDateTime.of(2026, 12, 16, 10, 0).atZone(ZoneId.systemDefault()).toInstant() // new Date(2026, 11, 16, 10).toISOString()
        val st = StateRules.emptyState().copy(
            tasks = listOf(
                task("Done on time", "done", "health", dueTime = "07:00", durationMin = 45, history = listOf(Completion("c1", REF, REF))),
                task("Missed", dueDate = "2026-12-15"),
                task("Later", dueDate = "2026-12-19"),
            ),
            focusSessions = listOf(FocusSession("s", null, "x", "education", JsCompat.iso(at), 50, true)),
        )
        val r = Review.weekReview(st, REF, "2026-12-17")
        assertEquals(3, r.planned); assertEquals(1, r.done); assertEquals(1, r.onTime); assertEquals(50, r.focusMin)
        assertEquals(listOf("Missed"), r.missed.map { it.title })
        assertEquals(listOf(Triple("education", 50, 0), Triple("health", 0, 45)), r.byCategory.map { Triple(it.id, it.focusMin, it.taskMin) })
    }

    @Test fun rateAndPreviousWeekAreCappedAtOne() {
        val st = StateRules.emptyState().copy(tasks = listOf(
            task("a", "done", history = listOf(Completion("c1", "2026-12-07", "2026-12-07"), Completion("c2", "2026-12-07", "2026-12-08"), Completion("c3", REF, REF))),
        ))
        val r = Review.weekReview(st, REF, "2026-12-17")
        assertEquals(1.0, r.rate, 0.0)
        assertEquals(1.0, r.prevRate, 0.0)
        assertEquals(0, r.sessions)
    }

    @Test fun focusWithoutCategoryUsesTheTasksCategoryAndUnknownFallsToOther() {
        val at = LocalDateTime.of(2026, 12, 16, 10, 0).atZone(ZoneId.systemDefault()).toInstant()
        val t = task("T", categoryId = "health")
        val st = StateRules.emptyState().copy(tasks = listOf(t), focusSessions = listOf(
            FocusSession("a", t.id, "x", null, JsCompat.iso(at), 20, true), FocusSession("b", null, "y", "nope", JsCompat.iso(at), 5, true),
        ))
        val r = Review.weekReview(st, REF, "2026-12-17")
        assertEquals(listOf("health" to 20, "other" to 5), r.byCategory.map { it.id to it.focusMin })
        assertEquals("Other", r.byCategory[1].name)
    }
}
