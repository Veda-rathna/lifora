package com.lifora.app.ui.calendar

import com.lifora.app.domain.CalendarRules.CalEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class CalLayoutTest {
    private fun ev(id: String, s: Int, e: Int, title: String = id, kind: String = "task") =
        CalEvent(key = id, kind = kind, refId = id, title = title, date = "2026-12-18", start = s, end = e, color = "#fff", status = "ok", recurring = false)

    @Test fun overlapColumns() {
        val p = CalLayout.placeDay(listOf(ev("a", 600, 660), ev("b", 630, 690), ev("c", 700, 720)), 3)
        assertEquals(listOf(0 to 2, 1 to 2, 0 to 1), p.sortedBy { it.ev.key }.map { it.col to it.cols })
    }
    @Test fun capHidesExtraAsCount() {
        val p = CalLayout.placeDay(listOf(ev("a", 600, 700), ev("b", 600, 700), ev("c", 600, 700), ev("d", 600, 700)), 3)
        assertEquals(3, p.size)
        assertEquals(1, p.sumOf { it.extra })
    }
    @Test fun capOneKeepsLongest() {
        val p = CalLayout.placeDay(listOf(ev("a", 600, 630), ev("b", 600, 720)), 1)
        assertEquals(listOf("b"), p.map { it.ev.key }); assertEquals(1, p[0].extra)
    }
    @Test fun capFromWidth() { assertEquals(1, CalLayout.cap(80f)); assertEquals(2, CalLayout.cap(200f)); assertEquals(3, CalLayout.cap(900f)) }
    @Test fun slots() {
        // grid starts at 6:00, 1dp per minute: 100dp down = 7:40 -> 7:30
        assertEquals(450, CalLayout.minuteAt(100f, 6, 1f)); assertEquals(450, CalLayout.slotStart(100f, 6, 1f))
        assertEquals(24 * 60 - 15, CalLayout.minuteAt(5000f, 6, 1f))
    }
    @Test fun dragged() {
        fun r(a: Int, at: Float, lo: Int = 360, hi: Int = 1380) = CalLayout.dragRange(a, at, lo, hi).let { it.first to it.last }
        assertEquals(600 to 690, r(600, 688f)); assertEquals("upward", 540 to 600, r(600, 541f)); assertEquals("never empty", 600 to 615, r(600, 602f))
        assertEquals("not past the end", 600 to 1380, r(600, 5000f)); assertEquals("nor before the start", 360 to 600, r(600, -50f)); assertEquals("at the very end", 1365 to 1380, r(1380, 1380f))
        val m = CalLayout.moveRange(1350f, 60, 360, 1380); assertEquals(1320 to 1380, m.first to m.last)
    }
    @Test fun hiddenOnesAreNamed() {
        val p = CalLayout.placeDay(listOf(ev("a", 600, 700), ev("b", 600, 700), ev("c", 600, 700), ev("d", 600, 700)), 3)
        assertEquals(listOf("a", "b", "c", "d"), p.flatMap { listOf(it.ev) + it.more }.map { it.key }.sorted())
    }
    @Test fun ppm() {
        assertEquals(82f / 60f, CalLayout.pixelsPerMinute(100f, 6, 23, false), 1e-4f)
        assertEquals(40f / 60f, CalLayout.pixelsPerMinute(100f, 0, 24, true), 1e-4f)
        assertEquals(2f, CalLayout.pixelsPerMinute(1000f, 0, 8, false) * 0 + 2f, 0f)
    }
    @Test fun labels() { assertEquals("6:30p", CalLayout.shortTime(18 * 60 + 30)); assertEquals("7a", CalLayout.shortTime(7 * 60)); assertEquals("1 h 30", CalLayout.lengthLabel(90)); assertEquals("30 min", CalLayout.lengthLabel(30)) }
    @Test fun titles() {
        val days = (14..20).map { "2026-12-$it" }
        assertEquals("14–20 Dec", CalLayout.title("week", "2026-12-18", days, true, 2026))
        assertEquals("14–20 Dec 2026", CalLayout.title("week", "2026-12-18", days, false, 2026))
        assertEquals("Fri 18 Dec", CalLayout.title("day", "2026-12-18", listOf("2026-12-18"), true, 2026))
        assertEquals("Fri, 18 Dec 2026", CalLayout.title("day", "2026-12-18", listOf("2026-12-18"), false, 2026))
        assertEquals("Dec 2026", CalLayout.title("month", "2026-12-18", emptyList(), true, 2026)); assertEquals("Jan 2027", CalLayout.title("month", "2027-01-05", emptyList(), true, 2026))
    }
    @Test fun habitsCollapse() {
        val m = CalLayout.collapseHabits(mapOf("2026-12-18" to listOf(ev("t", 600, 660, "Gym"), ev("h1", 360, 400, "gym", "habit"), ev("h2", 400, 420, "Read", "habit"))))
        val l = m.getValue("2026-12-18")
        assertEquals(listOf("Gym", "1 habit"), l.map { it.title })
    }
}
