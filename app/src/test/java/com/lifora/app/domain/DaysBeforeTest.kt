package com.lifora.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DaysBeforeTest {
    @Test fun words() {
        assertEquals("7 days, 1 day", DaysBefore.words(listOf(1, 7)))
        assertEquals("30 days, on the day", DaysBefore.words(listOf(0, 30, 30)))
        assertEquals("On the day", DaysBefore.words(listOf(0)))
        assertEquals("No reminder", DaysBefore.words(emptyList()))
    }

    @Test fun clean() = assertEquals(listOf(365, 45, 0), DaysBefore.clean(listOf(0, 45, 400, -1, 365, 45)))

    private fun read(s: String) = PlanImport.readDeadline(s, "2026-12-14")

    /** The pickers of an imported schedule read what files say, and what they write means the same. */
    @Test fun deadlines() {
        assertEquals(PlanImport.RowDeadline(time = "18:00"), read("6 pm"))
        assertEquals(PlanImport.RowDeadline(days = 1, time = "18:00"), read("+1 18:00"))
        assertEquals(PlanImport.RowDeadline(days = 2), read("+2 days"))
        assertEquals(PlanImport.RowDeadline(date = "2026-12-16", time = "09:30"), read("day 3 9:30"))
        assertEquals(PlanImport.RowDeadline(date = "2026-12-20"), read("20/12/2026"))
        assertNull(read("")); assertNull(read("soon"))
        for (s in listOf("6 pm", "+0", "+1 18:00", "+2 days", "day 3 9:30", "20/12/2026", "2026-12-20 18:00")) {
            val again = PlanImport.writeDeadline(read(s)!!)
            assertEquals(s, PlanImport.parseDeadline(s, "2026-12-15", "2026-12-14"), PlanImport.parseDeadline(again, "2026-12-15", "2026-12-14"))
            assertEquals(s, read(s), read(again))
        }
    }

    @Test fun days() {
        assertEquals(3, PlanImport.dayNumber("Day 3")); assertNull(PlanImport.dayNumber("Mon")); assertNull(PlanImport.dayNumber("0"))
        assertEquals(1, PlanImport.dayWeekday("monday")); assertEquals(0, PlanImport.dayWeekday("Sun")); assertEquals(6, PlanImport.dayWeekday("weekend"))
        assertNull(PlanImport.dayWeekday("3")); assertNull(PlanImport.dayWeekday("someday"))
    }
}
