package com.lifora.app.domain

import com.lifora.app.model.Habit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Ported from the "habits" block of src/lib/features.test.ts.
class HabitsTest {
    private val REF = "2026-12-14" // Monday
    private var n = 0
    private fun habit(o: (Habit) -> Habit = { it }) = o(Habit(id = "h${n++}", name = "Gym", color = "#0ff", target = 1, log = emptyMap(), createdAt = "2026-11-01"))

    @Test fun countsAStreakAndKeepsItWhileTodayIsStillOpen() {
        val h = habit { it.copy(log = mapOf("2026-12-11" to 1, "2026-12-12" to 1, "2026-12-13" to 1)) }
        assertEquals(3, Habits.streak(h, REF).current)
        assertEquals(4, Habits.streak(Habits.checkIn(h, REF), REF).current)
        assertEquals(Habits.Streak(1, 1), Habits.streak(habit { it.copy(log = mapOf("2026-12-11" to 1, "2026-12-13" to 1)) }, REF))
    }

    @Test fun skipsDaysTheHabitIsNotPlannedOn() {
        // Mon/Wed/Fri habit: Fri 11, Wed 9, Mon 7 done; weekend in between does not break it
        val h = habit { it.copy(days = listOf(1, 3, 5), log = mapOf("2026-12-07" to 1, "2026-12-09" to 1, "2026-12-11" to 1)) }
        assertEquals(3, Habits.streak(h, REF).current)
    }

    @Test fun needsTheFullCountForMultiCountHabits() {
        var h = habit { it.copy(name = "Water", target = 3) }
        h = Habits.checkIn(Habits.checkIn(h, REF), REF)
        assertEquals(2, h.log[REF])
        assertEquals(0, Habits.streak(h, REF).current)
        h = Habits.checkIn(h, REF)
        assertEquals(1, Habits.streak(h, REF).current)
        assertEquals(2, Habits.checkIn(h, REF, -1).log[REF])
    }

    @Test fun buildsAMondayFirstHeatmap() {
        val cols = Habits.heatmap(listOf(habit { it.copy(log = mapOf(REF to 1)) }), REF, 4)
        assertEquals(4, cols.size)
        assertEquals(REF, cols[3][0].date); assertEquals(4, cols[3][0].level)
        assertTrue(cols[3][6].future)
    }

    @Test fun yearMapHoldsEveryDayOfTheYearOnceInEveryNumberOfRows() {
        val h = habit { it.copy(createdAt = "2025-12-30", days = listOf(1, 3), log = mapOf(REF to 1)) }
        for (year in 2024..2028) for ((rows, fit) in listOf(1 to 54, 2 to 28, 3 to 19, 4 to 14)) {
            val map = Habits.yearMap(listOf(h), year, rows, REF)
            assertEquals(rows, map.size)
            assertTrue(map.all { row -> row.size <= fit && row.all { it.size == 7 } })
            val days = map.flatMap { row -> row.flatMap { it.filterNotNull() } }.map { it.date }
            assertEquals(if (year % 4 == 0) 366 else 365, days.size)
            assertEquals("$year-01-01", days.first()); assertEquals("$year-12-31", days.last())
            assertEquals(days.toSet().sorted(), days)
            for (row in map) for (col in row) col.forEachIndexed { i, c -> if (c != null) assertEquals((i + 1) % 7, ScheduleRules.weekday(c.date)) }
        }
        val next = Habits.yearMap(listOf(h), 2027, 1, REF).flatten().flatten().filterNotNull()
        assertTrue(next.all { it.future && it.level == 0 })
        assertEquals(setOf(1, 3), next.filter { it.planned }.map { ScheduleRules.weekday(it.date) }.toSet())
        assertEquals(4, Habits.yearMap(listOf(h), 2026, 1, REF).flatten().flatten().first { it?.date == REF }!!.level)
    }

    @Test fun checkInRemovesTheDayWhenItReachesZero() {
        val h = habit()
        val on = Habits.checkIn(h, REF)
        assertEquals(mapOf(REF to 1), on.log)
        assertEquals(emptyMap<String, Int>(), Habits.checkIn(on, REF).log)
    }

    private fun named(name: String, after: String? = null, o: (Habit) -> Habit = { it }) = o(Habit(id = name, name = name, color = "#0ff", createdAt = "2026-11-01", after = after))

    @Test fun aStackStandsTogetherAndNobodyIsLost() {
        val all = listOf(named("Read", "Meditate"), named("Water"), named("Stretch", "Wake"), named("Meditate", "Wake"), named("Wake"), named("Lost", "deleted"))
        assertEquals(listOf("Water", "Wake", "Stretch", "Meditate", "Read", "Lost"), Habits.stacked(all).map { it.name })
        // two devices can tie a circle
        val circle = listOf(named("A", "B"), named("B", "A"), named("C"), named("Self", "Self"))
        assertEquals(setOf("A", "B", "C", "Self"), Habits.stacked(circle).map { it.name }.toSet())
        assertEquals(4, Habits.stacked(circle).size)
        assertEquals("B", Habits.next("A", circle, REF)?.name)
    }

    @Test fun saysWhatAHabitComesAfter() {
        val wake = named("Wake")
        val read = named("Read", "Wake")
        assertEquals("After Wake", Habits.stackText(read, listOf(wake, read)))
        assertEquals("the first one is gone or hidden", null, Habits.stackText(read, listOf(read)))
        assertEquals(null, Habits.stackText(read, listOf(wake.copy(archived = true), read)))
        assertEquals("After lunch", Habits.stackText(named("Walk") { it.copy(cue = "After lunch") }, emptyList()))
    }

    @Test fun aHabitCannotComeAfterItselfOrWhatFollowsIt() {
        val all = listOf(named("Wake"), named("Meditate", "Wake"), named("Read", "Meditate"), named("Water"), named("Old") { it.copy(archived = true) })
        assertEquals(listOf("Water"), Habits.canFollow("Wake", all).map { it.name })
        assertEquals(listOf("Wake", "Meditate", "Water"), Habits.canFollow("Read", all).map { it.name })
        assertEquals("a new one", listOf("Wake", "Meditate", "Read", "Water"), Habits.canFollow("new", all).map { it.name })
    }

    @Test fun nextIsTheFirstOfTheStackThatIsPlannedAndOpen() {
        val all = listOf(named("Wake"), named("Meditate", "Wake"), named("Read", "Meditate"), named("Water"))
        assertEquals("Meditate", Habits.next("Wake", all, REF)?.name)
        assertEquals("a rest day is passed over", "Read", Habits.next("Wake", all.map { if (it.name == "Meditate") it.copy(days = listOf(2)) else it }, REF)?.name)
        assertEquals("Read", Habits.next("Wake", all.map { if (it.name == "Meditate") Habits.checkIn(it, REF) else it }, REF)?.name)
        assertEquals(null, Habits.next("Read", all, REF))
    }

    @Test fun habitRateCountsPlannedAndDoneUpToToday() {
        val h = habit { it.copy(days = listOf(1, 3), log = mapOf("2026-12-07" to 1, "2026-12-09" to 1)) }
        // Mon 7, Wed 9, Mon 14 planned (Wed 16 is after ref); two done
        assertEquals(Habits.Rate(3, 2), Habits.habitRate(listOf(h), "2026-12-07", "2026-12-20", REF))
        assertEquals(Habits.Rate(0, 0), Habits.habitRate(listOf(h.copy(archived = true)), "2026-12-07", "2026-12-20", REF))
    }
}
