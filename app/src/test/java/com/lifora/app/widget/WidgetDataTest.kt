package com.lifora.app.widget

import com.lifora.app.domain.MoneyStyle
import com.lifora.app.domain.Bills
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Habits
import com.lifora.app.domain.Launch
import com.lifora.app.domain.Sample
import com.lifora.app.domain.StateRules
import com.lifora.app.model.*
import com.lifora.app.shots.Harness
import com.lifora.app.ui.shell.FocusStore
import com.lifora.app.ui.shell.UiPrefs
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/** What the widgets say, and what a tap on them does to the data. */
@RunWith(RobolectricTestRunner::class)
class WidgetDataTest {
    private val ref = "2026-12-18" // a Friday
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) }; WidgetTicks.forget() }
    @After fun unpin() { Dates.clock = { LocalDate.now() }; WidgetTicks.forget() }

    private fun st(vararg t: Task) = StateRules.emptyState().copy(tasks = t.toList())
    private val daily = Task("d", "Walk", dueDate = ref, recurrence = Recurrence(1, "day"))
    private fun lines(m: ListModel) = m.rows.filterIsInstance<WRow.Line>()
    private fun tick(l: WRow.Line) = (l.lead as Lead.Tick).act

    @Test fun `today lists late and due, not later or parked`() {
        val m = WidgetData.today(st(Task("a", "Late", dueDate = "2026-12-16"), Task("b", "Now", dueDate = ref, dueTime = "15:00"), Task("c", "Later", dueDate = "2026-12-20"), Task("e", "Some day", dueDate = ref, someday = true)))
        assertEquals(listOf("Late" to "Overdue 2 days", "Now" to "3 PM"), lines(m).map { it.title to it.meta })
        assertEquals("2 left", m.sub)
    }

    @Test fun `a tick completes, strikes out, and undo puts the task back`() {
        val store = Harness.store(st(daily))
        val act = tick(lines(WidgetData.today(store.state.value))[0])
        assertTrue(WidgetTicks.tap(store, act))
        assertEquals("2026-12-19", store.state.value.tasks[0].dueDate)
        assertFalse("a second tap on the old row must not do tomorrow's", WidgetTicks.tap(store, act))
        assertEquals("2026-12-19", store.state.value.tasks[0].dueDate)

        val m = WidgetData.today(store.state.value, WidgetTicks.shown(store.state.value), WidgetTicks.keys)
        val row = lines(m)[0]
        assertTrue(row.leaving); assertEquals("0 left · 1 done", m.sub)
        WidgetTicks.tap(store, tick(row))
        assertEquals(daily, store.state.value.tasks[0]); assertTrue(WidgetTicks.keys.isEmpty())
    }

    @Test fun `undo after its time does nothing`() {
        val store = Harness.store(st(daily))
        WidgetTicks.tap(store, Act(Act.TASK, "d", ref)); WidgetTicks.forget("task:d")
        val after = store.state.value
        WidgetTicks.tap(store, Act(Act.TASK, "d", ref, undo = true))
        assertEquals(after, store.state.value)
    }

    @Test fun `habits check in, and only on the day and count they were drawn for`() {
        val h = Habit("h", "Water", "#4488ff", target = 2, createdAt = "2026-12-01")
        val store = Harness.store(StateRules.emptyState().copy(habits = listOf(h)))
        val act = tick(lines(WidgetData.habits(store.state.value))[0])
        WidgetTicks.tap(store, act); WidgetTicks.tap(store, act)
        assertEquals(1, Habits.countOn(store.state.value.habits[0], ref))
        WidgetTicks.tap(store, act.copy(was = "2026-12-17/1"))
        assertEquals(1, Habits.countOn(store.state.value.habits[0], ref))
        WidgetTicks.tap(store, tick(lines(WidgetData.habits(store.state.value))[0]))
        assertEquals("1 of 1 done", WidgetData.habits(store.state.value).sub)
    }

    @Test fun `bills can be ticked when near and not on autopay`() = com.lifora.app.inMoney {
        fun sub(id: String, next: String, auto: Boolean = false) = Subscription(id, id, 100.0, nextRenewal = next, autopay = auto)
        val store = Harness.store(StateRules.emptyState().copy(subscriptions = listOf(sub("near", "2026-12-20"), sub("far", "2027-01-10"), sub("auto", "2026-12-21", true), sub("beyond", "2027-03-01")),
            renewals = listOf(Renewal("r", "Licence", expires = "2026-12-25"))))
        val m = WidgetData.bills(store.state.value)
        assertEquals(listOf("near", "auto", "Licence", "far"), lines(m).map { it.title })
        assertEquals(listOf(true, false, false, false), lines(m).map { it.lead is Lead.Tick })
        assertEquals("₹300 in 30 days", m.sub)
        assertTrue(WidgetTicks.tap(store, tick(lines(m)[0])))
        assertEquals("2027-01-20", store.state.value.subscriptions[0].nextRenewal)
        assertEquals(1, store.state.value.subscriptions[0].payments.size)
    }

    @Test fun `keeping a trial makes it a subscription without a payment`() {
        val s = Bills.paidOrKept(Subscription("t", "Trial", 99.0, nextRenewal = "2026-12-01", trialEnds = "2026-12-20", status = SubStatus.TRIAL))
        assertEquals(SubStatus.ACTIVE, s.status); assertEquals("2026-12-20", s.nextRenewal); assertTrue(s.payments.isEmpty())
    }

    @Test fun `my day counts and finds what is next`() {
        val s = st(Task("a", "Gone", dueDate = ref, dueTime = "08:00", durationMin = 30), Task("b", "Next", dueDate = ref, dueTime = "15:00", durationMin = 60), Task("c", "Any", dueDate = ref))
        assertEquals(DayModel(0, 3, 0, "Next", "3 PM"), WidgetData.day(s, 12 * 60))
        assertEquals(16 * 60, WidgetData.nextEnd(s, 12 * 60)); assertNull(WidgetData.nextEnd(s, 17 * 60))
        assertEquals(listOf("Any", "Next"), WidgetData.comingUp(s, 12 * 60).rows.filterIsInstance<WRow.Event>().map { it.title })
    }

    @Test fun `month has whole weeks from Monday with today marked`() {
        val m = WidgetData.month(st(daily))
        assertEquals("December", m.month); assertEquals(5, m.weeks.size); assertEquals("2026-11-30", m.weeks[0][0].date)
        assertEquals(listOf(ref), m.weeks.flatten().filter { it.today }.map { it.date })
        assertEquals(1, m.weeks[2][4].dots.size); assertEquals(0, m.weeks[0][1].dots.size)
    }

    @Test fun `every link in a widget is one the app opens`() {
        val s = Sample.sampleState()
        for (m in listOf(WidgetData.today(s), WidgetData.habits(s), WidgetData.bills(s), WidgetData.comingUp(s, 0))) for (r in m.rows) {
            val l = when (r) { is WRow.Line -> r.link; is WRow.Event -> r.link; is WRow.Bar -> r.link; is WRow.Head -> continue }
            assertNotNull(l, Launch.fromUri("lifora", "open", l)?.tab)
        }
        assertTrue(WidgetData.comingUp(s, 0).rows.size <= WidgetData.MAX_ROWS)
    }

    @Test fun `every option of every widget gives links the app opens`() {
        val s = Sample.sampleState()
        val input = WidgetInput(s, Focus.newTimer(s.settings))
        val area = s.tasks.first { it.areaId != null }.areaId
        for (k in WidgetKind.entries) for (o in WidgetOptions.TASK_LISTS.map { WidgetOptions(tasks = it.first, hideMoney = true) } + WidgetOptions(tasks = "area:$area") + WidgetOptions.SIDES.map { WidgetOptions(side = it.first) } + k.shows.map { WidgetOptions(show = it.first) } + k.days.map { WidgetOptions(days = it) })
            for (m in WidgetViews.lists(k, input, o).values) {
                assertTrue("$k", m.rows.size <= WidgetData.MAX_ROWS)
                for (r in m.rows) { val l = when (r) { is WRow.Line -> r.link; is WRow.Event -> r.link; is WRow.Bar -> r.link; is WRow.Head -> continue }; assertNotNull(l, Launch.fromUri("lifora", "open", l)?.tab) }
            }
        for (b in Shortcut.entries) assertNotNull(b.link, Launch.fromUri("lifora", "open", b.link))
        for (t in WidgetData.overview(s, 0, WidgetOptions.TILES.map { it.first })) assertNotNull(t.link, Launch.fromUri("lifora", "open", t.link))
        assertEquals(WidgetOptions.TILES.size, WidgetData.overview(s, 0, WidgetOptions.TILES.map { it.first }).size)
    }

    @Test fun `hidden amounts show nowhere`() {
        val s = Sample.sampleState()
        val o = WidgetOptions(hideMoney = true, tasks = "all", tiles = WidgetOptions.TILES.map { it.first })
        val said = StringBuilder()
        for (k in WidgetKind.entries) if (Opt.HIDE_MONEY in k.opts) said.append(WidgetViews.lists(k, WidgetInput(s, Focus.newTimer(s.settings)), o).values)
        said.append(WidgetData.money(s, hide = true)).append(WidgetData.netWorth(s, hide = true).copy(line = emptyList())).append(WidgetData.overview(s, 0, o.tiles))
        for (c in listOf("category", "day", "month")) said.append(WidgetData.spending(s, c, hide = true).let { it.total + it.sub + it.slices.map { x -> x.text } + it.bars.map { x -> x.text } })
        assertFalse(said.toString(), said.contains("\u20b9"))
    }

    @Test fun `a task list can be another list or a life area`() {
        val s = StateRules.emptyState().copy(lifeAreas = listOf(LifeArea("home", "Home", "#2ca02c")), tasks = listOf(
            Task("a", "Paint", dueDate = "2026-12-30", areaId = "home"), Task("b", "Late", dueDate = "2026-12-10"), Task("c", "Idea", inbox = true), Task("d", "Tiles", waiting = Waiting("Ravi", ref)), Task("e", "After paint", areaId = "home", blockedBy = listOf("a"))))
        fun titles(l: String) = lines(WidgetData.tasks(s, l)).map { it.title }
        assertEquals(listOf("Paint", "After paint"), titles("area:home")); assertEquals(listOf("Late"), titles("overdue")); assertEquals(listOf("Idea"), titles("inbox")); assertEquals(listOf("Tiles"), titles("waiting"))
        assertEquals(listOf(true, false), lines(WidgetData.tasks(s, "area:home")).map { it.lead is Lead.Tick })
        assertEquals("a removed area falls back to Today", "Today", WidgetData.tasks(s, "area:gone").title)
        val store = Harness.store(s)
        assertTrue("a task without a date can be ticked too", WidgetTicks.tap(store, tick(lines(WidgetData.tasks(s, "inbox"))[0])))
        assertEquals(TaskStatus.DONE, store.state.value.tasks[2].status)
        assertTrue(lines(WidgetData.tasks(store.state.value, "inbox", WidgetTicks.shown(store.state.value), WidgetTicks.keys))[0].leaving)
    }

    @Test fun `large amounts are said short`() {
        assertEquals(listOf("\u20b942,211", "\u20b91.2L", "\u20b93L", "\u20b91.5Cr", "-\u20b92.5L"), listOf(42211.0, 121000.0, 300000.0, 1.5e7, -250000.0).map { WidgetData.shortMoney(it, MoneyStyle.INR) })
        assertEquals("\$1.2M", WidgetData.shortMoney(1.2e6, MoneyStyle.of("USD")))
    }

    @Test fun `options are kept for each widget, moved after a restore and forgotten with it`() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val o = WidgetOptions(look = "clear", days = 7, tiles = listOf("inbox"))
        WidgetOptionStore.save(ctx, 5, o)
        assertEquals(o, WidgetOptionStore.load(ctx, 5)); assertEquals(WidgetOptions(), WidgetOptionStore.load(ctx, 6))
        WidgetOptionStore.move(ctx, intArrayOf(5), intArrayOf(6))
        assertEquals(o, WidgetOptionStore.load(ctx, 6)); assertEquals(WidgetOptions(), WidgetOptionStore.load(ctx, 5))
        WidgetOptionStore.delete(ctx, intArrayOf(6)); assertEquals(WidgetOptions(), WidgetOptionStore.load(ctx, 6))
        assertEquals("a choice this widget does not have is ignored", 30, o.copy(days = 14).daysFor(WidgetKind.BILLS))
    }

    @Test fun `the focus timer survives being kept on the phone`() {
        val p = UiPrefs(null)
        val t = Focus.start(Focus.newTimer(Settings()).copy(kind = Focus.TIMER, timerMin = 50, taskId = "x", areaId = "y"))
        FocusStore.save(p, "u", t)
        assertEquals(t, FocusStore.load(p, "u", Settings()))
    }
}
