package com.lifora.app

import com.lifora.app.assist.Allowed
import com.lifora.app.assist.AssistApps
import com.lifora.app.assist.AssistError
import com.lifora.app.assist.AssistTools
import com.lifora.app.assist.Assistant
import com.lifora.app.assist.Assistants
import com.lifora.app.assist.Bridge
import com.lifora.app.assist.ClaudeApp
import com.lifora.app.assist.Door
import com.lifora.app.assist.OtherApp
import com.lifora.app.core.toJson
import com.lifora.app.domain.Bin
import com.lifora.app.domain.Dates
import com.lifora.app.domain.DayTypes
import com.lifora.app.domain.Sample
import com.lifora.app.model.State
import com.lifora.app.model.TaskStatus
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.UiPrefs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/** AI assistants: what the tools do, what they never say, and the whole way from a message of an assistant to the data and back. */
class AssistTest {
    private val sample = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
    private val all = Allowed(true, true, true, true)

    private val home = Files.createTempDirectory("home").toFile()
    private val claude = object : OtherApp { val did = mutableListOf<String>(); override fun stop() { did += "stop" }; override fun start(): Boolean { did += "start"; return true } }
    private fun fake(dir: File, exe: String = "/opt/lifora/bin/Lifora") = AssistApps(dir, home, exe, { if (it == "APPDATA") File(home, "roaming").path else if (it == "XDG_CONFIG_HOME") File(home, "roaming").path else null }, claude)
    @Before fun ownHome() { Assistants.apps = { fake(it) } }
    @After fun back() { Assistants.apps = { AssistApps(it) }; AppLock.clear(UiPrefs(null)); Assistants.clock = System::currentTimeMillis; Assistants.wait = Assistants.WAIT_MS; Dates.clock = { LocalDate.now() } }

    private fun args(s: String) = Json.parseToJsonElement(s) as JsonObject
    private fun run(st: State, tool: String, s: String = "{}", may: Allowed = all) = AssistTools.find(tool)!!.run(AssistTools.Call(st, args(s), may))
    @Test fun habitsCanBeStacked() {
        val (a, b) = sample.habits.filter { it.archived != true && it.cue == null }
        var st = run(sample, "save_habit", """{"id":"${b.id}","after_habit":"${a.name}","note":"One page is enough"}""").state
        fun now() = st.habits.first { it.id == b.id }
        assertEquals(a.id, now().after); assertEquals("One page is enough", now().note)
        assertTrue(a.name in run(st, "list_habits").text.substringAfter("after_habit"))
        assertTrue("already comes after" in wrong(st, "save_habit", """{"id":"${a.id}","after_habit":"${b.name}"}"""))
        wrong(st, "save_habit", """{"id":"${a.id}","after_habit":"${a.id}"}"""); wrong(st, "save_habit", """{"id":"${a.id}","after_habit":"No such habit"}""")
        wrong(st, "save_habit", """{"name":"x","after_habit":"${a.name}","cue":"After lunch"}""")
        // the name of a hidden habit is not said
        val secret = st.copy(habits = st.habits.map { if (it.id == a.id) it.copy(name = "Secret habit", hidden = true) else it })
        assertFalse("Secret" in run(secret, "list_habits").text)
        wrong(secret, "save_habit", """{"id":"${b.id}","after_habit":"Secret habit"}""")
        st = run(st, "save_habit", """{"id":"${b.id}","cue":"After lunch"}""").state
        assertEquals("After lunch", now().cue); assertNull("a cue takes the place of the habit", now().after)
        st = run(st, "save_habit", """{"id":"${b.id}","cue":"","note":""}""").state
        assertNull(now().cue); assertNull(now().note); assertEquals(b, now())
    }

    private fun wrong(st: State, tool: String, s: String, may: Allowed = all): String = try { run(st, tool, s, may); fail("$tool $s should not work"); "" } catch (e: AssistError) { e.message!! }

    /* ---------- the tools ---------- */

    @Test fun tasksAreAddedAsInTheForm() {
        val t = Dates.today()
        val st = run(sample, "add_tasks", """{"tasks":[{"title":"Call the bank"},{"title":"Water plants","repeat":{"unit":"week","every":2},"due_date":"$t","due_time":"09:30","steps":["a","b"],"tags":["Home"]}]}""").state
        val (bank, water) = listOf("Call the bank", "Water plants").map { n -> st.tasks.first { it.title == n } }
        assertEquals("without a date it waits in the inbox", true, bank.inbox); assertEquals(sample.settings.taskReminders, bank.reminders)
        assertEquals(2, water.recurrence!!.every); assertNotNull(water.recurrence!!.anchorDay); assertEquals(listOf("a", "b"), water.steps!!.map { it.title }); assertNull(water.inbox)
        val plan = run(sample, "add_tasks", """{"plan_name":"Trip","tasks":[{"title":"Tickets","due_date":"$t"},{"title":"Pack","due_date":"${Dates.addDays(t, 3)}"}]}""").state
        val p = plan.plans.first { it.name == "Trip" }
        assertEquals(listOf(0, 1), plan.tasks.filter { it.planId == p.id }.map { it.planOrder })
    }

    @Test fun aWrongCallChangesNothing() {
        val id = sample.tasks.first { it.status == TaskStatus.ACTIVE }.id
        for (s in listOf("""{"tasks":[]}""", """{"tasks":[{"title":""}]}""", """{"tasks":[{"title":"x","due_date":"2026-02-30"}]}""", """{"tasks":[{"title":"x","due_time":"25:00"}]}""", """{"tasks":[{"title":"x","colour":"red"}]}""",
            """{"tasks":[{"title":"x","area":"No such area"}]}""", """{"plan_name":"P","tasks":[{"title":"x"}]}""", """{"tasks":["x"]}""", """{"tasks":[${List(51) { """{"title":"x"}""" }.joinToString(",")}]}""")) wrong(sample, "add_tasks", s)
        wrong(sample, "change_tasks", """{"changes":[{"id":"$id","title":"y"},{"id":"nobody","title":"y"}]}""")
        wrong(sample, "finish_tasks", """{"ids":["$id"],"date":"${Dates.addDays(Dates.today(), 1)}"}""")
        for (a in listOf("0", "-5", "\"abc\"", "1e400")) wrong(sample, "add_money_entries", """{"entries":[{"amount":$a}]}""")
        wrong(sample, "add_money_entries", """{"entries":[{"amount":5,"date":"${Dates.addDays(Dates.today(), 1)}"}]}""")
    }

    @Test fun aTaskIsChangedAndFinished() {
        val t = sample.tasks.first { it.status == TaskStatus.ACTIVE && it.recurrence == null && it.dueDate != null && com.lifora.app.domain.TaskFlow.openBlockers(it, sample.tasks).isEmpty() }
        val later = Dates.addDays(t.dueDate!!, 5)
        val st = run(sample, "change_tasks", """{"changes":[{"id":"${t.id}","due_date":"$later","notes":"Take the papers","add_steps":["one"]}]}""").state.tasks.first { it.id == t.id }
        assertEquals(later, st.dueDate); assertEquals("Take the papers", st.notes); assertEquals("one", st.steps!!.last().title); assertEquals(t.title, st.title)
        assertNull(run(sample, "change_tasks", """{"changes":[{"id":"${t.id}","due_date":""}]}""").state.tasks.first { it.id == t.id }.dueDate)
        val done = run(sample, "finish_tasks", """{"ids":["${t.id}"]}""").state
        assertEquals(TaskStatus.DONE, done.tasks.first { it.id == t.id }.status)
        assertTrue("done already" in wrong(done, "finish_tasks", """{"ids":["${t.id}"]}"""))
    }

    @Test fun oneDateOfARepeatingTask() {
        val t = Dates.today(); val next = Dates.addDays(t, 7); val to = Dates.addDays(t, 9)
        val st = State(tasks = listOf(com.lifora.app.model.Task("w", "Class", dueDate = t, dueTime = "09:00", recurrence = com.lifora.app.model.Recurrence(1, "week"))))
        val skipped = run(st, "change_one_date", """{"id":"w","date":"$next","skip":true}""")
        assertEquals(setOf(next), skipped.state.tasks.single().skips!!.keys); assertEquals(t, skipped.state.tasks.single().dueDate); assertTrue("left_out_dates" in skipped.text)
        val moved = run(st, "change_one_date", """{"id":"w","date":"$next","move_to":"$to","time":"11:00"}""").state
        assertEquals(to to "11:00", moved.tasks.first { it.id != "w" }.let { it.dueDate to it.dueTime }); assertEquals(t, moved.tasks.first { it.id == "w" }.dueDate)
        assertEquals("only the time", next to "10:00", run(st, "change_one_date", """{"id":"w","date":"$next","time":"10:00"}""").state.tasks.first { it.id != "w" }.let { it.dueDate to it.dueTime })
        for (a in listOf(""""date":"$next"""", """"date":"$next","skip":true,"move_to":"$to"""", """"date":"$to","skip":true""", """"skip":true""")) wrong(st, "change_one_date", """{"id":"w",$a}""")
        wrong(st.copy(tasks = st.tasks.map { it.copy(recurrence = null) }), "change_one_date", """{"id":"w","date":"$t","skip":true}""")
    }

    @Test fun weeklyScoreOfAGoal() {
        val t = Dates.today(); val h = com.lifora.app.model.Habit("h", "Run", "#000000", goalId = "g", createdAt = t, log = mapOf(t to 1))
        val st = State(goals = listOf(com.lifora.app.model.Goal("g", "Fit", "#000000")), habits = listOf(h))
        assertTrue("\"percent\":100" in run(st, "list_goals").text); assertEquals(12, run(st, "save_goal", """{"id":"g","score_weeks":12}""").state.goals[0].scoreWeeks)
        wrong(st, "save_goal", """{"id":"g","score_weeks":0}""")
    }

    @Test fun numbersOfAGoal() {
        val t = Dates.today(); val st = State(goals = listOf(com.lifora.app.model.Goal("g", "Run", "#000000")))
        val a = run(st, "save_goal_number", """{"goal_id":"g","name":"Longest run","unit":"km","target":5,"value":3}""").state
        val b = run(a, "save_goal_number", """{"goal_id":"g","name":"longest RUN","value":3.5,"date":"${Dates.addDays(t, -1)}"}""").state
        assertEquals(mapOf(t to 3.0, Dates.addDays(t, -1) to 3.5), b.goals[0].numbers!!.single().log); assertTrue("\"now\":3" in run(b, "list_goals").text)
        for (x in listOf(""""name":"Weight","value":3""", """"name":"Longest run"""", """"name":"Longest run","value":"much"""", """"name":"Longest run","value":4,"date":"${Dates.addDays(t, 1)}"""", """"name":"Longest run","target":0""")) wrong(a, "save_goal_number", """{"goal_id":"g",$x}""")
    }

    @Test fun dayTypes() {
        val t = Dates.today(); val on = Dates.addDays(t, 2)
        val st = State(tasks = listOf(com.lifora.app.model.Task("g", "Gym", dueDate = t, recurrence = com.lifora.app.model.Recurrence(1, "day"))))
        val made = run(st, "save_day_type", """{"name":"College day","busy_from":"06:00","busy_to":"17:00","tasks":[{"title":"Pack my bag","time":"05:30"}],"leave_out":["g"]}""").state
        val set = run(made, "set_day_types", """{"days":[{"date":"$on","type":"college day"}]}""").state
        assertEquals(on to "05:30", set.tasks.first { it.title == "Pack my bag" }.let { it.dueDate to it.dueTime }); assertEquals(setOf(on), set.tasks.first { it.id == "g" }.skips!!.keys)
        assertTrue("College day" in run(set, "get_overview").text); assertTrue("\"day_types\"" in run(set, "get_calendar").text)
        val id = made.dayTypes.single().id
        assertEquals("the same title stays the same task", made.dayTypes.single().tasks[0].id, run(set, "save_day_type", """{"id":"$id","tasks":[{"title":"Pack my bag","time":"05:45"}]}""").state.dayTypes.single().tasks[0].id)
        assertEquals(made.tasks.size, run(set, "set_day_types", """{"days":[{"date":"$on","type":""}]}""").state.tasks.size)
        for (a in listOf("""{"date":"$on","type":"Nothing"}""", """{"date":"${Dates.addDays(t, -1)}","type":"College day"}""", """{"date":"$on"}""")) wrong(made, "set_day_types", """{"days":[$a]}""")
        for (a in listOf(""""name":"college DAY"""", """"name":"x","busy_from":"09:00"""", """"name":"x","busy_from":"09:00","busy_to":"08:00"""", """"name":"x","leave_out":["nobody"]""")) wrong(made, "save_day_type", "{$a}")
    }

    @Test fun theBucketListIsFilledAndChanged() {
        val t = Dates.today(); val year = Dates.clock().year
        val st = run(State(), "add_bucket_items", """{"items":[{"name":"See the northern lights","when":"this_year","rough_cost":90000,"note":"In winter"},{"name":"Learn to swim"},{"name":"Run 5 km","done":true}]}""").state
        val (lights, swim, ran) = st.bucket
        assertEquals(year, lights.year); assertEquals(90000.0, lights.cost!!, 0.0); assertEquals("In winter", lights.note); assertNull(swim.year); assertNull(swim.cost); assertEquals(t, swim.createdAt); assertEquals(t, ran.doneAt)
        val now = run(st, "change_bucket_items", """{"changes":[{"id":"${swim.id}","when":"this_year","done":true},{"id":"${lights.id}","when":"someday","note":"","rough_cost":0,"name":"Northern lights"}]}""").state.bucket
        assertEquals(t to year, now[1].let { it.doneAt to it.year }); assertEquals(lights.copy(name = "Northern lights", year = null, note = null, cost = null), now[0])
        val old = st.copy(bucket = st.bucket.map { if (it.id == ran.id) it.copy(doneAt = "2020-01-01", year = 2020) else it })
        assertEquals("the day it was done and an earlier year stay", old.bucket, run(old, "change_bucket_items", """{"changes":[{"id":"${ran.id}","done":true,"when":"this_year"}]}""").state.bucket)
        for (a in listOf("""{"name":""}""", """{"name":"x","when":"2030"}""", """{"name":"x","rough_cost":-1}""", """{"name":"x","goal":"y"}""", """{"note":"x"}""")) wrong(st, "add_bucket_items", """{"items":[{"name":"good"},$a]}""")
        wrong(st, "change_bucket_items", """{"changes":[{"id":"${swim.id}","name":"y"},{"id":"nobody","name":"y"}]}""")
    }

    @Test fun roughCostsNeedTheMoneySwitches() {
        val w = com.lifora.app.model.Wish("w", "Trek", cost = 4711.0); val st = State(bucket = listOf(w)); val no = Allowed()
        assertTrue("\"rough_cost\":4711" in run(st, "list_bucket_list").text); assertFalse("4711" in run(st, "list_bucket_list", may = no).text)
        for ((tool, a) in listOf("add_bucket_items" to """{"items":[{"name":"x","rough_cost":5}]}""", "change_bucket_items" to """{"changes":[{"id":"w","rough_cost":5}]}""", "make_bucket_goal" to """{"id":"w","save_for_it":true}""")) wrong(st, tool, a, no).let { assertTrue(it, "not allowed" in it && "4711" !in it) }
        assertEquals(4711.0, run(st, "change_bucket_items", """{"changes":[{"id":"w","name":"Long trek"}]}""", no).state.bucket[0].cost!!, 0.0)
        // one that may write but not read cannot find it out by trying
        val blind = Allowed(addMoney = true)
        fun tried(n: Int) = run(st, "change_bucket_items", """{"changes":[{"id":"w","rough_cost":$n}]}""", blind)
        assertEquals(tried(5).text, tried(4711).text); assertEquals(tried(5).did, tried(4711).did)
        assertFalse("4711" in run(st, "make_bucket_goal", """{"id":"w","save_for_it":true}""", blind).text)
    }

    @Test fun aBucketListItemBecomesAGoal() {
        val st = State(bucket = listOf(com.lifora.app.model.Wish("w", "Trek", note = "Train first", cost = 500.0), com.lifora.app.model.Wish("d", "Done", doneAt = "2026-01-01"), com.lifora.app.model.Wish("f", "Free")))
        val day = Dates.addDays(Dates.today(), 90)
        val made = run(st, "make_bucket_goal", """{"id":"w","target_date":"$day","save_for_it":true}""").state; val g = made.goals.single()
        assertEquals(listOf("Trek", "Train first", day), listOf(g.name, g.note, g.targetDate)); assertEquals(g.id, made.bucket[0].goalId); assertEquals(500.0, made.savingsGoals.single { it.id == g.savingsGoalId }.target, 0.0)
        assertTrue(run(st, "make_bucket_goal", """{"id":"w"}""", Allowed()).state.let { it.savingsGoals.isEmpty() && it.goals.size == 1 })
        assertEquals("the goal is reached, so is the wish", Dates.today(), run(made, "save_goal", """{"id":"${g.id}","done":true}""").state.bucket[0].doneAt)
        wrong(made, "make_bucket_goal", """{"id":"w"}"""); wrong(st, "make_bucket_goal", """{"id":"d"}"""); wrong(st, "make_bucket_goal", """{"id":"f","save_for_it":true}"""); wrong(st, "make_bucket_goal", """{"id":"nobody"}""")
        assertEquals("all of it is taken back", st to 0, Assistants.without(made, Assistants.changed(st.json(), made.json())))
    }

    @Test fun topListsAreMadeAndReordered() {
        val st = run(State(), "save_top_list", """{"name":"Books","size":3,"items":["A","B","C"]}""").state; val l = st.topLists.single()
        fun names(s: State) = com.lifora.app.domain.TopLists.ranked(s.topLists.single()).map { it.name }
        fun change(a: String) = run(st, "save_top_list", """{"id":"${l.id}",$a}""")
        assertEquals(listOf("A", "B", "C"), names(st)); assertEquals(3, l.size)
        val moved = change(""""items":["c","New"]""")
        assertEquals("nothing is lost, and C keeps its name", listOf("C", "New", "A", "B"), names(moved.state)); assertTrue("\"just_below\":[{\"place\":4,\"name\":\"B\"}]" in moved.text)
        assertEquals("the same item, moved", l.items.first { it.name == "C" }.id, moved.state.topLists[0].items.first { it.name == "C" }.id)
        assertEquals(st to 0, Assistants.without(moved.state, Assistants.changed(st.json(), moved.state.json())))
        change(""""name":"Best books","size":5,"rename_items":[{"from":"a","to":"A Tale"}]""").state.let { assertEquals(listOf("A Tale", "B", "C"), names(it)); assertEquals("Best books" to 5, it.topLists[0].let { x -> x.name to x.size }) }
        assertEquals("an empty list of items takes nothing out", st, change(""""items":[]""").state)
        assertEquals("more than five need the longest", 10, run(State(), "save_top_list", """{"name":"Films","items":["1","2","3","4","5","6"]}""").state.topLists[0].size)
        for (a in listOf(""""size":4""", """"name":""""", """"items":["x","X"]""", """"rename_items":[{"from":"Z","to":"Y"}]""", """"rename_items":[{"from":"A","to":"b"}]""")) wrong(st, "save_top_list", """{"id":"${l.id}",$a}""")
        wrong(st, "save_top_list", """{"name":"books"}"""); wrong(st, "save_top_list", """{"id":"nobody","name":"x"}"""); wrong(st, "save_top_list", """{"items":["x"]}""")
        assertTrue("Books" in run(st, "list_top_lists").text)
    }

    @Test fun hiddenThingsDoNotExist() {
        val t = sample.tasks.first { it.status == TaskStatus.ACTIVE }; val h = sample.habits.first { it.archived != true }
        val c = com.lifora.app.model.Completion("c1", Dates.today(), Dates.today(), cost = 4711.0)
        val st = sample.copy(tasks = sample.tasks.map { if (it.id == t.id) it.copy(title = "Secret thing", hidden = true, history = listOf(c)) else it }, habits = sample.habits.map { if (it.id == h.id) it.copy(name = "Secret habit", hidden = true) else it })
        for (tool in AssistTools.ALL.filter { !it.changes }) run(st, tool.name).text.let { a ->
            for (w in listOf("Secret", t.id, h.id, "idden")) assertFalse("${tool.name} says $w", w in a)
            // the ids of other things are random and can have these four figures in them
            assertFalse("${tool.name} says what it cost", "4711" in a.replace(Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"), ""))
        }
        for (l in listOf("open", "today", "late", "inbox", "waiting", "someday", "done")) assertFalse("Secret" in run(st, "list_tasks", """{"list":"$l","search":"secret"}""").text)
        // the same words as for something that never was
        assertEquals(wrong(st, "finish_tasks", """{"ids":["nobody"]}""").replace("nobody", t.id), wrong(st, "finish_tasks", """{"ids":["${t.id}"]}"""))
        wrong(st, "change_tasks", """{"changes":[{"id":"${t.id}","title":"x"}]}"""); wrong(st, "check_habits", """{"checks":[{"id":"${h.id}"}]}"""); wrong(st, "save_habit", """{"id":"${h.id}","name":"x"}""")
    }

    @Test fun moneyIsOnlySaidWhenAllowed() {
        val st = sample.copy(renewals = listOf(com.lifora.app.model.Renewal("r", "Car insurance", expires = "2027-01-01", number = "POL-998877")))
        val no = Allowed(tasks = true)
        for (tool in AssistTools.ALL.filter { !it.changes && it.need.ok(no) }) run(st, tool.name, may = no).text.let { a -> for (w in listOf("amount", "balance", "\"cost", "rough_cost", "saved\":", "\"kind\":\"subscription", "\"kind\":\"renewal")) assertFalse("${tool.name} says $w", w in a) }
        assertEquals(setOf("get_money", "list_money_entries", "list_renewals", "add_money_entries", "delete_items"), AssistTools.ALL.filter { !it.need.ok(no) }.map { it.name }.toSet())
        for (tool in AssistTools.ALL.filter { !it.changes }) assertFalse("the number of a policy is never said", "998877" in run(st, tool.name).text)
        val acc = st.accounts.first().name
        assertFalse("no names of accounts either", acc in wrong(st, "add_money_entries", """{"entries":[{"amount":5,"account":"Nope"}]}""", Allowed(true, true, false)))
    }

    @Test fun moneyIsAdded() {
        val st = run(sample, "add_money_entries", """{"entries":[{"amount":120.5,"note":"Tea"},{"kind":"received","amount":500,"from":"Ravi"},{"kind":"income","amount":900,"note":"Extra work"}]}""").state
        assertEquals(sample.manualExpenses.size + 1, st.manualExpenses.size); assertEquals(sample.received.size + 1, st.received.size)
        assertEquals(120.5, st.manualExpenses.first { e -> sample.manualExpenses.none { it.id == e.id } }.amount, 0.0)
    }

    /* ---------- taking back ---------- */

    @Test fun undoKeepsWhatThePersonChanged() {
        val t = sample.tasks.first { it.status == TaskStatus.ACTIVE && it.dueDate != null }
        val later = Dates.addDays(t.dueDate!!, 5)
        val after = run(sample, "change_tasks", """{"changes":[{"id":"${t.id}","due_date":"$later","title":"New name"}]}""").state
        val parts = Assistants.changed(sample.json(), after.json())
        assertEquals(1, parts.size)
        assertEquals(sample to 0, Assistants.without(after, parts))
        val mine = after.copy(tasks = after.tasks.map { if (it.id == t.id) it.copy(title = "My name") else it })
        val (st, kept) = Assistants.without(mine, parts)
        assertEquals(1, kept); assertEquals("My name", st.tasks.first { it.id == t.id }.title); assertEquals(t.dueDate, st.tasks.first { it.id == t.id }.dueDate)
        val added = run(sample, "add_tasks", """{"plan_name":"Trip","tasks":[{"title":"A","due_date":"$later"},{"title":"B","due_date":"$later"}]}""").state
        val ps = Assistants.changed(sample.json(), added.json())
        assertEquals(sample to 0, Assistants.without(added, ps))
        val edited = added.copy(tasks = added.tasks.map { if (it.title == "A") it.copy(notes = "mine") else it })
        Assistants.without(edited, ps).let { (s, k) -> assertEquals("A and its plan stay", 2, k); assertTrue(s.tasks.any { it.title == "A" }); assertTrue(s.tasks.none { it.title == "B" }); assertTrue(s.plans.any { it.name == "Trip" }) }
    }

    @Test fun undoBringsBackWhatADayTypeTookAway() {
        val on = Dates.addDays(Dates.today(), 2)
        val st = run(run(State(tasks = listOf(com.lifora.app.model.Task("g", "Gym", dueDate = Dates.today(), recurrence = com.lifora.app.model.Recurrence(1, "day")))), "save_day_type", """{"name":"College","tasks":[{"title":"Bus"}],"leave_out":["g"]}""").state, "save_day_type", """{"name":"Free","tasks":[{"title":"Rest"}]}""").state
        fun set(s: State, type: String) = run(s, "set_day_types", """{"days":[{"date":"$on","type":"$type"}]}""").state
        fun undone(was: State, now: State) { val (s, kept) = Assistants.without(now, Assistants.changed(was.json(), now.json())); assertEquals(0, kept); assertEquals(was.tasks.toSet(), s.tasks.toSet()); assertEquals(was.copy(tasks = emptyList()), s.copy(tasks = emptyList())) }
        val college = set(st, "College")
        undone(st, college); undone(college, set(college, "Free")); undone(college, set(college, ""))
        undone(college, run(college, "save_day_type", """{"id":"${st.dayTypes.first { it.name == "College" }.id}","tasks":[],"leave_out":[]}""").state)
        // what the person put in that place meanwhile stays
        val usual = set(college, ""); val parts = Assistants.changed(college.json(), usual.json())
        val mine = DayTypes.set(usual, on, st.dayTypes.first { it.name == "Free" }.id)
        Assistants.without(mine, parts).let { (s, kept) -> assertTrue(kept > 0); assertEquals(mine.days, s.days) }
    }
    /** As [Assistants] writes it. */
    private fun State.json() = toJson()

    /* ---------- the whole way ---------- */

    /** Talks to Lifora as an assistant does. */
    private fun talk(dir: File, key: String, vararg lines: String): List<JsonObject> {
        val out = ByteArrayOutputStream()
        val t = Thread { Bridge(dir, key, out).run(lines.joinToString("\n").byteInputStream()) }.apply { start() }
        t.join(20_000)
        return out.toString(Charsets.UTF_8).lines().filter { it.isNotBlank() }.map { Json.parseToJsonElement(it).jsonObject }
    }
    private fun call(tool: String, a: String = "{}") = """{"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"$tool","arguments":$a}}"""
    private fun JsonObject.said() = this["result"]!!.jsonObject.let { it["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content to it["isError"]!!.jsonPrimitive.boolean }

    @Test fun bothWaysOfTheProtocol() {
        val nowhere = Files.createTempDirectory("nolifora").toFile()
        val old = talk(nowhere, "k", """{"jsonrpc":"2.0","id":0,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"t","version":"1"}}}""", """{"jsonrpc":"2.0","method":"notifications/initialized"}""", """{"jsonrpc":"2.0","id":"a","method":"tools/list"}""", """{"jsonrpc":"2.0","id":2,"method":"nope"}""", "not json", call("get_overview"), call("rm"))
        assertEquals("2025-06-18", old[0]["result"]!!.jsonObject["protocolVersion"]!!.jsonPrimitive.content)
        assertEquals(AssistTools.ALL.size, old[1]["result"]!!.jsonObject["tools"]!!.jsonArray.size); assertFalse("resultType" in old[1]["result"]!!.jsonObject)
        assertEquals("-32601", old[2]["error"]!!.jsonObject["code"]!!.jsonPrimitive.content); assertEquals("-32700", old[3]["error"]!!.jsonObject["code"]!!.jsonPrimitive.content)
        assertTrue(old.any { "result" in it && it["id"]!!.jsonPrimitive.content == "7" && "not open" in it.said().first })
        val meta = """"_meta":{"io.modelcontextprotocol/protocolVersion":"2026-07-28"}"""
        val new = talk(nowhere, "k", """{"jsonrpc":"2.0","id":1,"method":"server/discover","params":{$meta}}""", """{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{$meta}}""", """{"jsonrpc":"2.0","id":3,"method":"tools/list","params":{"_meta":{"io.modelcontextprotocol/protocolVersion":"2099-01-01"}}}""")
        assertEquals("complete", new[0]["result"]!!.jsonObject["resultType"]!!.jsonPrimitive.content); assertTrue("ttlMs" in new[1]["result"]!!.jsonObject)
        assertEquals("-32022", new[2]["error"]!!.jsonObject["code"]!!.jsonPrimitive.content)
    }

    @Test fun fromTheAssistantToTheDataAndBack() = Shot(state = sample).use { s ->
        val dir = s.ctx.filesDir
        assertFalse("nothing listens before the person wants it", Door.note(dir).exists())
        val key = s.onUi { Assistants.newKey(Assistant.CLAUDE) }
        assertTrue(Door.note(dir).exists()); assertFalse("the key is not kept", File(dir, "settings").walk().filter { it.isFile }.any { key in it.readText() })
        fun ask(tool: String, a: String = "{}", k: String = key) = talk(dir, k, call(tool, a)).single().said()

        assertTrue("removed" in ask("get_overview", k = "wrong").first)
        assertFalse(ask("get_overview").second)
        assertTrue("money is off at first", ask("get_money").second && ask("add_money_entries", """{"entries":[{"amount":5}]}""").second)
        assertFalse(ask("add_tasks", """{"tasks":[{"title":"From Claude"}]}""").second)
        assertTrue(s.onUi { s.app.state.tasks.any { it.title == "From Claude" } })
        s.onUi { s.app.go(Tab.SETTINGS, "assistants") }; s.settle(); s.save("assistants")
        assertNotNull(Look(s).find("Claude added 1 task"))

        // locked: not even the wrong names of tools are looked at
        s.onUi { AppLock.lock() }
        assertEquals("Lifora is locked. Ask the person to unlock it." to true, ask("get_overview"))
        s.onUi { AppLock.open() }

        // hidden later: the list does not name it
        val d = s.onUi { Assistants.log.first { it.id in Assistants.undoable(s.app.state) } }
        assertEquals("From Claude", Assistants.words(d, s.app.state))
        s.onUi { s.app.update { st -> st.copy(tasks = st.tasks.map { if (it.title == "From Claude") it.copy(hidden = true) else it }) } }
        assertEquals("A hidden item", Assistants.words(d, s.app.state))
        s.onUi { s.app.update { st -> st.copy(tasks = st.tasks.map { if (it.title == "From Claude") it.copy(hidden = null) else it }) } }
        s.onUi { Assistants.undo(d.id) }
        assertTrue(s.onUi { s.app.state.tasks.none { it.title == "From Claude" } }); assertEquals("Undone", s.onUi { Assistants.log.first { it.id == d.id }.undone })

        s.onUi { Assistants.turn(false) }
        assertTrue("not open" in ask("get_overview").first); assertFalse(Door.note(dir).exists())
        s.onUi { Assistants.turn(true); Assistants.drop(Assistant.CLAUDE); Assistants.newKey(Assistant.CHATGPT) }
        assertTrue("removed" in ask("get_overview").first)
    }

    @Test fun manyChangesWaitForThePerson() = Shot(state = sample).use { s ->
        val key = s.onUi { Assistants.newKey(Assistant.CHATGPT) }
        val many = """{"tasks":[${(1..11).joinToString(",") { """{"title":"Number $it"}""" }}]}"""
        fun there() = s.onUi { s.app.state.tasks.count { it.title.startsWith("Number") } }
        fun later(): Pair<Thread, Array<Pair<String, Boolean>?>> { val r = arrayOfNulls<Pair<String, Boolean>>(1); return Thread { r[0] = Assistants.answer(key, "add_tasks", args(many)) }.apply { start() } to r }
        fun asking() { val end = System.currentTimeMillis() + 5000; while (s.onUi { s.app.asking } == null && System.currentTimeMillis() < end) { s.settle(2); Thread.sleep(10) }; assertNotNull(s.onUi { s.app.asking }) }
        var now = 1_800_000_000_000L; Assistants.clock = { now }

        val (a, ra) = later(); asking(); s.settle(); s.save("assistants-many"); assertEquals(0, there())
        s.onUi { s.app.asking!!.answer.complete(false) }; a.join(5000)
        assertTrue(ra[0]!!.second); assertEquals(0, there())
        assertTrue("and is not asked again at once", Assistants.answer(key, "add_tasks", args(many)).second); assertNull(s.onUi { s.app.asking })

        now += 61_000
        val (b, rb) = later(); asking()
        s.onUi { s.app.asking!!.answer.complete(true) }; b.join(5000)
        assertFalse(rb[0]!!.first, rb[0]!!.second); assertEquals(11, there())
        assertFalse(Assistants.answer(key, "add_tasks", args(many)).second); assertEquals(22, there())

        // no answer in time: the question stays, and a yes counts for the next try
        now += 11 * 60_000; Assistants.wait = 200
        assertTrue("press Allow" in Assistants.answer(key, "add_tasks", args(many)).first); assertEquals(22, there())
        s.onUi { s.app.asking!!.answer.complete(true) }; s.settle()
        assertFalse(Assistants.answer(key, "add_tasks", args(many)).second); assertEquals(33, there())

        s.onUi { Assistants.undoToday() }
        assertEquals(0, there())
        // signed out: nothing of it stays
        kotlinx.coroutines.runBlocking { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { s.app.session.signOut(force = true) } }
        assertTrue(Assistants.links.isEmpty() && !Assistants.on && Assistants.log.isEmpty()); assertFalse(File(s.ctx.filesDir, "assistants.json").exists()); assertFalse(Door.note(s.ctx.filesDir).exists())
    }

    @Test fun connectingAndRemovingInSettings() = Shot(state = sample).use { s ->
        val look = Look(s); val file = File(home, ".codex/config.toml")
        fun press(name: String, n: Int = 0) { val r = look.buttons().filter { it.name == name && it.layer == look.layers }[n].box; s.click(r.center.x.toInt(), r.center.y.toInt()) }
        s.onUi { com.lifora.app.ui.theme.Appearance.set(s.app.prefs, com.lifora.app.ui.theme.Shade.LIGHT); s.app.go(Tab.SETTINGS, "assistants") }; s.settle()
        s.save("assistants-start"); File(home, ".codex").mkdirs()
        press("Connect", 1); s.save("assistants-last-step")
        val key = Regex("--assistant=([^\"]+)").find(file.readText())!!.groupValues[1]
        assertNotNull(look.find("Waiting for ChatGPT. This changes by itself."))
        talk(s.ctx.filesDir, key, """{"jsonrpc":"2.0","id":0,"method":"initialize","params":{"protocolVersion":"2025-06-18"}}"""); s.settle()
        assertNotNull("the page sees it by itself", look.find("ChatGPT is connected")); s.save("assistants-connected")
        assertTrue(s.onUi { Assistants.on && Assistant.CHATGPT in Assistants.links }); assertTrue("lifora" in file.readText())
        press("Done"); press("Connect", 2); s.save("assistants-grok"); press("Close"); press("Remove", 1); press("Remove"); press("Remove"); s.save("assistants-remove"); press("Remove")
        assertTrue(s.onUi { Assistants.links.isEmpty() }); assertFalse("lifora" in file.readText()); assertFalse(Door.note(s.ctx.filesDir).exists())
        s.onUi { com.lifora.app.ui.theme.Appearance.load(UiPrefs(null)) }
    }

    /* ---------- deleting ---------- */

    private fun item(kind: String, id: String, name: String) = """{"kind":"$kind","id":"$id","name":${Json.encodeToString(name)}}"""
    private fun items(l: List<String>) = """{"items":[${l.joinToString(",")}]}"""
    private fun tasks(st: State, n: Int, from: Int = 0) = items(st.tasks.filter { it.status == TaskStatus.ACTIVE && it.planId == null }.drop(from).take(n).map { item("task", it.id, it.title) })

    @Test fun onlyTheRightThingIsDeleted() {
        val h = sample.habits.first(); val g = sample.goals.first()
        wrong(sample, "delete_items", items(listOf(item("habit", h.id, "Another name")))).let { assertTrue(it, h.name in it) }
        for (bad in listOf(item("task", h.id, h.name), item("habit", "nobody", "x"), """{"kind":"habit","id":"${h.id}"}""", """{"kind":"account","id":"${sample.accounts.first().id}","name":"x"}""")) wrong(sample, "delete_items", items(listOf(item("goal", g.id, g.name), bad)))
        // a hidden thing has the answer of one that never was, and a plan does not say that it has one
        val p = sample.plans.first(); val t = sample.tasks.first { it.planId == p.id }
        val st = sample.copy(tasks = sample.tasks.map { if (it.id == t.id) it.copy(hidden = true) else it })
        assertEquals(wrong(st, "delete_items", items(listOf(item("task", "nobody", "x")))).replace("nobody", t.id), wrong(st, "delete_items", items(listOf(item("task", t.id, t.title)))))
        val out = run(st, "delete_items", items(listOf(item("plan", p.id, p.name))))
        assertFalse(t.id in out.gone); assertEquals(1 + sample.tasks.count { it.planId == p.id } - 1, out.gone.size)
        assertEquals("the tool itself changes nothing", st, out.state)
        val off = Shot(state = sample).use { s -> val key = s.onUi { Assistants.newKey(Assistant.CLAUDE) }; Assistants.answer(key, "delete_items", args(items(listOf(item("habit", h.id, h.name))))).also { assertEquals(sample.habits, s.onUi { s.app.state.habits }) } }
        assertTrue("off at first", off.second && "not allowed" in off.first)
    }

    @Test fun aFewAreDeletedAtOnceAndMoreOnlyAfterAYes() = Shot(height = 1900, state = sample).use { s ->
        val key = s.onUi { Assistants.newKey(Assistant.CLAUDE).also { Assistants.allow(Allowed(delete = true)) } }
        var now = 1_800_000_000_000L; Assistants.clock = { now }
        fun state() = s.onUi { s.app.state }
        fun delete(a: String) = Assistants.answer(key, "delete_items", args(a))
        fun later(a: String): Pair<Thread, Array<Pair<String, Boolean>?>> { val r = arrayOfNulls<Pair<String, Boolean>>(1); return Thread { r[0] = delete(a) }.apply { start() } to r }
        fun asking() { val end = System.currentTimeMillis() + 5000; while (s.onUi { s.app.asking } == null && System.currentTimeMillis() < end) { s.settle(2); Thread.sleep(10) }; assertNotNull(s.onUi { s.app.asking }) }
        val h = sample.habits.first { it.log.size > 5 }

        assertFalse(delete(items(listOf(item("habit", h.id, h.name)))).second)
        assertTrue(state().habits.none { it.id == h.id }); assertEquals(h, state().bin.single().habits.single())
        assertFalse(delete(tasks(state(), 2)).second)
        val three = state()

        // one more in the same hour, one by one, asks as well; an Allow for many changes is no yes to it
        val (a, ra) = later(tasks(three, 1)); asking(); s.onUi { s.app.asking!!.answer.complete(false) }; a.join(5000)
        assertTrue(ra[0]!!.second); assertEquals(three, state())
        assertTrue("not asked again at once", delete(tasks(three, 1)).second); assertNull(s.onUi { s.app.asking })

        now += 61_000
        val many = tasks(three, 6)
        val (b, rb) = later(many); asking(); s.settle(); s.save("assistants-delete-ask"); assertEquals(three, state())
        s.onUi { s.app.asking!!.answer.complete(true) }; b.join(5000)
        assertFalse(rb[0]!!.first, rb[0]!!.second); assertEquals(three.tasks.size - 6, state().tasks.size)

        // the yes was for those six and is used up
        Assistants.wait = 200
        val next = tasks(state(), 4)
        assertTrue("answer in Lifora" in delete(next).first)
        assertTrue("another delete meanwhile does not ride on the open question", "another delete" in delete(tasks(state(), 5)).first)
        s.onUi { s.app.asking!!.answer.complete(true) }; s.settle()
        val eleven = state()
        val (c, rc) = later(tasks(state(), 5)); asking(); s.onUi { s.app.asking!!.answer.complete(false) }; c.join(5000)
        assertTrue("a yes for four is none for five", rc[0]!!.second); assertEquals(eleven, state())

        // what came after it: Claude adds one and changes one, the person changes another
        now += 61_000
        assertFalse(Assistants.answer(key, "add_tasks", args("""{"tasks":[{"title":"After"}]}""")).second)
        val mine = state().habits.first()
        s.onUi { s.app.update { st -> st.copy(habits = st.habits.map { if (it.id == mine.id) it.copy(name = "My name") else it }) } }
        s.onUi { s.app.go(Tab.SETTINGS, "assistants") }; s.settle(); s.save("assistants-deleted")
        assertNotNull(Look(s).find("Deleted by assistants")); assertNotNull(Look(s).find("Put all back"))
        val big = s.onUi { Assistants.log.first { it.gone == 6 } }
        assertEquals(2, s.onUi { Assistants.since(big, s.app.state).size })
        s.onUi { Assistants.rewind(big.id) }
        assertEquals("the six are where they were, what came after is gone", three.tasks, state().tasks); assertEquals("My name", state().habits.first { it.id == mine.id }.name)
        assertEquals("what was deleted before stays deleted", 2, state().bin.size)

        s.onUi { Assistants.undoToday() }
        assertEquals(sample.tasks, state().tasks); assertEquals(sample.habits.map { it.id }, state().habits.map { it.id }); assertTrue(state().bin.isEmpty()); assertTrue(s.onUi { Assistants.undoable(s.app.state).isEmpty() })
    }

    @Test fun readingALotDoesNotResetTheCountOfDeletes() = Shot(state = sample).use { s ->
        val key = s.onUi { Assistants.newKey(Assistant.CLAUDE).also { Assistants.allow(Allowed(delete = true)) } }
        Assistants.wait = 200
        assertFalse(Assistants.answer(key, "delete_items", args(tasks(sample, 3))).second)
        repeat(260) { Assistants.answer(key, "list_goals", args("{}")); Assistants.answer(key, "list_habits", args("{}")) }
        assertTrue(s.onUi { Assistants.undoable(s.app.state).size == 1 })
        assertTrue("answer in Lifora" in Assistants.answer(key, "delete_items", args(tasks(s.onUi { s.app.state }, 1))).first)
        s.onUi { s.app.asking!!.answer.complete(false) }
        Unit
    }

    @Test fun aNoHoldsForAFewOfTheSameToo() = Shot(state = sample).use { s ->
        val key = s.onUi { Assistants.newKey(Assistant.CLAUDE).also { Assistants.allow(Allowed(delete = true)) } }
        var now = 1_800_000_000_000L; Assistants.clock = { now }; Assistants.wait = 200
        fun delete(n: Int, from: Int = 0) = Assistants.answer(key, "delete_items", args(tasks(sample, n, from)))
        assertTrue("answer in Lifora" in delete(5).first)
        assertTrue("another delete" in delete(2).first)
        s.onUi { s.app.asking!!.answer.complete(false) }; s.settle()
        assertTrue("did not allow" in delete(2).first)
        now += 61_000
        assertTrue("one of the five still asks", "answer in Lifora" in delete(1).first)
        s.onUi { s.app.asking!!.answer.complete(false) }; s.settle(); now += 61_000
        assertFalse("another one does not", delete(1, 6).second)
    }

    @Test fun aChangeIsNotUndoneWhileTheThingIsDeleted() = Shot(state = sample).use { s ->
        val key = s.onUi { Assistants.newKey(Assistant.CLAUDE).also { Assistants.allow(Allowed(delete = true)) } }
        val h = sample.habits.first()
        Assistants.answer(key, "save_habit", args("""{"id":"${h.id}","name":"Renamed"}""")); Assistants.answer(key, "delete_items", args(items(listOf(item("habit", h.id, "Renamed")))))
        val (gone, renamed) = s.onUi { Assistants.log.take(2) }
        assertFalse(s.onUi { Assistants.undo(renamed.id) })
        assertTrue(s.onUi { Assistants.undo(gone.id) }); assertTrue(s.onUi { Assistants.undo(renamed.id) }); assertEquals(sample.habits, s.onUi { s.app.state.habits })
        // emptied by the person: nothing left to undo
        Assistants.answer(key, "delete_items", args(items(listOf(item("habit", h.id, h.name)))))
        s.onUi { s.app.update { it.copy(bin = emptyList()) } }
        assertFalse(s.onUi { Assistants.undo(Assistants.log.first().id) }); assertTrue(Bin.shown(s.onUi { s.app.state }).isEmpty())
    }

    /* ---------- the other apps' settings ---------- */

    @Test fun onlyLiforasPartOfTheOtherAppsIsTouched() {
        val exe = """C:\Users\A "B"\Lifora.exe"""
        val apps = fake(File(home, "data"), exe)
        val toml = File(home, ".codex/config.toml").apply { parentFile.mkdirs(); writeText("model = \"x\"\n\n[mcp_servers.other]\ncommand = \"o\"\n") }; val was = toml.readText()
        apps.connect(Assistant.CHATGPT, "k1"); apps.connect(Assistant.CHATGPT, "k2")
        toml.readText().let { t -> assertTrue(t.startsWith(was)); assertFalse("k1" in t); assertTrue("=k2\"" in t); assertTrue("""command = "C:\\Users\\A \"B\"\\Lifora.exe"""" in t); assertEquals(1, Regex("mcp_servers.lifora").findAll(t).count()) }
        apps.remove(Assistant.CHATGPT); assertEquals(was, toml.readText())
        toml.writeText("[mcp_servers.lifora.env]\nA = \"b\"\n[mcp_servers.other]\ncommand = \"o\"\n"); apps.remove(Assistant.CHATGPT); assertEquals("[mcp_servers.other]\ncommand = \"o\"\n", toml.readText())
        toml.writeText("mcp_servers = { a = 1 }\n"); try { apps.connect(Assistant.CHATGPT, "k"); fail() } catch (e: AssistError) { assertEquals("mcp_servers = { a = 1 }\n", toml.readText()) }

        val json = File(home, ".gemini/config/mcp_config.json").apply { parentFile.mkdirs(); writeText("""{"x":1,"mcpServers":{"other":{"command":"o"}}}""") }
        apps.connect(Assistant.GEMINI, "k3")
        args(json.readText()).let { o -> assertEquals("1", o["x"]!!.jsonPrimitive.content); assertEquals(setOf("other", "lifora"), o["mcpServers"]!!.jsonObject.keys); assertEquals(exe, o["mcpServers"]!!.jsonObject["lifora"]!!.jsonObject["command"]!!.jsonPrimitive.content) }
        apps.remove(Assistant.GEMINI); assertEquals(setOf("other"), args(json.readText())["mcpServers"]!!.jsonObject.keys)
        json.writeText("{ broken"); try { apps.connect(Assistant.GEMINI, "k"); fail() } catch (e: AssistError) { assertEquals("{ broken", json.readText()) }

        // Claude from the Windows Store reads its own folder, so both get it; other settings of Claude stay
        assertEquals(false, apps.found(Assistant.CLAUDE))
        val store = File(home, "AppData/Local/Packages/Claude_pzs8sxrjxfjjc").apply { mkdirs() }
        assertEquals(true, apps.found(Assistant.CLAUDE))
        val own = File(store, "LocalCache/Roaming/Claude/claude_desktop_config.json").apply { parentFile.mkdirs(); writeText("""{"preferences":{"a":true}}""") }
        assertTrue(apps.connect(Assistant.CLAUDE, "k4")); assertEquals("closed before it is written, then opened", listOf("stop", "start"), claude.did)
        args(own.readText()).let { o -> assertTrue("preferences" in o); assertEquals("--assistant=k4", o["mcpServers"]!!.jsonObject["lifora"]!!.jsonObject["args"]!!.jsonArray.single().jsonPrimitive.content) }
        apps.remove(Assistant.CLAUDE); assertFalse("lifora" in own.readText())
        own.writeText("{ broken"); try { apps.connect(Assistant.CLAUDE, "k"); fail() } catch (e: AssistError) { assertEquals("opened again all the same", "start", claude.did.last()); assertEquals("{ broken", own.readText()) }
    }

    @Test fun onlyTheClaudeAppIsClosed() {
        val (yes, no) = when {
            com.lifora.app.platform.IS_WINDOWS -> listOf("""C:\Program Files\WindowsApps\Claude_1.2.3.0_x64__pzs8sxrjxfjjc\app\claude.exe""", """C:\Users\a\AppData\Local\AnthropicClaude\app-1.2\claude.exe""") to listOf("""C:\Users\a\.local\bin\claude.exe""", """C:\Users\a\AppData\Roaming\npm\claude.exe""")
            com.lifora.app.platform.IS_MAC -> listOf("/Applications/Claude.app/Contents/MacOS/Claude") to listOf("/Users/a/.local/bin/claude")
            else -> listOf("/usr/lib/claude-desktop/claude-desktop") to listOf("/home/a/.local/bin/claude")
        }
        for (p in yes) assertTrue(p, ClaudeApp.isClaude(p)); for (p in no) assertFalse(p, ClaudeApp.isClaude(p))
    }

    @Test fun theKeyIsOneWordOrTwo() {
        assertEquals("k", Bridge.key(arrayOf("--assistant=k"))); assertEquals("k", Bridge.key(arrayOf("--assistant", "k"))); assertNull(Bridge.key(arrayOf("--quiet")))
    }
}
