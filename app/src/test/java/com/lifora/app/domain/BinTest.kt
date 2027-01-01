package com.lifora.app.domain

import com.lifora.app.core.StateMerge
import com.lifora.app.core.over
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.data.DriveFiles
import com.lifora.app.model.Attachment
import com.lifora.app.model.DayTask
import com.lifora.app.model.DayType
import com.lifora.app.model.Goal
import com.lifora.app.model.GoalNumber
import com.lifora.app.model.Habit
import com.lifora.app.model.Plan
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.Wish
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What assistants deleted comes back whole, on every device. */
class BinTest {
    private val st = State(
        goals = listOf(Goal("g", "Fit", "#111111")), plans = listOf(Plan("p", "Trip", "2026-12-01")),
        habits = listOf(Habit("h1", "Run", "#111111", goalId = "g", log = mapOf("2026-12-01" to 1)), Habit("h2", "Read", "#111111")),
        tasks = listOf(Task("a", "A", goalId = "g"), Task("b", "B", planId = "p", blockedBy = listOf("a")), Task("c", "C", planId = "p"), Task("d", "D", attachments = listOf(Attachment("f", "x.pdf", "application/pdf", 1, "2026-12-01")))),
        bucket = listOf(Wish("w", "Run a marathon", goalId = "g"), Wish("w2", "See Japan")),
    )
    private fun State.gone(vararg ids: String, entry: String = "e") = Bin.delete(this, ids.toSet(), entry, "2026-12-01T00:00:00Z", "Claude")
    private fun merge(base: State, local: State, server: State) = StateMerge.copies(base.toJson(), local.toJson(), server.toJson()).toState()

    @Test fun `everything comes back to its place with its links`() {
        for (ids in listOf(arrayOf("g"), arrayOf("a"), arrayOf("p", "b", "c"), arrayOf("h1", "g", "a", "d"), arrayOf("p"))) {
            val without = st.gone(*ids)
            assertTrue(without.tasks.none { it.id in ids || it.goalId in ids || it.planId in ids || it.blockedBy.orEmpty().any { b -> b in ids } } && without.habits.none { it.goalId in ids } && without.bucket.none { it.goalId in ids })
            assertEquals(st, Bin.restore(without, "e"))
        }
        assertEquals("a saved copy keeps it", st.gone("g", "a"), st.gone("g", "a").toJson().toState())
    }

    @Test fun `one thing at a time and in any order`() {
        val without = st.gone("g", entry = "1").gone("h1", "a", entry = "2")
        val one = Bin.restore(without, "2", "h1")
        assertEquals(setOf("h1", "h2"), one.habits.map { it.id }.toSet()); assertEquals(listOf("a"), one.bin.first { it.id == "2" }.tasks.map { it.id })
        assertEquals(st, Bin.restore(Bin.restore(one, "1"), "2"))
        assertEquals(st, Bin.restore(Bin.restore(without, "1"), "2"))
        // the goal was deleted for good: nothing names it any more
        assertEquals(null, Bin.restore(without.copy(bin = without.bin.filter { it.id == "2" }.map { b -> b.copy(habits = b.habits.map { it.copy(goalId = "g") }) }), "2").habits.first { it.id == "h1" }.goalId)
        val plan = st.gone("p", "b", "c")
        assertEquals(listOf("Trip"), Bin.rows(plan.bin.single()).map { it.name }); assertEquals(st, Bin.restore(plan, "e", "p"))
    }

    @Test fun `what was changed since stays`() {
        val now = st.gone("g").let { s -> s.copy(tasks = s.tasks.map { if (it.id == "a") it.copy(goalId = "other", title = "Mine") else it } + Task("new", "New")) }
        val back = Bin.restore(now, "e")
        assertEquals("other", back.tasks.first { it.id == "a" }.goalId); assertEquals("Mine", back.tasks.first { it.id == "a" }.title); assertTrue(back.tasks.any { it.id == "new" }); assertEquals("g", back.habits.first().goalId)
    }

    @Test fun `a wish keeps the goal it became, unless that is gone for good`() {
        val gone = st.gone("g"); val ticked = st.copy(bucket = st.bucket.map { if (it.id == "w") it.copy(note = "Mine") else it })
        val met = merge(st, ticked, gone)
        assertEquals(null to "Mine", met.bucket.first().let { it.goalId to it.note }); assertEquals(ticked.bucket, Bin.restore(met, "e").bucket)
        val other = gone.copy(bucket = gone.bucket.map { if (it.id == "w") it.copy(goalId = "other") else it })
        assertEquals("other", Bin.restore(other, "e").bucket.first().goalId)
        assertEquals(null, Bin.empty(st.copy(goals = emptyList(), bin = gone.bin), setOf("e")).bucket.first().goalId)
    }

    @Test fun `a stack of habits is whole again, and a date that was moved stands by itself`() {
        val stack = st.copy(habits = st.habits.map { if (it.id == "h2") it.copy(after = "h1") else it })
        val without = stack.gone("h1")
        assertEquals(null, Habits.before(without.habits.single(), without.habits)); assertEquals(stack, Bin.restore(without, "e"))
        val week = Task("r", "Class", dueDate = "2026-12-07", recurrence = Recurrence(1, "week"))
        val (series, single) = OneDate.move(week, "2026-12-14", "2026-12-16", ref = "2026-12-07")
        val moved = st.copy(tasks = st.tasks + series + single!!)
        val left = moved.gone("r")
        assertTrue(left.tasks.any { it.id == single.id }); assertEquals(moved, Bin.restore(left, "e")); assertEquals(setOf("2026-12-14"), Bin.restore(left, "e").tasks.first { it.id == "r" }.skips!!.keys)
    }

    @Test fun `day types while something is deleted`() {
        val ref = "2027-01-04"; val wed = "2027-01-06"; val fri = "2027-01-08"
        val college = DayType("c", "College day", tasks = listOf(DayTask("bus", "Bus", "06:15")), leaveOut = mapOf("gym" to 1))
        val plain = st.copy(tasks = st.tasks + Task("gym", "Gym", dueDate = ref, recurrence = Recurrence(1, "day"), createdAt = ref), dayTypes = listOf(college, DayType("f", "Free day")))
        val s = DayTypes.set(plain, wed, "c", ref)
        fun State.gym() = tasks.first { it.id == "gym" }.skips?.keys.orEmpty()
        assertEquals("nothing changed meanwhile", s, Bin.restore(s.gone("gym"), "e"))
        // the day became a usual one, and another one a college day
        val other = DayTypes.set(DayTypes.set(s.gone("gym"), wed, null, ref), fri, "c", ref)
        val back = Bin.restore(other, "e")
        assertEquals(setOf(fri), back.gym()); assertEquals(setOf("gym"), back.days.single().left!!.keys)
        assertEquals("and that can be taken back", emptySet<String>(), DayTypes.set(back, fri, null, ref).gym())
        // the same when the change of another device brings it back
        val noted = s.copy(tasks = s.tasks.map { if (it.id == "gym") it.copy(notes = "Mine") else it })
        for (out in listOf(merge(s, other, noted))) { assertEquals("Mine", out.tasks.first { it.id == "gym" }.notes); assertEquals(setOf(fri), out.gym()) }
        // a deleted task of the day, with the person's words in it, is not made anew over its copy
        val bus = s.tasks.first { it.title == "Bus" }
        val wrote = s.copy(tasks = s.tasks.map { if (it.id == bus.id) it.copy(notes = "Line 5") else it }).gone(bus.id)
        val again = DayTypes.set(DayTypes.set(wrote, wed, null, ref), wed, "c", ref)
        assertTrue(again.tasks.none { it.title == "Bus" }); assertEquals("Line 5", Bin.restore(again, "e").tasks.single { it.title == "Bus" }.notes)
    }

    @Test fun `a goal comes back with its numbers and weeks`() {
        val s = st.copy(goals = listOf(st.goals.single().copy(numbers = listOf(GoalNumber("n", "Weight", "kg", 80.0, 70.0, mapOf("2026-12-01" to 78.5))), scoreWeeks = 8)))
        assertEquals(s, Bin.restore(s.gone("g").toJson().toState(), "e"))
    }

    @Test fun `files stay as long as they can come back`() = assertEquals(setOf("f"), DriveFiles.ids(st.gone("d")))

    @Test fun `ticks made offline on another device are in what comes back`() {
        val ticked = st.copy(habits = st.habits.map { if (it.id == "h1") it.copy(log = it.log + ("2026-12-02" to 1)) else it })
        // the phone was offline and meets the delete
        val phone = merge(st, ticked, st.gone("h1"))
        assertTrue(phone.habits.none { it.id == "h1" }); assertEquals(ticked.habits, Bin.restore(phone, "e").habits)
        // the phone was first: its change wins over the delete, and the bin does not offer it a second time
        val computer = merge(st, st.gone("h1"), ticked)
        assertTrue(computer.habits.any { it.id == "h1" && it.log.size == 2 }); assertTrue(Bin.shown(computer).isEmpty()); assertEquals(computer.habits, Bin.restore(computer, "e").habits)
    }

    @Test fun `two devices put things back`() {
        val gone = st.gone("h1", "a")
        val both = merge(gone, Bin.restore(gone, "e", "h1"), Bin.restore(gone, "e", "a"))
        assertEquals(st.habits.toSet(), both.habits.toSet()); assertEquals(st.tasks.toSet(), both.tasks.toSet()); assertTrue(Bin.shown(both).isEmpty())
        // one empties the bin while the other puts something back
        val kept = merge(gone, gone.copy(bin = emptyList()), Bin.restore(gone, "e", "h1"))
        assertTrue(kept.habits.any { it.id == "h1" })
        val kept2 = merge(gone, Bin.restore(gone, "e", "h1"), gone.copy(bin = emptyList()))
        assertTrue(kept2.habits.any { it.id == "h1" }); assertTrue(Bin.shown(kept2).none { b -> b.habits.isNotEmpty() })
    }

    private fun State.habit(f: (Habit) -> Habit) = copy(habits = habits.map { if (it.id == "h1") f(it) else it })
    private fun Habit.tick(day: String) = copy(log = log + (day to 1))

    @Test fun `an undo here does not lose what another device ticked meanwhile`() {
        val gone = st.gone("h1"); val phone = merge(st, st.habit { it.tick("2026-12-02") }, gone)
        for (out in listOf(merge(gone, Bin.restore(gone, "e"), phone), merge(gone, phone, Bin.restore(gone, "e")))) {
            assertEquals(setOf("2026-12-01", "2026-12-02"), out.habits.first { it.id == "h1" }.log.keys); assertTrue(out.bin.isEmpty())
        }
        // ticked here before it was deleted, and there
        assertEquals(3, merge(st, st.habit { it.tick("2026-12-03") }.gone("h1"), st.habit { it.tick("2026-12-02") }).habits.first { it.id == "h1" }.log.size)
    }

    @Test fun `what comes back through another device has its links and is out of the bin`() {
        val noted = st.copy(goals = st.goals.map { it.copy(note = "Mine") })
        for (out in listOf(merge(st, st.gone("g", "d"), noted))) {
            assertEquals("Mine", out.goals.single().note); assertEquals("g", out.tasks.first { it.id == "a" }.goalId); assertEquals("g", out.habits.first { it.id == "h1" }.goalId)
            assertEquals(setOf("d"), Bin.ids(out.bin.single()))
        }
    }

    @Test fun `deleted for good stays so although the other device put one back`() {
        val gone = st.gone("h1", "a", "d")
        for (out in listOf(merge(gone, gone.copy(bin = emptyList()), Bin.restore(gone, "e", "h1")), merge(gone, Bin.restore(gone, "e", "h1"), gone.copy(bin = emptyList())))) {
            assertTrue(out.bin.isEmpty()); assertTrue(out.habits.any { it.id == "h1" }); assertTrue(out.tasks.none { it.id == "a" })
        }
    }

    @Test fun `fields of a newer version come back too`() {
        fun JsonObject.task(id: String) = this["tasks"]!!.jsonArray.map { it.jsonObject }.first { it["id"]!!.jsonPrimitive.content == id }
        val raw = st.toJson().let { o -> JsonObject(o + ("tasks" to JsonArray(o["tasks"]!!.jsonArray.map { JsonObject(it.jsonObject + ("later" to JsonPrimitive("x"))) }))) }
        val gone = st.gone("a").over(raw)
        assertEquals("x", gone["bin"]!!.jsonArray[0].jsonObject.task("a")["later"]!!.jsonPrimitive.content)
        assertEquals("x", Bin.restore(gone.toState(), "e").over(gone).task("a")["later"]!!.jsonPrimitive.content)
        assertEquals("both steps before it was written", "x", Bin.restore(st.gone("a"), "e").over(raw).task("a")["later"]!!.jsonPrimitive.content)
    }

    @Test fun `no circle of waiting tasks and no amount in the old currency`() {
        // b waits for a; a is deleted, then the person makes a's own blocker d wait for b
        val from = st.copy(tasks = st.tasks.map { if (it.id == "a") it.copy(blockedBy = listOf("d"), amount = 100.0) else it })
        val now = from.gone("a").let { s -> s.copy(tasks = s.tasks.map { if (it.id == "d") it.copy(blockedBy = listOf("b")) else it }) }
        val back = Bin.restore(now, "e").tasks.associateBy { it.id }
        assertEquals(listOf("d"), back.getValue("a").blockedBy); assertEquals(listOf("b"), back.getValue("d").blockedBy); assertEquals(null, back.getValue("b").blockedBy)
        val euro = Foreigns.convert(from.gone("a"), "EUR", 0.01)
        assertEquals(1.0, Bin.restore(euro, "e").tasks.first { it.id == "a" }.amount!!, 0.0); assertEquals(3, euro.tasks.size)
    }

    @Test fun `what was hidden meanwhile is not named`() {
        val out = merge(st, st.habit { it.copy(hidden = true) }, st.gone("h1"))
        assertEquals(listOf(Bin.HIDDEN), Bin.rows(out.bin.single()).map { it.name }); assertEquals(true, Bin.restore(out, "e").habits.first { it.id == "h1" }.hidden)
    }

    @Test fun `an old copy in the bin never wins over what the person wrote since`() {
        // an older Lifora merged: the habit is in its list and in the bin
        val both = st.gone("h1").copy(habits = st.habits.map { if (it.id == "h1") it.copy(name = "Mine").tick("2026-12-05") else it })
        for (out in listOf(merge(both, both, both), merge(both, both.copy(tasks = both.tasks.drop(1)), both), StateRules.normalize(both))) {
            val h = out.habits.first { it.id == "h1" }; assertEquals("Mine", h.name); assertEquals(2, h.log.size); assertTrue(out.bin.isEmpty())
        }
        // the person deleted it here, another device's assistant as well, then the person pressed Undo
        val mine = st.copy(habits = st.habits.drop(1)); val live = merge(st, mine, st.gone("h1"))
        val undone = StateMerge.back(st, mine, live)
        assertEquals(setOf("h1", "h2"), undone.habits.map { it.id }.toSet()); assertTrue(undone.bin.isEmpty())
    }

    @Test fun `nothing names what was deleted for good`() {
        val one = Bin.restore(st.gone("g", "a", "p"), "e", "a")
        assertEquals("g", one.tasks.first { it.id == "a" }.goalId)
        val out = Bin.empty(one, setOf("e"))
        assertEquals(null, out.tasks.first { it.id == "a" }.goalId); assertTrue(out.bin.isEmpty())
    }

    /** Random edits, deletes, restores and ticks on two devices: after they met, both have the same, nothing is twice and no tick is lost. */
    @Test fun `many random steps on two devices`() {
        val r = kotlin.random.Random(7)
        repeat(400) { round ->
            var n = 0
            fun steps(from: State, who: String) = (1..r.nextInt(1, 6)).fold(from) { s, _ ->
                when (r.nextInt(5)) {
                    0 -> s.gone(*(s.habits.map { it.id } + s.tasks.map { it.id } + s.goals.map { it.id }).shuffled(r).take(2).toTypedArray(), entry = "$round-$who-${n++}")
                    1 -> s.bin.randomOrNull(r)?.let { b -> Bin.restore(s, b.id, if (r.nextBoolean()) null else Bin.rows(b).first().id) } ?: s
                    else -> s.copy(habits = s.habits.map { if (r.nextBoolean()) it.tick("$who-${n++}") else it })
                }
            }
            fun ticks(s: State) = (s.habits + s.bin.flatMap { it.habits }).groupBy { it.id }.mapValues { (_, l) -> l.flatMap { it.log.keys }.toSet() }
            val base = steps(st, "0"); val a = steps(base, "a"); val b = steps(base, "b")
            val first = merge(base, a, b); val second = merge(b, b, first)
            assertEquals(first, second)
            val all = first.habits.map { it.id } + first.tasks.map { it.id } + first.goals.map { it.id } + first.bin.flatMap { Bin.ids(it) }
            assertEquals("round $round: nothing twice and nothing gone", setOf("h1", "h2", "a", "b", "c", "d", "g").sorted(), all.sorted())
            assertTrue("round $round: no wish names a goal that is not there", first.bucket.all { w -> w.goalId == null || first.goals.any { it.id == w.goalId } })
            for (id in listOf("h1", "h2")) assertEquals("round $round $id", ticks(a).getValue(id) + ticks(b).getValue(id), ticks(first).getValue(id))
        }
    }
}
