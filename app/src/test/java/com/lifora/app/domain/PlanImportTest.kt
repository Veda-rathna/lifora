package com.lifora.app.domain

import com.lifora.app.model.Category
import com.lifora.app.model.Recurrence
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class PlanImportTest {
    private val saved = Dates.clock
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 14) } }
    @After fun restore() { Dates.clock = saved }

    private val opts = PlanImport.defaultOptions("2026-12-14").copy(startDate = "2026-12-14") // a Monday
    private fun row(title: String = "", day: String = "", date: String = "", time: String = "", duration: String = "", deadline: String = "", repeat: String = "", category: String = "", notes: String = "") =
        PlanImport.blankRow(title = title, day = day, date = date, time = time, duration = duration, deadline = deadline, repeat = repeat, category = category, notes = notes)

    // ---- describe('CSV reading') ----
    @Test fun handlesQuotesCommasCrlfBomAndSemicolons() {
        assertEquals(listOf(listOf("title", "notes"), listOf("Arrays, part 1", "say \"hi\"")), PlanImport.parseCSV("\uFEFFtitle,notes\r\n\"Arrays, part 1\",\"say \"\"hi\"\"\"\r\n"))
        assertEquals(listOf(listOf("title", "day"), listOf("DP", "3")), PlanImport.parseCSV("title;day\nDP;3\n"))
    }
    @Test fun matchesLooseColumnNamesAndKeepsUnknownColumnsAsNotes() {
        val r = PlanImport.tableToRows(listOf(listOf("Topic", "Day No", "Start Time", "Duration (hours)", "Difficulty"), listOf("Arrays", "1", "7 am", "1.5", "Easy")))
        assertEquals(listOf(Col.TITLE, Col.DAY, Col.TIME, Col.DURATION, null), r.mapped)
        val x = r.rows[0]
        assertEquals("Arrays", x.title); assertEquals("1", x.day); assertEquals("7 am", x.time); assertEquals("90", x.duration); assertEquals("Difficulty: Easy", x.notes)
    }
    @Test fun readsTheSampleTemplate() {
        val rows = PlanImport.tableToRows(PlanImport.parseCSV(PlanImport.TEMPLATE_CSV)).rows
        assertEquals(5, rows.size)
        assertTrue(rows.map { PlanImport.resolveRow(it, opts.copy(deadlineMode = "column")) }.all { it.ok })
    }
    @Test fun turnsExcelDatesAndTimeFractionsIntoText() {
        val t = PlanImport.sheetToTable(listOf(listOf("title", "date", "time"), listOf("Strings", LocalDateTime.of(2026, 12, 20, 0, 0), 0.3125)))
        assertEquals(listOf("Strings", "2026-12-20", "07:30"), t[1])
    }

    // extra checks of the CSV / table rules that the web test does not spell out
    @Test fun csvEdgeCases() {
        assertEquals(listOf(listOf("a", "b")), PlanImport.parseCSV("a,b"))
        assertEquals(listOf(listOf("a", "b"), listOf("c", "")), PlanImport.parseCSV("a,b\n\n , \nc,\n"))
        assertEquals(listOf(listOf("a\nb", "c")), PlanImport.parseCSV("\"a\nb\",c"))
        assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), PlanImport.parseCSV("a\tb\r1\t2"))
        assertEquals("a,\"b,c\",\"d\"\"e\"\r\n", PlanImport.toCSV(listOf(listOf("a", "b,c", "d\"e"))))
        assertEquals(emptyList<List<String>>(), PlanImport.parseCSV(""))
    }
    @Test fun tableWithoutAHeaderUsesTheFirstColumnAsTitle() {
        val r = PlanImport.tableToRows(listOf(listOf("Arrays", "x"), listOf("Strings", "y")))
        assertEquals(listOf("Arrays", "Strings"), r.rows.map { it.title })
        assertEquals(listOf(Col.TITLE, null), r.mapped)
    }
    @Test fun headerMatchingUsesEachColumnOnce() {
        assertEquals(listOf(Col.TITLE, Col.DAY, Col.DATE, Col.TIME, Col.DURATION, Col.DEADLINE, Col.REPEAT, Col.CATEGORY, Col.NOTES),
            PlanImport.mapHeaders(listOf("Task", "Day", "Date", "Start", "Mins", "Due by", "Repeats", "Type", "Remarks")))
        assertEquals(listOf(Col.TITLE, null, null), PlanImport.mapHeaders(listOf("Name", "Subject", "")))
    }
    @Test fun readFileToRowsPicksTheFormatByName() {
        val r = PlanImport.readFileToRows("plan.csv", "title,day\nArrays,1\n".toByteArray())
        assertEquals("Arrays", r.rows[0].title)
        try { PlanImport.readFileToRows("old.xls", ByteArray(0)); org.junit.Assert.fail() } catch (e: Exception) { assertEquals("Old .xls files are not supported. Save it as .xlsx or .csv and try again.", e.message) }
    }

    // ---- describe('cell parsing') ----
    @Test fun readsDatesTimesAndDurationsInCommonForms() {
        assertEquals("2026-12-20", PlanImport.parseDate("20/12/2026"))
        assertEquals("2026-12-20", PlanImport.parseDate("2026-12-20"))
        assertEquals("2026-12-20", PlanImport.parseDate("20 Dec 2026"))
        assertNull(PlanImport.parseDate("31/02/2026"))
        assertEquals("19:30", PlanImport.parseTime("7:30 PM"))
        assertEquals("00:00", PlanImport.parseTime("12am"))
        assertNull(PlanImport.parseTime("25:00"))
        assertEquals(90, PlanImport.parseDuration("1h 30m"))
        assertEquals(45, PlanImport.parseDuration("45 min"))
    }
    @Test fun readsDeadlinesAsSameDayPlusNDaysOrAFullDate() {
        assertEquals("2026-12-15T18:00", PlanImport.parseDeadline("18:00", "2026-12-15", "2026-12-14"))
        assertEquals("2026-12-16T12:00", PlanImport.parseDeadline("+1 12:00", "2026-12-15", "2026-12-14"))
        assertEquals("2026-12-20T21:00", PlanImport.parseDeadline("2026-12-20 9 pm", "2026-12-15", "2026-12-14"))
    }

    // extra checks of the cell readers
    @Test fun moreDateForms() {
        assertEquals("2026-12-14", PlanImport.parseDate("today"))
        assertEquals("2026-12-15", PlanImport.parseDate("Tomorrow"))
        assertEquals("2026-12-15", PlanImport.parseDate("Dec 15"))
        assertEquals("2026-12-15", PlanImport.parseDate("15th December, 2026"))
        assertEquals("2026-12-05", PlanImport.parseDate("5-12-26"))
        assertEquals("2026-12-05", PlanImport.parseDate("2026.12.5"))
        assertNull(PlanImport.parseDate("5 foo 2026"))
        assertNull(PlanImport.parseDate("1/1/1800"))
        assertNull(PlanImport.parseDate(""))
        assertEquals("2028-02-29", PlanImport.parseDate("29/2/2028"))
    }
    @Test fun moreTimesAndDurations() {
        assertEquals("07:00", PlanImport.parseTime("7")); assertEquals("07:30", PlanImport.parseTime("07:30")); assertEquals("19:30", PlanImport.parseTime("19.30"))
        assertEquals("12:00", PlanImport.parseTime("12 pm")); assertNull(PlanImport.parseTime("13pm")); assertNull(PlanImport.parseTime("7:61")); assertNull(PlanImport.parseTime("abc"))
        assertEquals(90, PlanImport.parseDuration("90")); assertEquals(90, PlanImport.parseDuration("1.5h")); assertEquals(120, PlanImport.parseDuration("2 hours"))
        assertEquals(2, PlanImport.parseDuration("1.5")); assertNull(PlanImport.parseDuration("soon")); assertNull(PlanImport.parseDuration(""))
    }
    @Test fun repeatsAndDays() {
        assertEquals("none", PlanImport.parseRepeat("")); assertEquals("none", PlanImport.parseRepeat("No"))
        assertEquals("daily", PlanImport.parseRepeat("Every day")); assertEquals("weekly", PlanImport.parseRepeat("every week"))
        assertEquals("weekdays", PlanImport.parseRepeat("Mon-Fri")); assertEquals("weekends", PlanImport.parseRepeat("Sat/Sun")); assertNull(PlanImport.parseRepeat("sometimes"))
        assertEquals("2026-12-14", PlanImport.dayToDate("1", "2026-12-14")); assertEquals("2026-12-16", PlanImport.dayToDate("Day 3", "2026-12-14"))
        assertEquals("2026-12-19", PlanImport.dayToDate("weekend", "2026-12-14")); assertEquals("2026-12-20", PlanImport.dayToDate("Sunday", "2026-12-14"))
        assertNull(PlanImport.dayToDate("0", "2026-12-14")); assertNull(PlanImport.dayToDate("x", "2026-12-14"))
    }
    @Test fun moreDeadlines() {
        assertEquals("2026-12-16", PlanImport.parseDeadline("+1", "2026-12-15", "2026-12-14"))
        assertEquals("2026-12-17T09:00", PlanImport.parseDeadline("+2 days 9am", "2026-12-15", "2026-12-14"))
        assertEquals("2026-12-16T10:00", PlanImport.parseDeadline("Day 3 10:00", "2026-12-15", "2026-12-14"))
        assertEquals("2026-12-20", PlanImport.parseDeadline("20/12/2026", "2026-12-15", "2026-12-14"))
        assertNull(PlanImport.parseDeadline("whenever", "2026-12-15", "2026-12-14"))
    }

    // ---- describe('resolving rows') ----
    @Test fun usesDayNumbersAndWeekdayNamesFromTheStartDate() {
        assertEquals("2026-12-16", PlanImport.resolveRow(row(title = "A", day = "3"), opts).date)
        assertEquals("2026-12-19", PlanImport.resolveRow(row(title = "Revise", day = "Sat"), opts).date)
    }
    @Test fun flagsInvalidRows() {
        val r = PlanImport.resolveRow(row(title = "", day = "x", time = "99", repeat = "sometimes"), opts)
        assertEquals(false, r.ok)
        assertEquals(listOf("day", "repeat", "time", "title"), r.errors.keys.map { it.key }.sorted())
    }
    @Test fun appliesDefaultTimeLengthAndDeadlineOnlyWhenConfigured() {
        val r0 = row(title = "A", day = "1")
        val a = PlanImport.resolveRow(r0, opts)
        assertNull(a.time); assertNull(a.deadline)
        val r = PlanImport.resolveRow(r0, opts.copy(defaultTime = "06:00", defaultDuration = 45, deadlineMode = "default", deadlineDays = 1, deadlineTime = "10:00"))
        assertEquals("06:00", r.time); assertEquals(45, r.durationMin); assertEquals("2026-12-15T10:00", r.deadline)
        assertNull(PlanImport.resolveRow(row(title = "A", day = "1", deadline = "18:00"), opts.copy(deadlineMode = "off")).deadline)
    }
    @Test fun deadlineBeforeTheTaskDayIsAnError() {
        val r = PlanImport.resolveRow(row(title = "A", day = "3", deadline = "2026-12-14"), opts)
        assertEquals("Deadline is before the task day", r.errors[Col.DEADLINE])
    }

    // ---- describe('bulk edits') ----
    @Test fun shiftsDaysAndHoursAndFindReplaceCountsMatches() {
        val rows = listOf(row(title = "Arrays", day = "1", time = "07:00"), row(title = "Arrays 2", date = "2026-12-20", time = "23:30"))
        val out = PlanImport.shiftRows(rows, rows.map { it.id }.toSet(), 2, 1.0, opts)
        assertEquals("3", out[0].day); assertEquals("08:00", out[0].time)
        assertEquals("2026-12-22", out[1].date); assertEquals("23:59", out[1].time)
        val fr = PlanImport.findReplace(rows, Col.TITLE, "arrays", "Lists")
        assertEquals(2, fr.count)
        assertEquals("Lists 2", fr.rows[1].title)
    }
    @Test fun shiftWeekdayNamesAndDeadlinesAndFindReplaceDetails() {
        val rows = listOf(row(title = "Revise", day = "Sat", deadline = "2026-12-19 18:00"))
        val out = PlanImport.shiftRows(rows, setOf(rows[0].id), 7, 0.0, opts)
        assertEquals("2026-12-26", out[0].date); assertEquals("", out[0].day); assertEquals("2026-12-26 18:00", out[0].deadline)
        val other = PlanImport.shiftRows(rows, setOf("nope"), 7, 0.0, opts)
        assertEquals(rows, other)
        val fr = PlanImport.findReplace(listOf(row(title = "a.b A.B", notes = "A.b")), null, "a.b", "[\$&]")
        assertEquals(3, fr.count); assertEquals("[a.b] [A.B]", fr.rows[0].title); assertEquals("[A.b]", fr.rows[0].notes)
        assertEquals(0, PlanImport.findReplace(listOf(row(title = "x")), Col.TITLE, "", "y").count)
        assertEquals("\u00c9t\u00c9", PlanImport.findReplace(listOf(row(title = "\u00e9t\u00e9")), Col.TITLE, "\u00e9", "\u00c9").rows[0].title)
    }

    // ---- describe('plans') ----
    private val cats: List<Category> = StateRules.emptyState().categories
    private val rows = listOf(
        PlanImport.resolveRow(row(title = "Arrays", day = "1", time = "07:00", duration = "60"), opts),
        PlanImport.resolveRow(row(title = "Revise", day = "Sat", time = "10:00", repeat = "weekly", category = "Revision"), opts),
    )
    @Test fun buildsTasksNewCategoriesAndRowRepeats() {
        val b = PlanImport.buildPlan("DSA", rows, opts, cats, PlanSwitches(loop = false, repeatsOn = true))
        assertEquals(2, b.tasks.size)
        assertNull(b.tasks[0].recurrence)
        assertEquals(1, b.tasks[1].recurrence!!.every); assertEquals("week", b.tasks[1].recurrence!!.unit)
        assertEquals(listOf("Revision"), b.newCats.map { it.name })
        assertEquals(7, b.plan.cycleDays)
        assertTrue(PlanImport.exportPlanCSV(b.plan, b.tasks, cats + b.newCats).split("\r\n")[2].contains("Revise,2026-12-19,10:00"))
    }
    @Test fun switchesRepeatsOffAndLoopOnBringingDoneItemsBack() {
        val b = PlanImport.buildPlan("DSA", rows, opts, cats, PlanSwitches(loop = false, repeatsOn = true))
        val done = b.tasks.mapIndexed { i, t -> if (i == 0) Engine.completeTask(t, "2026-12-14") else t }
        assertEquals("done", done[0].status)
        val off = PlanImport.applyPlanSwitches(b.plan.copy(repeatsOn = false), done, "2026-12-15")
        assertNull(off[1].recurrence)
        val looped = PlanImport.applyPlanSwitches(b.plan.copy(repeatsOn = false, loop = true), done, "2026-12-15")
        assertEquals("active", looped[0].status); assertEquals("2026-12-21", looped[0].dueDate)
        val p = PlanImport.planProgress(b.plan.id, done, "2026-12-15")
        assertEquals(1, p.done); assertEquals(2, p.total)
    }
    @Test fun shiftsOpenItemsAndKeepsMissedOnesOverdue() {
        val b = PlanImport.buildPlan("DSA", rows, opts, cats, PlanSwitches(loop = false, repeatsOn = true))
        assertEquals("overdue", Engine.taskStatus(b.tasks[0], "2026-12-16"))
        assertEquals("2026-12-17", PlanImport.shiftPlan(b.plan.id, b.tasks, 3)[0].dueDate)
    }
    @Test fun hidesPausedPlanItemsFromReminders() {
        val b = PlanImport.buildPlan("DSA", rows, opts, cats, PlanSwitches(loop = false, repeatsOn = true))
        val s = StateRules.emptyState().copy(plans = listOf(b.plan.copy(paused = true)), tasks = b.tasks)
        assertEquals(0, Engine.generateNotifications(s, "2026-12-16").size)
        assertTrue(Engine.generateNotifications(s.copy(plans = listOf(b.plan)), "2026-12-16").isNotEmpty())
    }

    // extra checks of plan building
    @Test fun planNamingCategoriesAndCycle() {
        val r = PlanImport.resolveRow(row(title = "Far", day = "10", category = "food"), opts)
        val bad = PlanImport.resolveRow(row(title = "", day = "2"), opts)
        val b = PlanImport.buildPlan("  ", listOf(r, bad), opts, cats, PlanSwitches(loop = true, repeatsOn = false))
        assertEquals("My plan", b.plan.name); assertEquals(1, b.tasks.size); assertEquals(7, b.plan.cycleDays)
        assertEquals("food", b.tasks[0].categoryId); assertTrue(b.newCats.isEmpty())
        assertEquals(Recurrence(every = 7, unit = "day", anchor = "schedule"), b.tasks[0].recurrence)
        assertEquals(21, PlanImport.buildPlan("x", listOf(r), opts, cats, PlanSwitches(false, true, 21)).plan.cycleDays)
        assertEquals(7, PlanImport.planCycleDays(emptyList()))
        assertEquals(21, PlanImport.planCycleDays(listOf("2026-12-14", "2026-12-28")))
        assertEquals("food", PlanImport.matchCategory("Food", cats)?.id)
        assertEquals("transport", PlanImport.matchCategory("fuel", cats)?.id)
        assertNull(PlanImport.matchCategory(" ", cats))
    }
    @Test fun aiPromptAndTemplateAreTheWebText() {
        assertTrue(PlanImport.AI_PROMPT.startsWith("Make me a study / work schedule as a CSV file I can import into my planner app.\n\nGoal: <describe your goal"))
        assertTrue(PlanImport.AI_PROMPT.endsWith("Reply with only the CSV inside one code block, no other text."))
        assertTrue(PlanImport.TEMPLATE_CSV.startsWith("title,day,time,duration_min,deadline,repeat,category,notes\r\nArrays: two pointers and sliding window,1,07:00,90,23:00,none,DSA,Solve 5 easy + 2 medium\r\n"))
    }
}
