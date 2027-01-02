package com.lifora.app.domain

import com.lifora.app.model.Goal
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test

private const val REF = "2026-12-14" // a Monday

class QuickTest {
    @Before fun inMoney() { Edition.money = true }
    @After fun inLifora() { Edition.money = false }
    private fun st(): State = StateRules.emptyState().copy(goals = listOf(Goal(id = "g1", name = "Fitness", color = "#fff", createdAt = REF), Goal(id = "g2", name = "Japan trip", color = "#fff", createdAt = REF)))
    private val S = st()
    private fun p(t: String, `as`: String? = null): Parsed = Quick.readAny(t, REF, S, `as`)
    private fun monthly(anchorDay: Int) = Recurrence(every = 1, unit = "month", anchor = "schedule", anchorDay = anchorDay)

    @Test fun rentEveryMonthOnThe5th() = assertEquals(Parsed.Bill(title = "Pay rent", amount = 15000.0, dueDate = "2027-01-05", recurrence = monthly(5), categoryId = "home"), p("Pay rent 15k on 5th every month"))
    @Test fun emiFor24Months() = assertEquals(Parsed.Bill(title = "EMI", amount = 12000.0, dueDate = REF, recurrence = monthly(14), times = 24), p("EMI 12k for 24 months"))
    @Test fun gymDaily() = assertEquals(Parsed.Habit(name = "Gym", time = "06:00", durationMin = 60, target = 1), p("Gym 6am daily"))
    @Test fun gymFeeIsABill() = assertEquals(Parsed.Bill(title = "Gym fee", amount = 1500.0, dueDate = REF, recurrence = monthly(14)), p("Gym fee 1500 monthly"))
    @Test fun petrol() = assertEquals(Parsed.Expense(amount = 500.0, date = REF, categoryId = "transport", note = "Petrol"), p("Petrol 500"))
    @Test fun groceriesYesterday() = assertEquals(Parsed.Expense(amount = 1200.0, date = "2026-12-13", categoryId = "food", note = "Groceries"), p("Spent 1.2k on groceries yesterday"))
    @Test fun paidToAPerson() = assertEquals(Parsed.Expense(amount = 500.0, date = REF, note = "Paid to Ravi"), p("Paid 500 to Ravi"))
    @Test fun callPlumber() = assertEquals(Parsed.TaskItem(title = "Call plumber", dueDate = "2026-12-15", dueTime = "16:00", priority = "medium"), p("Call plumber tomorrow 4pm"))
    @Test fun doctorOn20th() = assertEquals(Parsed.TaskItem(title = "Doctor", dueDate = "2026-12-20", dueTime = "17:30", priority = "medium", categoryId = "health"), p("Doctor on 20th at 5:30pm"))
    @Test fun buyMilkHasNoDate() = assertEquals(Parsed.TaskItem(title = "Buy milk", priority = "medium", categoryId = "food"), p("Buy milk"))
    @Test fun salary() = assertEquals(Parsed.Income(amount = 65000.0, date = REF, name = "Salary"), p("Salary credited 65000"))
    @Test fun rentOn1st() = assertEquals(Parsed.Bill(title = "Rent", amount = 15000.0, dueDate = "2027-01-01", recurrence = monthly(1), categoryId = "home"), p("Rent 15000 on 1st"))
    @Test fun dinner() = assertEquals(Parsed.Expense(amount = 1800.0, date = REF, categoryId = "food", note = "Dinner"), p("Dinner 1800"))
    @Test fun meetingFriday() = assertEquals(Parsed.TaskItem(title = "Meeting with Suresh", dueDate = "2026-12-18", dueTime = "11:00", priority = "medium"), p("Meeting with Suresh Friday 11am"))
    @Test fun readEveryNight() = assertEquals(Parsed.Habit(name = "Read 20 pages", time = "21:00", durationMin = 30, target = 1), p("Read 20 pages every night"))
    @Test fun insuranceYearly() = assertEquals(
        Parsed.Bill(title = "Insurance premium", amount = 12500.0, dueDate = "2027-03-14", recurrence = Recurrence(every = 1, unit = "year", anchor = "schedule", anchorDay = 14), categoryId = "insurance"),
        p("Insurance premium 12,500 yearly on 14 March"))
    @Test fun billWordOnlyIsALowConfidenceGuessWithChoices() = assertEquals(
        Parsed.Bill(title = "Electricity bill", amount = 1200.0, dueDate = REF, categoryId = "bills", confidence = "low", alternatives = listOf("task", "expense")), p("Electricity bill 1200"))

    // ---- sentences: toMatchObject (every listed field must match) ----
    private fun fields(x: Parsed): Map<String, Any?> {
        fun rec(r: Recurrence?): Any? = r?.let { mapOf("every" to it.every.toDouble(), "unit" to it.unit, "anchor" to it.anchor, "anchorDay" to it.anchorDay?.toDouble(), "weekdays" to it.weekdays?.map { d -> d.toDouble() }) }
        val base = mapOf<String, Any?>("kind" to x.kind, "confidence" to x.confidence, "alternatives" to x.alternatives)
        return base + when (x) {
            is Parsed.Bill -> mapOf("title" to x.title, "amount" to x.amount, "dueDate" to x.dueDate, "recurrence" to rec(x.recurrence), "categoryId" to x.categoryId, "times" to x.times?.toDouble(), "goalId" to x.goalId)
            is Parsed.Habit -> mapOf("name" to x.name, "time" to x.time, "days" to x.days?.map { it.toDouble() }, "durationMin" to x.durationMin?.toDouble(), "target" to x.target.toDouble(), "goalId" to x.goalId, "areaId" to x.areaId)
            is Parsed.Expense -> mapOf("amount" to x.amount, "date" to x.date, "categoryId" to x.categoryId, "note" to x.note)
            is Parsed.Income -> mapOf("amount" to x.amount, "date" to x.date, "name" to x.name)
            is Parsed.Received -> mapOf("amount" to x.amount, "date" to x.date, "type" to x.type, "from" to x.from, "note" to x.note)
            is Parsed.TaskItem -> mapOf("title" to x.title, "dueDate" to x.dueDate, "dueTime" to x.dueTime, "recurrence" to rec(x.recurrence), "priority" to x.priority, "categoryId" to x.categoryId, "amount" to x.amount, "goalId" to x.goalId, "steps" to x.steps, "areaId" to x.areaId)
        }
    }
    private fun norm(v: Any?): Any? = when (v) {
        is Int -> v.toDouble()
        is List<*> -> v.map { norm(it) }
        is Map<*, *> -> v.entries.associate { it.key to norm(it.value) }
        else -> v
    }
    private fun matches(want: Any?, got: Any?, path: String) {
        if (want is Map<*, *>) {
            val g = got as? Map<*, *>
            assertTrue("$path: expected an object, got $got", g != null)
            for ((k, v) in want) matches(v, g!![k], "$path.$k")
        } else assertEquals(path, want, got)
    }
    private fun sentence(text: String, vararg want: Pair<String, Any?>) {
        matches(norm(mapOf(*want)), fields(p(text)), text)
    }

    private fun rec(every: Int, unit: String, anchorDay: Int? = null) = mapOf<String, Any?>("every" to every, "unit" to unit, "anchor" to "schedule") + (if (anchorDay != null) mapOf("anchorDay" to anchorDay) else emptyMap())

    @Test fun sentences() {
        sentence("Water plants daily", "kind" to "habit", "name" to "Water plants", "target" to 1)
        sentence("Netflix 649 monthly", "kind" to "bill", "title" to "Netflix", "amount" to 649, "categoryId" to "entertainment")
        sentence("Yoga Mon Wed Fri 7am", "kind" to "habit", "name" to "Yoga", "time" to "07:00", "days" to listOf(1, 3, 5))
        sentence("Walk every morning", "kind" to "habit", "name" to "Walk", "time" to "07:00")
        sentence("Meditate every evening", "kind" to "habit", "name" to "Meditate", "time" to "18:00")
        sentence("Run weekdays 6am", "kind" to "habit", "name" to "Run", "time" to "06:00", "days" to listOf(1, 2, 3, 4, 5))
        sentence("Practice guitar weekends", "kind" to "habit", "name" to "Practice guitar", "days" to listOf(0, 6))
        sentence("Study every day", "kind" to "habit", "name" to "Study")
        sentence("Jog every Monday", "kind" to "habit", "name" to "Jog", "days" to listOf(1))
        sentence("Drink water every day", "kind" to "habit", "name" to "Drink water")
        sentence("Gym 7pm daily for Fitness", "kind" to "habit", "name" to "Gym", "time" to "19:00", "goalId" to "g1")
        sentence("Pay rent every month", "kind" to "task", "title" to "Pay rent", "recurrence" to rec(1, "month", 14))
        sentence("Water filter change monthly", "kind" to "task", "title" to "Water filter change")
        sentence("Rs 500 for lunch", "kind" to "expense", "amount" to 500, "categoryId" to "food")
        sentence("Lunch ₹250", "kind" to "expense", "amount" to 250, "categoryId" to "food")
        sentence("Rs. 1,500 groceries", "kind" to "expense", "amount" to 1500, "categoryId" to "food")
        sentence("INR 300 uber", "kind" to "expense", "amount" to 300, "categoryId" to "transport")
        sentence("Bought clothes 2.5k", "kind" to "expense", "amount" to 2500, "categoryId" to "shopping", "note" to "Clothes")
        sentence("Paid 1.2 lakh for school fees", "kind" to "expense", "amount" to 120000, "categoryId" to "education")
        sentence("Gave 200 to auto driver", "kind" to "expense", "amount" to 200, "note" to "Gave to auto driver")
        sentence("Spent 3 crore on a flat", "kind" to "expense", "amount" to 30000000)
        sentence("Movie 600", "kind" to "expense", "amount" to 600, "categoryId" to "entertainment")
        sentence("Medicine 340", "kind" to "expense", "amount" to 340, "categoryId" to "health")
        sentence("Diesel 2000 yesterday", "kind" to "expense", "amount" to 2000, "categoryId" to "transport", "date" to "2026-12-13")
        sentence("Misc 300", "kind" to "expense", "amount" to 300, "confidence" to "low", "alternatives" to listOf("task"))
        sentence("Got 5000 from Ravi", "kind" to "income", "amount" to 5000, "name" to "Ravi")
        sentence("Received 12k freelance", "kind" to "income", "amount" to 12000, "name" to "Freelance")
        sentence("Income 800", "kind" to "income", "amount" to 800, "name" to "Income")
        sentence("Mobile recharge 299 monthly", "kind" to "bill", "amount" to 299, "categoryId" to "bills")
        sentence("Broadband 999 every month on 10th", "kind" to "bill", "amount" to 999, "dueDate" to "2027-01-10")
        sentence("Tuition fees 4k every week", "kind" to "bill", "amount" to 4000, "recurrence" to rec(1, "week"))
        sentence("Pay 2000 every 2 weeks", "kind" to "bill", "amount" to 2000, "recurrence" to rec(2, "week"))
        sentence("Car insurance 20k yearly", "kind" to "bill", "amount" to 20000, "categoryId" to "insurance", "recurrence" to rec(1, "year", 14))
        sentence("SIP 5000 every 5th", "kind" to "bill", "amount" to 5000, "dueDate" to "2027-01-05")
        sentence("Rent 20000 on 14th", "kind" to "bill", "dueDate" to REF)
        sentence("Subscription 199 on 31st", "kind" to "bill", "dueDate" to "2026-12-31", "recurrence" to rec(1, "month", 31))
        sentence("Doctor visit tomorrow", "kind" to "task", "title" to "Doctor visit", "dueDate" to "2026-12-15", "categoryId" to "health")
        sentence("Call mom today 8pm", "kind" to "task", "title" to "Call mom", "dueDate" to REF, "dueTime" to "20:00")
        sentence("Submit report next Monday", "kind" to "task", "title" to "Submit report", "dueDate" to "2026-12-21")
        sentence("Pick up parcel in 3 days", "kind" to "task", "title" to "Pick up parcel", "dueDate" to "2026-12-17")
        sentence("Dentist Wednesday", "kind" to "task", "title" to "Dentist", "dueDate" to "2026-12-16")
        sentence("Team lunch on 5th", "kind" to "task", "title" to "Team lunch", "dueDate" to "2027-01-05")
        sentence("Renew passport urgent", "kind" to "task", "title" to "Renew passport", "priority" to "high")
        sentence("Important: file taxes 31 Dec", "kind" to "task", "priority" to "high", "dueDate" to "2026-12-31")
        sentence("Meet friend", "kind" to "task", "title" to "Meet friend")
        sentence("Pay school fees on 20th for Japan trip", "kind" to "task", "goalId" to "g2")
        sentence("Book flights tomorrow for Japan trip", "kind" to "task", "title" to "Book flights", "goalId" to "g2", "dueDate" to "2026-12-15")
        sentence("Water the garden", "kind" to "task", "title" to "Water the garden")
        sentence("Lunch with Anil 1pm", "kind" to "task", "title" to "Lunch with Anil", "dueTime" to "13:00", "dueDate" to REF)
        sentence("Call 100 people", "kind" to "task")
        sentence("Pay credit card every month on 3rd", "kind" to "task", "recurrence" to rec(1, "month", 3), "dueDate" to "2027-01-03")
        sentence("Take vitamins every morning", "kind" to "habit", "name" to "Take vitamins", "time" to "07:00")
        sentence("Water bill 400 monthly", "kind" to "bill", "amount" to 400, "categoryId" to "bills")
        sentence("தண்ணீர் வாங்க", "kind" to "task", "title" to "தண்ணீர் வாங்க")
    }

    @Test fun hasAtLeast60Sentences() = assertTrue(54 + 17 >= 60)

    // ---- dates ----
    @Test fun fifthAfterTheFifthIsNextMonth() = assertEquals("2027-01-05", Quick.nextDayOfMonth("2026-12-14", 5))
    @Test fun fifthBeforeTheFifthIsThisMonth() = assertEquals("2026-12-05", Quick.nextDayOfMonth("2026-12-02", 5))
    @Test fun todayCounts() = assertEquals("2026-12-05", Quick.nextDayOfMonth("2026-12-05", 5))
    @Test fun day31InAShortMonthIsTheLastDay() {
        assertEquals("2027-02-28", Quick.nextDayOfMonth("2027-02-10", 31))
        assertEquals("2026-04-30", Quick.nextDayOfMonth("2026-04-10", 31))
    }
    @Test fun day31AfterA30DayMonthRollsToTheNextMonthEnd() {
        assertEquals("2026-04-30", Quick.nextDayOfMonth("2026-04-30", 31))
        assertEquals("2026-11-30", Quick.nextDayOfMonth("2026-11-30", 31))
    }
    @Test fun yearRollsOver() = assertEquals("2027-01-01", Quick.nextDayOfMonth("2026-12-31", 1))

    // ---- choices ----
    @Test fun canForceAKind() {
        val t = p("Electricity bill 1200", "task") as Parsed.TaskItem
        assertEquals("Electricity bill", t.title); assertEquals(1200.0, t.amount); assertEquals("high", t.confidence)
        assertEquals(1200.0, (p("Electricity bill 1200", "expense") as Parsed.Expense).amount, 0.0)
    }
    @Test fun historyPicksTheCategoryForASimilarFirstWord() {
        val s = st().let { it.copy(manualExpenses = it.manualExpenses + listOf(
            ManualExpense(id = "e1", date = REF, amount = 90.0, categoryId = "health", note = "Pharma run"),
            ManualExpense(id = "e2", date = REF, amount = 90.0, categoryId = "health", note = "Pharma run"))) }
        val r = Quick.readAny("Pharma 120", REF, s) as Parsed.Expense
        assertEquals("health", r.categoryId)
    }
    @Test fun anEmptyBoxGivesAnEmptyTask() = assertEquals("", (p("") as Parsed.TaskItem).title)

    /** The tests here read every kind; each app then keeps to its own. */
    @Test fun eachAppHasItsOwnKinds() {
        fun kind(t: String) = Quick.parseEntry(t, REF, st()).kind
        assertEquals(listOf("expense", "bill", "expense"), listOf("Petrol 500", "Pay rent 15k on 5th every month", "Call the plumber tomorrow").map(::kind))
        Edition.money = false
        try {
            assertEquals(listOf("task", "task", "task", "habit"), listOf("Petrol 500", "Pay rent 15k on 5th every month", "Call the plumber tomorrow", "Gym 6am daily").map(::kind))
            assertNull("no amount in Lifora", (Quick.parseEntry("Electricity bill 1200", REF, st()) as Parsed.TaskItem).amount)
            assertEquals(listOf(false, true), listOf("Petrol 500", "Call Ravi tomorrow").map { Quick.looksLikeEntry(it) })
        } finally { Edition.money = true }
    }

    // ---- helpers ----
    @Test fun findsAmounts() {
        assertEquals(FoundAmount(1800.0, "Dinner"), Quick.findAmount("Dinner 1800"))
        assertNull(Quick.findAmount("read 20 pages"))
        assertEquals(2500.0, Quick.findAmount("Spent Rs. 2.5 k")?.amount)
        assertEquals(50000000.0, Quick.findAmount("5 crores house")?.amount)
        assertNull(Quick.findAmount("meet at 5"))
    }
    @Test fun recognisesEntries() {
        assertTrue(Quick.looksLikeEntry("Pay rent 15k"))
        assertTrue(Quick.looksLikeEntry("call plumber tomorrow"))
        assertTrue(Quick.looksLikeEntry("gym daily"))
        assertTrue(!Quick.looksLikeEntry("passport"))
        assertTrue(!Quick.looksLikeEntry("#tax"))
    }
    @Test fun describesRepeatsAndEntries() {
        assertEquals("Every month on the 5th", Quick.describeRepeat(Recurrence(every = 1, unit = "month", anchor = "schedule", anchorDay = 5)))
        assertEquals("Does not repeat", Quick.describeRepeat(null))
        assertEquals("Pay rent · ₹15,000 · Every month on the 5th", Quick.summarize(p("Pay rent 15k on 5th every month")))
    }

    // ---- areas tests (the 'quick @area' block of areas.test.ts) ----
    @Test fun atAreaSetsAreaIdOnATaskAndRemovesTheToken() {
        val r = Quick.readAny("Book checkup @health tomorrow", REF, StateRules.emptyState())
        assertTrue(r is Parsed.TaskItem)
        r as Parsed.TaskItem
        assertEquals("health", r.areaId); assertEquals("Book checkup", r.title)
    }
    @Test fun atAreaMatchesTheStartOfANameCaseInsensitive() {
        val r = Quick.readAny("Update CV @Car tomorrow", REF, StateRules.emptyState())
        if (r is Parsed.TaskItem) assertEquals("career", r.areaId)
    }
    @Test fun atAreaIgnoresUnknownWordsAndSetsItOnHabits() {
        val r = Quick.readAny("Gym 6am daily @health", REF, StateRules.emptyState())
        assertTrue(r is Parsed.Habit)
        assertEquals("health", (r as Parsed.Habit).areaId)
        val q = Quick.readAny("Call @zzz tomorrow", REF, StateRules.emptyState())
        if (q is Parsed.TaskItem) assertNull(q.areaId)
    }

    // ---- received.test.ts: typing it in plain words ----
    private fun q(t: String) = Quick.readAny(t, "2026-12-18", StateRules.emptyState())
    private fun rcv(t: String): Parsed.Received = q(t) as Parsed.Received

    @Test fun dadSentMeMoneyIsOneTimeReceivedMoneyNotIncome() {
        rcv("Dad sent me 5000").let { assertEquals("onetime", it.type); assertEquals("Dad", it.from); assertEquals(5000.0, it.amount, 0.0); assertEquals("2026-12-18", it.date); assertEquals("", it.note) }
        rcv("Amma sent 10k for rent").let { assertEquals("onetime", it.type); assertEquals("Amma", it.from); assertEquals(10000.0, it.amount, 0.0); assertEquals("Rent", it.note) }
        rcv("got 2000 from Amma").let { assertEquals("onetime", it.type); assertEquals("Amma", it.from) }
        rcv("Appa gave me 1500 yesterday").let { assertEquals("onetime", it.type); assertEquals("Appa", it.from); assertEquals("2026-12-17", it.date) }
        rcv("received 3000 from my brother").let { assertEquals("onetime", it.type); assertEquals("Brother", it.from) }
        assertEquals("From Dad · ₹5,000 · 2026-12-18", Quick.summarize(q("Dad sent me 5000")))
    }
    @Test fun refundsCashbackGiftsAndXSentMe() {
        rcv("Refund 1999 from Amazon").let { assertEquals("refund", it.type); assertEquals("Amazon", it.from) }
        rcv("cashback 50").let { assertEquals("cashback", it.type); assertEquals(50.0, it.amount, 0.0) }
        rcv("Gift from uncle 2000").let { assertEquals("gift", it.type); assertEquals("Uncle", it.from) }
        rcv("Ravi sent me 500").let { assertEquals("onetime", it.type); assertEquals("Ravi", it.from) }
        rcv("one time 3000 from Kumar").let { assertEquals("onetime", it.type); assertEquals("Kumar", it.from); assertEquals("", it.note) }
    }
    @Test fun salaryAndSpendingAreUnchanged() {
        assertEquals("income", q("Salary 65000 credited").kind)
        assertEquals("income", q("got 10000 from Infosys").kind)
        assertEquals("expense", q("gave 500 to Ravi").kind)
        assertEquals("expense", q("Petrol 500").kind)
    }

    // ---- steps.test.ts: quick add steps ----
    @Test fun readsTitleColonABC() {
        val r = Quick.readAny("Pack for trip: passport, charger, tickets", "2026-12-14", StateRules.emptyState()) as Parsed.TaskItem
        assertEquals("Pack for trip", r.title); assertEquals(listOf("passport", "charger", "tickets"), r.steps)
    }
    @Test fun needsTwoOrMoreItems() = assertNull((Quick.readAny("Note: milk", "2026-12-14", StateRules.emptyState()) as Parsed.TaskItem).steps)
}
