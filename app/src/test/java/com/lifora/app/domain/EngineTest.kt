package com.lifora.app.domain

import com.lifora.app.model.Asset
import com.lifora.app.model.Recurrence
import com.lifora.app.model.Reading
import com.lifora.app.model.Renewal
import com.lifora.app.model.Schedule
import com.lifora.app.model.ServiceRecord
import com.lifora.app.model.State
import com.lifora.app.model.Subscription
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

private fun task(
    id: String = "t", dueDate: String? = null, reminders: List<Int> = listOf(0), recurrence: Recurrence? = null,
    deadline: String? = null, status: String = "active", title: String = "T", planId: String? = null,
) = Task(id = id, title = title, priority = "medium", status = status, reminders = reminders, history = emptyList(), createdAt = "2026-01-01",
    dueDate = dueDate, recurrence = recurrence, deadline = deadline, planId = planId)

class EngineTest {
    private val saved = Dates.clock
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 16) } }
    @After fun restore() { Dates.clock = saved }

    // describe('dates')
    @Test fun clampsMonthEndsAndKeepsTheAnchorDay() {
        assertEquals("2026-02-28", Dates.addMonths("2026-01-31", 1, 31))
        assertEquals("2026-03-31", Dates.addMonths("2026-02-28", 1, 31))
        assertEquals("2025-02-28", Dates.addInterval("2024-02-29", 1, "year", 29))
    }

    // describe('tasks')
    @Test fun advancesScheduleAnchoredRecurrenceAndCatchesUpMissedOccurrences() {
        val t = task(dueDate = "2026-01-05", recurrence = Recurrence(1, "month", "schedule", 5))
        val n = Engine.completeTask(t, "2026-04-10")
        assertEquals("2026-05-05", n.dueDate)
        assertEquals(3, n.history[0].missed)
    }
    @Test fun completionAnchorCountsFromDoneDate() {
        val t = task(dueDate = "2026-01-05", recurrence = Recurrence(3, "day", "completion"))
        assertEquals("2026-01-10", Engine.completeTask(t, "2026-01-07").dueDate)
    }
    @Test fun oneOffTaskBecomesDone() {
        assertEquals("done", Engine.completeTask(task(dueDate = "2026-01-05"), "2026-01-05").status)
    }

    // describe('maintenance')
    private val bike = Asset(id = "a", name = "Bike", type = "vehicle", meterUnit = "km", createdAt = "", readings = listOf(
        Reading("1", "2026-10-01", 12000.0), Reading("2", "2026-11-10", 13800.0)))
    private val s = Schedule(id = "s", assetId = "a", title = "Oil", meterEvery = 3000.0, timeEvery = 6, timeUnit = "month",
        baselineDate = "2026-10-01", baselineReading = 12000.0, reminderDays = 7, records = emptyList())

    @Test fun estimatesDateFromUsageAndTakesWhicheverComesFirst() {
        val m = Engine.maintInfo(s, bike, "2026-11-10")
        assertEquals(15000.0, m.dueReading!!, 0.0)
        assertEquals(1200.0, m.remainingUnits!!, 0.0)
        assertEquals("2026-12-06", m.estDate) // 45 km/day -> 26 days
        assertEquals("2027-04-01", m.dueDate)
        assertEquals("2026-12-06", m.effectiveDate)
        assertEquals("ok", m.status)
    }
    @Test fun isOverdueOnceTheMeterPassesTheDueReading() {
        val b2 = bike.copy(readings = bike.readings + Reading("3", "2026-11-20", 15100.0))
        assertEquals("overdue", Engine.maintInfo(s, b2, "2026-11-20").status)
    }
    @Test fun aServiceRecordResetsTheBaseline() {
        val s2 = s.copy(records = listOf(ServiceRecord("r", "2026-11-20", reading = 15050.0)))
        val m = Engine.maintInfo(s2, bike, "2026-11-20")
        assertEquals(18050.0, m.dueReading!!, 0.0)
        assertEquals("2027-05-20", m.dueDate)
    }
    @Test fun flagsLowerReadings() {
        assertFalse(Engine.checkReading(bike, "2026-11-15", 13000.0).ok)
    }

    // describe('subscriptions and reminders')
    @Test fun rewnewsFromTheAnchorDay() {
        val sub = Subscription(id = "s", name = "X", amount = 100.0, cycleEvery = 1, cycleUnit = "month", nextRenewal = "2026-01-31",
            anchorDay = 31, status = "active", reminders = listOf(1), payments = emptyList(), createdAt = "")
        val r1 = Engine.renewSub(sub, "2026-01-31")
        assertEquals("2026-02-28", r1.nextRenewal)
        assertEquals("2026-03-31", Engine.renewSub(r1).nextRenewal)
    }
    @Test fun firesEachReminderOnce() {
        var st = StateRules.emptyState().copy(tasks = listOf(task(dueDate = "2026-03-10", reminders = listOf(7, 1))))
        val a = Engine.generateNotifications(st, "2026-03-04")
        assertEquals(1, a.size)
        st = st.copy(notifications = a)
        assertEquals(0, Engine.generateNotifications(st, "2026-03-05").size)
        assertEquals(1, Engine.generateNotifications(st, "2026-03-09").size)
    }

    // describe('finance') in engine.test.ts
    @Test fun computesPeriodWindows() {
        assertEquals(Range("2026-12-07", "2026-12-13"), Finance.periodRange("week", "2026-12-10"))
        assertEquals(Range("2026-02-01", "2026-02-28"), Finance.periodRange("month", "2026-02-10"))
        assertEquals(Range("2026-04-01", "2026-06-30"), Finance.periodRange("quarter", "2026-05-10"))
    }
    @Test fun tracksABudgetAndItsPace() {
        val st = StateRules.emptyState().copy(manualExpenses = listOf(
            com.lifora.app.model.ManualExpense("e", "2026-12-05", 900.0, "food"), com.lifora.app.model.ManualExpense("f", "2026-11-30", 5000.0, "food")))
        val b = Finance.budgetInfo(st, com.lifora.app.model.Budget("b", "Food", "food", 1000.0, "month", createdAt = ""), "2026-12-10")
        assertEquals(900.0, b.spent, 0.0)
        assertEquals("warn", b.state)
        assertEquals(22, b.daysLeft)
    }
    @Test fun advancesSalaryToTheNextPayDate() {
        val i = Finance.receiveIncome(com.lifora.app.model.IncomeSource("i", "Salary", "salary", 100.0, 1, "month", "2026-01-31", 31, true, emptyList(), createdAt = ""), "2026-01-31")
        assertEquals("2026-02-28", i.nextDate)
        assertEquals(1, i.receipts.size)
    }

    // ---- extra coverage from groundwork.test.ts (renewals) ----
    private fun asset(id: String = "a1", name: String = "Fridge", warrantyUntil: String? = "2026-06-30") =
        Asset(id = id, name = name, type = "appliance", warrantyUntil = warrantyUntil)
    private fun ren(id: String = "r1", title: String = "Car insurance", expires: String = "2026-03-31", notRenewing: Boolean? = null, snoozedUntil: String? = null) =
        Renewal(id = id, title = title, kind = "insurance", expires = expires, reminders = listOf(30, 7, 1), history = emptyList(),
            createdAt = "2026-01-01", notRenewing = notRenewing, snoozedUntil = snoozedUntil)
    private fun stateWith(f: (State) -> State): State = f(StateRules.emptyState())

    @Test fun normalizeMigratesWarrantiesOnceMarksDismissedAndIsRepeatable() {
        val base = stateWith { it.copy(assets = listOf(asset(), asset("a2", "TV", "2026-08-01"), asset("a3", warrantyUntil = null))) }
        val input = base.copy(settings = base.settings.copy(dismissedWarranty = listOf("a2")))
        val once = StateRules.normalize(input)
        assertEquals(listOf("warranty-a1", "warranty-a2"), once.renewals.map { it.id })
        val r0 = once.renewals[0]
        assertEquals("Fridge warranty", r0.title); assertEquals("warranty", r0.kind); assertEquals("a1", r0.assetId)
        assertEquals("2026-06-30", r0.expires); assertEquals(listOf(30, 7, 1), r0.reminders)
        assertNull(r0.notRenewing)
        assertEquals(true, once.renewals[1].notRenewing)
        assertEquals("2026-06-30", once.assets[0].warrantyUntil)
        assertEquals(once, StateRules.normalize(once))
    }
    @Test fun normalizeDoesNotReplaceAnExistingWarrantyRenewal() {
        val own = ren(id = "warranty-a1", title = "Edited")
        val n = StateRules.normalize(stateWith { it.copy(assets = listOf(asset()), renewals = listOf(own)) })
        assertEquals(listOf(own), n.renewals)
    }

    @Test fun renewalFiresAt30And7And1DaysOncePerKey() {
        var s = stateWith { it.copy(renewals = listOf(ren())) }
        fun run(ref: String): List<com.lifora.app.model.AppNotification> {
            val f = Engine.generateNotifications(s, ref, "${ref}T08:00:00.000Z")
            s = s.copy(notifications = s.notifications + f)
            return f
        }
        assertEquals(0, run("2026-02-28").size)
        val a = run("2026-03-01")
        assertEquals(listOf("ren:r1:2026-03-31:30"), a.map { it.key })
        assertEquals(com.lifora.app.model.ItemRef("renewal", "r1"), a[0].ref)
        assertEquals("Car insurance expires in 30 days", a[0].title)
        assertEquals(0, run("2026-03-01").size)
        assertEquals(listOf("ren:r1:2026-03-31:7"), run("2026-03-24").map { it.key })
        assertEquals(listOf("ren:r1:2026-03-31:1"), run("2026-03-30").map { it.key })
    }
    @Test fun renewalStaysQuietWhenNotRenewingOrSnoozed() {
        assertEquals(emptyList<Any>(), Engine.generateNotifications(stateWith { it.copy(renewals = listOf(ren(notRenewing = true))) }, "2026-03-30"))
        assertEquals(emptyList<Any>(), Engine.generateNotifications(stateWith { it.copy(renewals = listOf(ren(snoozedUntil = "2026-04-05"))) }, "2026-03-30"))
    }
    @Test fun renewalDoesNotAlsoFireTheOldAssetWarrantyAlert() {
        val a = asset(warrantyUntil = "2026-03-31")
        val old = Engine.generateNotifications(stateWith { it.copy(assets = listOf(a)) }, "2026-03-25")
        assertEquals(listOf("warranty"), old.map { it.ref.kind })
        val migrated = StateRules.normalize(stateWith { it.copy(assets = listOf(a)) })
        val ns = Engine.generateNotifications(migrated, "2026-03-25")
        assertEquals(listOf("renewal"), ns.map { it.ref.kind })
        assertEquals(listOf("renewal"), Engine.allItems(migrated, "2026-03-25").map { it.kind })
    }
    @Test fun saysExpiresTodayAndExpired() {
        val st = stateWith { it.copy(renewals = listOf(ren())) }
        assertEquals("Car insurance expires today", Engine.generateNotifications(st, "2026-03-31")[0].title)
        assertEquals("Car insurance expired", Engine.generateNotifications(st, "2026-04-02")[0].title)
    }
    @Test fun renewalStatusReportsDaysAndState() {
        val r = listOf(30, 7, 1)
        assertEquals(RenewalStatus(89, "ok"), Engine.renewalStatus("2026-03-31", r, "2026-01-01"))
        assertEquals(RenewalStatus(30, "soon"), Engine.renewalStatus("2026-03-31", r, "2026-03-01"))
        assertEquals(RenewalStatus(0, "soon"), Engine.renewalStatus("2026-03-31", r, "2026-03-31"))
        assertEquals(RenewalStatus(-2, "expired"), Engine.renewalStatus("2026-03-31", r, "2026-04-02"))
    }
    @Test fun renewalStatusBoundaries() {
        val r = listOf(30, 7, 1)
        assertEquals(RenewalStatus(0, "soon"), Engine.renewalStatus("2026-04-01", r, "2026-04-01"))
        assertEquals(RenewalStatus(-1, "expired"), Engine.renewalStatus("2026-03-31", r, "2026-04-01"))
    }

    // groundwork2.test.ts: allItems and inbox tasks
    @Test fun allItemsLeavesOutAnInboxTaskEvenWithADueDate() {
        val ref = "2026-12-16"
        val st = stateWith { it.copy(tasks = listOf(task("in", ref, title = "Sort me").copy(inbox = true), task("ok", ref, title = "Dated task"))) }
        val items = Engine.allItems(st, ref)
        assertFalse(items.any { it.id == "in" })
        assertTrue(items.any { it.id == "ok" })
    }

    // plan.test.ts: describe('deadlines')
    @Test fun aPassedDeadlineMakesATaskOverdueALaterOneKeepsItOpen() {
        assertEquals("overdue", Engine.taskStatus(task(dueDate = "2026-12-14", deadline = "2026-12-15T18:00"), "2026-12-16"))
        assertTrue(Engine.taskStatus(task(dueDate = "2026-12-14", deadline = "2026-12-17"), "2026-12-16") != "overdue")
    }
    @Test fun aRepeatingTaskCarriesItsDeadlineForward() {
        val t = task(dueDate = "2026-12-14", deadline = "2026-12-14T23:00", recurrence = Recurrence(1, "day", "schedule"))
        assertEquals("2026-12-15T23:00", Engine.completeTask(t, "2026-12-14").deadline)
    }
}
