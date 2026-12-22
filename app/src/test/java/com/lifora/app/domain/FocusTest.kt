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

    @Test fun aTimerRunsItsOwnLengthAndOffersNoBreak() {
        val t = Focus.fresh(Focus.withKind(Focus.newTimer(s, "x"), Focus.TIMER, s).copy(timerMin = 37), s)
        assertEquals(37 * 60_000L, t.leftMs)
        val r = Focus.advance(Focus.start(t, 0), s, 37 * 60_000, true)
        assertEquals(37, r.session!!.minutes)
        assertEquals(Focus.FOCUS, r.timer.mode); assertEquals(37 * 60_000L, r.timer.leftMs); assertEquals(false, r.timer.active)
        assertEquals("Focus done: 37 min.", Focus.doneText(t, r))
        // switching back keeps the Pomodoro length, and Timer remembers its own
        val p = Focus.withKind(r.timer, Focus.POMODORO, s)
        assertEquals(25 * 60_000L, p.leftMs)
        assertEquals(37 * 60_000L, Focus.withKind(p, Focus.TIMER, s).leftMs)
    }

    @Test fun flowtimeCountsUpAndTheBreakFitsTheWork() {
        val t = Focus.start(Focus.withKind(Focus.newTimer(s), Focus.FLOW, s).copy(areaId = "growth"), 0)
        val r = Focus.advance(t, s, 52 * 60_000, true)
        assertEquals(52, r.session!!.minutes); assertEquals("growth", r.session!!.areaId)
        assertEquals(Focus.SHORT, r.timer.mode); assertEquals(10 * 60_000L, r.timer.leftMs)
        val back = Focus.advance(Focus.start(r.timer, 0), s, 10 * 60_000, true)
        assertNull(back.session); assertEquals(true, back.timer.countsUp)
        assertEquals(listOf(3, 5, 30), listOf(4, 25, 300).map { Focus.flowBreak(it) })
        assertEquals(Focus.FOCUS, Focus.advance(t, s, 20_000, true).timer.mode)
    }

    @Test fun theRingStopsAtItsEndsAndTheEndTimeCanBeTomorrow() {
        assertEquals(37, Focus.ringMinutes(30, 37 / 120f))
        assertEquals(120, Focus.ringMinutes(118, 0.02f))
        assertEquals(120, Focus.ringMinutes(300, 0.01f))
        assertEquals(1, Focus.ringMinutes(2, 0.98f))
        assertEquals(40, Focus.minutesUntil(11 * 60 + 43, 12 * 60 + 23))
        assertEquals(60, Focus.minutesUntil(23 * 60 + 30, 30))
        assertEquals("1:30:00", Focus.fmtClock(90 * 60_000)); assertEquals("59:59", Focus.fmtClock(3_599_000))
    }
}
