package com.lifora.app.domain

import com.lifora.app.core.StateMerge
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.model.DayTask
import com.lifora.app.model.DayType
import com.lifora.app.model.Recurrence
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kinds of days. 2027-01-04 is a Monday. */
class DayTypesTest {
    private val ref = "2027-01-04"
    private val wed = "2027-01-06"
    private val gym = Task("g", "Gym", dueDate = ref, dueTime = "07:00", recurrence = Recurrence(1, "day"), createdAt = "2026-12-01")
    private val college = DayType("c", "College day", busyFrom = "06:00", busyTo = "17:00", tasks = listOf(DayTask("bus", "Bus", "06:15", 30), DayTask("bag", "Pack my bag")), leaveOut = mapOf("g" to 1))
    private val free = DayType("f", "Free day", noPlan = true)
    private val st = State(tasks = listOf(gym), dayTypes = listOf(college, free), settings = Settings(workStart = "09:00", workEnd = "21:00"))
    private fun State.on(d: String) = tasks.filter { d in ScheduleRules.occurrences(it, d, d) }.map { it.title }.sorted()

    @Test fun aTypeBringsItsTasksAndLeavesOthersOut() {
        val s = DayTypes.set(st, wed, "c", ref)
        assertEquals(listOf("Bus", "Pack my bag"), s.on(wed)); assertEquals(listOf("Gym"), s.on("2027-01-07"))
        assertEquals("taking it away puts all back", st, DayTypes.set(s, wed, null, ref).let { x -> x.copy(tasks = x.tasks.map { it.copy(skips = it.skips) }) })
        assertEquals("the same again changes nothing", s, DayTypes.set(s, wed, "c", ref))
        assertEquals("a day that is over stays", st, DayTypes.set(st, "2027-01-03", "c", ref))
    }

    @Test fun theNextDateGoesAndComesBack() {
        val s = DayTypes.set(st, ref, "c", ref)
        assertEquals("2027-01-05", s.tasks.first { it.id == "g" }.dueDate); assertTrue("not a skip", s.tasks.first { it.id == "g" }.history.isEmpty())
        assertEquals(ref, DayTypes.set(s, ref, "f", ref).tasks.single().dueDate)
        val ticked = s.copy(tasks = s.tasks.map { if (it.id == "g") Engine.completeTask(it, "2027-01-05") else it })
        assertEquals("not after a later tick", "2027-01-06", DayTypes.set(ticked, ref, null, ref).tasks.first { it.id == "g" }.dueDate)
    }

    @Test fun whatWasChangedByHandStays() {
        val s = DayTypes.set(st, wed, "c", ref).let { x -> x.copy(tasks = x.tasks.map { if (it.title == "Bus") it.copy(notes = "Line 5") else it }) }
        val f = DayTypes.set(s, wed, "f", ref)
        assertEquals(listOf("Bus", "Gym"), f.on(wed)); assertEquals("and does not come twice", listOf("Bus", "Pack my bag"), DayTypes.set(f, wed, "c", ref).on(wed))
    }

    @Test fun changingATypeChangesTheDatesStillToCome() {
        val s = DayTypes.set(st, wed, "c", ref).let { x -> x.copy(tasks = x.tasks.filter { it.title != "Pack my bag" }) }
        val n = DayTypes.save(s, college.copy(tasks = listOf(DayTask("bus", "Bus", "06:45", 30), DayTask("bag", "Pack my bag"), DayTask("new", "Lunch")), leaveOut = null), ref)
        assertEquals("a deleted one stays away", listOf("Bus", "Gym", "Lunch"), n.on(wed)); assertEquals("06:45", n.tasks.first { it.title == "Bus" }.dueTime)
        val gone = DayTypes.remove(n, "c", ref)
        assertEquals(listOf("Gym"), gone.on(wed)); assertTrue(gone.days.isEmpty()); assertEquals(listOf(free), gone.dayTypes)
    }

    @Test fun planningKeepsToTheDay() {
        val job = Task("j", "Write", durationMin = 60, createdAt = ref)
        fun at(s: State) = AutoSchedule.autoSchedule(s, AutoSchedule.AutoOptions(ref, 2, "09:00", "21:00", gapMin = 0), listOf("j")).placed.single().let { it.date to it.time }
        val s = st.copy(tasks = listOf(job))
        assertEquals(ref to "09:00", at(s)); assertEquals("after college", ref to "17:00", at(DayTypes.set(s, ref, "c", ref).let { x -> x.copy(tasks = listOf(job)) }))
        assertEquals("2027-01-05" to "09:00", at(DayTypes.set(s, ref, "f", ref)))
        val own = DayTypes.set(DayTypes.save(s, DayType("n", "Night", planFrom = "21:00", planTo = "23:00"), ref), ref, "n", ref)
        assertEquals("its own hours", ref to "21:00", at(own.copy(settings = own.settings.copy(workDays = listOf(2)))))
        val load = Workload.workload(DayTypes.set(st.copy(tasks = emptyList()), ref, "c", ref).copy(tasks = emptyList()), ref, 1)
        assertEquals("busy hours are not work", 0 to 240, load.plannedMin to load.freeMin)
    }

    @Test fun busyHoursClashButNotWithTheirOwnTasks() {
        val s = DayTypes.set(st, wed, "c", ref)
        assertEquals("College day", ScheduleRules.clashesForTask(s, Task("x", "Dentist", dueDate = wed, dueTime = "10:00"), ref).single().b.title)
        assertTrue(ScheduleRules.clashesForTask(s, s.tasks.first { it.title == "Bus" }, ref).isEmpty())
        assertEquals(0, ScheduleRules.scheduleHealth(s, wed, wed, ref).causes.size)
    }

    @Test fun twoDevicesAgree() {
        val a = DayTypes.set(st, wed, "c", ref); val b = DayTypes.set(DayTypes.set(st, wed, "c", ref), "2027-01-08", "c", ref)
        val m = StateMerge.merge(st.toJson(), a.toJson(), b.toJson()).toState()
        assertEquals("no task twice", 4, m.tasks.size - 1); assertEquals(setOf(wed, "2027-01-08"), m.tasks.first { it.id == "g" }.skips!!.keys); assertEquals(2, m.days.size)
        assertEquals("undo", st, StateMerge.back(st, a, a)); assertNull(DayTypes.on(StateMerge.back(st, a, b), wed))
    }
}
