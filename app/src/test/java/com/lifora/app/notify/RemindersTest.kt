package com.lifora.app.notify

import com.lifora.app.domain.Dates
import com.lifora.app.domain.StateRules
import com.lifora.app.model.Habit
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.model.Subscription
import com.lifora.app.model.Task
import com.lifora.app.model.TimeUnit
import com.lifora.app.notify.Reminders.Kind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** The rules of api/_lib/notify.ts `duePushes`, as "when does it fire" (Reminders.compute). 2026-12-18 is a Friday; zone Asia/Kolkata. */
class RemindersTest {
    private val saved = Dates.clock
    private val zone = ZoneId.of("Asia/Kolkata")
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun restore() { Dates.clock = saved }

    private fun ms(date: String, hm: String): Long {
        val (h, m) = hm.split(':').map { it.toInt() }
        return LocalDateTime.of(LocalDate.parse(date), java.time.LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()
    }
    private fun hm(atMs: Long): String = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(atMs), zone).toLocalTime().toString()

    private var n = 0
    private fun task(title: String, dueDate: String?, dueTime: String? = null, reminders: List<Int> = listOf(0)) =
        Task(id = "t${n++}", title = title, dueDate = dueDate, dueTime = dueTime, reminders = reminders, createdAt = "2026-12-01")
    private fun state(vararg tasks: Task, settings: Settings = Settings(timezone = "Asia/Kolkata"), subs: List<Subscription> = emptyList(), habits: List<Habit> = emptyList()): State =
        StateRules.emptyState().copy(tasks = tasks.toList(), subscriptions = subs, habits = habits, settings = settings)
    private fun compute(st: State, now: Long, fired: Set<String> = emptySet(), days: Int = 1) = Reminders.compute(st, now, fired, zone, days)

    private val quiet = Settings(timezone = "Asia/Kolkata", briefMorning = "", briefEvening = "")

    @Test fun `what is switched off stays quiet and the rest still comes`() {
        val st = state(task("Dentist", "2026-12-18", "10:00"), task("Milk", "2026-12-18"), settings = quiet, habits = listOf(Habit(id = "h", name = "Walk", color = "#fff", time = "18:00")))
        fun titles(vararg off: Reminders.About) = compute(st.copy(settings = quiet.copy(quiet = off.map { it.name })), ms("2026-12-18", "06:00")).map { it.kind to it.title }.toSet()
        val all = setOf(Kind.START to "Dentist", Kind.START to "Walk", Kind.DAY to "Dentist", Kind.DAY to "Milk")
        assertEquals(all, titles())
        assertEquals(all - (Kind.START to "Dentist"), titles(Reminders.About.TIMED))
        assertEquals(all - (Kind.START to "Walk"), titles(Reminders.About.HABITS))
        assertEquals(setOf(Kind.START to "Dentist", Kind.START to "Walk"), titles(Reminders.About.TASKS))
        assertEquals(all, titles(Reminders.About.BILLS, Reminders.About.RENEWALS, Reminders.About.BUDGETS, Reminders.About.BACKUP))
    }

    @Test fun timedTaskFiresLeadMinutesBefore() {
        val t = task("Dentist", "2026-12-18", "10:00", reminders = emptyList())
        val r = compute(state(t, settings = quiet), ms("2026-12-18", "06:00")).single()
        assertEquals(Kind.START, r.kind)
        assertEquals("10:00".let { "09:45" }, hm(r.atMs)) // leadMin defaults to 15
        assertEquals("start:${t.id}:2026-12-18:600", r.key)
        assertEquals("Dentist", r.title)
        assertEquals("Starts at 10 AM", r.body)
        assertEquals("/?tab=calendar", r.url)
    }

    @Test fun leadMinFromSettings() {
        val t = task("Dentist", "2026-12-18", "10:00", reminders = emptyList())
        val r = compute(state(t, settings = quiet.copy(leadMin = 45)), ms("2026-12-18", "06:00")).single()
        assertEquals("09:15", hm(r.atMs))
    }

    @Test fun insideWindowFiresSoon() {
        val t = task("Dentist", "2026-12-18", "10:00", reminders = emptyList())
        val now = ms("2026-12-18", "09:55")
        val r = compute(state(t, settings = quiet), now).single()
        assertEquals(now + Reminders.SOON_MS, r.atMs)
        assertEquals("Starts at 10 AM", r.body)
        // 5 minutes after the start it is "Started"
        val later = compute(state(t, settings = quiet), ms("2026-12-18", "10:05")).single()
        assertEquals("Started at 10 AM", later.body)
    }

    @Test fun windowEndsTenMinutesAfterStart() {
        val t = task("Dentist", "2026-12-18", "10:00", reminders = emptyList())
        assertTrue(compute(state(t, settings = quiet), ms("2026-12-18", "10:10")).isEmpty())
    }

    @Test fun firedKeysAreNotScheduledAgain() {
        val t = task("Dentist", "2026-12-18", "10:00", reminders = emptyList())
        val key = "start:${t.id}:2026-12-18:600"
        assertTrue(compute(state(t, settings = quiet), ms("2026-12-18", "06:00"), setOf(key)).isEmpty())
    }

    @Test fun doneTaskHasNoStartAlert() {
        val t = task("Dentist", "2026-12-18", "10:00", reminders = emptyList()).copy(status = "done")
        assertTrue(compute(state(t, settings = quiet), ms("2026-12-18", "06:00")).none { it.kind == Kind.START })
    }

    @Test fun habitWithATimeAlertsToo() {
        val h = Habit(id = "h1", name = "Run", color = "#fff", target = 1, log = emptyMap(), createdAt = "2026-01-01", days = listOf(5), time = "07:00", durationMin = 30)
        val r = compute(state(habits = listOf(h), settings = quiet), ms("2026-12-18", "05:00")).single()
        assertEquals("start:h1:2026-12-18:420", r.key)
        assertEquals("Habit \u00B7 Starts at 7 AM", r.body)
        assertEquals("/?tab=track&focus=h1", r.url)
        assertEquals("06:45", hm(r.atMs))
    }

    @Test fun morningBriefAtTheBriefTime() {
        val t = task("Pay rent", "2026-12-18")
        val st = state(t, settings = Settings(timezone = "Asia/Kolkata", briefMorning = "07:30", briefEvening = ""))
        val r = compute(st, ms("2026-12-18", "06:00")).single { it.kind == Kind.BRIEF }
        assertEquals("brief:2026-12-18", r.key)
        assertEquals("07:30", hm(r.atMs))
        assertEquals("Your day", r.title)
        assertTrue(r.body.contains("1 due today: Pay rent"))
        assertEquals("/?view=today", r.url)
    }

    @Test fun briefDefaultsToHalfPastSevenAndEmptyMeansOff() {
        val st = state(settings = Settings(timezone = "Asia/Kolkata"))
        assertEquals("07:30", hm(compute(st, ms("2026-12-18", "06:00")).single { it.kind == Kind.BRIEF }.atMs))
        assertTrue(compute(state(settings = quiet), ms("2026-12-18", "06:00")).none { it.kind == Kind.BRIEF })
    }

    @Test fun briefWindowIsFourHours() {
        val st = state(settings = Settings(timezone = "Asia/Kolkata", briefMorning = "07:30", briefEvening = ""))
        val inside = compute(st, ms("2026-12-18", "11:00")).single { it.kind == Kind.BRIEF }
        assertEquals(ms("2026-12-18", "11:00") + Reminders.SOON_MS, inside.atMs)
        assertTrue(compute(st, ms("2026-12-18", "11:30")).none { it.kind == Kind.BRIEF })
    }

    @Test fun briefAndDayRemindersAtTheSameTimeShowOnlyTheBrief() {
        val t = task("Pay rent", "2026-12-18")
        val st = state(t, settings = Settings(timezone = "Asia/Kolkata", briefMorning = "07:30", briefEvening = ""))
        val out = compute(st, ms("2026-12-18", "06:00"))
        assertTrue(out.none { it.kind == Kind.DAY || it.kind == Kind.MORE })
        // the reminders the brief covers count as shown when it fires
        assertEquals(listOf("n:task:${t.id}:2026-12-18:0"), out.single { it.kind == Kind.BRIEF }.alsoMark)
    }

    @Test fun dayRemindersWithoutABriefStartAtEight() {
        val t = task("Pay rent", "2026-12-18")
        val out = compute(state(t, settings = quiet), ms("2026-12-18", "06:00"))
        val r = out.single()
        assertEquals(Kind.DAY, r.kind)
        assertEquals("08:00", hm(r.atMs))
        assertEquals("n:task:${t.id}:2026-12-18:0", r.key)
        assertEquals("Pay rent", r.title)
        assertEquals("Due today", r.body)
        assertEquals("/?tab=tasks&focus=${t.id}", r.url)
    }

    @Test fun earlyBriefDoesNotMoveDayRemindersBeforeSeven() {
        val t = task("Pay rent", "2026-12-18")
        val st = state(t, settings = Settings(timezone = "Asia/Kolkata", briefMorning = "06:00", briefEvening = ""))
        val out = compute(st, ms("2026-12-18", "05:00"))
        assertEquals("06:00", hm(out.single { it.kind == Kind.BRIEF }.atMs))
        assertEquals("07:00", hm(out.single { it.kind == Kind.DAY }.atMs))
    }

    @Test fun noDayRemindersAfterTenPm() {
        val t = task("Pay rent", "2026-12-18")
        assertTrue(compute(state(t, settings = quiet), ms("2026-12-18", "22:00")).isEmpty())
        assertEquals(1, compute(state(t, settings = quiet), ms("2026-12-18", "21:50")).size)
    }

    @Test fun moreThanThreeShowTwoAndAMoreNotice() {
        val ts = (1..5).map { task("Bill $it", "2026-12-18") }
        val out = compute(state(*ts.toTypedArray(), settings = quiet), ms("2026-12-18", "09:00"))
        assertEquals(2, out.count { it.kind == Kind.DAY })
        val more = out.single { it.kind == Kind.MORE }
        assertEquals("3 more reminders", more.title)
        assertEquals(3, more.alsoMark.size)
        assertEquals("/?tab=notifications", more.url)
        // exactly three are all shown
        val three = compute(state(*ts.take(3).toTypedArray(), settings = quiet), ms("2026-12-18", "09:00"))
        assertEquals(3, three.count { it.kind == Kind.DAY }); assertTrue(three.none { it.kind == Kind.MORE })
    }

    @Test fun overdueRemindersWithinTheWindow() {
        val t = task("Old", "2026-12-10")
        val r = compute(state(t, settings = quiet), ms("2026-12-18", "09:00")).single()
        assertEquals("Overdue: Old", r.title)
        assertEquals("Was due 8 days ago", r.body)
    }

    @Test fun subscriptionReminderOffsets() {
        val sub = Subscription("s1", "Netflix", 649.0, 1, TimeUnit.MONTH, "2026-12-25", 25, "2026-12-25", "active", reminders = listOf(7, 1), createdAt = "2026-01-01")
        val r = compute(state(settings = quiet, subs = listOf(sub)), ms("2026-12-18", "09:00")).single()
        assertEquals("Netflix renews soon", r.title)
        assertEquals("₹649 due on 25 Dec", r.body)
        assertEquals("/?tab=money&focus=s1", r.url)
    }

    @Test fun eveningNudgeOnlyWhenSomethingIsLeft() {
        val st = state(task("Pay rent", "2026-12-18"), settings = Settings(timezone = "Asia/Kolkata", briefMorning = "", briefEvening = "20:30"))
        val r = compute(st, ms("2026-12-18", "09:00")).single { it.kind == Kind.EVENING }
        assertEquals("eve:2026-12-18", r.key)
        assertEquals("20:30", hm(r.atMs))
        assertEquals("What's left today", r.title)
        assertEquals("/?tab=home", r.url)
        assertTrue(compute(state(settings = Settings(timezone = "Asia/Kolkata", briefMorning = "", briefEvening = "20:30")), ms("2026-12-18", "09:00")).none { it.kind == Kind.EVENING })
    }

    @Test fun tomorrowIsPlannedToo() {
        val t = task("Dentist", "2026-12-19", "10:00", reminders = emptyList())
        val out = Reminders.compute(state(t, settings = quiet), ms("2026-12-18", "12:00"), emptySet(), zone, days = 2)
        assertEquals("09:45", hm(out.single { it.kind == Kind.START }.atMs))
        assertEquals(ms("2026-12-19", "09:45"), out.single { it.kind == Kind.START }.atMs)
    }

    @Test fun monthReviewOnTheFirst() {
        val st = state(settings = Settings(timezone = "Asia/Kolkata", briefMorning = "", briefEvening = "", monthReport = true))
        val out = Reminders.compute(st, ms("2026-12-31", "12:00"), emptySet(), zone, days = 2)
        val r = out.single { it.kind == Kind.MONTH }
        assertEquals("month-report-2026-12", r.key)
        assertEquals("Your December in review is ready", r.title)
        assertEquals("09:00", hm(r.atMs))
        assertEquals("/?tab=track&focus=insights", r.url)
        assertTrue(Reminders.compute(st.copy(settings = st.settings.copy(monthReport = false)), ms("2026-12-31", "12:00"), emptySet(), zone, 2).none { it.kind == Kind.MONTH })
    }

    @Test fun monthReportDueRule() {
        assertTrue(Reminders.monthReportDue(null, "07:30", "2027-01-01", 450, false))
        assertFalse(Reminders.monthReportDue(null, "07:30", "2027-01-01", 449, false))
        assertFalse(Reminders.monthReportDue(null, "07:30", "2027-01-01", 450 + 240, false))
        assertTrue(Reminders.monthReportDue(null, "", "2027-01-01", 9 * 60, false))
        assertFalse(Reminders.monthReportDue(false, "07:30", "2027-01-01", 450, false))
        assertFalse(Reminders.monthReportDue(null, "07:30", "2027-01-01", 450, true))
        assertFalse(Reminders.monthReportDue(null, "07:30", "2027-01-02", 450, false))
    }

    @Test fun timesFollowTheSettingsTimeZone() {
        val t = task("Dentist", "2026-12-18", "10:00", reminders = emptyList())
        val tokyo = state(t, settings = quiet.copy(timezone = "Asia/Tokyo"))
        val r = Reminders.compute(tokyo, ms("2026-12-18", "06:00"), emptySet(), days = 1).single()
        assertEquals(LocalDateTime.of(2026, 12, 18, 9, 45).atZone(ZoneId.of("Asia/Tokyo")).toInstant().toEpochMilli(), r.atMs)
        assertEquals(ZoneId.of("Asia/Tokyo"), Reminders.zoneOf(tokyo))
        assertEquals(ZoneId.systemDefault(), Reminders.zoneOf(tokyo.copy(settings = tokyo.settings.copy(timezone = "Not/AZone"))))
    }

    @Test fun tabsFollowTheServer() {
        assertEquals("tasks", Reminders.tabFor("task"))
        assertEquals("assets", Reminders.tabFor("renewal"))
        assertEquals("assets", Reminders.tabFor("maintenance"))
        assertEquals("money", Reminders.tabFor("subscription"))
        assertEquals("money", Reminders.tabFor("budget"))
        assertEquals("settings", Reminders.tabFor("backup"))
    }

    @Test fun resultIsSortedByTime() {
        val a = task("A", "2026-12-18", "18:00", reminders = emptyList())
        val b = task("B", "2026-12-18", "11:00", reminders = emptyList())
        val out = compute(state(a, b, settings = quiet), ms("2026-12-18", "06:00"))
        assertEquals(out.map { it.atMs }.sorted(), out.map { it.atMs })
        assertNull(out.firstOrNull { it.kind == Kind.BRIEF })
    }

    /* ---------- quiet hours ---------- */

    private val walk = Habit(id = "h", name = "Walk", color = "#fff", time = "06:00")
    private fun times(st: State, now: String = "00:00") = compute(st, ms("2026-12-18", now)).map { it.title to hm(it.atMs) }

    @Test fun `a time the person gave still reminds at night until they switch that off`() {
        val late = task("Call", "2026-12-18", "23:00", reminders = emptyList())
        assertEquals(listOf("Walk" to "05:45", "Call" to "22:45"), times(state(late, settings = quiet, habits = listOf(walk))))
        assertEquals(emptyList<Any>(), times(state(late, settings = quiet.copy(quietTimed = true), habits = listOf(walk))))
    }

    @Test fun `what starts just after the quiet hours reminds when they end`() {
        val st = state(settings = quiet.copy(quietTimed = true), habits = listOf(walk.copy(time = "07:05")))
        assertEquals(listOf("Walk" to "07:00"), times(st))
    }

    @Test fun `day reminders wait for the end of the chosen hours`() {
        val milk = task("Milk", "2026-12-18")
        fun at(from: String?, to: String?, now: String = "00:00") = times(state(milk, settings = quiet.copy(quietFrom = from, quietTo = to)), now)
        assertEquals(listOf("Milk" to "08:00"), at(null, null))
        assertEquals(listOf("Milk" to "10:30"), at("23:00", "10:30"))
        assertEquals(listOf("Milk" to "16:00"), at("08:00", "16:00"))   // somebody who works at night
        assertEquals(emptyList<Any>(), at(null, null, "22:30"))
        assertEquals(listOf("Milk" to "22:30:05"), at("23:00", null, "22:30"))
        assertEquals(listOf("Milk" to "23:30:05"), at("", null, "23:30"))
        assertEquals(listOf("Milk" to "15:00"), at("13:00", "15:00", "14:00"))
        assertEquals(listOf("Milk" to "08:00"), at("09:00", "09:00"))
    }

    @Test fun `a summary comes at the time chosen for it and a late one keeps to the quiet hours`() {
        val st = state(task("Milk", "2026-12-18"), settings = Settings(timezone = "Asia/Kolkata", briefMorning = "06:00", briefEvening = "21:00"))
        assertEquals("06:00", hm(compute(st, ms("2026-12-18", "00:00")).single { it.kind == Kind.BRIEF }.atMs))
        assertEquals("21:00", hm(compute(st, ms("2026-12-18", "20:00")).single { it.kind == Kind.EVENING }.atMs))
        assertTrue(compute(st, ms("2026-12-18", "22:30")).none { it.kind == Kind.EVENING })
    }
}
