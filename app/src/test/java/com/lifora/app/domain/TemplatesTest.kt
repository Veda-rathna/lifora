package com.lifora.app.domain

import com.lifora.app.model.Completion
import com.lifora.app.model.TaskStep
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class TemplatesTest {
    private val saved = Dates.clock
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 14) } }
    @After fun restore() { Dates.clock = saved }

    private val task = Task(
        id = "t1", title = " Pay bills ", priority = "high", status = "done", dueDate = "2026-03-01", reminders = listOf(1), notes = "n",
        tags = listOf("home"), durationMin = 30, categoryId = "c", areaId = "a",
        history = listOf(Completion(id = "x", dueDate = "2026-02-01", doneDate = "2026-02-01")), createdAt = "2026-01-01",
        steps = listOf(TaskStep("s1", "Rent", true), TaskStep("s2", "Phone", false)),
    )

    @Test fun fromTaskKeepsTheShapeButNotDatesOrProgress() {
        val tpl = Templates.fromTask(task, "Bills")
        assertEquals("Bills", tpl.name); assertEquals("Pay bills", tpl.title); assertEquals(listOf("Rent", "Phone"), tpl.steps)
        assertEquals("high", tpl.priority); assertEquals("n", tpl.notes); assertEquals(listOf("home"), tpl.tags); assertEquals(30, tpl.durationMin)
        assertEquals("a", tpl.areaId); assertEquals("c", tpl.categoryId); assertEquals("2026-12-14", tpl.createdAt)
        assertNull(tpl.starter)
    }

    @Test fun fromTaskFallsBackToTheTitleForABlankName() {
        assertEquals("Pay bills", Templates.fromTask(task, "  ").name)
    }

    @Test fun toTaskMakesAFreshActiveTaskWithUndoneStepsAndNewIds() {
        val tpl = Templates.fromTask(task, "Bills")
        val a = Templates.toTask(tpl, dueDate = "2026-05-01", reminders = listOf(0, 1))
        val b = Templates.toTask(tpl)
        assertEquals("active", a.status)
        assertEquals("2026-05-01", a.dueDate)
        assertNull(b.dueDate)
        assertEquals(listOf(0, 1), a.reminders)
        assertEquals(listOf(0), b.reminders)
        assertEquals(emptyList<Completion>(), a.history)
        assertEquals(listOf(false, false), a.steps?.map { it.done })
        assertNotEquals(a.id, b.id)
        assertNotEquals(a.steps!![0].id, b.steps!![0].id)
    }

    @Test fun hasFiveStartersWithFixedIds() {
        assertEquals(5, Templates.STARTER_TEMPLATES.size)
        for (s in Templates.STARTER_TEMPLATES) { assertEquals(true, s.starter); assertTrue(s.id.startsWith("starter-")); assertTrue(s.steps.size > 3) }
        assertEquals(5, Templates.STARTER_TEMPLATES.map { it.id }.toSet().size)
    }

    @Test fun starterStringsAreExact() {
        assertEquals(
            listOf("starter-month-end-bills", "starter-trip-packing", "starter-car-service", "starter-site-visit", "starter-new-month-money"),
            Templates.STARTER_TEMPLATES.map { it.id })
        assertEquals(
            listOf("Month-end bills", "Trip packing", "Car service", "Site visit", "New month money check"),
            Templates.STARTER_TEMPLATES.map { it.name })
        assertEquals(
            listOf("Pay month-end bills", "Pack for the trip", "Get the car serviced", "Visit the site", "Check money for the new month"),
            Templates.STARTER_TEMPLATES.map { it.title })
        assertEquals(listOf("Pay rent", "Pay electricity bill", "Pay phone bill", "Pay credit card bill", "Pay EMI"), Templates.STARTER_TEMPLATES[0].steps)
        assertEquals(listOf("Clothes", "Phone charger", "ID cards", "Tickets", "Medicines", "Cash"), Templates.STARTER_TEMPLATES[1].steps)
        assertEquals(listOf("Book a service slot", "Check insurance", "Note the odometer reading", "Collect the bill"), Templates.STARTER_TEMPLATES[2].steps)
        assertEquals(listOf("Check the drawings", "Measure the site", "Take photos", "Note any issues", "Update the client"), Templates.STARTER_TEMPLATES[3].steps)
        assertEquals(listOf("Update account balances", "Check budgets", "Pay credit card", "Move savings"), Templates.STARTER_TEMPLATES[4].steps)
        assertTrue(Templates.STARTER_TEMPLATES.all { it.priority == "medium" && it.createdAt == "2026-01-01" })
    }

    @Test fun allTemplatesListsUserTemplatesFirstAndSkipsHiddenStarters() {
        var st = StateRules.emptyState().copy(templates = listOf(Templates.fromTask(task, "Mine")))
        assertEquals(5, Templates.allTemplates(st).size); assertEquals("a month of money is for Money", 6, com.lifora.app.inMoney { Templates.allTemplates(st).size })
        assertEquals("Mine", Templates.allTemplates(st)[0].name)
        st = st.copy(settings = st.settings.copy(hiddenStarters = listOf("starter-trip-packing")))
        val names = Templates.allTemplates(st).map { it.name }
        assertEquals(4, names.size)
        assertFalse(names.contains("Trip packing"))
    }

    @Test fun anEditedStarterReplacesTheStarterAndCanBeDeletedAndBroughtBack() {
        val starter = Templates.STARTER_TEMPLATES[1]
        val mine = Templates.tidy(starter.copy(name = "Packing", steps = listOf("Clothes ", " ", "Toys")))
        assertEquals(listOf("Clothes", "Toys"), mine.steps)
        assertEquals(null, mine.starter)
        var st = Templates.save(StateRules.emptyState(), mine)
        assertEquals(4, Templates.allTemplates(st).size)
        assertEquals(mine, Templates.allTemplates(st).single { it.id == starter.id })
        assertTrue(Templates.missingStarters(st).isEmpty())
        st = Templates.save(st, mine.copy(steps = listOf("Toys")))
        assertEquals(1, st.templates.size)
        assertEquals("1 step: Toys", Templates.summary(st.templates[0]))
        st = Templates.remove(st, starter.id)
        assertEquals(listOf(starter), Templates.missingStarters(st))
        assertEquals(3, Templates.allTemplates(st).size)
        st = Templates.restoreStarters(st)
        assertEquals(Templates.STARTER_TEMPLATES.filter { it.id != "starter-new-month-money" }, Templates.allTemplates(st))
    }

    @Test fun aNewTemplateNeedsOnlyAName() {
        val tpl = Templates.tidy(Templates.blank().copy(name = " Shopping "))
        assertEquals("Shopping", tpl.name)
        assertEquals("Shopping", Templates.toTask(tpl).title)
        val st = Templates.save(StateRules.emptyState(), tpl)
        assertEquals(tpl, Templates.allTemplates(st)[0])
        assertEquals(null, st.settings.hiddenStarters)
    }
}
