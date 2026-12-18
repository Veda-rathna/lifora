package com.lifora.app.domain

import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

// Ported from the "auto-schedule" block of src/lib/features.test.ts.
class AutoScheduleTest {
    private val REF = "2026-12-14" // Monday
    private var n = 0
    private fun task(o: (Task) -> Task = { it }) = o(Task(id = "t${n++}", title = "x", createdAt = "2026-12-01"))
    private val st = StateRules.emptyState().copy(tasks = listOf(
        task { it.copy(id = "meet", title = "Meeting", dueDate = REF, dueTime = "09:00", durationMin = 60) },
        task { it.copy(id = "low", title = "Low thing", priority = "low", durationMin = 30) },
        task { it.copy(id = "urgent", title = "Urgent report", priority = "urgent", dueDate = "2026-12-15", durationMin = 90) },
        task { it.copy(id = "bill", title = "EB bill", amount = 1200.0, dueDate = REF) },
    ))
    private val o = AutoSchedule.AutoOptions(from = REF, days = 3, workStart = "09:00", workEnd = "12:00", gapMin = 10, nowMin = 7 * 60)

    @Test fun placesTheMostImportantFirstAroundExistingBlocksWithAGap() {
        val r = AutoSchedule.autoSchedule(st, o)
        assertEquals(listOf("urgent", "low"), r.placed.map { it.taskId })
        assertEquals(REF, r.placed[0].date); assertEquals("10:15", r.placed[0].time); assertEquals(90, r.placed[0].durationMin)
        assertEquals("2026-12-15", r.placed[1].date); assertEquals("09:00", r.placed[1].time)
    }

    @Test fun respectsTheCurrentTimeAndWorkingDays() {
        val r = AutoSchedule.autoSchedule(st, o.copy(nowMin = 11 * 60, workDays = listOf(2, 3)))
        assertEquals("2026-12-15", r.placed[0].date)
    }

    @Test fun reportsTasksThatDoNotFit() {
        val big = st.copy(tasks = listOf(task { it.copy(id = "big", title = "Big", durationMin = 400) }))
        assertTrue(AutoSchedule.autoSchedule(big, o).unplaced[0].why.contains("Longer"))
    }

    @Test fun keepsALaterDueDateAsTheDeadlineWhenApplied() {
        val t = task { it.copy(id = "a", dueDate = "2026-12-20") }
        val x = AutoSchedule.applyProposals(listOf(t), listOf(AutoSchedule.Proposal("a", "", REF, "10:00", 30, false, "")))[0]
        assertEquals(REF, x.dueDate); assertEquals("10:00", x.dueTime); assertEquals(30, x.durationMin); assertEquals("2026-12-20", x.deadline)
    }

    @Test fun reasonTextAndLateFlag() {
        val r = AutoSchedule.autoSchedule(st, o).placed
        assertEquals("Urgent \u00B7 due 2026-12-15 \u00B7 90 min", r[0].reason)
        assertEquals("Low \u00B7 no due date \u00B7 30 min", r[1].reason)
        assertEquals(false, r[0].late)
    }

    // from estimates.test.ts
    @Test fun autoPlanStretchesDurationsRoundedUpTo5Min() {
        fun comp(e: Int, a: Int) = com.lifora.app.model.Completion(id = "c${n++}", dueDate = "2026-12-10", doneDate = "2026-12-10", estimateMin = e, actualMin = a)
        val s = StateRules.emptyState().copy(
            tasks = listOf(Task(id = "x", title = "T", dueDate = null, durationMin = 30, createdAt = "2026-12-01", history = (1..5).map { comp(10, 14) })),
        ).let { it.copy(settings = it.settings.copy(estimatePad = true)) }
        val opts = AutoSchedule.defaultAutoOptions(s, LocalDateTime.of(2026, 12, 16, 8, 0)).copy(nowMin = null)
        assertEquals(45, AutoSchedule.autoSchedule(s, opts).placed[0].durationMin)
    }

    @Test fun defaultOptionsReadSettings() {
        val s = st.copy(settings = st.settings.copy(workStart = "08:00", gapMin = 5, workDays = listOf(1, 2)))
        val d = AutoSchedule.defaultAutoOptions(s, LocalDateTime.of(2026, 12, 16, 8, 30))
        assertEquals(AutoSchedule.AutoOptions("2026-12-16", 7, "08:00", "21:00", listOf(1, 2), 5, 510), d)
        assertEquals(AutoSchedule.defaultAutoOptions(st, LocalDateTime.of(2026, 12, 16, 8, 30)).gapMin, 10)
    }
}
