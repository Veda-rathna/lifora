package com.lifora.app.domain

import com.lifora.app.model.FocusSession
import com.lifora.app.model.Settings
import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Ported from the "focus timer" block of src/lib/features.test.ts and "focus session area" of src/lib/areas.test.ts.
class FocusTest {
    private val s = Settings(focusMin = 25, shortBreakMin = 5, longBreakMin = 15)

    @Test fun runsPausesAndLogsOnlyTheTimeActuallySpent() {
        var t = Focus.start(Focus.newTimer(s, "task1"), 0)
        assertEquals(24 * 60_000L, Focus.remaining(t, 60_000))
        t = Focus.pause(t, 10 * 60_000)
        assertEquals(10 * 60_000L, Focus.ranSoFar(t, 99 * 60_000))
        t = Focus.start(t, 20 * 60_000)
        val r = Focus.advance(t, s, 25 * 60_000, false, Task(id = "task1", title = "Report"))
        assertEquals("task1", r.session!!.taskId)
        assertEquals(15, r.session!!.minutes)
        assertEquals(false, r.session!!.completed)
        assertEquals("focus", r.timer.mode)
    }

    @Test fun givesALongBreakAfterFourRounds() {
        var t = Focus.newTimer(s)
        val modes = ArrayList<String>()
        for (i in 0 until 8) {
            t = Focus.start(t, 0)
            val r = Focus.advance(t, s, t.leftMs, true)
            t = r.timer
            modes.add(t.mode)
        }
        assertEquals(listOf("short", "focus", "short", "focus", "short", "focus", "long", "focus"), modes)
    }

    @Test fun focusSessionCopiesTheTaskArea() {
        val t = Focus.start(Focus.newTimer(Settings(focusMin = 25), "t1"), 0)
        val session = Focus.advance(t, Settings(focusMin = 25), 25 * 60_000, true, Task(id = "t1", title = "Write", areaId = "career")).session
        assertEquals("career", session?.areaId)
    }

    @Test fun noSessionBelowOneMinuteAndNoAreaWhenTaskHasNone() {
        val t = Focus.start(Focus.newTimer(s), 0)
        assertNull(Focus.advance(t, s, 20_000, true).session)
        val r = Focus.advance(t, s, 25 * 60_000, true, Task(id = "x", title = "Y"))
        assertNull(r.session!!.areaId)
        assertEquals("1970-01-01T00:00:00.000Z", r.session!!.start)
        assertEquals("Focus", Focus.advance(t, s, 25 * 60_000, true).session!!.title)
    }

    @Test fun formatsAndTotals() {
        assertEquals("25:00", Focus.fmtClock(25 * 60_000))
        assertEquals("00:01", Focus.fmtClock(1))
        assertEquals("45 min", Focus.fmtDuration(45))
        assertEquals("1 h", Focus.fmtDuration(60))
        assertEquals("2 h 5 min", Focus.fmtDuration(125))
        val f = { id: String, task: String?, m: Int -> FocusSession(id = id, taskId = task, title = "x", start = "2026-12-14T10:00:00", minutes = m) }
        assertEquals(mapOf("a" to 40, "b" to 5), Focus.minutesByTask(listOf(f("1", "a", 25), f("2", null, 9), f("3", "b", 5), f("4", "a", 15))))
        assertEquals(30, Focus.focusToday(listOf(f("1", "a", 25), f("2", null, 5), f("3", "a", 7).copy(start = "2026-12-13T10:00:00")), "2026-12-14"))
    }
}
